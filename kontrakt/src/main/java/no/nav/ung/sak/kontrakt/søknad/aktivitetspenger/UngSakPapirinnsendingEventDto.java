package no.nav.ung.sak.kontrakt.søknad.aktivitetspenger;

import java.time.LocalDateTime;
import java.util.UUID;

public record UngSakPapirinnsendingEventDto(
    UUID eksternId,
    String aktørId,
    String saksnummer,
    LocalDateTime eventTid,
    Hendelse eventHendelse,
    PapirinnsendingOppgavestatus status,
    Ventestatus ventestatus,
    LocalDateTime opprettet,
    long versjon
) {
    public enum Hendelse {
        OPPRETTET,
        OPPDATERT,
        LUKKET
    }

    public record Ventestatus(boolean påVent, LocalDateTime ventefrist, String ventetype, String venteårsak) {
    }

    @Override
    public String toString() {
        return "UngSakPapirinnsendingEventDto[eksternId=" + eksternId + ", status=" + status + ", versjon=" + versjon + "]";
    }
}
