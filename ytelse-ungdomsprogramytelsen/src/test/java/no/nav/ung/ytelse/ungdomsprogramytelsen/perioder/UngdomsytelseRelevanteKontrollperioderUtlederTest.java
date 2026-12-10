package no.nav.ung.ytelse.ungdomsprogramytelsen.perioder;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.k9.felles.testutilities.cdi.CdiAwareExtension;
import no.nav.ung.kodeverk.behandling.BehandlingType;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.ungdomsytelse.uttak.UngdomsytelseUttakAvslagsårsak;
import no.nav.ung.sak.behandlingskontroll.FagsakYtelseTypeRef;
import no.nav.ung.sak.behandlingslager.perioder.UngdomsprogramPeriode;
import no.nav.ung.sak.behandlingslager.ytelse.sats.UngdomsytelseSatser;
import no.nav.ung.sak.behandlingslager.ytelse.uttak.UngdomsytelseUttakPeriode;
import no.nav.ung.sak.behandlingslager.ytelse.uttak.UngdomsytelseUttakPerioder;
import no.nav.ung.sak.db.util.JpaExtension;
import no.nav.ung.sak.kontroll.InntektskontrollFritakUtleder;
import no.nav.ung.sak.kontroll.RelevanteKontrollperioderUtleder;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.test.util.behandling.ungdomsprogramytelse.TestScenarioBuilder;
import no.nav.ung.sak.test.util.behandling.ungdomsprogramytelse.UngTestRepositories;
import no.nav.ung.sak.test.util.behandling.ungdomsprogramytelse.UngTestScenario;
import no.nav.ung.sak.trigger.Trigger;
import no.nav.ung.sak.ytelseperioder.MånedsvisTidslinjeUtleder;
import no.nav.ung.ytelse.ungdomsprogramytelsen.formidling.scenarioer.BrevScenarioerUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;

import static no.nav.ung.sak.domene.typer.tid.AbstractLocalDateInterval.TIDENES_ENDE;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(CdiAwareExtension.class)
@ExtendWith(JpaExtension.class)
class UngdomsytelseRelevanteKontrollperioderUtlederTest {

    public static final LocalDate PROGRAMPERIODE_FOM = LocalDate.of(2025, 12, 15);
    public static final LocalDate PROGRAMPERIODE_TOM = LocalDate.of(2026, 3, 15);
    @Inject
    private EntityManager entityManager;
    @Inject
    private MånedsvisTidslinjeUtleder månedsvisTidslinjeUtleder;

    @Inject
    private RelevanteKontrollperioderUtleder relevanteKontrollperioderUtleder;
    @Inject
    @FagsakYtelseTypeRef(FagsakYtelseType.UNGDOMSYTELSE)
    private InntektskontrollFritakUtleder fritakUtleder;
    private Long behandlingId;

    @Test
    void skal_finne_perioder_for_kontroll_der_deler_av_relevante_perioder_er_markert() {
        DatoIntervallEntitet januar = DatoIntervallEntitet.fraOgMedTilOgMed(LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 1, 31));
        lagBehandling(Set.of(new Trigger(BehandlingÅrsakType.RE_KONTROLL_REGISTER_INNTEKT, januar)));

        LocalDateTimeline<Boolean> perioderForKontroll = relevanteKontrollperioderUtleder.utledPerioderForKontrollAvInntekt(behandlingId);

        assertEquals(new LocalDateTimeline<>(januar.toLocalDateInterval(), true), perioderForKontroll);
    }


    @Test
    void skal_finne_perioder_for_kontroll_der_alle_relevante_perioder_er_markert_med_kontroll_av_siste_periode() {
        DatoIntervallEntitet januar = DatoIntervallEntitet.fraOgMedTilOgMed(LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 1, 31));
        DatoIntervallEntitet februar = DatoIntervallEntitet.fraOgMedTilOgMed(LocalDate.of(2026, 2, 1),
            LocalDate.of(2026, 2, 28));
        DatoIntervallEntitet mars = DatoIntervallEntitet.fraOgMedTilOgMed(LocalDate.of(2026, 3, 1),
            LocalDate.of(2026, 3, 31));
        lagBehandling(Set.of(
            new Trigger(BehandlingÅrsakType.RE_KONTROLL_REGISTER_INNTEKT, januar),
            new Trigger(BehandlingÅrsakType.RE_KONTROLL_REGISTER_INNTEKT, februar),
            new Trigger(BehandlingÅrsakType.RE_KONTROLL_REGISTER_INNTEKT, mars)
        ));

        LocalDateTimeline<Boolean> perioderForKontroll = relevanteKontrollperioderUtleder.utledPerioderForKontrollAvInntekt(behandlingId);

        LocalDateTimeline<Boolean> expected = new LocalDateTimeline<>(List.of(
            new LocalDateSegment<>(januar.toLocalDateInterval(), true),
            new LocalDateSegment<>(februar.toLocalDateInterval(), true),
            new LocalDateSegment<>(mars.toLocalDateInterval(), true)
        ));

        assertEquals(expected, perioderForKontroll);
    }

    @Test
    void skal_finne_perioder_for_kontroll_der_alle_relevante_perioder_er_markert_med_kontroll_av_siste_periode_og_annen_trigger() {
        DatoIntervallEntitet januar = DatoIntervallEntitet.fraOgMedTilOgMed(LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 1, 31));
        DatoIntervallEntitet februar = DatoIntervallEntitet.fraOgMedTilOgMed(LocalDate.of(2026, 2, 1),
            LocalDate.of(2026, 2, 28));
        DatoIntervallEntitet mars = DatoIntervallEntitet.fraOgMedTilOgMed(LocalDate.of(2026, 3, 1),
            LocalDate.of(2026, 3, 31));
        lagBehandling(Set.of(
            new Trigger(BehandlingÅrsakType.RE_KONTROLL_REGISTER_INNTEKT, januar),
            new Trigger(BehandlingÅrsakType.RE_KONTROLL_REGISTER_INNTEKT, februar),
            new Trigger(BehandlingÅrsakType.RE_KONTROLL_REGISTER_INNTEKT, mars),
            new Trigger(BehandlingÅrsakType.UTTALELSE_FRA_BRUKER, DatoIntervallEntitet.fraOgMedTilOgMed(LocalDate.of(2026, 3, 1), PROGRAMPERIODE_TOM))
        ));

        LocalDateTimeline<Boolean> perioderForKontroll = relevanteKontrollperioderUtleder.utledPerioderForKontrollAvInntekt(behandlingId);

        LocalDateTimeline<Boolean> expected = new LocalDateTimeline<>(List.of(
            new LocalDateSegment<>(januar.toLocalDateInterval(), true),
            new LocalDateSegment<>(februar.toLocalDateInterval(), true),
            new LocalDateSegment<>(mars.toLocalDateInterval(), true)
        ));

        assertEquals(expected, perioderForKontroll);
    }


    @Test
    void skal_finne_første_periode_for_sammenhengende_ytelsestidslinje_med_tre_segmenter() {
        final var førstePeriodeFom = LocalDate.of(2023, 1, 12);
        final var førstePeriodeTom = LocalDate.of(2023, 1, 31);
        final var sistePeriodeFom = LocalDate.of(2023, 3, 1);
        final var sistePeriodeTom = LocalDate.of(2023, 3, 14);
        LocalDateTimeline<YearMonth> ytelsesPerioder = new LocalDateTimeline<>(List.of(
            new LocalDateSegment<>(førstePeriodeFom, førstePeriodeTom, YearMonth.of(2023, 1)),
            new LocalDateSegment<>(førstePeriodeTom.plusDays(1), sistePeriodeFom.minusDays(1), YearMonth.of(2023, 2)),
            new LocalDateSegment<>(sistePeriodeFom, sistePeriodeTom, YearMonth.of(2023, 3))
        ));

        LocalDateTimeline<Boolean> result = fritakUtleder.finnPerioderFritattForKontroll(ytelsesPerioder);

        assertEquals(1, result.segmenter().size());
        final var første = result.segmenter().getFirst();
        assertTrue(første.getValue());
        assertThat(første.getFom()).isEqualTo(førstePeriodeFom);
        assertThat(første.getTom()).isEqualTo(førstePeriodeTom);
    }

    @Test
    void skal_finne_første_periode_for_sammenhengende_ytelsestidslinje_med_to_segmenter() {
        final var førstePeriodeFom = LocalDate.of(2023, 1, 13);
        final var førstePeriodeTom = LocalDate.of(2023, 1, 31);
        final var sistePeriodeFom = LocalDate.of(2023, 2, 1);
        final var sistePeriodeTom = LocalDate.of(2023, 2, 12);
        LocalDateTimeline<YearMonth> ytelsesPerioder = new LocalDateTimeline<>(List.of(
            new LocalDateSegment<>(førstePeriodeFom, førstePeriodeTom, YearMonth.of(2023, 1)),
            new LocalDateSegment<>(sistePeriodeFom, sistePeriodeTom, YearMonth.of(2023, 2))
        ));

        LocalDateTimeline<Boolean> result = fritakUtleder.finnPerioderFritattForKontroll(ytelsesPerioder);

        assertEquals(1, result.segmenter().size());
        final var første = result.segmenter().getFirst();
        assertTrue(første.getValue());
        assertThat(første.getFom()).isEqualTo(førstePeriodeFom);
        assertThat(første.getTom()).isEqualTo(førstePeriodeTom);
    }

    @Test
    void skal_finne_første_perioder_der_ytelsestidslinjen_er_delt_i_to_med_med_to_segmenter_i_hver() {
        final var førstePeriode1Fom = LocalDate.of(2023, 1, 1);
        final var førstePeriode1Tom = LocalDate.of(2023, 1, 31);
        final var sistePeriode1Fom = LocalDate.of(2023, 2, 1);
        final var sistePeriode1Tom = LocalDate.of(2023, 2, 10);

        final var førstePeriode2Fom = LocalDate.of(2023, 3, 1);
        final var førstePeriode2Tom = LocalDate.of(2023, 3, 31);
        final var sistePeriode2Fom = LocalDate.of(2023, 4, 1);
        final var sistePeriode2Tom = LocalDate.of(2023, 4, 1);
        LocalDateTimeline<YearMonth> ytelsesPerioder = new LocalDateTimeline<>(List.of(
            new LocalDateSegment<>(førstePeriode1Fom, førstePeriode1Tom, YearMonth.of(2023, 1)),
            new LocalDateSegment<>(sistePeriode1Fom, sistePeriode1Tom, YearMonth.of(2023, 2)),
            new LocalDateSegment<>(førstePeriode2Fom, førstePeriode2Tom, YearMonth.of(2023, 3)),
            new LocalDateSegment<>(sistePeriode2Fom, sistePeriode2Tom, YearMonth.of(2023, 4))
        ));

        LocalDateTimeline<Boolean> result = fritakUtleder.finnPerioderFritattForKontroll(ytelsesPerioder);

        assertEquals(2, result.segmenter().size());
        final var iterator = result.segmenter().iterator();
        final var første1 = iterator.next();
        assertTrue(første1.getValue());
        assertThat(første1.getFom()).isEqualTo(førstePeriode1Fom);
        assertThat(første1.getTom()).isEqualTo(førstePeriode1Tom);

        final var første2 = iterator.next();
        assertTrue(første2.getValue());
        assertThat(første2.getFom()).isEqualTo(førstePeriode2Fom);
        assertThat(første2.getTom()).isEqualTo(førstePeriode2Tom);
    }

    @Test
    void skal_finne_første_perioder_for_der_ytelsestidslinjen_er_delt_i_to_med_med_tre_segmenter_i_hver() {
        final var førstePeriode1Fom = LocalDate.of(2023, 1, 1);
        final var førstePeriode1Tom = LocalDate.of(2023, 1, 31);
        final var sistePeriode1Fom = LocalDate.of(2023, 3, 1);
        final var sistePeriode1Tom = LocalDate.of(2023, 3, 10);

        final var førstePeriode2Fom = LocalDate.of(2023, 4, 1);
        final var førstePeriode2Tom = LocalDate.of(2023, 4, 30);
        final var sistePeriode2Fom = LocalDate.of(2023, 6, 1);
        final var sistePeriode2Tom = LocalDate.of(2023, 6, 2);
        LocalDateTimeline<YearMonth> ytelsesPerioder = new LocalDateTimeline<>(List.of(
            new LocalDateSegment<>(førstePeriode1Fom, førstePeriode1Tom, YearMonth.of(2023, 1)),
            new LocalDateSegment<>(førstePeriode1Tom.plusDays(1), sistePeriode1Fom.minusDays(1), YearMonth.of(2023, 2)),
            new LocalDateSegment<>(sistePeriode1Fom, sistePeriode1Tom, YearMonth.of(2023, 3)),
            new LocalDateSegment<>(førstePeriode2Fom, førstePeriode2Tom, YearMonth.of(2023, 4)),
            new LocalDateSegment<>(førstePeriode2Tom.plusDays(1), sistePeriode2Fom.minusDays(1), YearMonth.of(2023, 5)),
            new LocalDateSegment<>(sistePeriode2Fom, sistePeriode2Tom, YearMonth.of(2023, 6))
        ));

        LocalDateTimeline<Boolean> result = fritakUtleder.finnPerioderFritattForKontroll(ytelsesPerioder);

        assertEquals(2, result.segmenter().size());
        final var iterator = result.segmenter().iterator();
        final var første1 = iterator.next();
        assertTrue(første1.getValue());
        assertThat(første1.getFom()).isEqualTo(førstePeriode1Fom);


        final var første2 = iterator.next();
        assertTrue(første2.getValue());
        assertThat(første2.getFom()).isEqualTo(førstePeriode2Fom);
        assertThat(første2.getTom()).isEqualTo(førstePeriode2Tom);
    }

    @Test
    void skal_frita_første_og_eneste_delvise_måned() {
        var desember = YearMonth.of(2026, 12);
        var perioder = new LocalDateTimeline<>(desember.atDay(10), desember.atDay(20), desember);

        var resultat = relevanteKontrollperioderUtleder.utledPerioderRelevantForKontrollAvInntekt(
            perioder, FagsakYtelseType.UNGDOMSYTELSE);

        assertTrue(resultat.isEmpty());
    }

    @Test
    void skal_ikke_kontrollere_måned_etter_maksdato_når_fagsakperioden_går_forbi_maksdato() {
        // Maksdato er fredag 30.10, og fagsakperioden går over helgen og inn i november
        var fom = LocalDate.of(2025, 11, 3);
        var maksdato = LocalDate.of(2026, 10, 30);
        lagBehandling(List.of(new UngdomsprogramPeriode(fom, TIDENES_ENDE)), fom, maksdato, Set.of());

        var ytelsesperioder = månedsvisTidslinjeUtleder.finnMånedsvisPeriodisertePerioder(behandlingId);
        var initielleYtelsesperioder = månedsvisTidslinjeUtleder.finnInitielleMånedsvisPeriodisertePerioder(behandlingId);
        var relevantForKontroll = relevanteKontrollperioderUtleder.utledPerioderRelevantForKontrollAvInntekt(behandlingId);

        assertThat(ytelsesperioder.getMaxLocalDate()).isEqualTo(maksdato);
        assertThat(initielleYtelsesperioder.getMaxLocalDate()).isEqualTo(maksdato);
        assertThat(relevantForKontroll.getMaxLocalDate()).isEqualTo(LocalDate.of(2026, 10, 31));
    }

    @Test
    void skal_bruke_forrige_vedtak_som_initiell_tidslinje_ved_forlenget_periode() {
        var fom = LocalDate.of(2025, 1, 6);
        var forrigeMaksdato = LocalDate.of(2025, 10, 31);
        var forlengetMaksdato = LocalDate.of(2025, 12, 26);
        lagRevurdering(fom, forrigeMaksdato, forlengetMaksdato, List.of(new UngdomsytelseUttakPeriode(fom, forlengetMaksdato, null)));

        var ytelsesperioder = månedsvisTidslinjeUtleder.finnMånedsvisPeriodisertePerioder(behandlingId);
        var initielleYtelsesperioder = månedsvisTidslinjeUtleder.finnInitielleMånedsvisPeriodisertePerioder(behandlingId);

        assertThat(ytelsesperioder.getMaxLocalDate()).isEqualTo(forlengetMaksdato);
        assertThat(initielleYtelsesperioder.getMaxLocalDate()).isEqualTo(forrigeMaksdato);
    }

    @Test
    void skal_ikke_trekke_nytt_avslag_i_uttaket_fra_initiell_tidslinje() {
        var fom = LocalDate.of(2025, 1, 6);
        var maksdato = LocalDate.of(2025, 12, 26);
        var dødsdato = LocalDate.of(2025, 6, 30);
        lagRevurdering(fom, maksdato, maksdato, List.of(
            new UngdomsytelseUttakPeriode(fom, dødsdato, null),
            new UngdomsytelseUttakPeriode(dødsdato.plusDays(1), maksdato, UngdomsytelseUttakAvslagsårsak.SØKERS_DØDSFALL)));

        var ytelsesperioder = månedsvisTidslinjeUtleder.finnMånedsvisPeriodisertePerioder(behandlingId);
        var initielleYtelsesperioder = månedsvisTidslinjeUtleder.finnInitielleMånedsvisPeriodisertePerioder(behandlingId);

        assertThat(ytelsesperioder.getMaxLocalDate()).isEqualTo(dødsdato);
        assertThat(initielleYtelsesperioder.getMaxLocalDate()).isEqualTo(maksdato);
    }

    private void lagBehandling(Set<Trigger> triggere) {
        lagBehandling(List.of(new UngdomsprogramPeriode(PROGRAMPERIODE_FOM, PROGRAMPERIODE_TOM)), PROGRAMPERIODE_FOM, null, triggere);
    }

    private void lagBehandling(List<UngdomsprogramPeriode> programperioder, LocalDate startdato, LocalDate periodeMaksDato, Set<Trigger> triggere) {
        var repositories = UngTestRepositories.lagAlleUngTestRepositoriesOgAbakusTjeneste(entityManager, null);
        behandlingId = TestScenarioBuilder.builderMedSøknad()
            .medSøknadDato(startdato)
            .medUngTestGrunnlag(lagScenario(programperioder, startdato, periodeMaksDato, null, null, triggere))
            .buildOgLagreMedUng(repositories)
            .getId();
    }

    private void lagRevurdering(LocalDate fom, LocalDate forrigeMaksdato, LocalDate maksdato, List<UngdomsytelseUttakPeriode> uttaksperioder) {
        var programperioder = List.of(new UngdomsprogramPeriode(fom, TIDENES_ENDE));
        var repositories = UngTestRepositories.lagAlleUngTestRepositoriesOgAbakusTjeneste(entityManager, null);
        var builder = TestScenarioBuilder.builderMedSøknad()
            .medSøknadDato(fom)
            .medUngTestGrunnlag(lagScenario(programperioder, fom, forrigeMaksdato, null, null, Set.of()));
        var forrigeBehandling = builder.buildOgLagreMedUng(repositories);
        forrigeBehandling.avsluttBehandling();

        var satser = new LocalDateTimeline<>(fom, maksdato, BrevScenarioerUtils.lavSatsBuilder(fom).build());
        var uttak = new UngdomsytelseUttakPerioder(uttaksperioder);
        uttak.setRegelInput("regelInput");
        uttak.setRegelSporing("regelSporing");
        behandlingId = builder
            .medBehandlingType(BehandlingType.REVURDERING)
            .medUngTestGrunnlag(lagScenario(programperioder, fom, maksdato, satser, uttak, Set.of()))
            .medOriginalBehandling(forrigeBehandling, null)
            .buildOgLagreNyUngBehandlingPåEksisterendeSak(repositories)
            .getId();
    }

    private static UngTestScenario lagScenario(List<UngdomsprogramPeriode> programperioder, LocalDate startdato, LocalDate periodeMaksDato,
                                               LocalDateTimeline<UngdomsytelseSatser> satser, UngdomsytelseUttakPerioder uttak, Set<Trigger> triggere) {
        return new UngTestScenario(
            "Kontrollperiode",
            programperioder,
            satser,
            uttak,
            null,
            null,
            null,
            LocalDate.of(2000, 1, 1),
            List.of(startdato),
            triggere,
            List.of(),
            null,
            null,
            periodeMaksDato,
            false
        );
    }
}
