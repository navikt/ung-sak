package no.nav.ung.sak.behandlingslager.fagsak.merknad;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.k9.felles.testutilities.cdi.CdiAwareExtension;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.produksjonsstyring.MerknadType;
import no.nav.ung.sak.behandlingslager.behandling.BasicBehandlingBuilder;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.db.util.JpaExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(CdiAwareExtension.class)
@ExtendWith(JpaExtension.class)
class FagsakMerknadRepositoryTest {

    @Inject
    private EntityManager entityManager;
    @Inject
    private FagsakMerknadRepository fagsakMerknadRepository;

    private Fagsak fagsak;

    @BeforeEach
    void setup() {
        fagsak = new BasicBehandlingBuilder(entityManager).opprettFagsak(FagsakYtelseType.UNGDOMSYTELSE);
    }

    @Test
    void skal_lagre_erstatte_og_deaktivere_merknad_på_fagsak() {
        assertThat(fagsakMerknadRepository.harBrukerSattEllerFjernetMerknad(fagsak.getId(), MerknadType.UTENLANDSSAK)).isFalse();

        fagsakMerknadRepository.registrerMerknad(fagsak.getId(), MerknadType.UTENLANDSSAK, "første", true);
        fagsakMerknadRepository.registrerMerknad(fagsak.getId(), MerknadType.UTENLANDSSAK, "andre", true);

        assertThat(fagsakMerknadRepository.hentFagsakMerknader(fagsak.getId()))
            .containsExactly(new FagsakMerknad(MerknadType.UTENLANDSSAK, "andre", true));

        fagsakMerknadRepository.deaktiver(fagsak.getId(), MerknadType.UTENLANDSSAK);

        assertThat(fagsakMerknadRepository.hentMerknadTyper(fagsak.getId())).isEmpty();
        assertThat(fagsakMerknadRepository.harBrukerSattEllerFjernetMerknad(fagsak.getId(), MerknadType.UTENLANDSSAK)).isTrue();
    }

    @Test
    void skal_ikke_kunne_registrere_behandlingsmerknad_på_fagsak() {
        assertThatThrownBy(() -> fagsakMerknadRepository.registrerMerknad(fagsak.getId(), MerknadType.HASTESAK, "", true))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
