package no.nav.ung.ytelse.aktivitetspenger.formidling.innhold;

import io.opentelemetry.instrumentation.annotations.WithSpan;
import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import no.nav.fpsak.tidsserie.LocalDateInterval;
import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.k9.felles.konfigurasjon.env.Environment;
import no.nav.ung.kodeverk.formidling.TemplateType;
import no.nav.ung.kodeverk.ungdomsytelse.sats.UngdomsytelseSatsType;
import no.nav.ung.kodeverk.vilkår.Avslagsårsak;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.tilkjentytelse.TilkjentYtelseRepository;
import no.nav.ung.sak.behandlingslager.ytelse.sats.BarnetilleggSatsTidslinje;
import no.nav.ung.sak.behandlingslager.ytelse.sats.Sats;
import no.nav.ung.sak.formidling.innhold.MonthUtils;
import no.nav.ung.sak.formidling.innhold.TemplateInnholdResultat;
import no.nav.ung.sak.formidling.innhold.VedtaksbrevInnholdBygger;
import no.nav.ung.sak.formidling.vedtak.resultat.DetaljertResultat;
import no.nav.ung.sak.formidling.vedtak.resultat.DetaljertResultatTidslinje;
import no.nav.ung.sak.formidling.vedtak.satsendring.SatsEndringHendelseDto;
import no.nav.ung.sak.formidling.vedtak.satsendring.SatsEndringUtleder;
import no.nav.ung.sak.formidling.vedtak.satsendring.SatsEndringUtlederInput;
import no.nav.ung.sak.kontrakt.aktivitetspenger.beregning.AktivitetspengerSatsType;
import no.nav.ung.ytelse.aktivitetspenger.beregning.AktivitetspengerGrunnlagRepository;
import no.nav.ung.ytelse.aktivitetspenger.beregning.AktivitetspengerSatser;
import no.nav.ung.ytelse.aktivitetspenger.beregning.beste.Beregningsgrunnlag;
import no.nav.ung.ytelse.aktivitetspenger.beregning.beste.PgiKalkulator;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.innvilgelse.InnvilgelseDto;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.innvilgelse.SatsOgBeregningDto;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.innvilgelse.UtbetalingDto;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.innvilgelse.beregning.BarnetilleggDto;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.innvilgelse.beregning.BeregningDto;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.innvilgelse.beregning.SatsgrunnlagDto;

import java.time.LocalDate;
import java.util.List;
import java.util.SequencedCollection;
import java.util.stream.Collectors;

import static no.nav.ung.sak.formidling.innhold.VedtaksbrevInnholdBygger.tilHeltall;
import static no.nav.ung.ytelse.aktivitetspenger.beregning.GrunnsatsType.BEREGNINGSGRUNNLAG;
import static no.nav.ung.ytelse.aktivitetspenger.beregning.GrunnsatsType.MINSTEYTELSE;

@Dependent
public class FørstegangsInnvilgelseInnholdBygger implements VedtaksbrevInnholdBygger {

    private final AktivitetspengerGrunnlagRepository beregningsgrunnlagRepository;
    private final TilkjentYtelseRepository tilkjentYtelseRepository;

    @Inject
    public FørstegangsInnvilgelseInnholdBygger(
        AktivitetspengerGrunnlagRepository beregningsgrunnlagRepository,
        TilkjentYtelseRepository tilkjentYtelseRepository) {

        this.beregningsgrunnlagRepository = beregningsgrunnlagRepository;
        this.tilkjentYtelseRepository = tilkjentYtelseRepository;
    }


    @WithSpan
    @Override
    public TemplateInnholdResultat bygg(Behandling behandling, DetaljertResultatTidslinje tidslinje) {
        var tilVurdering = tidslinje.tilVurdering();
        var periode = tilVurdering.filterValue(r -> !r.erAvslåttEllerAvkortet() && r.ikkeVurderteVilkår().isEmpty());

        var ytelseFom = periode.getMinLocalDate();

        var avslåttEllerAvkortetTidslinje = tilVurdering.filterValue(DetaljertResultat::erAvslåttEllerAvkortet);
        var ytelseTom = avslåttEllerAvkortetTidslinje.isEmpty() ? null : avslåttEllerAvkortetTidslinje.getMinLocalDate().minusDays(1);
        var søkerBlirOverHøyesteAlder = søkerBlirOverHøyesteAlder(avslåttEllerAvkortetTidslinje);

        var aktivitetspengerGrunnlag = beregningsgrunnlagRepository.hentGrunnlag(behandling.getId()).orElseThrow(
            () -> new IllegalStateException("Finner ikke beregningsgrunnlag for behandling " + behandling.getId())
        );

        var satsTidslinje = aktivitetspengerGrunnlag.hentAktivitetspengerSatsTidslinje().intersection(tilVurdering);
        var førsteSegment = satsTidslinje.segmenter().getFirst();
        var førsteSatser = førsteSegment.getValue();
        var dagsatsFom = Satsberegner.beregnDagsatsInklBarnetillegg(førsteSatser);

        var utbetalingDto = opprettUtbetalingDto(tilVurdering);

        var satsendringer = lagSatsEndringHendelser(satsTidslinje);

        return new TemplateInnholdResultat(TemplateType.AKTIVITETSPENGER_INNVILGELSE,
            new InnvilgelseDto(
                ytelseFom,
                ytelseTom,
                dagsatsFom,
                utbetalingDto,
                satsendringer,
                byggSatsOgBeregning(satsTidslinje.segmenter()),
                søkerBlirOverHøyesteAlder));
    }

    private static boolean søkerBlirOverHøyesteAlder(LocalDateTimeline<DetaljertResultat> avslåttEllerAvkortetTidslinje) {
        if (avslåttEllerAvkortetTidslinje.isEmpty()) {
            return false;
        }
        return avslåttEllerAvkortetTidslinje.segmenter()
            .getFirst().getValue()
            .avslåtteVilkår().stream()
            .anyMatch(it -> it.avslagsårsak() == Avslagsårsak.SØKER_OVER_HØYESTE_ALDER);
    }

    private UtbetalingDto opprettUtbetalingDto(LocalDateTimeline<DetaljertResultat> detaljertResultatTidslinje) {
        var førsteInnvilgetDato = detaljertResultatTidslinje.filterValue(it -> !it.erAvslåttEllerAvkortet()).getMinLocalDate();
        var dagensDato = bestemDagensDato();

        var førstkommendeUtbetalingskjøring = førsteInnvilgetDato.plusMonths(1).withDayOfMonth(10);
        var erEtterbetaling = dagensDato.isAfter(førstkommendeUtbetalingskjøring);

        var månedNavn = MonthUtils.navnPåMåned(førstkommendeUtbetalingskjøring.getMonth());
        return new UtbetalingDto(månedNavn, erEtterbetaling);
    }


    private List<SatsEndringHendelseDto> lagSatsEndringHendelser(LocalDateTimeline<AktivitetspengerSatser> satsTidslinje) {
        var inputs = satsTidslinje.segmenter().stream()
            .map(FørstegangsInnvilgelseInnholdBygger::tilSatsEndringUtlederInput)
            .toList();
        return new SatsEndringUtleder(inputs).lagSatsEndringHendelser();
        }

    private static SatsEndringUtlederInput tilSatsEndringUtlederInput(LocalDateSegment<AktivitetspengerSatser> segment) {
        var aktivitetspengerSatser = segment.getValue();
        var satserGrunnlag = aktivitetspengerSatser.satsGrunnlag();
        return new SatsEndringUtlederInput(
            satserGrunnlag.antallBarn(),
            // Høy sats gir bare mer penger når minstesatsen brukes, ikke når besteberegningen er høyere
            aktivitetspengerSatser.hentSatsType() == AktivitetspengerSatsType.HØY,
            Satsberegner.beregnDagsatsInklBarnetillegg(aktivitetspengerSatser),
            Satsberegner.beregnBarnetilleggSats(satserGrunnlag),
            segment.getFom()
        );
    }

    private static SatsOgBeregningDto byggSatsOgBeregning(SequencedCollection<LocalDateSegment<AktivitetspengerSatser>> beregningOgSatsSegmenter) {
        var satsTyper = beregningOgSatsSegmenter.stream()
            .map(it -> it.getValue().hentSatsType())
            .collect(Collectors.toSet());

        if (satsTyper.size() > 2) {
            throw new IllegalStateException("Brevet støtter ikke beregninger med besteberegning, lav og høy sats samtdig.");
        }

        var tidligsteSegment = beregningOgSatsSegmenter.getFirst();
        var tidligsteSatsOgBeregning = tidligsteSegment.getValue();
        var grunnsatsType = tidligsteSatsOgBeregning.utledGrunnsatsBenyttet();
        var harLavSatstype = UngdomsytelseSatsType.LAV.equals(tidligsteSatsOgBeregning.satsGrunnlag().satsType());

        var beregningsgrunnlag = BEREGNINGSGRUNNLAG.equals(grunnsatsType) ?
            lagBeregningsgrunnlagDto(tidligsteSatsOgBeregning.beregningsgrunnlag()) :
            null;

        var minsteYtelsegrunnlag = MINSTEYTELSE.equals(grunnsatsType) ?
            mapTilSatsgrunnlagDto(tidligsteSegment) :
            null;

        var senesteSegment = beregningOgSatsSegmenter.getLast();
        var senesteSats = senesteSegment.getValue().satsGrunnlag();
        var minsteYtelsegrunnlagOvergangTilHøySats = satsTyper.size() > 1 ? kontrollerOgLagOvergangTilHøySats(senesteSegment) :  null;
        var grunnbeløp = tilHeltall(senesteSats.grunnbeløp());

        var barnetillegg = senesteSats.antallBarn() > 0
            ? lagBarnetilleggDto(tidligsteSegment, senesteSegment)
            : null;


        return new SatsOgBeregningDto(
            Sats.HØY.getFomAlder(),
            harLavSatstype,
            beregningsgrunnlag,
            minsteYtelsegrunnlag,   // Vil inneholde LAV (eller HØY hvis kun høy sats)
            minsteYtelsegrunnlagOvergangTilHøySats,
            grunnbeløp,
            barnetillegg
        );
    }

    private static BarnetilleggDto lagBarnetilleggDto(
        LocalDateSegment<AktivitetspengerSatser> tidligsteSegment,
        LocalDateSegment<AktivitetspengerSatser> senesteSegment) {

        var virkningstidspunkt = tidligsteSegment.getFom();
        var satsIPerioden = BarnetilleggSatsTidslinje.BARNETILLEGG_DAGSATS
            .intersection(new LocalDateInterval(virkningstidspunkt, senesteSegment.getTom()));
        var dagsatsBarnetillegg = tilHeltall(satsIPerioden.segmenter().getFirst().getValue());
        var satsøkning = satsIPerioden.stream().skip(1)
            .filter(segment -> !segment.getFom().isAfter(virkningstidspunkt.plusMonths(1)))
            .findFirst()
            .orElse(null);

        return new BarnetilleggDto(
            Satsberegner.tallTilNorskHunkjønnTekst(senesteSegment.getValue().satsGrunnlag().antallBarn()),
            senesteSegment.getValue().satsGrunnlag().antallBarn() > 1,
            dagsatsBarnetillegg,
            satsøkning == null ? null : satsøkning.getFom(),
            satsøkning == null ? null : tilHeltall(satsøkning.getValue())
        );
    }

    private static SatsgrunnlagDto kontrollerOgLagOvergangTilHøySats(LocalDateSegment<AktivitetspengerSatser> senesteSatsSegment) {
        var senesteSats = senesteSatsSegment.getValue();
        if (senesteSats.hentSatsType() != AktivitetspengerSatsType.HØY) {
            throw new IllegalStateException("Forventet at nyeste sats skulle være høy når det er flere satser, men var %s for periode %s".formatted(senesteSats.hentSatsType(), senesteSatsSegment.getLocalDateInterval()));
        }
        return mapTilSatsgrunnlagDto(senesteSatsSegment);
    }

    private static SatsgrunnlagDto mapTilSatsgrunnlagDto(LocalDateSegment<AktivitetspengerSatser> satser) {
        var satsgrunnlag = satser.getValue().satsGrunnlag();
        return new SatsgrunnlagDto(
            Satsberegner.lagGrunnbeløpFaktorTekst(satser),
            tilHeltall(satsgrunnlag.minsteytelse()),
            tilHeltall(satsgrunnlag.dagsats())
        );
    }

    // Siste lignede år avkortet gir alltid 6G i resultatet, fordi det da er minst like høyt som gjennomsnittet av de avkortede årene
    private static BeregningDto lagBeregningsgrunnlagDto(Beregningsgrunnlag beregningsgrunnlag) {
        var sisteLignedeÅr = beregningsgrunnlag.getSisteLignedeÅr();
        var beregningInput = beregningsgrunnlag.getBeregningInput();
        var årAvkortetMotSeksG = new PgiKalkulator(beregningInput).finnÅrAvkortetMotSeksG();
        var avkortetMotSeksG = årAvkortetMotSeksG.contains(sisteLignedeÅr) || årAvkortetMotSeksG.size() > 2;

        return new BeregningDto(
            sisteLignedeÅr.toString(),
            beregningsgrunnlag.utledBesteBeregningResultatType(),
            beregningsgrunnlag.getBeregnetPrAar(),
            tilHeltall(beregningsgrunnlag.getDagsats()),
            avkortetMotSeksG
        );
    }

    private LocalDate bestemDagensDato() {
        //Kan ikke injectes i konstruktør fordi den settes én gang for hele testkjøringen pga application scoped
        var overrideDagensDatoForTest = Environment.current().getProperty("BREV_DAGENS_DATO_TEST", LocalDate.class);
        return Environment.current().isLocal() && overrideDagensDatoForTest != null ? overrideDagensDatoForTest : LocalDate.now();
    }
}
