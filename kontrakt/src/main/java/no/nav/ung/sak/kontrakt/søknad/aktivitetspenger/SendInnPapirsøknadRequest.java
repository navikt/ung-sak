package no.nav.ung.sak.kontrakt.søknad.aktivitetspenger;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import no.nav.k9.felles.sikkerhet.abac.StandardAbacAttributtType;
import no.nav.ung.kodeverk.abac.StandardAbacAttributt;
import no.nav.ung.sak.typer.Saksnummer;

import java.util.UUID;

public record SendInnPapirsøknadRequest(
    @NotNull @Size(min = 5, max = 19) @Pattern(regexp = "[a-zA-Z0-9]+")
    String saksnummer,
    @NotNull UUID registreringId,
    @NotNull @Valid PapirsøknadOpplysninger opplysninger
) {
    @JsonIgnore
    @StandardAbacAttributt(StandardAbacAttributtType.SAKSNUMMER)
    public Saksnummer getSaksnummerForAbac() {
        return new Saksnummer(saksnummer);
    }

    @Override
    public String toString() {
        return "SendInnPapirsøknadRequest[registreringId=" + registreringId + "]";
    }
}
