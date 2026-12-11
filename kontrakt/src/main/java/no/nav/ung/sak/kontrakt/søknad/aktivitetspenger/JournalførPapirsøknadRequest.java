package no.nav.ung.sak.kontrakt.søknad.aktivitetspenger;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import no.nav.k9.felles.sikkerhet.abac.StandardAbacAttributtType;
import no.nav.ung.kodeverk.abac.AppAbacAttributt;
import no.nav.ung.kodeverk.abac.AppAbacAttributtType;
import no.nav.ung.kodeverk.abac.StandardAbacAttributt;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.sak.typer.JournalpostId;

import java.time.LocalDate;

public record JournalførPapirsøknadRequest(
    @NotNull @Pattern(regexp = "\\d{11}")
    @StandardAbacAttributt(StandardAbacAttributtType.FNR) String søkerIdent,
    @NotNull @Valid
    @StandardAbacAttributt(StandardAbacAttributtType.JOURNALPOST_ID) JournalpostId journalpostId,
    @NotNull LocalDate startdato
) {
    @JsonIgnore
    @AppAbacAttributt(AppAbacAttributtType.YTELSETYPE)
    public String getYtelseTypeKode() {
        return FagsakYtelseType.AKTIVITETSPENGER.getKode();
    }

    @Override
    public String toString() {
        return "JournalførPapirsøknadRequest";
    }
}
