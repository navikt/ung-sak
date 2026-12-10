package no.nav.ung.kodeverk.dokument;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class DokumentStatusTest {

    @Test
    void utsatt_behandling_skal_bruke_kort_lagringskode() {
        assertThat(DokumentStatus.UTSATT_BEHANDLING.getKode()).isEqualTo("UTSATT").hasSizeLessThanOrEqualTo(10);
        assertThat(DokumentStatus.fraKode("UTSATT")).isEqualTo(DokumentStatus.UTSATT_BEHANDLING);
    }

    @Test
    void søknader_skal_kunne_utsettes_frigis_og_utsettes_på_nytt() {
        assertThat(DokumentStatus.MOTTATT.erGyldigTransisjon(DokumentStatus.UTSATT_BEHANDLING)).isTrue();
        assertThat(DokumentStatus.UTSATT_BEHANDLING.erGyldigTransisjon(DokumentStatus.BEHANDLER)).isTrue();
        assertThat(DokumentStatus.BEHANDLER.erGyldigTransisjon(DokumentStatus.UTSATT_BEHANDLING)).isTrue();
        assertThat(DokumentStatus.UTSATT_BEHANDLING.erGyldigTransisjon(DokumentStatus.GYLDIG)).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = DokumentStatus.class, names = {"GYLDIG", "HENLAGT", "UGYLDIG"})
    void ferdige_dokumenter_skal_ikke_kunne_utsettes(DokumentStatus status) {
        assertThat(status.erGyldigTransisjon(DokumentStatus.UTSATT_BEHANDLING)).isFalse();
    }
}
