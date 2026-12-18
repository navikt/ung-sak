package no.nav.ung.sak.web.app.tjenester.fordeling.aktivitetspenger;

import no.nav.k9.felles.integrasjon.rest.DefaultJsonMapper;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.PersonIdent;
import no.nav.ung.sak.typer.Saksnummer;
import no.nav.ung.sak.formidling.dokarkiv.dto.OpprettJournalpostResponse;
import no.nav.ung.sak.web.app.exceptions.PapirsøknadAvvistExceptionMapper;
import no.nav.ung.ytelse.aktivitetspenger.papirsøknad.AktivitetspengerPapirsøknad;
import no.nav.ung.ytelse.aktivitetspenger.papirsøknad.AktivitetspengerPapirsøknadTjeneste;
import no.nav.ung.ytelse.aktivitetspenger.papirsøknad.PapirsøknadAvvistException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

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
    void registrering_er_ikke_tilgjengelig_når_toggelen_er_av() {
        var dto = new RegistrerAktivitetspengerPapirsøknadDto(FNR, SØKNADSDATO, ORIGINAL, "ABC-123", null);

        assertThatThrownBy(() -> avslått.registrerSøknad(true, true, false, dto))
            .isInstanceOfSatisfying(PapirsøknadAvvistException.class, e -> assertThat(e.getÅrsak()).isEqualTo(PapirsøknadAvvistException.Årsak.IKKE_TILGJENGELIG));
        verifyNoInteractions(papirsøknadTjeneste);
    }

    @Test
    void eksisterende_json_uten_gjenopptakelsesId_kan_fortsatt_leses() throws Exception {
        var mapper = DefaultJsonMapper.getObjectMapper();
        var json = mapper.createObjectNode()
            .put("deltakerIdent", FNR)
            .put("søknadsdato", "01.12.2026")
            .put("journalpostIdForPapirsøknad", ORIGINAL.getVerdi())
            .put("portenReferanse", "ABC-123");
        var dto = mapper.treeToValue(json, RegistrerAktivitetspengerPapirsøknadDto.class);
        assertThat(dto.strukturertJournalpostId()).isNull();
        assertThat(dto.søknadsdato()).isEqualTo(SØKNADSDATO);
    }

    @Test
    void gjenopptakelse_viderefører_id_og_beholder_suksessformatet() throws Exception {
        var påslått = new AktivitetspengerPapirSøknadRestTjeneste(papirsøknadTjeneste, true);
        var strukturert = new JournalpostId("1001");
        var søknad = new AktivitetspengerPapirsøknad(PersonIdent.fra(FNR), SØKNADSDATO, true, true, false, ORIGINAL, "ABC-123");
        when(papirsøknadTjeneste.registrerSøknad(søknad, strukturert)).thenReturn(new OpprettJournalpostResponse("1001", List.of(), true, null));

        var resultat = påslått.registrerSøknad(true, true, false,
            new RegistrerAktivitetspengerPapirsøknadDto(FNR, SØKNADSDATO, ORIGINAL, "ABC-123", strukturert));

        var mapper = DefaultJsonMapper.getObjectMapper();
        assertThat(mapper.readTree(mapper.writeValueAsString(resultat))).isEqualTo(mapper.readTree("{\"journalpostId\":\"1001\"}"));
    }

    @Test
    void mottaksfeil_gir_500_ikke_suksess() {
        try (var respons = new PapirsøknadAvvistExceptionMapper().toResponse(
            new PapirsøknadAvvistException(PapirsøknadAvvistException.Årsak.REGISTRERING_FEILET, "Gjenoppta med strukturertJournalpostId=1001"))) {
            assertThat(respons.getStatus()).isEqualTo(500);
        }
    }
}
