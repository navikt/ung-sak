package no.nav.ung.kodeverk.behandling.aksjonspunkt;

import com.fasterxml.jackson.annotation.JsonValue;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.api.Kodeverdi;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static no.nav.ung.kodeverk.behandling.aksjonspunkt.Ventekategori.*;

public enum Venteårsak implements Kodeverdi {

    UDEFINERT("-", "Ikke definert", false, null, Ytelsetyper.UNG_OG_AVP),

    AVV_DOK("AVV_DOK", "Annen dokumentasjon", true, AVVENTER_SØKER, Ytelsetyper.UNG_OG_AVP),
    FOR_TIDLIG_SOKNAD("FOR_TIDLIG_SOKNAD", "Venter pga for tidlig søknad", false, AVVENTER_ANNET_IKKE_SAKSBEHANDLINGSTID, Ytelsetyper.UNG_OG_AVP),
    VENT_INNTEKT_RAPPORTERINGSFRIST("VENT_INNTEKT_RAPPORTERINGSFRIST", "Inntekt rapporteringsfrist", false, AVVENTER_ARBEIDSGIVER, Ytelsetyper.UNG_OG_AVP),
    VENT_TIDLIGERE_BEHANDLING("VENT_TIDLIGERE_BEHANDLING", "Venter på iverksettelse av en tidligere behandling i denne saken", false, AVVENTER_ANNET, Ytelsetyper.UNG_OG_AVP),
    VENTER_SVAR_TEAMS("VENTER_SVAR_TEAMS", "Sak meldt i porten, venter på svar", true, AVVENTER_TEKNISK_FEIL, Ytelsetyper.UNG_OG_AVP),
    ANNET("ANNET", "Annet", true, AVVENTER_ANNET, Ytelsetyper.UNG_OG_AVP),  //TODO?
    VENT_OPPL_MEDLEMSKAP_UTLAND("VENT_OPPL_MEDLEMSKAP_UTLAND", "Venter på opplysninger om medlemskap/arbeid utenfor Norge", true, AVVENTER_ANNET, Ytelsetyper.AVP),

    VENT_ØKONOMI("VENT_ØKONOMI", "Venter på økonomiløsningen", false, AVVENTER_ANNET, Ytelsetyper.UNG_OG_AVP),
    VENT_TILBAKEKREVING("VENT_TILBAKEKREVING", "Venter på tilbakekrevingsbehandling", true, AVVENTER_ANNET, Ytelsetyper.UNG_OG_AVP),

    VENTER_PÅ_ETTERLYST_INNTEKT_UTTALELSE("VENTER_ETTERLYS_INNTEKT_UTTALELSE", "Venter på svar fra deltaker om avvik i registerinntekt", false, AVVENTER_SØKER, Ytelsetyper.UNG_OG_AVP),
    VENTER_BEKREFTELSE_ENDRET_UNGDOMSPROGRAMPERIODE("VENTER_BEKREFT_ENDRET_UNGDOMSPROGRAMPERIODE", "Venter på svar fra deltaker om endring i ungdomsprogramperiode", false, AVVENTER_SØKER, Ytelsetyper.UNG_OG_AVP),
    VENTER_PÅ_ETTERLYST_BOSTEDUTTALELSE("VENTER_ETTERLYS_BOSTEDUTTALELSE", "Venter på svar fra bruker om bostedavklaring", false, AVVENTER_SØKER, Ytelsetyper.UNG_OG_AVP),
    VENTER_PÅ_ETTERLYST_BISTANDUTTALELSE("VENTER_ETTERLYS_BISTANDUTTALELSE", "Venter på svar fra bruker om bistandsavklaring", false, AVVENTER_SØKER, Ytelsetyper.UNG_OG_AVP),
    VENTER_PÅ_ETTERLYST_AKTIVITETUTTALELSE("VENTER_ETTERLYS_AKTIVITETUTTALELSE", "Venter på svar fra bruker om aktivitetsavklaring", false, AVVENTER_SØKER, Ytelsetyper.UNG_OG_AVP),
    VENTER_PÅ_ETTERLYST_LIVSOPPHOLDSYTELSEUTTALELSE("VENTER_ETTERLYS_LIVSOPPHOLDUTTALELSE", "Venter på svar fra bruker om avklaring av andre livsoppholdsytelser", false, AVVENTER_SØKER, Ytelsetyper.UNG_OG_AVP),

    OVERSENDT_KABAL("OVERSENDT_KABAL", "Venter på at behandling utføres av Klage- og ankeenheten", false, AVVENTER_ANNET, Ytelsetyper.UNG_OG_AVP),

    ;
    public static final String KODEVERK = "VENT_AARSAK";
    private static final Map<String, Venteårsak> KODER = new LinkedHashMap<>();

    private static final class Ytelsetyper {
        private static final Set<FagsakYtelseType> UNG_OG_AVP = Set.of(FagsakYtelseType.UNGDOMSYTELSE, FagsakYtelseType.AKTIVITETSPENGER);
        private static final Set<FagsakYtelseType> AVP = Set.of(FagsakYtelseType.AKTIVITETSPENGER);
    }

    static {
        for (var v : values()) {
            if (KODER.putIfAbsent(v.kode, v) != null) {
                throw new IllegalArgumentException("Duplikat : " + v.kode);
            }
        }
    }

    private String navn;

    private boolean kanVelgesIGui;

    private String kode;

    private Ventekategori ventekategori;

    private final Set<FagsakYtelseType> ytelseTyper;

    private Venteårsak(String kode, String navn, boolean kanVelgesIGui, Ventekategori ventekategori, Set<FagsakYtelseType> ytelseTyper) {
        this.kode = kode;
        this.navn = navn;
        this.kanVelgesIGui = kanVelgesIGui;
        this.ventekategori = ventekategori;
        this.ytelseTyper = ytelseTyper;
    }

    public static Venteårsak fraKode(final String kode, boolean feilHvisUkjent) {
        if (kode == null) {
            return null;
        }
        var ad = KODER.get(kode);
        if (ad == null && feilHvisUkjent) {
            throw new IllegalArgumentException("Ukjent Venteårsak: " + kode);
        } else if (ad == null) {
            return UDEFINERT;
        }
        return ad;
    }

    public static Map<String, Venteårsak> kodeMap() {
        return Collections.unmodifiableMap(KODER);
    }

    public static void main(String[] args) {
        System.out.println(KODER.keySet().stream().map(a -> "\"" + a + "\"").collect(Collectors.toList()));
    }

    @Override
    public String getNavn() {
        return navn;
    }

    public boolean getKanVelgesIGui() {
        return this.kanVelgesIGui;
    }

    @JsonValue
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

    public Ventekategori getVentekategori() {
        return ventekategori;
    }

    public Set<FagsakYtelseType> getYtelseTyper() {
        return ytelseTyper;
    }
}
