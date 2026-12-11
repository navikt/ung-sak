package no.nav.ung.sak.behandling.revurdering.inntektskontroll;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.fpsak.tidsserie.LocalDateInterval;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.vilkår.Utfall;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakRepository;
import no.nav.ung.sak.behandlingslager.tilkjentytelse.TilkjentYtelseRepository;
import no.nav.ung.sak.kontrakt.vilkår.VilkårUtfallSamlet;
import no.nav.ung.sak.kontroll.RelevanteKontrollperioderUtleder;
import no.nav.ung.sak.vilkår.VilkårTjeneste;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@ApplicationScoped
public class FinnSakerForInntektkontroll {

    private static final Logger LOG = LoggerFactory.getLogger(FinnSakerForInntektkontroll.class);
    private static final Set<FagsakYtelseType> STØTTEDE_YTELSE_TYPER = Set.of(FagsakYtelseType.UNGDOMSYTELSE, FagsakYtelseType.AKTIVITETSPENGER);

    private FagsakRepository fagsakRepository;
    private BehandlingRepository behandlingRepository;
    private VilkårTjeneste vilkårTjeneste;
    private TilkjentYtelseRepository tilkjentYtelseRepository;
    private RelevanteKontrollperioderUtleder relevanteKontrollperioderUtleder;

    FinnSakerForInntektkontroll() {
    }

    @Inject
    public FinnSakerForInntektkontroll(BehandlingRepository behandlingRepository,
                                       FagsakRepository fagsakRepository,
                                       VilkårTjeneste vilkårTjeneste,
                                       TilkjentYtelseRepository tilkjentYtelseRepository,
                                       RelevanteKontrollperioderUtleder relevanteKontrollperioderUtleder) {
        this.fagsakRepository = fagsakRepository;
        this.behandlingRepository = behandlingRepository;
        this.vilkårTjeneste = vilkårTjeneste;
        this.tilkjentYtelseRepository = tilkjentYtelseRepository;
        this.relevanteKontrollperioderUtleder = relevanteKontrollperioderUtleder;
    }

    List<Fagsak> finnFagsaker(LocalDate fom, LocalDate tom) {
        var fagsaker = fagsakRepository.hentAlleFagsakerSomOverlapper(fom, tom, STØTTEDE_YTELSE_TYPER);
        return fagsaker.stream()
            .map(Fagsak::getId)
            .map(this::hentRelevantBehandling)
            .flatMap(Optional::stream)
            .filter(behandling -> !erAlleredeMarkertForKontroll(behandling, fom, tom))
            .filter(behandling -> !harIkkePeriodeSomGirInntektskontroll(behandling, fom, tom))
            .filter(behandling -> !harIngenInnvilgetEllerIkkeVurderteVilkår(behandling, fom, tom))
            .filter(behandling -> !harUtførtKontroll(behandling, fom, tom))
            .map(Behandling::getFagsak)
            .toList();
    }

    public List<IngenKontrollÅrsak> finnÅrsakerTilIngenKontroll(LocalDate fom, LocalDate tom, long fagsakId) {
        Optional<Behandling> relevantBehandling = hentRelevantBehandling(fagsakId);

        if (relevantBehandling.isEmpty()) {
            return List.of(IngenKontrollÅrsak.INGEN_RELEVANT_BEHANDLING);
        }


        /* Filtrere ut behandlinger som skal ha inntektskontroll:
            - Har ikke allerede opprettet trigger for inntektskontroll
            - Har ytelsesperiode som krever inntektskontroll
            - Har innvilget vilker eller vilkår som er til vurdering
            - Har ikke avslått uttak, men kan ha uttak som er til vurdering
            - Har ikke utført kontroll for perioden tidligere
         */

        List<IngenKontrollÅrsak> resultat = new ArrayList<>();
        if (erAlleredeMarkertForKontroll(relevantBehandling.get(), fom, tom)) {
            resultat.add(IngenKontrollÅrsak.MARKERT_FOR_KONTROLL);
        }
        if (harIkkePeriodeSomGirInntektskontroll(relevantBehandling.get(), fom, tom)) {
            resultat.add(IngenKontrollÅrsak.INGEN_RELEVANT_PERIODE);
        }
        if (harIngenInnvilgetEllerIkkeVurderteVilkår(relevantBehandling.get(), fom, tom)) {
            resultat.add(IngenKontrollÅrsak.AVSLÅTT_VILKÅR);
        }
        if (harUtførtKontroll(relevantBehandling.get(), fom, tom)) {
            resultat.add(IngenKontrollÅrsak.GJENNOMFØRT_KONTROLL);
        }

        return resultat;
    }

    private boolean harIngenInnvilgetEllerIkkeVurderteVilkår(Behandling behandling, LocalDate fom, LocalDate tom) {
        var samletResultat = vilkårTjeneste.samletVilkårsresultat(behandling.getId()).intersection(new LocalDateInterval(fom, tom));
        if (samletResultat.isEmpty()) {
            // Ingen vilkår har blitt vurdert, dette gir kontroll
            return false;
        }
        var harMinstEttVilkårSomIkkeErVurdert = samletResultat.segmenter().stream().anyMatch(segment -> segment.getValue().getSamletUtfall().equals(Utfall.IKKE_VURDERT));
        if (harMinstEttVilkårSomIkkeErVurdert) {
            //behandling som ikke har fått behandlet vilkår
            LOG.warn("Behandling {} for Fagsak {} har ikke vilkår vurdert i perioden, oppretter likevel kontroll av inntekt", behandling.getId(), behandling.getFagsak().getId());
            return false;
        }
        // Sjekker avslått eller ikke-relevant
        return !erInnvilget(samletResultat);
    }

    private static boolean erInnvilget(LocalDateTimeline<VilkårUtfallSamlet> samletResultat) {
        return samletResultat.segmenter().stream().anyMatch(segment -> segment.getValue().getSamletUtfall().equals(Utfall.OPPFYLT));
    }

    private boolean harIkkePeriodeSomGirInntektskontroll(Behandling behandling, LocalDate fom, LocalDate tom) {
        var relevantePerioderForKontroll = relevanteKontrollperioderUtleder.utledPerioderRelevantForKontrollAvInntekt(behandling.getId());
        return relevantePerioderForKontroll.intersection(new LocalDateInterval(fom, tom)).isEmpty();
    }

    private boolean erAlleredeMarkertForKontroll(Behandling behandling, LocalDate fom, LocalDate tom) {
        return !relevanteKontrollperioderUtleder.utledPerioderForKontrollAvInntekt(behandling.getId()).intersection(new LocalDateInterval(fom, tom)).isEmpty();
    }

    private boolean harUtførtKontroll(Behandling behandling, LocalDate fom, LocalDate tom) {
        var kontrollertInntektTidslinje = tilkjentYtelseRepository.hentKontrollerInntektTidslinje(behandling.getId());
        return !kontrollertInntektTidslinje.intersection(new LocalDateInterval(fom, tom)).isEmpty();
    }

    private Optional<Behandling> hentRelevantBehandling(Long fagsakId) {
        var siste = behandlingRepository.hentSisteYtelsesBehandlingForFagsakId(fagsakId);
        if (siste.isEmpty() || !siste.get().isBehandlingHenlagt()) {
            return siste;
        }
        // Siste behandling er henlagt — bruk siste vedtatte (ikke-henlagte) behandling for sjekker.
        // Fagsaker uten noen vedtatt behandling ekskluderes, da det ikke finnes noe å revurdere.
        return behandlingRepository.finnSisteAvsluttedeIkkeHenlagteYtelsebehandling(fagsakId);
    }


}
