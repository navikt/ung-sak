package no.nav.ung.sak.web.app.tjenester.behandling;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingAnsvarligRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import no.nav.k9.felles.testutilities.cdi.CdiAwareExtension;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepositoryProvider;
import no.nav.ung.sak.behandlingslager.behandling.søknad.SøknadRepository;
import no.nav.ung.sak.behandlingslager.behandling.vedtak.BehandlingVedtakRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårResultatRepository;
import no.nav.ung.sak.behandlingslager.perioder.UngdomsprogramPeriodeRepository;
import no.nav.ung.sak.db.util.JpaExtension;
import no.nav.ung.sak.domene.registerinnhenting.InformasjonselementerUtleder;
import no.nav.ung.sak.etterlysning.VilkårsavklaringPåVentTjeneste;
import no.nav.ung.sak.kontrakt.ResourceLink;
import no.nav.ung.sak.produksjonsstyring.totrinn.TotrinnTjeneste;
import no.nav.ung.sak.test.util.behandling.ungdomsprogramytelse.TestScenarioBuilder;
import no.nav.ung.sak.økonomi.tilbakekreving.modell.TilbakekrevingRepository;

@ExtendWith(CdiAwareExtension.class)
@ExtendWith(JpaExtension.class)
public class BehandlingDtoTjenesteImplTest {

    @Inject
    private BehandlingRepositoryProvider repositoryProvider;

    @Inject
    private BehandlingRepository behandlingRepository;
    @Inject
    private BehandlingAnsvarligRepository behandlingAnsvarligRepository;

    @Inject
    private SøknadRepository søknadRepository;

    @Inject
    private BehandlingVedtakRepository behandlingVedtakRepository;

    @Inject
    private TilbakekrevingRepository tilbakekrevingRepository;

    @Inject
    private VilkårResultatRepository vilkårResultatRepository;

    @Inject
    private TotrinnTjeneste totrinnTjeneste;

    @Inject
    private UngdomsprogramPeriodeRepository ungdomsprogramPeriodeRepository;

    @Inject
    private VilkårsavklaringPåVentTjeneste vilkårsavklaringPåVentTjeneste;

    @Inject
    private BehandlingsoppretterTjeneste behandlingsoppretterTjeneste;

    @Inject
    @Any
    private Instance<InformasjonselementerUtleder> informasjonselementer;

    private BehandlingDtoTjeneste tjeneste;

    private Collection<ResourceLink> existingRoutes;

    @BeforeEach
    public void setUp() {
        existingRoutes = RestUtils.getRoutes();
        tjeneste = new BehandlingDtoTjeneste(behandlingRepository, behandlingAnsvarligRepository, behandlingVedtakRepository, søknadRepository, tilbakekrevingRepository, vilkårResultatRepository,
            totrinnTjeneste, ungdomsprogramPeriodeRepository, vilkårsavklaringPåVentTjeneste, behandlingsoppretterTjeneste, false, informasjonselementer);
    }

    @Test
    public void alle_paths_skal_eksistere() {
        Set<Behandling> behandlinger = new HashSet<>();
        behandlinger.add(lagBehandling());
        for (Behandling behandling : behandlinger) {
            List<ResourceLink> links = tjeneste.lagUtvidetBehandlingDto(behandling, null).getLinks();
            for (ResourceLink dtoLink : links) {
                assertThat(routeExists(dtoLink)).withFailMessage("Route rel= " + dtoLink.getRel() + " - " + dtoLink.toString() + " does not exist.").isTrue();
            }
            List<ResourceLink> revurderingLinks = tjeneste.lagUtvidetBehandlingDtoForRevurderingensOriginalBehandling(behandling).getLinks();
            for (ResourceLink dtoLink : revurderingLinks) {
                assertThat(routeExists(dtoLink)).withFailMessage("Route rel= " + dtoLink.getRel() + " - " + dtoLink.toString() + " does not exist.").isTrue();
            }
        }
    }

    private Boolean routeExists(ResourceLink dtoLink) {
        var linkEksists = false;
        if (dtoLink.getErEksternAdresse()) {
            return true;
        }
        for (ResourceLink routeLink : existingRoutes) {
            if (dtoLink.getHref().getPath().equals(routeLink.getHref().getPath()) && dtoLink.getType().equals(routeLink.getType())) {
                linkEksists = true;
                break;
            }
        }
        return linkEksists;
    }

    private Behandling lagBehandling() {
        return TestScenarioBuilder.builderMedSøknad()
            .lagre(repositoryProvider);
    }

}
