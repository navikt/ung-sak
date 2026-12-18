package no.nav.ung.domenetjenester.arkiv.soknad;

import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.søknad.JsonUtils;
import no.nav.k9.søknad.Søknad;
import no.nav.k9.søknad.felles.Kildesystem;
import no.nav.k9.søknad.felles.Versjon;
import no.nav.k9.søknad.felles.type.SøknadId;
import no.nav.k9.søknad.felles.type.Språk;
import no.nav.k9.søknad.felles.personopplysninger.Søker;
import no.nav.k9.søknad.felles.type.NorskIdentitetsnummer;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.Aktivitetspenger;
import no.nav.ung.domenetjenester.arkiv.VurderStrukturertDokumentTask;
import no.nav.ung.fordel.handler.MottattMelding;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class VurderStrukturertSøknadTest {

    @Test
    void skal_bruke_papiroriginalens_mottaksdato_for_punsjet_aktivitetspengesøknad() {
        var papirMottatt = LocalDateTime.of(2026, 4, 20, 0, 30);
        var punsjet = papirMottatt.plusDays(10);
        var melding = new MottattMelding(ProsessTaskData.forProsessTask(VurderStrukturertDokumentTask.class).medSekvens("1"));
        melding.setForsendelseMottattTidspunkt(punsjet);
        var søknad = søknad(papirMottatt).medKildesystem(Kildesystem.PUNSJ);

        var nesteSteg = new VurderStrukturertSøknad().håndtertSøknad(melding, JsonUtils.toString(søknad));

        assertThat(nesteSteg.getForsendelseMottattTidspunkt()).contains(papirMottatt);
    }

    @Test
    void skal_ikke_endre_mottaksdato_for_ordinær_digital_søknad() {
        var registrert = LocalDateTime.of(2026, 5, 1, 10, 0);
        var melding = new MottattMelding(ProsessTaskData.forProsessTask(VurderStrukturertDokumentTask.class).medSekvens("1"));
        melding.setForsendelseMottattTidspunkt(registrert);

        var nesteSteg = new VurderStrukturertSøknad().håndtertSøknad(melding, JsonUtils.toString(søknad(registrert.minusDays(1))));

        assertThat(nesteSteg.getForsendelseMottattTidspunkt()).contains(registrert);
    }

    private static Søknad søknad(LocalDateTime mottatt) {
        return new Søknad()
            .medSøknadId(SøknadId.of("00000000-0000-0000-0000-000000000001"))
            .medVersjon(Versjon.of("1.0.0"))
            .medSpråk(Språk.NORSK_BOKMÅL)
            .medSøker(new Søker(NorskIdentitetsnummer.of("00000000000")))
            .medMottattDato(mottatt.atZone(ZoneId.of("Europe/Oslo")))
            .medYtelse(new Aktivitetspenger().medSøknadsperiodeFom(LocalDate.of(2026, 5, 1)));
    }
}
