package no.nav.ung.sak.kontroll;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.k9.felles.konfigurasjon.konfig.KonfigVerdi;
import no.nav.ung.kodeverk.arbeidsforhold.InntektsKilde;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;

@ApplicationScoped
public class RegisterinntektKilde {

    public InntektsKilde forYtelse(FagsakYtelseType ytelseType) {
        return switch (ytelseType) {
            case UNGDOMSYTELSE -> InntektsKilde.INNTEKT_UNGDOMSYTELSE;
            case AKTIVITETSPENGER -> InntektsKilde.INNTEKT_AKTIVITETSPENGER;
            default -> throw new IllegalArgumentException("Har ikke inntektskilde for kontroll av registerinntekt for ytelseType=" + ytelseType);
        };
    }
}
