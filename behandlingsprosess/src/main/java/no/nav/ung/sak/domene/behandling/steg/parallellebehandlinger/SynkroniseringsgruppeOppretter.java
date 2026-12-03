package no.nav.ung.sak.domene.behandling.steg.parallellebehandlinger;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.kontroll.ParallellBehandling;
import no.nav.ung.sak.behandlingslager.behandling.kontroll.ParallelleBehandlingerRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakProsessTaskRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

/**
 * Lager tasken som oppdaterer en åpen ytelsesbehandling (B) med siste vedtak
 */
@Dependent
public class SynkroniseringsgruppeOppretter {

    private static final Logger log = LoggerFactory.getLogger(SynkroniseringsgruppeOppretter.class);

    private BehandlingRepository behandlingRepository;
    private ParallelleBehandlingerRepository parallelleBehandlingerRepository;
    private FagsakProsessTaskRepository fagsakProsessTaskRepository;

    SynkroniseringsgruppeOppretter() {
        // for CDI proxy
    }

    @Inject
    public SynkroniseringsgruppeOppretter(BehandlingRepository behandlingRepository,
                                          ParallelleBehandlingerRepository parallelleBehandlingerRepository,
                                          FagsakProsessTaskRepository fagsakProsessTaskRepository) {
        this.behandlingRepository = behandlingRepository;
        this.parallelleBehandlingerRepository = parallelleBehandlingerRepository;
        this.fagsakProsessTaskRepository = fagsakProsessTaskRepository;
    }

    /**
     * Kalles i samme transaksjon som avslutningen av en ytelsesbehandling. Andre åpne ytelsesbehandlinger som ikke
     * bygger på kilden, får en synkroniseringstask
     * <p>
     * Kilden er den avsluttede behandlingen, eller siste avsluttede, ikke-henlagte ytelsesbehandling når den avsluttede
     * er henlagt. Kilden tas fra behandlingen og ikke fra databasen, fordi native SQL ikke ser avslutningen før den er
     * skrevet til databasen.
     */
    public void opprettVedAvslutning(Behandling avsluttet) {
        Long fagsakId = avsluttet.getFagsakId();
        Optional<Long> kildeId = avsluttet.erHenlagt()
            ? parallelleBehandlingerRepository.finnSisteAvsluttedeIkkeHenlagteYtelsesbehandlingId(fagsakId)
            : Optional.of(avsluttet.getId());

        for (ParallellBehandling åpen : parallelleBehandlingerRepository.hentAndreIkkeAvsluttedeYtelsesbehandlinger(fagsakId, avsluttet.getId())) {
            Behandling behandling = behandlingRepository.hentBehandling(åpen.behandlingId());
            if (kildeId.isPresent() && !byggerPå(behandling, kildeId.get())) {
                opprettHvisIkkeFinnes(behandling);
            } else {
                log.info("Behandling {} bygger på kilde {}. Gjør ingenting.", behandling.getId(), kildeId.get());
            }
        }
    }

    /**
     * Lager en synkroniseringsgruppe for behandlingen, hvis den ikke allerede har en uferdig synkronisering. Den
     * uferdige synkroniseringen finner siste vedtak når den kjører
     */
    public void opprettHvisIkkeFinnes(Behandling behandling) {
        if (harUferdigSynkronisering(behandling)) {
            log.info("Behandling {} har allerede en uferdig synkronisering", behandling.getId());
            return;
        }
        if (!behandling.erSaksbehandlingAvsluttet()) {
            fagsakProsessTaskRepository.lagreNyGruppe(SynkroniserBehandlingTask.lagTask(behandling));
        } else {
            log.warn("Behandling {} hadde avsluttet saksbehandling og kan ikke synkroniseres med vedtak", behandling.getId());
        }
    }

    private boolean harUferdigSynkronisering(Behandling behandling) {
        return fagsakProsessTaskRepository.finnAlleÅpneTasksForAngittSøk(behandling.getFagsakId(), behandling.getId(), null).stream()
            .anyMatch(t -> SynkroniserBehandlingTask.TASKTYPE.equals(t.getTaskType()));
    }

    /**
     * Som {@link VedtaksprioritetTjeneste#byggerPåSisteVedtak(Long, Long)}, men mot en gitt kilde. Er
     * originalbehandlingen under iverksetting, bygger behandlingen på et vedtak som er nyere enn kilden.
     */
    private boolean byggerPå(Behandling behandling, Long kildeId) {
        Optional<Long> originalBehandlingId = behandling.getOriginalBehandlingId();
        if (originalBehandlingId.isEmpty()) {
            return false;
        }
        if (originalBehandlingId.get().equals(kildeId)) {
            return true;
        }
        return behandlingRepository.hentBehandling(originalBehandlingId.get()).erUnderIverksettelse();
    }
}
