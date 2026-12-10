package no.nav.ung.sak.mottak.dokumentmottak;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskStatus;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.kodeverk.dokument.DokumentStatus;
import no.nav.ung.kodeverk.vilkår.VilkårsavklaringÅrsaker;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottattDokument;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottatteDokumentRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakProsessTaskRepository;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.Saksnummer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UtsattDokumentbehandlingTjenesteTest {

    @Mock
    private BehandlingRepository behandlingRepository;
    @Mock
    private MottatteDokumentRepository dokumentRepository;
    @Mock
    private FagsakProsessTaskRepository taskRepository;
    @Mock
    private ProsessTaskTjeneste taskTjeneste;
    @Mock
    private Fagsak fagsak;

    private UtsattDokumentbehandlingTjeneste tjeneste;

    @BeforeEach
    void setUp() {
        tjeneste = new UtsattDokumentbehandlingTjeneste(behandlingRepository, dokumentRepository, taskRepository, taskTjeneste);
        when(fagsak.getYtelseType()).thenReturn(FagsakYtelseType.AKTIVITETSPENGER);
    }

    @ParameterizedTest
    @MethodSource("avklaringsårsaker")
    void skal_utsette_søknad_for_hver_avklaringsårsak_og_behandle_øvrige_dokumenter(BehandlingÅrsakType årsak) {
        when(fagsak.getId()).thenReturn(1L);
        when(fagsak.getSaksnummer()).thenReturn(new Saksnummer("10001"));
        var behandling = mock(Behandling.class);
        when(behandling.getBehandlingÅrsakerTyper()).thenReturn(List.of(årsak, BehandlingÅrsakType.NY_SØKT_PERIODE));
        when(behandlingRepository.hentBehandlingerSomIkkeErAvsluttetForFagsakId(1L)).thenReturn(List.of(behandling));
        var søknad = dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.MOTTATT, null);
        var inntekt = dokument(Brevkode.UNGDOMSYTELSE_INNTEKTRAPPORTERING, DokumentStatus.MOTTATT, null);

        assertThat(tjeneste.utsettSøknaderVedÅpenOpphørsbehandling(fagsak, List.of(søknad, inntekt))).containsExactly(inntekt);

        verify(dokumentRepository).oppdaterStatus(List.of(søknad), DokumentStatus.UTSATT_BEHANDLING);
    }

    @Test
    void skal_ikke_utsette_søknad_uten_blokkerende_årsak() {
        when(fagsak.getId()).thenReturn(1L);
        var behandling = mock(Behandling.class);
        when(behandling.getBehandlingÅrsakerTyper()).thenReturn(List.of(BehandlingÅrsakType.NY_SØKT_PERIODE));
        when(behandlingRepository.hentBehandlingerSomIkkeErAvsluttetForFagsakId(1L)).thenReturn(List.of(behandling));
        var søknad = dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.MOTTATT, null);

        assertThat(tjeneste.utsettSøknaderVedÅpenOpphørsbehandling(fagsak, List.of(søknad))).containsExactly(søknad);

        verifyNoInteractions(dokumentRepository, taskRepository, taskTjeneste);
    }

    @Test
    void skal_ikke_utsette_dokumenter_som_allerede_har_behandling_eller_er_ferdige() {
        var koblet = dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.MOTTATT, 2L);
        var gyldig = dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.GYLDIG, null);
        var behandler = dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.BEHANDLER, null);

        assertThat(tjeneste.utsettSøknaderVedÅpenOpphørsbehandling(fagsak, List.of(koblet, gyldig, behandler)))
            .containsExactly(koblet, gyldig, behandler);

        verifyNoInteractions(behandlingRepository, dokumentRepository, taskRepository, taskTjeneste);
    }

    @Test
    void skal_ikke_endre_ungdomsprogramytelsen() {
        when(fagsak.getYtelseType()).thenReturn(FagsakYtelseType.UNGDOMSYTELSE);
        var søknad = dokument(Brevkode.UNGDOMSYTELSE_SOKNAD, DokumentStatus.MOTTATT, null);

        assertThat(tjeneste.utsettSøknaderVedÅpenOpphørsbehandling(fagsak, List.of(søknad))).containsExactly(søknad);
        tjeneste.gjenoppta(fagsak);
        assertThat(tjeneste.harDokumenterTilGjenopptak(fagsak)).isFalse();

        verifyNoInteractions(behandlingRepository, dokumentRepository, taskRepository, taskTjeneste);
    }

    @Test
    void skal_frigi_dokument_og_opprette_håndteringstask_når_sperren_er_borte() {
        var søknad = gjenopptakskandidat(DokumentStatus.UTSATT_BEHANDLING);
        when(taskRepository.finnStatuserForTaskPåFagsak(1L, HåndterMottattDokumentTask.TASKTYPE)).thenReturn(Set.of());

        tjeneste.gjenoppta(fagsak);

        verify(dokumentRepository).oppdaterStatus(List.of(søknad), DokumentStatus.MOTTATT);
        var task = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(taskTjeneste).lagre(task.capture());
        assertThat(task.getValue().getTaskType()).isEqualTo(HåndterMottattDokumentTask.TASKTYPE);
        assertThat(task.getValue().getFagsakId()).isEqualTo(1L);
        assertThat(task.getValue().getBehandlingId()).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = ProsessTaskStatus.class, names = {"KLAR", "VETO", "VENTER_SVAR"})
    void skal_gjenbruke_eksisterende_aktiv_håndteringstask(ProsessTaskStatus status) {
        var søknad = gjenopptakskandidat(DokumentStatus.UTSATT_BEHANDLING);
        when(taskRepository.finnStatuserForTaskPåFagsak(1L, HåndterMottattDokumentTask.TASKTYPE)).thenReturn(Set.of(status));

        tjeneste.gjenoppta(fagsak);

        verify(dokumentRepository).oppdaterStatus(List.of(søknad), DokumentStatus.MOTTATT);
        verifyNoInteractions(taskTjeneste);
    }

    @ParameterizedTest
    @EnumSource(value = ProsessTaskStatus.class, names = {"FEILET", "SUSPENDERT"})
    void skal_ikke_omgå_feilede_eller_suspenderte_håndteringstasker(ProsessTaskStatus status) {
        gjenopptakskandidat(DokumentStatus.UTSATT_BEHANDLING);
        when(taskRepository.finnStatuserForTaskPåFagsak(1L, HåndterMottattDokumentTask.TASKTYPE)).thenReturn(Set.of(status, ProsessTaskStatus.FERDIG));

        tjeneste.gjenoppta(fagsak);

        verify(dokumentRepository, never()).oppdaterStatus(anyList(), any());
        verifyNoInteractions(taskTjeneste);
    }

    @ParameterizedTest
    @EnumSource(value = ProsessTaskStatus.class, names = {"FERDIG", "KJOERT"})
    void skal_ikke_la_ferdige_tasker_hindre_nytt_gjenopptak(ProsessTaskStatus status) {
        gjenopptakskandidat(DokumentStatus.UTSATT_BEHANDLING);
        when(taskRepository.finnStatuserForTaskPåFagsak(1L, HåndterMottattDokumentTask.TASKTYPE)).thenReturn(Set.of(status));

        tjeneste.gjenoppta(fagsak);

        verify(taskTjeneste).lagre(any(ProsessTaskData.class));
    }

    @Test
    void skal_beholde_utsatt_status_når_en_annen_behandling_blokkerer() {
        gjenopptakskandidat(DokumentStatus.UTSATT_BEHANDLING);
        var behandling = mock(Behandling.class);
        when(behandling.getBehandlingÅrsakerTyper()).thenReturn(List.of(BehandlingÅrsakType.ENDRET_AKTIVITET));
        when(behandlingRepository.hentBehandlingerSomIkkeErAvsluttetForFagsakId(1L)).thenReturn(List.of(mock(Behandling.class), behandling));

        tjeneste.gjenoppta(fagsak);

        verify(dokumentRepository, never()).oppdaterStatus(anyList(), any());
        verifyNoInteractions(taskRepository, taskTjeneste);
    }

    @Test
    void skal_ikke_gjenoppta_ferdige_eller_koblede_dokumenter_fra_repositoryet() {
        when(fagsak.getId()).thenReturn(1L);
        when(dokumentRepository.hentMottatteDokumentMedFagsakId(eq(1L), anyBoolean(),
            eq(DokumentStatus.UTSATT_BEHANDLING))).thenReturn(List.of(
                dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.UTSATT_BEHANDLING, 2L),
                dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.GYLDIG, null),
                dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.MOTTATT, null),
                dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.BEHANDLER, null),
                dokument(Brevkode.UNGDOMSYTELSE_INNTEKTRAPPORTERING, DokumentStatus.BEHANDLER, null)));

        tjeneste.gjenoppta(fagsak);

        verifyNoInteractions(behandlingRepository, taskRepository, taskTjeneste);
        verify(dokumentRepository, never()).oppdaterStatus(anyList(), any());
    }

    private MottattDokument gjenopptakskandidat(DokumentStatus status) {
        when(fagsak.getId()).thenReturn(1L);
        org.mockito.Mockito.lenient().when(fagsak.getSaksnummer()).thenReturn(new Saksnummer("10001"));
        var søknad = dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, status, null);
        when(dokumentRepository.hentMottatteDokumentMedFagsakId(1L, true,
            DokumentStatus.UTSATT_BEHANDLING)).thenReturn(List.of(søknad));
        return søknad;
    }

    private MottattDokument dokument(Brevkode brevkode, DokumentStatus status, Long behandlingId) {
        return new MottattDokument.Builder()
            .medFagsakId(1L)
            .medBehandlingId(behandlingId)
            .medJournalPostId(new JournalpostId("10001"))
            .medMottattDato(LocalDate.of(2026, 12, 1))
            .medType(brevkode)
            .medStatus(status)
            .build();
    }

    static Stream<BehandlingÅrsakType> avklaringsårsaker() {
        return VilkårsavklaringÅrsaker.alleÅrsaker().stream();
    }
}
