package no.nav.ung.sak.mottak.dokumentmottak;

import jakarta.enterprise.event.Event;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.sak.behandlingslager.behandling.søknad.PapirinnsendingDokumentMottattEvent;
import no.nav.ung.sak.typer.JournalpostId;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class SaksbehandlingDokumentmottakTjenesteTest {
    private final ProsessTaskTjeneste tasks = mock(ProsessTaskTjeneste.class);
    private final DokumentValidatorProvider validatorer = mock(DokumentValidatorProvider.class);
    private final MottatteDokumentTjeneste dokumenter = mock(MottatteDokumentTjeneste.class);
    @SuppressWarnings("unchecked")
    private final Event<PapirinnsendingDokumentMottattEvent> events = mock(Event.class);
    private final SaksbehandlingDokumentmottakTjeneste tjeneste =
        new SaksbehandlingDokumentmottakTjeneste(tasks, validatorer, dokumenter, events);

    @Test
    void skal_varsle_om_mottatt_avp_søknad_etter_validering_og_lagring() {
        var dokument = dokument();
        var validator = mock(DokumentValidator.class);
        when(validatorer.finnValidator(Brevkode.AKTIVITETSPENGER_SOKNAD)).thenReturn(validator);
        when(dokumenter.lagreMottattDokumentPåFagsak(any())).thenReturn(1L);

        tjeneste.dokumenterAnkommet(List.of(dokument));

        var rekkefølge = inOrder(validator, dokumenter, events);
        rekkefølge.verify(validator).validerDokument(any());
        rekkefølge.verify(dokumenter).lagreMottattDokumentPåFagsak(any());
        rekkefølge.verify(events).fire(new PapirinnsendingDokumentMottattEvent(
            10L, dokument.getJournalpostId(), dokument.getPayload()));
    }

    @Test
    void skal_ikke_varsle_lukking_dersom_dokumentet_er_ugyldig() {
        var validator = mock(DokumentValidator.class);
        when(validatorer.finnValidator(Brevkode.AKTIVITETSPENGER_SOKNAD)).thenReturn(validator);
        doThrow(new DokumentValideringException("Ugyldig søknad")).when(validator).validerDokument(any());
        when(dokumenter.lagreMottattDokumentPåFagsak(any())).thenReturn(1L);

        assertThatThrownBy(() -> tjeneste.dokumenterAnkommet(List.of(dokument())))
            .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(events, tasks);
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
