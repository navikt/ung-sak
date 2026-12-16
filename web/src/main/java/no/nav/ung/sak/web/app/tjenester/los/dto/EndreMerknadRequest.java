package no.nav.ung.sak.web.app.tjenester.los.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import no.nav.ung.kodeverk.abac.StandardAbacAttributt;
import no.nav.k9.felles.sikkerhet.abac.StandardAbacAttributtType;
import no.nav.ung.kodeverk.produksjonsstyring.MerknadType;
import no.nav.ung.sak.kontrakt.Patterns;

import java.util.UUID;

public record EndreMerknadRequest(
    @NotNull
    @Valid
    UUID behandlingUuid,

    @Valid
    @NotNull
    MerknadType merknadKode,

    @Size(max = 2000)
    @Valid
    @Pattern(regexp = Patterns.FRITEKST, message = Patterns.FRITEKST_MISMATCH_MELDING)
    @NotNull
    String fritekst
) {

    @StandardAbacAttributt(StandardAbacAttributtType.BEHANDLING_UUID)
    public UUID getBehandlingUuid() {
        return behandlingUuid;
    }
}
