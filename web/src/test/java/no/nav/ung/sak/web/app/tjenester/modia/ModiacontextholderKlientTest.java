package no.nav.ung.sak.web.app.tjenester.modia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.fasterxml.jackson.databind.ObjectMapper;

import no.nav.k9.felles.integrasjon.rest.OidcRestClient;
import no.nav.ung.sak.typer.PersonIdent;

class ModiacontextholderKlientTest {

    private static final URI ENDEPUNKT = URI.create("https://modiacontextholder.intern.dev.nav.no/fnr-code/generate");

    private final OidcRestClient restClient = mock(OidcRestClient.class);
    private final ModiacontextholderKlient klient = new ModiacontextholderKlient(restClient, "https://modiacontextholder.intern.dev.nav.no");

    @Test
    void skal_sende_fnr_og_returnere_kode() {
        when(restClient.post(eq(ENDEPUNKT), any(), eq(ModiacontextholderKlient.FnrKodeResponse.class)))
            .thenReturn(new ModiacontextholderKlient.FnrKodeResponse("kode-123"));

        var kode = klient.lagFnrKode(new PersonIdent("17420373147"));

        assertThat(kode).isEqualTo("kode-123");
        var request = ArgumentCaptor.forClass(Object.class);
        verify(restClient).post(eq(ENDEPUNKT), request.capture(), eq(ModiacontextholderKlient.FnrKodeResponse.class));
        assertThat(request.getValue()).isEqualTo(new ModiacontextholderKlient.FnrKodeRequest("17420373147"));
    }

    @Test
    void skal_feile_når_kode_mangler() {
        when(restClient.post(eq(ENDEPUNKT), any(), eq(ModiacontextholderKlient.FnrKodeResponse.class)))
            .thenReturn(new ModiacontextholderKlient.FnrKodeResponse(" "));

        assertThatThrownBy(() -> klient.lagFnrKode(new PersonIdent("17420373147")))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void skal_feile_uten_kall_når_fnr_er_ugyldig() {
        assertThatThrownBy(() -> klient.lagFnrKode(new PersonIdent("12345678901")))
            .isInstanceOf(IllegalStateException.class);
        verify(restClient, never()).post(any(URI.class), any(), eq(ModiacontextholderKlient.FnrKodeResponse.class));
    }

    @Test
    void skal_ignorere_fnr_i_svaret() throws Exception {
        var respons = new ObjectMapper().readValue("{\"fnr\":\"17420373147\",\"code\":\"kode-123\"}", ModiacontextholderKlient.FnrKodeResponse.class);

        assertThat(respons.code()).isEqualTo("kode-123");
    }
}
