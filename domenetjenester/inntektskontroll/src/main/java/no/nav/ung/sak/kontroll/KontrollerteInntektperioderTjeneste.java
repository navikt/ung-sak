package no.nav.ung.sak.kontroll;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.ung.sak.behandlingslager.tilkjentytelse.KontrollertInntektPeriode;
import no.nav.ung.sak.behandlingslager.tilkjentytelse.TilkjentYtelseRepository;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * Tjeneste for oppretting og uthenting av kontrollerte perioder for rapportert inntekt
 * <p>
 * Perioder med kontrollert inntekt styrer hvilke perioder som det lages tilkjent ytelse perioder for og hvilke perioder som sendes over til økonomi.
 */
@Dependent
public class KontrollerteInntektperioderTjeneste {

    private static final Logger LOG = LoggerFactory.getLogger(KontrollerteInntektperioderTjeneste.class);
    private final TilkjentYtelseRepository tilkjentYtelseRepository;
    private final RelevanteKontrollperioderUtleder relevanteKontrollperioderUtleder;


    @Inject
    public KontrollerteInntektperioderTjeneste(TilkjentYtelseRepository tilkjentYtelseRepository,
                                               RelevanteKontrollperioderUtleder relevanteKontrollperioderUtleder) {
        this.tilkjentYtelseRepository = tilkjentYtelseRepository;
        this.relevanteKontrollperioderUtleder = relevanteKontrollperioderUtleder;
    }

    public void opprettKontrollerteInntekterPerioderFraBruker(Long behandlingId,
                                                              LocalDateTimeline<Inntektsresultat> inntektsresultat,
                                                              LocalDateTimeline<RapporterteInntekter> rapporterteInntekter,
                                                              String input,
                                                              String sporing) {
        final var kontrollertePerioder = mapAutomatiskKontrollerteInntektperioder(
            inntektsresultat,
            rapporterteInntekter
        );
        LOG.info("Lagrer inntekt fra bruker: {}", kontrollertePerioder);


        final var allePerioder = utvidEksisterendePerioder(behandlingId, kontrollertePerioder);

        tilkjentYtelseRepository.lagreKontrollertePerioder(behandlingId, allePerioder, input, sporing);
    }

    /**
     * Fjerner kontrollert inntekt for perioder som er fritatt for kontroll, har bortfalt eller skal vurderes på nytt.
     *
     * @param behandlingId BehandlingId
     */
    public void ryddPerioderFritattForKontrollEllerTilVurderingIBehandlingen(Long behandlingId) {
        beholdPerioderSomOverlapper(behandlingId,
            relevant -> relevant.disjoint(relevanteKontrollperioderUtleder.utledPerioderForKontrollAvInntekt(behandlingId)));
    }

    /**
     * Fjerner kontrollert inntekt for perioder som er fritatt for kontroll eller har bortfalt. Perioder til vurdering
     * beholdes, i motsetning til {@link #ryddPerioderFritattForKontrollEllerTilVurderingIBehandlingen(Long)}.
     * <p>
     * Brukes når kontrollperioder eller grunnlaget for relevante måneder er kopiert fra en annen behandling etter at
     * behandlingen har ryddet i inntektskontrollen.
     *
     * @param behandlingId BehandlingId
     */
    public void fjernPerioderSomIkkeErRelevanteForKontroll(Long behandlingId) {
        beholdPerioderSomOverlapper(behandlingId, UnaryOperator.identity());
    }

    private void beholdPerioderSomOverlapper(Long behandlingId,
                                             UnaryOperator<LocalDateTimeline<RelevanteKontrollperioderUtleder.InfoOmRådata>> tidslinjeSomBeholdesUtleder) {
        final var kontrollertInntektPerioder = tilkjentYtelseRepository.hentKontrollertInntektPerioder(behandlingId);
        if (kontrollertInntektPerioder.isEmpty()) {
            return;
        }

        final var relevantForKontrollTidslinje = relevanteKontrollperioderUtleder.utledPerioderRelevantForKontrollAvInntekt(behandlingId);
        if (relevantForKontrollTidslinje.isEmpty()) {
            tilkjentYtelseRepository.lagre(behandlingId, new ArrayList<>());
        } else {
            final var tidslinjeSomBeholdes = tidslinjeSomBeholdesUtleder.apply(relevantForKontrollTidslinje);
            final var eksisterendePerioder = kontrollertInntektPerioder.get().getPerioder();
            final var perioderSomBeholdes = eksisterendePerioder.stream()
                .filter(it -> !tidslinjeSomBeholdes.intersection(it.getPeriode().toLocalDateInterval()).isEmpty())
                .toList();


            var perioderSomFjernes = eksisterendePerioder.stream()
                .filter(it -> tidslinjeSomBeholdes.intersection(it.getPeriode().toLocalDateInterval()).isEmpty())
                .toList();

            if (!perioderSomFjernes.isEmpty()) {
                LOG.info("Fjerner kontrollerte perioder. Perioder som beholdes: {}, perioder som fjernes: {}",
                    perioderSomBeholdes.size(), perioderSomFjernes.size());
                tilkjentYtelseRepository.lagre(behandlingId, perioderSomBeholdes.stream().map(KontrollertInntektPeriode::new).toList());
            }
        }
    }

    public List<KontrollertInntektPeriode> finnPerioderKontrollertIBehandling(Long behandlingId) {
        final var kontrollertInntektPerioder = tilkjentYtelseRepository.hentKontrollertInntektPerioder(behandlingId);
        if (kontrollertInntektPerioder.isEmpty()) {
            return List.of();
        }
        final var tidslinjeTilVurdering = relevanteKontrollperioderUtleder.utledPerioderForKontrollAvInntekt(behandlingId);
        final var eksisterendePerioder = kontrollertInntektPerioder.get().getPerioder();
        return eksisterendePerioder.stream()
            .filter(it -> !tidslinjeTilVurdering.intersection(it.getPeriode().toLocalDateInterval()).isEmpty())
            .toList();
    }

    private ArrayList<KontrollertInntektPeriode> utvidEksisterendePerioder(Long behandlingId, List<KontrollertInntektPeriode> nyePerioder) {
        final var eksisterende = tilkjentYtelseRepository.hentKontrollertInntektPerioder(behandlingId);

        final var eksisterendePerioderSomSkalBeholdes = eksisterende.stream()
            .flatMap(it -> it.getPerioder().stream())
            .filter(p -> nyePerioder.stream().map(KontrollertInntektPeriode::getPeriode).noneMatch(p2 -> p.getPeriode().overlapper(p2)))
            .map(KontrollertInntektPeriode::new).toList();
        final var allePerioder = new ArrayList<KontrollertInntektPeriode>();
        allePerioder.addAll(eksisterendePerioderSomSkalBeholdes);
        allePerioder.addAll(nyePerioder);
        return allePerioder;
    }

    public void opprettKontrollerteInntekterPerioderEtterManuellVurdering(Long behandlingId, LocalDateTimeline<ManueltKontrollertInntekt> inntektTidslinje, LocalDateTimeline<RapporterteInntekter> rapportertInntektTidslinje) {
        final var kontrollertePerioder = mapManueltKontrollerteInntektperioder(inntektTidslinje, rapportertInntektTidslinje);
        tilkjentYtelseRepository.lagre(behandlingId, utvidEksisterendePerioder(behandlingId, kontrollertePerioder));
    }

    public void gjenopprettTilOriginal(Long originalBehandlingId, Long behandlingId) {
        tilkjentYtelseRepository.gjenopprettTilOriginal(originalBehandlingId, behandlingId);
    }

    public LocalDateTimeline<BigDecimal> hentTidslinje(Long behandlingId) {
        return tilkjentYtelseRepository.hentKontrollertInntektPerioder(behandlingId)
            .stream()
            .flatMap(it -> it.getPerioder().stream())
            .map(p -> new LocalDateTimeline<>(
                p.getPeriode().getFomDato(),
                p.getPeriode().getTomDato(),
                p.getInntekt())).reduce(LocalDateTimeline::crossJoin)
            .orElse(LocalDateTimeline.empty());
    }

    /**
     * Mapper til kontrollerte inntekter for automatisk vurdering
     *
     * @param inntektTidslinje              Rapportert inntekt tidslinje
     * @param rapporterteInntekterTidslinje
     * @return List med kontrollerte perioder
     */
    private static List<KontrollertInntektPeriode> mapAutomatiskKontrollerteInntektperioder(
        LocalDateTimeline<Inntektsresultat> inntektTidslinje,
        LocalDateTimeline<RapporterteInntekter> rapporterteInntekterTidslinje) {
        return inntektTidslinje.segmenter().stream().map(vurdertInntektTidslinjesegment -> {
                var rapporterteInntekter = Optional.ofNullable(rapporterteInntekterTidslinje.getSegment(vurdertInntektTidslinjesegment.getLocalDateInterval())).map(it -> it.getValue());
                return KontrollertInntektPeriode.ny()
                    .medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(vurdertInntektTidslinjesegment.getFom(), vurdertInntektTidslinjesegment.getTom()))
                    .medInntekt(InntektMedNedreGrense.summerForType(InntektType.ARBEIDSTAKER_ELLER_FRILANSER, vurdertInntektTidslinjesegment.getValue().inntekter()))
                    .medYtelse(InntektMedNedreGrense.summerForType(InntektType.YTELSE, vurdertInntektTidslinjesegment.getValue().inntekter()))
                    .medKilde(vurdertInntektTidslinjesegment.getValue().kilde())
                    .medErManueltVurdert(false)
                    .medRegisterInntekt(rapporterteInntekter.map(it -> it.registerRapporterteInntekter().stream().map(RapportertInntekt::beløp).reduce(BigDecimal::add).orElse(BigDecimal.ZERO)).orElse(BigDecimal.ZERO))
                    .medRapportertInntekt(rapporterteInntekter.map(it -> it.brukerRapporterteInntekter().stream().map(RapportertInntekt::beløp).reduce(BigDecimal::add).orElse(BigDecimal.ZERO)).orElse(BigDecimal.ZERO))
                    .build();
            }
        ).toList();
    }

    /**
     * Mapper tidslinje for manuelt vurderte data til kontrollerte inntekter
     *
     * @param inntektTidslinje           Manuelt kontrollert inntekt tidslinje
     * @param rapportertInntektTidslinje
     * @return List med kontrollerte perioder
     */
    private static List<KontrollertInntektPeriode> mapManueltKontrollerteInntektperioder(LocalDateTimeline<ManueltKontrollertInntekt> inntektTidslinje, LocalDateTimeline<RapporterteInntekter> rapportertInntektTidslinje) {
        return inntektTidslinje.segmenter().stream().map(
            s -> {
                var rapporterteInntekter = Optional.ofNullable(rapportertInntektTidslinje.getSegment(s.getLocalDateInterval())).map(it -> it.getValue());
                return KontrollertInntektPeriode.ny()
                    .medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(s.getFom(), s.getTom()))
                    .medInntekt(s.getValue().samletInntekt())
                    .medRegisterInntekt(rapporterteInntekter.map(it -> it.registerRapporterteInntekter().stream().map(RapportertInntekt::beløp).reduce(BigDecimal::add).orElse(BigDecimal.ZERO)).orElse(BigDecimal.ZERO))
                    .medRapportertInntekt(rapporterteInntekter.map(it -> it.brukerRapporterteInntekter().stream().map(RapportertInntekt::beløp).reduce(BigDecimal::add).orElse(BigDecimal.ZERO)).orElse(BigDecimal.ZERO))
                    .medKilde(s.getValue().kilde())
                    .medErManueltVurdert(true)
                    .medBegrunnelse(s.getValue().begrunnelse())
                    .build();
            }
        ).toList();
    }

}
