package no.nav.ung.sak.web.app.tjenester.fordeling.aktivitetspenger;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import no.nav.k9.felles.sikkerhet.abac.StandardAbacAttributtType;
import no.nav.ung.kodeverk.abac.AppAbacAttributt;
import no.nav.ung.kodeverk.abac.AppAbacAttributtType;
import no.nav.ung.kodeverk.abac.StandardAbacAttributt;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.sak.typer.JournalpostId;

public record HentAktivitetspengerPapirsøknadDto(

    @JsonProperty(value = "deltakerIdent", required = true)
    @NotNull
    @Pattern(regexp = "^\\d{11}$", message = "deltakerIdent må være 11 siffer")
    @StandardAbacAttributt(StandardAbacAttributtType.FNR)
    String deltakerIdent,

    @JsonProperty(value = "journalpostId", required = true)
    @NotNull
    @Valid
    @StandardAbacAttributt(StandardAbacAttributtType.JOURNALPOST_ID)
    JournalpostId journalpostId
) {

    @JsonIgnore
    @AppAbacAttributt(AppAbacAttributtType.YTELSETYPE)
    public String getYtelseTypeKode() {
        return FagsakYtelseType.AKTIVITETSPENGER.getKode();
    }

    @Override
    public String toString() {
        return "HentAktivitetspengerPapirsøknadDto{journalpostId=" + journalpostId + "}";
    }
}
