package no.nav.ung.sak.kontrakt.behandling;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonAutoDetect.Visibility;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import no.nav.k9.felles.sikkerhet.abac.StandardAbacAttributtType;
import no.nav.ung.kodeverk.abac.StandardAbacAttributt;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;

import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonFormat(shape = JsonFormat.Shape.OBJECT)
@JsonAutoDetect(getterVisibility = Visibility.NONE, setterVisibility = Visibility.NONE, fieldVisibility = Visibility.ANY)
public class LeggTilBehandlingÅrsakDto {

    @JsonProperty(value = "behandlingUuid", required = true)
    @NotNull
    @Valid
    private UUID behandlingUuid;

    @JsonProperty(value = "årsak", required = true)
    @NotNull
    private BehandlingÅrsakType årsak;

    public LeggTilBehandlingÅrsakDto() {
        //
    }

    @StandardAbacAttributt(StandardAbacAttributtType.BEHANDLING_UUID)
    public UUID getBehandlingUuid() {
        return behandlingUuid;
    }

    public BehandlingÅrsakType getÅrsak() {
        return årsak;
    }

    public void setBehandlingUuid(UUID behandlingUuid) {
        this.behandlingUuid = behandlingUuid;
    }

    public void setÅrsak(BehandlingÅrsakType årsak) {
        this.årsak = årsak;
    }
}
