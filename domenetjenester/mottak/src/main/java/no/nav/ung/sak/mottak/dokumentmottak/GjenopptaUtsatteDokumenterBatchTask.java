package no.nav.ung.sak.mottak.dokumentmottak;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.k9.prosesstask.api.BatchProsessTaskHandler;
import no.nav.k9.prosesstask.api.ProsessTask;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.k9.prosesstask.impl.cron.CronExpression;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.kodeverk.dokument.DokumentStatus;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottatteDokumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/// Oppretter task GjenopptaUtsatteDokumenterTask som sjekker om utsatte dokumenter på fagsaken kan kjøres prosesseres
/// Kjøres jevnlig basert gitt cron-uttrykk for å fange opp eventuelle feil i UtsattDokumentbehandlingObserver
@ApplicationScoped
@ProsessTask(value = GjenopptaUtsatteDokumenterBatchTask.TASKTYPE)
public class GjenopptaUtsatteDokumenterBatchTask implements BatchProsessTaskHandler {

    public static final String TASKTYPE = "batch.gjenopptaUtsatteDokumenter";
    private static final Logger log = LoggerFactory.getLogger(GjenopptaUtsatteDokumenterBatchTask.class);

    private MottatteDokumentRepository dokumentRepository;
    private ProsessTaskTjeneste prosessTaskTjeneste;

    GjenopptaUtsatteDokumenterBatchTask() {
    }

    @Inject
    public GjenopptaUtsatteDokumenterBatchTask(MottatteDokumentRepository dokumentRepository, ProsessTaskTjeneste prosessTaskTjeneste) {
        this.dokumentRepository = dokumentRepository;
        this.prosessTaskTjeneste = prosessTaskTjeneste;
    }

    @Override
    public CronExpression getCron() {
        return CronExpression.create("0 0 6 * * *");
    }

    @Override
    public void doTask(ProsessTaskData prosessTaskData) {
        var fagsakIder = dokumentRepository.hentFagsakIderMedDokumenterUtenBehandling(FagsakYtelseType.AKTIVITETSPENGER,
            Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.UTSATT_BEHANDLING);
        for (var fagsakId : fagsakIder) {
            var task = ProsessTaskData.forProsessTask(GjenopptaUtsatteDokumenterTask.class);
            task.setFagsakId(fagsakId);
            task.setCallIdFraEksisterende();
            prosessTaskTjeneste.lagre(task);
        }
        log.info("Planlagt kontroll av utsatte aktivitetspengesøknader på {} fagsaker", fagsakIder.size());
    }
}
