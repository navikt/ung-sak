package no.nav.ung.ytelse.aktivitetspenger.navkontor;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.k9.felles.testutilities.cdi.CdiAwareExtension;
import no.nav.ung.kodeverk.behandling.BehandlingType;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.vilkår.*;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepositoryProvider;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårJsonObjectMapper;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårResultatRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.Vilkårene;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.periode.VilkårPeriode;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.*;
import no.nav.ung.sak.db.util.JpaExtension;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.domene.typer.tid.TidslinjeUtil;
import no.nav.ung.sak.typer.Periode;
import no.nav.ung.ytelse.aktivitetspenger.testdata.AktivitetspengerTestScenarioBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(JpaExtension.class)
@ExtendWith(CdiAwareExtension.class)
class InngangsvilkårVurderingTjenesteTest {

    private static final Periode PERIODE_1 = new Periode(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));
    private static final Periode PERIODE_2 = new Periode(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28));
    private static final Periode PERIODE_3 = new Periode(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));
    private static final LocalDateTimeline<Boolean> UBEGRENSET_AVGRENSNING = TidslinjeUtil.tilTidslinje(List.of(DatoIntervallEntitet.fraOgMedTilOgMed(LocalDate.of(2020, 1, 1), LocalDate.of(2030, 12, 31))));

    @Inject
    private EntityManager entityManager;

    private BehandlingRepository behandlingRepository;
    private VilkårResultatRepository vilkårResultatRepository;
    private InngangsvilkårVurderingRepository inngangsvilkårVurderingRepository;
    private InngangsvilkårVurderingTjeneste tjeneste;

    @BeforeEach
    void setUp() {
        var repositoryProvider = new BehandlingRepositoryProvider(entityManager);
        behandlingRepository = repositoryProvider.getBehandlingRepository();
        vilkårResultatRepository = repositoryProvider.getVilkårResultatRepository();
        inngangsvilkårVurderingRepository = new InngangsvilkårVurderingRepository(entityManager);
        tjeneste = new InngangsvilkårVurderingTjeneste(inngangsvilkårVurderingRepository, behandlingRepository, vilkårResultatRepository);
    }

    @Test
    void skal_sette_automatisk_utfall_når_vurderingen_ikke_er_manuell() {
        var behandling = opprettFørstegangsbehandling(VilkårType.BOSTEDSVILKÅR, vilkår(PERIODE_1, Utfall.IKKE_VURDERT));

        inngangsvilkårVurderingRepository.lagreBostedVurderinger(behandling.getId(), List.of(
            new BostedsvilkårResultatPeriode(tilIntervall(PERIODE_1), false, BostedsvilkårIkkeOppfyltÅrsak.STUDIE_ELLER_ARBEIDSSTED_UTENFOR_TRONDHEIM,
                false, "Automatisk avslag", null, "A111111", LocalDateTime.now(), null)));

        tjeneste.oppdaterVilkårResultatFraVurdering(behandling.getId(), VilkårType.BOSTEDSVILKÅR);

        var vilkårPeriode = hentVilkårPeriode(hentBostedsvilkårTidslinje(behandling.getId()), PERIODE_1);
        assertThat(vilkårPeriode.getGjeldendeUtfall()).isEqualTo(Utfall.IKKE_OPPFYLT);
        assertThat(vilkårPeriode.getErManueltVurdert()).isFalse();
        assertThat(vilkårPeriode.getAvslagsårsak()).isEqualTo(Avslagsårsak.YTELSE_IKKE_TILGJENGELIG_PÅ_FOLKEREGISTRERT_ELLER_BOSTEDSADRESSE);
        assertThat(vilkårPeriode.getIkkeOppfyltÅrsak()).isEqualTo(BostedsvilkårIkkeOppfyltÅrsak.STUDIE_ELLER_ARBEIDSSTED_UTENFOR_TRONDHEIM.getKode());
        assertThat(vilkårPeriode.getRegelInput()).contains("STUDIE_ELLER_ARBEIDSSTED_UTENFOR_TRONDHEIM").contains("A111111");
        var json = new VilkårJsonObjectMapper().readValue(vilkårPeriode.getRegelInput(), JsonNode.class);
        assertThat(json.hasNonNull("regelInputGrunnlag")).isFalse();
        assertThat(json.get("ikkeOppfyltÅrsak").asText()).isEqualTo("STUDIE_ELLER_ARBEIDSSTED_UTENFOR_TRONDHEIM");
        var evaluering = new VilkårJsonObjectMapper().readValue(vilkårPeriode.getRegelEvaluering(), JsonNode.class);
        assertThat(evaluering.get("utfall").asText()).isEqualTo("IKKE_OPPFYLT");
        assertThat(evaluering.get("automatiskUtledetFraGrunnlag").asBoolean()).isTrue();
        assertThat(evaluering.get("avslagsårsak").asText()).isEqualTo(Avslagsårsak.YTELSE_IKKE_TILGJENGELIG_PÅ_FOLKEREGISTRERT_ELLER_BOSTEDSADRESSE.getKode());
    }

    @Test
    void skal_ta_med_regelsporing_fra_grunnlaget() {
        var behandling = opprettFørstegangsbehandling(VilkårType.BISTANDSVILKÅR, vilkår(PERIODE_1, Utfall.IKKE_VURDERT));

        inngangsvilkårVurderingRepository.lagreBistandsVurderinger(behandling.getId(), List.of(
            new BistandsvilkårResultatPeriode(tilIntervall(PERIODE_1), false, BistandsvilkårIkkeOppfyltÅrsak.KOMMET_I_ARBEID, false, "begrunnelse", null, "A111111", LocalDateTime.now(),
                new Regelsporing("{\"fra\":\"steg\"}", "{\"utfall\":\"AVSLÅS_AUTOMATISK\"}"))));

        tjeneste.oppdaterVilkårResultatFraVurdering(behandling.getId(), VilkårType.BISTANDSVILKÅR);

        var vilkårPeriode = hentVilkårPeriode(vilkårResultatRepository.hent(behandling.getId()).getVilkårTimeline(VilkårType.BISTANDSVILKÅR), PERIODE_1);
        var json = new VilkårJsonObjectMapper().readValue(vilkårPeriode.getRegelInput(), JsonNode.class);
        assertThat(json.get("regelInputGrunnlag").get("fra").asText()).isEqualTo("steg");
        assertThat(vilkårPeriode.getErManueltVurdert()).isFalse();
        assertThat(json.get("manuellVurdering").asBoolean()).isFalse();
        assertThat(json.get("regelEvalueringGrunnlag").get("utfall").asText()).isEqualTo("AVSLÅS_AUTOMATISK");
        assertThat(new VilkårJsonObjectMapper().readValue(vilkårPeriode.getRegelEvaluering(), JsonNode.class).get("utfall").asText()).isEqualTo("IKKE_OPPFYLT");
    }

    @Test
    void skal_fjerne_regelsporing_fra_automatiseringen_når_saksbehandler_vurderer_direkte() {
        var behandling = opprettFørstegangsbehandling(VilkårType.BISTANDSVILKÅR, vilkår(PERIODE_1, Utfall.IKKE_VURDERT));

        inngangsvilkårVurderingRepository.lagreBistandsVurderinger(behandling.getId(), List.of(
            new BistandsvilkårResultatPeriode(tilIntervall(PERIODE_1), false, BistandsvilkårIkkeOppfyltÅrsak.KOMMET_I_ARBEID, false, "begrunnelse", null, "A111111", LocalDateTime.now(),
                new Regelsporing("{\"fra\":\"steg\"}", "{\"utfall\":\"AVSLÅS_AUTOMATISK\"}"))));
        tjeneste.oppdaterVilkårResultatFraVurdering(behandling.getId(), VilkårType.BISTANDSVILKÅR);

        inngangsvilkårVurderingRepository.lagreBistandsVurderinger(behandling.getId(), List.of(
            new BistandsvilkårResultatPeriode(tilIntervall(PERIODE_1), true, null, true, "manuell begrunnelse", null, "A111111", LocalDateTime.now(), null)));
        tjeneste.oppdaterVilkårResultatFraVurdering(behandling.getId(), VilkårType.BISTANDSVILKÅR);

        var vilkårPeriode = hentVilkårPeriode(vilkårResultatRepository.hent(behandling.getId()).getVilkårTimeline(VilkårType.BISTANDSVILKÅR), PERIODE_1);
        var json = new VilkårJsonObjectMapper().readValue(vilkårPeriode.getRegelInput(), JsonNode.class);
        assertThat(vilkårPeriode.getErManueltVurdert()).isTrue();
        assertThat(json.get("manuellVurdering").asBoolean()).isTrue();
        assertThat(json.hasNonNull("regelInputGrunnlag")).isFalse();
        assertThat(new VilkårJsonObjectMapper().readValue(vilkårPeriode.getRegelEvaluering(), JsonNode.class).get("utfall").asText()).isEqualTo("OPPFYLT");
    }

    @Test
    void skal_sette_detaljert_årsak_for_bistandsvilkåret() {
        var scenario = AktivitetspengerTestScenarioBuilder.builderMedSøknad();
        scenario.leggTilVilkår(VilkårType.BISTANDSVILKÅR, Utfall.IKKE_VURDERT, PERIODE_1);
        var behandling = scenario.lagre(entityManager);

        inngangsvilkårVurderingRepository.lagreBistandsVurderinger(behandling.getId(), List.of(
            new BistandsvilkårResultatPeriode(tilIntervall(PERIODE_1), false, BistandsvilkårIkkeOppfyltÅrsak.KOMMET_I_ARBEID, true, "begrunnelse", null, "A111111", LocalDateTime.now(), null)));

        tjeneste.oppdaterVilkårResultatFraVurdering(behandling.getId(), VilkårType.BISTANDSVILKÅR);

        var vilkårPeriode = hentVilkårPeriode(vilkårResultatRepository.hent(behandling.getId()).getVilkårTimeline(VilkårType.BISTANDSVILKÅR), PERIODE_1);
        assertThat(vilkårPeriode.getGjeldendeUtfall()).isEqualTo(Utfall.IKKE_OPPFYLT);
        assertThat(vilkårPeriode.getAvslagsårsak()).isEqualTo(Avslagsårsak.IKKE_14A_VEDTAK);
        assertThat(vilkårPeriode.getIkkeOppfyltÅrsak()).isEqualTo("KOMMET_I_ARBEID");
    }

    @Test
    void skal_sette_resultat_for_forutgående_medlemskap() {
        var behandling = opprettFørstegangsbehandling(VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET,
            vilkår(PERIODE_1, Utfall.IKKE_VURDERT), vilkår(PERIODE_2, Utfall.IKKE_VURDERT));

        inngangsvilkårVurderingRepository.lagreForutgåendeMedlemskapVurderinger(behandling.getId(), List.of(
            ForutgåendeMedlemskapResultatPeriode.builder(tilIntervall(PERIODE_1)).medGodkjent(true).medBegrunnelse("automatisk").medVurdertAv("VL").medVurdertTidspunkt(LocalDateTime.now()).build(),
            ForutgåendeMedlemskapResultatPeriode.builder(tilIntervall(PERIODE_2)).medGodkjent(false).medIkkeOppfyltÅrsak(ForutgåendeMedlemskapIkkeOppfyltÅrsak.SØKER_MANGLER_FORUTGÅENDE_MEDLEMSKAP).medManuellVurdering(true).medBegrunnelse("begrunnelse").medVurdertAv("A111111").medVurdertTidspunkt(LocalDateTime.now()).build()));

        tjeneste.oppdaterVilkårResultatFraVurdering(behandling.getId(), VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET);

        var tidslinje = vilkårResultatRepository.hent(behandling.getId()).getVilkårTimeline(VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET);
        var oppfylt = hentVilkårPeriode(tidslinje, PERIODE_1);
        assertThat(oppfylt.getGjeldendeUtfall()).isEqualTo(Utfall.OPPFYLT);
        assertThat(oppfylt.getErManueltVurdert()).isFalse();
        var avslått = hentVilkårPeriode(tidslinje, PERIODE_2);
        assertThat(avslått.getGjeldendeUtfall()).isEqualTo(Utfall.IKKE_OPPFYLT);
        assertThat(avslått.getErManueltVurdert()).isTrue();
        assertThat(avslått.getAvslagsårsak()).isEqualTo(Avslagsårsak.SØKER_MANGLER_FORUTGÅENDE_MEDLEMSKAP);
        assertThat(avslått.getIkkeOppfyltÅrsak()).isEqualTo("SØKER_MANGLER_FORUTGÅENDE_MEDLEMSKAP");
    }

    @Test
    void skal_fylle_inn_ikke_vurderte_perioder_fra_forrige_behandling_uten_å_overskrive_vurdering_i_denne_behandlingen() {
        var originalBehandling = opprettFørstegangsbehandling(VilkårType.BOSTEDSVILKÅR,
            vilkår(PERIODE_1, Utfall.IKKE_OPPFYLT, Avslagsårsak.YTELSE_IKKE_TILGJENGELIG_PÅ_FOLKEREGISTRERT_ELLER_BOSTEDSADRESSE, "fra original periode 1"),
            vilkår(PERIODE_2, Utfall.IKKE_OPPFYLT, Avslagsårsak.YTELSE_IKKE_TILGJENGELIG_PÅ_FOLKEREGISTRERT_ELLER_BOSTEDSADRESSE, "fra original periode 2"),
            vilkår(PERIODE_3, Utfall.OPPFYLT, null, "fra original periode 3"));

        leggTilBostedVurderinger(originalBehandling.getId(),
            bostedVurdering(PERIODE_1, false, "fra original periode 1"),
            bostedVurdering(PERIODE_2, false, "fra original periode 2"),
            bostedVurdering(PERIODE_3, true, "fra original periode 3"));

        var PERIODE_1_AVKORTET = new Periode(PERIODE_1.getFom(), PERIODE_1.getTom().minusDays(15));
        var PERIODE_2_3_FLYTTET = new Periode(PERIODE_2.getFom().minusDays(15), PERIODE_3.getTom().minusDays(15));

        var revurdering = opprettRevurdering(VilkårType.BOSTEDSVILKÅR, originalBehandling,
            vilkår(PERIODE_1_AVKORTET, Utfall.OPPFYLT, null, "vurdert i denne behandlingen"),
            vilkår(PERIODE_2_3_FLYTTET, Utfall.IKKE_VURDERT)
        );

        var vilkårResultatBuilder = Vilkårene.builderFraEksisterende(vilkårResultatRepository.hent(revurdering.getId()));
        tjeneste.gjenopprettForrigeVurderingForPerioderIkkeVurdert(revurdering.getId(), vilkårResultatBuilder, VilkårType.BOSTEDSVILKÅR, UBEGRENSET_AVGRENSNING);
        tjeneste.oppdaterVilkårResultatFraVurdering(revurdering.getId(), VilkårType.BOSTEDSVILKÅR);
        var resultat = vilkårResultatRepository.hent(revurdering.getId()).getVilkårTimeline(VilkårType.BOSTEDSVILKÅR);

        var vurdertPeriode = hentVilkårPeriode(resultat, PERIODE_1_AVKORTET);
        assertThat(vurdertPeriode.getGjeldendeUtfall()).as("vurdering gjort i denne behandlingen skal ikke overskrives").isEqualTo(Utfall.OPPFYLT);
        assertThat(vurdertPeriode.getFritekstVurderingBrev()).isEqualTo("vurdert i denne behandlingen");

        var periode1 = hentVilkårPeriode(resultat, new Periode(PERIODE_1_AVKORTET.getTom().plusDays(1), PERIODE_1.getTom()));
        assertThat(periode1.getGjeldendeUtfall()).isEqualTo(Utfall.IKKE_OPPFYLT);
        assertThat(periode1.getAvslagsårsak()).isEqualTo(Avslagsårsak.YTELSE_IKKE_TILGJENGELIG_PÅ_FOLKEREGISTRERT_ELLER_BOSTEDSADRESSE);
        assertThat(periode1.getFritekstVurderingBrev()).isEqualTo("fra original periode 1");

        var periode2 = hentVilkårPeriode(resultat, PERIODE_2);
        assertThat(periode2.getGjeldendeUtfall()).isEqualTo(Utfall.IKKE_OPPFYLT);
        assertThat(periode2.getAvslagsårsak()).isEqualTo(Avslagsårsak.YTELSE_IKKE_TILGJENGELIG_PÅ_FOLKEREGISTRERT_ELLER_BOSTEDSADRESSE);
        assertThat(periode2.getFritekstVurderingBrev()).isEqualTo("fra original periode 2");

        var periode3 = hentVilkårPeriode(resultat, new Periode(PERIODE_3.getFom(), PERIODE_2_3_FLYTTET.getTom()));
        assertThat(periode3.getGjeldendeUtfall()).isEqualTo(Utfall.OPPFYLT);
        assertThat(periode3.getFritekstVurderingBrev()).isEqualTo("fra original periode 3");

        assertThat(resultat.filterValue(v -> Utfall.IKKE_VURDERT.equals(v.getGjeldendeUtfall())).isEmpty())
            .as("ingen perioder skal stå igjen som ikke vurdert")
            .isTrue();
    }

    @Test
    void skal_bevare_regelsporing_når_automatisk_vurdering_gjenopprettes_fra_forrige_behandling() {
        var regelsporing = new Regelsporing("{\"fra\":\"steg\"}", "{\"utfall\":\"AVSLÅS_AUTOMATISK\"}");
        var originalBehandling = opprettFørstegangsbehandling(VilkårType.BISTANDSVILKÅR,
            vilkår(PERIODE_1, Utfall.IKKE_OPPFYLT, Avslagsårsak.IKKE_14A_VEDTAK, null));
        inngangsvilkårVurderingRepository.lagreBistandsVurderinger(originalBehandling.getId(), List.of(
            new BistandsvilkårResultatPeriode(tilIntervall(PERIODE_1), false, BistandsvilkårIkkeOppfyltÅrsak.KOMMET_I_ARBEID, false, "begrunnelse", null, "A111111", LocalDateTime.now(), regelsporing)));

        var revurdering = opprettRevurdering(VilkårType.BISTANDSVILKÅR, originalBehandling, vilkår(PERIODE_1, Utfall.IKKE_VURDERT));

        var vilkårResultatBuilder = Vilkårene.builderFraEksisterende(vilkårResultatRepository.hent(revurdering.getId()));
        tjeneste.gjenopprettForrigeVurderingForPerioderIkkeVurdert(revurdering.getId(), vilkårResultatBuilder, VilkårType.BISTANDSVILKÅR, UBEGRENSET_AVGRENSNING);
        tjeneste.oppdaterVilkårResultatFraVurdering(revurdering.getId(), VilkårType.BISTANDSVILKÅR);

        var gjenopprettet = inngangsvilkårVurderingRepository.hentEksisterendeGrunnlag(revurdering.getId()).orElseThrow()
            .hentBistandResultatPeriodeTidslinje().segmenter().getFirst().getValue();
        assertThat(gjenopprettet.erManuellVurdering()).isFalse();
        assertThat(gjenopprettet.getRegelsporing()).contains(regelsporing);

        var vilkårPeriode = hentVilkårPeriode(vilkårResultatRepository.hent(revurdering.getId()).getVilkårTimeline(VilkårType.BISTANDSVILKÅR), PERIODE_1);
        var json = new VilkårJsonObjectMapper().readValue(vilkårPeriode.getRegelInput(), JsonNode.class);
        assertThat(json.get("regelInputGrunnlag").get("fra").asText()).isEqualTo("steg");
        assertThat(json.get("regelEvalueringGrunnlag").toString()).isEqualTo(regelsporing.evaluering());
        assertThat(new VilkårJsonObjectMapper().readValue(vilkårPeriode.getRegelEvaluering(), JsonNode.class).get("utfall").asText()).isEqualTo("IKKE_OPPFYLT");
    }

    @Test
    void skal_ikke_gjenopprette_perioder_som_ikke_var_vurdert_i_forrige_behandling() {
        var originalBehandling = opprettFørstegangsbehandling(VilkårType.BOSTEDSVILKÅR,
            vilkår(PERIODE_1, Utfall.OPPFYLT, null, "fra original periode 1"));

        leggTilBostedVurderinger(originalBehandling.getId(),
            bostedVurdering(PERIODE_1, true, "fra original periode 1"));

        var revurdering = opprettRevurdering(VilkårType.BOSTEDSVILKÅR, originalBehandling,
            vilkår(PERIODE_1, Utfall.IKKE_VURDERT),
            vilkår(PERIODE_2, Utfall.IKKE_VURDERT));

        var vilkårResultatBuilder = Vilkårene.builderFraEksisterende(vilkårResultatRepository.hent(revurdering.getId()));
        tjeneste.gjenopprettForrigeVurderingForPerioderIkkeVurdert(revurdering.getId(), vilkårResultatBuilder, VilkårType.BOSTEDSVILKÅR, UBEGRENSET_AVGRENSNING);
        tjeneste.oppdaterVilkårResultatFraVurdering(revurdering.getId(), VilkårType.BOSTEDSVILKÅR);
        var resultat = vilkårResultatRepository.hent(revurdering.getId()).getVilkårTimeline(VilkårType.BOSTEDSVILKÅR);

        assertThat(hentVilkårPeriode(resultat, PERIODE_1).getGjeldendeUtfall()).isEqualTo(Utfall.OPPFYLT);
        assertThat(hentVilkårPeriode(resultat, PERIODE_2).getGjeldendeUtfall())
            .as("periode uten vurdering i forrige behandling skal fortsatt være til vurdering")
            .isEqualTo(Utfall.IKKE_VURDERT);
    }

    @Test
    void skal_ikke_gjenopprette_noe_når_behandlingen_ikke_har_original_behandling() {
        var behandling = opprettFørstegangsbehandling(VilkårType.BOSTEDSVILKÅR, vilkår(PERIODE_1, Utfall.IKKE_VURDERT));

        var vilkårResultatBuilder = Vilkårene.builderFraEksisterende(vilkårResultatRepository.hent(behandling.getId()));
        tjeneste.gjenopprettForrigeVurderingForPerioderIkkeVurdert(behandling.getId(), vilkårResultatBuilder, VilkårType.BOSTEDSVILKÅR, UBEGRENSET_AVGRENSNING);
        var resultat = vilkårResultatBuilder.build().getVilkårTimeline(VilkårType.BOSTEDSVILKÅR);

        assertThat(hentVilkårPeriode(resultat, PERIODE_1).getGjeldendeUtfall()).isEqualTo(Utfall.IKKE_VURDERT);
    }

    @Test
    void skal_fjerne_vurdering_og_sette_vilkår_til_ikke_vurdert_for_angitte_perioder() {
        var behandling = opprettFørstegangsbehandling(VilkårType.BOSTEDSVILKÅR,
            vilkår(PERIODE_1, Utfall.OPPFYLT),
            vilkår(PERIODE_2, Utfall.IKKE_OPPFYLT));

        var vilkårResultatBuilder = Vilkårene.builderFraEksisterende(vilkårResultatRepository.hent(behandling.getId()));
        tjeneste.settVilkårResultatIkkeVurdertForPeriode(vilkårResultatBuilder, VilkårType.BOSTEDSVILKÅR, List.of(tilIntervall(PERIODE_2)));
        var resultat = vilkårResultatBuilder.build().getVilkårTimeline(VilkårType.BOSTEDSVILKÅR);

        assertThat(hentVilkårPeriode(resultat, PERIODE_1).getGjeldendeUtfall()).isEqualTo(Utfall.OPPFYLT);
        assertThat(hentVilkårPeriode(resultat, PERIODE_2).getGjeldendeUtfall()).isEqualTo(Utfall.IKKE_VURDERT);
    }

    private LocalDateTimeline<VilkårPeriode> hentBostedsvilkårTidslinje(Long behandlingId) {
        return vilkårResultatRepository.hent(behandlingId).getVilkårTimeline(VilkårType.BOSTEDSVILKÅR);
    }

    private static VilkårPeriode hentVilkårPeriode(LocalDateTimeline<VilkårPeriode> tidslinje, Periode periode) {
        return tidslinje.segmenter().stream()
            .filter(s -> s.getFom().equals(periode.getFom()) && s.getTom().equals(periode.getTom()))
            .map(s -> s.getValue())
            .findFirst()
            .orElseThrow(() -> new AssertionError("Fant ikke vilkårsperiode " + periode + " i " + tidslinje));
    }

    private static DatoIntervallEntitet tilIntervall(Periode periode) {
        return DatoIntervallEntitet.fraOgMedTilOgMed(periode.getFom(), periode.getTom());
    }

    private void leggTilBostedVurderinger(Long behandlingId, BostedVurderingData... vurderinger) {
        var perioder = List.of(vurderinger).stream()
            .map(v -> new BostedsvilkårResultatPeriode(tilIntervall(v.periode()), v.godkjent(), v.ikkeOppfyltÅrsak(), true, "begrunnelse", v.fritekstVurderingBrev(), "A111111", LocalDateTime.now(), null))
            .toList();
        inngangsvilkårVurderingRepository.lagreBostedVurderinger(behandlingId, perioder);
    }

    private static BostedVurderingData bostedVurdering(Periode periode, boolean godkjent, String fritekstVurderingBrev) {
        var ikkeOppfyltÅrsak = godkjent ? null : BostedsvilkårIkkeOppfyltÅrsak.STUDIE_ELLER_ARBEIDSSTED_UTENFOR_TRONDHEIM;
        return new BostedVurderingData(periode, godkjent, ikkeOppfyltÅrsak, fritekstVurderingBrev);
    }

    private record BostedVurderingData(Periode periode, boolean godkjent, BostedsvilkårIkkeOppfyltÅrsak ikkeOppfyltÅrsak, String fritekstVurderingBrev) {
    }

    private Behandling opprettFørstegangsbehandling(VilkårType vilkårType, VilkårsperiodeData... vilkårsperioder) {
        var scenario = AktivitetspengerTestScenarioBuilder.builderMedSøknad();
        leggTilVilkår(vilkårType, scenario, vilkårsperioder);
        return scenario.lagre(entityManager);
    }

    private Behandling opprettRevurdering(VilkårType vilkårType, Behandling originalBehandling, VilkårsperiodeData... vilkårsperioder) {
        var scenario = AktivitetspengerTestScenarioBuilder.builderMedSøknad()
            .medBehandlingType(BehandlingType.REVURDERING)
            .medOriginalBehandling(originalBehandling, BehandlingÅrsakType.ENDRET_BOSTED);
        leggTilVilkår(vilkårType, scenario, vilkårsperioder);
        return scenario.lagre(entityManager);
    }

    private static void leggTilVilkår(VilkårType vilkårType, AktivitetspengerTestScenarioBuilder scenario, VilkårsperiodeData... vilkårsperioder) {
        for (var v : vilkårsperioder) {
            scenario.leggTilVilkår(vilkårType, v.utfall(), v.periode(), v.avslagsårsak(), v.fritekstBrev());
            scenario.leggTilVilkår(VilkårType.ALDERSVILKÅR, Utfall.OPPFYLT, v.periode());
        }
    }

    private static VilkårsperiodeData vilkår(Periode periode, Utfall utfall) {
        return new VilkårsperiodeData(periode, utfall, null, null);
    }

    private static VilkårsperiodeData vilkår(Periode periode, Utfall utfall, Avslagsårsak avslagsårsak, String fritekstBrev) {
        return new VilkårsperiodeData(periode, utfall, avslagsårsak, fritekstBrev);
    }

    private record VilkårsperiodeData(Periode periode, Utfall utfall, Avslagsårsak avslagsårsak, String fritekstBrev) {
    }
}
