package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.context.Dependent;
import no.nav.ung.domenetjenester.arkiv.JournalpostInfo;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.Saksnummer;

/**
 * Kontroller av den skannede originalen før den vises, journalføres eller kobles til en registrert søknad.
 * <p>
 * Metodene kalles med {@link JournalpostInfo} fra {@code ArkivTjeneste.hentJournalpostInfo}, som har bruker
 * ({@code getAktørId}), sak ({@code getFagsakSystem}, {@code getFagsakId}), {@code getJournalstatus} og
 * {@code getType} ({@code I}, {@code U} eller {@code N}).
 */
@Dependent
public class PapirsøknadJournalpostKontroll {

    /**
     * Har journalposten bruker, må det være søkeren. Uten bruker på journalposten får kallet gå videre.
     * Ellers {@code ManglerTilgangException} (403).
     */
    public void verifiserEier(JournalpostInfo journalpost, AktørId søker) {
        // TODO rød sone (B5, E1): eiersjekk
        throw new UnsupportedOperationException("Ikke implementert: eiersjekk av journalpost");
    }

    /**
     * Avgjør om originalen kan journalføres mot saken.
     *
     * @return {@code false} hvis originalen er inngående med status {@code MOTTATT}, og {@code true} hvis den
     * allerede er journalført mot den samme saken i ung-sak. Ellers {@link PapirsøknadAvvistException} med
     * årsak {@code KONFLIKT} (409). Meldingen skal vise saksnummeret originalen er journalført mot.
     */
    public boolean erAlleredeJournalførtMotSaken(JournalpostInfo original, Saksnummer saksnummer) {
        // TODO rød sone (E1, B4): kontroll av originalen før journalføring
        throw new UnsupportedOperationException("Ikke implementert: kontroll av original før journalføring");
    }

    /**
     * Originalen må være journalført mot saken før søknaden registreres.
     * Ellers {@link PapirsøknadAvvistException} med årsak {@code UGYLDIG} (400).
     */
    public void verifiserJournalførtMotSaken(JournalpostInfo original, Saksnummer saksnummer) {
        // TODO rød sone: originalen er journalført mot saken
        throw new UnsupportedOperationException("Ikke implementert: kontroll av at originalen er journalført mot saken");
    }
}
