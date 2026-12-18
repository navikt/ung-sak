package no.nav.ung.ytelse.aktivitetspenger.registerinnhenting;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class SkattegrunnlaginnhentingTjenesteTest {

    @ParameterizedTest
    @CsvSource({
        "2024, 2026-06-01, 2021, 2023",
        "2025, 2026-06-01, 2023, 2024",
        "2026, 2026-04-30, 2023, 2024",
        "2026, 2026-05-01, 2023, 2025"
    })
    void utleder_perioden_fra_skjæringsåret_og_siste_tilgjengelige_skatteoppgjør(
        int skjæringsår, LocalDate dagensDato, int forventetFraÅr, int forventetTilÅr) {
        var skjæringstidspunkt = LocalDate.of(skjæringsår, 1, 1);

        var periode = SkattegrunnlaginnhentingTjeneste.utledSkattegrunnlagOpplysningsperiode(skjæringstidspunkt, dagensDato);

        assertThat(periode.getFom()).isEqualTo(LocalDate.of(forventetFraÅr, 1, 1));
        assertThat(periode.getTom()).isEqualTo(LocalDate.of(forventetTilÅr, 12, 31));
    }
}
