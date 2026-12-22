package no.nav.ung.ytelse.aktivitetspenger.formidling.vedtak;

import jakarta.enterprise.inject.Any;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.k9.felles.testutilities.cdi.CdiAwareExtension;
import no.nav.ung.kodeverk.behandling.BehandlingResultatType;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.dokument.DokumentMalType;
import no.nav.ung.kodeverk.vilkår.Avslagsårsak;
import no.nav.ung.kodeverk.vilkår.BostedsvilkårIkkeOppfyltÅrsak;
import no.nav.ung.kodeverk.vilkår.Utfall;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.tilkjentytelse.TilkjentYtelseVerdi;
import no.nav.ung.sak.db.util.JpaExtension;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.formidling.vedtak.regler.*;
import no.nav.ung.sak.trigger.Trigger;
import no.nav.ung.sak.typer.Periode;
import no.nav.ung.ytelse.aktivitetspenger.formidling.BrevTestUtils;
import no.nav.ung.ytelse.aktivitetspenger.formidling.innhold.FørstegangsInnvilgelseInnholdBygger;
import no.nav.ung.ytelse.aktivitetspenger.formidling.scenarioer.AktivitetspengerFørstegangsbehandlingScenarioer;
import no.nav.ung.ytelse.aktivitetspenger.formidling.scenarioer.AktivitetspengerOpphørScenarioer;
import no.nav.ung.ytelse.aktivitetspenger.formidling.scenarioer.AktivitetspengerRevurderingTestOppsett;
import no.nav.ung.ytelse.aktivitetspenger.formidling.scenarioer.AktivitetspengerUendretScenarioer;
import no.nav.ung.ytelse.aktivitetspenger.testdata.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(CdiAwareExtension.class)
@ExtendWith(JpaExtension.class)
class YtelseVedtaksbrevReglerTest {

    @Inject
    private EntityManager entityManager;

    @Inject
    @Any
    private YtelseVedtaksbrevRegler vedtaksbrevRegler;

    private AktivitetspengerTestRepositories repositories;

    private static final LocalDate FOM = LocalDate.of(2025, 8, 1);

    @BeforeEach
    void setup() {
        repositories = BrevTestUtils.lagAlleTestRepositories(entityManager);
    }


    @Test
    void skal_kun_gi_innvilgelsesbrev_ved_avkortet_bostedsvilkår() {
        var fom = LocalDate.of(2025, 8, 1);
        var tom = LocalDate.of(2025, 11, 30);
        var scenario = AktivitetspengerFørstegangsbehandlingScenarioer.innvilgetMedAvkortetVilkår(fom, tom, VilkårType.BOSTEDSVILKÅR);

        var behandling = lagBehandling(scenario);

        BehandlingVedtaksbrevResultat totalresultater = vedtaksbrevRegler.kjør(behandling.getId());

        assertThat(totalresultater.harBrev()).isTrue();
        assertThat(totalresultater.vedtaksbrevResultater()).hasSize(1);

        var vedtaksbrev = totalresultater.vedtaksbrevResultater().getFirst();
        assertThat(vedtaksbrev.dokumentMalType()).isEqualTo(DokumentMalType.INNVILGELSE_DOK);
        assertThat(vedtaksbrev.vedtaksbrevBygger()).isInstanceOf(FørstegangsInnvilgelseInnholdBygger.class);
    }

    @Test
    void skal_kun_gi_innvilgelsesbrev_ved_delvis_avslag() {
        var fom = LocalDate.of(2025, 8, 1);
        var tom = LocalDate.of(2025, 11, 30);
        var scenario = AktivitetspengerFørstegangsbehandlingScenarioer.innvilgetMedAvslåttVilkår(
            fom, tom, VilkårType.BOSTEDSVILKÅR, Avslagsårsak.YTELSE_IKKE_TILGJENGELIG_PÅ_BOSTED);

        var behandling = lagBehandling(scenario);

        BehandlingVedtaksbrevResultat totalresultater = vedtaksbrevRegler.kjør(behandling.getId());

        assertThat(totalresultater.harBrev()).isTrue();
        assertThat(totalresultater.vedtaksbrevResultater()).hasSize(1);

        var vedtaksbrev = totalresultater.vedtaksbrevResultater().getFirst();
        assertThat(vedtaksbrev.dokumentMalType()).isEqualTo(DokumentMalType.INNVILGELSE_DOK);
        assertThat(vedtaksbrev.vedtaksbrevBygger()).isInstanceOf(FørstegangsInnvilgelseInnholdBygger.class);
    }

    @Test
    void skal_gi_uendret_brev_når_avklart_vilkår_fortsatt_er_oppfylt_og_vedtaket_er_likt() {
        var scenario = uendretBostedScenario();
        var behandling = AktivitetspengerRevurderingTestOppsett.lagRevurdering(repositories, scenario, scenario);

        var totalresultater = vedtaksbrevRegler.kjør(behandling.getId());

        assertThat(malTyper(totalresultater)).containsExactly(DokumentMalType.INGEN_ENDRING);
    }

    @Test
    void skal_ikke_gi_uendret_brev_når_dagsatsen_har_endret_seg() {
        var scenario = uendretBostedScenario();
        var original = uendretBostedScenarioBuilder()
            .medTilkjentYtelse(medEndretDagsats(scenario.tilkjentYtelsePerioder(), BigDecimal.TEN))
            .build();
        var behandling = AktivitetspengerRevurderingTestOppsett.lagRevurdering(repositories, original, scenario);

        var totalresultater = vedtaksbrevRegler.kjør(behandling.getId());

        assertThat(malTyper(totalresultater)).doesNotContain(DokumentMalType.INGEN_ENDRING);
    }

    @Test
    void skal_ikke_gi_uendret_brev_uten_vilkårsavklaring() {
        var scenario = uendretBostedScenarioBuilder().medBostedsAvklaringer(List.of()).build();
        var behandling = AktivitetspengerRevurderingTestOppsett.lagRevurdering(repositories, scenario, scenario);

        var totalresultater = vedtaksbrevRegler.kjør(behandling.getId());

        assertThat(malTyper(totalresultater)).doesNotContain(DokumentMalType.INGEN_ENDRING);
    }

    @Test
    void skal_gi_avslagsbrev_og_ikke_uendret_brev_når_avslaget_er_likt_forrige_vedtak() {
        var scenario = AktivitetspengerOpphørScenarioer.opphørPgaBosted(FOM);
        var behandling = AktivitetspengerRevurderingTestOppsett.lagRevurdering(repositories, scenario, scenario);

        var totalresultater = vedtaksbrevRegler.kjør(behandling.getId());

        assertThat(malTyper(totalresultater)).containsExactly(DokumentMalType.OPPHØR_DOK);
    }

    @Test
    void skal_ikke_feile_når_et_vilkår_til_vurdering_ikke_er_vurdert() {
        var uendret = uendretBostedScenario();
        var scenario = uendretBostedScenarioBuilder()
            .medVilkår(VilkårType.BISTANDSVILKÅR, new LocalDateTimeline<>(FOM, FOM.plusWeeks(52).minusDays(1),
                new VilkårUtfall(Utfall.IKKE_VURDERT, null, null)))
            .build();
        var behandling = AktivitetspengerRevurderingTestOppsett.lagRevurdering(repositories, uendret, scenario);

        var totalresultater = vedtaksbrevRegler.kjør(behandling.getId());

        assertThat(malTyper(totalresultater)).doesNotContain(DokumentMalType.INGEN_ENDRING);
    }

    @Test
    void skal_gi_uendret_brev_når_forutgående_medlemskap_fortsatt_er_oppfylt_og_vedtaket_er_likt() {
        var scenario = AktivitetspengerUendretScenarioer.uendretForutgåendeMedlemskapBuilder(FOM).build();
        var behandling = AktivitetspengerRevurderingTestOppsett.lagRevurdering(repositories, scenario, scenario);

        var totalresultater = vedtaksbrevRegler.kjør(behandling.getId());

        assertThat(malTyper(totalresultater)).containsExactly(DokumentMalType.INGEN_ENDRING);
    }

    @Test
    void skal_ikke_gi_uendret_brev_for_forutgående_medlemskap_når_dagsatsen_har_endret_seg() {
        var scenario = AktivitetspengerUendretScenarioer.uendretForutgåendeMedlemskapBuilder(FOM).build();
        var original = AktivitetspengerUendretScenarioer.uendretForutgåendeMedlemskapBuilder(FOM)
            .medTilkjentYtelse(medEndretDagsats(scenario.tilkjentYtelsePerioder(), BigDecimal.TEN))
            .build();
        var behandling = AktivitetspengerRevurderingTestOppsett.lagRevurdering(repositories, original, scenario);

        var totalresultater = vedtaksbrevRegler.kjør(behandling.getId());

        assertIkkeImplementert(totalresultater);
    }

    @Test
    void skal_ikke_gi_uendret_brev_for_forutgående_medlemskap_når_behandlingen_har_andre_årsaker() {
        var periode = DatoIntervallEntitet.fra(FOM, FOM.plusWeeks(52).minusDays(1));
        var scenario = AktivitetspengerUendretScenarioer.uendretForutgåendeMedlemskapBuilder(FOM)
            .medTriggere(Set.of(
                new Trigger(BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP, periode),
                new Trigger(BehandlingÅrsakType.ENDRET_BOSTED, periode)))
            .build();
        var behandling = AktivitetspengerRevurderingTestOppsett.lagRevurdering(repositories, scenario, scenario);

        var totalresultater = vedtaksbrevRegler.kjør(behandling.getId());

        assertIkkeImplementert(totalresultater);
    }

    private static AktivitetspengerTestScenario uendretBostedScenario() {
        return uendretBostedScenarioBuilder().build();
    }

    private static AktivitetspengerTestScenario.Builder uendretBostedScenarioBuilder() {
        var vurdertPeriode = new Periode(FOM.plusMonths(3), FOM.plusWeeks(52).minusDays(1));
        return AktivitetspengerUendretScenarioer.uendretScenarioBuilder(FOM,
            BostedsAvklaringTestData.opphør(vurdertPeriode, BostedsvilkårIkkeOppfyltÅrsak.IKKE_BOSATTADRESSE_I_TRONDHEIM),
            null);
    }

    private static LocalDateTimeline<TilkjentYtelseVerdi> medEndretDagsats(LocalDateTimeline<TilkjentYtelseVerdi> tilkjentYtelse, BigDecimal tillegg) {
        return tilkjentYtelse.mapValue(it -> new TilkjentYtelseVerdi(
            it.uredusertBeløp(), it.reduksjon(), it.redusertBeløp(),
            it.dagsats().add(tillegg), it.utbetalingsgrad(), it.tilkjentBeløp()));
    }

    private static void assertIkkeImplementert(BehandlingVedtaksbrevResultat totalresultater) {
        assertThat(totalresultater.harBrev()).isFalse();
        assertThat(totalresultater.ingenBrevResultater())
            .extracting(IngenBrev::ingenBrevÅrsakType)
            .containsExactly(IngenBrevÅrsakType.IKKE_IMPLEMENTERT);
    }

    private static List<DokumentMalType> malTyper(BehandlingVedtaksbrevResultat totalresultater) {
        return totalresultater.vedtaksbrevResultater().stream()
            .map(Vedtaksbrev::dokumentMalType)
            .toList();
    }

    private Behandling lagBehandling(AktivitetspengerTestScenario testScenario) {
        var scenarioBuilder = AktivitetspengerTestScenarioBuilder.builderMedSøknad()
            .medAktivitetspengerTestGrunnlag(testScenario);

        var behandling = scenarioBuilder.buildOgLagreMedAktivitspenger(repositories);
        behandling.setBehandlingResultatType(BehandlingResultatType.INNVILGET);
        behandling.avsluttBehandling();
        return behandling;
    }
}
