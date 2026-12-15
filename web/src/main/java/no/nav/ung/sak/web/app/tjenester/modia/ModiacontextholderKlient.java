package no.nav.ung.sak.web.app.tjenester.modia;

import java.net.URI;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.k9.felles.integrasjon.rest.OidcRestClient;
import no.nav.k9.felles.integrasjon.rest.ScopedRestIntegration;
import no.nav.k9.felles.konfigurasjon.konfig.KonfigVerdi;
import no.nav.ung.sak.typer.PersonIdent;

@ApplicationScoped
@ScopedRestIntegration(scopeKey = "modiacontextholder.scope", defaultScope = "api://prod-gcp.personoversikt.modiacontextholder/.default")
public class ModiacontextholderKlient {

    private OidcRestClient restClient;
    private URI fnrKodeEndpoint;

    ModiacontextholderKlient() {
        // CDI
    }

    @Inject
    public ModiacontextholderKlient(OidcRestClient restClient,
                                    @KonfigVerdi(value = "modiacontextholder.url", required = false, defaultVerdi = "http://modiacontextholder.personoversikt") String baseUrl) {
        this.restClient = restClient;
        this.fnrKodeEndpoint = URI.create(baseUrl).resolve("/fnr-code/generate");
    }

    /**
     * Lager en kortlevd kode som Modia bruker til å slå opp personen. Koden gir tilgang til fødselsnummeret, og skal ikke logges.
     */
    public String lagFnrKode(PersonIdent personIdent) {
        var fnr = personIdent.getIdent();
        if (fnr == null) {
            throw new IllegalStateException("Mangler gyldig fødselsnummer for å lage kode til modiacontextholder");
        }
        var respons = restClient.post(fnrKodeEndpoint, new FnrKodeRequest(fnr), FnrKodeResponse.class);
        if (respons == null || respons.code() == null || respons.code().isBlank()) {
            throw new IllegalStateException("Fikk ikke kode fra modiacontextholder");
        }
        return respons.code();
    }

    record FnrKodeRequest(@JsonProperty("fnr") String fnr) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record FnrKodeResponse(@JsonProperty("code") String code) {
    }
}
