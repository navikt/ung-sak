package no.nav.ung.sak.domene.behandling.steg.parallellebehandlinger;

import static no.nav.ung.kodeverk.behandling.BehandlingStegType.KONTROLLER_REGISTER_INNTEKT;
import static no.nav.ung.kodeverk.behandling.BehandlingStegType.VURDER_KOMPLETTHET;
import static no.nav.ung.kodeverk.behandling.BehandlingStegType.VURDER_VEDTAKSPRIORITET;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
import no.nav.ung.sak.behandling.prosessering.BehandlingProsesseringTjeneste;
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
class SynkroniseringsgruppeOppretterTest {

    @Inject
    private EntityManager entityManager;

    private BehandlingRepository behandlingRepository;
    private BehandlingVedtakRepository behandlingVedtakRepository;
    private BehandlingProsesseringTjeneste behandlingProsesseringTjeneste;
    private FagsakProsessTaskRepository fagsakProsessTaskRepository;
    private SynkroniseringsgruppeOppretter oppretter;

    private Behandling førstegangsbehandling;
    private LocalDateTime nesteVedtakstidspunkt = LocalDateTime.now().minusDays(1);

    @BeforeEach
    void setUp() {
        var repositoryProvider = new BehandlingRepositoryProvider(entityManager);
        behandlingRepository = repositoryProvider.getBehandlingRepository();
        behandlingVedtakRepository = new BehandlingVedtakRepository(entityManager, behandlingRepository);

        behandlingProsesseringTjeneste = mock(BehandlingProsesseringTjeneste.class);
        when(behandlingProsesseringTjeneste.opprettTaskGruppeForSynkronisering(any())).thenAnswer(i -> gruppe("test.gjenoppta", "test.diff", "test.fortsett"));
        when(behandlingProsesseringTjeneste.opprettTaskGruppeForGjenopptaOppdaterFortsett(any(), anyBoolean(), anyBoolean(), anyBoolean()))
            .thenAnswer(i -> gruppe("test.vekk"));
        fagsakProsessTaskRepository = mock(FagsakProsessTaskRepository.class);

        oppretter = new SynkroniseringsgruppeOppretter(behandlingRepository, new ParallelleBehandlingerRepository(entityManager),
            behandlingProsesseringTjeneste, fagsakProsessTaskRepository);

        førstegangsbehandling = TestScenarioBuilder.builderMedSøknad().lagre(repositoryProvider);
        avslutt(førstegangsbehandling);
    }

    @Test
    void kontrollbehandling_får_synkronisering_henleggelse_og_reposisjonering_i_én_gruppe() {
        var kontroll = nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, VURDER_KOMPLETTHET);
        var revurdering = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, KONTROLLER_REGISTER_INNTEKT);
        avslutt(revurdering);

        oppretter.opprettVedAvslutning(revurdering);

        var tasker = lagretGruppe().getTasks();
        assertThat(tasker).extracting(e -> e.getTask().getTaskType(), ProsessTaskGruppe.Entry::getSekvens)
            .containsExactly(
                tuple(SynkroniserBehandlingTask.TASKTYPE, "1"),
                tuple(HenleggKontrollbehandlingUtenMånederTask.TASKTYPE, "2"),
                tuple("test.gjenoppta", "3"),
                tuple("test.diff", "4"),
                tuple("test.fortsett", "5"));
        assertThat(tasker.get(0).getTask().getBehandlingId()).isEqualTo(kontroll.getId().toString());
        var henleggelse = tasker.get(1).getTask();
        assertThat(henleggelse.getPropertyValue(HenleggKontrollbehandlingUtenMånederTask.KONTROLLBEHANDLING_ID)).isEqualTo(kontroll.getId().toString());
        assertThat(henleggelse.getBehandlingId()).isNull();
        verify(behandlingProsesseringTjeneste).opprettTaskGruppeForSynkronisering(kontroll);
        verify(fagsakProsessTaskRepository, never()).lagreNyGruppeKunHvisIkkeAlleredeFinnesOgIngenHarFeilet(anyLong(), anyLong(), any());
        // Synkroniseringen skjer i tasken, ikke når gruppen lages
        assertThat(behandlingRepository.hentBehandling(kontroll.getId()).getOriginalBehandlingId()).contains(førstegangsbehandling.getId());
    }

    @Test
    void ordinær_behandling_får_ikke_henleggelse() {
        var revurdering = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, VURDER_VEDTAKSPRIORITET);
        settPåVentIVentepunktForVedtaksprioritet(revurdering);
        var kontroll = nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, KONTROLLER_REGISTER_INNTEKT);
        avslutt(kontroll);

        oppretter.opprettVedAvslutning(kontroll);

        assertThat(lagretGruppe().getTasks()).extracting(e -> e.getTask().getTaskType())
            .containsExactly(SynkroniserBehandlingTask.TASKTYPE, "test.gjenoppta", "test.diff", "test.fortsett");
        verify(behandlingProsesseringTjeneste, never()).opprettTaskGruppeForGjenopptaOppdaterFortsett(any(), anyBoolean(), anyBoolean(), anyBoolean());
    }

    @Test
    void lager_gruppe_selv_om_behandlingen_har_uferdige_tasker() {
        var kontroll = nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, VURDER_KOMPLETTHET);
        when(fagsakProsessTaskRepository.finnAlleÅpneTasksForAngittSøk(kontroll.getFagsakId(), kontroll.getId(), null))
            .thenReturn(List.of(task("behandlingskontroll.gjenopptaBehandling"), task("test.fortsett")));
        var revurdering = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, KONTROLLER_REGISTER_INNTEKT);
        avslutt(revurdering);

        oppretter.opprettVedAvslutning(revurdering);

        assertThat(lagretGruppe().getTasks()).extracting(e -> e.getTask().getTaskType()).first().isEqualTo(SynkroniserBehandlingTask.TASKTYPE);
    }

    @Test
    void behandling_som_bygger_på_kilden_og_venter_i_ventepunktet_for_vedtaksprioritet_tas_bare_av_vent() {
        var revurdering = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, VURDER_VEDTAKSPRIORITET);
        settPåVentIVentepunktForVedtaksprioritet(revurdering);
        nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, VURDER_KOMPLETTHET);

        oppretter.opprettVedAvslutning(førstegangsbehandling);

        verify(behandlingProsesseringTjeneste).opprettTaskGruppeForGjenopptaOppdaterFortsett(revurdering, false, false, false);
        verify(behandlingProsesseringTjeneste, never()).opprettTaskGruppeForSynkronisering(any());
        assertThat(lagretGruppe().getTasks()).extracting(e -> e.getTask().getTaskType()).containsExactly("test.vekk");
    }

    @Test
    void henlagt_behandling_blir_ikke_kilde_og_ventende_behandling_tas_bare_av_vent() {
        var revurdering = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, VURDER_VEDTAKSPRIORITET);
        settPåVentIVentepunktForVedtaksprioritet(revurdering);
        var kontroll = nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, KONTROLLER_REGISTER_INNTEKT);
        kontroll.setBehandlingResultatType(BehandlingResultatType.HENLAGT_MASKINELT);
        kontroll.avsluttBehandling();
        lagreOgFlush(kontroll);

        oppretter.opprettVedAvslutning(kontroll);

        verify(behandlingProsesseringTjeneste).opprettTaskGruppeForGjenopptaOppdaterFortsett(revurdering, false, false, false);
        verify(behandlingProsesseringTjeneste, never()).opprettTaskGruppeForSynkronisering(any());
    }

    @Test
    void behandling_som_bygger_på_vedtak_under_iverksetting_synkroniseres_ikke() {
        var revurdering = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, VURDER_VEDTAKSPRIORITET);
        Whitebox.setInternalState(revurdering, "status", BehandlingStatus.IVERKSETTER_VEDTAK);
        lagreOgFlush(revurdering);
        nyBehandling(revurdering, BehandlingType.KONTROLL, VURDER_KOMPLETTHET);

        oppretter.opprettVedAvslutning(førstegangsbehandling);

        verify(behandlingProsesseringTjeneste, never()).opprettTaskGruppeForSynkronisering(any());
        verify(fagsakProsessTaskRepository, never()).lagreNyGruppe(any(ProsessTaskGruppe.class));
    }

    @Test
    void behandling_som_bygger_på_ikke_avsluttet_behandling_før_iverksetting_synkroniseres() {
        var revurdering = nyBehandling(førstegangsbehandling, BehandlingType.REVURDERING, VURDER_KOMPLETTHET);
        var kontroll = nyBehandling(revurdering, BehandlingType.KONTROLL, VURDER_KOMPLETTHET);

        oppretter.opprettVedAvslutning(førstegangsbehandling);

        assertThat(lagretGruppe().getTasks()).extracting(e -> e.getTask().getTaskType())
            .contains(SynkroniserBehandlingTask.TASKTYPE);
        verify(behandlingProsesseringTjeneste).opprettTaskGruppeForSynkronisering(kontroll);
    }

    @Test
    void lager_ikke_ny_gruppe_når_behandlingen_har_uferdig_synkronisering() {
        var kontroll = nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, VURDER_VEDTAKSPRIORITET);
        when(fagsakProsessTaskRepository.finnAlleÅpneTasksForAngittSøk(kontroll.getFagsakId(), kontroll.getId(), null))
            .thenReturn(List.of(task(SynkroniserBehandlingTask.TASKTYPE)));

        oppretter.opprettHvisIkkeFinnes(kontroll);

        verify(fagsakProsessTaskRepository, never()).lagreNyGruppe(any(ProsessTaskGruppe.class));
    }

    @Test
    void lager_gruppe_når_behandlingen_har_andre_uferdige_tasker() {
        var kontroll = nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, VURDER_VEDTAKSPRIORITET);
        when(fagsakProsessTaskRepository.finnAlleÅpneTasksForAngittSøk(kontroll.getFagsakId(), kontroll.getId(), null))
            .thenReturn(List.of(task("test.fortsett")));

        oppretter.opprettHvisIkkeFinnes(kontroll);

        verify(fagsakProsessTaskRepository, times(1)).lagreNyGruppe(any(ProsessTaskGruppe.class));
    }

    @Test
    void avsluttet_behandling_får_bare_synkronisering_og_henleggelse() {
        var kontroll = nyBehandling(førstegangsbehandling, BehandlingType.KONTROLL, KONTROLLER_REGISTER_INNTEKT);
        kontroll.setBehandlingResultatType(BehandlingResultatType.HENLAGT_MASKINELT);
        kontroll.avsluttBehandling();
        lagreOgFlush(kontroll);

        var gruppe = oppretter.lagSynkroniseringsgruppe(kontroll);

        assertThat(gruppe.getTasks()).extracting(e -> e.getTask().getTaskType())
            .containsExactly(SynkroniserBehandlingTask.TASKTYPE, HenleggKontrollbehandlingUtenMånederTask.TASKTYPE);
        verify(behandlingProsesseringTjeneste, never()).opprettTaskGruppeForSynkronisering(any());
    }

    @Test
    void leggTil_beholder_rekkefølge_og_parallelle_tasker() {
        var gruppe = gruppe("test.synk");
        var tillegg = gruppe("test.gjenoppta");
        tillegg.addNesteParallell(List.of(task("test.innhent1"), task("test.innhent2")));
        tillegg.addNesteSekvensiell(task("test.fortsett"));

        SynkroniseringsgruppeOppretter.leggTil(gruppe, tillegg);

        assertThat(gruppe.getTasks()).extracting(e -> e.getTask().getTaskType(), ProsessTaskGruppe.Entry::getSekvens)
            .containsExactly(
                tuple("test.synk", "1"),
                tuple("test.gjenoppta", "2"),
                tuple("test.innhent1", "3"),
                tuple("test.innhent2", "3"),
                tuple("test.fortsett", "4"));
    }

    private ProsessTaskGruppe lagretGruppe() {
        var captor = ArgumentCaptor.forClass(ProsessTaskGruppe.class);
        verify(fagsakProsessTaskRepository).lagreNyGruppe(captor.capture());
        return captor.getValue();
    }

    private static ProsessTaskGruppe gruppe(String... taskTyper) {
        var gruppe = new ProsessTaskGruppe();
        for (String taskType : taskTyper) {
            gruppe.addNesteSekvensiell(task(taskType));
        }
        return gruppe;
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

    private void lagreOgFlush(Behandling behandling) {
        behandlingRepository.lagre(behandling, behandlingRepository.taSkriveLås(behandling));
        entityManager.flush();
    }
}
