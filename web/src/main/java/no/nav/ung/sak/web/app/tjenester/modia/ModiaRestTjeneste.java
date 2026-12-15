package no.nav.ung.sak.web.app.tjenester.modia;

import static no.nav.k9.felles.sikkerhet.abac.BeskyttetRessursActionType.READ;

import java.net.URISyntaxException;

import org.apache.http.client.utils.URIBuilder;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import no.nav.k9.felles.konfigurasjon.konfig.KonfigVerdi;
import no.nav.k9.felles.sikkerhet.abac.BeskyttetRessurs;
import no.nav.k9.felles.sikkerhet.abac.BeskyttetRessursResourceType;
import no.nav.k9.felles.sikkerhet.abac.TilpassetAbacAttributt;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakRepository;
import no.nav.ung.sak.domene.person.tps.TpsTjeneste;
import no.nav.ung.sak.kontrakt.behandling.SaksnummerDto;
import no.nav.ung.sak.web.server.abac.AbacAttributtSupplier;

@Path("/modia")
@ApplicationScoped
@Transactional
public class ModiaRestTjeneste {

    private FagsakRepository fagsakRepository;
    private TpsTjeneste tpsTjeneste;
    private ModiacontextholderKlient modiacontextholderKlient;
    private String modiaUrl;

    ModiaRestTjeneste() {
        // CDI
    }

    @Inject
    public ModiaRestTjeneste(FagsakRepository fagsakRepository,
                             TpsTjeneste tpsTjeneste,
                             ModiacontextholderKlient modiacontextholderKlient,
                             @KonfigVerdi(value = "modiapersonoversikt.url", required = false, defaultVerdi = "https://modiapersonoversikt.intern.nav.no") String modiaUrl) {
        this.fagsakRepository = fagsakRepository;
        this.tpsTjeneste = tpsTjeneste;
        this.modiacontextholderKlient = modiacontextholderKlient;
        this.modiaUrl = modiaUrl;
    }

    @POST
    @Path("/lenke")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(description = "Lager lenke til Modia for søker i saken. Lenken har en kortlevd kode i stedet for fødselsnummer.", tags = "modia")
    @BeskyttetRessurs(action = READ, resource = BeskyttetRessursResourceType.FAGSAK)
    @SuppressWarnings("findsecbugs:JAXRS_ENDPOINT")
    public ModiaLenkeDto lagModiaLenke(@NotNull @Parameter(description = "Saksnummer") @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class) SaksnummerDto saksnummerDto) {
        var fagsak = fagsakRepository.hentSakGittSaksnummer(saksnummerDto.getVerdi())
            .orElseThrow(() -> new IllegalArgumentException("Fant ikke sak"));
        var personIdent = tpsTjeneste.hentFnrForAktør(fagsak.getAktørId());
        var kode = modiacontextholderKlient.lagFnrKode(personIdent);
        return new ModiaLenkeDto(lagUrl(kode));
    }

    private String lagUrl(String kode) {
        try {
            return new URIBuilder(modiaUrl).setPath("/").addParameter("sokFnrCode", kode).build().toString();
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Ugyldig konfigurasjon for modiapersonoversikt.url", e);
        }
    }
}
