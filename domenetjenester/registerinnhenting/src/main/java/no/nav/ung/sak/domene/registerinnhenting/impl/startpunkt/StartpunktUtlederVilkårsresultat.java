package no.nav.ung.sak.domene.registerinnhenting.impl.startpunkt;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.vilkår.Utfall;
import no.nav.ung.sak.behandling.BehandlingReferanse;
import no.nav.ung.sak.behandlingskontroll.FagsakYtelseTypeRef;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårResultatRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårsResultat;
import no.nav.ung.sak.behandlingslager.hendelser.StartpunktType;
import no.nav.ung.sak.domene.registerinnhenting.EndringStartpunktUtleder;
import no.nav.ung.sak.domene.registerinnhenting.GrunnlagRef;
import no.nav.ung.sak.kontrakt.vilkår.VilkårUtfallSamlet;
import no.nav.ung.sak.perioder.ProsessTriggerPeriodeUtleder;
import no.nav.ung.sak.vilkår.SamletVilkårsutfallTjeneste;

import java.util.Set;

@ApplicationScoped
@GrunnlagRef(VilkårsResultat.class)
@FagsakYtelseTypeRef
class StartpunktUtlederVilkårsresultat implements EndringStartpunktUtleder {

    private VilkårResultatRepository vilkårResultatRepository;
    private Instance<ProsessTriggerPeriodeUtleder> prosessTriggerPeriodeUtledere;

    StartpunktUtlederVilkårsresultat() {
        // For CDI
    }

    @Inject
    public StartpunktUtlederVilkårsresultat(VilkårResultatRepository vilkårResultatRepository, @Any Instance<ProsessTriggerPeriodeUtleder> prosessTriggerPeriodeUtledere) {
        this.vilkårResultatRepository = vilkårResultatRepository;
        this.prosessTriggerPeriodeUtledere = prosessTriggerPeriodeUtledere;
    }

    @Override
    public StartpunktType utledStartpunkt(BehandlingReferanse ref, Object nyeste, Object eldste) {
        if (!ref.erKontrollbehandling()) {
            // Tilbakehopp grunnet vilkårsresultat er kun relevant for kontrollbehandling
            return StartpunktType.UDEFINERT;
        }

        var eldsteGrunnlag = vilkårResultatRepository.hentVilkårsResultatPåId((Long) eldste).getVilkårene();
        var nyesteGrunnlag = vilkårResultatRepository.hentVilkårsResultatPåId((Long) nyeste).getVilkårene();

        LocalDateTimeline<VilkårUtfallSamlet> eldsteTidslinje = SamletVilkårsutfallTjeneste.samleVilkårUtfall(eldsteGrunnlag);
        LocalDateTimeline<VilkårUtfallSamlet> nyesteTidslinje = SamletVilkårsutfallTjeneste.samleVilkårUtfall(nyesteGrunnlag);

        LocalDateTimeline<VilkårUtfallSamlet> oppfyltEldsteTidslinje = eldsteTidslinje.filterValue(r -> r.getSamletUtfall() == Utfall.OPPFYLT);
        LocalDateTimeline<VilkårUtfallSamlet> oppfyltNyesteTidslinje = nyesteTidslinje.filterValue(r -> r.getSamletUtfall() == Utfall.OPPFYLT);

        LocalDateTimeline<Set<BehandlingÅrsakType>> markertForKontrollTidslinje = ProsessTriggerPeriodeUtleder.finnTjeneste(prosessTriggerPeriodeUtledere, ref.getFagsakYtelseType())
            .utledTidslinje(ref.getBehandlingId());

        boolean harRelevantDiff = !oppfyltEldsteTidslinje.crossJoin(oppfyltNyesteTidslinje, (di, vs, hs) -> new LocalDateSegment<>(di, vs == null || hs == null))
            .filterValue(Boolean.TRUE::equals)
            .intersection(markertForKontrollTidslinje)
            .isEmpty();


        return harRelevantDiff ? StartpunktType.VURDER_KOMPLETTHET : StartpunktType.UDEFINERT;
    }


}
