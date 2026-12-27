package no.nav.ung.sak.mottak.dokumentmottak;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskStatus;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.kodeverk.dokument.DokumentStatus;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottattDokument;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottatteDokumentRepository;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakProsessTaskRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@ApplicationScoped
public class UtsattDokumentbehandlingTjeneste {

    private static final Logger log = LoggerFactory.getLogger(UtsattDokumentbehandlingTjeneste.class);
    private static final Set<ProsessTaskStatus> FERDIGE_TASKSTATUSER = Set.of(ProsessTaskStatus.FERDIG, ProsessTaskStatus.KJOERT);

    private MottatteDokumentRepository dokumentRepository;
    private FagsakProsessTaskRepository fagsakProsessTaskRepository;
    private ProsessTaskTjeneste prosessTaskTjeneste;
    private Instance<UtsattDokumentVurderer> utsattDokumentVurderere;


    UtsattDokumentbehandlingTjeneste() {
    }

    @Inject
    public UtsattDokumentbehandlingTjeneste(MottatteDokumentRepository dokumentRepository,
                                            FagsakProsessTaskRepository fagsakProsessTaskRepository,
                                            ProsessTaskTjeneste prosessTaskTjeneste,
                                            @Any Instance<UtsattDokumentVurderer> utsattDokumentVurderere) {
        this.dokumentRepository = dokumentRepository;
        this.fagsakProsessTaskRepository = fagsakProsessTaskRepository;
        this.prosessTaskTjeneste = prosessTaskTjeneste;
        this.utsattDokumentVurderere = utsattDokumentVurderere;
    }

    static boolean erAktivitetspengesøknadUtenBehandling(Fagsak fagsak, MottattDokument dokument) {
        return fagsak.getYtelseType() == FagsakYtelseType.AKTIVITETSPENGER
            && dokument.getType() == Brevkode.AKTIVITETSPENGER_SOKNAD
            && dokument.getBehandlingId() == null;
    }

    public List<MottattDokument> utsettSøknaderVedBehov(Fagsak fagsak, List<MottattDokument> dokumenter) {
        Optional<UtsattDokumentVurderer> vurderer = UtsattDokumentVurderer.finnVurderer(utsattDokumentVurderere, fagsak.getYtelseType());
        if (vurderer.isEmpty()) {
            return dokumenter;
        }

        var utsattDokumentVurdering = vurderer.get().vurderUtsettelseAvDokumenter(fagsak, dokumenter);
        dokumentRepository.oppdaterStatus(utsattDokumentVurdering.skalUtsettes(), DokumentStatus.UTSATT_BEHANDLING);
        log.info("Utsetter {} aktivitetspengesøknader på fagsak {} på grunn av åpen opphørsbehandling",
            utsattDokumentVurdering.skalUtsettes().size(), fagsak.getSaksnummer());
        return utsattDokumentVurdering.skalIkkeUtsettes();
    }

    public boolean harDokumenterTilGjenopptak(Fagsak fagsak) {
        return !hentDokumenterTilGjenopptak(fagsak, false).isEmpty();
    }

    /**
     * Kalles fra gjenopptakstasken med fagsakslås, slik at taskoppretting og frigivelse ikke konkurrerer.
     */
    @Transactional
    public void gjenoppta(Fagsak fagsak) {
        Optional<UtsattDokumentVurderer> vurderer = UtsattDokumentVurderer.finnVurderer(utsattDokumentVurderere, fagsak.getYtelseType());
        if (vurderer.isEmpty()) {
            return;
        }
        var dokumenter = hentDokumenterTilGjenopptak(fagsak, true);
        if (dokumenter.isEmpty()) {
            return;
        }

        var utsattDokumentVurdering = vurderer.get().vurderUtsettelseAvDokumenter(fagsak, dokumenter);

        if (utsattDokumentVurdering.skalIkkeUtsettes().isEmpty()) {
            return;
        }

        var taskstatuser = fagsakProsessTaskRepository.finnStatuserForTaskPåFagsak(fagsak.getId(), HåndterMottattDokumentTask.TASKTYPE);
        if (taskstatuser.contains(ProsessTaskStatus.FEILET) || taskstatuser.contains(ProsessTaskStatus.SUSPENDERT)) {
            log.info("Gjenopptar ikke {} aktivitetspengesøknader på fagsak {}: håndteringstask har feilet eller er suspendert",
                utsattDokumentVurdering.skalIkkeUtsettes().size(), fagsak.getSaksnummer());
            return;
        }

        dokumentRepository.oppdaterStatus(utsattDokumentVurdering.skalIkkeUtsettes(), DokumentStatus.MOTTATT);
        if (FERDIGE_TASKSTATUSER.containsAll(taskstatuser)) {
            var task = ProsessTaskData.forProsessTask(HåndterMottattDokumentTask.class);
            task.setFagsakId(fagsak.getId());
            task.setCallIdFraEksisterende();
            prosessTaskTjeneste.lagre(task);
        }
        log.info("Frigitt {} aktivitetspengesøknader til behandling på fagsak {}", dokumenter.size(), fagsak.getSaksnummer());
    }

    private List<MottattDokument> hentDokumenterTilGjenopptak(Fagsak fagsak, boolean taSkriveLås) {
        return dokumentRepository.hentMottatteDokumentMedFagsakId(fagsak.getId(), taSkriveLås,
                DokumentStatus.UTSATT_BEHANDLING).stream()
            .filter(d -> erAktivitetspengesøknadUtenBehandling(fagsak, d))
            .filter(d -> d.getStatus() == DokumentStatus.UTSATT_BEHANDLING)
            .toList();
    }

}
