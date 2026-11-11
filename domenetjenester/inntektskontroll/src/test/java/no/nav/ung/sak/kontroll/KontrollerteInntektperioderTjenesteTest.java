package no.nav.ung.sak.kontroll;

import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.k9.felles.testutilities.cdi.UnitTestLookupInstanceImpl;
import no.nav.ung.kodeverk.kontroll.KontrollertInntektKilde;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.sak.behandlingslager.tilkjentytelse.KontrollertInntektPeriode;
import no.nav.ung.sak.behandlingslager.tilkjentytelse.KontrollertInntektPerioder;
import no.nav.ung.sak.behandlingslager.tilkjentytelse.TilkjentYtelseRepository;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class KontrollerteInntektperioderTjenesteTest {

    private static final LocalDate FOM = LocalDate.of(2025, 1, 1);
    private static final LocalDate TOM = LocalDate.of(2025, 1, 31);

    private TilkjentYtelseRepository tilkjentYtelseRepository;
    private RelevanteKontrollperioderUtleder relevanteKontrollperioderUtleder;
    private KontrollerteInntektperioderTjeneste tjeneste;

    @BeforeEach
    void setUp() {
        tilkjentYtelseRepository = mock(TilkjentYtelseRepository.class);
        relevanteKontrollperioderUtleder = mock(RelevanteKontrollperioderUtleder.class);
        when(tilkjentYtelseRepository.hentKontrollertInntektPerioder(anyLong())).thenReturn(Optional.empty());
        tjeneste = new KontrollerteInntektperioderTjeneste(tilkjentYtelseRepository, relevanteKontrollperioderUtleder);
    }

    @Test
    void skal_beholde_kontrollert_inntekt_i_første_aktivitetspengemåned() {
        var kontrollert = KontrollertInntektPeriode.ny()
            .medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(FOM, TOM))
            .medInntekt(BigDecimal.valueOf(5000))
            .medKilde(KontrollertInntektKilde.BRUKER)
            .build();
        when(tilkjentYtelseRepository.hentKontrollertInntektPerioder(1L)).thenReturn(
            Optional.of(KontrollertInntektPerioder.ny(1L).medPerioder(List.of(kontrollert)).build()));
        var utleder = new RelevanteKontrollperioderUtleder(
            null, null, null, new UnitTestLookupInstanceImpl<>(perioder -> LocalDateTimeline.empty()));
        var relevant = utleder.utledPerioderRelevantForKontrollAvInntekt(
            new LocalDateTimeline<>(FOM, TOM, YearMonth.from(FOM)), FagsakYtelseType.AKTIVITETSPENGER);
        when(relevanteKontrollperioderUtleder.utledPerioderRelevantForKontrollAvInntekt(1L)).thenReturn(relevant);
        when(relevanteKontrollperioderUtleder.utledPerioderForKontrollAvInntekt(1L)).thenReturn(LocalDateTimeline.empty());

        tjeneste.ryddPerioderFritattForKontrollEllerTilVurderingIBehandlingen(1L);

        verify(tilkjentYtelseRepository, never()).lagre(eq(1L), anyList());
    }

    @Test
    void skal_fjerne_perioder_utenfor_relevante_måneder_og_beholde_perioder_til_vurdering() {
        var januar = kontrollperiode(FOM, TOM);
        var februar = kontrollperiode(FOM.plusMonths(1), TOM.plusMonths(1).withDayOfMonth(28));
        when(tilkjentYtelseRepository.hentKontrollertInntektPerioder(1L)).thenReturn(
            Optional.of(KontrollertInntektPerioder.ny(1L).medPerioder(List.of(januar, februar)).build()));
        when(relevanteKontrollperioderUtleder.utledPerioderRelevantForKontrollAvInntekt(1L))
            .thenReturn(new LocalDateTimeline<>(FOM, TOM, new RelevanteKontrollperioderUtleder.InfoOmRådata(true)));
        when(relevanteKontrollperioderUtleder.utledPerioderForKontrollAvInntekt(1L))
            .thenReturn(new LocalDateTimeline<>(FOM, TOM, true));

        tjeneste.fjernPerioderSomIkkeErRelevanteForKontroll(1L);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<KontrollertInntektPeriode>> captor = ArgumentCaptor.forClass(List.class);
        verify(tilkjentYtelseRepository).lagre(eq(1L), captor.capture());
        assertThat(captor.getValue()).extracting(KontrollertInntektPeriode::getPeriode)
            .containsExactly(DatoIntervallEntitet.fraOgMedTilOgMed(FOM, TOM));
    }

    @Test
    void skal_ikke_lagre_når_alle_perioder_er_relevante_for_kontroll() {
        when(tilkjentYtelseRepository.hentKontrollertInntektPerioder(1L)).thenReturn(
            Optional.of(KontrollertInntektPerioder.ny(1L).medPerioder(List.of(kontrollperiode(FOM, TOM))).build()));
        when(relevanteKontrollperioderUtleder.utledPerioderRelevantForKontrollAvInntekt(1L))
            .thenReturn(new LocalDateTimeline<>(FOM, TOM, new RelevanteKontrollperioderUtleder.InfoOmRådata(true)));

        tjeneste.fjernPerioderSomIkkeErRelevanteForKontroll(1L);

        verify(tilkjentYtelseRepository, never()).lagre(eq(1L), anyList());
    }

    private static KontrollertInntektPeriode kontrollperiode(LocalDate fom, LocalDate tom) {
        return KontrollertInntektPeriode.ny()
            .medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(fom, tom))
            .medInntekt(BigDecimal.valueOf(5000))
            .medKilde(KontrollertInntektKilde.REGISTER)
            .build();
    }

    @Test
    void skal_separere_atfl_og_ytelse_korrekt() {
        var atflBeløp = BigDecimal.valueOf(5000);
        var ytelseBeløp = BigDecimal.valueOf(3000);
        var inntektsresultat = new Inntektsresultat(
            Set.of(
                new RapportertInntekt(InntektType.ARBEIDSTAKER_ELLER_FRILANSER, atflBeløp),
                new RapportertInntekt(InntektType.YTELSE, ytelseBeløp)
            ),
            KontrollertInntektKilde.BRUKER
        );
        var inntektTidslinje = new LocalDateTimeline<>(List.of(new LocalDateSegment<>(FOM, TOM, inntektsresultat)));
        var rapporterteInntekterTidslinje = LocalDateTimeline.<RapporterteInntekter>empty();

        tjeneste.opprettKontrollerteInntekterPerioderFraBruker(1L, inntektTidslinje, rapporterteInntekterTidslinje, "input", "sporing");

        ArgumentCaptor<List<KontrollertInntektPeriode>> captor = ArgumentCaptor.captor();
        verify(tilkjentYtelseRepository).lagreKontrollertePerioder(eq(1L), captor.capture(), anyString(), anyString());
        var perioder = captor.getValue();
        assertThat(perioder).hasSize(1);
        var periode = perioder.get(0);
        assertThat(periode.getInntekt()).isEqualByComparingTo(atflBeløp);
        assertThat(periode.getYtelse()).isEqualByComparingTo(ytelseBeløp);
        assertThat(periode.getKilde()).isEqualTo(KontrollertInntektKilde.BRUKER);
    }

    @Test
    void skal_sette_negativ_registerinntekt_til_null_per_type_og_lagre_registerinntekt_uendret() {
        var registerinntekter = Set.of(
            new RapportertInntekt(InntektType.ARBEIDSTAKER_ELLER_FRILANSER, BigDecimal.valueOf(-4000)),
            new RapportertInntekt(InntektType.YTELSE, BigDecimal.valueOf(3000))
        );
        var inntektsresultat = new Inntektsresultat(registerinntekter, KontrollertInntektKilde.REGISTER);
        var inntektTidslinje = new LocalDateTimeline<>(List.of(new LocalDateSegment<>(FOM, TOM, inntektsresultat)));
        var rapporterteInntekterTidslinje = new LocalDateTimeline<>(FOM, TOM, new RapporterteInntekter(Set.of(), registerinntekter));

        tjeneste.opprettKontrollerteInntekterPerioderFraBruker(1L, inntektTidslinje, rapporterteInntekterTidslinje, "input", "sporing");

        ArgumentCaptor<List<KontrollertInntektPeriode>> captor = ArgumentCaptor.captor();
        verify(tilkjentYtelseRepository).lagreKontrollertePerioder(eq(1L), captor.capture(), anyString(), anyString());
        var periode = captor.getValue().get(0);
        assertThat(periode.getInntekt()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(periode.getYtelse()).isEqualByComparingTo(BigDecimal.valueOf(3000));
        assertThat(periode.getRegisterInntekt()).isEqualByComparingTo(BigDecimal.valueOf(-1000));
    }

    @Test
    void skal_sette_ytelse_til_null_naar_bare_atfl() {
        var atflBeløp = BigDecimal.valueOf(4000);
        var inntektsresultat = new Inntektsresultat(
            Set.of(new RapportertInntekt(InntektType.ARBEIDSTAKER_ELLER_FRILANSER, atflBeløp)),
            KontrollertInntektKilde.BRUKER
        );
        var inntektTidslinje = new LocalDateTimeline<>(List.of(new LocalDateSegment<>(FOM, TOM, inntektsresultat)));
        var rapporterteInntekterTidslinje = LocalDateTimeline.<RapporterteInntekter>empty();

        tjeneste.opprettKontrollerteInntekterPerioderFraBruker(1L, inntektTidslinje, rapporterteInntekterTidslinje, "input", "sporing");

        ArgumentCaptor<List<KontrollertInntektPeriode>> captor = ArgumentCaptor.captor();
        verify(tilkjentYtelseRepository).lagreKontrollertePerioder(eq(1L), captor.capture(), anyString(), anyString());
        var periode = captor.getValue().get(0);
        assertThat(periode.getInntekt()).isEqualByComparingTo(atflBeløp);
        assertThat(periode.getYtelse()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void skal_sette_inntekt_til_null_naar_bare_ytelse() {
        var ytelseBeløp = BigDecimal.valueOf(2000);
        var inntektsresultat = new Inntektsresultat(
            Set.of(new RapportertInntekt(InntektType.YTELSE, ytelseBeløp)),
            KontrollertInntektKilde.BRUKER
        );
        var inntektTidslinje = new LocalDateTimeline<>(List.of(new LocalDateSegment<>(FOM, TOM, inntektsresultat)));
        var rapporterteInntekterTidslinje = LocalDateTimeline.<RapporterteInntekter>empty();

        tjeneste.opprettKontrollerteInntekterPerioderFraBruker(1L, inntektTidslinje, rapporterteInntekterTidslinje, "input", "sporing");

        ArgumentCaptor<List<KontrollertInntektPeriode>> captor = ArgumentCaptor.captor();
        verify(tilkjentYtelseRepository).lagreKontrollertePerioder(eq(1L), captor.capture(), anyString(), anyString());
        var periode = captor.getValue().get(0);
        assertThat(periode.getInntekt()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(periode.getYtelse()).isEqualByComparingTo(ytelseBeløp);
    }

    @Test
    void skal_sette_begge_til_null_naar_ingen_inntekter() {
        var inntektsresultat = new Inntektsresultat(Set.of(), KontrollertInntektKilde.BRUKER);
        var inntektTidslinje = new LocalDateTimeline<>(List.of(new LocalDateSegment<>(FOM, TOM, inntektsresultat)));
        var rapporterteInntekterTidslinje = LocalDateTimeline.<RapporterteInntekter>empty();

        tjeneste.opprettKontrollerteInntekterPerioderFraBruker(1L, inntektTidslinje, rapporterteInntekterTidslinje, "input", "sporing");

        ArgumentCaptor<List<KontrollertInntektPeriode>> captor = ArgumentCaptor.captor();
        verify(tilkjentYtelseRepository).lagreKontrollertePerioder(eq(1L), captor.capture(), anyString(), anyString());
        var periode = captor.getValue().get(0);
        assertThat(periode.getInntekt()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(periode.getYtelse()).isEqualByComparingTo(BigDecimal.ZERO);
    }
}
