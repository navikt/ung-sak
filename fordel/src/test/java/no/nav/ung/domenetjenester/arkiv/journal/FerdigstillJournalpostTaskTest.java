package no.nav.ung.domenetjenester.arkiv.journal;

import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.ung.domenetjenester.arkiv.ArkivTjeneste;
import no.nav.ung.domenetjenester.arkiv.JournalpostInfo;
import no.nav.ung.domenetjenester.arkiv.dok.DokTjeneste;
import no.nav.ung.sak.typer.JournalpostId;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class FerdigstillJournalpostTaskTest {

    private static final JournalpostId KOPI = new JournalpostId("1000");

    private final ArkivTjeneste arkivTjeneste = mock(ArkivTjeneste.class);
    private final DokTjeneste dokTjeneste = mock(DokTjeneste.class);
    private final FerdigstillJournalpostTask task = new FerdigstillJournalpostTask(arkivTjeneste, dokTjeneste);

    @Test
    void ferdigstiller_kopien() {
        medJournalstatus(Journalstatus.MOTTATT);

        task.doTask(taskData());

        verify(dokTjeneste).ferdigstillJournalpost(KOPI);
    }

    @Test
    void hopper_over_allerede_journalført_kopi_ved_rekjøring() {
        medJournalstatus(Journalstatus.JOURNALFOERT);

        task.doTask(taskData());

        verifyNoInteractions(dokTjeneste);
    }

    @Test
    void lar_feil_gå_videre_slik_at_tasken_kan_prøves_på_nytt() {
        medJournalstatus(Journalstatus.MOTTATT);
        doThrow(new IllegalStateException("ferdigstilling feilet")).when(dokTjeneste).ferdigstillJournalpost(KOPI);

        assertThatThrownBy(() -> task.doTask(taskData())).hasMessage("ferdigstilling feilet");
    }

    @Test
    void krever_journalpostId_før_arkivkall() {
        assertThatThrownBy(() -> task.doTask(ProsessTaskData.forProsessTask(FerdigstillJournalpostTask.class)))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("Mangler journalpostId");

        verifyNoInteractions(arkivTjeneste, dokTjeneste);
    }

    private void medJournalstatus(Journalstatus status) {
        var journalpost = new JournalpostInfo();
        journalpost.setJournalstatus(status);
        when(arkivTjeneste.hentJournalpostInfo(KOPI)).thenReturn(journalpost);
    }

    private static ProsessTaskData taskData() {
        var data = ProsessTaskData.forProsessTask(FerdigstillJournalpostTask.class);
        data.setProperty(FerdigstillJournalpostTask.JOURNALPOST_ID, KOPI.getVerdi());
        return data;
    }
}
