package no.nav.ung.sak.domene.registerinnhenting.impl.startpunkt;

import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.sak.behandling.BehandlingReferanse;
import no.nav.ung.sak.behandlingskontroll.FagsakYtelseTypeRef;
import no.nav.ung.sak.behandlingslager.hendelser.StartpunktType;
import no.nav.ung.sak.domene.registerinnhenting.EndringStartpunktUtleder;
import no.nav.ung.sak.domene.registerinnhenting.GrunnlagRef;
import no.nav.ung.sak.trigger.ProsessTriggere;
import no.nav.ung.sak.trigger.ProsessTriggereRepository;
import no.nav.ung.sak.trigger.Trigger;

@ApplicationScoped
@GrunnlagRef(ProsessTriggere.class)
@FagsakYtelseTypeRef
class StartpunktUtlederProsessTriggere implements EndringStartpunktUtleder {

    private static final Logger log = LoggerFactory.getLogger(StartpunktUtlederProsessTriggere.class);

    private ProsessTriggereRepository prosessTriggereRepository;

    StartpunktUtlederProsessTriggere() {
        // For CDI
    }

    @Inject
    public StartpunktUtlederProsessTriggere(ProsessTriggereRepository prosessTriggereRepository) {
        this.prosessTriggereRepository = prosessTriggereRepository;
    }

    @Override
    public StartpunktType utledStartpunkt(BehandlingReferanse ref, Object nyeste, Object eldste) {
        var eldsteGrunnlag = new HashSet<>(prosessTriggereRepository.hentGrunnlagBasertPåId((Long) eldste)
            .map(ProsessTriggere::getTriggere)
            .orElseGet(Set::of));
        var nyesteGrunnlag = new HashSet<>(prosessTriggereRepository.hentGrunnlagBasertPåId((Long) nyeste)
            .map(ProsessTriggere::getTriggere)
            .orElseGet(Set::of));

        nyesteGrunnlag.removeAll(eldsteGrunnlag);

        return nyesteGrunnlag.stream()
            .map(it -> mapTilStartPunktType(ref, it))
            .min(Comparator.comparing(StartpunktType::getRangering))
            .orElse(StartpunktType.UDEFINERT);
    }

    private StartpunktType mapTilStartPunktType(BehandlingReferanse ref, Trigger it) {
        if (BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP.equals(it.getÅrsak())
            && FagsakYtelseType.AKTIVITETSPENGER.equals(ref.getFagsakYtelseType())) {
            return StartpunktType.FORUTGÅENDE_MEDLEMSKAP;
        }
        if (BehandlingÅrsakType.RE_SATS_REGULERING.equals(it.getÅrsak()) ||
            BehandlingÅrsakType.årsakerForInnhentingAvPersonopplysninger().contains(it.getÅrsak())) {
            return StartpunktType.BEREGNING;
        }
        // Disse årsakene gjør ingen endring på behandling før VURDER_KOMPLETTHET. Registerinnhenting skal allerede ha blitt trigget ved opprettelse og diff
        if (BehandlingÅrsakType.UTTALELSE_FRA_BRUKER.equals(it.getÅrsak()) ||
            BehandlingÅrsakType.RE_KONTROLL_REGISTER_INNTEKT.equals(it.getÅrsak()) ||
            BehandlingÅrsakType.RE_RAPPORTERING_INNTEKT.equals(it.getÅrsak()) ||
            BehandlingÅrsakType.årsakerForInnhentingAvProgramperiode().contains(it.getÅrsak())) {
            return StartpunktType.VURDER_KOMPLETTHET;
        }
        return StartpunktType.START;
    }


}
