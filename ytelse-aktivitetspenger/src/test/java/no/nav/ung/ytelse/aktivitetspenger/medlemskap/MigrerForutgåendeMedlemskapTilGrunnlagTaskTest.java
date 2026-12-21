package no.nav.ung.ytelse.aktivitetspenger.medlemskap;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.k9.felles.testutilities.cdi.CdiAwareExtension;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon;
import no.nav.ung.kodeverk.vilkår.Avslagsårsak;
import no.nav.ung.kodeverk.vilkår.ForutgåendeMedlemskapIkkeOppfyltÅrsak;
import no.nav.ung.kodeverk.vilkår.Utfall;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.aksjonspunkt.Aksjonspunkt;
import no.nav.ung.sak.behandlingslager.behandling.aksjonspunkt.AksjonspunktTestSupport;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepositoryProvider;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårResultatRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.Vilkårene;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.periode.VilkårPeriodeBuilder;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.ForutgåendeMedlemskapResultatPeriode;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.InngangsvilkårVurderingRepository;
import no.nav.ung.sak.db.util.JpaExtension;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.ytelse.aktivitetspenger.testdata.AktivitetspengerTestScenarioBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(JpaExtension.class)
@ExtendWith(CdiAwareExtension.class)
class MigrerForutgåendeMedlemskapTilGrunnlagTaskTest {

    private static final LocalDate FOM = LocalDate.of(2026, 1, 1);
    private static final LocalDate TOM = LocalDate.of(2026, 12, 31);

    @Inject
    private EntityManager entityManager;

    private BehandlingRepository behandlingRepository;
    private VilkårResultatRepository vilkårResultatRepository;
    private InngangsvilkårVurderingRepository inngangsvilkårVurderingRepository;
    private MigrerForutgåendeMedlemskapTilGrunnlagTask task;

    @BeforeEach
    void setUp() {
        behandlingRepository = new BehandlingRepository(entityManager);
        vilkårResultatRepository = new BehandlingRepositoryProvider(entityManager).getVilkårResultatRepository();
        inngangsvilkårVurderingRepository = new InngangsvilkårVurderingRepository(entityManager);
        task = new MigrerForutgåendeMedlemskapTilGrunnlagTask(entityManager, behandlingRepository, vilkårResultatRepository, inngangsvilkårVurderingRepository);
    }

    @Test
    void automatisk_oppfylt_periode_migreres_med_ung_sak_som_vurdertAv() {
        var behandling = lagBehandling();
        lagreMedlemskap(behandling, p -> p.medUtfall(Utfall.OPPFYLT).medRegelInput("input").medRegelEvaluering("evaluering"));

        task.migrer(behandling.getId());

        var vurdering = hentEnesteVurdering(behandling);
        assertThat(vurdering.getPeriode()).isEqualTo(DatoIntervallEntitet.fraOgMedTilOgMed(FOM, TOM));
        assertThat(vurdering.isGodkjent()).isTrue();
        assertThat(vurdering.erManuellVurdering()).isFalse();
        assertThat(vurdering.getIkkeOppfyltÅrsak()).isNull();
        assertThat(vurdering.getVurdertAv()).isEqualTo(MigrerForutgåendeMedlemskapTilGrunnlagTask.AUTOMATISK_VURDERT_AV);
        assertThat(vurdering.getVurdertTidspunkt()).isNotNull();
        assertThat(vurdering.skalSendeVarsel()).isFalse();
        assertThat(vurdering.getRegelsporing()).hasValueSatisfying(r -> {
            assertThat(r.input()).isEqualTo("input");
            assertThat(r.evaluering()).isEqualTo("evaluering");
        });
    }

    @Test
    void manuelt_avslått_periode_migreres_med_saksbehandler_fra_aksjonspunkt() {
        var behandling = lagBehandling();
        var aksjonspunkt = leggTilUtførtMedlemskapAksjonspunkt(behandling);
        lagreMedlemskap(behandling, p -> p.medUtfallManuell(Utfall.IKKE_OPPFYLT)
            .medAvslagsårsak(Avslagsårsak.SØKER_MANGLER_FORUTGÅENDE_MEDLEMSKAP)
            .medBegrunnelse("Bodde i Canada")
            .medFritekstVurderingBrev("Du har ikke vært medlem"));

        task.migrer(behandling.getId());

        var vurdering = hentEnesteVurdering(behandling);
        assertThat(vurdering.isGodkjent()).isFalse();
        assertThat(vurdering.erManuellVurdering()).isTrue();
        assertThat(vurdering.getIkkeOppfyltÅrsak()).isEqualTo(ForutgåendeMedlemskapIkkeOppfyltÅrsak.SØKER_MANGLER_FORUTGÅENDE_MEDLEMSKAP);
        assertThat(vurdering.getBegrunnelse()).isEqualTo("Bodde i Canada");
        assertThat(vurdering.getFritekstVurderingBrev()).isEqualTo("Du har ikke vært medlem");
        assertThat(vurdering.getVurdertAv()).isNotNull().isEqualTo(aksjonspunkt.getEndretAv());
        assertThat(vurdering.getVurdertTidspunkt()).isEqualTo(aksjonspunkt.getEndretTidspunkt());
        assertThat(vurdering.getRegelsporing()).isEmpty();
        assertThat(vurdering.skalSendeVarsel()).isFalse();
    }

    @Test
    void manuell_vurdering_i_revurdering_hentes_fra_aksjonspunkt_i_førstegangsbehandlingen() {
        var førstegangsbehandling = lagBehandling();
        var aksjonspunkt = leggTilUtførtMedlemskapAksjonspunkt(førstegangsbehandling);
        Consumer<VilkårPeriodeBuilder> manuellVurdering = p -> p.medUtfallManuell(Utfall.OPPFYLT).medBegrunnelse("Var medlem");
        lagreMedlemskap(førstegangsbehandling, manuellVurdering);
        var revurdering = AktivitetspengerTestScenarioBuilder.builderMedSøknad()
            .medOriginalBehandling(førstegangsbehandling, BehandlingÅrsakType.ENDRET_BOSTED)
            .lagre(entityManager);
        lagreMedlemskap(revurdering, manuellVurdering);

        task.migrer(revurdering.getId());

        var vurdering = hentEnesteVurdering(revurdering);
        assertThat(vurdering.erManuellVurdering()).isTrue();
        assertThat(vurdering.getVurdertAv()).isEqualTo(aksjonspunkt.getEndretAv());
        assertThat(vurdering.getVurdertTidspunkt()).isEqualTo(aksjonspunkt.getEndretTidspunkt());
    }

    @Test
    void automatisk_vurdering_i_revurdering_får_tidspunkt_fra_første_like_vurdering() {
        var førstegangsbehandling = lagBehandling();
        Consumer<VilkårPeriodeBuilder> automatiskOppfylt = p -> p.medUtfall(Utfall.OPPFYLT);
        lagreMedlemskap(førstegangsbehandling, automatiskOppfylt);
        var vurdertTidspunkt = LocalDateTime.of(2026, 1, 15, 10, 0);
        settOpprettetTidForMedlemskapsperioder(førstegangsbehandling, vurdertTidspunkt);
        var revurdering = AktivitetspengerTestScenarioBuilder.builderMedSøknad()
            .medOriginalBehandling(førstegangsbehandling, BehandlingÅrsakType.ENDRET_BOSTED)
            .lagre(entityManager);
        lagreMedlemskap(revurdering, automatiskOppfylt);

        task.migrer(revurdering.getId());

        assertThat(hentEnesteVurdering(revurdering).getVurdertTidspunkt()).isEqualTo(vurdertTidspunkt);
    }

    @Test
    void automatisk_vurdering_med_nytt_utfall_i_revurdering_får_eget_tidspunkt() {
        var førstegangsbehandling = lagBehandling();
        lagreMedlemskap(førstegangsbehandling, p -> p.medUtfall(Utfall.IKKE_OPPFYLT).medAvslagsårsak(Avslagsårsak.SØKER_MANGLER_FORUTGÅENDE_MEDLEMSKAP));
        settOpprettetTidForMedlemskapsperioder(førstegangsbehandling, LocalDateTime.of(2026, 1, 15, 10, 0));
        var revurdering = AktivitetspengerTestScenarioBuilder.builderMedSøknad()
            .medOriginalBehandling(førstegangsbehandling, BehandlingÅrsakType.ENDRET_BOSTED)
            .lagre(entityManager);
        lagreMedlemskap(revurdering, p -> p.medUtfall(Utfall.OPPFYLT));
        var revurderingensTidspunkt = LocalDateTime.of(2026, 3, 1, 12, 0);
        settOpprettetTidForMedlemskapsperioder(revurdering, revurderingensTidspunkt);

        task.migrer(revurdering.getId());

        assertThat(hentEnesteVurdering(revurdering).getVurdertTidspunkt()).isEqualTo(revurderingensTidspunkt);
    }

    @Test
    void automatisk_vurdering_med_ny_regel_input_i_revurdering_får_eget_tidspunkt() {
        var førstegangsbehandling = lagBehandling();
        lagreMedlemskap(førstegangsbehandling, p -> p.medUtfall(Utfall.OPPFYLT).medRegelInput("bosted norge"));
        settOpprettetTidForMedlemskapsperioder(førstegangsbehandling, LocalDateTime.of(2026, 1, 15, 10, 0));
        var revurdering = AktivitetspengerTestScenarioBuilder.builderMedSøknad()
            .medOriginalBehandling(førstegangsbehandling, BehandlingÅrsakType.ENDRET_BOSTED)
            .lagre(entityManager);
        lagreMedlemskap(revurdering, p -> p.medUtfall(Utfall.OPPFYLT).medRegelInput("bosted norge og sverige"));
        var revurderingensTidspunkt = LocalDateTime.of(2026, 3, 1, 12, 0);
        settOpprettetTidForMedlemskapsperioder(revurdering, revurderingensTidspunkt);

        task.migrer(revurdering.getId());

        assertThat(hentEnesteVurdering(revurdering).getVurdertTidspunkt()).isEqualTo(revurderingensTidspunkt);
    }

    @Test
    void periode_som_finnes_i_grunnlaget_overskrives_ikke_og_ny_kjøring_endrer_ingenting() {
        var behandling = lagBehandling();
        lagreMedlemskap(behandling, p -> p.medUtfall(Utfall.OPPFYLT));
        var eksisterende = ForutgåendeMedlemskapResultatPeriode.builder(DatoIntervallEntitet.fraOgMedTilOgMed(FOM, TOM)).medGodkjent(true).medVurdertAv("eksisterende").medVurdertTidspunkt(LocalDateTime.now()).build();
        inngangsvilkårVurderingRepository.lagreForutgåendeMedlemskapVurderinger(behandling.getId(), List.of(eksisterende));
        var grunnlagIdFør = inngangsvilkårVurderingRepository.hentEksisterendeGrunnlag(behandling.getId()).orElseThrow().getId();

        task.migrer(behandling.getId());
        task.migrer(behandling.getId());

        assertThat(inngangsvilkårVurderingRepository.hentEksisterendeGrunnlag(behandling.getId()).orElseThrow().getId()).isEqualTo(grunnlagIdFør);
        assertThat(hentEnesteVurdering(behandling).getVurdertAv()).isEqualTo("eksisterende");
    }

    @Test
    void doTask_finner_behandlinger_med_vurdert_medlemskap() {
        var vurdert = lagBehandling();
        lagreMedlemskap(vurdert, p -> p.medUtfall(Utfall.OPPFYLT));
        var ikkeVurdert = lagBehandling();
        lagreMedlemskap(ikkeVurdert, p -> p.medUtfall(Utfall.IKKE_VURDERT));

        task.doTask(ProsessTaskData.forProsessTask(MigrerForutgåendeMedlemskapTilGrunnlagTask.class));

        assertThat(hentEnesteVurdering(vurdert).isGodkjent()).isTrue();
        assertThat(inngangsvilkårVurderingRepository.hentEksisterendeGrunnlag(ikkeVurdert.getId())).isEmpty();
    }

    @Test
    void manuell_vurdering_uten_utført_aksjonspunkt_feiler() {
        var behandling = lagBehandling();
        lagreMedlemskap(behandling, p -> p.medUtfallManuell(Utfall.OPPFYLT));

        assertThatThrownBy(() -> task.migrer(behandling.getId()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Forventet ett utført aksjonspunkt for medlemskap");
    }

    @Test
    void to_utførte_aksjonspunkter_i_kjeden_feiler() {
        var førstegangsbehandling = lagBehandling();
        leggTilUtførtMedlemskapAksjonspunkt(førstegangsbehandling);
        lagreMedlemskap(førstegangsbehandling, p -> p.medUtfallManuell(Utfall.OPPFYLT));
        var revurdering = AktivitetspengerTestScenarioBuilder.builderMedSøknad()
            .medOriginalBehandling(førstegangsbehandling, BehandlingÅrsakType.ENDRET_BOSTED)
            .lagre(entityManager);
        leggTilUtførtMedlemskapAksjonspunkt(revurdering);
        lagreMedlemskap(revurdering, p -> p.medUtfallManuell(Utfall.OPPFYLT));

        assertThatThrownBy(() -> task.migrer(revurdering.getId()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("fant 2");
    }

    private Behandling lagBehandling() {
        return AktivitetspengerTestScenarioBuilder.builderMedSøknad().lagre(entityManager);
    }

    private void lagreMedlemskap(Behandling behandling, Consumer<VilkårPeriodeBuilder> periodeOppsett) {
        var resultatBuilder = Vilkårene.builder();
        var vilkårBuilder = resultatBuilder.hentBuilderFor(VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET);
        var periodeBuilder = vilkårBuilder.hentBuilderFor(FOM, TOM);
        periodeOppsett.accept(periodeBuilder);
        vilkårBuilder.leggTil(periodeBuilder);
        resultatBuilder.leggTil(vilkårBuilder);
        vilkårResultatRepository.lagre(behandling.getId(), resultatBuilder.build());
    }

    // endretAv settes først ved oppdatering, så aksjonspunktet lagres før det settes til utført.
    private Aksjonspunkt leggTilUtførtMedlemskapAksjonspunkt(Behandling behandling) {
        var støtte = new AksjonspunktTestSupport();
        var aksjonspunkt = støtte.leggTilAksjonspunkt(behandling, AksjonspunktDefinisjon.AVKLAR_GYLDIG_MEDLEMSKAP);
        behandlingRepository.lagre(behandling, behandlingRepository.taSkriveLås(behandling));
        entityManager.flush();
        støtte.setTilUtført(aksjonspunkt, "vurdert");
        behandlingRepository.lagre(behandling, behandlingRepository.taSkriveLås(behandling));
        entityManager.flush();
        return aksjonspunkt;
    }

    // opprettet_tid settes av databasen ved lagring, så testen overstyrer den for å få kjente tidspunkter.
    private void settOpprettetTidForMedlemskapsperioder(Behandling behandling, LocalDateTime tidspunkt) {
        entityManager.flush();
        entityManager.createNativeQuery("""
                update vr_vilkar_periode set opprettet_tid = :tidspunkt
                where vilkar_id in (
                    select v.id from vr_vilkar v
                    join rs_vilkars_resultat rs on rs.vilkarene_id = v.vilkar_resultat_id
                    where rs.behandling_id = :behandlingId and rs.aktiv = true and v.vilkar_type = :vilkarType)
                """)
            .setParameter("tidspunkt", tidspunkt)
            .setParameter("behandlingId", behandling.getId())
            .setParameter("vilkarType", VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET.getKode())
            .executeUpdate();
        entityManager.clear();
    }

    private ForutgåendeMedlemskapResultatPeriode hentEnesteVurdering(Behandling behandling) {
        var perioder = inngangsvilkårVurderingRepository.hentEksisterendeGrunnlag(behandling.getId()).orElseThrow()
            .hentForutgåendeMedlemskapResultatPerioder();
        assertThat(perioder).hasSize(1);
        return perioder.iterator().next();
    }
}
