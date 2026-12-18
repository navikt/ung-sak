package no.nav.ung.sak.web.app.tjenester.fordeling.aktivitetspenger;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import no.nav.k9.felles.sikkerhet.abac.StandardAbacAttributtType;
import no.nav.ung.kodeverk.abac.AppAbacAttributt;
import no.nav.ung.kodeverk.abac.AppAbacAttributtType;
import no.nav.ung.kodeverk.abac.StandardAbacAttributt;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.sak.typer.JournalpostId;

import java.time.LocalDate;

public record RegistrerAktivitetspengerPapirsøknadDto(

    @JsonProperty(value = "deltakerIdent", required = true)
    @NotNull
    @Pattern(regexp = "^\\d{11}$", message = "deltakerIdent må være 11 siffer")
    @StandardAbacAttributt(StandardAbacAttributtType.FNR)
    String deltakerIdent,

    @JsonProperty(value = "søknadsdato", required = true)
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "dd.MM.yyyy")
    @Schema(type = "string", example = "01.12.2026", description = "Søknadsdato (dd.mm.åååå). Brukes både som startdato og mottatt dato.")
    @NotNull
    @PastOrPresent(message = "søknadsdato kan ikke være fram i tid")
    LocalDate søknadsdato,

    @JsonProperty(value = "journalpostIdForPapirsøknad", required = true)
    @NotNull
    @Valid
    @StandardAbacAttributt(StandardAbacAttributtType.JOURNALPOST_ID)
    JournalpostId journalpostIdForPapirsøknad,

    @JsonProperty(value = "portenReferanse", required = true)
    @Schema(example = "ABC-12345", description = "Saksnummeret i Porten. Sammen med journalpostId for originalen hindrer det dobbel registrering.")
    @NotNull
    @Size(max = 50)
    @Pattern(regexp = "^[A-Z][A-Z0-9_]+-\\d+$", message = "portenReferanse må være et saksnummer fra Porten, for eksempel ABC-12345")
    String portenReferanse,

    @JsonProperty("strukturertJournalpostId")
    @Schema(description = "JournalpostId for en allerede opprettet strukturert søknad. Brukes til å gjenoppta uten ny journalpost. "
        + "Oppgi samme søknadsopplysninger som ved opprettelsen. Ved ukjent utfall fra dokarkiv må journalposten finnes i arkivet først.")
    @Valid
    @StandardAbacAttributt(StandardAbacAttributtType.JOURNALPOST_ID)
    JournalpostId strukturertJournalpostId
) {

    @JsonIgnore
    @AppAbacAttributt(AppAbacAttributtType.YTELSETYPE)
    public String getYtelseTypeKode() {
        return FagsakYtelseType.AKTIVITETSPENGER.getKode();
    }

    @Override
    public String toString() {
        return "RegistrerAktivitetspengerPapirsøknadDto{søknadsdato=" + søknadsdato
            + ", journalpostIdForPapirsøknad=" + journalpostIdForPapirsøknad
            + ", portenReferanse=" + portenReferanse + "}";
    }
}
