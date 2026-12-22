package no.nav.ung.sak.domene.registerinnhenting;

import no.nav.ung.kodeverk.inntekt.InntektskomponentenInntektsfilter;
import no.nav.ung.sak.behandling.FagsakTjeneste;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.tilkjentytelse.InntektAbonnement;
import no.nav.ung.sak.behandlingslager.tilkjentytelse.InntektAbonnementRepository;
import no.nav.ung.sak.domene.person.tps.TpsTjeneste;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.Periode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InntektAbonnentTjenesteTest {

    @Mock
    private InntektAbonnementRepository inntektAbonnementRepository;

    @Mock
    private InntektAbonnentKlient inntektAbonnentKlient;

    @Mock
    private FagsakTjeneste fagsakTjeneste;

    @Mock
    private TpsTjeneste tpsTjeneste;

    private InntektAbonnentTjeneste inntektAbonnenentTjeneste;

    private AktørId aktørId;
    private Periode periode;

    @BeforeEach
    void setUp() {
        inntektAbonnenentTjeneste = new InntektAbonnentTjeneste(
            inntektAbonnementRepository,
            inntektAbonnentKlient,
            fagsakTjeneste,
            tpsTjeneste
        );

        aktørId = new AktørId("1234567890123");
        periode = new Periode(
            LocalDate.now().minusMonths(1),
            LocalDate.now().minusMonths(1).with(TemporalAdjusters.lastDayOfMonth()));
    }

    @Test
    void opprettelse_av_abonnement_skal_returnene_tidlig_dersom_det_finnes_et_abonnement_for_aktøren_i_samme_periode() {
        // Arrange
        var eksisterendeAbonnement = new InntektAbonnement("12345", aktørId, periode, LocalDate.now().plusMonths(1));
        var åpenFagsak = mock(Fagsak.class);
        when(åpenFagsak.erÅpen()).thenReturn(true);
        when(fagsakTjeneste.finnFagsakerForAktør(aktørId)).thenReturn(List.of(åpenFagsak));
        when(inntektAbonnementRepository.hentAbonnementForAktør(aktørId))
            .thenReturn(Optional.of(eksisterendeAbonnement));

        // Act
        inntektAbonnenentTjeneste.opprettAbonnement(aktørId, periode);

        // Assert
        verify(inntektAbonnentKlient, never()).opprettAbonnement(any(), any(), any(), any(), any(), any(), anyInt());
        verify(inntektAbonnementRepository, never()).lagre(any());
    }

    @Test
    void opprettelse_av_abonnement_skal_feile_når_aktøren_har_flere_åpne_fagsaker() {
        var førsteÅpneFagsak = mock(Fagsak.class);
        var andreÅpneFagsak = mock(Fagsak.class);
        when(førsteÅpneFagsak.erÅpen()).thenReturn(true);
        when(andreÅpneFagsak.erÅpen()).thenReturn(true);
        when(fagsakTjeneste.finnFagsakerForAktør(aktørId))
            .thenReturn(List.of(førsteÅpneFagsak, andreÅpneFagsak));

        assertThatThrownBy(() -> inntektAbonnenentTjeneste.opprettAbonnement(aktørId, periode))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Fant flere åpne fagsaker");

        verify(inntektAbonnementRepository, never()).hentAbonnementForAktør(aktørId);
        verify(inntektAbonnentKlient, never()).opprettAbonnement(any(), any(), any(), any(), any(), any(), anyInt());
    }


    @Test
    void opprettelse_av_abonnement_skal_kaste_exception_når_ingen_åpen_fagsak_finnes() {
        // Arrange
        when(inntektAbonnementRepository.hentAbonnementForAktør(aktørId))
            .thenReturn(Optional.empty());
        when(fagsakTjeneste.finnFagsakerForAktør(aktørId))
            .thenReturn(List.of());

        // Act & Assert
        assertThatThrownBy(() -> inntektAbonnenentTjeneste.opprettAbonnement(aktørId, periode))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Fant ingen åpen fagsak");
    }

    @Test
    void skal_returnere_første_sekvensnummer() {
        // Arrange
        long forventetSekvensnummer = 12345L;
        when(inntektAbonnentKlient.hentStartSekvensnummer(any(LocalDate.class)))
            .thenReturn(Optional.of(forventetSekvensnummer));

        // Act
        Optional<Long> resultat = inntektAbonnenentTjeneste.hentFørsteSekvensnummer();

        // Assert
        assertThat(resultat).isPresent();
        assertThat(resultat).contains(forventetSekvensnummer);
    }

    @Test
    void skal_returnere_tom_liste_når_ingen_hendelser() {
        // Arrange
        long startSekvensnummer = 1000L;
        when(inntektAbonnentKlient.hentAbonnentHendelser(startSekvensnummer, List.of("Ung", "Aktivitetspenger")))
            .thenReturn(List.of());

        // Act
        List<InntektAbonnentTjeneste.InntektHendelse> resultat =
            inntektAbonnenentTjeneste.hentNyeInntektHendelser(startSekvensnummer);

        // Assert
        assertThat(resultat).isEmpty();
        verify(inntektAbonnentKlient).hentAbonnentHendelser(startSekvensnummer, List.of("Ung", "Aktivitetspenger"));
    }

    @ParameterizedTest
    @MethodSource("inntektsfiltre")
    void henting_av_nye_hendelser_skal_mappe_korrekt(List<String> filtre,
                                                   List<InntektskomponentenInntektsfilter> forventedeFiltre) {
        // Arrange
        long startSekvensnummer = 1000L;
        YearMonth yearMonth = YearMonth.of(2025, 11);

        var klientHendelse1 = new InntektAbonnentKlient.AbonnementHendelse(
            1001L,
            aktørId.getId(),
            yearMonth,
            LocalDate.now().atStartOfDay(),
            filtre
        );

        var klientHendelse2 = new InntektAbonnentKlient.AbonnementHendelse(
            1002L,
            "9876543210987",
            yearMonth.plusMonths(1),
            LocalDate.now().atStartOfDay(),
            filtre
        );

        when(inntektAbonnentKlient.hentAbonnentHendelser(startSekvensnummer, List.of("Ung", "Aktivitetspenger")))
            .thenReturn(List.of(klientHendelse1, klientHendelse2));

        // Act
        List<InntektAbonnentTjeneste.InntektHendelse> resultat =
            inntektAbonnenentTjeneste.hentNyeInntektHendelser(startSekvensnummer);

        // Assert
        assertThat(resultat).hasSize(2);

        InntektAbonnentTjeneste.InntektHendelse hendelse1 = resultat.get(0);
        assertThat(hendelse1.sekvensnummer()).isEqualTo(1001L);
        assertThat(hendelse1.aktørId().getId()).isEqualTo(aktørId.getId());
        assertThat(hendelse1.periode().getFom()).isEqualTo(LocalDate.of(2025, 11, 1));
        assertThat(hendelse1.periode().getTom()).isEqualTo(LocalDate.of(2025, 11, 30));
        assertThat(hendelse1.påvirketFilter()).containsExactlyElementsOf(forventedeFiltre);

        InntektAbonnentTjeneste.InntektHendelse hendelse2 = resultat.get(1);
        assertThat(hendelse2.sekvensnummer()).isEqualTo(1002L);
        assertThat(hendelse2.aktørId().getId()).isEqualTo("9876543210987");
        assertThat(hendelse2.periode().getFom()).isEqualTo(LocalDate.of(2025, 12, 1));
        assertThat(hendelse2.periode().getTom()).isEqualTo(LocalDate.of(2025, 12, 31));
        assertThat(hendelse2.påvirketFilter()).containsExactlyElementsOf(forventedeFiltre);
        verify(inntektAbonnentKlient).hentAbonnentHendelser(startSekvensnummer, List.of("Ung", "Aktivitetspenger"));
    }

    private static Stream<Arguments> inntektsfiltre() {
        return Stream.of(
            Arguments.of(List.of("Ung"), List.of(InntektskomponentenInntektsfilter.UNG)),
            Arguments.of(List.of("Aktivitetspenger"), List.of(InntektskomponentenInntektsfilter.AKTIVITETSPENGER)),
            Arguments.of(List.of("Ung", "Aktivitetspenger"),
                List.of(InntektskomponentenInntektsfilter.UNG, InntektskomponentenInntektsfilter.AKTIVITETSPENGER))
        );
    }

    @Test
    void skal_avvise_hendelser_med_ukjent_inntektsfilter() {
        var hendelse = new InntektAbonnentKlient.AbonnementHendelse(
            1000L,
            aktørId.getId(),
            YearMonth.of(2025, 11),
            LocalDate.of(2025, 12, 1).atStartOfDay(),
            List.of("Ukjent")
        );
        when(inntektAbonnentKlient.hentAbonnentHendelser(1000L, List.of("Ung", "Aktivitetspenger")))
            .thenReturn(List.of(hendelse));

        assertThatThrownBy(() -> inntektAbonnenentTjeneste.hentNyeInntektHendelser(1000L))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Ukjent Inntektsfilter: Ukjent");
    }

    @Test
    void skal_avslutte_abonnement_når_det_finnes() {
        // Arrange
        String abonnementId = "123456789";
        var eksisterendeAbonnement = new InntektAbonnement(abonnementId, aktørId, periode, LocalDate.now().plusMonths(1));

        when(inntektAbonnementRepository.hentAbonnementForAktør(aktørId))
            .thenReturn(Optional.of(eksisterendeAbonnement));

        ArgumentCaptor<Long> abonnementIdCaptor = ArgumentCaptor.forClass(Long.class);

        // Act
        inntektAbonnenentTjeneste.avsluttAbonnentHvisFinnes(aktørId);

        // Assert
        verify(inntektAbonnentKlient).avsluttAbonnement(abonnementIdCaptor.capture());
        assertThat(abonnementIdCaptor.getValue()).isEqualTo(123456789L);
        verify(inntektAbonnementRepository).slettAbonnement(eksisterendeAbonnement);
    }
}
