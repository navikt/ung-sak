package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.context.Dependent;
import no.nav.k9.felles.exception.ManglerTilgangException;
import no.nav.k9.felles.integrasjon.saf.Journalposttype;
import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.k9.felles.integrasjon.saf.Tema;
import no.nav.k9.søknad.JsonUtils;
import no.nav.k9.søknad.Søknad;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.AktivitetspengerSøknadValidator;
import no.nav.ung.domenetjenester.arkiv.JournalpostInfo;
import no.nav.ung.kodeverk.Fagsystem;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.Saksnummer;

import java.util.Optional;

import static no.nav.ung.ytelse.aktivitetspenger.papirsøknad.PapirsøknadAvvistException.Årsak.KONFLIKT;
import static no.nav.ung.ytelse.aktivitetspenger.papirsøknad.PapirsøknadAvvistException.Årsak.UGYLDIG;

/**
 * Kontroller av den skannede papirsøknaden før den vises, journalføres eller kobles til en registrert søknad.
 */
@Dependent
public class PapirsøknadJournalpostKontroll {

    /**
     * Har journalposten bruker, må det være søkeren. Skannede journalposter mangler ofte bruker, og da får kallet gå videre.
     */
    public void verifiserEier(JournalpostInfo journalpost, AktørId søker) {
        Optional<AktørId> bruker = journalpost.getAktørId();
        if (bruker.isPresent() && !bruker.get().equals(søker)) {
            throw new ManglerTilgangException("UNG-PAPIR-01", "Journalpost " + journalpost.getJournalpostId() + " tilhører ikke søkeren.");
        }
    }

    /**
     * @return {@code false} hvis papirsøknaden er inngående og har status {@code MOTTATT}, og {@code true} hvis den
     * allerede er journalført mot den samme saken. Journalposter som er journalført et annet sted, kontrolleres
     * av {@link #validerIkkeJournalførMotAnnenSak} før de knyttes til saken.
     */
    public boolean erAlleredeJournalførtMotSaken(JournalpostInfo original, Saksnummer saksnummer) {
        if (!Journalposttype.I.name().equals(original.getType())) {
            throw new PapirsøknadAvvistException(KONFLIKT, "Journalpost " + original.getJournalpostId() + " er ikke inngående.");
        }
        if (original.getJournalstatus() == Journalstatus.MOTTATT) {
            return false;
        }
        if (original.getJournalstatus() != Journalstatus.JOURNALFOERT) {
            throw new PapirsøknadAvvistException(KONFLIKT, "Journalpost " + original.getJournalpostId()
                + " har status " + original.getJournalstatus() + " og kan ikke journalføres mot sak " + saksnummer.getVerdi() + ".");
        }
        return erJournalførtMotSaken(original, saksnummer);
    }


    public void validerIkkeJournalførMotAnnenSak(JournalpostInfo original, Saksnummer saksnummer) {
        if (erJournalførtMotAnnenUngSak(original, saksnummer)) {
            String melding = "Journalpost " + original.getJournalpostId() + " har status " + original.getJournalstatus()
                + " og kan ikke journalføres mot sak " + saksnummer.getVerdi() + "."
                + " Den er journalført mot sak " + original.getFagsakId().orElseThrow() + ".";
            throw new PapirsøknadAvvistException(KONFLIKT, melding);
        }
    }

    public void verifiserJournalførtMotSaken(JournalpostInfo original, Saksnummer saksnummer) {
        if (!erJournalførtMotSaken(original, saksnummer)) {
            throw new PapirsøknadAvvistException(UGYLDIG, "Papirsøknaden i journalpost " + original.getJournalpostId()
                + " er ikke journalført mot sak " + saksnummer.getVerdi() + ". Journalfør papirsøknaden først.");
        }
    }

    public void verifiserStrukturertSøknad(JournalpostInfo journalpost, AktørId søker, Saksnummer saksnummer,
                                          AktivitetspengerPapirsøknad papirsøknad) {
        if (journalpost.getAktørId().filter(søker::equals).isEmpty()
            || !erJournalførtIUngSak(journalpost)
            || journalpost.getFagsakId().filter(saksnummer.getVerdi()::equals).isEmpty()
            || !Journalposttype.I.name().equals(journalpost.getType())
            || journalpost.getTema() != Tema.AVP
            || !Brevkode.AKTIVITETSPENGER_SOKNAD.getOffisiellKode().equals(journalpost.getBrevkode())
            || (journalpost.getJournalstatus() != Journalstatus.MOTTATT && journalpost.getJournalstatus() != Journalstatus.JOURNALFOERT)) {
            throw new PapirsøknadAvvistException(KONFLIKT, "Journalposten kan ikke brukes til å gjenoppta denne papirsøknaden. Kontroller eier, sak og journalstatus.");
        }

        try {
            Søknad arkivert = JsonUtils.fromString(journalpost.getStrukturertPayload(), Søknad.class);
            var forventet = AktivitetspengerPapirsøknadMapper.tilSøknad(papirsøknad, arkivert.getSøknadId());
            if (arkivert.getSøknadId() == null
                || !new AktivitetspengerSøknadValidator().valider(arkivert).isEmpty()
                || !JsonUtils.toString(forventet).equals(JsonUtils.toString(arkivert))) {
                throw new IllegalArgumentException("Avvik i arkivert søknad");
            }
        } catch (RuntimeException e) {
            // Parserfeil kan inneholde personopplysninger. Ikke viderefør dem til svar eller logger.
            throw new PapirsøknadAvvistException(KONFLIKT, "Arkivert søknad mangler, er ugyldig eller avviker fra opplysningene i forespørselen.");
        }
    }

    private static boolean erJournalførtMotSaken(JournalpostInfo journalpost, Saksnummer saksnummer) {
        return journalpost.getJournalstatus() == Journalstatus.JOURNALFOERT
            && erJournalførtIUngSak(journalpost)
            && journalpost.getFagsakId().filter(saksnummer.getVerdi()::equals).isPresent();
    }


    private static boolean erJournalførtMotAnnenUngSak(JournalpostInfo journalpost, Saksnummer saksnummer) {
        return journalpost.getJournalstatus() == Journalstatus.JOURNALFOERT
            && erJournalførtIUngSak(journalpost)
            && journalpost.getFagsakId().filter(it -> !it.equals(saksnummer.getVerdi())).isPresent();
    }


    private static boolean erJournalførtIUngSak(JournalpostInfo journalpost) {
        return journalpost.getFagsakSystem().filter(Fagsystem.UNG_SAK.getOffisiellKode()::equals).isPresent()
            && journalpost.getFagsakId().isPresent();
    }


}
