package no.nav.ung.sak.web.app.tjenester.fordeling.aktivitetspenger;

import no.nav.k9.felles.integrasjon.rest.DefaultJsonMapper;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.PersonIdent;
import no.nav.ung.sak.typer.Saksnummer;
import no.nav.ung.ytelse.aktivitetspenger.papirsøknad.AktivitetspengerPapirsøknadTjeneste;
import no.nav.ung.ytelse.aktivitetspenger.papirsøknad.PapirsøknadAvvistException;
import no.nav.ung.sak.web.app.exceptions.PapirsøknadAvvistExceptionMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AktivitetspengerPapirSøknadRestTjenesteTest {

    private static final String FNR = "14430175875";
    private static final JournalpostId ORIGINAL = new JournalpostId("999");
    private static final LocalDate SØKNADSDATO = LocalDate.of(2026, 12, 1);

    private final AktivitetspengerPapirsøknadTjeneste papirsøknadTjeneste = mock(AktivitetspengerPapirsøknadTjeneste.class);
    private final AktivitetspengerPapirSøknadRestTjeneste avslått = new AktivitetspengerPapirSøknadRestTjeneste(papirsøknadTjeneste, false);

    @Test
    void journalføring_returnerer_saksnummer_og_journalpostId_for_kall_2() throws Exception {
        var påslått = new AktivitetspengerPapirSøknadRestTjeneste(papirsøknadTjeneste, true);
        when(papirsøknadTjeneste.journalførOriginal(PersonIdent.fra(FNR), ORIGINAL, SØKNADSDATO))
            .thenReturn(new AktivitetspengerPapirsøknadTjeneste.JournalførtOriginal(new Saksnummer("AVP123"), new JournalpostId("1000")));

        var resultat = påslått.journalførOriginal(new JournalførAktivitetspengerPapirsøknadDto(FNR, ORIGINAL, SØKNADSDATO));

        assertThat(resultat.saksnummer()).isEqualTo("AVP123");
        assertThat(resultat.journalpostId()).isEqualTo("1000");
        var mapper = DefaultJsonMapper.getObjectMapper();
        assertThat(mapper.readTree(mapper.writeValueAsString(resultat)))
            .isEqualTo(mapper.readTree("{\"saksnummer\":\"AVP123\",\"journalpostId\":\"1000\"}"));
    }

    @Test
    void journalføring_er_ikke_tilgjengelig_når_toggelen_er_av() {
        assertThatThrownBy(() -> avslått.journalførOriginal(new JournalførAktivitetspengerPapirsøknadDto(FNR, ORIGINAL, SØKNADSDATO)))
            .isInstanceOfSatisfying(PapirsøknadAvvistException.class, e -> assertThat(e.getÅrsak()).isEqualTo(PapirsøknadAvvistException.Årsak.IKKE_TILGJENGELIG));
        verifyNoInteractions(papirsøknadTjeneste);
    }

    @Test
    void journalføringsfeil_returnerer_saksnummer_i_respons() {
        var exception = new PapirsøknadAvvistException(
            PapirsøknadAvvistException.Årsak.TEKNISK_FEIL,
            "Kunne ikke ferdigstille journalføringen",
            new Saksnummer("AVP123"));

        var response = new PapirsøknadAvvistExceptionMapper().toResponse(exception);

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getEntity()).isInstanceOfSatisfying(JournalførtPapirsøknadFeilDto.class, dto -> {
            assertThat(dto.saksnummer()).isEqualTo("AVP123");
            assertThat(dto.feilmelding()).isEqualTo("Kunne ikke ferdigstille journalføringen");
        });
    }

    @Test
    void registrering_er_ikke_tilgjengelig_når_toggelen_er_av() {
        var dto = new RegistrerAktivitetspengerPapirsøknadDto(FNR, SØKNADSDATO, ORIGINAL, "ABC-123");

        assertThatThrownBy(() -> avslått.registrerSøknad(true, true, false, dto))
            .isInstanceOfSatisfying(PapirsøknadAvvistException.class, e -> assertThat(e.getÅrsak()).isEqualTo(PapirsøknadAvvistException.Årsak.IKKE_TILGJENGELIG));
        verifyNoInteractions(papirsøknadTjeneste);
    }
}
