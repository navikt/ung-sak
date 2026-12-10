package no.nav.ung.sak.etterlysning;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktType;
import no.nav.ung.kodeverk.historikk.HistorikkAktør;
import no.nav.ung.kodeverk.varsel.EtterlysningType;
import no.nav.ung.sak.behandlingskontroll.BehandlingskontrollTjeneste;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.aksjonspunkt.Aksjonspunkt;
import no.nav.ung.sak.behandlingslager.behandling.historikk.Historikkinnslag;
import no.nav.ung.sak.behandlingslager.behandling.historikk.HistorikkinnslagLinjeBuilder;
import no.nav.ung.sak.behandlingslager.behandling.historikk.HistorikkinnslagRepository;
import no.nav.ung.sak.behandlingslager.etterlysning.Etterlysning;
import no.nav.ung.sak.behandlingslager.etterlysning.EtterlysningRepository;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class VilkårsavklaringPåVentTjeneste {

    private EtterlysningRepository etterlysningRepository;
    private BehandlingskontrollTjeneste behandlingskontrollTjeneste;
    private HistorikkinnslagRepository historikkinnslagRepository;

    VilkårsavklaringPåVentTjeneste() {
        // CDI
    }

    @Inject
    public VilkårsavklaringPåVentTjeneste(EtterlysningRepository etterlysningRepository,
                                          BehandlingskontrollTjeneste behandlingskontrollTjeneste,
                                          HistorikkinnslagRepository historikkinnslagRepository) {
        this.etterlysningRepository = etterlysningRepository;
        this.behandlingskontrollTjeneste = behandlingskontrollTjeneste;
        this.historikkinnslagRepository = historikkinnslagRepository;
    }

    public boolean kanÅpnes(Behandling behandling) {
        return finnFaktaaksjonspunktSomKanÅpnes(behandling).isPresent();
    }

    public void åpne(Behandling behandling) {
        var faktaaksjonspunkt = finnFaktaaksjonspunktSomKanÅpnes(behandling)
            .orElseThrow(() -> new IllegalStateException("Behandling " + behandling.getId() + " venter ikke på svar på en vilkårsavklaring som kan åpnes"));

        var kontekst = behandlingskontrollTjeneste.initBehandlingskontroll(behandling);
        behandlingskontrollTjeneste.taBehandlingAvVentSetAlleAutopunktUtført(behandling, kontekst);
        behandlingskontrollTjeneste.lagreAksjonspunkterReåpnet(kontekst, List.of(faktaaksjonspunkt), false);
        behandlingskontrollTjeneste.behandlingTilbakeføringTilTidligsteAksjonspunkt(kontekst, List.of(faktaaksjonspunkt.getAksjonspunktDefinisjon().getKode()));
        lagHistorikkinnslag(behandling, faktaaksjonspunkt);
    }

    public void lukkÅpentFaktaaksjonspunkt(Behandling behandling, EtterlysningType etterlysningType) {
        etterlysningType.tilFaktaaksjonspunkt()
            .flatMap(definisjon -> behandling.getAksjonspunktForHvisFinnes(definisjon.getKode()))
            .filter(Aksjonspunkt::erÅpentAksjonspunkt)
            .ifPresent(faktaaksjonspunkt -> {
                var kontekst = behandlingskontrollTjeneste.initBehandlingskontroll(behandling);
                // Brukeren har svart på etterlysningen tilhørende den opprinnelige faktaavklaringen gjort med aksjonspunktet.
                // Det midlertidige opprettede aksjonspunktet lukkes dermed med status FERDIG istedenfor AVBRUTT for å bevare historikken.
                behandlingskontrollTjeneste.lagreAksjonspunkterUtført(
                    kontekst,
                    faktaaksjonspunkt.getBehandlingStegFunnet(),
                    faktaaksjonspunkt,
                    faktaaksjonspunkt.getBegrunnelse());
            });
    }

    private Optional<Aksjonspunkt> finnFaktaaksjonspunktSomKanÅpnes(Behandling behandling) {
        if (!behandling.isBehandlingPåVent()) {
            return Optional.empty();
        }
        var åpneAutopunkter = behandling.getÅpneAksjonspunkter(AksjonspunktType.AUTOPUNKT);
        if (åpneAutopunkter.size() != 1) {
            return Optional.empty();
        }
        var ventepunkt = åpneAutopunkter.getFirst().getAksjonspunktDefinisjon();
        return etterlysningRepository.hentEtterlysningerSomVenterPåSvar(behandling.getId()).stream()
            .map(Etterlysning::getType)
            .filter(type -> type.tilFaktaaksjonspunkt().isPresent() && type.tilAutopunktDefinisjon() == ventepunkt)
            .findFirst()
            .flatMap(EtterlysningType::tilFaktaaksjonspunkt)
            .flatMap(definisjon -> behandling.getAksjonspunktForHvisFinnes(definisjon.getKode()))
            .filter(Aksjonspunkt::erUtført);
    }

    private void lagHistorikkinnslag(Behandling behandling, Aksjonspunkt faktaaksjonspunkt) {
        historikkinnslagRepository.lagre(new Historikkinnslag.Builder()
            .medBehandlingId(behandling.getId())
            .medFagsakId(behandling.getFagsakId())
            .medAktør(HistorikkAktør.SAKSBEHANDLER)
            .medTittel(faktaaksjonspunkt.getAksjonspunktDefinisjon().getSkjermlenkeType())
            .medLinjer(List.of(HistorikkinnslagLinjeBuilder.plainTekstLinje(
                "Behandlingen er tatt av vent, og vilkårsavklaring og varsel er åpnet for endring.")))
            .build());
    }
}
