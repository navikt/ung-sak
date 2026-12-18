package no.nav.ung.sak.mottak.dokumentmottak;

import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottattDokument;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import org.mockito.ArgumentCaptor;
import no.nav.ung.sak.typer.JournalpostId;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SaksbehandlingDokumentmottakTjenesteTest {
    private final ProsessTaskTjeneste tasks = mock(ProsessTaskTjeneste.class);
    private final DokumentValidatorProvider validatorer = mock(DokumentValidatorProvider.class);
    private final MottatteDokumentTjeneste dokumenter = mock(MottatteDokumentTjeneste.class);
    private final SaksbehandlingDokumentmottakTjeneste tjeneste =
        new SaksbehandlingDokumentmottakTjeneste(tasks, validatorer, dokumenter);

    @Test
    void skal_bevare_originaldato_og_starte_ordinært_mottak_etter_validering_og_lagring() {
        var dokument = dokument();
        var validator = mock(DokumentValidator.class);
        when(validatorer.finnValidator(Brevkode.AKTIVITETSPENGER_SOKNAD)).thenReturn(validator);
        when(dokumenter.lagreMottattDokumentPåFagsak(any())).thenReturn(1L);

        tjeneste.dokumenterAnkommet(List.of(dokument));

        var rekkefølge = inOrder(validator, dokumenter, tasks);
        rekkefølge.verify(validator).validerDokument(any());
        var mottatt = ArgumentCaptor.forClass(MottattDokument.class);
        rekkefølge.verify(dokumenter).lagreMottattDokumentPåFagsak(mottatt.capture());
        var task = ArgumentCaptor.forClass(ProsessTaskData.class);
        rekkefølge.verify(tasks).lagre(task.capture());
        assertThat(mottatt.getValue().getMottattDato()).isEqualTo(dokument.getForsendelseMottatt());
        assertThat(mottatt.getValue().getMottattTidspunkt()).isEqualTo(dokument.getForsendelseMottattTidspunkt());
        assertThat(mottatt.getValue().getJournalpostId()).isEqualTo(dokument.getJournalpostId());
        assertThat(task.getValue().getTaskType()).isEqualTo(HåndterMottattDokumentTask.TASKTYPE);
    }

    @Test
    void skal_ikke_starte_mottak_dersom_dokumentet_er_ugyldig() {
        var validator = mock(DokumentValidator.class);
        when(validatorer.finnValidator(Brevkode.AKTIVITETSPENGER_SOKNAD)).thenReturn(validator);
        doThrow(new DokumentValideringException("Ugyldig søknad")).when(validator).validerDokument(any());
        when(dokumenter.lagreMottattDokumentPåFagsak(any())).thenReturn(1L);

        assertThatThrownBy(() -> tjeneste.dokumenterAnkommet(List.of(dokument())))
            .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(tasks);
    }

    private static InngåendeSaksdokument dokument() {
        var mottatt = LocalDate.of(2026, 4, 20);
        return InngåendeSaksdokument.builder()
            .medFagsak(10L, FagsakYtelseType.AKTIVITETSPENGER)
            .medJournalpostId(new JournalpostId("987654"))
            .medForsendelseMottatt(mottatt)
            .medForsendelseMottatt(mottatt.atStartOfDay())
            .medType(Brevkode.AKTIVITETSPENGER_SOKNAD)
            .medPayload("{}")
            .build();
    }
}
