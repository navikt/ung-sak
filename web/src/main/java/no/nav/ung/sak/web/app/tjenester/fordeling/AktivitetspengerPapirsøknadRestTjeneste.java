package no.nav.ung.sak.web.app.tjenester.fordeling;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import no.nav.k9.felles.sikkerhet.abac.BeskyttetRessurs;
import no.nav.k9.felles.sikkerhet.abac.BeskyttetRessursActionType;
import no.nav.k9.felles.sikkerhet.abac.BeskyttetRessursResourceType;
import no.nav.k9.felles.sikkerhet.abac.TilpassetAbacAttributt;
import no.nav.ung.sak.kontrakt.FeilDto;
import no.nav.ung.sak.kontrakt.FeilType;
import no.nav.ung.sak.kontrakt.behandling.SaksnummerDto;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.JournalførPapirsøknadRequest;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.HentPapirinnsendingRequest;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirsøknadResponse;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.SendInnPapirsøknadRequest;
import no.nav.ung.sak.web.server.abac.AbacAttributtEmptySupplier;
import no.nav.ung.sak.web.server.abac.AbacAttributtSupplier;
import no.nav.ung.ytelse.aktivitetspenger.papirsøknad.AktivitetspengerPapirsøknadTjeneste;
import no.nav.ung.ytelse.aktivitetspenger.papirsøknad.PapirsøknadValideringsfeil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;
import java.util.function.Supplier;

@Path("/aktivitetspenger/papirsoknad")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@ApplicationScoped
@Transactional
public class AktivitetspengerPapirsøknadRestTjeneste {

    private static final Logger LOG = LoggerFactory.getLogger(AktivitetspengerPapirsøknadRestTjeneste.class);
    private AktivitetspengerPapirsøknadTjeneste tjeneste;

    public AktivitetspengerPapirsøknadRestTjeneste() {
    }

    @Inject
    public AktivitetspengerPapirsøknadRestTjeneste(AktivitetspengerPapirsøknadTjeneste tjeneste) {
        this.tjeneste = tjeneste;
    }

    @POST
    @Path("/oppgave")
    @Operation(summary = "Hent papirinnsending før eller etter sakstilknytning",
        tags = "aktivitetspenger-papirsøknad",
        responses = @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = PapirsøknadResponse.class))))
    @BeskyttetRessurs(action = BeskyttetRessursActionType.READ, resource = BeskyttetRessursResourceType.FAGSAK)
    public Response hentOppgave(@NotNull @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class)
                                 HentPapirinnsendingRequest request) {
        return håndter(() -> Response.ok(tjeneste.hentOppgave(request)).build());
    }

    @POST
    @Path("/journalfor")
    @Operation(summary = "Finn eller opprett aktivitetspengesak og journalfør papiroriginalen",
        tags = "aktivitetspenger-papirsøknad",
        responses = @ApiResponse(responseCode = "202", content = @Content(schema = @Schema(implementation = PapirsøknadResponse.class))))
    @BeskyttetRessurs(action = BeskyttetRessursActionType.CREATE, resource = BeskyttetRessursResourceType.FAGSAK)
    public Response journalfør(@NotNull @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class)
                               JournalførPapirsøknadRequest request) {
        return håndter(() -> Response.accepted(tjeneste.journalfør(request)).build());
    }

    @POST
    @Path("/send-inn")
    @Operation(summary = "Lagre papirsøknadens opplysninger og start arkivering og innsending",
        tags = "aktivitetspenger-papirsøknad",
        responses = @ApiResponse(responseCode = "202", content = @Content(schema = @Schema(implementation = PapirsøknadResponse.class))))
    @BeskyttetRessurs(action = BeskyttetRessursActionType.CREATE, resource = BeskyttetRessursResourceType.FAGSAK)
    public Response sendInn(@NotNull @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class)
                            SendInnPapirsøknadRequest request) {
        return håndter(() -> Response.accepted(tjeneste.sendInn(request)).build());
    }

    @GET
    @Path("/registrering")
    @Operation(summary = "Hent opprinnelige innsendte opplysninger og status for en papirsøknad",
        tags = "aktivitetspenger-papirsøknad",
        responses = @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = PapirsøknadResponse.class))))
    @BeskyttetRessurs(action = BeskyttetRessursActionType.READ, resource = BeskyttetRessursResourceType.FAGSAK)
    public Response hent(@NotNull @Valid @QueryParam("saksnummer")
                         @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class) SaksnummerDto saksnummer,
                         @NotNull @QueryParam("registreringId")
                         @TilpassetAbacAttributt(supplierClass = AbacAttributtEmptySupplier.class) UUID registreringId) {
        return håndter(() -> Response.ok(tjeneste.hent(saksnummer.getVerdi(), registreringId)).build());
    }

    @GET
    @Path("/registreringer")
    @Operation(summary = "Hent papirsøknadsregistreringer på aktivitetspengesaken", tags = "aktivitetspenger-papirsøknad",
        responses = @ApiResponse(responseCode = "200",
            content = @Content(array = @ArraySchema(schema = @Schema(implementation = PapirsøknadResponse.class)))))
    @BeskyttetRessurs(action = BeskyttetRessursActionType.READ, resource = BeskyttetRessursResourceType.FAGSAK)
    public Response hentForSak(@NotNull @Valid @QueryParam("saksnummer")
                              @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class) SaksnummerDto saksnummer) {
        return håndter(() -> Response.ok(tjeneste.hentForSak(saksnummer.getVerdi())).build());
    }

    private static Response håndter(Supplier<Response> handling) {
        try {
            return handling.get();
        } catch (PapirsøknadValideringsfeil e) {
            LOG.warn("Avvist registrering av papirsøknad: {}", e.getMessage());
            return Response.status(e.erKonflikt() ? Response.Status.CONFLICT : Response.Status.BAD_REQUEST)
                .entity(new FeilDto(FeilType.VALIDERINGS_FEIL, e.getMessage())).build();
        }
    }
}
