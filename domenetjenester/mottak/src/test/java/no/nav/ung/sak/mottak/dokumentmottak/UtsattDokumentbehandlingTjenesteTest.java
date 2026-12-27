package no.nav.ung.sak.mottak.dokumentmottak;

import jakarta.enterprise.inject.Instance;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskStatus;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.kodeverk.dokument.DokumentStatus;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottattDokument;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottatteDokumentRepository;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakProsessTaskRepository;
import no.nav.ung.sak.test.util.UnitTestLookupInstanceImpl;
import no.nav.ung.sak.typer.JournalpostId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.annotation.Annotation;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UtsattDokumentbehandlingTjenesteTest {

    @Mock
    private MottatteDokumentRepository dokumentRepository;
    @Mock
    private FagsakProsessTaskRepository taskRepository;
    @Mock
    private ProsessTaskTjeneste taskTjeneste;
    @Mock
    private Fagsak fagsak;

    private UtsattDokumentbehandlingTjeneste tjeneste;
    private long journalpostId;

    @BeforeEach
    void setUp() {
        tjeneste = tjenesteMedVurderer((sak, dokumenter) -> new UtsattDokumentVurdering(List.of(), dokumenter));
    }

    @Test
    void skal_lagre_vurdererens_partisjon_og_returnere_dokumentene_som_ikke_utsettes() {
        aktivitetspenger();
        var søknad = dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.MOTTATT, null);
        var annetDokument = dokument(Brevkode.UNGDOMSYTELSE_INNTEKTRAPPORTERING, DokumentStatus.MOTTATT, null);
        tjeneste = tjenesteMedVurderer((sak, dokumenter) ->
            new UtsattDokumentVurdering(List.of(søknad), List.of(annetDokument)));

        assertThat(tjeneste.utsettSøknaderVedBehov(fagsak, List.of(søknad, annetDokument)))
            .containsExactly(annetDokument);

        verify(dokumentRepository).oppdaterStatus(List.of(søknad), DokumentStatus.UTSATT_BEHANDLING);
    }

    @Test
    void skal_returnere_inndata_og_ikke_gjenoppta_uten_vurderer() {
        when(fagsak.getId()).thenReturn(1L);
        when(fagsak.getYtelseType()).thenReturn(FagsakYtelseType.UNGDOMSYTELSE);
        tjeneste = tjenesteUtenVurderer();
        var søknad = dokument(Brevkode.UNGDOMSYTELSE_SOKNAD, DokumentStatus.MOTTATT, null);

        assertThat(tjeneste.utsettSøknaderVedBehov(fagsak, List.of(søknad))).containsExactly(søknad);
        tjeneste.gjenoppta(fagsak);
        assertThat(tjeneste.harDokumenterTilGjenopptak(fagsak)).isFalse();

        verify(dokumentRepository).hentMottatteDokumentMedFagsakId(1L, false, DokumentStatus.UTSATT_BEHANDLING);
        verifyNoInteractions(taskRepository, taskTjeneste);
    }

    @Test
    void skal_ikke_gjenoppta_når_repositoryet_ikke_finner_kandidater() {
        when(fagsak.getId()).thenReturn(1L);
        aktivitetspenger();
        tjeneste.gjenoppta(fagsak);

        verify(dokumentRepository).hentMottatteDokumentMedFagsakId(1L, true, DokumentStatus.UTSATT_BEHANDLING);
        verify(dokumentRepository, never()).oppdaterStatus(anyList(), any());
        verifyNoInteractions(taskRepository, taskTjeneste);
    }

    @Test
    void skal_frigi_dokument_og_opprette_håndteringstask_når_vurdereren_frigir_det() {
        var søknad = gjenopptakskandidat();
        when(taskRepository.finnStatuserForTaskPåFagsak(1L, HåndterMottattDokumentTask.TASKTYPE)).thenReturn(Set.of());

        tjeneste.gjenoppta(fagsak);

        verify(dokumentRepository).oppdaterStatus(List.of(søknad), DokumentStatus.MOTTATT);
        var task = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(taskTjeneste).lagre(task.capture());
        assertThat(task.getValue().getTaskType()).isEqualTo(HåndterMottattDokumentTask.TASKTYPE);
        assertThat(task.getValue().getFagsakId()).isEqualTo(1L);
        assertThat(task.getValue().getBehandlingId()).isNull();
    }

    @Test
    void skal_bare_frigi_dokumentene_som_vurdereren_partisjonerer_som_klare() {
        when(fagsak.getId()).thenReturn(1L);
        aktivitetspenger();
        var fortsattUtsatt = dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.UTSATT_BEHANDLING, null);
        var kanFrigis = dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.UTSATT_BEHANDLING, null);
        when(dokumentRepository.hentMottatteDokumentMedFagsakId(1L, true,
            DokumentStatus.UTSATT_BEHANDLING)).thenReturn(List.of(fortsattUtsatt, kanFrigis));
        tjeneste = tjenesteMedVurderer((sak, dokumenter) ->
            new UtsattDokumentVurdering(List.of(fortsattUtsatt), List.of(kanFrigis)));
        when(taskRepository.finnStatuserForTaskPåFagsak(1L, HåndterMottattDokumentTask.TASKTYPE)).thenReturn(Set.of());

        tjeneste.gjenoppta(fagsak);

        verify(dokumentRepository).oppdaterStatus(List.of(kanFrigis), DokumentStatus.MOTTATT);
        verify(taskTjeneste).lagre(any(ProsessTaskData.class));
    }

    @Test
    void skal_ikke_sende_koblede_dokumenter_eller_feil_status_og_brevkode_til_vurdereren() {
        when(fagsak.getId()).thenReturn(1L);
        aktivitetspenger();
        var kobletUtsatt = dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.UTSATT_BEHANDLING, 22L);
        var gyldig = dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.GYLDIG, null);
        var mottatt = dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.MOTTATT, null);
        var behandler = dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.BEHANDLER, null);
        var utenStatus = mock(MottattDokument.class);
        when(utenStatus.getType()).thenReturn(Brevkode.AKTIVITETSPENGER_SOKNAD);
        when(utenStatus.getStatus()).thenReturn(null);
        when(utenStatus.getBehandlingId()).thenReturn(null);
        var feilBrevkode = dokument(Brevkode.UNGDOMSYTELSE_INNTEKTRAPPORTERING, DokumentStatus.UTSATT_BEHANDLING, null);
        var kandidat = dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.UTSATT_BEHANDLING, null);
        when(dokumentRepository.hentMottatteDokumentMedFagsakId(1L, true,
            DokumentStatus.UTSATT_BEHANDLING)).thenReturn(List.of(
            kobletUtsatt, gyldig, mottatt, behandler, utenStatus, feilBrevkode, kandidat));
        var vurderer = mock(UtsattDokumentVurderer.class);
        when(vurderer.vurderUtsettelseAvDokumenter(eq(fagsak), anyList()))
            .thenReturn(new UtsattDokumentVurdering(List.of(), List.of(kandidat)));
        tjeneste = tjenesteMedVurderer(vurderer);
        when(taskRepository.finnStatuserForTaskPåFagsak(1L, HåndterMottattDokumentTask.TASKTYPE)).thenReturn(Set.of());

        tjeneste.gjenoppta(fagsak);

        verify(vurderer).vurderUtsettelseAvDokumenter(fagsak, List.of(kandidat));
        verifyNoMoreInteractions(vurderer);
        verify(dokumentRepository).oppdaterStatus(List.of(kandidat), DokumentStatus.MOTTATT);
    }

    @ParameterizedTest
    @EnumSource(value = ProsessTaskStatus.class, names = {"KLAR", "VETO", "VENTER_SVAR"})
    void skal_gjenbruke_eksisterende_aktiv_håndteringstask(ProsessTaskStatus status) {
        var søknad = gjenopptakskandidat();
        when(taskRepository.finnStatuserForTaskPåFagsak(1L, HåndterMottattDokumentTask.TASKTYPE)).thenReturn(Set.of(status));

        tjeneste.gjenoppta(fagsak);

        verify(dokumentRepository).oppdaterStatus(List.of(søknad), DokumentStatus.MOTTATT);
        verifyNoInteractions(taskTjeneste);
    }

    @ParameterizedTest
    @EnumSource(value = ProsessTaskStatus.class, names = {"FEILET", "SUSPENDERT"})
    void skal_ikke_omgå_feilede_eller_suspenderte_håndteringstasker(ProsessTaskStatus status) {
        gjenopptakskandidat();
        when(taskRepository.finnStatuserForTaskPåFagsak(1L, HåndterMottattDokumentTask.TASKTYPE))
            .thenReturn(Set.of(status, ProsessTaskStatus.FERDIG));

        tjeneste.gjenoppta(fagsak);

        verify(dokumentRepository, never()).oppdaterStatus(anyList(), any());
        verifyNoInteractions(taskTjeneste);
    }

    @ParameterizedTest
    @EnumSource(value = ProsessTaskStatus.class, names = {"FERDIG", "KJOERT"})
    void skal_ikke_la_ferdige_tasker_hindre_nytt_gjenopptak(ProsessTaskStatus status) {
        gjenopptakskandidat();
        when(taskRepository.finnStatuserForTaskPåFagsak(1L, HåndterMottattDokumentTask.TASKTYPE)).thenReturn(Set.of(status));

        tjeneste.gjenoppta(fagsak);

        verify(taskTjeneste).lagre(any(ProsessTaskData.class));
    }

    @Test
    void skal_beholde_utsatt_status_når_vurdereren_ikke_frigir_dokumentet() {
        gjenopptakskandidat();
        tjeneste = tjenesteMedVurderer((sak, dokumenter) -> new UtsattDokumentVurdering(dokumenter, List.of()));

        tjeneste.gjenoppta(fagsak);

        verify(dokumentRepository, never()).oppdaterStatus(anyList(), any());
        verifyNoInteractions(taskRepository, taskTjeneste);
    }

    private MottattDokument gjenopptakskandidat() {
        when(fagsak.getId()).thenReturn(1L);
        aktivitetspenger();
        var søknad = dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.UTSATT_BEHANDLING, null);
        when(dokumentRepository.hentMottatteDokumentMedFagsakId(1L, true,
            DokumentStatus.UTSATT_BEHANDLING)).thenReturn(List.of(søknad));
        return søknad;
    }

    private void aktivitetspenger() {
        when(fagsak.getYtelseType()).thenReturn(FagsakYtelseType.AKTIVITETSPENGER);
    }

    private UtsattDokumentbehandlingTjeneste tjenesteMedVurderer(UtsattDokumentVurderer vurderer) {
        return new UtsattDokumentbehandlingTjeneste(dokumentRepository, taskRepository, taskTjeneste,
            new UnitTestLookupInstanceImpl<>(vurderer));
    }

    @SuppressWarnings("unchecked")
    private UtsattDokumentbehandlingTjeneste tjenesteUtenVurderer() {
        Instance<UtsattDokumentVurderer> instances = mock(Instance.class);
        Instance<UtsattDokumentVurderer> selected = mock(Instance.class);
        when(instances.select(eq(UtsattDokumentVurderer.class), any(Annotation[].class))).thenReturn(selected);
        when(selected.isResolvable()).thenReturn(false);
        when(selected.isAmbiguous()).thenReturn(false);
        return new UtsattDokumentbehandlingTjeneste(dokumentRepository, taskRepository, taskTjeneste, instances);
    }

    private MottattDokument dokument(Brevkode brevkode, DokumentStatus status, Long behandlingId) {
        return new MottattDokument.Builder()
            .medFagsakId(1L)
            .medBehandlingId(behandlingId)
            .medJournalPostId(new JournalpostId(++journalpostId))
            .medMottattDato(LocalDate.of(2026, 12, 1))
            .medType(brevkode)
            .medStatus(status)
            .build();
    }
}
