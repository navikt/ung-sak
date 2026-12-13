package no.nav.ung.ytelse.aktivitetspenger.formidling.scenarioer;

import no.nav.fpsak.tidsserie.LocalDateInterval;
import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.ung.kodeverk.behandling.BehandlingDel;
import no.nav.ung.kodeverk.behandling.BehandlingResultatType;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.aksjonspunkt.AksjonspunktTestSupport;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.trigger.Trigger;
import no.nav.ung.sak.typer.Periode;
import no.nav.ung.ytelse.aktivitetspenger.beregning.minstesats.AktivitetspengerSatsPeriode;
import no.nav.ung.ytelse.aktivitetspenger.testdata.AktivitetspengerTestRepositories;
import no.nav.ung.ytelse.aktivitetspenger.testdata.AktivitetspengerTestScenario;
import no.nav.ung.ytelse.aktivitetspenger.testdata.AktivitetspengerTestScenarioBuilder;
import no.nav.ung.ytelse.aktivitetspenger.testdata.VilkårUtfall;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.HashSet;
import java.util.List;

import static no.nav.ung.ytelse.aktivitetspenger.formidling.scenarioer.AktivitetspengerBrevScenarioerUtils.*;

public class AktivitetspengerEndringInntektScenarioer {

    /**
     * Enkel reduksjon: inntekt på 10 000 kr andre måned.
     */
    public static AktivitetspengerTestScenario endringMedInntektPå10k(LocalDate fom) {
        var registerInntektTimeline = new LocalDateTimeline<>(
            List.of(new LocalDateSegment<>(
                fom.withDayOfMonth(1).plusMonths(1),
                fom.withDayOfMonth(1).plusMonths(1).with(TemporalAdjusters.lastDayOfMonth()),
                BigDecimal.valueOf(10000))));

        return endringMedInntekt(fom, registerInntektTimeline);
    }

    /**
     * Reduksjon over flere måneder: inntekt på 10 000 kr i andre og tredje måned.
     */
    public static AktivitetspengerTestScenario endringMedInntektPå10kFlereMnd(LocalDate fom) {
        var registerInntektTimeline = new LocalDateTimeline<>(
            List.of(new LocalDateSegment<>(
                fom.withDayOfMonth(1).plusMonths(1),
                fom.withDayOfMonth(1).plusMonths(2).with(TemporalAdjusters.lastDayOfMonth()),
                BigDecimal.valueOf(10000))));

        return endringMedInntekt(fom, registerInntektTimeline);
    }

    /**
     * Reduksjon i første og tredje måned, men ingen inntekt i måneden mellom.
     */
    public static AktivitetspengerTestScenario endringMedInntektPå10kUtenomMnd2(LocalDate fom) {
        LocalDate førsteIMåneden = fom.withDayOfMonth(1);
        var registerInntektTimeline = new LocalDateTimeline<>(
            List.of(
                new LocalDateSegment<>(
                    førsteIMåneden.plusMonths(1),
                    førsteIMåneden.plusMonths(1).with(TemporalAdjusters.lastDayOfMonth()),
                    BigDecimal.valueOf(10000)),
                new LocalDateSegment<>(
                    førsteIMåneden.plusMonths(2),
                    førsteIMåneden.plusMonths(2).with(TemporalAdjusters.lastDayOfMonth()),
                    BigDecimal.ZERO),
                new LocalDateSegment<>(
                    førsteIMåneden.plusMonths(3),
                    førsteIMåneden.plusMonths(3).with(TemporalAdjusters.lastDayOfMonth()),
                    BigDecimal.valueOf(10000))
            ));

        return endringMedInntekt(fom, registerInntektTimeline);
    }

    /**
     * Ingen utbetaling pga for mye inntekt: 25 000 kr andre måned.
     */
    public static AktivitetspengerTestScenario endringMedInntektIngenUtbetaling(LocalDate fom) {
        LocalDate førsteIMåneden = fom.withDayOfMonth(1);
        var registerInntektTimeline = new LocalDateTimeline<>(
            List.of(new LocalDateSegment<>(
                førsteIMåneden.plusMonths(1),
                førsteIMåneden.plusMonths(1).with(TemporalAdjusters.lastDayOfMonth()),
                BigDecimal.valueOf(25000))));

        return endringMedInntekt(fom, registerInntektTimeline);
    }

    /**
     * Kombinasjon: ingen utbetaling (1. mnd) og redusert utbetaling (2. mnd).
     */
    public static AktivitetspengerTestScenario endringInntektRedusertOgIngenUtbetaling(LocalDate fom) {
        LocalDate førsteIMåneden = fom.withDayOfMonth(1);
        var registerInntektTimeline = new LocalDateTimeline<>(
            List.of(
                new LocalDateSegment<>(
                    førsteIMåneden.plusMonths(1),
                    førsteIMåneden.plusMonths(1).with(TemporalAdjusters.lastDayOfMonth()),
                    BigDecimal.valueOf(25000)),
                new LocalDateSegment<>(
                    førsteIMåneden.plusMonths(2),
                    førsteIMåneden.plusMonths(2).with(TemporalAdjusters.lastDayOfMonth()),
                    BigDecimal.valueOf(10000))
            ));

        return endringMedInntekt(fom, registerInntektTimeline);
    }

    /**
     * Reduksjon kun for siste 10 dager av en måned (ufullstendig måned).
     */
    public static AktivitetspengerTestScenario endringInntektSisteMåned_10dager(LocalDate fom, int inntektSisteMåned) {
        LocalDate førsteI3Måned = fom.plusMonths(3).withDayOfMonth(1);
        LocalDate tom = førsteI3Måned.plusDays(9);
        var registerInntektTimeline = new LocalDateTimeline<>(
            List.of(
                new LocalDateSegment<>(
                    førsteI3Måned,
                    tom,
                    BigDecimal.valueOf(inntektSisteMåned))
            ));

        var kontrollertInntektTidslinje = registerInntektTimeline.mapValue(
            KontrollerInntektHolder::forRegisterInntekt);

        return endringMedKontrollertInntektBuilder(fom, tom, kontrollertInntektTidslinje).build();
    }

    /**
     * Kombinasjon av full reduksjon, delvis reduksjon, ingen reduksjon og en ufullstendig måned.
     */
    public static AktivitetspengerTestScenario endringInntektAlleKombinasjoner(LocalDate fom) {
        LocalDate førsteIMåneden = fom.withDayOfMonth(1);
        LocalDate tom = førsteIMåneden.plusMonths(6).plusDays(9);
        var registerInntektTimeline = new LocalDateTimeline<>(
            List.of(
                new LocalDateSegment<>(
                    førsteIMåneden.plusMonths(1),
                    førsteIMåneden.plusMonths(1).with(TemporalAdjusters.lastDayOfMonth()),
                    BigDecimal.valueOf(25000)),
                new LocalDateSegment<>(
                    førsteIMåneden.plusMonths(2),
                    førsteIMåneden.plusMonths(2).with(TemporalAdjusters.lastDayOfMonth()),
                    BigDecimal.valueOf(10000)),
                new LocalDateSegment<>(
                    førsteIMåneden.plusMonths(3),
                    førsteIMåneden.plusMonths(3).with(TemporalAdjusters.lastDayOfMonth()),
                    BigDecimal.ZERO),
                new LocalDateSegment<>(
                    førsteIMåneden.plusMonths(4),
                    førsteIMåneden.plusMonths(4).with(TemporalAdjusters.lastDayOfMonth()),
                    BigDecimal.valueOf(25000)),
                new LocalDateSegment<>(
                    førsteIMåneden.plusMonths(5),
                    førsteIMåneden.plusMonths(5).with(TemporalAdjusters.lastDayOfMonth()),
                    BigDecimal.valueOf(10000)),
                new LocalDateSegment<>(
                    førsteIMåneden.plusMonths(6),
                    tom,
                    BigDecimal.valueOf(10000))
            ));

        var kontrollertInntektTidslinje = registerInntektTimeline.mapValue(
            KontrollerInntektHolder::forRegisterInntekt);

        return endringMedKontrollertInntektBuilder(fom, fom.plusMonths(10), kontrollertInntektTidslinje).build();
    }

    /**
     * Full utbetaling uten reduksjon: rapportert inntekt 10 000 kr men register og fastsatt er 0 kr.
     */
    public static AktivitetspengerTestScenario endring10000KrInntekt0KrRegisterInntekt_0krFastsatt(LocalDate fom) {
        BigDecimal rapportertInntekt = BigDecimal.valueOf(10000);

        var kontrollerInntektPerioder = new LocalDateTimeline<>(
            List.of(new LocalDateSegment<>(
                fom.withDayOfMonth(1).plusMonths(1),
                fom.withDayOfMonth(1).plusMonths(1).with(TemporalAdjusters.lastDayOfMonth()),
                new KontrollerInntektHolder(
                    BigDecimal.ZERO,
                    rapportertInntekt,
                    BigDecimal.ZERO,
                    true)
            )));

        return endringMedKontrollertInntektBuilder(fom, fom.plusWeeks(52).minusDays(1), kontrollerInntektPerioder).build();
    }

    private static AktivitetspengerTestScenario endringMedInntekt(LocalDate fom, LocalDateTimeline<BigDecimal> registerInntektTimeline) {
        var kontrollertInntektTidslinje = registerInntektTimeline.mapValue(
            KontrollerInntektHolder::forRegisterInntekt);
        return endringMedKontrollertInntektBuilder(fom, fom.plusWeeks(52).minusDays(1), kontrollertInntektTidslinje).build();
    }

    private static AktivitetspengerTestScenario.Builder endringMedKontrollertInntektBuilder(LocalDate fom, LocalDate tom, LocalDateTimeline<KontrollerInntektHolder> kontrollertInntektTidslinje) {
        var p = new LocalDateInterval(fom, tom);

        var satsGrunnlag = lavSatsBuilder(fom).build();
        var satsPeriode = new AktivitetspengerSatsPeriode(p, satsGrunnlag);

        var satsperioder = new LocalDateTimeline<>(List.of(
            new LocalDateSegment<>(fom, tom, satsPeriode)
        ));

        var satsGrunnlagTidslinje = new LocalDateTimeline<>(List.of(
            new LocalDateSegment<>(fom, tom, satsGrunnlag)
        ));

        var beregningsgrunnlag = new LocalDateTimeline<>(List.of(
            new LocalDateSegment<>(fom, null, lagBeregningsgrunnlagMedIngenPgi(fom))
        ));

        var tilkjentPeriode = new LocalDateInterval(kontrollertInntektTidslinje.getMinLocalDate(), kontrollertInntektTidslinje.getMaxLocalDate());
        var satserTidslinje = lagSatserTidslinje(satsGrunnlagTidslinje, beregningsgrunnlag);
        var tilkjentYtelsePerioder = tilkjentYtelsePerioderMedReduksjon(satserTidslinje, tilkjentPeriode, kontrollertInntektTidslinje);

        var kontrollerInntektPerioder = kontrollerInntektFraHolder(p, kontrollertInntektTidslinje);

        var triggere = new HashSet<Trigger>();
        triggere.add(new Trigger(BehandlingÅrsakType.RE_KONTROLL_REGISTER_INNTEKT, DatoIntervallEntitet.fra(tilkjentPeriode.getFomDato(), tilkjentPeriode.getTomDato().with(TemporalAdjusters.lastDayOfMonth()))));

        LocalDate fødselsdato = fom.minusYears(20);

        return AktivitetspengerTestScenario.builder()
            .medNavn(DEFAULT_NAVN)
            .medSøknadsperioder(List.of(new Periode(fom, tom)))
            .medSatsperioder(satsperioder)
            .medBeregningsgrunnlag(beregningsgrunnlag)
            .medTilkjentYtelse(tilkjentYtelsePerioder)
            .medVilkår(VilkårType.ALDERSVILKÅR, new LocalDateTimeline<>(p, VilkårUtfall.oppfylt()))
            .medFødselsdato(fødselsdato)
            .medTriggere(triggere)
            .medKontrollerteInntektperioder(kontrollerInntektPerioder);
    }

    public static Behandling lagBehandlingMedAksjonspunktKontrollerInntekt(
        AktivitetspengerTestScenario testScenario,
        AktivitetspengerTestRepositories repositories) {

        AktivitetspengerTestScenarioBuilder scenarioBuilder = AktivitetspengerTestScenarioBuilder.builderMedSøknad()
            .medAktivitetspengerTestGrunnlag(testScenario)
            .medBehandlingsansvarlig(BehandlingDel.SENTRAL);

        var behandling = scenarioBuilder.buildOgLagreMedAktivitspenger(repositories);
        behandling.setBehandlingResultatType(BehandlingResultatType.INNVILGET);

        AksjonspunktTestSupport aksjonspunktTestSupport = new AksjonspunktTestSupport();
        aksjonspunktTestSupport.leggTilAksjonspunkt(behandling, AksjonspunktDefinisjon.KONTROLLER_INNTEKT);
        var aksjonspunkt = behandling.getAksjonspunktFor(AksjonspunktDefinisjon.KONTROLLER_INNTEKT);
        aksjonspunktTestSupport.setTilUtført(aksjonspunkt, "utført");

        behandling.avsluttBehandling();
        return behandling;
    }
}
