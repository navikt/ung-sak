package no.nav.ung.ytelse.aktivitetspenger.registerinnhenting;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class SkattegrunnlaginnhentingTjenesteTest {

    @ParameterizedTest
    @CsvSource({
        "2024, 2021, 2023",
        "2025, 2023, 2024",
        "2026, 2023, 2025"
    })
    void flytter_bare_startåret_2022(int skjæringsår, int forventetFraÅr, int forventetTilÅr) {
        var skjæringstidspunkt = LocalDate.of(skjæringsår, 6, 1);
        var dagensDato = LocalDate.of(2026, 12, 17);

        var periode = SkattegrunnlaginnhentingTjeneste.utledSkattegrunnlagOpplysningsperiode(skjæringstidspunkt, dagensDato);

        assertThat(periode.getFom()).isEqualTo(LocalDate.of(forventetFraÅr, 1, 1));
        assertThat(periode.getTom()).isEqualTo(LocalDate.of(forventetTilÅr, 12, 31));
    }
}
