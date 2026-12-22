package no.nav.ung.ytelse.aktivitetspenger.formidling.innhold;

import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.ung.kodeverk.vilkår.*;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårResultatRepository;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.AndreLivsoppholdsytelserVurderingResultat;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.VilkårsvurderingResultat;
import no.nav.ung.sak.formidling.informasjonsbrev.innhold.MarkdownParser;
import no.nav.ung.sak.formidling.vedtak.resultat.DetaljertResultatTidslinje;
import no.nav.ung.sak.inngangsvilkår.avklaring.VilkårsavklaringMedVurdering;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.AvslåttAndreLivsoppholdsytelser;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.AvslåttAktivitet;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.AvslåttAktivitet.Aktivitetsårsak;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.AvslåttAndreLivsoppholdsytelser.Livsoppholdsårsak;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.AvslåttBistand;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.AvslåttBistand.Bistandsårsak;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.AvslåttBosted;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.AvslåttMedlemskap;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.AvslåttBosted.Bostedsårsak;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

// Beskrivelser av avslag og opphør er begge implementert vha ikkeOppfylteÅrsaker fra vilkårsvurdering.
// Gjenbruker derfor funksjonalitet på tvers av avslag- og opphørsbrev.
public class AvslåttVilkårBrevinnholdHjelper {

    public static final Set<VilkårType> VILKÅR_I_MALEN = EnumSet.of(
        VilkårType.BOSTEDSVILKÅR,
        VilkårType.BISTANDSVILKÅR,
        VilkårType.AKTIVITETSVILKÅR,
        VilkårType.ANDRE_LIVSOPPHOLDSYTELSER_VILKÅR,
        VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET
        );

    private AvslåttVilkårBrevinnholdHjelper() {
    }

    /**
     * Periodene der vilkåret både er avklart i behandlingen og avslått, per vilkårtype.
     * Vilkår uten slike perioder er utelatt.
     */
    public static Map<VilkårType, LocalDateTimeline<VilkårsavklaringMedVurdering>> avklarteAvslag(
        LocalDateTimeline<Map<VilkårType, VilkårsavklaringMedVurdering>> avklaringOgVurderingTidslinje,
        DetaljertResultatTidslinje resultatTidslinje) {

        Map<VilkårType, LocalDateTimeline<VilkårsavklaringMedVurdering>> avklarteAvslag = new EnumMap<>(VilkårType.class);
        for (var vilkårType : VilkårsavklaringÅrsaker.alle().keySet()) {
            var avklartOgAvslått = avklaringOgVurderingTidslinje
                .mapValue(it -> it.get(vilkårType))
                .filterValue(it -> it != null && it.harVilkårsAvklaring())
                .intersection(resultatTidslinje.avslåttTidslinjeForVilkår(vilkårType))
                .compress();
            if (!avklartOgAvslått.isEmpty()) {
                avklarteAvslag.put(vilkårType, avklartOgAvslått);
            }
        }
        return avklarteAvslag;
    }

    public static AvslåttBosted lagAvslåttBosted(AvslåttVurdering avslag) {
        if (avslag == null) {
            return null;
        }
        var vurdering = avslag.vurdering();
        var årsak = årsakFra(vurdering, BostedsvilkårIkkeOppfyltÅrsak.class);
        var brevårsak = switch (årsak) {
            case IKKE_BOSATTADRESSE_I_TRONDHEIM -> Bostedsårsak.YTELSE_IKKE_TILGJENGELIG_PÅ_BOSTED;
            case STUDIE_ELLER_ARBEIDSSTED_UTENFOR_TRONDHEIM -> Bostedsårsak.YTELSE_IKKE_PÅ_ARBEIDSSTED_STUDIESTED;
            case ANNET -> Bostedsårsak.ANNEN_ÅRSAK;
            case AVKORTET, UDEFINERT -> throw utenBrevtekst(årsak);
        };
        return new AvslåttBosted(brevårsak, fritekstFra(vurdering, årsak), avslag.periode());
    }

    public static AvslåttBistand lagAvslåttBistand(AvslåttVurdering avslag) {
        if (avslag == null) {
            return null;
        }
        var vurdering = avslag.vurdering();
        var årsak = årsakFra(vurdering, BistandsvilkårIkkeOppfyltÅrsak.class);
        var brevårsak = switch (årsak) {
            case KOMMET_I_ARBEID -> Bistandsårsak.KOMMET_I_ARBEID;
            case KOMMET_I_UTDANNING -> Bistandsårsak.KOMMET_I_UTDANNING;
            case ANNET -> Bistandsårsak.ANNEN_ÅRSAK;
            case AVKORTET, UDEFINERT -> throw utenBrevtekst(årsak);
        };
        return new AvslåttBistand(brevårsak, fritekstFra(vurdering, årsak), avslag.periode());
    }

    public static AvslåttAktivitet lagAvslåttAktivitet(AvslåttVurdering avslag) {
        if (avslag == null) {
            return null;
        }
        var vurdering = avslag.vurdering();
        var årsak = årsakFra(vurdering, AktivitetsvilkåretIkkeOppfyltÅrsak.class);
        var brevårsak = switch (årsak) {
            case FRAVÆR_FRA_PLANLAGT_AKTIVITET -> Aktivitetsårsak.FRAVÆR_FRA_PLANLAGT_AKTIVITET;
            case AVSTÅR_FRA_TILBUD_OM_ARBEID_UTEN_RIMELIG_GRUNN -> Aktivitetsårsak.AVSTÅR_FRA_TILBUD_OM_ARBEID_UTEN_RIMELIG_GRUNN;
            case ANNET -> Aktivitetsårsak.ANNEN_ÅRSAK;
            case AVKORTET, UDEFINERT -> throw utenBrevtekst(årsak);
        };
        return new AvslåttAktivitet(brevårsak, fritekstFra(vurdering, årsak), avslag.periode());
    }

    public static AvslåttAndreLivsoppholdsytelser lagAvslåttPgaAndreLivsoppholdsytelser(AvslåttVurdering avslag) {
        if (avslag == null) {
            return null;
        }
        var vurdering = avslag.vurdering();
        var årsak = årsakFra(vurdering, AndreLivsoppholdsytelserIkkeOppfyltÅrsak.class);
        var brevårsak = switch (årsak) {
            case MOTTAR_ARBEIDSAVKLARINGSPENGER -> Livsoppholdsårsak.MOTTAR_ARBEIDSAVKLARINGSPENGER;
            case MOTTAR_TILTAKSPENGER -> Livsoppholdsårsak.MOTTAR_TILTAKSPENGER;
            case MOTTAR_KVALIFISERINGSSTØNAD -> Livsoppholdsårsak.MOTTAR_KVALIFISERINGSSTØNAD;
            case MOTTAR_DAGPENGER -> Livsoppholdsårsak.MOTTAR_DAGPENGER;
            case MOTTAR_FORELDREPENGER -> Livsoppholdsårsak.MOTTAR_FORELDREPENGER;
            case MOTTAR_SVANGERSKAPSPENGER -> Livsoppholdsårsak.MOTTAR_SVANGERSKAPSPENGER;
            case MOTTAR_UFØRETRYGD -> Livsoppholdsårsak.MOTTAR_UFØRETRYGD;
            case MOTTAR_INTRODUKSJONSSTØNAD -> Livsoppholdsårsak.MOTTAR_INTRODUKSJONSSTØNAD;
            case MOTTAR_BARNEPENSJON -> Livsoppholdsårsak.MOTTAR_BARNEPENSJON;
            case MOTTAR_ANNEN_YTELSE -> Livsoppholdsårsak.MOTTAR_ANNEN_YTELSE;
            case AVKORTET, UDEFINERT -> throw utenBrevtekst(årsak);
        };

        var fritekstBrev = fritekstFra(vurdering, årsak);
        var ytelseNavnFraVurdering = vurdering instanceof AndreLivsoppholdsytelserVurderingResultat livsopphold ? livsopphold.ytelseNavn() : null;
        var ytelseNavn = brevårsak == Livsoppholdsårsak.MOTTAR_ANNEN_YTELSE && ytelseNavnFraVurdering != null ? ytelseNavnFraVurdering : brevårsak.getYtelseNavn();
        return new AvslåttAndreLivsoppholdsytelser(brevårsak, ytelseNavn, fritekstBrev, avslag.periode());
    }

    public static AvslåttMedlemskap lagAvslåttMedlemskap(VilkårResultatRepository vilkårResultatRepository,
                                                         Behandling behandling,
                                                         LocalDateTimeline<Boolean> avslagsperiode) {
        var forutgåendeMedlemskapPeriode = vilkårResultatRepository.hent(behandling.getId())
            .getVilkårTimeline(VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET)
            .intersection(avslagsperiode);

        var fritekster = forutgåendeMedlemskapPeriode
            .stream()
            .map(it -> it.getValue().getFritekstVurderingBrev())
            .filter(Objects::nonNull)
            .distinct()
            .toList();

        if (fritekster.isEmpty()) {
            throw new IllegalStateException("Mangler fritekst i brev for avslått " + VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET + ", behandlingId: " + behandling.getId());
        }
        if (fritekster.size() > 1) {
            throw new IllegalStateException("Forventer kun én fritekst for " + VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET + ", men fant " + fritekster.size());
        }
        return new AvslåttMedlemskap(
            forutgåendeMedlemskapPeriode.getMinLocalDate(),
            MarkdownParser.markdownTilHtml(fritekster.getFirst())
        );
    }

    private static <T extends IkkeOppfyltDetaljertÅrsak> T årsakFra(VilkårsvurderingResultat vurdering, Class<T> årsakstype) {
        var årsak = vurdering.ikkeOppfyltÅrsak();
        if (!årsakstype.isInstance(årsak)) {
            throw new IllegalStateException("Ukjent ikkeOppfyltÅrsak for " + vurdering.vilkårType() + ": " + årsak);
        }
        return årsakstype.cast(årsak);
    }

    private static String fritekstFra(VilkårsvurderingResultat vurdering, IkkeOppfyltDetaljertÅrsak årsak) {
        var fritekst = vurdering.fritekstVurderingBrev();
        if (fritekst == null && årsak.kreverFritekst()) {
            throw new IllegalStateException("Fritekst i brev mangler for ikkeOppfyltÅrsak som krever det: " + årsak);
        }
        return MarkdownParser.markdownTilHtmlHvisFinnes(fritekst);
    }

    private static IllegalStateException utenBrevtekst(IkkeOppfyltDetaljertÅrsak årsak) {
        return new IllegalStateException("Vedtaksbrev har ingen tekst for ikkeOppfyltÅrsak " + årsak);
    }
}
