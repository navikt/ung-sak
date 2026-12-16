package no.nav.ung.sak.behandling.hendelse.produksjonsstyring;

import jakarta.enterprise.inject.Instance;
import no.nav.ung.kodeverk.behandling.BehandlingStegType;
import no.nav.ung.kodeverk.behandling.BehandlingType;
import no.nav.ung.kodeverk.hendelse.EventHendelse;
import no.nav.ung.kodeverk.produksjonsstyring.MerknadType;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.klage.KlageRepository;
import no.nav.ung.sak.behandlingslager.behandling.klage.KlageUtredningEntitet;
import no.nav.ung.sak.behandlingslager.behandling.merknad.BehandlingMerknadRepository;
import no.nav.ung.sak.behandlingslager.fagsak.merknad.FagsakMerknadRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingAnsvarligRepository;
import no.nav.ung.sak.domene.typer.tid.JsonObjectMapper;
import no.nav.ung.sak.søknadsfrist.VurderSøknadsfristTjeneste;
import no.nav.ung.sak.test.util.behandling.ungdomsprogramytelse.TestScenarioBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BehandlingProsessHendelseMapperTest {

    private static final LocalDateTime EVENT_TID = LocalDateTime.of(2026, 10, 30, 12, 0);

    @Mock
    private Instance<VurderSøknadsfristTjeneste<?>> søknadsfristTjenester;
    @Mock
    private BehandlingAnsvarligRepository behandlingAnsvarligRepository;
    @Mock
    private KlageRepository klageRepository;
    @Mock
    private BehandlingMerknadRepository behandlingMerknadRepository;
    @Mock
    private FagsakMerknadRepository fagsakMerknadRepository;

    private BehandlingProsessHendelseMapper mapper;
    private Behandling behandling;

    @BeforeEach
    void setUp() {
        when(søknadsfristTjenester.select(any(java.lang.annotation.Annotation[].class))).thenReturn(søknadsfristTjenester);
        mapper = new BehandlingProsessHendelseMapper(søknadsfristTjenester, behandlingAnsvarligRepository, klageRepository, behandlingMerknadRepository, fagsakMerknadRepository);
        behandling = spy(TestScenarioBuilder.builderMedSøknad().lagMocked());
    }

    @Test
    void inkludererPåklagdBehandlingstypeFraKlageutredningen() {
        when(behandling.getType()).thenReturn(BehandlingType.KLAGE);
        var klageutredning = new KlageUtredningEntitet();
        klageutredning.setpåklagdBehandlingType(BehandlingType.REVURDERING);
        when(klageRepository.finnKlageUtredning(behandling.getId())).thenReturn(Optional.of(klageutredning));

        var dto = mapper.getProduksjonstyringEventDto(EVENT_TID, EventHendelse.BEHANDLINGSKONTROLL_EVENT, behandling, null);

        var json = JsonObjectMapper.getMapper().valueToTree(dto);
        assertThat(json.path("påklagdBehandlingTypeKode").asText()).isEqualTo(BehandlingType.REVURDERING.getKode());
    }

    @Test
    void utelaterPåklagdBehandlingstypeNårDenIkkeErRegistrert() {
        when(behandling.getType()).thenReturn(BehandlingType.KLAGE);
        when(klageRepository.finnKlageUtredning(behandling.getId())).thenReturn(Optional.of(new KlageUtredningEntitet()));

        var dto = mapper.getProduksjonstyringEventDto(EVENT_TID, EventHendelse.BEHANDLINGSKONTROLL_EVENT, behandling, null);

        assertThat(JsonObjectMapper.getMapper().valueToTree(dto).has("påklagdBehandlingTypeKode")).isFalse();
    }

    @Test
    void utelaterPåklagdBehandlingstypeForAndreBehandlinger() {
        var dto = mapper.getProduksjonstyringEventDto(EVENT_TID, EventHendelse.BEHANDLINGSKONTROLL_EVENT, behandling, null);

        assertThat(JsonObjectMapper.getMapper().valueToTree(dto).has("påklagdBehandlingTypeKode")).isFalse();
        verifyNoInteractions(klageRepository);
    }

    @Test
    void brukerAktivtStegVedAvslutningAvNavKontor() {
        when(behandling.getAktivtBehandlingSteg()).thenReturn(BehandlingStegType.FATTE_VEDTAK);

        var dto = mapper.getProduksjonstyringEventDto(EVENT_TID, EventHendelse.AVSLUTTE_NAVKONTOR, behandling, null);

        assertThat(dto.getBehandlingSteg()).isEqualTo(BehandlingStegType.FATTE_VEDTAK.getKode());
    }

    @Test
    void brukerAktivtStegOgsåVedAnnenHendelse() {
        when(behandling.getAktivtBehandlingSteg()).thenReturn(BehandlingStegType.NAV_KONTOR_BESLUTTER_VILKÅR);

        var dto = mapper.getProduksjonstyringEventDto(EVENT_TID, EventHendelse.BEHANDLINGSKONTROLL_EVENT, behandling, null);

        assertThat(dto.getBehandlingSteg()).isEqualTo(BehandlingStegType.NAV_KONTOR_BESLUTTER_VILKÅR.getKode());
    }

    @Test
    void tillaterManglendeAktivtSteg() {
        when(behandling.getAktivtBehandlingSteg()).thenReturn(null);

        var dto = mapper.getProduksjonstyringEventDto(EVENT_TID, EventHendelse.BEHANDLINGSKONTROLL_EVENT, behandling, null);

        assertThat(dto.getBehandlingSteg()).isNull();
    }

    @Test
    void inkludererMerknaderFraBehandlingOgFagsakUtenFritekst() {
        when(behandlingMerknadRepository.hentMerknadTyper(behandling.getId())).thenReturn(Set.of(MerknadType.HASTESAK));
        when(fagsakMerknadRepository.hentMerknadTyper(behandling.getFagsak().getId())).thenReturn(Set.of(MerknadType.UTENLANDSSAK));

        var dto = mapper.getProduksjonstyringEventDto(EVENT_TID, EventHendelse.ENDRET_BEHANDLINGMERKNAD, behandling, null);

        assertThat(dto.getMerknader()).containsExactly(MerknadType.HASTESAK, MerknadType.UTENLANDSSAK);
        var json = JsonObjectMapper.getMapper().valueToTree(dto);
        assertThat(json.path("merknader").toString()).isEqualTo("[\"HASTESAK\",\"UTENLANDSSAK\"]");
    }

    @Test
    void senderTomListeNårDetIkkeFinnesMerknader() {
        var dto = mapper.getProduksjonstyringEventDto(EVENT_TID, EventHendelse.BEHANDLINGSKONTROLL_EVENT, behandling, null);

        assertThat(dto.getMerknader()).isEmpty();
    }
}
