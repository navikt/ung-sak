package no.nav.ung.sak.domene.behandling.steg.parallellebehandlinger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskGruppe;
import no.nav.ung.kodeverk.behandling.BehandlingStatus;
import no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon;
import no.nav.ung.sak.behandling.prosessering.BehandlingProsesseringTjeneste;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.kontroll.ParallellBehandling;
import no.nav.ung.sak.behandlingslager.behandling.kontroll.ParallelleBehandlingerRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakProsessTaskRepository;

/**
 * Lager taskgruppen som oppdaterer en åpen ytelsesbehandling (B) med siste vedtak og reposisjonerer den:
 * <pre>
 * SynkroniserBehandlingTask(B)
 * → HenleggKontrollbehandlingUtenMånederTask   bare når B er kontrollbehandling
 * → GjenopptaBehandlingTask(B)
 * → (innhent registerdata)
 * → DiffOgReposisjonerTask(B)
 * → FortsettBehandlingTask(B)
 * </pre>
 * Hele gruppen lagres i én operasjon og får ett sekvensnummer på fagsaken. Tasker som opprettes senere på fagsaken,
 * kjører etter hele gruppen, så synkronisering, diff og reposisjonering kjører på samme data. Uferdige tasker på B
 * hindrer ikke opprettelsen. De kjører før eller etter gruppen, styrt av sekvensnummeret. En feilet task foran gruppen
 * stopper gruppen, som for andre tasker på fagsaken.
 * <p>
 * Snapshotet til diffen tas når gruppen lages, før synkroniseringen kopierer data. Diffen fanger derfor også endringer
 * som skjer mellom opprettelsen og kjøringen. I verste fall gir det ett tilbakehopp mer enn nødvendig.
 */
@Dependent
public class SynkroniseringsgruppeOppretter {

    private static final Logger log = LoggerFactory.getLogger(SynkroniseringsgruppeOppretter.class);

    private BehandlingRepository behandlingRepository;
    private ParallelleBehandlingerRepository parallelleBehandlingerRepository;
    private BehandlingProsesseringTjeneste behandlingProsesseringTjeneste;
    private FagsakProsessTaskRepository fagsakProsessTaskRepository;

    SynkroniseringsgruppeOppretter() {
        // for CDI proxy
    }

    @Inject
    public SynkroniseringsgruppeOppretter(BehandlingRepository behandlingRepository,
                                          ParallelleBehandlingerRepository parallelleBehandlingerRepository,
                                          BehandlingProsesseringTjeneste behandlingProsesseringTjeneste,
                                          FagsakProsessTaskRepository fagsakProsessTaskRepository) {
        this.behandlingRepository = behandlingRepository;
        this.parallelleBehandlingerRepository = parallelleBehandlingerRepository;
        this.behandlingProsesseringTjeneste = behandlingProsesseringTjeneste;
        this.fagsakProsessTaskRepository = fagsakProsessTaskRepository;
    }

    /**
     * Kalles i samme transaksjon som avslutningen av en ytelsesbehandling. Andre åpne ytelsesbehandlinger som ikke
     * bygger på kilden, får en synkroniseringsgruppe. Behandlinger som bygger på kilden og venter i ventepunktet for
     * vedtaksprioritet, tas av vent.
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
            } else if (behandling.harÅpentAksjonspunktMedType(AksjonspunktDefinisjon.AUTO_SATT_PÅ_VENT_VEDTAKSPRIORITET)) {
                gjenoppta(behandling);
            }
        }
    }

    /**
     * Lager en synkroniseringsgruppe for behandlingen, hvis den ikke allerede har en uferdig synkronisering. Den
     * uferdige synkroniseringen finner siste vedtak når den kjører, og snapshotet er eldre, så diffen fanger alt.
     */
    public void opprettHvisIkkeFinnes(Behandling behandling) {
        if (harUferdigSynkronisering(behandling)) {
            log.info("Behandling {} har allerede en uferdig synkronisering", behandling.getId());
            return;
        }
        fagsakProsessTaskRepository.lagreNyGruppe(lagSynkroniseringsgruppe(behandling));
    }

    ProsessTaskGruppe lagSynkroniseringsgruppe(Behandling behandling) {
        ProsessTaskGruppe gruppe = new ProsessTaskGruppe();
        gruppe.addNesteSekvensiell(SynkroniserBehandlingTask.lagTask(behandling));
        if (behandling.erKontrollbehandling()) {
            gruppe.addNesteSekvensiell(HenleggKontrollbehandlingUtenMånederTask.lagTask(behandling.getFagsakId(), behandling.getId()));
        }
        if (behandling.erSaksbehandlingAvsluttet()) {
            // Synk-tasken feiler i valideringen. Gjenoppta-gruppen kan ikke lages, og opprettelsen skal ikke feile
            // avslutningen av en annen behandling.
            log.warn("Behandling {} har status {} og kan ikke gjenopptas. Oppretter bare synkronisering", behandling.getId(), behandling.getStatus());
        } else {
            // Snapshotet til diffen tas her, før synk-tasken kopierer data.
            leggTil(gruppe, Objects.requireNonNull(behandlingProsesseringTjeneste.opprettTaskGruppeForSynkronisering(behandling),
                "gjenoppta-gruppe for behandling " + behandling.getId()));
        }
        gruppe.setCallIdFraEksisterende();
        log.info("Oppretter synkronisering av behandling {} med {} tasker", behandling.getId(), gruppe.getTasks().size());
        return gruppe;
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

    private void gjenoppta(Behandling behandling) {
        log.info("Gjenopptar behandling {} som venter i ventepunktet for vedtaksprioritet", behandling.getId());
        ProsessTaskGruppe gruppe = behandlingProsesseringTjeneste.opprettTaskGruppeForGjenopptaOppdaterFortsett(behandling, false, false, false);
        if (gruppe != null) {
            fagsakProsessTaskRepository.lagreNyGruppe(gruppe);
        }
    }

    /**
     * Legger taskene fra {@code tillegg} sist i {@code gruppe} og beholder rekkefølgen og parallelliteten.
     */
    static void leggTil(ProsessTaskGruppe gruppe, ProsessTaskGruppe tillegg) {
        Map<String, List<ProsessTaskData>> perSekvens = new LinkedHashMap<>();
        for (ProsessTaskGruppe.Entry entry : tillegg.getTasks()) {
            perSekvens.computeIfAbsent(entry.getSekvens(), s -> new ArrayList<>()).add(entry.getTask());
        }
        for (List<ProsessTaskData> tasker : perSekvens.values()) {
            if (tasker.size() == 1) {
                gruppe.addNesteSekvensiell(tasker.getFirst());
            } else {
                gruppe.addNesteParallell(tasker);
            }
        }
    }
}
