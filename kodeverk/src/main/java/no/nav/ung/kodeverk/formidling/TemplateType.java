package no.nav.ung.kodeverk.formidling;

/**
 * Pdfgen mal filer
 */
public enum TemplateType {
    INNVILGELSE("innvilgelse", "ungdomsprogramytelse", "Førstegangsinnvilgelse"),
    ENDRING_INNTEKT("endring_inntekt", "ungdomsprogramytelse", "Endring av inntekt"),
    ENDRING_INNTEKT_UTEN_REDUKSJON("endring_inntekt_uten_reduksjon", "ungdomsprogramytelse", "Endring av inntekt"),
    ENDRING_HØY_SATS("endring_høy_sats", "ungdomsprogramytelse", "Endring til høy sats"),
    ENDRING_BARNETILLEGG("endring_barnetillegg", "ungdomsprogramytelse", "Endring pga barnetillegg"),
    MANUELT_VEDTAKSBREV("manuelt_vedtaksbrev", "ungdomsprogramytelse", "Manuelt vedtaksbrev"),
    OPPHØR("opphør", "ungdomsprogramytelse", "Opphør av ungdomsprogramytelse"),
    OPPHOR_VED_MAKSDATO("opphør_ved_maksdato", "ungdomsprogramytelse", "Opphør ved maksdato"),
    OPPHOR_OPPHEVET("opphør_opphevet", "ungdomsprogramytelse", "Opphør opphevet"),
    ENDRING_PROGRAMPERIODE("endring_programperiode", "ungdomsprogramytelse","Endring av programperiode"),
    FORLENGET_PERIODE("forlenget_periode", "ungdomsprogramytelse", "Forlenget periode"),
    GENERELT_FRITEKSTBREV("generelt_fritekstbrev", "ungdomsprogramytelse", "Generelt fritekstbrev"),

    //TODO finne bedre måte å skille ytelsene på
    AKTIVITETSPENGER_INNVILGELSE("innvilgelse", "aktivitetspenger", "Førstegangsinnvilgelse"),
    AKTIVITETSPENGER_AVSLAG_INNGANG("avslag_inngang", "aktivitetspenger", "Avslag inngangsvilkår"),
    AKTIVITETSPENGER_ENDRING_HØY_SATS("endring_høy_sats", "aktivitetspenger", "Endring til høy sats"),
    AKTIVITETSPENGER_ENDRING_BARNETILLEGG("endring_barnetillegg", "aktivitetspenger", "Endring pga barnetillegg"),
    AKTIVITETSPENGER_ENDRING_INNTEKT("endring_inntekt", "aktivitetspenger", "Endring av inntekt"),
    AKTIVITETSPENGER_ENDRING_INNTEKT_UTEN_REDUKSJON("endring_inntekt_uten_reduksjon", "aktivitetspenger", "Endring av inntekt uten reduksjon"),
    AKTIVITETSPENGER_OPPHØR("opphør", "aktivitetspenger", "Opphør av aktivitetspenger"),
    AKTIVITETSPENGER_ENDRING_AVSLAG("endring_avslag", "aktivitetspenger", "Endring til ikke oppfylt periode"),
    AKTIVITETSPENGER_UENDRET("uendret", "aktivitetspenger", "Uendret vedtak"),
    AKTIVITETSPENGER_GENERELT_FRITEKSTBREV("generelt_fritekstbrev", "aktivitetspenger", "Generelt fritekstbrev"),
    AKTIVITETSPENGER_MANUELT_VEDTAKSBREV("manuelt_vedtaksbrev", "aktivitetspenger", "Manuelt vedtaksbrev"),

    KLAGE_AVVIST("avvist", "klage", "Avvist klage grunnet formkrav"),
    KLAGE_MEDHOLD("medhold", "klage", "Medhold i klage - omgjøres"),
    KLAGE_OVERSENDT("oversendt", "klage", "Klage oversendt til Klageinstansen"),

    ;

    final String path;
    final String dir;
    final String beskrivelse;

    TemplateType(String path, String dir, String beskrivelse) {
        this.path = path;
        this.dir = dir;
        this.beskrivelse = beskrivelse;
    }

    public String getPath() {
        return path;
    }

    public String getDir() {
        return dir;
    }

    public String getBeskrivelse() {
        return beskrivelse;
    }
}
