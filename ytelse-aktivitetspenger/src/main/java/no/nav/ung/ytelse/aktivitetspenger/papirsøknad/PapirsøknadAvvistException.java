package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

/**
 * Meldingen sendes til den som registrerer papirsøknaden, og skal aldri inneholde fnr.
 */
public class PapirsøknadAvvistException extends RuntimeException {

    public enum Årsak {
        UGYLDIG,
        KONFLIKT,
        REGISTRERING_FEILET,
        IKKE_TILGJENGELIG
    }

    private final Årsak årsak;

    public PapirsøknadAvvistException(Årsak årsak, String melding) {
        super(melding);
        this.årsak = årsak;
    }

    public Årsak getÅrsak() {
        return årsak;
    }
}
