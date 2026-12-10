package no.nav.ung.sak.mottak.dokumentmottak;

import java.util.List;
import java.util.Set;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskStatus;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.kodeverk.dokument.DokumentStatus;
import no.nav.ung.kodeverk.vilkår.VilkårsavklaringÅrsaker;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottattDokument;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottatteDokumentRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakProsessTaskRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@ApplicationScoped
public class UtsattDokumentbehandlingTjeneste {

    private static final Logger log = LoggerFactory.getLogger(UtsattDokumentbehandlingTjeneste.class);
    private static final Set<ProsessTaskStatus> FERDIGE_TASKSTATUSER = Set.of(ProsessTaskStatus.FERDIG, ProsessTaskStatus.KJOERT);

    private BehandlingRepository behandlingRepository;
    private MottatteDokumentRepository dokumentRepository;
    private FagsakProsessTaskRepository fagsakProsessTaskRepository;
    private ProsessTaskTjeneste prosessTaskTjeneste;

    UtsattDokumentbehandlingTjeneste() {
    }

    @Inject
    public UtsattDokumentbehandlingTjeneste(BehandlingRepository behandlingRepository,
                                            MottatteDokumentRepository dokumentRepository,
                                            FagsakProsessTaskRepository fagsakProsessTaskRepository,
                                            ProsessTaskTjeneste prosessTaskTjeneste) {
        this.behandlingRepository = behandlingRepository;
        this.dokumentRepository = dokumentRepository;
        this.fagsakProsessTaskRepository = fagsakProsessTaskRepository;
        this.prosessTaskTjeneste = prosessTaskTjeneste;
    }

    static boolean erAktivitetspengesøknadUtenBehandling(Fagsak fagsak, MottattDokument dokument) {
        return fagsak.getYtelseType() == FagsakYtelseType.AKTIVITETSPENGER
            && dokument.getType() == Brevkode.AKTIVITETSPENGER_SOKNAD
            && dokument.getBehandlingId() == null;
    }

    public List<MottattDokument> utsettSøknaderVedÅpenOpphørsbehandling(Fagsak fagsak, List<MottattDokument> dokumenter) {
        var søknader = dokumenter.stream()
            .filter(d -> erAktivitetspengesøknadUtenBehandling(fagsak, d))
            .filter(d -> d.getStatus() == DokumentStatus.MOTTATT || d.getStatus() == DokumentStatus.BEHANDLER)
            .toList();
        if (søknader.isEmpty() || !harBlokkerendeBehandling(fagsak.getId())) {
            return dokumenter;
        }
        dokumentRepository.oppdaterStatus(søknader, DokumentStatus.UTSATT_BEHANDLING);
        log.info("Utsetter {} aktivitetspengesøknader på fagsak {} på grunn av åpen opphørsbehandling",
            søknader.size(), fagsak.getSaksnummer());
        return dokumenter.stream().filter(d -> !søknader.contains(d)).toList();
    }

    public boolean harDokumenterTilGjenopptak(Fagsak fagsak) {
        return fagsak.getYtelseType() == FagsakYtelseType.AKTIVITETSPENGER
            && !hentDokumenterTilGjenopptak(fagsak, false).isEmpty();
    }

    /** Kalles fra gjenopptakstasken med fagsakslås, slik at taskoppretting og frigivelse ikke konkurrerer. */
    @Transactional
    public void gjenoppta(Fagsak fagsak) {
        if (fagsak.getYtelseType() != FagsakYtelseType.AKTIVITETSPENGER) {
            return;
        }
        var dokumenter = hentDokumenterTilGjenopptak(fagsak, true);
        if (dokumenter.isEmpty()) {
            return;
        }
        if (harBlokkerendeBehandling(fagsak.getId())) {
            dokumentRepository.oppdaterStatus(dokumenter, DokumentStatus.UTSATT_BEHANDLING);
            return;
        }

        var taskstatuser = fagsakProsessTaskRepository.finnStatuserForTaskPåFagsak(fagsak.getId(), HåndterMottattDokumentTask.TASKTYPE);
        if (taskstatuser.contains(ProsessTaskStatus.FEILET) || taskstatuser.contains(ProsessTaskStatus.SUSPENDERT)) {
            log.info("Gjenopptar ikke {} aktivitetspengesøknader på fagsak {}: håndteringstask har feilet eller er suspendert",
                dokumenter.size(), fagsak.getSaksnummer());
            return;
        }

        dokumentRepository.oppdaterStatus(dokumenter, DokumentStatus.BEHANDLER);
        if (taskstatuser.stream().allMatch(FERDIGE_TASKSTATUSER::contains)) {
            var task = ProsessTaskData.forProsessTask(HåndterMottattDokumentTask.class);
            task.setFagsakId(fagsak.getId());
            task.setCallIdFraEksisterende();
            prosessTaskTjeneste.lagre(task);
        }
        log.info("Frigitt {} aktivitetspengesøknader til behandling på fagsak {}", dokumenter.size(), fagsak.getSaksnummer());
    }

    private List<MottattDokument> hentDokumenterTilGjenopptak(Fagsak fagsak, boolean taSkriveLås) {
        return dokumentRepository.hentMottatteDokumentMedFagsakId(fagsak.getId(), taSkriveLås,
                DokumentStatus.UTSATT_BEHANDLING, DokumentStatus.BEHANDLER).stream()
            .filter(d -> erAktivitetspengesøknadUtenBehandling(fagsak, d))
            .filter(d -> d.getStatus() == DokumentStatus.UTSATT_BEHANDLING || d.getStatus() == DokumentStatus.BEHANDLER)
            .toList();
    }

    private boolean harBlokkerendeBehandling(Long fagsakId) {
        var årsaker = VilkårsavklaringÅrsaker.alleÅrsaker();
        return behandlingRepository.hentBehandlingerSomIkkeErAvsluttetForFagsakId(fagsakId).stream()
            .anyMatch(b -> b.getBehandlingÅrsakerTyper().stream().anyMatch(årsaker::contains));
    }
}
