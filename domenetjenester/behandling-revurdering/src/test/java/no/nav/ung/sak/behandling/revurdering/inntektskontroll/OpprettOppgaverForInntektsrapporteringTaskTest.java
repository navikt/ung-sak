package no.nav.ung.sak.behandling.revurdering.inntektskontroll;

import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskGruppe;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.Saksnummer;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OpprettOppgaverForInntektsrapporteringTaskTest {

    private static final LocalDate FOM = LocalDate.of(2026, 11, 1);
    private static final LocalDate TOM = LocalDate.of(2026, 11, 30);

    private final ProsessTaskTjeneste prosessTaskTjeneste = mock(ProsessTaskTjeneste.class);
    private final FinnSakerForInntektkontroll finnSakerForInntektkontroll = mock(FinnSakerForInntektkontroll.class);
    private final OpprettOppgaverForInntektsrapporteringTask task = new OpprettOppgaverForInntektsrapporteringTask(prosessTaskTjeneste, finnSakerForInntektkontroll);

    @Test
    void skal_ikke_opprette_oppgave_for_ikke_digital_bruker() {
        var digital = Fagsak.opprettNy(FagsakYtelseType.AKTIVITETSPENGER, AktørId.dummy(), new Saksnummer("DIGITAL1"), FOM, null);
        var ikkeDigital = Fagsak.opprettNyForIkkeDigitalBruker(FagsakYtelseType.AKTIVITETSPENGER, AktørId.dummy(), new Saksnummer("PAPIR1"), FOM, null);
        when(finnSakerForInntektkontroll.finnFagsaker(FOM, TOM)).thenReturn(List.of(digital, ikkeDigital));

        task.doTask(lagTask());

        ArgumentCaptor<ProsessTaskGruppe> captor = ArgumentCaptor.forClass(ProsessTaskGruppe.class);
        verify(prosessTaskTjeneste).lagre(captor.capture());
        assertThat(captor.getValue().getTasks())
            .extracting(entry -> entry.getTask().getSaksnummer())
            .containsExactly("DIGITAL1");
    }

    private static ProsessTaskData lagTask() {
        var data = ProsessTaskData.forProsessTask(OpprettOppgaverForInntektsrapporteringTask.class);
        data.setProperty(OpprettOppgaverForInntektsrapporteringTask.PERIODE_FOM, FOM.toString());
        data.setProperty(OpprettOppgaverForInntektsrapporteringTask.PERIODE_TOM, TOM.toString());
        data.setProperty(OpprettOppgaverForInntektsrapporteringTask.DRY_RUN, "false");
        return data;
    }
}
