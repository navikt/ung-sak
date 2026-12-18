package no.nav.ung.ytelse.aktivitetspenger.beregning;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.fpsak.tidsserie.LocalDateInterval;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.ung.kodeverk.behandling.BehandlingStegType;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.vilkår.Utfall;
import no.nav.ung.sak.behandling.BehandlingReferanse;
import no.nav.ung.sak.behandlingskontroll.*;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.MaksDagerMellomKantIKantVurderer;
import no.nav.ung.sak.domene.person.personopplysning.BasisPersonopplysningTjeneste;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.domene.typer.tid.KantIKantVurderer;
import no.nav.ung.sak.domene.typer.tid.TidslinjeUtil;
import no.nav.ung.sak.kontrakt.vilkår.VilkårUtfallSamlet;
import no.nav.ung.sak.vilkår.VilkårTjeneste;
import no.nav.ung.ytelse.aktivitetspenger.beregning.barnetillegg.BeregnDagsatsInput;
import no.nav.ung.ytelse.aktivitetspenger.beregning.beste.BeregningStegTjeneste;
import no.nav.ung.ytelse.aktivitetspenger.beregning.minstesats.AktivitetspengerBeregnSats;

import java.time.LocalDate;
import java.util.NavigableSet;
import java.util.TreeSet;
import java.util.stream.Collectors;

@ApplicationScoped
@BehandlingStegRef(BehandlingStegType.AKTIVITETSPENGER_BEREGNING)
@FagsakYtelseTypeRef(FagsakYtelseType.AKTIVITETSPENGER)
@BehandlingTypeRef
public class AktivitetspengerBeregningSteg implements BehandlingSteg {


    private static final int ANTALL_UKER_NYTT_SKJÆRINGSTIDSPUNKT = 52;
    private static final KantIKantVurderer MAKS_HULL_FOR_SAMME_GRUNNLAG = new MaksDagerMellomKantIKantVurderer(ANTALL_UKER_NYTT_SKJÆRINGSTIDSPUNKT * 7 - 1);

    private BasisPersonopplysningTjeneste personopplysningTjeneste;
    private BehandlingRepository behandlingRepository;
    private AktivitetspengerGrunnlagRepository aktivitetspengerGrunnlagRepository;
    private VilkårTjeneste vilkårTjeneste;
    private BeregningStegTjeneste beregningStegTjeneste;

    AktivitetspengerBeregningSteg() {
    }

    @Inject
    public AktivitetspengerBeregningSteg(BasisPersonopplysningTjeneste personopplysningTjeneste,
                                         BehandlingRepository behandlingRepository,
                                         AktivitetspengerGrunnlagRepository aktivitetspengerGrunnlagRepository,
                                         VilkårTjeneste vilkårTjeneste,
                                         BeregningStegTjeneste beregningStegTjeneste) {
        this.personopplysningTjeneste = personopplysningTjeneste;
        this.behandlingRepository = behandlingRepository;
        this.aktivitetspengerGrunnlagRepository = aktivitetspengerGrunnlagRepository;
        this.vilkårTjeneste = vilkårTjeneste;
        this.beregningStegTjeneste = beregningStegTjeneste;
    }


    @Override
    public BehandleStegResultat utførSteg(BehandlingskontrollKontekst kontekst) {
        var samletResultat = vilkårTjeneste.samletVilkårsresultat(kontekst.getBehandlingId());
        validerKunVurdertePerioder(samletResultat);

        var oppfyltVilkårTidslinje = samletResultat.filterValue(v -> v.getSamletUtfall().equals(Utfall.OPPFYLT)).mapValue(it -> true);
        if (oppfyltVilkårTidslinje.isEmpty()) {
            aktivitetspengerGrunnlagRepository.deaktiverGrunnlag(kontekst.getBehandlingId());
            return BehandleStegResultat.utførtUtenAksjonspunkter();
        }

        var behandling = behandlingRepository.hentBehandling(kontekst.getBehandlingId());

        var nyeSkjæringstidspunkter = utledSkjæringstidspunkter(oppfyltVilkårTidslinje);
        var gjenværendeSkjæringstidspunkter = aktivitetspengerGrunnlagRepository.ryddMotSkjæringstidspunkterOgReturnerGjenværende(behandling.getId(), nyeSkjæringstidspunkter);

        nyeSkjæringstidspunkter.stream()
            .filter(skjæringstidspunkt -> !gjenværendeSkjæringstidspunkter.contains(skjæringstidspunkt))
            .forEach(skjæringstidspunkt -> {
                var beregningsgrunnlag = beregningStegTjeneste.utførBesteberegning(behandling.getId(), skjæringstidspunkt);
                aktivitetspengerGrunnlagRepository.lagreBeregningsgrunnlag(behandling.getId(), beregningsgrunnlag);
            });

        var beregnDagsatsInput = lagInput(behandling, oppfyltVilkårTidslinje);
        var satsTidslinje = AktivitetspengerBeregnSats.beregnSats(beregnDagsatsInput);
        aktivitetspengerGrunnlagRepository.lagre(behandling.getId(), satsTidslinje);

        return BehandleStegResultat.utførtUtenAksjonspunkter();
    }

    static NavigableSet<LocalDate> utledSkjæringstidspunkter(LocalDateTimeline<Boolean> oppfyltVilkårTidslinje) {
        var oppfyltePerioder = oppfyltVilkårTidslinje.getLocalDateIntervals().stream().map(DatoIntervallEntitet::fra).toList();
        return TidslinjeUtil.tilTidslinjeKomprimertMedMuligOverlapp(oppfyltePerioder, MAKS_HULL_FOR_SAMME_GRUNNLAG)
            .getLocalDateIntervals().stream()
            .map(LocalDateInterval::getFomDato)
            .collect(Collectors.toCollection(TreeSet::new));
    }

    private static void validerKunVurdertePerioder(LocalDateTimeline<VilkårUtfallSamlet> samletResultat) {
        var ikkeVurdertTidslinje = samletResultat.filterValue(v -> v.getSamletUtfall().equals(Utfall.IKKE_VURDERT)).mapValue(it -> true);

        if (!ikkeVurdertTidslinje.isEmpty()){
            throw new IllegalStateException("Fant segmenter som ikke var vurdert: " + ikkeVurdertTidslinje.getLocalDateIntervals());
        }
    }

    private BeregnDagsatsInput lagInput(Behandling behandling, LocalDateTimeline<Boolean> oppfyltVilkårTidslinje) {
        var behandlingReferanse = BehandlingReferanse.fra(behandling);
        var personopplysningerAggregat = personopplysningTjeneste.hentPersonopplysninger(behandlingReferanse);
        return new BeregnDagsatsInput(
            oppfyltVilkårTidslinje,
            personopplysningerAggregat.getSøker().getFødselsdato(),
            harProsesstriggerForBeregnHøySats(behandling),
            harHøySatsIOriginalBehandling(behandling),
            personopplysningerAggregat.utledBarnsFødselOgDødInformasjon()
        );
    }

    private boolean harHøySatsIOriginalBehandling(Behandling behandling) {
        return behandling.getOriginalBehandlingId()
            .flatMap(aktivitetspengerGrunnlagRepository::hentGrunnlag)
            .map(grunnlag -> grunnlag.getSatsperioder() != null &&
                grunnlag.getSatsperioder().harMinstEnPeriodeMedHøySats())
            .orElse(false);
    }

    private static boolean harProsesstriggerForBeregnHøySats(Behandling behandling) {
        return behandling.harBehandlingÅrsak(BehandlingÅrsakType.RE_TRIGGER_BEREGNING_HØY_SATS);
    }
}
