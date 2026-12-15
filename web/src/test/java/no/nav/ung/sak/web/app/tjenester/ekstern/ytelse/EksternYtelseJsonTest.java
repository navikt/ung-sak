package no.nav.ung.sak.web.app.tjenester.ekstern.ytelse;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import no.nav.ung.sak.kontrakt.ekstern.ytelse.Ytelse;
import no.nav.ung.sak.kontrakt.ekstern.ytelse.YtelsePeriode;
import no.nav.ung.sak.kontrakt.ekstern.ytelse.YtelseResponse;
import no.nav.ung.sak.kontrakt.ekstern.ytelse.YtelseType;
import no.nav.ung.sak.web.app.jackson.ObjectMapperResolver;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sjekker JSON-formatet andre ytelser får, med samme ObjectMapper som appen bruker.
 */
class EksternYtelseJsonTest {

    private final ObjectMapper objectMapper = new ObjectMapperResolver().getDefaultObjectMapper();

    @Test
    void skal_serialisere_vedtakstidspunkt_med_tidssone_og_beløp_som_heltall() throws Exception {
        var vedtattTidspunkt = OffsetDateTime.of(2026, 7, 1, 12, 0, 0, 0, ZoneOffset.ofHours(2));
        var beregnet = new YtelsePeriode(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), 800, 17600);
        var ikkeBeregnet = new YtelsePeriode(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28), null, null);
        var respons = new YtelseResponse(List.of(
            new Ytelse(YtelseType.AKTIVITETSPENGER, "SAK1", UUID.randomUUID(), vedtattTidspunkt, List.of(beregnet, ikkeBeregnet))));

        JsonNode vedtak = objectMapper.readTree(objectMapper.writeValueAsString(respons)).at("/vedtak/0");

        assertThat(vedtak.at("/vedtattTidspunkt").asText()).isEqualTo("2026-07-01T12:00:00+02:00");
        assertThat(vedtak.at("/perioder/0/dagsats").isInt()).isTrue();
        assertThat(vedtak.at("/perioder/0/dagsats").intValue()).isEqualTo(800);
        assertThat(vedtak.at("/perioder/0/beløp").isInt()).isTrue();
        assertThat(vedtak.at("/perioder/0/beløp").intValue()).isEqualTo(17600);
        assertThat(vedtak.at("/perioder/1").has("dagsats")).as("ikke beregnet sendes som null").isTrue();
        assertThat(vedtak.at("/perioder/1/dagsats").isNull()).isTrue();
        assertThat(vedtak.at("/perioder/1/beløp").isNull()).isTrue();
    }
}
