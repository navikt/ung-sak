package no.nav.ung.ytelse.ungdomsprogramytelsen.formidling.dto.innvilgelse.beregning;

import java.time.LocalDate;

public record BarnetilleggDto(
    String antall,
    boolean harFlereBarn,
    long grunnsats,
    long grunnsatsTotal,
    LocalDate økningFom,
    Long nyGrunnsats
) {
}
