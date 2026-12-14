package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.ung.domenetjenester.arkiv.ArkivTjeneste;
import no.nav.ung.domenetjenester.arkiv.JournalpostInfo;
import no.nav.ung.fordel.handler.FordelProsessTaskTjeneste;
import no.nav.ung.fordel.handler.MottattMelding;
import no.nav.ung.fordel.handler.MottattMeldingTjeneste;
import no.nav.ung.sak.typer.JournalpostId;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class OpprettPapirinnsendingTaskTest {
    private final ProsessTaskTjeneste tasks = mock(ProsessTaskTjeneste.class);
    private final ArkivTjeneste arkiv = mock(ArkivTjeneste.class);
    private final AktivitetspengerPapirsøknadTjeneste tjeneste = mock(AktivitetspengerPapirsøknadTjeneste.class);
    private final OpprettPapirinnsendingTask task = new OpprettPapirinnsendingTask(
        new FordelProsessTaskTjeneste(tasks, mock(MottattMeldingTjeneste.class)), arkiv, tjeneste);

    @Test
    void skal_opprette_fra_original_og_avslutte_taskkjeden() {
        var melding = melding();
        var original = new JournalpostInfo();
        when(arkiv.hentJournalpostMetadata(melding.getJournalPostId())).thenReturn(original);

        task.doTask(melding.getProsessTaskData());

        verify(tjeneste).opprettFraOriginal(original);
        verifyNoInteractions(tasks);
    }

    @Test
    void skal_avvise_task_uten_journalpost() {
        var data = new ProsessTaskData(OpprettPapirinnsendingTask.class);

        assertThatThrownBy(() -> task.doTask(data)).isInstanceOf(IllegalStateException.class)
            .hasMessage("Mangler journalpostId for papirinnsending");

        verifyNoInteractions(arkiv, tjeneste, tasks);
    }

    @Test
    void skal_la_feil_i_oppretting_gå_til_taskoppfølging() {
        var melding = melding();
        var original = new JournalpostInfo();
        when(arkiv.hentJournalpostMetadata(melding.getJournalPostId())).thenReturn(original);
        doThrow(new IllegalStateException("Oppretting feilet")).when(tjeneste).opprettFraOriginal(original);

        assertThatThrownBy(() -> task.doTask(melding.getProsessTaskData())).isInstanceOf(IllegalStateException.class)
            .hasMessage("Oppretting feilet");

        verifyNoInteractions(tasks);
    }

    private static MottattMelding melding() {
        var melding = new MottattMelding(new ProsessTaskData(OpprettPapirinnsendingTask.class).medSekvens("2"));
        melding.setJournalPostId(new JournalpostId("654321"));
        return melding;
    }
}
