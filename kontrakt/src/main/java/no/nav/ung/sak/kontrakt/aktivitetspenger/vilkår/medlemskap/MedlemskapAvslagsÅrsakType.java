package no.nav.ung.sak.kontrakt.aktivitetspenger.vilkår.medlemskap;

public enum MedlemskapAvslagsÅrsakType {
    SØKER_MANGLER_FORUTGÅENDE_MEDLEMSKAP("Søker oppfyller ikke krav om forutgående medlemskap.");

    private final String beskrivelse;

    MedlemskapAvslagsÅrsakType(String beskrivelse) {
        this.beskrivelse = beskrivelse;
    }

    public String getBeskrivelse() {
        return beskrivelse;
    }
}
