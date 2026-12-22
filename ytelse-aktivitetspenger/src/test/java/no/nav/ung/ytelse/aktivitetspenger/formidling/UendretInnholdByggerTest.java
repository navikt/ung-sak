package no.nav.ung.ytelse.aktivitetspenger.formidling;

import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.ung.kodeverk.behandling.BehandlingDel;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.formidling.TemplateType;
import no.nav.ung.kodeverk.vilkår.*;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.formidling.GenerertBrev;
import no.nav.ung.sak.trigger.Trigger;
import no.nav.ung.sak.typer.Periode;
import no.nav.ung.ytelse.aktivitetspenger.formidling.scenarioer.AktivitetspengerRevurderingTestOppsett;
import no.nav.ung.ytelse.aktivitetspenger.formidling.scenarioer.AktivitetspengerUendretScenarioer;
import no.nav.ung.ytelse.aktivitetspenger.testdata.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import static no.nav.ung.ytelse.aktivitetspenger.formidling.HtmlAssert.assertThatHtml;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UendretInnholdByggerTest extends AbstractAktivitetspengerVedtaksbrevInnholdByggerTest {

    private static final LocalDate FOM = LocalDate.of(2025, 8, 1);
    private static final String FRITEKST = "Du får likevel aktivitetspenger fordi vilkåret fortsatt er oppfylt.";

    UendretInnholdByggerTest() {
        super(1, "Nav har ikke endret aktivitetspengene dine");
    }

    @DisplayName("Uendret vedtak etter at bruker ble varslet om mulig opphør pga bosted, men vilkåret er fortsatt oppfylt")
    @Test
    void uendretEtterVarsletOpphør() {
        var scenario = AktivitetspengerUendretScenarioer.uendretScenario(
            FOM,
            BostedsAvklaringTestData.opphør(vurdertPeriode(FOM), BostedsvilkårIkkeOppfyltÅrsak.IKKE_BOSATTADRESSE_I_TRONDHEIM),
            FRITEKST
        );

        var generertBrev = genererVedtaksbrev(lagUendretScenario(scenario).getId());

        assertUendretBrev(generertBrev);
        assertThatHtml(generertBrev.dokument().html())
            .asPlainTextContains(VedtaksbrevVerifikasjon.HILSEN_NAV_KONTOR);
    }

    @DisplayName("Uendret vedtak etter at bruker ble varslet om mulig avslag pga bosted, men vilkåret er fortsatt oppfylt")
    @Test
    void uendretEtterVarsletAvslag() {
        var scenario = AktivitetspengerUendretScenarioer.uendretScenario(
            FOM,
            BostedsAvklaringTestData.avslag(vurdertPeriode(FOM), BostedsvilkårIkkeOppfyltÅrsak.IKKE_BOSATTADRESSE_I_TRONDHEIM),
            FRITEKST
        );

        assertUendretBrev(genererVedtaksbrev(lagUendretScenario(scenario).getId()));
    }

    @DisplayName("Uendret vedtak etter at bruker ble varslet om mulig opphør pga andre livsoppholdsytelser")
    @Test
    void uendretEtterVarsletOpphørLivsopphold() {
        var scenario = AktivitetspengerUendretScenarioer.uendretLivsoppholdScenario(
            FOM,
            VilkårsavklaringTestData.opphør(vurdertPeriode(FOM),
                AndreLivsoppholdsytelserIkkeOppfyltÅrsak.MOTTAR_DAGPENGER,
                AndreLivsoppholdsytelserAvklaringKildeType.NAV),
            FRITEKST
        );

        assertUendretBrev(genererVedtaksbrev(lagUendretScenario(scenario).getId()));
    }

    @DisplayName("Uendret vedtak etter at bruker ble varslet om mulig opphør pga bistandsvilkåret")
    @Test
    void uendretEtterVarsletOpphørBistand() {
        var scenario = AktivitetspengerUendretScenarioer.uendretBistandScenario(
            FOM,
            VilkårsavklaringTestData.opphør(vurdertPeriode(FOM),
                BistandsvilkårIkkeOppfyltÅrsak.KOMMET_I_ARBEID,
                BistandsavklaringKildeType.BRUKER),
            FRITEKST
        );

        assertUendretBrev(genererVedtaksbrev(lagUendretScenario(scenario).getId()));
    }

    @DisplayName("Uendret vedtak etter revurdering av forutgående medlemskap der bruker fortsatt er medlem")
    @Test
    void uendretForutgåendeMedlemskap() {
        var scenario = AktivitetspengerUendretScenarioer.uendretForutgåendeMedlemskapBuilder(FOM).build();

        var generertBrev = genererVedtaksbrev(lagUendretScenario(scenario).getId());

        assertUendretBrevUtenFritekst(generertBrev);
        assertThatHtml(generertBrev.dokument().html())
            .asPlainTextContains(VedtaksbrevVerifikasjon.HILSEN_NAV_KONTOR);
    }

    @DisplayName("Uendret vedtak kan være uten fritekst fra saksbehandler")
    @Test
    void uendretUtenFritekst() {
        var scenario = AktivitetspengerUendretScenarioer.uendretScenario(
            FOM,
            BostedsAvklaringTestData.opphør(vurdertPeriode(FOM), BostedsvilkårIkkeOppfyltÅrsak.IKKE_BOSATTADRESSE_I_TRONDHEIM),
            null
        );

        assertUendretBrevUtenFritekst(genererVedtaksbrev(lagUendretScenario(scenario).getId()));
    }

    @DisplayName("Uendret vedtak feiler når vilkårsavklaringer har ulik fritekst")
    @Test
    void uendretMedFlereVilkårsavklaringerMedFritekst() {
        var periode = vurdertPeriode(FOM);
        var scenario = AktivitetspengerUendretScenarioer.uendretScenarioBuilder(
                FOM,
                BostedsAvklaringTestData.opphør(periode, BostedsvilkårIkkeOppfyltÅrsak.IKKE_BOSATTADRESSE_I_TRONDHEIM),
                FRITEKST
            )
            .medInngangsvilkårVurderinger(InngangsvilkårVurderingTestData.builder()
                .medBostedsvilkårResultat(periode, true, null, FRITEKST)
                .medBistandsvilkårResultat(periode, true, null, "Du har fortsatt behov for hjelp fra Nav.")
                .build())
            .medVilkår(VilkårType.BISTANDSVILKÅR, new LocalDateTimeline<>(
                periode.getFom(), periode.getTom(), VilkårUtfall.oppfylt()))
            .medVilkårsavklaringer(VilkårType.BISTANDSVILKÅR, List.of(VilkårsavklaringTestData.opphør(
                periode,
                BistandsvilkårIkkeOppfyltÅrsak.KOMMET_I_ARBEID,
                BistandsavklaringKildeType.BRUKER)))
            .medTriggere(Set.of(
                new Trigger(BehandlingÅrsakType.ENDRET_BOSTED, DatoIntervallEntitet.fraOgMedTilOgMed(periode.getFom(), periode.getTom())),
                new Trigger(BehandlingÅrsakType.ENDRET_BISTANDSBEHOV, DatoIntervallEntitet.fraOgMedTilOgMed(periode.getFom(), periode.getTom()))))
            .build();

        assertThatThrownBy(() -> genererVedtaksbrev(lagUendretScenario(scenario).getId()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("forventer kun én fritekst fra vilkårsavklaringene");
    }

    @DisplayName("Fritekst i uendret vedtak støtter markdown")
    @Test
    void uendretMedMarkdownFritekst() {
        var fritekst = "**Viktig:**\n\n- Du oppfyller fortsatt bostedsvilkåret.";
        var scenario = AktivitetspengerUendretScenarioer.uendretScenario(
            FOM,
            BostedsAvklaringTestData.opphør(vurdertPeriode(FOM), BostedsvilkårIkkeOppfyltÅrsak.IKKE_BOSATTADRESSE_I_TRONDHEIM),
            fritekst
        );

        var generertBrev = genererVedtaksbrev(lagUendretScenario(scenario).getId());

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<strong>Viktig:</strong>",
                "<ul>",
                "<li>Du oppfyller fortsatt bostedsvilkåret.</li>"
            );
    }

    @DisplayName("Maksdato er siste dag før en avkortet periode")
    @Test
    void uendretMedAvkortetHale() {
        var avkortetFom = FOM.plusMonths(6);
        var scenario = AktivitetspengerUendretScenarioer.uendretBistandMedAvkortetHale(
            FOM,
            VilkårsavklaringTestData.opphør(vurdertPeriode(FOM),
                BistandsvilkårIkkeOppfyltÅrsak.KOMMET_I_ARBEID,
                BistandsavklaringKildeType.BRUKER),
            avkortetFom,
            FRITEKST
        );

        assertUendretBrev(genererVedtaksbrev(lagUendretScenario(scenario).getId()));
    }

    @DisplayName("Maksdato er slutten av den innvilgede perioden, også når den er etter perioden til vurdering")
    @Test
    void uendretMedKortVurderingsperiode() {
        var scenario = AktivitetspengerUendretScenarioer.uendretBistandMedKortVurderingsperiode(
            FOM,
            VilkårsavklaringTestData.opphør(kortVurdertPeriode(FOM),
                BistandsvilkårIkkeOppfyltÅrsak.KOMMET_I_ARBEID,
                BistandsavklaringKildeType.BRUKER),
            FRITEKST
        );

        assertUendretBrev(genererVedtaksbrev(lagUendretScenario(scenario).getId()));
    }

    @DisplayName("Maksdato er siste dag før en avkortet periode som er etter perioden til vurdering")
    @Test
    void uendretMedKortVurderingsperiodeOgAvkortetHale() {
        var avkortetFom = FOM.plusMonths(9);
        var scenario = AktivitetspengerUendretScenarioer.uendretBistandMedKortVurderingsperiodeOgAvkortetHale(
            FOM,
            VilkårsavklaringTestData.opphør(kortVurdertPeriode(FOM),
                BistandsvilkårIkkeOppfyltÅrsak.KOMMET_I_ARBEID,
                BistandsavklaringKildeType.BRUKER),
            avkortetFom,
            FRITEKST
        );

        assertUendretBrev(genererVedtaksbrev(lagUendretScenario(scenario).getId()));
    }

    private static void assertUendretBrev(GenerertBrev generertBrev) {
        assertUendretBrev(generertBrev, FRITEKST);
    }

    private static void assertUendretBrevUtenFritekst(GenerertBrev generertBrev) {
        assertUendretBrev(generertBrev, null);
        assertThatHtml(generertBrev.dokument().html())
            .asPlainTextNotContains("Hvorfor får du fortsatt aktivitetspenger?");
    }

    private static void assertUendretBrev(GenerertBrev generertBrev, String fritekst) {
        var forventet = Stream.of(
                "<h1>Nav har ikke endret aktivitetspengene dine</h1>",
                "<p>Vi har vurdert saken din og kommet frem til at du fyller vilkårene og fortsatt får aktivitetspenger.</p>",
                fritekst,
                "<span class=\"ikke-bryt\">§§ 2–8</span>.</p>",
                "<h2>Du må melde fra om endringer</h2>")
            .filter(Objects::nonNull)
            .toArray(String[]::new);
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_UENDRET);
        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(forventet)
            .asPlainTextNotContains("arbeidsinntekt");
    }

    // Uendret-brevet krever en originalbehandling å sammenligne resultatet mot, så scenarioet bygges som en revurdering.
    private Behandling lagUendretScenario(AktivitetspengerTestScenario scenario) {
        return AktivitetspengerRevurderingTestOppsett.lagRevurdering(repositories, scenario, scenario, BehandlingDel.NAV_KONTOR);
    }

    private static Periode vurdertPeriode(LocalDate fom) {
        var tom = fom.plusWeeks(52).minusDays(1);
        return new Periode(fom.plusMonths(3), tom);
    }

    private static Periode kortVurdertPeriode(LocalDate fom) {
        return new Periode(fom.plusMonths(3), fom.plusMonths(6).minusDays(1));
    }

    @Override
    protected Behandling lagScenarioForFellesTester() {
        var scenario = AktivitetspengerUendretScenarioer.uendretScenario(
            FOM,
            BostedsAvklaringTestData.opphør(vurdertPeriode(FOM), BostedsvilkårIkkeOppfyltÅrsak.IKKE_BOSATTADRESSE_I_TRONDHEIM),
            FRITEKST
        );
        return lagUendretScenario(scenario);
    }
}
