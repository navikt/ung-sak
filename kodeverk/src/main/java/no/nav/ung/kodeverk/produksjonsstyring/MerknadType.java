package no.nav.ung.kodeverk.produksjonsstyring;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import no.nav.ung.kodeverk.api.Kodeverdi;

import java.util.LinkedHashMap;
import java.util.Map;

public enum MerknadType implements Kodeverdi {
    HASTESAK("HASTESAK", "Hastesak", MerknadPlassering.BEHANDLING),
    UTENLANDSSAK("UTENLANDSSAK", "Utenlandssak", MerknadPlassering.FAGSAK);

    public static final String KODEVERK = "BEHANDLING_MERKNAD";

    private static final Map<String, MerknadType> KODER = new LinkedHashMap<>();

    static {
        for (var v : values()) {
            if (KODER.putIfAbsent(v.kode, v) != null) {
                throw new IllegalArgumentException("Duplikat : " + v.kode);
            }
        }
    }

    @JsonValue
    private final String kode;
    private final String navn;
    private final MerknadPlassering plassering;

    MerknadType(String kode, String navn, MerknadPlassering plassering) {
        this.kode = kode;
        this.navn = navn;
        this.plassering = plassering;
    }

    @JsonCreator
    public static MerknadType fraKode(final String kode) {
        if (kode == null) {
            return null;
        }
        var ad = KODER.get(kode);
        if (ad == null) {
            throw new IllegalArgumentException("Ukjent MerknadType: " + kode);
        }
        return ad;
    }

    @Override
    public String getKode() {
        return kode;
    }

    @Override
    public String getOffisiellKode() {
        return getKode();
    }

    @Override
    public String getKodeverk() {
        return KODEVERK;
    }

    @Override
    public String getNavn() {
        return navn;
    }

    public MerknadPlassering getPlassering() {
        return plassering;
    }
}
