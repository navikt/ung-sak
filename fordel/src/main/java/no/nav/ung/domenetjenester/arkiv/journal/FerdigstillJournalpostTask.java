package no.nav.ung.domenetjenester.arkiv.journal;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.k9.prosesstask.api.ProsessTask;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskHandler;
import no.nav.ung.domenetjenester.arkiv.ArkivTjeneste;
import no.nav.ung.domenetjenester.arkiv.dok.DokTjeneste;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakProsesstaskRekkefølge;
import no.nav.ung.sak.typer.JournalpostId;

import java.util.Objects;

@ApplicationScoped
@ProsessTask(FerdigstillJournalpostTask.TASKTYPE)
@FagsakProsesstaskRekkefølge(gruppeSekvens = false)
public class FerdigstillJournalpostTask implements ProsessTaskHandler {

    public static final String TASKTYPE = "journalpost.ferdigstill";
    public static final String JOURNALPOST_ID = "journalpostId";

    private ArkivTjeneste arkivTjeneste;
    private DokTjeneste dokTjeneste;

    FerdigstillJournalpostTask() {
        // CDI
    }

    @Inject
    public FerdigstillJournalpostTask(ArkivTjeneste arkivTjeneste, DokTjeneste dokTjeneste) {
        this.arkivTjeneste = arkivTjeneste;
        this.dokTjeneste = dokTjeneste;
    }

    @Override
    public void doTask(ProsessTaskData prosessTaskData) {
        var journalpostId = new JournalpostId(Objects.requireNonNull(prosessTaskData.getPropertyValue(JOURNALPOST_ID), "Mangler journalpostId"));
        if (arkivTjeneste.hentJournalpostInfo(journalpostId).getJournalstatus() != Journalstatus.JOURNALFOERT) {
            dokTjeneste.ferdigstillJournalpost(journalpostId);
        }
    }
}
