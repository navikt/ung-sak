package no.nav.ung.kodeverk.varsel;

import com.fasterxml.jackson.annotation.JsonValue;
import no.nav.ung.kodeverk.LegacyKodeverdiJsonValue;
import no.nav.ung.kodeverk.api.Kodeverdi;
import no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon;
import no.nav.ung.kodeverk.behandling.aksjonspunkt.Venteårsak;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon.AUTO_SATT_PÅ_VENT_ETTERLYST_AKTIVITETUTTALELSE;
import static no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon.AUTO_SATT_PÅ_VENT_ETTERLYST_BISTANDUTTALELSE;
import static no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon.AUTO_SATT_PÅ_VENT_ETTERLYST_LIVSOPPHOLDSYTELSEUTTALELSE;
import static no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon.AUTO_SATT_PÅ_VENT_ETTERLYST_BOSTEDUTTALELSE;
import static no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon.AUTO_SATT_PÅ_VENT_ETTERLYST_INNTEKTUTTALELSE;
import static no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon.AUTO_SATT_PÅ_VENT_REVURDERING;
import static no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon.VURDER_FAKTA_OM_AKTIVITET;
import static no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon.VURDER_FAKTA_OM_ANDRE_LIVSOPPHOLDSYTELSER;
import static no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon.VURDER_FAKTA_OM_BISTAND;
import static no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon.VURDER_FAKTA_OM_BOSTED;

@LegacyKodeverdiJsonValue // Serialiserast som kode string i default object mapper
public enum EtterlysningType implements Kodeverdi {

    UTTALELSE_KONTROLL_INNTEKT("UTTALELSE_KONTROLL_INNTEKT", "Svar på varsel: Avvik i registerinntekt"),
    UTTALELSE_ENDRET_STARTDATO("UTTALELSE_ENDRET_STARTDATO", "Svar på varsel: Endret startdato"),
    UTTALELSE_ENDRET_SLUTTDATO("UTTALELSE_ENDRET_SLUTTDATO", "Svar på varsel: Endret sluttdato"),
    UTTALELSE_ENDRET_PERIODE("UTTALELSE_ENDRET_PERIODE", "Svar på varsel: Endret programperiode"),
    UTTALELSE_OPPHOR_VED_MAKSDATO("UTTALELSE_OPPHOR_VED_MAKSDATO", "Svar på varsel: Opphør ved maksdato"),
    UTTALELSE_BOSTED("UTTALELSE_BOSTED", "Svar på varsel: Bostedavklaring"),
    UTTALELSE_BISTAND("UTTALELSE_BISTAND", "Svar på varsel: Bistandsavklaring"),
    UTTALELSE_AKTIVITET("UTTALELSE_AKTIVITET", "Svar på varsel: Aktivitetsavklaring"),
    UTTALELSE_ANDRE_LIVSOPPHOLDSYTELSER("UTTALELSE_ANDRE_LIVSOPPHOLDSYTELSER", "Svar på varsel: Avklaring av andre livsoppholdsytelser"),

    ;

    @JsonValue
    private final String kode;
    private final String navn;


    private static final Map<String, EtterlysningType> KODER = new LinkedHashMap<>();

    static {
        for (var v : values()) {
            if (KODER.putIfAbsent(v.kode, v) != null) {
                throw new IllegalArgumentException("Duplikat : " + v.kode);
            }
        }
    }


    EtterlysningType(String kode, String navn) {
        this.kode = kode;
        this.navn = navn;
    }

    public static EtterlysningType fraKode(String kode) {
        var ad = KODER.get(kode);
        if (ad == null) {
            throw new IllegalArgumentException("Ukjent EtterlysningType: " + kode);
        }
        return ad;
    }

    @Override
    public String getKode() {
        return kode;
    }

    @Override
    public String getOffisiellKode() {
        return kode;
    }

    @Override
    public String getKodeverk() {
        return "ETTERLYSNING_TYPE";
    }

    @Override
    public String getNavn() {
        return navn;
    }

    public AksjonspunktDefinisjon tilAutopunktDefinisjon() {
        switch (this) {
            case UTTALELSE_KONTROLL_INNTEKT -> {
                return AUTO_SATT_PÅ_VENT_ETTERLYST_INNTEKTUTTALELSE;
            }
            case UTTALELSE_ENDRET_STARTDATO, UTTALELSE_ENDRET_SLUTTDATO, UTTALELSE_ENDRET_PERIODE, UTTALELSE_OPPHOR_VED_MAKSDATO -> {
                return AUTO_SATT_PÅ_VENT_REVURDERING;
            }
            case UTTALELSE_BOSTED -> {
                return AUTO_SATT_PÅ_VENT_ETTERLYST_BOSTEDUTTALELSE;
            }
            case UTTALELSE_BISTAND -> {
                return AUTO_SATT_PÅ_VENT_ETTERLYST_BISTANDUTTALELSE;
            }
            case UTTALELSE_AKTIVITET -> {
                return AUTO_SATT_PÅ_VENT_ETTERLYST_AKTIVITETUTTALELSE;
            }
            case UTTALELSE_ANDRE_LIVSOPPHOLDSYTELSER -> {
                return AUTO_SATT_PÅ_VENT_ETTERLYST_LIVSOPPHOLDSYTELSEUTTALELSE;
            }
            default -> throw new IllegalArgumentException("Ukjent etterlysningstype: " + this);
        }
    }

    public Optional<AksjonspunktDefinisjon> tilFaktaaksjonspunkt() {
        return switch (this) {
            case UTTALELSE_BOSTED -> Optional.of(VURDER_FAKTA_OM_BOSTED);
            case UTTALELSE_BISTAND -> Optional.of(VURDER_FAKTA_OM_BISTAND);
            case UTTALELSE_AKTIVITET -> Optional.of(VURDER_FAKTA_OM_AKTIVITET);
            case UTTALELSE_ANDRE_LIVSOPPHOLDSYTELSER -> Optional.of(VURDER_FAKTA_OM_ANDRE_LIVSOPPHOLDSYTELSER);
            default -> Optional.empty();
        };
    }

    public Venteårsak mapTilVenteårsak() {
        switch (this) {
            case UTTALELSE_KONTROLL_INNTEKT -> {
                return Venteårsak.VENTER_PÅ_ETTERLYST_INNTEKT_UTTALELSE;
            }
            case UTTALELSE_ENDRET_STARTDATO, UTTALELSE_ENDRET_SLUTTDATO, UTTALELSE_ENDRET_PERIODE, UTTALELSE_OPPHOR_VED_MAKSDATO -> {
                return Venteårsak.VENTER_BEKREFTELSE_ENDRET_UNGDOMSPROGRAMPERIODE;
            }
            case UTTALELSE_BOSTED -> {
                return Venteårsak.VENTER_PÅ_ETTERLYST_BOSTEDUTTALELSE;
            }
            case UTTALELSE_BISTAND -> {
                return Venteårsak.VENTER_PÅ_ETTERLYST_BISTANDUTTALELSE;
            }
            case UTTALELSE_AKTIVITET -> {
                return Venteårsak.VENTER_PÅ_ETTERLYST_AKTIVITETUTTALELSE;
            }
            case UTTALELSE_ANDRE_LIVSOPPHOLDSYTELSER -> {
                return Venteårsak.VENTER_PÅ_ETTERLYST_LIVSOPPHOLDSYTELSEUTTALELSE;
            }
            default -> throw new IllegalArgumentException("Ukjent etterlysningstype: " + this);
        }
    }

}
