package no.nav.ung.sak.web.app.tjenester.los.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import no.nav.ung.kodeverk.abac.StandardAbacAttributt;
import no.nav.k9.felles.sikkerhet.abac.StandardAbacAttributtType;
import no.nav.ung.kodeverk.produksjonsstyring.MerknadType;

import java.util.UUID;

public record SlettMerknadRequest(
    @Valid
    @NotNull
    UUID behandlingUuid,

    @Valid
    @NotNull
    MerknadType merknadKode
) {
    @StandardAbacAttributt(StandardAbacAttributtType.BEHANDLING_UUID)
    public UUID behandlingUuid() {
        return behandlingUuid;
    }
}
