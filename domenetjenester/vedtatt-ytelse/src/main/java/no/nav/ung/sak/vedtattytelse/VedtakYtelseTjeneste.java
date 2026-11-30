package no.nav.ung.sak.vedtattytelse;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.kontrakt.ekstern.ytelse.BarnetilleggPeriode;
import no.nav.ung.sak.kontrakt.ekstern.ytelse.BarnetilleggResponse;
import no.nav.ung.sak.kontrakt.ekstern.ytelse.BarnetilleggVedtak;
import no.nav.ung.sak.kontrakt.ekstern.ytelse.Ytelse;
import no.nav.ung.sak.kontrakt.ekstern.ytelse.YtelsePeriode;
import no.nav.ung.sak.kontrakt.ekstern.ytelse.YtelseResponse;
import no.nav.ung.sak.kontrakt.ekstern.ytelse.YtelseType;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.Periode;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.Map;

/**
 * Henter lagrede AVP- og UPY-vedtak for en person.
 * <p>
 * Kun gjeldende (aktive) vedtak med minst én periode som overlapper forespørselen tas med. Periodene kuttes ikke.
 * Kalleren slår opp alle aktørIder for personen, også historiske, slik at modulen ikke er avhengig av PDL.
 * <p>
 * Vedtak og barnetillegg hentes hver for seg, slik at konsumenter bare får opplysningene de har behov for.
 */
@ApplicationScoped
public class VedtakYtelseTjeneste {

    private static final Map<FagsakYtelseType, YtelseType> YTELSER = Map.of(
        FagsakYtelseType.UNGDOMSYTELSE, YtelseType.UNGDOMSPROGRAMYTELSE,
        FagsakYtelseType.AKTIVITETSPENGER, YtelseType.AKTIVITETSPENGER);

    // Vedtakstidspunkt lagres uten tidssone, i norsk tid
    private static final ZoneId NORSK_TID = ZoneId.of("Europe/Oslo");

    private VedtakYtelseRepository vedtakYtelseRepository;

    VedtakYtelseTjeneste() {
        // for CDI proxy
    }

    @Inject
    public VedtakYtelseTjeneste(VedtakYtelseRepository vedtakYtelseRepository) {
        this.vedtakYtelseRepository = vedtakYtelseRepository;
    }

    public YtelseResponse hentVedtak(Collection<AktørId> aktørIder, Periode periode) {
        var forespurtPeriode = DatoIntervallEntitet.fraOgMedTilOgMed(periode.getFom(), periode.getTom());
        var vedtak = vedtakYtelseRepository.hentAktiveVedtakSomOverlapper(aktørIder, YTELSER.keySet(), periode.getFom(), periode.getTom())
            .stream()
            .filter(v -> harAnvisningSomOverlapper(v, forespurtPeriode))
            .map(VedtakYtelseTjeneste::tilVedtak)
            .toList();
        return new YtelseResponse(vedtak);
    }

    /**
     * Barnetillegg i gjeldende vedtak. Bare perioder med barnetillegg tas med, og like perioder som følger etter hverandre
     * slås sammen, siden anvisningene også er splittet på dagsats. Bare vedtak med minst én barnetilleggsperiode som
     * overlapper forespørselen tas med.
     */
    public BarnetilleggResponse hentBarnetillegg(Collection<AktørId> aktørIder, Periode periode) {
        var forespurtPeriode = DatoIntervallEntitet.fraOgMedTilOgMed(periode.getFom(), periode.getTom());
        var vedtak = vedtakYtelseRepository.hentAktiveVedtakSomOverlapper(aktørIder, YTELSER.keySet(), periode.getFom(), periode.getTom())
            .stream()
            .map(VedtakYtelseTjeneste::tilBarnetilleggVedtak)
            .filter(v -> v.perioder().stream().anyMatch(p -> DatoIntervallEntitet.fraOgMedTilOgMed(p.fom(), p.tom()).overlapper(forespurtPeriode)))
            .toList();
        return new BarnetilleggResponse(vedtak);
    }

    private static boolean harAnvisningSomOverlapper(VedtakYtelse vedtak, DatoIntervallEntitet forespurtPeriode) {
        return vedtak.getAnvisninger().stream().anyMatch(a -> a.getPeriode().overlapper(forespurtPeriode));
    }

    private static Ytelse tilVedtak(VedtakYtelse vedtak) {
        return new Ytelse(
            YTELSER.get(vedtak.getYtelseType()),
            vedtak.getSaksnummer().getVerdi(),
            vedtak.getVedtakReferanse(),
            tilVedtattTidspunkt(vedtak),
            vedtak.getAnvisninger().stream().map(VedtakYtelseTjeneste::tilPeriode).toList());
    }

    /**
     * Dagsats rundes av til hele kroner i beregningen, og beløp er dagsats ganget med virkedager. Feiler hvis et beløp
     * likevel har øre, i stedet for å runde av stille.
     */
    private static YtelsePeriode tilPeriode(YtelseAnvist anvisning) {
        return new YtelsePeriode(
            anvisning.getPeriode().getFomDato(),
            anvisning.getPeriode().getTomDato(),
            anvisning.getDagsats().map(BigDecimal::intValueExact).orElse(null),
            anvisning.getBeløp().map(BigDecimal::intValueExact).orElse(null));
    }

    /**
     * Natten vi går over til vintertid kommer timen mellom kl. 02 og 03 to ganger. Tidspunktet er lagret uten tidssone,
     * så vi kan ikke skille dem, og velger sommertid. Vedtak fattet i den andre timen blir derfor én time for tidlig.
     */
    private static OffsetDateTime tilVedtattTidspunkt(VedtakYtelse vedtak) {
        return vedtak.getVedtattTidspunkt().atZone(NORSK_TID).toOffsetDateTime();
    }

    private static BarnetilleggVedtak tilBarnetilleggVedtak(VedtakYtelse vedtak) {
        var segmenter = vedtak.getAnvisninger().stream()
            .filter(a -> a.getAntallBarn().orElse(0) > 0)
            .map(VedtakYtelseTjeneste::tilBarnetilleggSegment)
            .toList();
        var perioder = new LocalDateTimeline<>(segmenter).compress().toSegments().stream()
            .map(s -> new BarnetilleggPeriode(s.getFom(), s.getTom(), s.getValue().antallBarn(), s.getValue().dagsatsBarnetillegg()))
            .toList();
        return new BarnetilleggVedtak(
            YTELSER.get(vedtak.getYtelseType()),
            vedtak.getSaksnummer().getVerdi(),
            vedtak.getVedtakReferanse(),
            tilVedtattTidspunkt(vedtak),
            perioder);
    }

    private static LocalDateSegment<Barnetillegg> tilBarnetilleggSegment(YtelseAnvist anvisning) {
        // Antall barn og dagsats lagres alltid sammen
        var dagsats = anvisning.getDagsatsBarnetillegg()
            .orElseThrow(() -> new IllegalStateException("Anvisning med barnetillegg mangler dagsats for barnetillegg: " + anvisning.getPeriode()));
        return new LocalDateSegment<>(anvisning.getPeriode().getFomDato(), anvisning.getPeriode().getTomDato(),
            new Barnetillegg(anvisning.getAntallBarn().orElseThrow(), dagsats));
    }

    private record Barnetillegg(int antallBarn, int dagsatsBarnetillegg) {
    }
}
