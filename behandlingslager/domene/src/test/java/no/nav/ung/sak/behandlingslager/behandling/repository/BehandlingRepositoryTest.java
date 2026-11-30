package no.nav.ung.sak.behandlingslager.behandling.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import no.nav.k9.felles.testutilities.cdi.CdiAwareExtension;
import no.nav.ung.kodeverk.behandling.BehandlingResultatType;
import no.nav.ung.kodeverk.behandling.BehandlingStatus;
import no.nav.ung.kodeverk.behandling.BehandlingType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.sak.behandlingslager.behandling.BasicBehandlingBuilder;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.db.util.JpaExtension;
import no.nav.ung.sak.typer.AktørId;

@ExtendWith(CdiAwareExtension.class)
@ExtendWith(JpaExtension.class)
public class BehandlingRepositoryTest {

    @Inject
    private EntityManager entityManager;

    @Inject
    private BehandlingRepository sutRepo;

    @Inject
    private BehandlingRepository behandlingRepository;

    private BasicBehandlingBuilder behandlingBuilder;

    @BeforeEach
    public void setup() {
        behandlingBuilder = new BasicBehandlingBuilder(entityManager);
    }

    @Test
    public void test_hentAbsoluttAlleBehandlingerForSaksnummer() throws Exception {
        // Arrange
        var fagsak = behandlingBuilder.opprettFagsak(FagsakYtelseType.OMSORGSPENGER);

        var behandling = behandlingBuilder.opprettOgLagreFørstegangssøknad(fagsak, BehandlingStatus.AVSLUTTET);
        behandlingRepository.lagre(behandling);

        var saksnummer = behandling.getFagsak().getSaksnummer();
        assertThat(saksnummer).isNotNull();

        var behandling2 = behandlingBuilder.opprettNyBehandling(fagsak, BehandlingType.REVURDERING, BehandlingStatus.UTREDES);
        behandlingRepository.lagre(behandling2);

        entityManager.flush();
        entityManager.clear();

        // Act
        var behandlinger = sutRepo.hentAbsoluttAlleBehandlingerForSaksnummer(saksnummer);

        // Assert
        assertThat(behandlinger).hasSize(2).map(Behandling::getId).containsOnly(behandling.getId(), behandling2.getId());

        int idx = 0;
        for (var b : behandlinger) {
            assertThat(b.getFagsak()).as("Behandling " + b.getId() + ", idx=" + idx).isNotNull().extracting(Fagsak::getSaksnummer).isEqualTo(saksnummer);
            idx++;
        }

    }

    @Test
    public void test_hentAbsoluttAlleBehandlingerForFagsak() throws Exception {
        // Arrange
        var behandling = behandlingBuilder.opprettOgLagreFørstegangssøknad(FagsakYtelseType.OMSORGSPENGER, BehandlingStatus.UTREDES);
        behandlingRepository.lagre(behandling);

        var fagsak = behandling.getFagsak();
        var saksnummer = fagsak.getSaksnummer();
        assertThat(fagsak.getId()).isNotNull();
        assertThat(saksnummer).isNotNull();

        entityManager.flush();
        entityManager.clear();

        // Act
        var behandlinger = sutRepo.hentAbsoluttAlleBehandlingerForFagsak(fagsak.getId());

        // Assert
        assertThat(behandlinger).hasSize(1).map(Behandling::getId).containsOnly(behandling.getId());
        var beh1 = behandlinger.get(0);
        assertThat(beh1.getFagsak()).isNotNull();
        assertThat(beh1.getFagsak().getSaksnummer()).isEqualTo(saksnummer);

    }

    @Test
    public void fagsak_kan_ha_bare_én_åpen_kontrollbehandling() {
        var fagsak = behandlingBuilder.opprettFagsak(FagsakYtelseType.UNGDOMSYTELSE);
        behandlingBuilder.opprettNyBehandling(fagsak, BehandlingType.KONTROLL, BehandlingStatus.AVSLUTTET);
        behandlingBuilder.opprettNyBehandling(fagsak, BehandlingType.REVURDERING, BehandlingStatus.UTREDES);
        behandlingBuilder.opprettNyBehandling(fagsak, BehandlingType.KONTROLL, BehandlingStatus.IVERKSETTER_VEDTAK);

        assertThatThrownBy(() -> behandlingBuilder.opprettNyBehandling(fagsak, BehandlingType.KONTROLL, BehandlingStatus.UTREDES))
            .isInstanceOf(PersistenceException.class)
            .hasStackTraceContaining("uidx_behandling_aapen_kontroll_per_fagsak");
    }

    @Test
    public void ny_originalbehandling_må_være_avsluttet_ikke_henlagt_og_tilhøre_samme_fagsak() {
        var fagsak = behandlingBuilder.opprettFagsak(FagsakYtelseType.UNGDOMSYTELSE);
        var vedtatt = behandlingBuilder.opprettNyBehandling(fagsak, BehandlingType.REVURDERING, BehandlingStatus.AVSLUTTET);
        var henlagt = lagreBehandling(fagsak, BehandlingStatus.AVSLUTTET, BehandlingResultatType.HENLAGT_MASKINELT);
        var underIverksetting = behandlingBuilder.opprettNyBehandling(fagsak, BehandlingType.REVURDERING, BehandlingStatus.IVERKSETTER_VEDTAK);
        var annenFagsak = behandlingBuilder.opprettNyBehandling(behandlingBuilder.opprettFagsak(FagsakYtelseType.UNGDOMSYTELSE, AktørId.dummy()), BehandlingType.REVURDERING, BehandlingStatus.AVSLUTTET);
        var kontroll = behandlingBuilder.opprettNyBehandling(fagsak, BehandlingType.KONTROLL, BehandlingStatus.UTREDES);

        assertThatThrownBy(() -> kontroll.oppdaterOriginalBehandling(henlagt)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> kontroll.oppdaterOriginalBehandling(underIverksetting)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> kontroll.oppdaterOriginalBehandling(annenFagsak)).isInstanceOf(IllegalArgumentException.class);
        assertThat(kontroll.getOriginalBehandlingId()).isEmpty();

        kontroll.oppdaterOriginalBehandling(vedtatt);

        assertThat(kontroll.getOriginalBehandlingId()).contains(vedtatt.getId());
    }

    @Test
    public void originalbehandling_kan_ikke_oppdateres_når_behandlingen_fatter_vedtak() {
        var fagsak = behandlingBuilder.opprettFagsak(FagsakYtelseType.UNGDOMSYTELSE);
        var vedtatt = behandlingBuilder.opprettNyBehandling(fagsak, BehandlingType.REVURDERING, BehandlingStatus.AVSLUTTET);
        var kontroll = behandlingBuilder.opprettNyBehandling(fagsak, BehandlingType.KONTROLL, BehandlingStatus.FATTER_VEDTAK);

        assertThatThrownBy(() -> kontroll.oppdaterOriginalBehandling(vedtatt))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("UTREDES");
    }

    @Test
    public void kontrollbehandling_med_status_nav_kontor_beslutter_vilkår_kan_ikke_oppdatere_originalbehandling() {
        var fagsak = behandlingBuilder.opprettFagsak(FagsakYtelseType.AKTIVITETSPENGER);
        var vedtatt = behandlingBuilder.opprettNyBehandling(fagsak, BehandlingType.REVURDERING, BehandlingStatus.AVSLUTTET);
        var kontroll = behandlingBuilder.opprettNyBehandling(fagsak, BehandlingType.KONTROLL, BehandlingStatus.NAV_KONTOR_BESLUTTER_VILKÅR);

        assertThatThrownBy(() -> kontroll.oppdaterOriginalBehandling(vedtatt))
            .isInstanceOf(IllegalStateException.class);
        assertThat(kontroll.getOriginalBehandlingId()).isEmpty();
    }

    private Behandling lagreBehandling(Fagsak fagsak, BehandlingStatus status, BehandlingResultatType resultatType) {
        var behandling = Behandling.nyBehandlingFor(fagsak, BehandlingType.REVURDERING)
            .medBehandlingStatus(status)
            .medBehandlingResultatType(resultatType)
            .build();
        behandlingRepository.lagre(behandling);
        entityManager.flush();
        return behandling;
    }
}
