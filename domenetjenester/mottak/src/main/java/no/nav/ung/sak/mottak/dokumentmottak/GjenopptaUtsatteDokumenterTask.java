package no.nav.ung.sak.mottak.dokumentmottak;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.k9.prosesstask.api.ProsessTask;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepositoryProvider;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakProsesstaskRekkefølge;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakRepository;
import no.nav.ung.sak.behandlingslager.task.FagsakProsessTask;

@ApplicationScoped
@ProsessTask(value = GjenopptaUtsatteDokumenterTask.TASKTYPE)
@FagsakProsesstaskRekkefølge(gruppeSekvens = false)
public class GjenopptaUtsatteDokumenterTask extends FagsakProsessTask {

    public static final String TASKTYPE = "mottak.gjenopptaUtsatteDokumenter";

    private FagsakRepository fagsakRepository;
    private UtsattDokumentbehandlingTjeneste utsattDokumentbehandlingTjeneste;

    GjenopptaUtsatteDokumenterTask() {
    }

    @Inject
    public GjenopptaUtsatteDokumenterTask(BehandlingRepositoryProvider repositoryProvider,
                                          UtsattDokumentbehandlingTjeneste utsattDokumentbehandlingTjeneste) {
        super(repositoryProvider.getFagsakLåsRepository(), repositoryProvider.getBehandlingLåsRepository());
        this.fagsakRepository = repositoryProvider.getFagsakRepository();
        this.utsattDokumentbehandlingTjeneste = utsattDokumentbehandlingTjeneste;
    }

    @Override
    protected void prosesser(ProsessTaskData prosessTaskData) {
        var fagsak = fagsakRepository.finnEksaktFagsak(prosessTaskData.getFagsakId());
        logContext(fagsak);
        utsattDokumentbehandlingTjeneste.gjenoppta(fagsak);
    }
}
