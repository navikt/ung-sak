package no.nav.ung.sak.mottak.dokumentmottak;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.enterprise.inject.Any;
import no.nav.k9.felles.testutilities.cdi.UnitTestLookupInstanceImpl;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskStatus;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.ung.kodeverk.behandling.BehandlingStatus;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.kodeverk.dokument.DokumentStatus;
import no.nav.ung.sak.behandlingskontroll.BehandlingskontrollKontekst;
import no.nav.ung.sak.behandlingskontroll.FagsakYtelseTypeRef;
import no.nav.ung.sak.behandlingskontroll.events.BehandlingStatusEvent;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.BehandlingÅrsak;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottattDokument;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottatteDokumentRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepositoryProvider;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakProsessTaskRepository;
import no.nav.ung.sak.db.util.CdiDbAwareTest;
import no.nav.ung.sak.test.util.fagsak.FagsakBuilder;
import no.nav.ung.sak.typer.JournalpostId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@CdiDbAwareTest
class UtsattDokumentbehandlingTest {

    @Inject
    private EntityManager entityManager;
    @Inject
    private BehandlingRepositoryProvider repositoryProvider;
    @Inject
    private MottatteDokumentRepository dokumentRepository;
    @Inject
    private MottatteDokumentTjeneste mottatteDokumentTjeneste;
    private UtsattDokumentbehandlingTjeneste tjeneste;
    @Inject
    private ProsessTaskTjeneste prosessTaskTjeneste;
    @Inject
    private FagsakProsessTaskRepository fagsakProsessTaskRepository;
    private GjenopptaUtsatteDokumenterTask gjenopptakTask;
    private UtsattDokumentbehandlingObserver observer;
    @Inject
    @Any
    private GjenopptaUtsatteDokumenterBatchTask batchTask;

    private Fagsak fagsak;
    private DokumentValidatorProvider validatorProvider;
    private DokumentValidator validator;
    private AktivitetspengerMottak mottak;
    private long journalpostId;

    @BeforeEach
    void setUp() {
        fagsak = FagsakBuilder.nyFagsak(FagsakYtelseType.AKTIVITETSPENGER).build();
        repositoryProvider.getFagsakRepository().opprettNy(fagsak);
        validatorProvider = mock(DokumentValidatorProvider.class);
        validator = mock(DokumentValidator.class);
        when(validatorProvider.finnValidator(any())).thenReturn(validator);
        mottak = mock(AktivitetspengerMottak.class);
        brukVurderer((sak, dokumenter) -> new UtsattDokumentVurdering(List.of(), dokumenter));
    }

    @Test
    void skal_lagre_vurdererens_utsettelse_uten_å_koble_eller_sende_dokumentet() {
        var dokument = lagreDokument(DokumentStatus.MOTTATT, Brevkode.AKTIVITETSPENGER_SOKNAD);
        brukVurderer((sak, dokumenter) -> new UtsattDokumentVurdering(dokumenter, List.of()));

        håndterDokumenter();

        assertThat(hentDokument(dokument).getStatus()).isEqualTo(DokumentStatus.UTSATT_BEHANDLING);
        assertThat(hentDokument(dokument).getBehandlingId()).isNull();
        verify(mottak, never()).mottaDokument(any(), anyCollection());
        verify(validator).validerDokumenter(null, List.of(dokument));
    }

    @Test
    void skal_gjenoppta_gjennom_vanlig_mottak_etter_avslutning_og_tåle_gjentatt_kjøring() {
        var behandling = opprettBehandling(BehandlingStatus.UTREDES, BehandlingÅrsakType.ENDRET_AKTIVITET);
        var dokument = lagreDokument(DokumentStatus.MOTTATT, Brevkode.AKTIVITETSPENGER_SOKNAD);
        brukVurderer((sak, dokumenter) -> new UtsattDokumentVurdering(dokumenter, List.of()));
        håndterDokumenter();
        behandling.avsluttBehandling();
        entityManager.flush();
        var kontekst = new BehandlingskontrollKontekst(fagsak.getId(), fagsak.getAktørId(),
            repositoryProvider.getBehandlingLåsRepository().taLås(behandling.getId()));
        observer.behandlingAvsluttet(BehandlingStatusEvent.nyEvent(kontekst, BehandlingStatus.AVSLUTTET, BehandlingStatus.UTREDES));
        assertThat(tasker(GjenopptaUtsatteDokumenterTask.TASKTYPE)).hasSize(1);

        brukVurderer((sak, dokumenter) -> new UtsattDokumentVurdering(List.of(), dokumenter));
        gjenoppta();
        gjenoppta();
        assertThat(hentDokument(dokument).getStatus()).isEqualTo(DokumentStatus.MOTTATT);
        assertThat(tasker(HåndterMottattDokumentTask.TASKTYPE)).hasSize(1);

        doAnswer(invocation -> {
            Collection<MottattDokument> dokumenter = invocation.getArgument(1);
            dokumenter.forEach(d -> d.setBehandlingId(behandling.getId()));
            dokumentRepository.oppdaterStatus(List.copyOf(dokumenter), DokumentStatus.GYLDIG);
            return null;
        }).when(mottak).mottaDokument(eq(fagsak), anyCollection());
        håndterDokumenter();
        håndterDokumenter();

        assertThat(hentDokument(dokument).getStatus()).isEqualTo(DokumentStatus.GYLDIG);
        assertThat(hentDokument(dokument).getBehandlingId()).isEqualTo(behandling.getId());
        verify(mottak).mottaDokument(fagsak, List.of(dokument));
    }

    @Test
    void skal_behandle_øvrige_dokumenter_mens_søknaden_venter() {
        opprettBehandling(BehandlingStatus.UTREDES, BehandlingÅrsakType.ENDRET_LIVSOPPHOLDSYTELSE);
        var søknad = lagreDokument(DokumentStatus.MOTTATT, Brevkode.AKTIVITETSPENGER_SOKNAD);
        var annetDokument = lagreDokument(DokumentStatus.MOTTATT, Brevkode.UNGDOMSYTELSE_INNTEKTRAPPORTERING);
        brukVurderer((sak, dokumenter) -> new UtsattDokumentVurdering(List.of(søknad), List.of(annetDokument)));

        håndterDokumenter();

        assertThat(hentDokument(søknad).getStatus()).isEqualTo(DokumentStatus.UTSATT_BEHANDLING);
        verify(mottak).mottaDokument(fagsak, List.of(annetDokument));
    }

    @Test
    void skal_persistere_delvis_frigivelse_og_opprette_én_håndteringstask() {
        var fortsattUtsatt = lagreDokument(DokumentStatus.UTSATT_BEHANDLING, Brevkode.AKTIVITETSPENGER_SOKNAD);
        var kanFrigis = lagreDokument(DokumentStatus.UTSATT_BEHANDLING, Brevkode.AKTIVITETSPENGER_SOKNAD);
        brukVurderer((sak, dokumenter) -> new UtsattDokumentVurdering(List.of(fortsattUtsatt), List.of(kanFrigis)));

        gjenoppta();

        assertThat(hentDokument(kanFrigis).getStatus()).isEqualTo(DokumentStatus.MOTTATT);
        assertThat(hentDokument(fortsattUtsatt).getStatus()).isEqualTo(DokumentStatus.UTSATT_BEHANDLING);
        assertThat(tasker(HåndterMottattDokumentTask.TASKTYPE)).hasSize(1);
    }

    @Test
    void skal_utsette_frigitt_dokument_igjen_hvis_ny_opphørsbehandling_oppstår() {
        var dokument = lagreDokument(DokumentStatus.UTSATT_BEHANDLING, Brevkode.AKTIVITETSPENGER_SOKNAD);
        gjenoppta();
        opprettBehandling(BehandlingStatus.UTREDES, BehandlingÅrsakType.ENDRET_AKTIVITET);
        brukVurderer((sak, dokumenter) -> new UtsattDokumentVurdering(dokumenter, List.of()));

        håndterDokumenter();

        assertThat(hentDokument(dokument).getStatus()).isEqualTo(DokumentStatus.UTSATT_BEHANDLING);
        verify(mottak, never()).mottaDokument(any(), anyCollection());
    }

    @Test
    void skal_reparere_glemte_utsatte_dokumenter_via_døgnsjekken() {
        var dokument = lagreDokument(DokumentStatus.UTSATT_BEHANDLING, Brevkode.AKTIVITETSPENGER_SOKNAD);

        batchTask.doTask(ProsessTaskData.forProsessTask(GjenopptaUtsatteDokumenterBatchTask.class));

        assertThat(tasker(GjenopptaUtsatteDokumenterTask.TASKTYPE)).hasSize(1);
        gjenoppta();
        assertThat(hentDokument(dokument).getStatus()).isEqualTo(DokumentStatus.MOTTATT);
        assertThat(tasker(HåndterMottattDokumentTask.TASKTYPE)).hasSize(1);
    }

    @ParameterizedTest
    @EnumSource(value = DokumentStatus.class, names = {"UTSATT_BEHANDLING", "MOTTATT"})
    void skal_bevare_utsatt_dokument_ved_duplikatmottak(DokumentStatus status) {
        var dokument = lagreDokument(status, Brevkode.AKTIVITETSPENGER_SOKNAD);
        var duplikat = new MottattDokument.Builder()
            .medFagsakId(fagsak.getId())
            .medJournalPostId(dokument.getJournalpostId())
            .medType(dokument.getType())
            .medMottattDato(LocalDate.of(2026, 12, 1))
            .build();

        assertThat(mottatteDokumentTjeneste.lagreMottattDokumentPåFagsak(duplikat)).isEqualTo(dokument.getId());
        assertThat(hentDokument(dokument).getStatus()).isEqualTo(status);
        assertThat(dokumentRepository.hentMottatteDokumentMedFagsakId(fagsak.getId())).hasSize(1);
    }

    @Test
    void skal_ikke_gjenbehandle_asynkrone_dokumenter_med_status_behandler() {
        var søknad = lagreDokument(DokumentStatus.BEHANDLER, Brevkode.AKTIVITETSPENGER_SOKNAD);
        var inntekt = lagreDokument(DokumentStatus.BEHANDLER, Brevkode.UNGDOMSYTELSE_INNTEKTRAPPORTERING);

        håndterDokumenter();

        assertThat(hentDokument(søknad).getStatus()).isEqualTo(DokumentStatus.BEHANDLER);
        assertThat(hentDokument(inntekt).getStatus()).isEqualTo(DokumentStatus.BEHANDLER);
        verify(mottak, never()).mottaDokument(any(), anyCollection());
        verify(validator, never()).validerDokumenter(any(), anyCollection());
    }

    @ParameterizedTest
    @EnumSource(value = DokumentStatus.class, names = {"MOTTATT", "BEHANDLER", "GYLDIG", "HENLAGT", "UGYLDIG"})
    void skal_ikke_gjenoppta_eller_velge_ut_dokumenter_med_annen_status(DokumentStatus status) {
        var dokument = lagreDokument(status, Brevkode.AKTIVITETSPENGER_SOKNAD);

        assertThat(tjeneste.harDokumenterTilGjenopptak(fagsak)).isFalse();
        batchTask.doTask(ProsessTaskData.forProsessTask(GjenopptaUtsatteDokumenterBatchTask.class));
        gjenoppta();

        assertThat(hentDokument(dokument).getStatus()).isEqualTo(status);
        assertThat(tasker(GjenopptaUtsatteDokumenterTask.TASKTYPE)).isEmpty();
        assertThat(tasker(HåndterMottattDokumentTask.TASKTYPE)).isEmpty();
    }

    @Test
    void skal_rulle_tilbake_både_frigivelse_og_lagret_håndteringstask() {
        var dokument = lagreDokument(DokumentStatus.UTSATT_BEHANDLING, Brevkode.AKTIVITETSPENGER_SOKNAD);
        var feiletTasklagring = mock(ProsessTaskTjeneste.class);
        doAnswer(invocation -> {
            prosessTaskTjeneste.lagre(invocation.<ProsessTaskData>getArgument(0));
            throw new IllegalStateException("Feil etter tasklagring");
        }).when(feiletTasklagring).lagre(any(ProsessTaskData.class));
        var tjenesteMedFeil = new UtsattDokumentbehandlingTjeneste(
            dokumentRepository, fagsakProsessTaskRepository, feiletTasklagring,
            new UnitTestLookupInstanceImpl<>((fagsak, dokumenter) -> new UtsattDokumentVurdering(List.of(), dokumenter)));
        var taskMedFeil = new GjenopptaUtsatteDokumenterTask(repositoryProvider, tjenesteMedFeil);
        var taskData = ProsessTaskData.forProsessTask(GjenopptaUtsatteDokumenterTask.class);
        taskData.setFagsakId(fagsak.getId());
        entityManager.createNativeQuery("savepoint foer_gjenopptak").executeUpdate();

        assertThatThrownBy(() -> taskMedFeil.doTask(taskData)).isInstanceOf(IllegalStateException.class).hasMessage("Feil etter tasklagring");
        assertThat(tasker(HåndterMottattDokumentTask.TASKTYPE)).hasSize(1);
        assertThat(hentDokument(dokument).getStatus()).isEqualTo(DokumentStatus.MOTTATT);
        entityManager.createNativeQuery("rollback to savepoint foer_gjenopptak").executeUpdate();
        entityManager.clear();

        assertThat(hentDokument(dokument).getStatus()).isEqualTo(DokumentStatus.UTSATT_BEHANDLING);
        assertThat(tasker(HåndterMottattDokumentTask.TASKTYPE)).isEmpty();
    }

    @Test
    void skal_rulle_tilbake_avslutning_og_opprettet_gjenopptakstask_sammen() {
        var behandling = opprettBehandling(BehandlingStatus.UTREDES, BehandlingÅrsakType.ENDRET_BOSTED);
        lagreDokument(DokumentStatus.UTSATT_BEHANDLING, Brevkode.AKTIVITETSPENGER_SOKNAD);
        entityManager.createNativeQuery("savepoint foer_avslutning").executeUpdate();
        behandling.avsluttBehandling();
        entityManager.flush();
        var kontekst = new BehandlingskontrollKontekst(fagsak.getId(), fagsak.getAktørId(),
            repositoryProvider.getBehandlingLåsRepository().taLås(behandling.getId()));
        observer.behandlingAvsluttet(BehandlingStatusEvent.nyEvent(kontekst, BehandlingStatus.AVSLUTTET, BehandlingStatus.UTREDES));
        assertThat(tasker(GjenopptaUtsatteDokumenterTask.TASKTYPE)).hasSize(1);

        entityManager.createNativeQuery("rollback to savepoint foer_avslutning").executeUpdate();
        entityManager.clear();

        assertThat(repositoryProvider.getBehandlingRepository().hentBehandling(behandling.getId()).getStatus()).isEqualTo(BehandlingStatus.UTREDES);
        assertThat(tasker(GjenopptaUtsatteDokumenterTask.TASKTYPE)).isEmpty();
    }

    private void håndterDokumenter() {
        var task = new HåndterMottattDokumentTask(repositoryProvider, new UnitTestLookupInstanceImpl<>(mottak),
            mottatteDokumentTjeneste, validatorProvider, tjeneste);
        var taskData = ProsessTaskData.forProsessTask(HåndterMottattDokumentTask.class);
        taskData.setFagsakId(fagsak.getId());
        task.doTask(taskData);
    }

    private void brukVurderer(UtsattDokumentVurderer vurderer) {
        tjeneste = new UtsattDokumentbehandlingTjeneste(dokumentRepository, fagsakProsessTaskRepository,
            prosessTaskTjeneste, new UnitTestLookupInstanceImpl<>(vurderer));
        gjenopptakTask = new GjenopptaUtsatteDokumenterTask(repositoryProvider, tjeneste);
        observer = new UtsattDokumentbehandlingObserver(repositoryProvider.getFagsakRepository(), tjeneste, prosessTaskTjeneste);
    }

    private void gjenoppta() {
        var task = ProsessTaskData.forProsessTask(GjenopptaUtsatteDokumenterTask.class);
        task.setFagsakId(fagsak.getId());
        gjenopptakTask.doTask(task);
    }

    private Behandling opprettBehandling(BehandlingStatus status, BehandlingÅrsakType årsak) {
        var behandling = Behandling.forFørstegangssøknad(fagsak)
            .medBehandlingStatus(status)
            .medOpprettetDato(LocalDateTime.of(2026, 12, 1, 10, 0))
            .build();
        BehandlingÅrsak.builder(årsak).buildFor(behandling);
        entityManager.persist(behandling);
        entityManager.flush();
        return behandling;
    }

    private MottattDokument lagreDokument(DokumentStatus status, Brevkode type) {
        var dokument = new MottattDokument.Builder()
            .medFagsakId(fagsak.getId())
            .medJournalPostId(new JournalpostId(++journalpostId))
            .medType(type)
            .medMottattDato(LocalDate.of(2026, 12, 1))
            .build();
        return dokumentRepository.lagre(dokument, status);
    }

    private MottattDokument hentDokument(MottattDokument dokument) {
        entityManager.flush();
        return dokumentRepository.hentMottattDokument(dokument.getId()).orElseThrow();
    }

    private List<ProsessTaskData> tasker(String tasktype) {
        return prosessTaskTjeneste.finnAlle(tasktype, ProsessTaskStatus.KLAR).stream()
            .filter(t -> fagsak.getId().equals(t.getFagsakId())).toList();
    }

    @FagsakYtelseTypeRef(FagsakYtelseType.AKTIVITETSPENGER)
    private static class AktivitetspengerMottak implements InnhentDokumentTjeneste {
        @Override
        public void mottaDokument(Fagsak fagsak, Collection<MottattDokument> mottattDokument) {
        }
    }
}
