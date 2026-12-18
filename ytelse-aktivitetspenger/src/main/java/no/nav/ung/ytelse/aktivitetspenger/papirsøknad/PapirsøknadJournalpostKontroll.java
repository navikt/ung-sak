package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.context.Dependent;
import no.nav.k9.felles.exception.ManglerTilgangException;
import no.nav.k9.felles.integrasjon.saf.Journalposttype;
import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.ung.domenetjenester.arkiv.JournalpostInfo;
import no.nav.ung.kodeverk.Fagsystem;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.Saksnummer;

import java.util.Optional;

import static no.nav.ung.ytelse.aktivitetspenger.papirsøknad.PapirsøknadAvvistException.Årsak.KONFLIKT;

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
     * allerede er journalført mot den samme saken. Alt annet gir konflikt, siden {@code TilJournalføringTjeneste}
     * ellers ville overskrevet bruker og sak på journalposten.
     */
    public boolean erAlleredeJournalførtMotSaken(JournalpostInfo original, Optional<Saksnummer> saksnummer) {
        if (!Journalposttype.I.name().equals(original.getType())) {
            throw new PapirsøknadAvvistException(KONFLIKT, "Journalpost " + original.getJournalpostId() + " er ikke inngående.");
        }
        if (original.getJournalstatus() == Journalstatus.MOTTATT) {
            return false;
        }
        if (original.getJournalstatus() == Journalstatus.JOURNALFOERT
            && erJournalførtIUngSak(original)
            && saksnummer.map(Saksnummer::getVerdi).equals(original.getFagsakId())) {
            return true;
        }
        String melding = "Journalpost " + original.getJournalpostId() + " har status " + original.getJournalstatus()
            + " og kan ikke brukes i denne papirsøknaden.";
        if (erJournalførtIUngSak(original)) {
            melding += " Den er journalført mot sak " + original.getFagsakId().orElseThrow() + ".";
        } else if (original.getFagsakId().isPresent()) {
            melding += " Den er journalført mot en sak i et annet fagsystem.";
        }
        throw new PapirsøknadAvvistException(KONFLIKT, melding);
    }

    private static boolean erJournalførtIUngSak(JournalpostInfo journalpost) {
        return journalpost.getFagsakSystem().filter(Fagsystem.UNG_SAK.getOffisiellKode()::equals).isPresent()
            && journalpost.getFagsakId().isPresent();
    }
}
