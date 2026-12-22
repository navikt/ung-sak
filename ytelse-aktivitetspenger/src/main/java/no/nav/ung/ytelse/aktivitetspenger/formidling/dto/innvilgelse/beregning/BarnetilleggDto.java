package no.nav.ung.ytelse.aktivitetspenger.formidling.dto.innvilgelse.beregning;

import java.time.LocalDate;

public record BarnetilleggDto(
    String antall,
    boolean harFlereBarn,
    long dagsatsBarnetillegg,
    LocalDate satsendringsdato,
    Long nyDagsatsBarnetillegg
) {
}
