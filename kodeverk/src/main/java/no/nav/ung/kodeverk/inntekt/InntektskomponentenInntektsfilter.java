package no.nav.ung.kodeverk.inntekt;

import com.fasterxml.jackson.annotation.JsonValue;
import no.nav.ung.kodeverk.api.Kodeverdi;

import java.util.LinkedHashMap;
import java.util.Map;

public enum InntektskomponentenInntektsfilter implements Kodeverdi {

    UNG("Ung", "Ung", "Ung"),
    AKTIVITETSPENGER("Aktivitetspenger", "Aktivitetspenger", "Aktivitetspenger");

    private final String navn;
    private final String offisiellKode;
    private final String formål;

    private static final Map<String, InntektskomponentenInntektsfilter> KODER_OFFISIELLE = new LinkedHashMap<>();


    InntektskomponentenInntektsfilter(String navn, String offisiellKode, String formål) {
        this.navn = navn;
        this.offisiellKode = offisiellKode;
        this.formål = formål;
    }


    public static InntektskomponentenInntektsfilter fraOffisiellKode(final String kode)  {
        if (kode == null) {
            return null;
        }
        var ad = KODER_OFFISIELLE.get(kode);
        if (ad == null) {
            throw new IllegalArgumentException("Ukjent Inntektsfilter: " + kode);
        }
        return ad;
    }

    public static InntektskomponentenInntektsfilter fraKode(String kode) {
        return kode != null ? InntektskomponentenInntektsfilter.valueOf(kode) : null;
    }

    @Override
    public String getNavn() {
        return navn;
    }

    @Override
    public String getKodeverk() {
        return "INNTEKT_FILTER";
    }

    @Override
    @JsonValue
    public String getKode() {
        return name();
    }

    @Override
    public String getOffisiellKode() {
        return offisiellKode;
    }

    public String getFormål() {
        return formål;
    }


    static {
        for (var v : values()) {
            if (KODER_OFFISIELLE.putIfAbsent(v.offisiellKode, v) != null) {
                throw new IllegalArgumentException("Duplikat : " + v.offisiellKode);
            }
        }
    }


}
