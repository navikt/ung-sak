package no.nav.ung.sak.web.app.tjenester.fordeling;

import no.nav.k9.felles.sikkerhet.abac.StandardAbacAttributtType;
import no.nav.ung.sak.kontrakt.FeilDto;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.JournalførPapirsøknadRequest;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.HentPapirinnsendingRequest;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.SendInnPapirsøknadRequest;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.Saksnummer;
import no.nav.ung.sak.web.server.abac.AbacAttributtSupplier;
import no.nav.ung.ytelse.aktivitetspenger.papirsøknad.AktivitetspengerPapirsøknadTjeneste;
import no.nav.ung.ytelse.aktivitetspenger.papirsøknad.PapirsøknadValideringsfeil;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AktivitetspengerPapirsøknadRestTjenesteTest {

    private final AktivitetspengerPapirsøknadTjeneste tjeneste = mock(AktivitetspengerPapirsøknadTjeneste.class);
    private final AktivitetspengerPapirsøknadRestTjeneste rest = new AktivitetspengerPapirsøknadRestTjeneste(tjeneste);

    @Test
    void skal_kreve_persontilgang_ved_oppslag_av_oppgave_uten_sak() {
        var request = new HentPapirinnsendingRequest(
            UUID.fromString("00000000-0000-0000-0000-000000000001"), "14430175875");
        var attributter = new AbacAttributtSupplier().apply(request);

        assertThat(attributter.<String>getVerdier(StandardAbacAttributtType.FNR)).containsExactly("14430175875");
        try (var response = rest.hentOppgave(request)) {
            assertThat(response.getStatus()).isEqualTo(200);
            verify(tjeneste).hentOppgave(request);
        }
    }

    @Test
    void skal_gi_typed_saksnummer_til_tilgangskontroll_ved_innsending() {
        var request = new SendInnPapirsøknadRequest("12345", UUID.fromString("00000000-0000-0000-0000-000000000001"), null);

        var attributter = new AbacAttributtSupplier().apply(request);

        assertThat(attributter.<Saksnummer>getVerdier(StandardAbacAttributtType.SAKSNUMMER))
            .containsExactly(new Saksnummer("12345"));
    }

    @Test
    void skal_returnere_202_og_ikke_love_ferdig_innsending() {
        var request = new JournalførPapirsøknadRequest("14430175875", new JournalpostId("123456"), LocalDate.of(2026, 5, 1));

        try (var response = rest.journalfør(request)) {
            assertThat(response.getStatus()).isEqualTo(202);
            verify(tjeneste).journalfør(request);
        }
    }

    @Test
    void skal_returnere_409_ved_forsøk_på_endring_av_innsendt_søknad() {
        var request = new SendInnPapirsøknadRequest("12345", UUID.fromString("00000000-0000-0000-0000-000000000001"), null);
        when(tjeneste.sendInn(request)).thenThrow(new PapirsøknadValideringsfeil("Opplysningene kan ikke endres", true));

        try (var response = rest.sendInn(request)) {
            assertThat(response.getStatus()).isEqualTo(409);
            assertThat(((FeilDto) response.getEntity()).getFeilmelding()).isEqualTo("Opplysningene kan ikke endres");
        }
    }

    @Test
    void skal_returnere_400_med_forklarlig_feil_ved_ugyldig_original() {
        var request = new JournalførPapirsøknadRequest("14430175875", new JournalpostId("123456"), LocalDate.of(2026, 5, 1));
        when(tjeneste.journalfør(request)).thenThrow(new PapirsøknadValideringsfeil("Originaljournalposten mangler mottaksdato", false));

        try (var response = rest.journalfør(request)) {
            assertThat(response.getStatus()).isEqualTo(400);
            assertThat(((FeilDto) response.getEntity()).getFeilmelding()).contains("mottaksdato");
        }
    }
}
