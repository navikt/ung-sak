package no.nav.ung.sak.kontrakt.vilkår.medlemskap;

import com.fasterxml.jackson.annotation.JsonProperty;
import no.nav.ung.kodeverk.vilkår.Utfall;
import no.nav.ung.sak.kontrakt.aktivitetspenger.vilkår.medlemskap.MedlemskapAvslagsÅrsakType;
import no.nav.ung.sak.typer.Periode;

import java.time.LocalDateTime;

public record MedlemskapPeriodeInfoDto(
    @JsonProperty(required = true)
    Periode periode,

    @JsonProperty(required = true)
    Utfall utfall,

    MedlemskapAvslagsÅrsakType avslagsårsak,

    String begrunnelse,

    String fritekstVurderingBrev,

    @JsonProperty(required = true)
    boolean vurderesIBehandlingen,

    @JsonProperty(required = true)
    boolean erManueltVurdert,

    MedlemskapDto medlemskapFraBruker,

    String vurdertAv,

    LocalDateTime vurdertTidspunkt
) {
}
