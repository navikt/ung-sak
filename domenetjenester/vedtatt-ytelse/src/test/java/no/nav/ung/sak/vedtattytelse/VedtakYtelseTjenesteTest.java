package no.nav.ung.sak.vedtattytelse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import no.nav.k9.felles.testutilities.cdi.CdiAwareExtension;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.sak.db.util.JpaExtension;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.kontrakt.ekstern.ytelse.BarnetilleggPeriode;
import no.nav.ung.sak.kontrakt.ekstern.ytelse.BarnetilleggResponse;
import no.nav.ung.sak.kontrakt.ekstern.ytelse.Ytelse;
import no.nav.ung.sak.kontrakt.ekstern.ytelse.YtelsePeriode;
import no.nav.ung.sak.kontrakt.ekstern.ytelse.YtelseResponse;
import no.nav.ung.sak.kontrakt.ekstern.ytelse.YtelseType;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.Periode;
import no.nav.ung.sak.typer.Saksnummer;

@ExtendWith(CdiAwareExtension.class)
@ExtendWith(JpaExtension.class)
class VedtakYtelseTjenesteTest {

    private static final LocalDate JAN_FOM = LocalDate.of(2026, 1, 1);
    private static final LocalDate JAN_TOM = LocalDate.of(2026, 1, 31);
    private static final LocalDate FEB_FOM = LocalDate.of(2026, 2, 1);
    private static final LocalDate FEB_TOM = LocalDate.of(2026, 2, 28);
    private static final LocalDate MAR_FOM = LocalDate.of(2026, 3, 1);
    private static final LocalDate MAR_TOM = LocalDate.of(2026, 3, 31);
    private static final LocalDate APR_FOM = LocalDate.of(2026, 4, 1);
    private static final LocalDate APR_TOM = LocalDate.of(2026, 4, 30);
    private static final LocalDateTime VEDTATT = LocalDateTime.of(2026, 1, 5, 12, 0);
    private static final OffsetDateTime VEDTATT_VINTERTID = OffsetDateTime.of(VEDTATT, ZoneOffset.ofHours(1));

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @Inject
    private EntityManager entityManager;

    private VedtakYtelseRepository vedtakYtelseRepository;
    private VedtakYtelseTjeneste tjeneste;
    private AktørId aktørId;

    @BeforeEach
    void setUp() {
        vedtakYtelseRepository = new VedtakYtelseRepository(entityManager);
        tjeneste = new VedtakYtelseTjeneste(vedtakYtelseRepository);
        aktørId = AktørId.dummy();
    }

    @Test
    void skal_returnere_gjeldende_vedtak_med_perioder() {
        var sak = lagSak(FagsakYtelseType.AKTIVITETSPENGER, aktørId);
        var vedtakReferanse = UUID.randomUUID();
        lagreVedtak(sak, vedtakReferanse, VEDTATT, DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, MAR_TOM),
            beregnet(JAN_FOM, JAN_TOM, "800", "9600", 2, 74),
            ikkeBeregnet(FEB_FOM, MAR_TOM, 2, 74));

        var resultat = hent(JAN_FOM, APR_TOM);

        assertThat(VALIDATOR.validate(resultat)).isEmpty();
        assertThat(resultat.vedtak()).singleElement().satisfies(vedtak -> {
            assertThat(vedtak.ytelse()).isEqualTo(YtelseType.AKTIVITETSPENGER);
            assertThat(vedtak.saksnummer()).isEqualTo(sak.saksnummer().getVerdi());
            assertThat(vedtak.vedtakReferanse()).isEqualTo(vedtakReferanse);
            assertThat(vedtak.vedtattTidspunkt()).isEqualTo(VEDTATT_VINTERTID);
            assertThat(vedtak.perioder()).containsExactly(
                new YtelsePeriode(JAN_FOM, JAN_TOM, 800, 9600),
                new YtelsePeriode(FEB_FOM, MAR_TOM, null, null));
        });
    }

    @Test
    void skal_returnere_vedtakstidspunkt_med_norsk_tidssone_ved_sommertid() {
        var vedtattISommertid = LocalDateTime.of(2026, 7, 1, 12, 0);
        lagreVedtak(lagSak(FagsakYtelseType.AKTIVITETSPENGER, aktørId), UUID.randomUUID(), vedtattISommertid,
            DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, JAN_TOM), ikkeBeregnet(JAN_FOM, JAN_TOM));

        var resultat = hent(JAN_FOM, JAN_TOM);

        assertThat(resultat.vedtak()).singleElement()
            .satisfies(vedtak -> assertThat(vedtak.vedtattTidspunkt()).isEqualTo(OffsetDateTime.of(vedtattISommertid, ZoneOffset.ofHours(2))));
    }

    @Test
    void skal_velge_sommertid_når_vedtakstidspunktet_er_tvetydig_ved_overgang_til_vintertid() {
        var vedtattITimenSomGjentas = LocalDateTime.of(2026, 10, 25, 2, 30);
        lagreVedtak(lagSak(FagsakYtelseType.AKTIVITETSPENGER, aktørId), UUID.randomUUID(), vedtattITimenSomGjentas,
            DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, JAN_TOM), ikkeBeregnet(JAN_FOM, JAN_TOM));

        var resultat = hent(JAN_FOM, JAN_TOM);

        assertThat(resultat.vedtak()).singleElement()
            .satisfies(vedtak -> assertThat(vedtak.vedtattTidspunkt()).isEqualTo(OffsetDateTime.of(vedtattITimenSomGjentas, ZoneOffset.ofHours(2))));
    }

    @Test
    void skal_feile_i_stedet_for_å_runde_av_beløp_med_øre() {
        lagreVedtak(lagSak(FagsakYtelseType.AKTIVITETSPENGER, aktørId), UUID.randomUUID(), VEDTATT,
            DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, JAN_TOM), beregnet(JAN_FOM, JAN_TOM, "800.50", "17611", 0, 0));

        assertThatThrownBy(() -> hent(JAN_FOM, JAN_TOM)).isInstanceOf(ArithmeticException.class);
    }

    @Test
    void skal_returnere_perioder_med_0_kr() {
        var sak = lagSak(FagsakYtelseType.UNGDOMSYTELSE, aktørId);
        lagreVedtak(sak, UUID.randomUUID(), VEDTATT, DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, JAN_TOM),
            beregnet(JAN_FOM, JAN_TOM, "0", "0", 0, 0));

        var periode = enestePeriode(hent(JAN_FOM, JAN_TOM));

        assertThat(periode.dagsats()).isZero();
        assertThat(periode.beløp()).isZero();
    }

    @Test
    void skal_hente_vedtak_for_alle_aktørIder() {
        var historiskAktørId = AktørId.dummy();
        lagreVedtak(lagSak(FagsakYtelseType.UNGDOMSYTELSE, aktørId), UUID.randomUUID(), VEDTATT,
            DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, JAN_TOM), ikkeBeregnet(JAN_FOM, JAN_TOM));
        lagreVedtak(lagSak(FagsakYtelseType.AKTIVITETSPENGER, historiskAktørId), UUID.randomUUID(), VEDTATT,
            DatoIntervallEntitet.fraOgMedTilOgMed(FEB_FOM, MAR_TOM), ikkeBeregnet(FEB_FOM, MAR_TOM));

        var resultat = tjeneste.hentVedtak(Set.of(aktørId, historiskAktørId), new Periode(JAN_FOM, APR_TOM));

        assertThat(resultat.vedtak()).extracting(Ytelse::ytelse)
            .containsExactlyInAnyOrder(YtelseType.UNGDOMSPROGRAMYTELSE, YtelseType.AKTIVITETSPENGER);
    }

    @Test
    void skal_returnere_tomt_svar_uten_aktørIder() {
        lagreVedtak(lagSak(FagsakYtelseType.UNGDOMSYTELSE, aktørId), UUID.randomUUID(), VEDTATT,
            DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, JAN_TOM), ikkeBeregnet(JAN_FOM, JAN_TOM));

        assertThat(tjeneste.hentVedtak(Set.of(), new Periode(JAN_FOM, APR_TOM)).vedtak()).isEmpty();
    }

    @Test
    void skal_ikke_returnere_andre_ytelser() {
        lagreVedtak(lagSak(FagsakYtelseType.OMSORGSPENGER, aktørId), UUID.randomUUID(), VEDTATT,
            DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, JAN_TOM), ikkeBeregnet(JAN_FOM, JAN_TOM));

        assertThat(hent(JAN_FOM, APR_TOM).vedtak()).isEmpty();
    }

    @Test
    void skal_ikke_returnere_noe_når_innvilgelse_er_revurdert_til_avslag() {
        var sak = lagSak(FagsakYtelseType.AKTIVITETSPENGER, aktørId);
        lagreVedtak(sak, UUID.randomUUID(), VEDTATT, DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, MAR_TOM), ikkeBeregnet(JAN_FOM, MAR_TOM));
        var avslagsdato = LocalDate.of(2026, 2, 10);
        lagreVedtak(sak, UUID.randomUUID(), avslagsdato.atStartOfDay(), DatoIntervallEntitet.fraOgMedTilOgMed(avslagsdato, avslagsdato));

        var resultat = hent(JAN_FOM, APR_TOM);

        assertThat(resultat.vedtak()).isEmpty();
    }

    @Test
    void skal_kun_returnere_gjeldende_vedtak() {
        var sak = lagSak(FagsakYtelseType.UNGDOMSYTELSE, aktørId);
        lagreVedtak(sak, UUID.randomUUID(), VEDTATT, DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, JAN_TOM), ikkeBeregnet(JAN_FOM, JAN_TOM));
        var gjeldende = UUID.randomUUID();
        lagreVedtak(sak, gjeldende, VEDTATT.plusDays(10), DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, MAR_TOM), ikkeBeregnet(JAN_FOM, MAR_TOM));

        var resultat = hent(JAN_FOM, APR_TOM);

        assertThat(resultat.vedtak()).extracting(Ytelse::vedtakReferanse).containsExactly(gjeldende);
    }

    @Test
    void skal_ikke_returnere_vedtak_når_forespørselen_kun_treffer_hull_mellom_periodene() {
        var sak = lagSak(FagsakYtelseType.AKTIVITETSPENGER, aktørId);
        lagreVedtak(sak, UUID.randomUUID(), VEDTATT, DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, APR_TOM),
            ikkeBeregnet(JAN_FOM, JAN_TOM),
            ikkeBeregnet(APR_FOM, APR_TOM));

        var iHullet = hent(FEB_FOM, MAR_TOM);
        var overlapperPeriode = hent(MAR_TOM, APR_FOM);

        assertThat(iHullet.vedtak()).isEmpty();
        assertThat(overlapperPeriode.vedtak()).singleElement()
            .satisfies(vedtak -> assertThat(vedtak.perioder()).as("periodene kuttes ikke").hasSize(2));
    }

    @Test
    void skal_returnere_barnetillegg_og_slå_sammen_like_perioder() {
        var sak = lagSak(FagsakYtelseType.AKTIVITETSPENGER, aktørId);
        var vedtakReferanse = UUID.randomUUID();
        lagreVedtak(sak, vedtakReferanse, VEDTATT, DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, APR_TOM),
            beregnet(JAN_FOM, JAN_TOM, "800", "17600", 2, 74),
            beregnet(FEB_FOM, FEB_TOM, "700", "14000", 2, 74),
            ikkeBeregnet(MAR_FOM, MAR_TOM, 3, 111),
            ikkeBeregnet(APR_FOM, APR_TOM, 0, 0));

        var resultat = hentBarnetillegg(JAN_FOM, APR_TOM);

        assertThat(VALIDATOR.validate(resultat)).isEmpty();
        assertThat(resultat.vedtak()).singleElement().satisfies(vedtak -> {
            assertThat(vedtak.ytelse()).isEqualTo(YtelseType.AKTIVITETSPENGER);
            assertThat(vedtak.saksnummer()).isEqualTo(sak.saksnummer().getVerdi());
            assertThat(vedtak.vedtakReferanse()).isEqualTo(vedtakReferanse);
            assertThat(vedtak.vedtattTidspunkt()).isEqualTo(VEDTATT_VINTERTID);
            assertThat(vedtak.perioder()).as("perioder uten barn utelates, like naboperioder slås sammen").containsExactly(
                new BarnetilleggPeriode(JAN_FOM, FEB_TOM, 2, 74),
                new BarnetilleggPeriode(MAR_FOM, MAR_TOM, 3, 111));
        });
    }

    @Test
    void skal_ikke_slå_sammen_barnetillegg_med_hull_mellom_periodene() {
        var sak = lagSak(FagsakYtelseType.UNGDOMSYTELSE, aktørId);
        lagreVedtak(sak, UUID.randomUUID(), VEDTATT, DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, APR_TOM),
            ikkeBeregnet(JAN_FOM, JAN_TOM, 1, 37),
            ikkeBeregnet(APR_FOM, APR_TOM, 1, 37));

        var resultat = hentBarnetillegg(JAN_FOM, APR_TOM);

        assertThat(resultat.vedtak()).singleElement().satisfies(vedtak -> assertThat(vedtak.perioder()).containsExactly(
            new BarnetilleggPeriode(JAN_FOM, JAN_TOM, 1, 37),
            new BarnetilleggPeriode(APR_FOM, APR_TOM, 1, 37)));
    }

    @Test
    void skal_ikke_returnere_vedtak_uten_barnetillegg() {
        lagreVedtak(lagSak(FagsakYtelseType.UNGDOMSYTELSE, aktørId), UUID.randomUUID(), VEDTATT,
            DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, MAR_TOM),
            beregnet(JAN_FOM, JAN_TOM, "800", "17600", 0, 0),
            ikkeBeregnet(FEB_FOM, MAR_TOM));

        assertThat(hentBarnetillegg(JAN_FOM, APR_TOM).vedtak()).isEmpty();
    }

    @Test
    void skal_kun_returnere_barnetillegg_når_en_barnetilleggsperiode_overlapper_uten_å_kutte_perioden() {
        lagreVedtak(lagSak(FagsakYtelseType.AKTIVITETSPENGER, aktørId), UUID.randomUUID(), VEDTATT,
            DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, MAR_TOM),
            ikkeBeregnet(JAN_FOM, JAN_TOM, 0, 0),
            ikkeBeregnet(FEB_FOM, MAR_TOM, 1, 37));

        var kunPeriodeUtenBarn = hentBarnetillegg(JAN_FOM, JAN_TOM);
        var overlapperBarnetillegg = hentBarnetillegg(MAR_TOM, APR_TOM);

        assertThat(kunPeriodeUtenBarn.vedtak()).isEmpty();
        assertThat(overlapperBarnetillegg.vedtak()).singleElement()
            .satisfies(vedtak -> assertThat(vedtak.perioder()).containsExactly(new BarnetilleggPeriode(FEB_FOM, MAR_TOM, 1, 37)));
    }

    @Test
    void skal_kun_returnere_barnetillegg_fra_gjeldende_vedtak() {
        var sak = lagSak(FagsakYtelseType.AKTIVITETSPENGER, aktørId);
        lagreVedtak(sak, UUID.randomUUID(), VEDTATT, DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, MAR_TOM), ikkeBeregnet(JAN_FOM, MAR_TOM, 2, 74));
        lagreVedtak(sak, UUID.randomUUID(), VEDTATT.plusDays(10), DatoIntervallEntitet.fraOgMedTilOgMed(JAN_FOM, MAR_TOM), ikkeBeregnet(JAN_FOM, MAR_TOM, 0, 0));

        assertThat(hentBarnetillegg(JAN_FOM, APR_TOM).vedtak()).isEmpty();
    }

    private record Sak(FagsakYtelseType ytelseType, AktørId aktørId, Saksnummer saksnummer) {
    }

    private static Sak lagSak(FagsakYtelseType ytelseType, AktørId aktør) {
        return new Sak(ytelseType, aktør, new Saksnummer("SAM" + ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_999_999_999L)));
    }

    private void lagreVedtak(Sak sak, UUID vedtakReferanse, LocalDateTime vedtatt, DatoIntervallEntitet periode, YtelseAnvist... anvisninger) {
        var builder = VedtakYtelse.builder()
            .medAktørId(sak.aktørId())
            .medSaksnummer(sak.saksnummer())
            .medYtelseType(sak.ytelseType())
            .medVedtakReferanse(vedtakReferanse)
            .medVedtattTidspunkt(vedtatt)
            .medPeriode(periode);
        for (var anvisning : anvisninger) {
            builder.leggTilAnvisning(anvisning);
        }
        vedtakYtelseRepository.lagre(builder.build());
    }

    private static YtelseAnvist beregnet(LocalDate fom, LocalDate tom, String dagsats, String beløp, int antallBarn, int dagsatsBarnetillegg) {
        return YtelseAnvist.builder(DatoIntervallEntitet.fraOgMedTilOgMed(fom, tom))
            .medDagsats(new BigDecimal(dagsats))
            .medBeløp(new BigDecimal(beløp))
            .medAntallBarn(antallBarn)
            .medDagsatsBarnetillegg(dagsatsBarnetillegg)
            .build();
    }

    private static YtelseAnvist ikkeBeregnet(LocalDate fom, LocalDate tom) {
        return YtelseAnvist.builder(DatoIntervallEntitet.fraOgMedTilOgMed(fom, tom)).build();
    }

    private static YtelseAnvist ikkeBeregnet(LocalDate fom, LocalDate tom, int antallBarn, int dagsatsBarnetillegg) {
        return YtelseAnvist.builder(DatoIntervallEntitet.fraOgMedTilOgMed(fom, tom))
            .medAntallBarn(antallBarn)
            .medDagsatsBarnetillegg(dagsatsBarnetillegg)
            .build();
    }

    private YtelseResponse hent(LocalDate fom, LocalDate tom) {
        return tjeneste.hentVedtak(Set.of(aktørId), new Periode(fom, tom));
    }

    private BarnetilleggResponse hentBarnetillegg(LocalDate fom, LocalDate tom) {
        return tjeneste.hentBarnetillegg(Set.of(aktørId), new Periode(fom, tom));
    }

    private static YtelsePeriode enestePeriode(YtelseResponse resultat) {
        assertThat(resultat.vedtak()).hasSize(1);
        List<YtelsePeriode> perioder = resultat.vedtak().getFirst().perioder();
        assertThat(perioder).hasSize(1);
        return perioder.getFirst();
    }
}
