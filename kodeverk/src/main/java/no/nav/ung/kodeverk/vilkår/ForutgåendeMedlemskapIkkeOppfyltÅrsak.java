package no.nav.ung.kodeverk.vilkår;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Optional;

public enum ForutgåendeMedlemskapIkkeOppfyltÅrsak implements IkkeOppfyltDetaljertÅrsak {

    SØKER_MANGLER_FORUTGÅENDE_MEDLEMSKAP(Avslagsårsak.SØKER_MANGLER_FORUTGÅENDE_MEDLEMSKAP, false),
    ;

    private final Avslagsårsak avslagsårsak;
    private final boolean kreverFritekst;

    ForutgåendeMedlemskapIkkeOppfyltÅrsak(Avslagsårsak avslagsårsak, boolean kreverFritekst) {
        this.avslagsårsak = avslagsårsak;
        this.kreverFritekst = kreverFritekst;
    }

    @Override
    public Optional<Avslagsårsak> avslagsårsak() {
        return Optional.ofNullable(avslagsårsak);
    }

    @Override
    public boolean kreverFritekst() {
        return kreverFritekst;
    }

    public static ForutgåendeMedlemskapIkkeOppfyltÅrsak fraKode(String kode) {
        if (kode == null) {
            return null;
        }
        try {
            return valueOf(kode);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Ukjent ForutgåendeMedlemskapIkkeOppfyltÅrsak: " + kode, e);
        }
    }

    @JsonValue
    @Override
    public String getKode() {
        return name();
    }
}
