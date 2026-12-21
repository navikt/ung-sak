package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import no.nav.ung.sak.typer.Saksnummer;

/**
 * Meldingen sendes til den som registrerer papirsøknaden, og skal aldri inneholde fnr.
 */
public class PapirsøknadAvvistException extends RuntimeException {

    public enum Årsak {
        UGYLDIG,
        KONFLIKT,
        IKKE_TILGJENGELIG,
        TEKNISK_FEIL
    }

    private final Årsak årsak;
    private final Saksnummer saksnummer;

    public PapirsøknadAvvistException(Årsak årsak, String melding) {
        this(årsak, melding, null, null);
    }

    public PapirsøknadAvvistException(Årsak årsak, String melding, Saksnummer saksnummer) {
        this(årsak, melding, saksnummer, null);
    }

    public PapirsøknadAvvistException(Årsak årsak, String melding, Saksnummer saksnummer, Throwable cause) {
        super(melding, cause);
        this.årsak = årsak;
        this.saksnummer = saksnummer;
    }

    public Årsak getÅrsak() {
        return årsak;
    }

    public Saksnummer getSaksnummer() {
        return saksnummer;
    }
}
