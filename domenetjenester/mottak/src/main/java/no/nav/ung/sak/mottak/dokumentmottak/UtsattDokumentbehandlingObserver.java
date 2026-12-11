package no.nav.ung.sak.mottak.dokumentmottak;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.ung.sak.behandlingskontroll.events.BehandlingStatusEvent;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakRepository;

@ApplicationScoped
public class UtsattDokumentbehandlingObserver {

    private FagsakRepository fagsakRepository;
    private UtsattDokumentbehandlingTjeneste utsattDokumentbehandlingTjeneste;
    private ProsessTaskTjeneste prosessTaskTjeneste;

    UtsattDokumentbehandlingObserver() {
    }

    @Inject
    public UtsattDokumentbehandlingObserver(FagsakRepository fagsakRepository,
                                            UtsattDokumentbehandlingTjeneste utsattDokumentbehandlingTjeneste,
                                            ProsessTaskTjeneste prosessTaskTjeneste) {
        this.fagsakRepository = fagsakRepository;
        this.utsattDokumentbehandlingTjeneste = utsattDokumentbehandlingTjeneste;
        this.prosessTaskTjeneste = prosessTaskTjeneste;
    }

    public void behandlingAvsluttet(@Observes BehandlingStatusEvent.BehandlingAvsluttetEvent event) {
        var fagsak = fagsakRepository.finnEksaktFagsak(event.getFagsakId());
        if (utsattDokumentbehandlingTjeneste.harDokumenterTilGjenopptak(fagsak)) {
            var task = ProsessTaskData.forProsessTask(GjenopptaUtsatteDokumenterTask.class);
            task.setFagsakId(fagsak.getId());
            task.setCallIdFraEksisterende();
            prosessTaskTjeneste.lagre(task);
        }
    }
}
