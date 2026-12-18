package no.nav.ung.sak.web.app.tjenester.los;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import no.nav.k9.felles.sikkerhet.abac.BeskyttetRessurs;
import no.nav.k9.felles.sikkerhet.abac.BeskyttetRessursResourceType;
import no.nav.k9.felles.sikkerhet.abac.TilpassetAbacAttributt;
import no.nav.ung.sak.behandlingslager.behandling.merknad.BehandlingMerknad;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakRepository;
import no.nav.ung.sak.behandlingslager.fagsak.merknad.FagsakMerknad;
import no.nav.ung.sak.kontrakt.behandling.BehandlingUuidDto;
import no.nav.ung.sak.kontrakt.behandling.SaksnummerDto;
import no.nav.ung.sak.web.app.tjenester.los.dto.EndreMerknadRequest;
import no.nav.ung.sak.web.app.tjenester.los.dto.MerknadResponse;
import no.nav.ung.sak.web.app.tjenester.los.dto.SlettMerknadRequest;
import no.nav.ung.sak.web.server.abac.AbacAttributtSupplier;

import java.util.List;

import static no.nav.k9.felles.sikkerhet.abac.BeskyttetRessursActionType.READ;
import static no.nav.ung.sak.web.app.tjenester.los.LosRestTjeneste.BASE_PATH;

@ApplicationScoped
@Path(BASE_PATH)
@Transactional
@Produces(MediaType.APPLICATION_JSON)
public class LosRestTjeneste {

    public static final String BASE_PATH = "/los";
    public static final String MERKNAD = "/merknad";
    public static final String MERKNAD_PATH = BASE_PATH + MERKNAD;

    private LosMerknadTjeneste losMerknadTjeneste;
    private FagsakRepository fagsakRepository;

    public LosRestTjeneste() {
        // For Rest-CDI
    }

    @Inject
    public LosRestTjeneste(LosMerknadTjeneste losMerknadTjeneste, FagsakRepository fagsakRepository) {
        this.losMerknadTjeneste = losMerknadTjeneste;
        this.fagsakRepository = fagsakRepository;
    }

    @GET
    @Path(MERKNAD + "/fagsak")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(description = "Henter merknader på fagsak", tags = "los")
    @BeskyttetRessurs(action = READ, resource = BeskyttetRessursResourceType.FAGSAK)
    @SuppressWarnings("findsecbugs:JAXRS_ENDPOINT")
    public MerknadResponse getFagsakMerknad(@NotNull @QueryParam(SaksnummerDto.NAME) @Parameter(description = SaksnummerDto.DESC) @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class) SaksnummerDto saksnummer) {
        var fagsak = fagsakRepository.hentSakGittSaksnummer(saksnummer.getVerdi())
            .orElseThrow(() -> new NotFoundException("Finner ikke fagsak"));
        List<FagsakMerknad> fagsakMerknader = losMerknadTjeneste.hentFagsakMerknader(fagsak.getId());
        return new MerknadResponse(List.of(), fagsakMerknader);
    }

    @GET
    @Path(MERKNAD)
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(description = "Henter merknader på behandling", tags = "los")
    @BeskyttetRessurs(action = READ, resource = BeskyttetRessursResourceType.FAGSAK)
    @SuppressWarnings("findsecbugs:JAXRS_ENDPOINT")
    public MerknadResponse getMerknad(@NotNull @QueryParam(BehandlingUuidDto.NAME) @Parameter(description = BehandlingUuidDto.DESC) @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class) BehandlingUuidDto behandlingUuid) {
        List<BehandlingMerknad> behandlingMerknader = losMerknadTjeneste.hentMerknader(behandlingUuid.getBehandlingUuid());
        List<FagsakMerknad> fagsakMerknader = losMerknadTjeneste.hentFagsakMerknader(behandlingUuid.getBehandlingUuid());
        return new MerknadResponse(behandlingMerknader, fagsakMerknader);
    }

    @POST
    @Path(MERKNAD)
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(description = "Lagrer merknad på behandling", tags = "los")
    @BeskyttetRessurs(action = READ, resource = BeskyttetRessursResourceType.FAGSAK) // Står som read så veileder har tilgang
    @SuppressWarnings("findsecbugs:JAXRS_ENDPOINT")
    public void postMerknad(@Parameter(description = BehandlingUuidDto.DESC) @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class) EndreMerknadRequest endreMerknad) {
        losMerknadTjeneste.lagreMerknad(endreMerknad);
    }

    @POST
    @Path(MERKNAD + "/slett")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(description = "Fjerner merknad på behandling", tags = "los")
    @BeskyttetRessurs(action = READ, resource = BeskyttetRessursResourceType.FAGSAK) // Står som read så veileder har tilgang
    @SuppressWarnings("findsecbugs:JAXRS_ENDPOINT")
    public void deleteMerknad(@Parameter(description = BehandlingUuidDto.DESC) @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class) SlettMerknadRequest slettMerknad) {
        losMerknadTjeneste.fjernMerknad(slettMerknad.behandlingUuid(), slettMerknad.merknadKode());
    }
}
