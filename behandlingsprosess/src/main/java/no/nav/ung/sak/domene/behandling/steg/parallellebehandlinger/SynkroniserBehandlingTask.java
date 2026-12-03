package no.nav.ung.sak.domene.behandling.steg.parallellebehandlinger;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.k9.prosesstask.api.ProsessTask;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskGruppe;
import no.nav.ung.sak.behandling.prosessering.BehandlingProsesseringTjeneste;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingLåsRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakLåsRepository;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakProsessTaskRepository;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakProsesstaskRekkefølge;
import no.nav.ung.sak.behandlingslager.task.FagsakProsessTask;

/**
 * Oppdaterer én åpen ytelsesbehandling med vedtatte data fra siste avsluttede behandling. Se
 * {@link SynkroniserÅpneBehandlingerTjeneste}.
 * <p>
 * Tasken ligger først i taskgruppen som {@link SynkroniseringsgruppeOppretter} lager, foran gjenoppta, diff og
 * fortsett for samme behandling. Hele gruppen lagres samtidig og får ett sekvensnummer på fagsaken, så ingen andre
 * tasker på fagsaken kan kjøre mellom synkroniseringen og reposisjoneringen.
 * <p>
 * Tasken låser behandlingen og så fagsaken, slik at vurderingen av vedtaksprioritet ikke kjører samtidig.
 */
@ApplicationScoped
@ProsessTask(SynkroniserBehandlingTask.TASKTYPE)
@FagsakProsesstaskRekkefølge(gruppeSekvens = true)
public class SynkroniserBehandlingTask extends FagsakProsessTask {

    /** Maks 50 tegn ({@code prosess_task.task_type}). */
    public static final String TASKTYPE = "behandlingskontroll.synkroniserBehandling";

    private BehandlingRepository behandlingRepository;
    private SynkroniserÅpneBehandlingerTjeneste synkroniserÅpneBehandlingerTjeneste;
    private BehandlingProsesseringTjeneste behandlingProsesseringTjeneste;
    private FagsakProsessTaskRepository fagsakProsessTaskRepository;

    SynkroniserBehandlingTask() {
        // for CDI proxy
    }

    @Inject
    public SynkroniserBehandlingTask(FagsakLåsRepository fagsakLåsRepository,
                                     BehandlingLåsRepository behandlingLåsRepository,
                                     BehandlingRepository behandlingRepository,
                                     SynkroniserÅpneBehandlingerTjeneste synkroniserÅpneBehandlingerTjeneste, BehandlingProsesseringTjeneste behandlingProsesseringTjeneste, FagsakProsessTaskRepository fagsakProsessTaskRepository) {
        super(fagsakLåsRepository, behandlingLåsRepository);
        this.behandlingRepository = behandlingRepository;
        this.synkroniserÅpneBehandlingerTjeneste = synkroniserÅpneBehandlingerTjeneste;
        this.behandlingProsesseringTjeneste = behandlingProsesseringTjeneste;
        this.fagsakProsessTaskRepository = fagsakProsessTaskRepository;
    }

    static ProsessTaskData lagTask(Behandling behandling) {
        var task = ProsessTaskData.forProsessTask(SynkroniserBehandlingTask.class);
        task.setBehandling(behandling.getFagsakId(), behandling.getId(), behandling.getAktørId().getId());
        return task;
    }

    @Override
    protected void prosesser(ProsessTaskData prosessTaskData) {
        Behandling behandling = behandlingRepository.hentBehandling(prosessTaskData.getBehandlingId());
        logContext(behandling.getFagsak());
        ProsessTaskGruppe gruppe = behandlingProsesseringTjeneste.opprettTaskGruppeForGjenopptaOppdaterFortsett(behandling, false, false, false);
        synkroniserÅpneBehandlingerTjeneste.synkroniser(behandling);
        fagsakProsessTaskRepository.lagreNyGruppeKunHvisIkkeAlleredeFinnesOgIngenHarFeilet(behandling.getFagsakId(), behandling.getId(), gruppe);
    }

}
