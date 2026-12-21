package no.nav.ung.sak.web.app.tjenester.behandling;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.fpsak.tidsserie.LocalDateInterval;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.vilkår.Utfall;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.sak.behandlingskontroll.FagsakYtelseTypeRef;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårResultatRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.periode.VilkårPeriode;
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

    public GyldigePerioderForRevurderingForForutgåendeMedlemskap() {
        // CDI
    }

    @Inject
    public GyldigePerioderForRevurderingForForutgåendeMedlemskap(
        VilkårResultatRepository vilkårResultatRepository,
        BehandlingRepository behandlingRepository) {
        this.vilkårResultatRepository = vilkårResultatRepository;
        this.behandlingRepository = behandlingRepository;
    }

    @Override
    public List<ÅrsakOgPerioderDto> utledPerioder(long fagsakId) {
        List<Periode> perioder = hentSisteVilkårsperiode(fagsakId)
            .map(DatoIntervallEntitet::tilPeriode)
            .stream()
            .toList();
        return List.of(new ÅrsakOgPerioderDto(BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP, perioder));
    }

    private Optional<DatoIntervallEntitet> hentSisteVilkårsperiode(long fagsakId) {
        return behandlingRepository.hentSisteYtelsesBehandlingForFagsakId(fagsakId)
            .flatMap(behandling -> vilkårResultatRepository.hentHvisEksisterer(behandling.getId()))
            .flatMap(resultat -> resultat.getVilkår(VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET))
            .stream()
            .flatMap(vilkår -> vilkår.getPerioder().stream())
            .filter(periode -> periode.getUtfall() == Utfall.OPPFYLT)
            .map(VilkårPeriode::getPeriode)
            .max(Comparator.comparing(DatoIntervallEntitet::getFomDato));
    }

    @Override
    public boolean støtterÅrsak(BehandlingÅrsakType årsak) {
        return årsak == BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP;
    }

    @Override
    public Optional<DatoIntervallEntitet> standardperiodeForÅrsak(long fagsakId, BehandlingÅrsakType årsak) {
        return støtterÅrsak(årsak) ? hentSisteVilkårsperiode(fagsakId) : Optional.empty();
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
