package no.nav.ung.sak.web.app.tjenester.los;

import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.ung.kodeverk.historikk.HistorikkAktør;
import no.nav.ung.kodeverk.hendelse.EventHendelse;
import no.nav.ung.kodeverk.produksjonsstyring.MerknadType;
import no.nav.ung.sak.behandling.hendelse.produksjonsstyring.BehandlingProsessHendelseMapper;
import no.nav.ung.sak.behandling.hendelse.produksjonsstyring.PubliserEventTask;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.historikk.Historikkinnslag;
import no.nav.ung.sak.behandlingslager.behandling.historikk.HistorikkinnslagRepository;
import no.nav.ung.sak.behandlingslager.behandling.merknad.BehandlingMerknadRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakLåsRepository;
import no.nav.ung.sak.behandlingslager.fagsak.merknad.FagsakMerknadRepository;
import no.nav.ung.sak.domene.typer.tid.JsonObjectMapper;
import no.nav.ung.sak.kontrakt.behandling.BehandlingProsessHendelse;
import no.nav.ung.sak.test.util.behandling.ungdomsprogramytelse.TestScenarioBuilder;
import no.nav.ung.sak.web.app.tjenester.los.dto.EndreMerknadRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class LosMerknadTjenesteTest {

    private final BehandlingRepository behandlingRepository = mock(BehandlingRepository.class);
    private final FagsakLåsRepository fagsakLåsRepository = mock(FagsakLåsRepository.class);
    private final BehandlingMerknadRepository behandlingMerknadRepository = mock(BehandlingMerknadRepository.class);
    private final FagsakMerknadRepository fagsakMerknadRepository = mock(FagsakMerknadRepository.class);
    private final HistorikkinnslagRepository historikkinnslagRepository = mock(HistorikkinnslagRepository.class);
    private final BehandlingProsessHendelseMapper mapper = mock(BehandlingProsessHendelseMapper.class);
    private final ProsessTaskTjeneste prosessTaskTjeneste = mock(ProsessTaskTjeneste.class);

    private final LosMerknadTjeneste tjeneste = new LosMerknadTjeneste(
        behandlingRepository, fagsakLåsRepository, behandlingMerknadRepository, fagsakMerknadRepository,
        historikkinnslagRepository, mapper, prosessTaskTjeneste, false);

    private Behandling behandling;

    @BeforeEach
    void setup() {
        behandling = spy(TestScenarioBuilder.builderMedSøknad().lagMocked());
        when(behandlingRepository.hentBehandling(behandling.getUuid())).thenReturn(behandling);
        var hendelse = BehandlingProsessHendelse.builder()
            .medEventHendelse(EventHendelse.ENDRET_BEHANDLINGMERKNAD)
            .medAksjonspunktTilstander(List.of())
            .medMerknader(List.of(MerknadType.HASTESAK))
            .build();
        when(mapper.getProduksjonstyringEventDto(any(EventHendelse.class), any(Behandling.class))).thenReturn(hendelse);
    }

    @Test
    void ny_merknad_gir_historikkinnslag_og_hendelse_til_los_uten_fritekst() throws Exception {
        when(behandlingMerknadRepository.hentMerknadTyper(behandling.getId())).thenReturn(Set.of(), Set.of(MerknadType.HASTESAK));

        tjeneste.lagreMerknad(new EndreMerknadRequest(behandling.getUuid(), MerknadType.HASTESAK, "Haster veldig"));

        var rekkefølge = inOrder(fagsakLåsRepository, behandlingMerknadRepository, fagsakMerknadRepository);
        rekkefølge.verify(fagsakLåsRepository).taLås(behandling.getFagsakId());
        rekkefølge.verify(behandlingMerknadRepository).hentMerknadTyper(behandling.getId());
        rekkefølge.verify(fagsakMerknadRepository).hentMerknadTyper(behandling.getFagsakId());
        rekkefølge.verify(behandlingMerknadRepository).registrerMerknad(behandling.getId(), MerknadType.HASTESAK, "Haster veldig", true);
        var innslag = historikkinnslag();
        assertThat(innslag.getBehandlingId()).isEqualTo(behandling.getId());
        assertThat(innslag.getFagsakId()).isEqualTo(behandling.getFagsakId());
        assertThat(innslag.getAktør()).isEqualTo(HistorikkAktør.SAKSBEHANDLER);
        assertThat(innslag.getTittel()).isEqualTo("Behandlingsmerknad");
        assertThat(innslag.getTekstLinjer()).containsExactly("Merknad __Hastesak__ er lagt til.", "Begrunnelse: Haster veldig.");

        var task = publisertTask();
        assertThat(task.getPropertyValue(PubliserEventTask.PROPERTY_KEY)).isEqualTo(behandling.getId().toString());
        assertThat(JsonObjectMapper.getMapper().readTree(task.getPayloadAsString()).path("merknader").toString()).isEqualTo("[\"HASTESAK\"]");
        assertThat(task.getPayloadAsString()).doesNotContain("Haster veldig");
    }

    @Test
    void endret_fritekst_uten_ny_type_gir_verken_historikk_eller_hendelse() {
        when(behandlingMerknadRepository.hentMerknadTyper(behandling.getId())).thenReturn(Set.of(MerknadType.HASTESAK));

        tjeneste.lagreMerknad(new EndreMerknadRequest(behandling.getUuid(), MerknadType.HASTESAK, "Ny tekst"));

        verify(behandlingMerknadRepository).registrerMerknad(behandling.getId(), MerknadType.HASTESAK, "Ny tekst", true);
        verifyNoInteractions(historikkinnslagRepository, prosessTaskTjeneste);
    }

    @Test
    void fagsakmerknad_lagres_på_fagsak_med_egen_tittel() {
        when(fagsakMerknadRepository.hentMerknadTyper(behandling.getFagsakId())).thenReturn(Set.of(), Set.of(MerknadType.UTENLANDSSAK));

        tjeneste.lagreMerknad(new EndreMerknadRequest(behandling.getUuid(), MerknadType.UTENLANDSSAK, ""));

        verify(fagsakMerknadRepository).registrerMerknad(behandling.getFagsakId(), MerknadType.UTENLANDSSAK, "", true);
        var innslag = historikkinnslag();
        assertThat(innslag.getTittel()).isEqualTo("Fagsaksmerknad");
        assertThat(innslag.getTekstLinjer()).containsExactly("Merknad __Utenlandssak__ er lagt til.");
        publisertTask();
    }

    @Test
    void fjerning_gir_historikkinnslag_og_hendelse() {
        when(behandlingMerknadRepository.hentMerknadTyper(behandling.getId())).thenReturn(Set.of(MerknadType.HASTESAK));

        tjeneste.fjernMerknad(behandling.getUuid(), MerknadType.HASTESAK);

        var rekkefølge = inOrder(fagsakLåsRepository, behandlingMerknadRepository, fagsakMerknadRepository);
        rekkefølge.verify(fagsakLåsRepository).taLås(behandling.getFagsakId());
        rekkefølge.verify(behandlingMerknadRepository).hentMerknadTyper(behandling.getId());
        rekkefølge.verify(fagsakMerknadRepository).hentMerknadTyper(behandling.getFagsakId());
        rekkefølge.verify(behandlingMerknadRepository).deaktiver(behandling.getId(), MerknadType.HASTESAK);
        assertThat(historikkinnslag().getTekstLinjer()).containsExactly("Merknad __Hastesak__ er fjernet.");
        publisertTask();
    }

    @Test
    void fjerning_av_ikke_eksisterende_merknad_gir_ikke_historikkinnslag() {
        tjeneste.fjernMerknad(behandling.getUuid(), MerknadType.HASTESAK);

        verify(historikkinnslagRepository, never()).lagre(any());
    }

    @Test
    void kan_ikke_sette_merknad_når_saksbehandlingen_er_avsluttet() {
        when(behandling.erSaksbehandlingAvsluttet()).thenReturn(true);

        assertThatThrownBy(() -> tjeneste.lagreMerknad(new EndreMerknadRequest(behandling.getUuid(), MerknadType.HASTESAK, "")))
            .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(fagsakLåsRepository, behandlingMerknadRepository, prosessTaskTjeneste);
    }

    private Historikkinnslag historikkinnslag() {
        var captor = ArgumentCaptor.forClass(Historikkinnslag.class);
        verify(historikkinnslagRepository).lagre(captor.capture());
        return captor.getValue();
    }

    private ProsessTaskData publisertTask() {
        var captor = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(prosessTaskTjeneste).lagre(captor.capture());
        return captor.getValue();
    }
}
