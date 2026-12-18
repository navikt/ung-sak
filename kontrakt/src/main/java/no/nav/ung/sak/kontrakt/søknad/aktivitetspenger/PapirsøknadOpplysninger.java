package no.nav.ung.sak.kontrakt.søknad.aktivitetspenger;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import no.nav.ung.kodeverk.geografisk.Språkkode;
import no.nav.ung.sak.kontrakt.Patterns;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PapirsøknadOpplysninger(
    @NotNull LocalDate startdato,
    @NotNull Språkkode språkkode,
    @NotNull @Valid Medlemskap medlemskap,
    Boolean erBosattITrondheim,
    @NotNull @Size(max = 1000) List<@NotNull @Valid Inntekt> inntekter,
    @Size(max = 5000) @Pattern(regexp = Patterns.FRITEKST) String begrunnelseForInnsending
) {
    public PapirsøknadOpplysninger {
        inntekter = inntekter == null ? null : List.copyOf(inntekter);
    }

    @Override
    public String toString() {
        return "PapirsøknadOpplysninger";
    }

    public record Medlemskap(
        @NotNull Boolean harBoddINorge,
        Boolean harJobbetINorge,
        Boolean harJobbetUtenforNorge,
        @NotNull @Size(max = 1000) List<@NotNull @Valid Utenlandsopphold> utenlandsopphold
    ) {
        public Medlemskap {
            utenlandsopphold = utenlandsopphold == null ? null : List.copyOf(utenlandsopphold);
        }
    }

    public record Utenlandsopphold(
        @NotNull LocalDate fom,
        @NotNull LocalDate tom,
        @NotNull @Pattern(regexp = "[A-Z]{3}") String land,
        @NotNull Boolean jobbetIPerioden,
        @Size(max = 50) @Pattern(regexp = Patterns.FRITEKST) String utenlandskNasjonalId
    ) {
        @Override
        public String toString() {
            return "Utenlandsopphold";
        }
    }

    public record Inntekt(
        @NotNull LocalDate fom,
        @NotNull LocalDate tom,
        @DecimalMin("0.00") @DecimalMax("10000000.00") BigDecimal arbeidstakerOgFrilansInntekt,
        @DecimalMin("0.00") @DecimalMax("10000000.00") BigDecimal næringsinntekt,
        @DecimalMin("0.00") @DecimalMax("10000000.00") BigDecimal ytelse
    ) {
        @Override
        public String toString() {
            return "Inntekt";
        }
    }
}
