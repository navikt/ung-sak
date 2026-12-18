package no.nav.ung.ytelse.aktivitetspenger.beregning;

import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.ung.kodeverk.vilkår.Utfall;
import no.nav.ung.sak.kontrakt.vilkår.VilkårUtfallSamlet;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AktivitetspengerBeregningStegTest {

    private static final LocalDate FOM = LocalDate.of(2026, 1, 5);
    private static final LocalDate TOM = LocalDate.of(2026, 12, 31);

    @Test
    void skal_bruke_første_oppfylte_dag_som_skjæringstidspunkt_når_starten_av_vilkårsperioden_er_avslått() {
        var samletResultat = new LocalDateTimeline<>(List.of(
            segment(FOM, FOM.plusDays(4), Utfall.IKKE_OPPFYLT),
            segment(FOM.plusDays(5), TOM, Utfall.OPPFYLT)));

        var skjæringstidspunkter = AktivitetspengerBeregningSteg.utledSkjæringstidspunkter(oppfylt(samletResultat));

        assertThat(skjæringstidspunkter).containsExactly(FOM.plusDays(5));
    }

    @Test
    void skal_ikke_gi_eget_skjæringstidspunkt_etter_avslått_periode_midt_i_vilkårsperioden() {
        var samletResultat = new LocalDateTimeline<>(List.of(
            segment(FOM, FOM.plusDays(4), Utfall.OPPFYLT),
            segment(FOM.plusDays(5), FOM.plusDays(9), Utfall.IKKE_OPPFYLT),
            segment(FOM.plusDays(10), TOM, Utfall.OPPFYLT)));

        var skjæringstidspunkter = AktivitetspengerBeregningSteg.utledSkjæringstidspunkter(oppfylt(samletResultat));

        assertThat(skjæringstidspunkter).containsExactly(FOM);
    }

    @Test
    void skal_slå_sammen_vilkårsperioder_med_hull_under_52_uker() {
        var nesteFom = TOM.plusWeeks(52);
        var samletResultat = new LocalDateTimeline<>(List.of(
            segment(FOM, TOM, Utfall.OPPFYLT),
            segment(nesteFom, nesteFom.plusMonths(1), Utfall.OPPFYLT)));

        var skjæringstidspunkter = AktivitetspengerBeregningSteg.utledSkjæringstidspunkter(oppfylt(samletResultat));

        assertThat(skjæringstidspunkter).containsExactly(FOM);
    }

    @Test
    void skal_gi_eget_skjæringstidspunkt_når_hullet_mellom_vilkårsperioder_er_52_uker() {
        var nesteFom = TOM.plusWeeks(52).plusDays(1);
        var samletResultat = new LocalDateTimeline<>(List.of(
            segment(FOM, TOM, Utfall.OPPFYLT),
            segment(nesteFom, nesteFom.plusMonths(1), Utfall.OPPFYLT)));

        var skjæringstidspunkter = AktivitetspengerBeregningSteg.utledSkjæringstidspunkter(oppfylt(samletResultat));

        assertThat(skjæringstidspunkter).containsExactly(FOM, nesteFom);
    }

    @Test
    void skal_gi_eget_skjæringstidspunkt_når_avslått_periode_mellom_oppfylte_perioder_er_52_uker() {
        var avslagFom = TOM.plusDays(1);
        var nesteFom = TOM.plusWeeks(52).plusDays(1);
        var samletResultat = new LocalDateTimeline<>(List.of(
            segment(FOM, TOM, Utfall.OPPFYLT),
            segment(avslagFom, nesteFom.minusDays(1), Utfall.IKKE_OPPFYLT),
            segment(nesteFom, nesteFom.plusMonths(1), Utfall.OPPFYLT)));

        var skjæringstidspunkter = AktivitetspengerBeregningSteg.utledSkjæringstidspunkter(oppfylt(samletResultat));

        assertThat(skjæringstidspunkter).containsExactly(FOM, nesteFom);
    }

    @Test
    void skal_bruke_første_oppfylte_dag_etter_hull_når_første_vilkårsperiode_er_avslått() {
        var nesteFom = TOM.plusWeeks(2);
        var samletResultat = new LocalDateTimeline<>(List.of(
            segment(FOM, TOM, Utfall.IKKE_OPPFYLT),
            segment(nesteFom, nesteFom.plusMonths(1), Utfall.OPPFYLT)));

        var skjæringstidspunkter = AktivitetspengerBeregningSteg.utledSkjæringstidspunkter(oppfylt(samletResultat));

        assertThat(skjæringstidspunkter).containsExactly(nesteFom);
    }

    private static LocalDateSegment<VilkårUtfallSamlet> segment(LocalDate fom, LocalDate tom, Utfall utfall) {
        return new LocalDateSegment<>(fom, tom, new VilkårUtfallSamlet(utfall, List.of()));
    }

    private static LocalDateTimeline<Boolean> oppfylt(LocalDateTimeline<VilkårUtfallSamlet> samletResultat) {
        return samletResultat.filterValue(v -> v.getSamletUtfall() == Utfall.OPPFYLT).mapValue(_ -> true);
    }
}
