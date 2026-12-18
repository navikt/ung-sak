package no.nav.ung.sak.kontrakt.søknad.aktivitetspenger;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import no.nav.k9.felles.sikkerhet.abac.StandardAbacAttributtType;
import no.nav.ung.kodeverk.abac.AppAbacAttributt;
import no.nav.ung.kodeverk.abac.AppAbacAttributtType;
import no.nav.ung.kodeverk.abac.StandardAbacAttributt;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;

import java.util.UUID;

public record HentPapirinnsendingRequest(
    @NotNull UUID registreringId,
    @NotNull @Pattern(regexp = "\\d{11}")
    @StandardAbacAttributt(StandardAbacAttributtType.FNR) String søkerIdent
) {
    @JsonIgnore
    @AppAbacAttributt(AppAbacAttributtType.YTELSETYPE)
    public String getYtelseTypeKode() {
        return FagsakYtelseType.AKTIVITETSPENGER.getKode();
    }

    @Override
    public String toString() {
        return "HentPapirinnsendingRequest[registreringId=" + registreringId + "]";
    }
}
