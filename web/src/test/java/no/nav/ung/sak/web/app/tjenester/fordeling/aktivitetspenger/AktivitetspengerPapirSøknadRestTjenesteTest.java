package no.nav.ung.sak.web.app.tjenester.fordeling.aktivitetspenger;

import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.ytelse.aktivitetspenger.papirsøknad.AktivitetspengerPapirsøknadTjeneste;
import no.nav.ung.ytelse.aktivitetspenger.papirsøknad.PapirsøknadAvvistException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class AktivitetspengerPapirSøknadRestTjenesteTest {

    private static final String FNR = "14430175875";
    private static final JournalpostId ORIGINAL = new JournalpostId("999");
    private static final LocalDate SØKNADSDATO = LocalDate.of(2026, 12, 1);

    private final AktivitetspengerPapirsøknadTjeneste papirsøknadTjeneste = mock(AktivitetspengerPapirsøknadTjeneste.class);
    private final AktivitetspengerPapirSøknadRestTjeneste avslått = new AktivitetspengerPapirSøknadRestTjeneste(papirsøknadTjeneste, false);

    @Test
    void journalføring_er_ikke_tilgjengelig_når_toggelen_er_av() {
        assertThatThrownBy(() -> avslått.journalførOriginal(new JournalførAktivitetspengerPapirsøknadDto(FNR, ORIGINAL, SØKNADSDATO)))
            .isInstanceOfSatisfying(PapirsøknadAvvistException.class, e -> assertThat(e.getÅrsak()).isEqualTo(PapirsøknadAvvistException.Årsak.IKKE_TILGJENGELIG));
        verifyNoInteractions(papirsøknadTjeneste);
    }

    @Test
    void registrering_er_ikke_tilgjengelig_når_toggelen_er_av() {
        var dto = new RegistrerAktivitetspengerPapirsøknadDto(FNR, SØKNADSDATO, ORIGINAL, "ABC-123");

        assertThatThrownBy(() -> avslått.registrerSøknad(true, true, false, dto))
            .isInstanceOfSatisfying(PapirsøknadAvvistException.class, e -> assertThat(e.getÅrsak()).isEqualTo(PapirsøknadAvvistException.Årsak.IKKE_TILGJENGELIG));
        verifyNoInteractions(papirsøknadTjeneste);
    }
}
