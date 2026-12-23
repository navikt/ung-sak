package no.nav.ung.sak.behandlingslager.behandling.vilkår;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;

class MaksDagerMellomKantIKantVurdererTest {

    private static final LocalDate TOM = LocalDate.of(2026, 1, 10);
    private static final DatoIntervallEntitet FØRSTE = DatoIntervallEntitet.fraOgMedTilOgMed(TOM.minusDays(9), TOM);

    private final MaksDagerMellomKantIKantVurderer vurderer = new MaksDagerMellomKantIKantVurderer(5);

    @Test
    void skal_koble_sammen_perioder_som_grenser_til_hverandre() {
        assertThat(vurderer.erKantIKant(FØRSTE, periodeEtterHull(0))).isTrue();
    }

    @Test
    void skal_koble_sammen_når_hullet_er_lik_grensen() {
        assertThat(vurderer.erKantIKant(FØRSTE, periodeEtterHull(5))).isTrue();
    }

    @Test
    void skal_ikke_koble_sammen_når_hullet_er_større_enn_grensen() {
        assertThat(vurderer.erKantIKant(FØRSTE, periodeEtterHull(6))).isFalse();
    }

    @Test
    void skal_gi_samme_svar_uavhengig_av_rekkefølge() {
        assertThat(vurderer.erKantIKant(periodeEtterHull(5), FØRSTE)).isTrue();
        assertThat(vurderer.erKantIKant(periodeEtterHull(6), FØRSTE)).isFalse();
    }

    @Test
    void skal_ikke_koble_sammen_overlappende_perioder() {
        var overlappende = DatoIntervallEntitet.fraOgMedTilOgMed(TOM, TOM.plusDays(5));

        assertThat(vurderer.erKantIKant(FØRSTE, overlappende)).isFalse();
    }

    @Test
    void skal_kun_koble_sammen_tilstøtende_perioder_når_grensen_er_null() {
        var utenHull = new MaksDagerMellomKantIKantVurderer(0);

        assertThat(utenHull.erKantIKant(FØRSTE, periodeEtterHull(0))).isTrue();
        assertThat(utenHull.erKantIKant(FØRSTE, periodeEtterHull(1))).isFalse();
    }

    @Test
    void skal_feile_ved_negativ_grense() {
        assertThatThrownBy(() -> new MaksDagerMellomKantIKantVurderer(-1))
            .isInstanceOf(IllegalArgumentException.class);
    }

    private static DatoIntervallEntitet periodeEtterHull(int dagerMellom) {
        var fom = TOM.plusDays(dagerMellom + 1L);
        return DatoIntervallEntitet.fraOgMedTilOgMed(fom, fom.plusDays(9));
    }
}
