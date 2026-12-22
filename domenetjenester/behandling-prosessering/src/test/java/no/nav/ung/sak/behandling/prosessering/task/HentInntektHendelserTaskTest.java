package no.nav.ung.sak.behandling.prosessering.task;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskGruppe;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.ung.kodeverk.behandling.BehandlingStegType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon;
import no.nav.ung.kodeverk.behandling.aksjonspunkt.Venteårsak;
import no.nav.ung.kodeverk.inntekt.InntektskomponentenInntektsfilter;
import no.nav.ung.sak.behandling.FagsakTjeneste;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.aksjonspunkt.AksjonspunktTestSupport;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakTestUtil;
import no.nav.ung.sak.db.util.CdiDbAwareTest;
import no.nav.ung.sak.domene.registerinnhenting.InntektAbonnentTjeneste;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.test.util.behandling.ungdomsprogramytelse.TestScenarioBuilder;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.Periode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@CdiDbAwareTest
class HentInntektHendelserTaskTest {

    @Inject
    private EntityManager entityManager;

    @Inject
    private FagsakTjeneste fagsakTjeneste;

    @Inject
    private BehandlingRepository behandlingRepository;

    private final InntektAbonnentTjeneste inntektAbonnentTjeneste = mock(InntektAbonnentTjeneste.class);
    private final ProsessTaskTjeneste prosessTaskTjeneste = mock(ProsessTaskTjeneste.class);
    private HentInntektHendelserTask task;

    @BeforeEach
    void setUp() {
        task = new HentInntektHendelserTask(
            inntektAbonnentTjeneste,
            fagsakTjeneste,
            behandlingRepository,
            prosessTaskTjeneste,
            "PT1M"
        );
    }

    @Test
    void skal_hente_første_sekvensnummer_når_task_mangler_sekvensnummer_og_opprette_neste_task() {
        var prosessTaskData = ProsessTaskData.forProsessTask(HentInntektHendelserTask.class);
        when(inntektAbonnentTjeneste.hentFørsteSekvensnummer()).thenReturn(Optional.of(1000L));
        when(inntektAbonnentTjeneste.hentNyeInntektHendelser(1000L)).thenReturn(List.of());

        task.doTask(prosessTaskData);

        verify(inntektAbonnentTjeneste).hentFørsteSekvensnummer();
        verify(inntektAbonnentTjeneste).hentNyeInntektHendelser(1000L);

        ArgumentCaptor<ProsessTaskData> taskCaptor = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(prosessTaskTjeneste).lagre(taskCaptor.capture());

        ProsessTaskData nesteTask = taskCaptor.getValue();
        assertThat(nesteTask.getPropertyValue(HentInntektHendelserTask.SEKVENSNUMMER_KEY)).isEqualTo("1000");
        assertThat(nesteTask.getNesteKjøringEtter()).isNotNull();
    }

    @Test
    void skal_hente_nye_hendelser_basert_på_sekvensnummer_fra_task_og_opprette_neste_task_med_oppdatert_sekvensnummer() {
        var prosessTaskData = ProsessTaskData.forProsessTask(HentInntektHendelserTask.class);
        prosessTaskData.setProperty(HentInntektHendelserTask.SEKVENSNUMMER_KEY, "1000");

        var hendelse1 = new InntektAbonnentTjeneste.InntektHendelse(1000L, new AktørId("12345678901"), periode(),
            List.of(InntektskomponentenInntektsfilter.UNG));
        var hendelse2 = new InntektAbonnentTjeneste.InntektHendelse(1005L, new AktørId("12345678902"), periode(),
            List.of(InntektskomponentenInntektsfilter.AKTIVITETSPENGER));
        var hendelse3 = new InntektAbonnentTjeneste.InntektHendelse(1003L, new AktørId("12345678903"), periode(),
            List.of(InntektskomponentenInntektsfilter.UNG, InntektskomponentenInntektsfilter.AKTIVITETSPENGER));

        when(inntektAbonnentTjeneste.hentNyeInntektHendelser(1000L))
            .thenReturn(List.of(hendelse1, hendelse2, hendelse3));

        task.doTask(prosessTaskData);

        verify(inntektAbonnentTjeneste, never()).hentFørsteSekvensnummer();
        verify(inntektAbonnentTjeneste).hentNyeInntektHendelser(1000L);

        ArgumentCaptor<ProsessTaskData> taskCaptor = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(prosessTaskTjeneste).lagre(taskCaptor.capture());

        ProsessTaskData nesteTask = taskCaptor.getValue();
        assertThat(nesteTask.getPropertyValue(HentInntektHendelserTask.SEKVENSNUMMER_KEY)).isEqualTo("1006");
        assertThat(nesteTask.getNesteKjøringEtter()).isNotNull();
    }

    @Test
    void skal_alltid_reschedule_seg_selv_selv_når_ingen_hendelser_returneres() {
        var prosessTaskData = ProsessTaskData.forProsessTask(HentInntektHendelserTask.class);
        prosessTaskData.setProperty(HentInntektHendelserTask.SEKVENSNUMMER_KEY, "1000");

        when(inntektAbonnentTjeneste.hentNyeInntektHendelser(1000L)).thenReturn(List.of());

        task.doTask(prosessTaskData);

        verify(inntektAbonnentTjeneste).hentNyeInntektHendelser(1000L);

        ArgumentCaptor<ProsessTaskData> taskCaptor = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(prosessTaskTjeneste).lagre(taskCaptor.capture());

        ProsessTaskData nesteTask = taskCaptor.getValue();
        assertThat(nesteTask.getPropertyValue(HentInntektHendelserTask.SEKVENSNUMMER_KEY)).isEqualTo("1000");
        assertThat(nesteTask.getNesteKjøringEtter()).isNotNull();
        assertThat(nesteTask.getNesteKjøringEtter()).isAfter(java.time.LocalDateTime.now());
    }

    @ParameterizedTest
    @MethodSource("inntektsfiltreOgYtelser")
    void skal_oppfriske_kun_berørte_ytelser_én_gang_per_behandling(
        List<InntektskomponentenInntektsfilter> filtre, List<FagsakYtelseType> forventedeYtelser) {
        var aktørId = new AktørId("1234567890123");
        var ungdomsytelse = lagBehandlingSomVenterPåInntektuttalelse(FagsakYtelseType.UNGDOMSYTELSE, aktørId);
        var aktivitetspenger = lagBehandlingSomVenterPåInntektuttalelse(FagsakYtelseType.AKTIVITETSPENGER, aktørId);
        var prosessTaskData = ProsessTaskData.forProsessTask(HentInntektHendelserTask.class);
        prosessTaskData.setProperty(HentInntektHendelserTask.SEKVENSNUMMER_KEY, "1000");
        when(inntektAbonnentTjeneste.hentNyeInntektHendelser(1000L)).thenReturn(List.of(
            new InntektAbonnentTjeneste.InntektHendelse(1000L, aktørId, periode(), filtre),
            new InntektAbonnentTjeneste.InntektHendelse(1001L, aktørId, periode(), filtre)
        ));

        task.doTask(prosessTaskData);

        var gruppeCaptor = ArgumentCaptor.forClass(ProsessTaskGruppe.class);
        verify(prosessTaskTjeneste).lagre(gruppeCaptor.capture());
        var oppfriskTasker = gruppeCaptor.getValue().getTasks().stream()
            .map(ProsessTaskGruppe.Entry::getTask)
            .toList();
        var forventedeBehandlingIder = Stream.of(ungdomsytelse, aktivitetspenger)
            .filter(behandling -> forventedeYtelser.contains(behandling.getFagsak().getYtelseType()))
            .map(behandling -> behandling.getId().toString())
            .toList();
        assertThat(oppfriskTasker).extracting(ProsessTaskData::getBehandlingId)
            .containsExactlyInAnyOrderElementsOf(forventedeBehandlingIder);
        assertThat(oppfriskTasker).allSatisfy(oppfriskTask -> {
            assertThat(oppfriskTask.taskType().value()).isEqualTo(OppfriskTask.TASKTYPE);
            assertThat(oppfriskTask.getPropertyValue("force.innhent")).isEqualTo("true");
        });
    }

    private static Stream<Arguments> inntektsfiltreOgYtelser() {
        return Stream.of(
            Arguments.of(List.of(InntektskomponentenInntektsfilter.UNG), List.of(FagsakYtelseType.UNGDOMSYTELSE)),
            Arguments.of(List.of(InntektskomponentenInntektsfilter.AKTIVITETSPENGER), List.of(FagsakYtelseType.AKTIVITETSPENGER)),
            Arguments.of(List.of(InntektskomponentenInntektsfilter.UNG, InntektskomponentenInntektsfilter.AKTIVITETSPENGER),
                List.of(FagsakYtelseType.UNGDOMSYTELSE, FagsakYtelseType.AKTIVITETSPENGER))
        );
    }

    private Behandling lagBehandlingSomVenterPåInntektuttalelse(FagsakYtelseType ytelseType, AktørId aktørId) {
        var behandling = TestScenarioBuilder.builderUtenSøknad(ytelseType, aktørId)
            .leggTilAksjonspunkt(AksjonspunktDefinisjon.AUTO_SATT_PÅ_VENT_ETTERLYST_INNTEKTUTTALELSE,
                BehandlingStegType.VURDER_KOMPLETTHET)
            .lagre(entityManager);
        FagsakTestUtil.oppdaterPeriode(behandling.getFagsak(),
            DatoIntervallEntitet.fraOgMedTilOgMed(periode().getFom(), periode().getTom()));
        var aksjonspunkt = behandling.getAksjonspunktFor(
            AksjonspunktDefinisjon.AUTO_SATT_PÅ_VENT_ETTERLYST_INNTEKTUTTALELSE);
        new AksjonspunktTestSupport().setFrist(aksjonspunkt, LocalDate.of(2025, 12, 15).atStartOfDay(),
            Venteårsak.VENTER_PÅ_ETTERLYST_INNTEKT_UTTALELSE, null);
        return behandling;
    }

    private Periode periode() {
        return new Periode(LocalDate.of(2025, 11, 1), LocalDate.of(2025, 11, 30));
    }
}
