package no.nav.ung.sak.web.app.tjenester.forvaltning;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import no.nav.k9.felles.sikkerhet.abac.BeskyttetRessurs;
import no.nav.k9.felles.sikkerhet.abac.BeskyttetRessursActionType;
import no.nav.k9.felles.sikkerhet.abac.BeskyttetRessursResourceType;
import no.nav.k9.felles.sikkerhet.abac.TilpassetAbacAttributt;
import no.nav.ung.sak.behandling.revurdering.inntektskontroll.FinnSakerForInntektkontroll;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakRepository;
import no.nav.ung.sak.typer.Saksnummer;
import no.nav.ung.sak.web.server.abac.AbacAttributtEmptySupplier;
import no.nav.ung.sak.web.server.abac.AbacAttributtSupplier;

import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

@Path("/inntektskontroll/forvaltning")
@ApplicationScoped
@Transactional
public class ForvaltningInntektskontrollRestTjeneste {

    private FagsakRepository fagsakRepository;
    private FinnSakerForInntektkontroll finnSakerForInntektskontroll;

    @Inject
    public ForvaltningInntektskontrollRestTjeneste(FagsakRepository fagsakRepository, FinnSakerForInntektkontroll finnSakerForInntektskontroll) {
        this.fagsakRepository = fagsakRepository;
        this.finnSakerForInntektskontroll = finnSakerForInntektskontroll;
    }

    public ForvaltningInntektskontrollRestTjeneste() {
        // For Rest-CDI
    }


    @POST
    @Path("finn-ingen-kontrollarsak")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    @Operation(description = "Finner årsak til at inntektskontroll ikke er kjørt for periode", summary = ("Finner årsak til at inntektskontrollen ikke ble kjørt for periode"), tags = "inntektskontroll")
    @BeskyttetRessurs(action = BeskyttetRessursActionType.READ, resource = BeskyttetRessursResourceType.DRIFT)
    public Response finnIngenKontrollårsak(@NotNull @FormParam("saksnummer") @Parameter(description = "saksnummer", required = true) @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class) Saksnummer saksnummer,
                                           @NotNull @QueryParam("måned") @Parameter(description = "måned", required = true) @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtEmptySupplier.class) MånedForRapportering måned) {
        Fagsak fagsak = fagsakRepository.hentSakGittSaksnummer(saksnummer.getSaksnummer()).orElseThrow(() -> new IllegalArgumentException("Fant ikke fagsak for saksnummer " + saksnummer.getVerdi()));
        LocalDate iDag = LocalDate.now();
        int år = iDag.getMonth().getValue() > måned.tilMonth().getValue() ? iDag.getYear() : iDag.getYear() - 1;
        LocalDate fom = LocalDate.of(år, måned.tilMonth().getValue(), 1);
        LocalDate tom = fom.with(TemporalAdjusters.lastDayOfMonth());

        return Response.ok(finnSakerForInntektskontroll.finnÅrsakerTilIngenKontroll(fom, tom, fagsak.getId())).build();
    }


}
