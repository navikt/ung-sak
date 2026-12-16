package no.nav.ung.ytelse.aktivitetspenger.vilkår.avklaring;

import no.nav.ung.kodeverk.varsel.EtterlysningStatus;
import no.nav.ung.kodeverk.vilkår.*;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårJsonObjectMapper;
import no.nav.ung.sak.behandlingslager.vilkårsavklaring.VilkårPeriodeAvklaring;
import no.nav.ung.sak.behandlingslager.vilkårsavklaring.VilkårPeriodeAvklaringForeslått;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.etterlysning.EtterlysningData;
import no.nav.ung.sak.etterlysning.UttalelseData;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class VilkårsavklaringUtfallUtlederTest {

    private static final DatoIntervallEntitet PERIODE = DatoIntervallEntitet.fraOgMedTilOgMed(
        LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 31));
    private static final UUID AVKLARING_REFERANSE = UUID.randomUUID();

    private static final IkkeOppfyltDetaljertÅrsak AUTOMATISERBAR = BostedsvilkårIkkeOppfyltÅrsak.IKKE_BOSATTADRESSE_I_TRONDHEIM;
    private static final IkkeOppfyltDetaljertÅrsak KREVER_FRITEKST = BostedsvilkårIkkeOppfyltÅrsak.ANNET;
    private static final IkkeOppfyltDetaljertÅrsak UTEN_AVSLAGSÅRSAK = BistandsvilkårIkkeOppfyltÅrsak.UDEFINERT;

    private static final String BOSTED_KILDE = BostedsavklaringKildeType.FOLKEREGISTER.getKode();
    private static final String BISTAND_KILDE = BistandsavklaringKildeType.BRUKER.getKode();
    private static final String LIVSOPPHOLD_KILDE = AndreLivsoppholdsytelserAvklaringKildeType.NAV.getKode();

    @Test
    void skal_avslå_automatisk_når_varslet_avklaring_har_maskinell_årsak_uten_uttalelse() {
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, true))
            .medEtterlysning(etterlysning(EtterlysningStatus.MOTTATT_SVAR, false));

        assertThat(utleder.utledUtfall()).containsExactly(VilkårsavklaringUtfall.AVSLÅS_AUTOMATISK);
    }

    @Test
    void skal_avslå_automatisk_når_etterlysning_er_utløpt_uten_svar() {
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, true))
            .medEtterlysning(etterlysning(EtterlysningStatus.UTLØPT, false));

        assertThat(utleder.utledUtfall()).containsExactly(VilkårsavklaringUtfall.AVSLÅS_AUTOMATISK);
        assertThat(utleder.utledBegrunnelse()).isEqualTo(
            "Svarfrist utløpt. Saken behandles automatisk. Legger til grunn samme årsak som i varsel til bruker.");
    }

    @Test
    void skal_vurderes_manuelt_når_etterlysning_mangler() {
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR,
            avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, true));

        assertThat(utleder.utledUtfall()).containsExactly(VilkårsavklaringUtfall.VURDERES_MANUELT_ETTER_AVKLARING);
    }

    @Test
    void skal_bygge_automatisk_begrunnelse_for_svar_uten_uttalelse() {
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, true))
            .medEtterlysning(etterlysning(EtterlysningStatus.MOTTATT_SVAR, false));

        assertThat(utleder.utledBegrunnelse()).isEqualTo(
            "Oppgaven besvart uten uttalelse. Saken behandles automatisk. Legger til grunn samme årsak som i varsel til bruker.");
    }

    @Test
    void skal_vente_når_etterlysning_er_opprettet_eller_venter() {
        var avklaring = avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, true);

        assertThat(utleder(VilkårType.BOSTEDSVILKÅR, avklaring)
            .medEtterlysning(etterlysning(EtterlysningStatus.OPPRETTET, false)).utledUtfall())
            .containsExactly(VilkårsavklaringUtfall.VENTER_PÅ_UTTALELSE_FRA_BRUKER);
        assertThat(utleder(VilkårType.BOSTEDSVILKÅR, avklaring)
            .medEtterlysning(etterlysning(EtterlysningStatus.VENTER, true)).utledUtfall())
            .containsExactly(VilkårsavklaringUtfall.VENTER_PÅ_UTTALELSE_FRA_BRUKER);
    }

    @Test
    void skal_vente_når_etterlysning_med_annen_grunnlagsreferanse_venter() {
        var avklaring = avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, true);
        var ventende = etterlysning(UUID.randomUUID(), EtterlysningStatus.VENTER, false);
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, avklaring)
            .medEtterlysninger(List.of(ventende, etterlysning(EtterlysningStatus.UTLØPT, false)));

        assertThat(utleder.utledUtfall()).containsExactly(VilkårsavklaringUtfall.VENTER_PÅ_UTTALELSE_FRA_BRUKER);
        assertThat(utleder.tilRegelInput().etterlysninger())
            .extracting(VilkårsavklaringUtfallUtleder.EtterlysningRegelInput::relevans)
            .containsExactly(VilkårsavklaringUtfallUtleder.EtterlysningRelevans.BENYTTET, VilkårsavklaringUtfallUtleder.EtterlysningRelevans.BENYTTET);
    }

    @Test
    void skal_vente_når_etterlysning_venter_uten_avklaring() {
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, null)
            .medEtterlysning(etterlysning(EtterlysningStatus.OPPRETTET, false));

        assertThat(utleder.utledUtfall()).containsExactly(VilkårsavklaringUtfall.VENTER_PÅ_UTTALELSE_FRA_BRUKER);
    }

    @Test
    void skal_bruke_seneste_frist_blant_ventende_etterlysninger() {
        var senestFrist = LocalDateTime.of(2025, 2, 10, 12, 0);
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, null)
            .medEtterlysninger(List.of(
                etterlysning(EtterlysningStatus.VENTER, false),
                etterlysning(UUID.randomUUID(), EtterlysningStatus.VENTER, senestFrist),
                etterlysning(UUID.randomUUID(), EtterlysningStatus.UTLØPT, LocalDateTime.of(2025, 3, 1, 12, 0))));

        assertThat(utleder.getFrist()).isEqualTo(senestFrist);
    }

    @Test
    void skal_vurderes_manuelt_når_bruker_har_gitt_uttalelse() {
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, true))
            .medEtterlysning(etterlysning(EtterlysningStatus.MOTTATT_SVAR, true));

        assertThat(utleder.utledUtfall()).containsExactly(VilkårsavklaringUtfall.VURDERES_MANUELT_ETTER_AVKLARING);
    }

    @Test
    void skal_ikke_gi_utfall_uten_avklaring_eller_ny_søknadsperiode() {
        assertThat(utleder(VilkårType.BOSTEDSVILKÅR, null).utledUtfall()).isEmpty();
    }

    @Test
    void skal_vurderes_manuelt_som_ny_søknadsperiode_uten_avklaring() {
        assertThat(utleder(VilkårType.BOSTEDSVILKÅR, null).medNySøknadsperiode().utledUtfall())
            .containsExactly(VilkårsavklaringUtfall.VURDERES_MANUELT_NY_PERIODE);
    }

    @Test
    void skal_gi_både_automatisk_avslag_og_vurdering_av_ny_søknadsperiode() {
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, true))
            .medEtterlysning(etterlysning(EtterlysningStatus.UTLØPT, false))
            .medNySøknadsperiode();

        assertThat(utleder.utledUtfall())
            .containsExactly(VilkårsavklaringUtfall.AVSLÅS_AUTOMATISK, VilkårsavklaringUtfall.VURDERES_MANUELT_NY_PERIODE);
    }

    @Test
    void skal_gi_både_manuell_vurdering_av_avklaring_og_av_ny_søknadsperiode() {
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, true))
            .medEtterlysning(etterlysning(EtterlysningStatus.MOTTATT_SVAR, true))
            .medNySøknadsperiode();

        assertThat(utleder.utledUtfall())
            .containsExactly(VilkårsavklaringUtfall.VURDERES_MANUELT_ETTER_AVKLARING, VilkårsavklaringUtfall.VURDERES_MANUELT_NY_PERIODE);
    }

    @Test
    void skal_vente_og_spore_ny_søknadsperiode() {
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, true))
            .medEtterlysning(etterlysning(EtterlysningStatus.VENTER, false))
            .medNySøknadsperiode();

        assertThat(utleder.utledUtfall())
            .containsExactly(VilkårsavklaringUtfall.VENTER_PÅ_UTTALELSE_FRA_BRUKER, VilkårsavklaringUtfall.VURDERES_MANUELT_NY_PERIODE);
    }

    @Test
    void skal_vurderes_manuelt_når_årsak_krever_fritekst() {
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, avklaring(VilkårType.BOSTEDSVILKÅR, KREVER_FRITEKST, BOSTED_KILDE, true))
            .medEtterlysning(etterlysning(EtterlysningStatus.UTLØPT, false));

        assertThat(utleder.utledUtfall()).containsExactly(VilkårsavklaringUtfall.VURDERES_MANUELT_ETTER_AVKLARING);
    }

    @Test
    void skal_vurderes_manuelt_når_årsak_mangler_avslagsårsak() {
        var utleder = utleder(VilkårType.BISTANDSVILKÅR, avklaring(VilkårType.BISTANDSVILKÅR, UTEN_AVSLAGSÅRSAK, BISTAND_KILDE, true))
            .medEtterlysning(etterlysning(EtterlysningStatus.UTLØPT, false));

        assertThat(utleder.utledUtfall()).containsExactly(VilkårsavklaringUtfall.VURDERES_MANUELT_ETTER_AVKLARING);
    }

    @Test
    void skal_avslå_automatisk_når_livsoppholdsytelsen_er_valgt_med_standardårsak() {
        var utleder = utleder(VilkårType.ANDRE_LIVSOPPHOLDSYTELSER_VILKÅR,
            avklaring(VilkårType.ANDRE_LIVSOPPHOLDSYTELSER_VILKÅR, AndreLivsoppholdsytelserIkkeOppfyltÅrsak.MOTTAR_DAGPENGER, LIVSOPPHOLD_KILDE, true))
            .medEtterlysning(etterlysning(EtterlysningStatus.UTLØPT, false));

        assertThat(utleder.utledUtfall()).containsExactly(VilkårsavklaringUtfall.AVSLÅS_AUTOMATISK);
    }

    @Test
    void mottar_annen_ytelse_skal_avslås_automatisk_fordi_den_ikke_regnes_som_fritekstbegrunnelse() {
        var avklaring = avklaring(VilkårType.ANDRE_LIVSOPPHOLDSYTELSER_VILKÅR, AndreLivsoppholdsytelserIkkeOppfyltÅrsak.MOTTAR_ANNEN_YTELSE, LIVSOPPHOLD_KILDE, true);

        assertThat(utleder(VilkårType.ANDRE_LIVSOPPHOLDSYTELSER_VILKÅR, avklaring)
            .medEtterlysning(etterlysning(EtterlysningStatus.UTLØPT, false)).utledUtfall())
            .as("ytelsen står kun i fritekst, så saksbehandler må vurdere den")
            .containsExactly(VilkårsavklaringUtfall.AVSLÅS_AUTOMATISK);

        assertThat(utleder(VilkårType.ANDRE_LIVSOPPHOLDSYTELSER_VILKÅR, avklaring)
            .medEtterlysning(etterlysning(EtterlysningStatus.MOTTATT_SVAR, false)).utledUtfall())
            .containsExactly(VilkårsavklaringUtfall.AVSLÅS_AUTOMATISK);
    }

    @Test
    void skal_vurderes_manuelt_når_saksbehandler_har_valgt_å_ikke_varsle() {
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, false));

        assertThat(utleder.utledUtfall()).containsExactly(VilkårsavklaringUtfall.VURDERES_MANUELT_ETTER_AVKLARING);
    }

    @Test
    void skal_gi_regelinput_for_utløpt_etterlysning() {
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, true))
            .medEtterlysning(etterlysning(EtterlysningStatus.UTLØPT, false));

        var input = utleder.tilRegelInput();

        assertThat(input.etterlysninger()).singleElement().satisfies(e -> {
            assertThat(e.status()).isEqualTo(EtterlysningStatus.UTLØPT);
            assertThat(e.harUttalelse()).isNull();
            assertThat(e.relevans()).isEqualTo(VilkårsavklaringUtfallUtleder.EtterlysningRelevans.BENYTTET);
        });
    }

    @Test
    void skal_gi_regelinput_for_tom_bekreftelse() {
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, true))
            .medEtterlysning(etterlysning(EtterlysningStatus.MOTTATT_SVAR, false));

        var input = utleder.tilRegelInput();

        assertThat(input.etterlysninger()).singleElement().satisfies(e -> {
            assertThat(e.status()).isEqualTo(EtterlysningStatus.MOTTATT_SVAR);
            assertThat(e.harUttalelse()).isFalse();
            assertThat(e.relevans()).isEqualTo(VilkårsavklaringUtfallUtleder.EtterlysningRelevans.BENYTTET);
        });
    }

    @Test
    void skal_gi_regelinput_for_uttalelse() {
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, true))
            .medEtterlysning(etterlysning(EtterlysningStatus.MOTTATT_SVAR, true));

        var input = utleder.tilRegelInput();

        assertThat(input.etterlysninger()).singleElement()
            .extracting(VilkårsavklaringUtfallUtleder.EtterlysningRegelInput::harUttalelse)
            .isEqualTo(true);
        assertThat(utleder.tilRegelsporing().input()).doesNotContain("uenig");
    }

    @Test
    void skal_spore_alle_etterlysninger_men_bruke_bare_relevant_etterlysning_i_utfallet() {
        var avklaring = avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, true);
        var utdatert = etterlysning(UUID.randomUUID(), EtterlysningStatus.MOTTATT_SVAR, true);
        var aktiv = etterlysning(EtterlysningStatus.MOTTATT_SVAR, false);
        var utleder = new VilkårsavklaringUtfallUtleder(VilkårType.BOSTEDSVILKÅR, avklaring)
            .medEtterlysninger(List.of(utdatert, aktiv));

        var input = utleder.tilRegelInput();

        assertThat(input.etterlysninger())
            .extracting(VilkårsavklaringUtfallUtleder.EtterlysningRegelInput::grunnlagsreferanse)
            .containsExactly(utdatert.grunnlagsreferanse(), aktiv.grunnlagsreferanse());
        assertThat(input.etterlysninger())
            .extracting(VilkårsavklaringUtfallUtleder.EtterlysningRegelInput::relevans)
            .containsExactly(VilkårsavklaringUtfallUtleder.EtterlysningRelevans.IGNORERT, VilkårsavklaringUtfallUtleder.EtterlysningRelevans.BENYTTET);
        assertThat(utleder.utledUtfall()).containsExactly(VilkårsavklaringUtfall.AVSLÅS_AUTOMATISK);
    }

    @Test
    void skal_ignorere_etterlysning_som_har_en_annen_grunnlagsreferanse() {
        var avklaring = avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, true);
        var etterlysning = etterlysning(UUID.randomUUID(), EtterlysningStatus.MOTTATT_SVAR, false);
        var utleder = new VilkårsavklaringUtfallUtleder(VilkårType.BOSTEDSVILKÅR, avklaring)
            .medEtterlysninger(List.of(etterlysning));

        var input = utleder.tilRegelInput();

        assertThat(input.etterlysninger()).singleElement()
            .extracting(VilkårsavklaringUtfallUtleder.EtterlysningRegelInput::relevans)
            .isEqualTo(VilkårsavklaringUtfallUtleder.EtterlysningRelevans.IGNORERT);
        assertThat(utleder.utledUtfall()).containsExactly(VilkårsavklaringUtfall.VURDERES_MANUELT_ETTER_AVKLARING);
    }

    @Test
    void skal_gi_regelinput_når_det_ikke_er_varslet() {
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, false));

        var input = utleder.tilRegelInput();

        assertThat(input.skalSendeVarsel()).isFalse();
        assertThat(input.etterlysninger()).isEmpty();
    }

    @Test
    void skal_gi_regelinput_uten_avklaring() {
        var input = utleder(VilkårType.BOSTEDSVILKÅR, null).tilRegelInput();

        assertThat(input.avklaringReferanse()).isNull();
        assertThat(input.ikkeOppfyltÅrsak()).isNull();
        assertThat(input.nySøknadsperiode()).isFalse();
    }

    @Test
    void skal_gi_regelinput_for_ny_søknadsperiode() {
        var input = utleder(VilkårType.BOSTEDSVILKÅR, null).medNySøknadsperiode().tilRegelInput();

        assertThat(input.nySøknadsperiode()).isTrue();
    }

    @Test
    void skal_gi_regelevaluering_med_utfallet() {
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, true))
            .medEtterlysning(etterlysning(EtterlysningStatus.UTLØPT, false));

        assertThat(utleder.tilRegelEvaluering().utfall()).isEqualTo(utleder.utledUtfall());
    }

    @Test
    void skal_gi_regelsporing_som_kan_leses_tilbake() {
        var utleder = utleder(VilkårType.BOSTEDSVILKÅR, avklaring(VilkårType.BOSTEDSVILKÅR, AUTOMATISERBAR, BOSTED_KILDE, true))
            .medEtterlysning(etterlysning(EtterlysningStatus.MOTTATT_SVAR, true))
            .medNySøknadsperiode();
        var json = new VilkårJsonObjectMapper();

        var regelsporing = utleder.tilRegelsporing();
        var lestInput = json.readValue(regelsporing.input(), VilkårsavklaringUtfallUtleder.RegelInput.class);
        var lestEvaluering = json.readValue(regelsporing.evaluering(), VilkårsavklaringUtfallUtleder.RegelEvaluering.class);

        assertThat(lestInput).isEqualTo(utleder.tilRegelInput());
        assertThat(lestEvaluering).isEqualTo(utleder.tilRegelEvaluering());
    }

    private static VilkårsavklaringUtfallUtleder utleder(VilkårType vilkårType, VilkårPeriodeAvklaring avklaring) {
        return new VilkårsavklaringUtfallUtleder(vilkårType, avklaring);
    }

    private static VilkårPeriodeAvklaring avklaring(VilkårType vilkårType, IkkeOppfyltDetaljertÅrsak årsak, String kildeKode, boolean skalSendeVarsel) {
        return new VilkårPeriodeAvklaringForeslått(
            AVKLARING_REFERANSE,
            PERIODE,
            årsak.getKode(),
            skalSendeVarsel,
            skalSendeVarsel ? "fritekst" : null,
            skalSendeVarsel ? null : "begrunnelse for ikke varsel",
            AvklaringKilde.fraKode(vilkårType, kildeKode),
            null,
            "Z999999",
            LocalDateTime.of(2025, 1, 5, 12, 0),
            Avklaringtype.AVSLAG);
    }

    private static EtterlysningData etterlysning(EtterlysningStatus status, boolean harUttalelse) {
        return etterlysning(AVKLARING_REFERANSE, status, harUttalelse);
    }

    private static EtterlysningData etterlysning(UUID grunnlagsreferanse, EtterlysningStatus status, boolean harUttalelse) {
        var uttalelse = status == EtterlysningStatus.MOTTATT_SVAR
            ? new UttalelseData(harUttalelse, harUttalelse ? "uenig" : null, null)
            : null;
        return new EtterlysningData(status, LocalDateTime.of(2025, 1, 20, 12, 0), grunnlagsreferanse, PERIODE,
            LocalDateTime.of(2025, 1, 6, 12, 0), uttalelse);
    }

    private static EtterlysningData etterlysning(UUID grunnlagsreferanse, EtterlysningStatus status, LocalDateTime frist) {
        return new EtterlysningData(status, frist, grunnlagsreferanse, PERIODE, LocalDateTime.of(2025, 1, 6, 12, 0), null);
    }
}
