package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import java.time.LocalDate;

public record AktivitetspengerPapirsøknadPdfDto(
    String søkerNavn,
    String søkerIdent,
    LocalDate søknadsdato,
    boolean erBosattITrondheim,
    boolean harBoddINorge,
    boolean harJobbetUtenforNorge,
    LocalDate registrertDato
) {
}
