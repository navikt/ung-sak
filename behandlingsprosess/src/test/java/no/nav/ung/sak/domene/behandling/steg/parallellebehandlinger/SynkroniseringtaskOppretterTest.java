package no.nav.ung.sak.domene.behandling.steg.parallellebehandlinger;

import static no.nav.ung.kodeverk.behandling.BehandlingStegType.KONTROLLER_REGISTER_INNTEKT;
import static no.nav.ung.kodeverk.behandling.BehandlingStegType.VURDER_KOMPLETTHET;
import static no.nav.ung.kodeverk.behandling.BehandlingStegType.VURDER_VEDTAKSPRIORITET;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.k9.felles.testutilities.cdi.CdiAwareExtension;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskGruppe;
import no.nav.k9.prosesstask.api.TaskType;
import no.nav.ung.kodeverk.behandling.BehandlingResultatType;
import no.nav.ung.kodeverk.behandling.BehandlingStatus;
import no.nav.ung.kodeverk.behandling.BehandlingStegType;
import no.nav.ung.kodeverk.behandling.BehandlingType;
import no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon;
import no.nav.ung.kodeverk.vedtak.IverksettingStatus;
import no.nav.ung.kodeverk.vedtak.VedtakResultatType;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.InternalManipulerBehandling;
import no.nav.ung.sak.behandlingslager.behandling.aksjonspunkt.AksjonspunktTestSupport;
import no.nav.ung.sak.behandlingslager.behandling.kontroll.ParallelleBehandlingerRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepositoryProvider;
import no.nav.ung.sak.behandlingslager.behandling.vedtak.BehandlingVedtak;
import no.nav.ung.sak.behandlingslager.behandling.vedtak.BehandlingVedtakRepository;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakProsessTaskRepository;
import no.nav.ung.sak.db.util.JpaExtension;
import no.nav.ung.sak.test.util.Whitebox;
import no.nav.ung.sak.test.util.behandling.ungdomsprogramytelse.TestScenarioBuilder;

@ExtendWith(CdiAwareExtension.class)
@ExtendWith(JpaExtension.class)
class SynkroniseringtaskOppretterTest {

    @Inject
    private EntityManager entityManager;

    private BehandlingRepository behandlingRepository;
    private BehandlingVedtakRepository behandlingVedtakRepository;
    private FagsakProsessTaskRepository fagsakProsessTaskRepository;
    private SynkroniseringtaskOppretter oppretter;

    private Behandling førstegangsbehandling;
    private LocalDateTime nesteVedtakstidspunkt = LocalDateTime.of(2025, 1, 1, 12, 0);

    @BeforeEach
    void setUp() {
        var repositoryProvider = new BehandlingRepositoryProvider(entityManager);
        behandlingRepository = repositoryProvider.getBehandlingRepository();
        behandlingVedtakRepository = new BehandlingVedtakRepository(entityManager, behandlingRepository);

        fagsakProsessTaskRepository = mock(FagsakProsessTaskRepository.class);

        oppretter = new SynkroniseringtaskOppretter(behandlingRepository, new ParallelleBehandlingerRepository(entityManager),
            fagsakProsessTaskRepository);

        førstegangsbehandling = TestScenarioBuilder.builderMedSøknad().lagre(repositoryProvider);
        avslutt(førstegangsbehandling);
    }

    @Test
    void ordinært_vedtak_oppretter_synkroniseringstask_for_åpen_kontrollbehandling() {
        var kontroll = nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, VURDER_KOMPLETTHET);
        var revurdering = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, KONTROLLER_REGISTER_INNTEKT);
        avslutt(revurdering);

        oppretter.opprettVedAvslutning(revurdering);

        assertSynkroniseringstaskFor(kontroll);
        assertThat(behandlingRepository.hentBehandling(kontroll.getId()).getOriginalBehandlingId()).contains(førstegangsbehandling.getId());
    }

    @Test
    void kontrollvedtak_oppretter_synkroniseringstask_for_åpen_ordinær_behandling() {
        var revurdering = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, VURDER_VEDTAKSPRIORITET);
        settPåVentIVentepunktForVedtaksprioritet(revurdering);
        var kontroll = nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, KONTROLLER_REGISTER_INNTEKT);
        avslutt(kontroll);

        oppretter.opprettVedAvslutning(kontroll);

        assertSynkroniseringstaskFor(revurdering);
    }

    @Test
    void bruker_avsluttet_behandling_som_kilde_selv_uten_lagret_vedtak() {
        var kontroll = nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, VURDER_KOMPLETTHET);
        var revurdering = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, VURDER_KOMPLETTHET);
        kontroll.setBehandlingResultatType(BehandlingResultatType.INNVILGET);
        kontroll.avsluttBehandling();

        oppretter.opprettVedAvslutning(kontroll);

        assertSynkroniseringstaskFor(revurdering);
    }

    @Test
    void behandling_som_bygger_på_kilden_får_ingen_task_selv_om_den_venter() {
        var revurdering = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, VURDER_VEDTAKSPRIORITET);
        settPåVentIVentepunktForVedtaksprioritet(revurdering);
        nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, VURDER_KOMPLETTHET);

        oppretter.opprettVedAvslutning(førstegangsbehandling);

        assertIngenTaskOpprettet();
    }

    @Test
    void henlagt_behandling_bruker_siste_vedtak_som_kilde_og_oppretter_ingen_task_for_behandling_som_bygger_på_det() {
        var kontroll = nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, VURDER_KOMPLETTHET);
        var sisteVedtak = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, KONTROLLER_REGISTER_INNTEKT);
        avslutt(sisteVedtak);
        var revurdering = nyBehandling(sisteVedtak, BehandlingType.REVURDERING, VURDER_VEDTAKSPRIORITET);
        settPåVentIVentepunktForVedtaksprioritet(revurdering);
        henlegg(kontroll);

        oppretter.opprettVedAvslutning(kontroll);

        assertIngenTaskOpprettet();
    }

    @Test
    void henlagt_behandling_oppretter_task_når_åpen_behandling_ikke_bygger_på_siste_vedtak() {
        var kontroll = nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, VURDER_KOMPLETTHET);
        var sisteVedtak = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, KONTROLLER_REGISTER_INNTEKT);
        avslutt(sisteVedtak);
        var revurdering = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, VURDER_KOMPLETTHET);
        henlegg(kontroll);

        oppretter.opprettVedAvslutning(kontroll);

        assertSynkroniseringstaskFor(revurdering);
    }

    @Test
    void behandling_som_bygger_på_vedtak_under_iverksetting_synkroniseres_ikke() {
        var revurdering = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, VURDER_VEDTAKSPRIORITET);
        Whitebox.setInternalState(revurdering, "status", BehandlingStatus.IVERKSETTER_VEDTAK);
        lagreOgFlush(revurdering);
        nyBehandling(revurdering, BehandlingType.KONTROLL, VURDER_KOMPLETTHET);

        oppretter.opprettVedAvslutning(førstegangsbehandling);

        assertIngenTaskOpprettet();
    }

    @Test
    void behandling_som_bygger_på_ikke_avsluttet_behandling_før_iverksetting_synkroniseres() {
        var revurdering = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, VURDER_KOMPLETTHET);
        var kontroll = nyBehandling(revurdering, BehandlingType.KONTROLL, VURDER_KOMPLETTHET);

        oppretter.opprettVedAvslutning(førstegangsbehandling);

        assertSynkroniseringstaskFor(kontroll);
    }

    @Test
    void behandling_uten_original_får_synkroniseringstask() {
        var kontroll = Behandling.nyBehandlingFor(førstegangsbehandling.getFagsak(), BehandlingType.KONTROLL).build();
        behandlingRepository.lagre(kontroll, behandlingRepository.taSkriveLås(kontroll));
        new InternalManipulerBehandling().forceOppdaterBehandlingSteg(kontroll, VURDER_KOMPLETTHET);
        lagreOgFlush(kontroll);

        oppretter.opprettVedAvslutning(førstegangsbehandling);

        assertSynkroniseringstaskFor(kontroll);
    }

    @Test
    void oppretter_ikke_task_når_behandlingen_har_uferdig_synkronisering() {
        var kontroll = nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, VURDER_VEDTAKSPRIORITET);
        when(fagsakProsessTaskRepository.finnAlleÅpneTasksForAngittSøk(kontroll.getFagsakId(), kontroll.getId(), null))
            .thenReturn(List.of(task(SynkroniserBehandlingTask.TASKTYPE)));

        oppretter.opprettHvisIkkeFinnes(kontroll);

        assertIngenTaskOpprettet();
    }

    @Test
    void oppretter_task_når_behandlingen_har_andre_uferdige_tasker() {
        var kontroll = nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, VURDER_VEDTAKSPRIORITET);
        when(fagsakProsessTaskRepository.finnAlleÅpneTasksForAngittSøk(kontroll.getFagsakId(), kontroll.getId(), null))
            .thenReturn(List.of(task("behandlingskontroll.gjenopptaBehandling"), task("test.fortsett")));

        oppretter.opprettHvisIkkeFinnes(kontroll);

        assertSynkroniseringstaskFor(kontroll);
    }

    @Test
    void uferdig_synkronisering_på_én_behandling_hindrer_ikke_task_for_en_annen() {
        var sisteVedtak = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, KONTROLLER_REGISTER_INNTEKT);
        avslutt(sisteVedtak);
        var kontroll = nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, VURDER_KOMPLETTHET);
        var revurdering = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, VURDER_KOMPLETTHET);
        when(fagsakProsessTaskRepository.finnAlleÅpneTasksForAngittSøk(kontroll.getFagsakId(), kontroll.getId(), null))
            .thenReturn(List.of(task(SynkroniserBehandlingTask.TASKTYPE)));

        oppretter.opprettVedAvslutning(sisteVedtak);

        assertSynkroniseringstaskFor(revurdering);
    }

    @Test
    void oppretter_ikke_task_for_avsluttet_behandling() {
        oppretter.opprettHvisIkkeFinnes(førstegangsbehandling);

        assertIngenTaskOpprettet();
    }

    @Test
    void oppretter_ikke_task_for_behandling_under_iverksetting() {
        var kontroll = nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, VURDER_KOMPLETTHET);
        Whitebox.setInternalState(kontroll, "status", BehandlingStatus.IVERKSETTER_VEDTAK);

        oppretter.opprettHvisIkkeFinnes(kontroll);

        assertIngenTaskOpprettet();
    }

    @Test
    void oppretter_ikke_task_for_henlagt_behandling() {
        var kontroll = nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, VURDER_KOMPLETTHET);
        kontroll.setBehandlingResultatType(BehandlingResultatType.HENLAGT_MASKINELT);

        oppretter.opprettHvisIkkeFinnes(kontroll);

        assertIngenTaskOpprettet();
    }

    private void assertSynkroniseringstaskFor(Behandling behandling) {
        var captor = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(fagsakProsessTaskRepository).lagreNyGruppe(captor.capture());
        verify(fagsakProsessTaskRepository, never()).lagreNyGruppe(any(ProsessTaskGruppe.class));
        var task = captor.getValue();
        assertThat(task.getTaskType()).isEqualTo(SynkroniserBehandlingTask.TASKTYPE);
        assertThat(task.getFagsakId()).isEqualTo(behandling.getFagsakId());
        assertThat(task.getBehandlingId()).isEqualTo(behandling.getId().toString());
    }

    private void assertIngenTaskOpprettet() {
        verify(fagsakProsessTaskRepository, never()).lagreNyGruppe(any(ProsessTaskData.class));
        verify(fagsakProsessTaskRepository, never()).lagreNyGruppe(any(ProsessTaskGruppe.class));
    }

    private static ProsessTaskData task(String taskType) {
        return ProsessTaskData.forTaskType(new TaskType(taskType));
    }

    private void settPåVentIVentepunktForVedtaksprioritet(Behandling behandling) {
        new AksjonspunktTestSupport().leggTilAksjonspunkt(behandling, AksjonspunktDefinisjon.AUTO_SATT_PÅ_VENT_VEDTAKSPRIORITET, VURDER_VEDTAKSPRIORITET);
        lagreOgFlush(behandling);
    }

    private Behandling nyBehandling(Behandling original, BehandlingType type, BehandlingStegType aktivtSteg) {
        var behandling = Behandling.fraTidligereBehandling(original, type).build();
        behandlingRepository.lagre(behandling, behandlingRepository.taSkriveLås(behandling));
        new InternalManipulerBehandling().forceOppdaterBehandlingSteg(behandling, aktivtSteg);
        lagreOgFlush(behandling);
        return behandling;
    }

    private void avslutt(Behandling behandling) {
        nesteVedtakstidspunkt = nesteVedtakstidspunkt.plusMinutes(1);
        var vedtak = BehandlingVedtak.builder(behandling.getId())
            .medVedtakstidspunkt(nesteVedtakstidspunkt)
            .medAnsvarligSaksbehandler("Z000000")
            .medVedtakResultatType(VedtakResultatType.INNVILGET)
            .medIverksettingStatus(IverksettingStatus.IVERKSATT)
            .build();
        behandlingVedtakRepository.lagre(vedtak, behandlingRepository.taSkriveLås(behandling));
        behandling.setBehandlingResultatType(BehandlingResultatType.INNVILGET);
        behandling.avsluttBehandling();
        lagreOgFlush(behandling);
    }

    private void henlegg(Behandling behandling) {
        behandling.setBehandlingResultatType(BehandlingResultatType.HENLAGT_MASKINELT);
        behandling.avsluttBehandling();
        lagreOgFlush(behandling);
    }

    private void lagreOgFlush(Behandling behandling) {
        behandlingRepository.lagre(behandling, behandlingRepository.taSkriveLås(behandling));
        entityManager.flush();
    }
}
