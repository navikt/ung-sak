package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

public class PapirsøknadValideringsfeil extends RuntimeException {

    private final boolean konflikt;

    public PapirsøknadValideringsfeil(String melding, boolean konflikt) {
        super(melding);
        this.konflikt = konflikt;
    }

    public boolean erKonflikt() {
        return konflikt;
    }
}
