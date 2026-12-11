package no.nav.ung.sak.kontrakt.søknad.aktivitetspenger;

import no.nav.ung.sak.typer.JournalpostId;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public record PapirsøknadResponse(
    UUID registreringId,
    String saksnummer,
    JournalpostId originalJournalpostId,
    JournalpostId strukturertJournalpostId,
    LocalDate mottattDato,
    LocalDate startdato,
    LocalDateTime registrertTidspunkt,
    PapirsøknadStatus status,
    PapirinnsendingOppgavestatus oppgavestatus,
    PapirsøknadOpplysninger opplysninger
) {
    @Override
    public String toString() {
        return "PapirsøknadResponse[registreringId=" + registreringId + ", status=" + status + "]";
    }
}
