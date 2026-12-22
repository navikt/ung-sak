package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import no.nav.ung.sak.formidling.pdfgen.PdfGenKlient;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class AktivitetspengerPapirsøknadPdfTest {

    @Test
    void skal_vise_alle_opplysningene_i_søknaden() {
        var data = new AktivitetspengerPapirsøknadPdfDto("Test Testesen", "14430175875", LocalDate.of(2026, 12, 1),
            true, true, false, LocalDate.of(2026, 12, 17));

        String html = new PdfGenKlient()
            .lagDokument(AktivitetspengerPapirsøknadTjeneste.PDF_MAL, AktivitetspengerPapirsøknadTjeneste.PDF_MAL_MAPPE, data, true)
            .html();

        assertThat(html)
            .contains("Punsjet søknad om aktivitetspenger")
            .contains("Søker: Test Testesen")
            .contains("Fødselsnummer: 14430175875")
            .contains("Bor du i Trondheim kommune? Ja")
            .contains("Har du bodd sammenhengende i Norge de siste 5 årene? Ja")
            .contains("Har du jobbet utenfor Norge de siste 5 årene? Nei");
    }
}
