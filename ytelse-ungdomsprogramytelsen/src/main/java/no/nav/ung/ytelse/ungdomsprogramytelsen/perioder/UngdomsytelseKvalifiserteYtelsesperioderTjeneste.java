package no.nav.ung.ytelse.ungdomsprogramytelsen.perioder;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.fpsak.tidsserie.LocalDateInterval;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.sak.behandlingskontroll.FagsakYtelseTypeRef;
import no.nav.ung.sak.behandlingslager.ytelse.UngdomsytelseGrunnlagRepository;
import no.nav.ung.sak.ytelseperioder.KvalifiserteYtelsesperioderTjeneste;
import no.nav.ung.ytelse.ungdomsprogramytelsen.ungdomsprogrammet.UngdomsprogramPeriodeTjeneste;

@ApplicationScoped
@FagsakYtelseTypeRef(FagsakYtelseType.UNGDOMSYTELSE)
public class UngdomsytelseKvalifiserteYtelsesperioderTjeneste implements KvalifiserteYtelsesperioderTjeneste {

    private UngdomsprogramPeriodeTjeneste ungdomsprogramPeriodeTjeneste;
    private UngdomsytelseGrunnlagRepository ungdomsytelseGrunnlagRepository;

    @Inject
    public UngdomsytelseKvalifiserteYtelsesperioderTjeneste(UngdomsprogramPeriodeTjeneste ungdomsprogramPeriodeTjeneste, UngdomsytelseGrunnlagRepository ungdomsytelseGrunnlagRepository) {
        this.ungdomsprogramPeriodeTjeneste = ungdomsprogramPeriodeTjeneste;
        this.ungdomsytelseGrunnlagRepository = ungdomsytelseGrunnlagRepository;
    }

    public UngdomsytelseKvalifiserteYtelsesperioderTjeneste() {
        // CDI
    }

    /**
     * Programperioden kappes mot periodeMaksDato. Uttaket avslår ikke helgen rett etter maksdato,
     * så uten kapping kan ytelsesperioden gå inn i en ny måned og gi inntektskontroll for en måned uten ytelse.
     */
    @Override
    public LocalDateTimeline<Boolean> finnPeriodeTidslinje(Long behandlingId) {
        return kappMotGjeldendeMaksdato(ungdomsprogramPeriodeTjeneste.finnPeriodeTidslinje(behandlingId), behandlingId)
            .disjoint(finnAvslåttUttakTidslinje(behandlingId));
    }

    /**
     * Kappes mot samme maksdato som gjeldende tidslinje. Ellers gir en flyttet maksdato (f.eks. forlenget periode)
     * en falsk endring i perioder som skal kontrolleres.
     */
    @Override
    public LocalDateTimeline<Boolean> finnInitiellPeriodeTidslinje(Long behandlingId) {
        return kappMotGjeldendeMaksdato(ungdomsprogramPeriodeTjeneste.finnInitiellPeriodeTidslinje(behandlingId), behandlingId)
            .disjoint(finnAvslåttUttakTidslinje(behandlingId));
    }

    private LocalDateTimeline<Boolean> kappMotGjeldendeMaksdato(LocalDateTimeline<Boolean> tidslinje, Long behandlingId) {
        return ungdomsprogramPeriodeTjeneste.finnPeriodeMaksDato(behandlingId)
            .map(maksdato -> tidslinje.intersection(new LocalDateInterval(LocalDateInterval.TIDENES_BEGYNNELSE, maksdato)))
            .orElse(tidslinje);
    }

    private LocalDateTimeline<Boolean> finnAvslåttUttakTidslinje(Long behandlingId) {
        var ungdomsytelseGrunnlag = ungdomsytelseGrunnlagRepository.hentGrunnlag(behandlingId);
        if (ungdomsytelseGrunnlag.isEmpty()) {
            return LocalDateTimeline.empty();
        }
        return ungdomsytelseGrunnlag.get().getAvslagstidslinjeFraUttak().filterValue(it -> it.avslagsårsak() != null).mapValue(_ -> true);
    }
}
