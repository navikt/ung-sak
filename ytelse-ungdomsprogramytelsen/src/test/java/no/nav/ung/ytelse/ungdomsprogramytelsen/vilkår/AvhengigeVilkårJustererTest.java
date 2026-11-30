package no.nav.ung.ytelse.ungdomsprogramytelsen.vilkår;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.k9.felles.testutilities.cdi.CdiAwareExtension;
import no.nav.ung.kodeverk.vilkår.Utfall;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.*;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.periode.VilkårPeriode;
import no.nav.ung.sak.db.util.JpaExtension;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.test.util.behandling.ungdomsprogramytelse.TestScenarioBuilder;
import no.nav.ung.ytelse.ungdomsprogramytelsen.vilkår.ungdomsprogram.AvhengigeVilkårJusterer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.time.LocalDate;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(JpaExtension.class)
@ExtendWith(CdiAwareExtension.class)
class AvhengigeVilkårJustererTest {

    @Inject
    private EntityManager em;

    @Inject
    private VilkårResultatRepository vilkårResultatRepository;

    private AvhengigeVilkårJusterer avhengigeVilkårJusterer;
    private Behandling behandling;

    @BeforeEach
    void setUp() {

        var scenarioBuilder = TestScenarioBuilder.builderMedSøknad();
        behandling = scenarioBuilder.lagre(em);


        avhengigeVilkårJusterer = new AvhengigeVilkårJusterer(vilkårResultatRepository);

    }

    @Test
    void skal_ikke_justere_vilkår_dersom_ingen_perioder_avslått() {

        var periode = DatoIntervallEntitet.fraOgMedTilOgMed(LocalDate.now(), LocalDate.now().plusDays(10));
        var resultatBuilder = new VilkårResultatBuilder();

        var ungdomsprogramVilkårBuilder = resultatBuilder.hentBuilderFor(VilkårType.UNGDOMSPROGRAMVILKÅRET);
        lagPeriodeMedUtfall(ungdomsprogramVilkårBuilder, periode, Utfall.OPPFYLT);

        var alderVilkårBuilder = resultatBuilder.hentBuilderFor(VilkårType.ALDERSVILKÅR);
        lagPeriodeMedUtfall(alderVilkårBuilder, periode, Utfall.IKKE_VURDERT);

        resultatBuilder.leggTil(alderVilkårBuilder);
        resultatBuilder.leggTil(ungdomsprogramVilkårBuilder);

        vilkårResultatRepository.lagre(behandling.getId(), resultatBuilder.build());

        avhengigeVilkårJusterer.fjernAvslåttePerioderForAvhengigeVilkår(behandling.getId(), new TreeSet<>(Set.of(periode)), Set.of(VilkårType.ALDERSVILKÅR), VilkårType.UNGDOMSPROGRAMVILKÅRET);


        var nyttResultat = vilkårResultatRepository.hent(behandling.getId());
        var avhengigVilkårResultat = nyttResultat.getVilkår(VilkårType.ALDERSVILKÅR).orElseThrow();
        var perioderAvhengigVilkår = avhengigVilkårResultat.getPerioder();
        assertThat(perioderAvhengigVilkår.size()).isEqualTo(1);
        assertThat(perioderAvhengigVilkår.get(0).getUtfall()).isEqualTo(Utfall.IKKE_VURDERT);
        assertThat(perioderAvhengigVilkår.get(0).getFom()).isEqualTo(periode.getFomDato());
        assertThat(perioderAvhengigVilkår.get(0).getTom()).isEqualTo(periode.getTomDato());
    }

    @Test
    void skal_ikke_justere_vilkår_dersom_ingen_perioder_til_vurdering() {

        var periode = DatoIntervallEntitet.fraOgMedTilOgMed(LocalDate.now(), LocalDate.now().plusDays(10));
        var resultatBuilder = new VilkårResultatBuilder();

        var ungdomsprogramVilkårBuilder = resultatBuilder.hentBuilderFor(VilkårType.UNGDOMSPROGRAMVILKÅRET);
        lagPeriodeMedUtfall(ungdomsprogramVilkårBuilder, periode, Utfall.OPPFYLT);

        var alderVilkårBuilder = resultatBuilder.hentBuilderFor(VilkårType.ALDERSVILKÅR);
        lagPeriodeMedUtfall(alderVilkårBuilder, periode, Utfall.IKKE_VURDERT);

        resultatBuilder.leggTil(alderVilkårBuilder);
        resultatBuilder.leggTil(ungdomsprogramVilkårBuilder);

        vilkårResultatRepository.lagre(behandling.getId(), resultatBuilder.build());

        avhengigeVilkårJusterer.fjernAvslåttePerioderForAvhengigeVilkår(behandling.getId(), new TreeSet<>(Set.of()), Set.of(VilkårType.ALDERSVILKÅR), VilkårType.UNGDOMSPROGRAMVILKÅRET);


        var nyttResultat = vilkårResultatRepository.hent(behandling.getId());
        var avhengigVilkårResultat = nyttResultat.getVilkår(VilkårType.ALDERSVILKÅR).orElseThrow();
        var perioderAvhengigVilkår = avhengigVilkårResultat.getPerioder();
        assertThat(perioderAvhengigVilkår.size()).isEqualTo(1);
        assertThat(perioderAvhengigVilkår.get(0).getUtfall()).isEqualTo(Utfall.IKKE_VURDERT);
        assertThat(perioderAvhengigVilkår.get(0).getFom()).isEqualTo(periode.getFomDato());
        assertThat(perioderAvhengigVilkår.get(0).getTom()).isEqualTo(periode.getTomDato());
    }


    @Test
    void skal_fjerne_hele_vilkårsperiode_dersom_hele_perioden_er_avslått() {

        var periode = DatoIntervallEntitet.fraOgMedTilOgMed(LocalDate.now(), LocalDate.now().plusDays(10));
        var resultatBuilder = new VilkårResultatBuilder();

        var ungdomsprogramVilkårBuilder = resultatBuilder.hentBuilderFor(VilkårType.UNGDOMSPROGRAMVILKÅRET);
        lagPeriodeMedUtfall(ungdomsprogramVilkårBuilder, periode, Utfall.IKKE_OPPFYLT);

        var alderVilkårBuilder = resultatBuilder.hentBuilderFor(VilkårType.ALDERSVILKÅR);
        lagPeriodeMedUtfall(alderVilkårBuilder, periode, Utfall.IKKE_VURDERT);

        resultatBuilder.leggTil(alderVilkårBuilder);
        resultatBuilder.leggTil(ungdomsprogramVilkårBuilder);

        vilkårResultatRepository.lagre(behandling.getId(), resultatBuilder.build());

        avhengigeVilkårJusterer.fjernAvslåttePerioderForAvhengigeVilkår(behandling.getId(), new TreeSet<>(Set.of(periode)), Set.of(VilkårType.ALDERSVILKÅR), VilkårType.UNGDOMSPROGRAMVILKÅRET);


        var nyttResultat = vilkårResultatRepository.hent(behandling.getId());
        var avhengigVilkårResultat = nyttResultat.getVilkår(VilkårType.ALDERSVILKÅR).orElseThrow();
        var perioderAvhengigVilkår = avhengigVilkårResultat.getPerioder();
        assertThat(perioderAvhengigVilkår.size()).isEqualTo(0);
    }

    @Test
    void skal_fjerne_deler_av_vilkårsperiode_dersom_deler_av_perioden_er_avslått() {

        var periode = DatoIntervallEntitet.fraOgMedTilOgMed(LocalDate.now(), LocalDate.now().plusDays(10));
        var resultatBuilder = new VilkårResultatBuilder();

        var ungdomsprogramVilkårBuilder = resultatBuilder.hentBuilderFor(VilkårType.UNGDOMSPROGRAMVILKÅRET);
        var avslåttPeriode = DatoIntervallEntitet.fraOgMedTilOgMed(periode.getFomDato(), periode.getFomDato().plusDays(2));
        lagPeriodeMedUtfall(ungdomsprogramVilkårBuilder, avslåttPeriode, Utfall.IKKE_OPPFYLT);
        var innvilgetPeriode = DatoIntervallEntitet.fraOgMedTilOgMed(periode.getFomDato().plusDays(3), periode.getTomDato());
        lagPeriodeMedUtfall(ungdomsprogramVilkårBuilder, innvilgetPeriode, Utfall.OPPFYLT);

        var alderVilkårBuilder = resultatBuilder.hentBuilderFor(VilkårType.ALDERSVILKÅR);
        lagPeriodeMedUtfall(alderVilkårBuilder, periode, Utfall.IKKE_VURDERT);

        resultatBuilder.leggTil(alderVilkårBuilder);
        resultatBuilder.leggTil(ungdomsprogramVilkårBuilder);

        vilkårResultatRepository.lagre(behandling.getId(), resultatBuilder.build());

        avhengigeVilkårJusterer.fjernAvslåttePerioderForAvhengigeVilkår(behandling.getId(), new TreeSet<>(Set.of(periode)), Set.of(VilkårType.ALDERSVILKÅR), VilkårType.UNGDOMSPROGRAMVILKÅRET);


        var nyttResultat = vilkårResultatRepository.hent(behandling.getId());
        var avhengigVilkårResultat = nyttResultat.getVilkår(VilkårType.ALDERSVILKÅR).orElseThrow();
        var perioderAvhengigVilkår = avhengigVilkårResultat.getPerioder();
        assertThat(perioderAvhengigVilkår.size()).isEqualTo(1);
        assertThat(perioderAvhengigVilkår.get(0).getUtfall()).isEqualTo(Utfall.IKKE_VURDERT);
        assertThat(perioderAvhengigVilkår.get(0).getFom()).isEqualTo(innvilgetPeriode.getFomDato());
        assertThat(perioderAvhengigVilkår.get(0).getTom()).isEqualTo(innvilgetPeriode.getTomDato());
    }

    @Test
    void skal_bare_tilbakestille_neste_avhengige_segment_uten_å_endre_segmentgrensene() {
        var start = LocalDate.of(2026, 1, 1);
        var før = DatoIntervallEntitet.fraOgMedTilOgMed(start, start.plusDays(2));
        var avslått = DatoIntervallEntitet.fraOgMedTilOgMed(start.plusDays(3), start.plusDays(5));
        var neste = DatoIntervallEntitet.fraOgMedTilOgMed(start.plusDays(6), start.plusDays(8));
        var etter = DatoIntervallEntitet.fraOgMedTilOgMed(start.plusDays(9), start.plusDays(11));
        var resultatBuilder = new VilkårResultatBuilder();
        var ungdomsprogramBuilder = resultatBuilder.hentBuilderFor(VilkårType.UNGDOMSPROGRAMVILKÅRET);
        var alderBuilder = resultatBuilder.hentBuilderFor(VilkårType.ALDERSVILKÅR);
        for (var periode : new DatoIntervallEntitet[]{før, avslått, neste, etter}) {
            lagPeriodeMedUtfall(ungdomsprogramBuilder, periode, periode.equals(avslått) ? Utfall.IKKE_OPPFYLT : Utfall.OPPFYLT);
            lagPeriodeMedUtfall(alderBuilder, periode, Utfall.OPPFYLT);
        }
        resultatBuilder.leggTil(ungdomsprogramBuilder).leggTil(alderBuilder);
        vilkårResultatRepository.lagre(behandling.getId(), resultatBuilder.build());

        avhengigeVilkårJusterer.fjernAvslåttePerioderForAvhengigeVilkår(behandling.getId(),
            new TreeSet<>(Set.of(avslått)), Set.of(VilkårType.ALDERSVILKÅR), VilkårType.UNGDOMSPROGRAMVILKÅRET);
        em.flush();
        em.clear();

        var perioder = vilkårResultatRepository.hent(behandling.getId()).getVilkår(VilkårType.ALDERSVILKÅR).orElseThrow().getPerioder();
        assertThat(perioder).extracting(VilkårPeriode::getPeriode).containsExactly(før, neste, etter);
        assertThat(perioder).extracting(VilkårPeriode::getUtfall)
            .containsExactly(Utfall.OPPFYLT, Utfall.IKKE_VURDERT, Utfall.OPPFYLT);
    }

    private static void lagPeriodeMedUtfall(VilkårBuilder ungdomsprogramVilkårBuilder, DatoIntervallEntitet periode, Utfall utfall) {
        var periodeBuilder = ungdomsprogramVilkårBuilder.hentBuilderFor(periode);
        periodeBuilder.medUtfall(utfall);
        ungdomsprogramVilkårBuilder.leggTil(periodeBuilder);
    }
}
