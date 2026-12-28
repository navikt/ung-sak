package no.nav.ung.sak.web.app.tjenester.los;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import no.nav.k9.felles.konfigurasjon.konfig.KonfigVerdi;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.ung.kodeverk.historikk.HistorikkAktør;
import no.nav.ung.kodeverk.produksjonsstyring.MerknadPlassering;
import no.nav.ung.kodeverk.produksjonsstyring.MerknadType;
import no.nav.ung.sak.behandling.hendelse.produksjonsstyring.BehandlingProsessHendelseMapper;
import no.nav.ung.sak.behandling.hendelse.produksjonsstyring.LosTaskSekvensGenerator;
import no.nav.ung.sak.behandling.hendelse.produksjonsstyring.PubliserEventTask;
import no.nav.ung.sak.behandling.hendelse.produksjonsstyring.PubliserEventTaskImpl;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.historikk.Historikkinnslag;
import no.nav.ung.sak.behandlingslager.behandling.historikk.HistorikkinnslagLinjeBuilder;
import no.nav.ung.sak.behandlingslager.behandling.historikk.HistorikkinnslagRepository;
import no.nav.ung.sak.behandlingslager.behandling.merknad.BehandlingMerknad;
import no.nav.ung.sak.behandlingslager.behandling.merknad.BehandlingMerknadRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakLåsRepository;
import no.nav.ung.sak.behandlingslager.fagsak.merknad.FagsakMerknad;
import no.nav.ung.sak.behandlingslager.fagsak.merknad.FagsakMerknadRepository;
import no.nav.ung.sak.domene.typer.tid.JsonObjectMapper;
import no.nav.ung.sak.domene.typer.tid.JsonObjectMapperKodeverdiSomStringSerializer;
import no.nav.ung.sak.kontrakt.behandling.BehandlingProsessHendelse;
import no.nav.ung.sak.web.app.tjenester.los.dto.EndreMerknadRequest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static no.nav.ung.kodeverk.hendelse.EventHendelse.ENDRET_BEHANDLINGMERKNAD;

@Dependent
public class LosMerknadTjeneste {

    private final BehandlingRepository behandlingRepository;
    private final FagsakLåsRepository fagsakLåsRepository;
    private final BehandlingMerknadRepository behandlingMerknadRepository;
    private final FagsakMerknadRepository fagsakMerknadRepository;
    private final HistorikkinnslagRepository historikkinnslagRepository;
    private final BehandlingProsessHendelseMapper behandlingProsessHendelseMapper;
    private final ProsessTaskTjeneste prosessTaskTjeneste;
    private final boolean kodeverkSomStringTopics;

    @Inject
    public LosMerknadTjeneste(BehandlingRepository behandlingRepository,
                              FagsakLåsRepository fagsakLåsRepository,
                              BehandlingMerknadRepository behandlingMerknadRepository,
                              FagsakMerknadRepository fagsakMerknadRepository,
                              HistorikkinnslagRepository historikkinnslagRepository,
                              BehandlingProsessHendelseMapper behandlingProsessHendelseMapper,
                              ProsessTaskTjeneste prosessTaskTjeneste,
                              @KonfigVerdi(value = "KODEVERK_SOM_STRING_TOPICS", defaultVerdi = "false") boolean kodeverkSomStringTopics) {
        this.behandlingRepository = behandlingRepository;
        this.fagsakLåsRepository = fagsakLåsRepository;
        this.behandlingMerknadRepository = behandlingMerknadRepository;
        this.fagsakMerknadRepository = fagsakMerknadRepository;
        this.historikkinnslagRepository = historikkinnslagRepository;
        this.behandlingProsessHendelseMapper = behandlingProsessHendelseMapper;
        this.prosessTaskTjeneste = prosessTaskTjeneste;
        this.kodeverkSomStringTopics = kodeverkSomStringTopics;
    }

    public List<BehandlingMerknad> hentMerknader(UUID behandlingUuid) {
        Behandling behandling = behandlingRepository.hentBehandling(behandlingUuid);
        return behandlingMerknadRepository.hentBehandlingMerknader(behandling.getId());
    }

    public List<FagsakMerknad> hentFagsakMerknader(UUID behandlingUuid) {
        Behandling behandling = behandlingRepository.hentBehandling(behandlingUuid);
        return fagsakMerknadRepository.hentFagsakMerknader(behandling.getFagsakId());
    }

    public List<FagsakMerknad> hentFagsakMerknader(Long fagsakId) {
        return fagsakMerknadRepository.hentFagsakMerknader(fagsakId);
    }

    public void fjernMerknad(UUID behandlingUuid, MerknadType merknadType) {
        Behandling behandling = behandlingRepository.hentBehandling(behandlingUuid);
        fagsakLåsRepository.taLås(behandling.getFagsakId());
        boolean varAktiv = hentAlleMerknadTyper(behandling).contains(merknadType);
        if (merknadType.getPlassering() == MerknadPlassering.BEHANDLING) {
            behandlingMerknadRepository.deaktiver(behandling.getId(), merknadType);
        } else {
            fagsakMerknadRepository.deaktiver(behandling.getFagsakId(), merknadType);
        }
        if (varAktiv) {
            lagHistorikkinnslagFjernetMerknad(behandling, merknadType);
        }
        if (varAktiv || merknadType.getPlassering() == MerknadPlassering.BEHANDLING) {
            publiserForBerørteBehandlinger(behandling, merknadType);
        }
    }

    public void lagreMerknad(EndreMerknadRequest merknadEndret) {
        Behandling behandling = behandlingRepository.hentBehandling(merknadEndret.behandlingUuid());
        if (behandling.erSaksbehandlingAvsluttet()) {
            throw new IllegalStateException("Kan ikke sette merknad på behandling hvor saksbehandlingen er avsluttet");
        }

        fagsakLåsRepository.taLås(behandling.getFagsakId());
        Set<MerknadType> merknaderFør = hentAlleMerknadTyper(behandling);
        if (merknadEndret.merknadKode().getPlassering() == MerknadPlassering.BEHANDLING) {
            behandlingMerknadRepository.registrerMerknad(behandling.getId(), merknadEndret.merknadKode(), merknadEndret.fritekst(), true);
        } else {
            fagsakMerknadRepository.registrerMerknad(behandling.getFagsakId(), merknadEndret.merknadKode(), merknadEndret.fritekst(), true);
        }
        Set<MerknadType> merknaderEtter = hentAlleMerknadTyper(behandling);

        if (!merknaderFør.containsAll(merknaderEtter)) {
            lagHistorikkinnslag(behandling, merknadEndret);
        }
        // Sender ikke melding hvis bare forklaringsteksten er endret, siden den ikke sendes til LOS
        if (!merknaderEtter.equals(merknaderFør)) {
            publiserForBerørteBehandlinger(behandling, merknadEndret.merknadKode());
        }
    }

    private Set<MerknadType> hentAlleMerknadTyper(Behandling behandling) {
        Set<MerknadType> merknader = new HashSet<>();
        merknader.addAll(behandlingMerknadRepository.hentMerknadTyper(behandling.getId()));
        merknader.addAll(fagsakMerknadRepository.hentMerknadTyper(behandling.getFagsakId()));
        return merknader;
    }

    private void lagHistorikkinnslag(Behandling behandling, EndreMerknadRequest merknad) {
        var builder = historikkinnslagBuilder(behandling, merknad.merknadKode())
            .addLinje(new HistorikkinnslagLinjeBuilder().tekst("Merknad").bold(merknad.merknadKode().getNavn()).tekst("er lagt til."));
        if (merknad.fritekst() != null && !merknad.fritekst().isBlank()) {
            builder.addLinje("Begrunnelse: " + merknad.fritekst());
        }
        historikkinnslagRepository.lagre(builder.build());
    }

    private void lagHistorikkinnslagFjernetMerknad(Behandling behandling, MerknadType merknadType) {
        var historikkinnslag = historikkinnslagBuilder(behandling, merknadType)
            .addLinje(new HistorikkinnslagLinjeBuilder().tekst("Merknad").bold(merknadType.getNavn()).tekst("er fjernet."))
            .build();
        historikkinnslagRepository.lagre(historikkinnslag);
    }

    private static Historikkinnslag.Builder historikkinnslagBuilder(Behandling behandling, MerknadType merknadType) {
        return new Historikkinnslag.Builder()
            .medAktør(HistorikkAktør.SAKSBEHANDLER)
            .medBehandlingId(behandling.getId())
            .medFagsakId(behandling.getFagsakId())
            .medTittel(switch (merknadType.getPlassering()) {
                case BEHANDLING -> "Behandlingsmerknad";
                case FAGSAK -> "Fagsaksmerknad";
            });
    }

    private void publiserEndretMerknad(Behandling behandling) {
        BehandlingProsessHendelse event = behandlingProsessHendelseMapper.getProduksjonstyringEventDto(ENDRET_BEHANDLINGMERKNAD, behandling);
        Long behandlingId = behandling.getId();
        ProsessTaskData taskData = ProsessTaskData.forProsessTask(PubliserEventTaskImpl.class);
        taskData.setCallIdFraEksisterende();
        taskData.setPrioritet(50);
        taskData.setPayload(dtoTilJson(event));
        taskData.setProperty(PubliserEventTask.PROPERTY_KEY, behandlingId.toString());
        taskData.setGruppe(LosTaskSekvensGenerator.gruppeForBehandling(behandlingId));
        taskData.setSekvens(LosTaskSekvensGenerator.nesteSekvens());
        prosessTaskTjeneste.lagre(taskData);
    }

    private void publiserForBerørteBehandlinger(Behandling behandling, MerknadType merknadType) {
        if (merknadType.getPlassering() == MerknadPlassering.FAGSAK) {
            behandlingRepository.hentÅpneBehandlingerForFagsakId(behandling.getFagsakId())
                .forEach(this::publiserEndretMerknad);
        } else {
            publiserEndretMerknad(behandling);
        }
    }

    private String dtoTilJson(BehandlingProsessHendelse dto) {
        try {
            return kodeverkSomStringTopics
                ? JsonObjectMapperKodeverdiSomStringSerializer.getJson(dto)
                : JsonObjectMapper.getJson(dto);
        } catch (IOException e) {
            throw new UncheckedIOException("Konvertering til json feilet", e);
        }
    }
}
