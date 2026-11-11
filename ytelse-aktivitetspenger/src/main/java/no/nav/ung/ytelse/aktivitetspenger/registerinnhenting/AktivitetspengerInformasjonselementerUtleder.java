package no.nav.ung.ytelse.aktivitetspenger.registerinnhenting;

import jakarta.enterprise.context.ApplicationScoped;
import no.nav.abakus.iaygrunnlag.request.RegisterdataType;
import no.nav.ung.kodeverk.behandling.BehandlingType;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.sak.behandlingskontroll.BehandlingTypeRef;
import no.nav.ung.sak.behandlingskontroll.FagsakYtelseTypeRef;
import no.nav.ung.sak.domene.registerinnhenting.InformasjonselementerUtleder;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static no.nav.abakus.iaygrunnlag.request.RegisterdataType.INNTEKT_AKTIVITETSPENGERGRUNNLAG;
import static no.nav.abakus.iaygrunnlag.request.RegisterdataType.LIGNET_NÆRING;

@ApplicationScoped
@FagsakYtelseTypeRef(FagsakYtelseType.AKTIVITETSPENGER)
@BehandlingTypeRef
public class AktivitetspengerInformasjonselementerUtleder implements InformasjonselementerUtleder {

    private static final Map<BehandlingType, Set<RegisterdataType>> FILTER = Map.of(
        BehandlingType.FØRSTEGANGSSØKNAD,
        Set.of(
            INNTEKT_AKTIVITETSPENGERGRUNNLAG,
            LIGNET_NÆRING),
        BehandlingType.REVURDERING,
        Set.of(
            INNTEKT_AKTIVITETSPENGERGRUNNLAG,
            LIGNET_NÆRING),
        // Samme informasjonselementer som en revurdering for kontroll av inntekt
        BehandlingType.KONTROLL,
        Set.of(
            INNTEKT_AKTIVITETSPENGERGRUNNLAG,
            LIGNET_NÆRING));


    @Override
    public Set<RegisterdataType> utled(BehandlingType behandlingType) {
        var informasjonselementer = FILTER.get(behandlingType);
        if (informasjonselementer == null) {
            throw new IllegalArgumentException("Har ikke konfigurert informasjonselementer for aktivitetspenger og behandlingType=" + behandlingType);
        }
        return informasjonselementer;
    }

    @Override
    public Set<RegisterdataType> utled(BehandlingType behandlingType, Collection<BehandlingÅrsakType> behandlingÅrsaker) {
        if (erKontrollAvInntekt(behandlingÅrsaker)) {
            return utled(behandlingType);
        }
        return utled(behandlingType).stream()
            .filter(it -> it != INNTEKT_AKTIVITETSPENGERGRUNNLAG)
            .collect(Collectors.toSet());
    }

    private static boolean erKontrollAvInntekt(Collection<BehandlingÅrsakType> behandlingÅrsaker) {
        return BehandlingÅrsakType.årsakerForInnhentingAvInntektOgYtelse().stream().anyMatch(behandlingÅrsaker::contains);
    }
}
