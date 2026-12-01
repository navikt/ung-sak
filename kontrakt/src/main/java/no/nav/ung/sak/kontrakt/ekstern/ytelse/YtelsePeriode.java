package no.nav.ung.sak.kontrakt.ekstern.ytelse;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/**
 * Periode der bruker har rett på ytelsen. Perioden er med også når den ikke er beregnet ennå, eller når ingenting
 * utbetales.
 *
 * @param dagsats utbetalt dagsats i hele kroner, inkludert barnetillegg og etter reduksjon for inntekt. {@code null} når
 *                perioden ikke er beregnet ennå, f.eks. framtidige måneder. {@code 0} når ingenting utbetales.
 * @param beløp   dagsats ganget med antall virkedager i perioden, i hele kroner. {@code null} når perioden ikke er
 *                beregnet ennå.
 */
public record YtelsePeriode(
    @NotNull LocalDate fom,
    @NotNull LocalDate tom,
    Integer dagsats,
    Integer beløp
) {
}
