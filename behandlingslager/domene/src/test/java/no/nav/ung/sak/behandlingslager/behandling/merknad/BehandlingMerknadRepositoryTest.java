package no.nav.ung.sak.behandlingslager.behandling.merknad;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.k9.felles.testutilities.cdi.CdiAwareExtension;
import no.nav.ung.kodeverk.behandling.BehandlingStatus;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.produksjonsstyring.MerknadType;
import no.nav.ung.sak.behandlingslager.behandling.BasicBehandlingBuilder;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.db.util.JpaExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(CdiAwareExtension.class)
@ExtendWith(JpaExtension.class)
class BehandlingMerknadRepositoryTest {

    @Inject
    private EntityManager entityManager;
    @Inject
    private BehandlingMerknadRepository behandlingMerknadRepository;

    private Behandling behandling;
    private Behandling annenBehandling;

    @BeforeEach
    void setup() {
        var behandlingBuilder = new BasicBehandlingBuilder(entityManager);
        var fagsak = behandlingBuilder.opprettFagsak(FagsakYtelseType.UNGDOMSYTELSE);
        behandling = behandlingBuilder.opprettOgLagreFørstegangssøknad(fagsak, BehandlingStatus.UTREDES);
        var annenFagsak = behandlingBuilder.opprettFagsak(FagsakYtelseType.UNGDOMSYTELSE);
        annenBehandling = behandlingBuilder.opprettOgLagreFørstegangssøknad(annenFagsak, BehandlingStatus.UTREDES);
    }

    @Test
    void skal_kunne_lagre_og_hente_merknader_isolert_per_behandling() {
        assertThat(behandlingMerknadRepository.hentBehandlingMerknader(behandling.getId())).isEmpty();
        assertThat(behandlingMerknadRepository.hentBehandlingMerknader(annenBehandling.getId())).isEmpty();

        behandlingMerknadRepository.registrerMerknad(behandling.getId(), MerknadType.HASTESAK, "fritekst her", true);
        behandlingMerknadRepository.registrerMerknad(annenBehandling.getId(), MerknadType.HASTESAK, "annen fritekst", true);

        assertThat(behandlingMerknadRepository.hentBehandlingMerknader(behandling.getId()))
            .containsExactly(new BehandlingMerknad(MerknadType.HASTESAK, "fritekst her", true));
        assertThat(behandlingMerknadRepository.hentBehandlingMerknader(annenBehandling.getId()))
            .containsExactly(new BehandlingMerknad(MerknadType.HASTESAK, "annen fritekst", true));
        assertThat(behandlingMerknadRepository.hentMerknadTyper(behandling.getId())).isEqualTo(Set.of(MerknadType.HASTESAK));
        assertThat(behandlingMerknadRepository.hentMerknadTyper(annenBehandling.getId())).isEqualTo(Set.of(MerknadType.HASTESAK));
    }

    @Test
    void ny_registrering_av_samme_type_erstatter_aktiv_merknad() {
        behandlingMerknadRepository.registrerMerknad(behandling.getId(), MerknadType.HASTESAK, "første", true);
        behandlingMerknadRepository.registrerMerknad(behandling.getId(), MerknadType.HASTESAK, "andre", true);

        assertThat(behandlingMerknadRepository.hentBehandlingMerknader(behandling.getId()))
            .containsExactly(new BehandlingMerknad(MerknadType.HASTESAK, "andre", true));
    }

    @Test
    void deaktiver_påvirker_kun_angitt_behandling() {
        behandlingMerknadRepository.registrerMerknad(behandling.getId(), MerknadType.HASTESAK, "", true);
        behandlingMerknadRepository.registrerMerknad(annenBehandling.getId(), MerknadType.HASTESAK, "", true);

        behandlingMerknadRepository.deaktiver(behandling.getId(), MerknadType.HASTESAK);

        assertThat(behandlingMerknadRepository.hentMerknadTyper(behandling.getId())).isEmpty();
        assertThat(behandlingMerknadRepository.hentMerknadTyper(annenBehandling.getId())).containsExactly(MerknadType.HASTESAK);
    }

    @Test
    void skal_ikke_kunne_registrere_fagsakmerknad_på_behandling() {
        assertThatThrownBy(() -> behandlingMerknadRepository.registrerMerknad(behandling.getId(), MerknadType.UTENLANDSSAK, "", true))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
