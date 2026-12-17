package no.nav.ung.sak.etterlysning;

import no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon;
import no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktType;
import no.nav.ung.kodeverk.varsel.EtterlysningType;
import no.nav.ung.sak.behandlingskontroll.BehandlingskontrollTjeneste;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.aksjonspunkt.Aksjonspunkt;
import no.nav.ung.sak.behandlingslager.behandling.historikk.HistorikkinnslagRepository;
import no.nav.ung.sak.behandlingslager.etterlysning.Etterlysning;
import no.nav.ung.sak.behandlingslager.etterlysning.EtterlysningRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class VilkårsavklaringPåVentTjenesteTest {

    private static final long BEHANDLING_ID = 1L;

    private final EtterlysningRepository etterlysningRepository = mock(EtterlysningRepository.class);
    private final BehandlingskontrollTjeneste behandlingskontrollTjeneste = mock(BehandlingskontrollTjeneste.class);
    private final HistorikkinnslagRepository historikkinnslagRepository = mock(HistorikkinnslagRepository.class);
    private final Behandling behandling = mock(Behandling.class);
    private final VilkårsavklaringPåVentTjeneste tjeneste = new VilkårsavklaringPåVentTjeneste(etterlysningRepository, behandlingskontrollTjeneste, historikkinnslagRepository);

    private Aksjonspunkt faktaaksjonspunkt;

    @BeforeEach
    void setUp() {
        when(behandling.getId()).thenReturn(BEHANDLING_ID);
        when(behandling.isBehandlingPåVent()).thenReturn(true);
        faktaaksjonspunkt = medUtførtFaktaaksjonspunkt(AksjonspunktDefinisjon.VURDER_FAKTA_OM_BISTAND);
        medÅpneAutopunkter(AksjonspunktDefinisjon.AUTO_SATT_PÅ_VENT_ETTERLYST_BISTANDUTTALELSE);
        medEtterlysningerSomVenterPåSvar(EtterlysningType.UTTALELSE_BISTAND);
    }

    @Test
    void kan_åpne_vilkårsavklaring_som_behandlingen_venter_på_svar_for() {
        assertThat(tjeneste.kanÅpnes(behandling)).isTrue();
    }

    @Test
    void kan_ikke_åpne_når_behandlingen_ikke_er_på_vent() {
        when(behandling.isBehandlingPåVent()).thenReturn(false);

        assertThat(tjeneste.kanÅpnes(behandling)).isFalse();
    }

    @Test
    void kan_ikke_åpne_når_behandlingen_venter_på_flere_autopunkter() {
        medÅpneAutopunkter(AksjonspunktDefinisjon.AUTO_SATT_PÅ_VENT_ETTERLYST_BISTANDUTTALELSE,
            AksjonspunktDefinisjon.AUTO_SATT_PÅ_VENT_ETTERLYST_BOSTEDUTTALELSE);

        assertThat(tjeneste.kanÅpnes(behandling)).isFalse();
    }

    @Test
    void kan_ikke_åpne_når_behandlingen_venter_på_annet_autopunkt() {
        medÅpneAutopunkter(AksjonspunktDefinisjon.AUTO_SATT_PÅ_VENT_ETTERLYST_BOSTEDUTTALELSE);

        assertThat(tjeneste.kanÅpnes(behandling)).isFalse();
    }

    @Test
    void kan_ikke_åpne_når_behandlingen_venter_på_svar_uten_faktaaksjonspunkt() {
        medÅpneAutopunkter(AksjonspunktDefinisjon.AUTO_SATT_PÅ_VENT_ETTERLYST_INNTEKTUTTALELSE);
        medEtterlysningerSomVenterPåSvar(EtterlysningType.UTTALELSE_KONTROLL_INNTEKT);

        assertThat(tjeneste.kanÅpnes(behandling)).isFalse();
    }

    @Test
    void kan_ikke_åpne_uten_etterlysning_som_venter_på_svar() {
        medEtterlysningerSomVenterPåSvar();

        assertThat(tjeneste.kanÅpnes(behandling)).isFalse();
    }

    @Test
    void kan_ikke_åpne_når_faktaaksjonspunktet_ikke_er_utført() {
        when(faktaaksjonspunkt.erUtført()).thenReturn(false);

        assertThat(tjeneste.kanÅpnes(behandling)).isFalse();
    }

    @Test
    void åpne_feiler_når_vilkårsavklaringen_ikke_kan_åpnes() {
        when(behandling.isBehandlingPåVent()).thenReturn(false);

        assertThatThrownBy(() -> tjeneste.åpne(behandling)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(behandlingskontrollTjeneste, historikkinnslagRepository);
    }

    @Test
    void lukking_endrer_ingenting_når_det_ikke_finnes_åpent_faktaaksjonspunkt_for_etterlysningen() {
        tjeneste.lukkÅpentFaktaaksjonspunkt(behandling, EtterlysningType.UTTALELSE_BISTAND);

        when(faktaaksjonspunkt.erÅpentAksjonspunkt()).thenReturn(true);
        tjeneste.lukkÅpentFaktaaksjonspunkt(behandling, EtterlysningType.UTTALELSE_KONTROLL_INNTEKT);

        verifyNoInteractions(behandlingskontrollTjeneste);
    }

    private Aksjonspunkt medUtførtFaktaaksjonspunkt(AksjonspunktDefinisjon definisjon) {
        var aksjonspunkt = mock(Aksjonspunkt.class);
        when(aksjonspunkt.getAksjonspunktDefinisjon()).thenReturn(definisjon);
        when(aksjonspunkt.erUtført()).thenReturn(true);
        when(behandling.getAksjonspunktForHvisFinnes(definisjon.getKode())).thenReturn(Optional.of(aksjonspunkt));
        return aksjonspunkt;
    }

    private void medÅpneAutopunkter(AksjonspunktDefinisjon... definisjoner) {
        var autopunkter = Arrays.stream(definisjoner).map(definisjon -> {
            var aksjonspunkt = mock(Aksjonspunkt.class);
            when(aksjonspunkt.getAksjonspunktDefinisjon()).thenReturn(definisjon);
            return aksjonspunkt;
        }).toList();
        when(behandling.getÅpneAksjonspunkter(AksjonspunktType.AUTOPUNKT)).thenReturn(autopunkter);
    }

    private void medEtterlysningerSomVenterPåSvar(EtterlysningType... typer) {
        var etterlysninger = Arrays.stream(typer).map(type -> {
            var etterlysning = mock(Etterlysning.class);
            when(etterlysning.getType()).thenReturn(type);
            return etterlysning;
        }).toList();
        when(etterlysningRepository.hentEtterlysningerSomVenterPåSvar(BEHANDLING_ID)).thenReturn(etterlysninger);
    }
}
