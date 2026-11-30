package no.nav.ung.sak.behandlingslager.behandling.vilkår;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import no.nav.ung.kodeverk.vilkår.Avslagsårsak;
import no.nav.ung.kodeverk.vilkår.BistandsvilkårIkkeOppfyltÅrsak;
import no.nav.ung.kodeverk.vilkår.Utfall;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.periode.VilkårPeriode;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.periode.VilkårPeriodeBuilder;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;

public class VilkårBuilderTest {

    @Test
    public void skal_opprette_perioder_for_resultat() {
        var vilkårBuilder = new VilkårBuilder(VilkårType.UNGDOMSPROGRAMVILKÅRET)
            .medKantIKantVurderer(new DefaultKantIKantVurderer());

        var førsteSkjæringstidspunkt = LocalDate.now();
        var sluttFørstePeriode = LocalDate.now().plusMonths(3);
        var førstePeriode = vilkårBuilder.hentBuilderFor(førsteSkjæringstidspunkt, sluttFørstePeriode)
            .medUtfall(Utfall.IKKE_VURDERT);
        var andreSkjæringstidspunkt = LocalDate.now().plusMonths(4);
        var andrePeriode = vilkårBuilder.hentBuilderFor(andreSkjæringstidspunkt, LocalDate.now().plusMonths(7))
            .medUtfall(Utfall.IKKE_VURDERT);

        vilkårBuilder.leggTil(førstePeriode)
            .leggTil(andrePeriode);

        var vilkår = vilkårBuilder.build();

        assertThat(vilkår).isNotNull();
        assertThat(vilkår.getPerioder()).hasSize(2);
        assertThat(vilkår.getPerioder().stream().map(VilkårPeriode::getPeriode).map(DatoIntervallEntitet::getFomDato)).containsExactly(førsteSkjæringstidspunkt, andreSkjæringstidspunkt);
        assertThat(vilkår.getPerioder().stream().map(VilkårPeriode::getUtfall)).containsExactly(Utfall.IKKE_VURDERT, Utfall.IKKE_VURDERT);

        var oppdatertVilkårBuilder = new VilkårBuilder(vilkår).medKantIKantVurderer(new DefaultKantIKantVurderer());
        var oppdatertFørstePeriodeBuilder = oppdatertVilkårBuilder.hentBuilderFor(førsteSkjæringstidspunkt, sluttFørstePeriode)
            .medUtfall(Utfall.IKKE_OPPFYLT)
            .medUtfallOverstyrt(Utfall.OPPFYLT);
        oppdatertVilkårBuilder.leggTil(oppdatertFørstePeriodeBuilder);

        var oppdatertVilkår = oppdatertVilkårBuilder.build();

        assertThat(oppdatertVilkår).isNotNull();
        assertThat(oppdatertVilkår.getPerioder()).hasSize(2);

        assertThat(oppdatertVilkår.getPerioder().stream().map(VilkårPeriode::getPeriode).map(DatoIntervallEntitet::getFomDato)).containsExactly(førsteSkjæringstidspunkt, andreSkjæringstidspunkt);
        assertThat(oppdatertVilkår.getPerioder().stream().map(VilkårPeriode::getUtfall)).containsExactly(Utfall.IKKE_OPPFYLT, Utfall.IKKE_VURDERT);
        assertThat(oppdatertVilkår.getPerioder().stream().map(VilkårPeriode::getGjeldendeUtfall)).containsExactly(Utfall.OPPFYLT, Utfall.IKKE_VURDERT);

        var oppdatertVilkårBuilder2 = new VilkårBuilder(oppdatertVilkår).medKantIKantVurderer(new DefaultKantIKantVurderer());
        var oppdatertFørstePeriodeBuilder2 = oppdatertVilkårBuilder2.hentBuilderFor(førsteSkjæringstidspunkt, sluttFørstePeriode)
            .medUtfall(Utfall.OPPFYLT);
        oppdatertVilkårBuilder2.leggTil(oppdatertFørstePeriodeBuilder2);

        var oppdatertVilkår2 = oppdatertVilkårBuilder2.build();

        assertThat(oppdatertVilkår2).isNotNull();
        assertThat(oppdatertVilkår2.getPerioder()).hasSize(2);

        assertThat(oppdatertVilkår2.getPerioder().stream().map(VilkårPeriode::getPeriode).map(DatoIntervallEntitet::getFomDato)).containsExactly(førsteSkjæringstidspunkt, andreSkjæringstidspunkt);
        assertThat(oppdatertVilkår2.getPerioder().stream().map(VilkårPeriode::getUtfall)).containsExactly(Utfall.OPPFYLT, Utfall.IKKE_VURDERT);
        assertThat(oppdatertVilkår2.getPerioder().stream().map(VilkårPeriode::getGjeldendeUtfall)).containsExactly(Utfall.OPPFYLT, Utfall.IKKE_VURDERT);
    }


    @Test
    public void skal_få_to_perioder() {
        var vilkårBuilder = new VilkårBuilder(VilkårType.UNGDOMSPROGRAMVILKÅRET)
            .medKantIKantVurderer(new DefaultKantIKantVurderer());
        var førsteSkjæringstidspunkt = LocalDate.now();
        var sluttFørstePeriode = LocalDate.now().plusMonths(3);
        var førstePeriode = vilkårBuilder.hentBuilderFor(førsteSkjæringstidspunkt, sluttFørstePeriode)
            .medUtfall(Utfall.OPPFYLT);
        var andreSkjæringstidspunkt = LocalDate.now().plusMonths(3).plusDays(7);
        var andrePeriode = vilkårBuilder.hentBuilderFor(andreSkjæringstidspunkt, LocalDate.now().plusMonths(5))
            .medUtfall(Utfall.OPPFYLT);

        vilkårBuilder.leggTil(førstePeriode)
            .leggTil(andrePeriode);

        var vilkår = vilkårBuilder.build();
        assertThat(vilkår).isNotNull();
        assertThat(vilkår.getPerioder()).hasSize(2);
        assertThat(vilkår.getPerioder().stream().map(VilkårPeriode::getPeriode).map(DatoIntervallEntitet::getFomDato)).containsExactly(førsteSkjæringstidspunkt, andreSkjæringstidspunkt);
        assertThat(vilkår.getPerioder().stream().map(VilkårPeriode::getPeriode).map(DatoIntervallEntitet::getTomDato)).containsExactly(andreSkjæringstidspunkt.minusDays(7),
            LocalDate.now().plusMonths(5));
    }

    @Test
    public void skal_håndtere_tilbakestilling_av_periode() {
        var vilkårBuilder = new VilkårBuilder(VilkårType.UNGDOMSPROGRAMVILKÅRET)
            .medKantIKantVurderer(new DefaultKantIKantVurderer());

        var førsteSkjæringstidspunkt = LocalDate.now();
        var sluttFørstePeriode = LocalDate.now().plusMonths(3);
        var førstePeriode = vilkårBuilder.hentBuilderFor(førsteSkjæringstidspunkt, sluttFørstePeriode)
            .medUtfall(Utfall.OPPFYLT);
        var andreSkjæringstidspunkt = LocalDate.now().plusMonths(3).plusDays(7);
        var andrePeriode = vilkårBuilder.hentBuilderFor(andreSkjæringstidspunkt, LocalDate.now().plusMonths(5))
            .medUtfall(Utfall.OPPFYLT);

        vilkårBuilder.leggTil(førstePeriode)
            .leggTil(andrePeriode);

        var vilkår = vilkårBuilder.build();
        assertThat(vilkår).isNotNull();
        assertThat(vilkår.getPerioder()).hasSize(2);
        assertThat(vilkår.getPerioder().stream().map(VilkårPeriode::getPeriode).map(DatoIntervallEntitet::getFomDato)).containsExactly(førsteSkjæringstidspunkt, andreSkjæringstidspunkt);
        assertThat(vilkår.getPerioder().stream().map(VilkårPeriode::getPeriode).map(DatoIntervallEntitet::getTomDato)).containsExactly(andreSkjæringstidspunkt.minusDays(7),
            LocalDate.now().plusMonths(5));

        var vilkårTilbakestilt = new VilkårBuilder(vilkår)
            .medKantIKantVurderer(new DefaultKantIKantVurderer())
            .tilbakestill(DatoIntervallEntitet.fraOgMedTilOgMed(førsteSkjæringstidspunkt, førsteSkjæringstidspunkt.plusMonths(1)))
            .leggTil(new VilkårPeriodeBuilder()
                .medPeriode(førsteSkjæringstidspunkt.plusDays(10), førsteSkjæringstidspunkt.plusDays(14))
                .medUtfall(Utfall.IKKE_VURDERT))
            .build();

        assertThat(vilkårTilbakestilt).isNotNull();
        assertThat(vilkårTilbakestilt.getPerioder()).hasSize(3);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void skal_bare_tilbakestille_neste_segment_uten_å_endre_periodiseringen(boolean dummy) {
        var før = periode(1, 3);
        var fjernet = periode(4, 6);
        var neste = periode(7, 9);
        var etter = periode(10, 12);
        var utenNaboregel = builderMedVurdertePerioder(før, fjernet, neste, etter)
            .tilbakestill(fjernet, false).build();
        var builder = builderMedVurdertePerioder(før, fjernet, neste, etter).tilbakestill(fjernet);

        var perioder = dummy
            ? builder.somDummy().getTidslinje().segmenter().stream().map(s -> s.getValue().getVilkårPeriode()).toList()
            : builder.build().getPerioder();

        assertThat(perioder).extracting(VilkårPeriode::getPeriode)
            .containsExactlyElementsOf(utenNaboregel.getPerioder().stream().map(VilkårPeriode::getPeriode).toList())
            .containsExactly(før, neste, etter);
        assertThat(perioder).extracting(VilkårPeriode::getUtfall)
            .containsExactly(Utfall.OPPFYLT, Utfall.IKKE_VURDERT, Utfall.OPPFYLT);
    }

    @Test
    void skal_tilbakestille_hele_gjenværende_segment_etter_delvis_fjerning() {
        var vilkår = builderMedVurdertePerioder(periode(1, 12))
            .tilbakestill(periode(4, 6))
            .build();

        assertThat(vilkår.getPerioder()).extracting(VilkårPeriode::getPeriode)
            .containsExactly(periode(1, 3), periode(7, 12));
        assertThat(vilkår.getPerioder()).extracting(VilkårPeriode::getUtfall)
            .containsExactly(Utfall.OPPFYLT, Utfall.IKKE_VURDERT);
    }

    @Test
    void skal_beholde_segmentgrenser_selv_om_naboene_får_likt_utfall() {
        var builder = builderMedVurdertePerioder(periode(1, 3), periode(4, 6), periode(7, 9))
            .medKantIKantVurderer(new IngenVurdering());
        builder.leggTil(builder.hentBuilderFor(periode(7, 9)).medUtfall(Utfall.IKKE_VURDERT));

        var vilkår = builder.tilbakestill(periode(1, 3)).build();

        assertThat(vilkår.getPerioder()).extracting(VilkårPeriode::getPeriode)
            .containsExactly(periode(4, 6), periode(7, 9));
        assertThat(vilkår.getPerioder()).extracting(VilkårPeriode::getUtfall)
            .containsExactly(Utfall.IKKE_VURDERT, Utfall.IKKE_VURDERT);
    }

    @Test
    void skal_ikke_gjenopprette_segmentgrenser_som_vanlig_periodisering_har_fjernet() {
        var builder = builderMedVurdertePerioder(periode(1, 3), periode(4, 6));
        builder.tilbakestill(periode(1, 3))
            .leggTil(new VilkårPeriodeBuilder().medPeriode(periode(1, 3)).medUtfall(Utfall.IKKE_VURDERT));

        var vilkår = builder.build();

        assertThat(vilkår.getPerioder()).extracting(VilkårPeriode::getPeriode).containsExactly(periode(1, 6));
    }

    @Test
    void skal_tilbakestille_en_nabo_per_fjernet_periode_uten_kjedereaksjon() {
        var vilkår = builderMedVurdertePerioder(periode(1, 3), periode(4, 6), periode(7, 9),
            periode(10, 12), periode(13, 15), periode(16, 18))
            .tilbakestill(new TreeSet<>(Set.of(periode(1, 3), periode(10, 12))))
            .build();

        assertThat(vilkår.getPerioder()).extracting(VilkårPeriode::getPeriode)
            .containsExactly(periode(4, 6), periode(7, 9), periode(13, 15), periode(16, 18));
        assertThat(vilkår.getPerioder()).extracting(VilkårPeriode::getUtfall)
            .containsExactly(Utfall.IKKE_VURDERT, Utfall.OPPFYLT, Utfall.IKKE_VURDERT, Utfall.OPPFYLT);
    }

    @Test
    void skal_ikke_tilbakestille_nabo_ved_avkapping() {
        var fullstendigTidslinje = builderMedVurdertePerioder(periode(4, 9)).somDummy().getTidslinje();

        var vilkår = builderMedVurdertePerioder(periode(1, 3), periode(4, 6), periode(7, 9))
            .medFullstendigTidslinje(fullstendigTidslinje)
            .build();

        assertThat(vilkår.getPerioder()).extracting(VilkårPeriode::getPeriode)
            .containsExactly(periode(4, 6), periode(7, 9));
        assertThat(vilkår.getPerioder()).extracting(VilkårPeriode::getUtfall)
            .containsExactly(Utfall.OPPFYLT, Utfall.OPPFYLT);
    }

    @Test
    void skal_beholde_manuell_vurdering_og_overstyring_ved_nabotilbakestilling() {
        var builder = builderMedVurdertePerioder(periode(1, 3));
        builder.leggTil(new VilkårPeriodeBuilder()
            .medPeriode(periode(4, 6))
            .medUtfallManuell(Utfall.OPPFYLT)
            .medUtfallOverstyrt(Utfall.IKKE_OPPFYLT)
            .medAvslagsårsak(Avslagsårsak.IKKE_14A_VEDTAK, BistandsvilkårIkkeOppfyltÅrsak.KOMMET_I_ARBEID)
            .medBegrunnelse("Manuell begrunnelse")
            .medFritekstVurderingBrev("Tekst til brevet"));

        var neste = builder.tilbakestill(periode(1, 3)).build().getPerioder().getFirst();

        assertThat(neste.getPeriode()).isEqualTo(periode(4, 6));
        assertThat(neste.getUtfall()).isEqualTo(Utfall.IKKE_VURDERT);
        assertThat(neste.getErManueltVurdert()).isTrue();
        assertThat(neste.getGjeldendeUtfall()).isEqualTo(Utfall.IKKE_OPPFYLT);
        assertThat(neste.getAvslagsårsak()).isEqualTo(Avslagsårsak.IKKE_14A_VEDTAK);
        assertThat(neste.getIkkeOppfyltÅrsak()).isEqualTo(BistandsvilkårIkkeOppfyltÅrsak.KOMMET_I_ARBEID.getKode());
        assertThat(neste.getBegrunnelse()).isEqualTo("Manuell begrunnelse");
        assertThat(neste.getFritekstVurderingBrev()).isEqualTo("Tekst til brevet");
    }

    @Test
    void skal_håndtere_tomme_perioder_hull_og_manglende_etterfølger() {
        var vilkår = builderMedVurdertePerioder(periode(1, 2), periode(5, 6))
            .medKantIKantVurderer(new PåTversAvHelgErKantIKantVurderer())
            .tilbakestill(new TreeSet<>())
            .tilbakestill(periode(1, 2))
            .tilbakestill(periode(10, 12))
            .tilbakestill(DatoIntervallEntitet.fraOgMedTilOgMed(LocalDate.MAX, LocalDate.MAX))
            .build();

        assertThat(vilkår.getPerioder()).extracting(VilkårPeriode::getPeriode).containsExactly(periode(5, 6));
        assertThat(vilkår.getPerioder()).extracting(VilkårPeriode::getUtfall).containsExactly(Utfall.OPPFYLT);
    }

    private static VilkårBuilder builderMedVurdertePerioder(DatoIntervallEntitet... perioder) {
        var builder = new VilkårBuilder(VilkårType.BISTANDSVILKÅR)
            .medKantIKantVurderer(new DefaultKantIKantVurderer());
        for (var periode : perioder) {
            builder.leggTil(new VilkårPeriodeBuilder().medPeriode(periode).medUtfall(Utfall.OPPFYLT));
        }
        return builder;
    }

    private static DatoIntervallEntitet periode(int fomDag, int tomDag) {
        return DatoIntervallEntitet.fraOgMedTilOgMed(LocalDate.of(2026, 1, fomDag), LocalDate.of(2026, 1, tomDag));
    }

    @Test
    public void skal_få_periode_selv_om_denne_er_en_del_etterspurt_periode() {
        var vilkårBuilder = new VilkårBuilder(VilkårType.UNGDOMSPROGRAMVILKÅRET)
            .medKantIKantVurderer(new DefaultKantIKantVurderer());

        var førsteSkjæringstidspunkt = LocalDate.now();
        var sluttFørstePeriode = LocalDate.now().plusMonths(3);
        var førstePeriode = vilkårBuilder.hentBuilderFor(førsteSkjæringstidspunkt, sluttFørstePeriode)
            .medUtfall(Utfall.OPPFYLT);
        var andreSkjæringstidspunkt = LocalDate.now().plusMonths(3).plusDays(7);
        var andrePeriode = vilkårBuilder.hentBuilderFor(andreSkjæringstidspunkt, LocalDate.now().plusMonths(5))
            .medUtfall(Utfall.OPPFYLT);

        vilkårBuilder.leggTil(førstePeriode)
            .leggTil(andrePeriode);

        var vilkår = vilkårBuilder.build();
        assertThat(vilkår).isNotNull();
        assertThat(vilkår.getPerioder()).hasSize(2);
        assertThat(vilkår.getPerioder().stream().map(VilkårPeriode::getPeriode).map(DatoIntervallEntitet::getFomDato)).containsExactly(førsteSkjæringstidspunkt, andreSkjæringstidspunkt);
        assertThat(vilkår.getPerioder().stream().map(VilkårPeriode::getPeriode).map(DatoIntervallEntitet::getTomDato)).containsExactly(andreSkjæringstidspunkt.minusDays(7),
            LocalDate.now().plusMonths(5));

        var oppdateringBuilder = new VilkårBuilder(vilkår).medKantIKantVurderer(new DefaultKantIKantVurderer());
        var oppdatertFørsteSkjæringstidspunkt = førsteSkjæringstidspunkt.minusDays(10);
        oppdateringBuilder.leggTil(oppdateringBuilder.hentBuilderFor(oppdatertFørsteSkjæringstidspunkt, sluttFørstePeriode)
            .medUtfall(Utfall.IKKE_VURDERT));

        var oppdatertVilkår = oppdateringBuilder.build();
        assertThat(oppdatertVilkår).isNotNull();
        assertThat(oppdatertVilkår.getPerioder()).hasSize(2);
        assertThat(oppdatertVilkår.getPerioder().stream().map(VilkårPeriode::getPeriode).map(DatoIntervallEntitet::getFomDato)).containsExactly(oppdatertFørsteSkjæringstidspunkt,
            andreSkjæringstidspunkt);
        assertThat(oppdatertVilkår.getPerioder().stream().map(VilkårPeriode::getPeriode).map(DatoIntervallEntitet::getTomDato)).containsExactly(andreSkjæringstidspunkt.minusDays(7),
            LocalDate.now().plusMonths(5));
    }

    @Test
    public void skal_utvide_godkjent_periode_ved_ny_dag_til_vurdering() {
        var vilkårBuilder = new VilkårBuilder(VilkårType.UNGDOMSPROGRAMVILKÅRET)
            .medKantIKantVurderer(new DefaultKantIKantVurderer());

        var førsteSkjæringstidspunkt = LocalDate.now();
        var sluttFørstePeriode = LocalDate.now().plusMonths(3);
        var førstePeriode = vilkårBuilder.hentBuilderFor(førsteSkjæringstidspunkt, sluttFørstePeriode)
            .medUtfall(Utfall.OPPFYLT);
        var andreSkjæringstidspunkt = LocalDate.now().plusMonths(3).plusDays(7);
        var andrePeriode = vilkårBuilder.hentBuilderFor(andreSkjæringstidspunkt, LocalDate.now().plusMonths(5))
            .medUtfall(Utfall.OPPFYLT);

        vilkårBuilder.leggTil(førstePeriode)
            .leggTil(andrePeriode);

        var vilkår = vilkårBuilder.build();
        assertThat(vilkår).isNotNull();
        assertThat(vilkår.getPerioder()).hasSize(2);
        assertThat(vilkår.getPerioder().stream().map(VilkårPeriode::getPeriode).map(DatoIntervallEntitet::getFomDato)).containsExactly(førsteSkjæringstidspunkt, andreSkjæringstidspunkt);
        assertThat(vilkår.getPerioder().stream().map(VilkårPeriode::getPeriode).map(DatoIntervallEntitet::getTomDato)).containsExactly(andreSkjæringstidspunkt.minusDays(7),
            LocalDate.now().plusMonths(5));

        var oppdateringBuilder = new VilkårBuilder(vilkår).medKantIKantVurderer(new DefaultKantIKantVurderer());
        var nyPeriode = LocalDate.now().plusMonths(5).plusDays(1);
        oppdateringBuilder.leggTil(oppdateringBuilder.hentBuilderFor(nyPeriode, nyPeriode.plusDays(3))
            .medUtfall(Utfall.IKKE_VURDERT));

        var oppdatertVilkår = oppdateringBuilder.build();
        assertThat(oppdatertVilkår).isNotNull();
        assertThat(oppdatertVilkår.getPerioder()).hasSize(2);
    }

    @Test
    public void skal_utvide_godkjent_periode_ved_ny_dag_til_vurdering_selv_ved_overstyring() {
        var vilkårBuilder = new VilkårBuilder(VilkårType.UNGDOMSPROGRAMVILKÅRET)
            .medKantIKantVurderer(new DefaultKantIKantVurderer());

        var førsteSkjæringstidspunkt = LocalDate.now();
        var sluttFørstePeriode = LocalDate.now().plusMonths(3);
        var førstePeriode = vilkårBuilder.hentBuilderFor(førsteSkjæringstidspunkt, sluttFørstePeriode)
            .medUtfall(Utfall.IKKE_OPPFYLT)
            .medUtfallOverstyrt(Utfall.OPPFYLT);
        var andreSkjæringstidspunkt = LocalDate.now().plusMonths(3).plusDays(7);
        var andrePeriode = vilkårBuilder.hentBuilderFor(andreSkjæringstidspunkt, LocalDate.now().plusMonths(5))
            .medUtfall(Utfall.OPPFYLT);

        vilkårBuilder.leggTil(førstePeriode)
            .leggTil(andrePeriode);

        var vilkår = vilkårBuilder.build();
        assertThat(vilkår).isNotNull();
        assertThat(vilkår.getPerioder()).hasSize(2);
        assertThat(vilkår.getPerioder().stream().map(VilkårPeriode::getPeriode).map(DatoIntervallEntitet::getFomDato)).containsExactly(førsteSkjæringstidspunkt, andreSkjæringstidspunkt);
        assertThat(vilkår.getPerioder().stream().map(VilkårPeriode::getPeriode).map(DatoIntervallEntitet::getTomDato)).containsExactly(andreSkjæringstidspunkt.minusDays(7),
            LocalDate.now().plusMonths(5));

        var oppdateringBuilder = new VilkårBuilder(vilkår).medKantIKantVurderer(new DefaultKantIKantVurderer());
        var nyPeriode = LocalDate.now().plusMonths(5).plusDays(1);
        oppdateringBuilder.leggTil(oppdateringBuilder.hentBuilderFor(nyPeriode, nyPeriode.plusDays(3))
            .medUtfall(Utfall.IKKE_VURDERT));

        var oppdatertVilkår = oppdateringBuilder.build();
        assertThat(oppdatertVilkår).isNotNull();
        assertThat(oppdatertVilkår.getPerioder()).hasSize(2);
    }

    @Test
    public void skal_utvide_avslag_periode_ved_ny_dag_til_vurdering_selv_ved_overstyring() {
        var vilkårBuilder = new VilkårBuilder(VilkårType.UNGDOMSPROGRAMVILKÅRET)
            .medKantIKantVurderer(new PåTversAvHelgErKantIKantVurderer());

        var førsteSkjæringstidspunkt = finnNærmesteFraSammeDag(DayOfWeek.MONDAY, LocalDate.now().minusMonths(1));
        var sluttFørstePeriode = finnNærmeste(DayOfWeek.FRIDAY, førsteSkjæringstidspunkt);
        var førstePeriode = vilkårBuilder.hentBuilderFor(førsteSkjæringstidspunkt, sluttFørstePeriode)
            .medUtfall(Utfall.IKKE_OPPFYLT)
            .medUtfallOverstyrt(Utfall.OPPFYLT);

        vilkårBuilder.leggTil(førstePeriode);

        var vilkår = vilkårBuilder.build();
        assertThat(vilkår).isNotNull();
        assertThat(vilkår.getPerioder()).hasSize(1);
        assertThat(vilkår.getPerioder().stream().map(VilkårPeriode::getPeriode).map(DatoIntervallEntitet::getFomDato)).containsExactly(førsteSkjæringstidspunkt);

        var oppdateringBuilder = new VilkårBuilder(vilkår).medKantIKantVurderer(new PåTversAvHelgErKantIKantVurderer());
        var nyPeriode = finnNærmeste(DayOfWeek.MONDAY, sluttFørstePeriode);
        var sluttSistePeriode = nyPeriode.plusDays(3);
        oppdateringBuilder.leggTil(oppdateringBuilder.hentBuilderFor(nyPeriode, sluttSistePeriode)
            .medUtfall(Utfall.IKKE_VURDERT));

        var oppdatertVilkår = oppdateringBuilder.build();
        assertThat(oppdatertVilkår).isNotNull();
        assertThat(oppdatertVilkår.getPerioder()).hasSize(1);
        assertThat(oppdatertVilkår.getPerioder().stream().map(VilkårPeriode::getPeriode)).containsExactly(DatoIntervallEntitet.fraOgMedTilOgMed(førsteSkjæringstidspunkt, sluttSistePeriode));
    }

    @Test
    void håndter_oppdatering_av_utfall() throws Exception {
        var v1 = LocalDate.now();
        var v2 = v1.plusYears(18);

        var vilkårene1 = opprettVilkår(VilkårType.UNGDOMSPROGRAMVILKÅRET, Utfall.IKKE_OPPFYLT, Avslagsårsak.OPPHØRT_UNGDOMSPROGRAM, null, v1, v2);

        var timeline1 = vilkårene1.getVilkårTimeline(VilkårType.UNGDOMSPROGRAMVILKÅRET);
        assertThat(timeline1.getMinLocalDate()).isEqualTo(v1);
        assertThat(timeline1.getMaxLocalDate()).isEqualTo(v2);

        var vilkårene2 = opprettVilkår(VilkårType.UNGDOMSPROGRAMVILKÅRET, Utfall.OPPFYLT, null, vilkårene1, v1, v2);

        var timeline2 = vilkårene2.getVilkårTimeline(VilkårType.UNGDOMSPROGRAMVILKÅRET);
        assertThat(timeline2.getMinLocalDate()).isEqualTo(v1);
        assertThat(timeline2.getMaxLocalDate()).isEqualTo(v2);

    }

    private Vilkårene opprettVilkår(VilkårType utvidetrett, Utfall ikkeOppfylt, Avslagsårsak avslagsårsak, Vilkårene eksisterndeVilkårene, LocalDate v1, LocalDate v2) {
        var builder = new VilkårBuilder(utvidetrett);
        var vilkårPeriodeBuilder = builder
            .hentBuilderFor(v1, v2)
            .medUtfall(ikkeOppfylt)
            .medAvslagsårsak(avslagsårsak);

        builder.leggTil(vilkårPeriodeBuilder);

        var vr1 = eksisterndeVilkårene == null ? Vilkårene.builder() : Vilkårene.builderFraEksisterende(eksisterndeVilkårene);
        vr1.leggTil(builder);
        var vilkårene1 = vr1.build();
        return vilkårene1;
    }

    private LocalDate finnNærmesteFraSammeDag(DayOfWeek target, LocalDate date) {
        var startdato = finnNærmeste(DayOfWeek.TUESDAY, date);
        return finnNærmeste(target, startdato);
    }

    private LocalDate finnNærmeste(DayOfWeek target, LocalDate date) {
        var dayOfWeek = date.getDayOfWeek();
        if (target.equals(dayOfWeek)) {
            return date;
        }
        return finnNærmeste(target, date.plusDays(1));
    }

    @Test
    void skal_beholde_ikke_oppfylt_årsak_når_perioden_kopieres() {
        var vilkårBuilder = new VilkårBuilder(VilkårType.BISTANDSVILKÅR)
            .medKantIKantVurderer(new DefaultKantIKantVurderer());

        var periode = vilkårBuilder.hentBuilderFor(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))
            .medUtfallManuell(Utfall.IKKE_OPPFYLT)
            .medAvslagsårsak(Avslagsårsak.IKKE_14A_VEDTAK, BistandsvilkårIkkeOppfyltÅrsak.KOMMET_I_ARBEID);
        vilkårBuilder.leggTil(periode);
        var vilkår = vilkårBuilder.build();

        var oppdatertVilkårBuilder = new VilkårBuilder(vilkår).medKantIKantVurderer(new DefaultKantIKantVurderer());
        var oppdatertPeriode = oppdatertVilkårBuilder.hentBuilderFor(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))
            .medUtfallManuell(Utfall.IKKE_OPPFYLT)
            .medBegrunnelse("ny begrunnelse");
        oppdatertVilkårBuilder.leggTil(oppdatertPeriode);
        var oppdatertVilkår = oppdatertVilkårBuilder.build();

        var vilkårPeriode = oppdatertVilkår.getPerioder().iterator().next();
        assertThat(vilkårPeriode.getIkkeOppfyltÅrsak()).isEqualTo("KOMMET_I_ARBEID");
    }

    @Test
    void skal_ikke_slå_sammen_naboperioder_med_ulik_ikke_oppfylt_årsak() {
        var vilkårBuilder = new VilkårBuilder(VilkårType.BISTANDSVILKÅR)
            .medKantIKantVurderer(new DefaultKantIKantVurderer());

        var førstePeriode = vilkårBuilder.hentBuilderFor(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))
            .medUtfallManuell(Utfall.IKKE_OPPFYLT)
            .medBegrunnelse("samme begrunnelse")
            .medAvslagsårsak(Avslagsårsak.IKKE_14A_VEDTAK, BistandsvilkårIkkeOppfyltÅrsak.KOMMET_I_ARBEID);
        var andrePeriode = vilkårBuilder.hentBuilderFor(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28))
            .medUtfallManuell(Utfall.IKKE_OPPFYLT)
            .medBegrunnelse("samme begrunnelse")
            .medAvslagsårsak(Avslagsårsak.IKKE_14A_VEDTAK, BistandsvilkårIkkeOppfyltÅrsak.KOMMET_I_UTDANNING);
        vilkårBuilder.leggTil(førstePeriode).leggTil(andrePeriode);

        var vilkår = vilkårBuilder.build();

        assertThat(vilkår.getPerioder()).hasSize(2);
    }
}
