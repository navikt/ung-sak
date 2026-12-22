package no.nav.ung.sak.web.app.tjenester.behandling;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.fpsak.tidsserie.LocalDateInterval;
import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.ung.kodeverk.behandling.BehandlingType;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.vilkår.Utfall;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.sak.behandlingskontroll.FagsakYtelseTypeRef;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.behandling.startdato.StartdatoGrunnlag;
import no.nav.ung.sak.behandlingslager.behandling.startdato.StartdatoRepository;
import no.nav.ung.sak.behandlingslager.behandling.startdato.SøktStartdato;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårResultatRepository;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.kontrakt.behandling.ÅrsakOgPerioderDto;
import no.nav.ung.sak.typer.Periode;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
@FagsakYtelseTypeRef(FagsakYtelseType.AKTIVITETSPENGER)
public class GyldigePerioderForRevurderingForForutgåendeMedlemskap implements GyldigePerioderForRevurderingPrÅrsakUtleder {

    private VilkårResultatRepository vilkårResultatRepository;
    private BehandlingRepository behandlingRepository;
    private StartdatoRepository startdatoRepository;

    public GyldigePerioderForRevurderingForForutgåendeMedlemskap() {
        // CDI
    }

    @Inject
    public GyldigePerioderForRevurderingForForutgåendeMedlemskap(
        VilkårResultatRepository vilkårResultatRepository,
        BehandlingRepository behandlingRepository,
        StartdatoRepository startdatoRepository) {
        this.vilkårResultatRepository = vilkårResultatRepository;
        this.behandlingRepository = behandlingRepository;
        this.startdatoRepository = startdatoRepository;
    }

    @Override
    public List<ÅrsakOgPerioderDto> utledPerioder(long fagsakId) {
        List<Periode> perioder = hentPeriodeFraNyesteVirkningstidspunkt(fagsakId)
            .map(DatoIntervallEntitet::tilPeriode)
            .stream()
            .toList();
        return List.of(new ÅrsakOgPerioderDto(BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP, perioder));
    }

    private Optional<DatoIntervallEntitet> hentPeriodeFraNyesteVirkningstidspunkt(long fagsakId) {
        return finnÅpenEllerSisteVedtatteBehandling(fagsakId)
            .flatMap(this::utledPeriodeFraNyesteVirkningstidspunkt);
    }

    // Nyeste behandling kan være åpen med en ny søknad som ikke er vedtatt ennå, og da er det den perioden som skal vurderes
    private Optional<Behandling> finnÅpenEllerSisteVedtatteBehandling(long fagsakId) {
        var åpneBehandlinger = behandlingRepository.hentÅpneBehandlingerForFagsakId(fagsakId, BehandlingType.FØRSTEGANGSSØKNAD, BehandlingType.REVURDERING);
        if (åpneBehandlinger.size() > 1) {
            return Optional.empty();
        }
        return åpneBehandlinger.stream().findFirst()
            .or(() -> behandlingRepository.finnSisteAvsluttedeIkkeHenlagteYtelsebehandling(fagsakId));
    }

    private Optional<DatoIntervallEntitet> utledPeriodeFraNyesteVirkningstidspunkt(Behandling behandling) {
        var nyesteVirkningstidspunkt = startdatoRepository.hentGrunnlag(behandling.getId())
            .map(StartdatoGrunnlag::getOppgitteStartdatoer)
            .stream()
            .flatMap(startdatoer -> startdatoer.getStartdatoer().stream())
            .map(SøktStartdato::getStartdato)
            .max(Comparator.naturalOrder());
        if (nyesteVirkningstidspunkt.isEmpty()) {
            return Optional.empty();
        }
        // Perioden må starte på virkningstidspunktet, ellers treffer ikke triggeren vilkårsperioden som skal vurderes på nytt
        return hentRelevantVilkårstidslinje(behandling)
            .intersection(new LocalDateInterval(nyesteVirkningstidspunkt.get(), LocalDateInterval.TIDENES_ENDE))
            .compress()
            .getLocalDateIntervals()
            .stream()
            .findFirst()
            .filter(intervall -> intervall.getFomDato().equals(nyesteVirkningstidspunkt.get()))
            .map(intervall -> DatoIntervallEntitet.fraOgMedTilOgMed(intervall.getFomDato(), intervall.getTomDato()));
    }

    private LocalDateTimeline<Boolean> hentRelevantVilkårstidslinje(Behandling behandling) {
        var segmenter = vilkårResultatRepository.hentHvisEksisterer(behandling.getId())
            .flatMap(resultat -> resultat.getVilkår(VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET))
            .stream()
            .flatMap(vilkår -> vilkår.getPerioder().stream())
            .filter(periode -> periode.getUtfall() != Utfall.IKKE_RELEVANT)
            .map(periode -> new LocalDateSegment<>(periode.getFom(), periode.getTom(), true))
            .toList();
        return new LocalDateTimeline<>(segmenter);
    }

    @Override
    public boolean støtterÅrsak(BehandlingÅrsakType årsak) {
        return årsak == BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP;
    }

    @Override
    public Optional<DatoIntervallEntitet> standardperiodeForÅrsak(long fagsakId, BehandlingÅrsakType årsak) {
        return støtterÅrsak(årsak) ? hentPeriodeFraNyesteVirkningstidspunkt(fagsakId) : Optional.empty();
    }

    @Override
    public boolean periodeErGyldigForÅrsak(long fagsakId, Optional<DatoIntervallEntitet> periode, BehandlingÅrsakType årsak) {
        if (periode.isEmpty()) {
            return true;
        }
        LocalDateInterval inputIntervall = periode.get().toLocalDateInterval();
        return utledPerioder(fagsakId).stream()
            .filter(dto -> dto.årsak() == årsak)
            .flatMap(dto -> dto.perioder().stream())
            .map(p -> new LocalDateInterval(p.getFom(), p.getTom()))
            .anyMatch(gyldigIntervall -> gyldigIntervall.contains(inputIntervall));
    }
}
