package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import no.nav.k9.felles.exception.ManglerTilgangException;
import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.ung.domenetjenester.arkiv.JournalpostInfo;
import no.nav.ung.kodeverk.Fagsystem;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.Saksnummer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PapirsøknadJournalpostKontrollTest {

    private static final AktørId SØKER = AktørId.dummy();
    private static final Saksnummer SAKSNUMMER = new Saksnummer("AVP123");

    private final PapirsøknadJournalpostKontroll kontroll = new PapirsøknadJournalpostKontroll();

    @Test
    void verifiserEier_godtar_journalpost_med_søkeren_som_bruker() {
        assertThatCode(() -> kontroll.verifiserEier(journalpost(SØKER, Journalstatus.MOTTATT, null), SØKER)).doesNotThrowAnyException();
    }

    @Test
    void verifiserEier_godtar_journalpost_uten_bruker() {
        assertThatCode(() -> kontroll.verifiserEier(journalpost(null, Journalstatus.MOTTATT, null), SØKER)).doesNotThrowAnyException();
    }

    @Test
    void verifiserEier_avviser_journalpost_med_en_annen_bruker() {
        assertThatThrownBy(() -> kontroll.verifiserEier(journalpost(AktørId.dummy(), Journalstatus.MOTTATT, null), SØKER))
            .isInstanceOf(ManglerTilgangException.class);
    }

    @Test
    void erAlleredeJournalførtMotSaken_er_false_for_mottatt_inngående_journalpost() {
        assertThat(kontroll.erAlleredeJournalførtMotSaken(journalpost(SØKER, Journalstatus.MOTTATT, null), SAKSNUMMER)).isFalse();
    }

    @Test
    void erAlleredeJournalførtMotSaken_er_true_når_originalen_er_journalført_mot_saken() {
        assertThat(kontroll.erAlleredeJournalførtMotSaken(journalpost(SØKER, Journalstatus.JOURNALFOERT, SAKSNUMMER), SAKSNUMMER)).isTrue();
    }

    @Test
    void validerIkkeJournalførMotAnnenSak_gir_konflikt_når_originalen_er_journalført_mot_en_annen_ung_sak() {
        assertThatThrownBy(() -> kontroll.validerIkkeJournalførMotAnnenSak(journalpost(SØKER, Journalstatus.JOURNALFOERT, new Saksnummer("ANNEN1")), SAKSNUMMER))
            .isInstanceOfSatisfying(PapirsøknadAvvistException.class, e -> assertThat(e.getÅrsak()).isEqualTo(PapirsøknadAvvistException.Årsak.KONFLIKT))
            .hasMessageContaining("ANNEN1");
    }

    @Test
    void godtar_kobling_av_original_som_er_journalført_i_et_annet_fagsystem() {
        var original = journalpost(SØKER, Journalstatus.JOURNALFOERT, new Saksnummer("ANNEN1"));
        original.setFagsakSystem("FS22");

        assertThat(kontroll.erAlleredeJournalførtMotSaken(original, SAKSNUMMER)).isFalse();
        assertThatCode(() -> kontroll.validerIkkeJournalførMotAnnenSak(original, SAKSNUMMER)).doesNotThrowAnyException();
    }

    @Test
    void erAlleredeJournalførtMotSaken_gir_konflikt_når_originalen_ikke_er_inngående() {
        JournalpostInfo utgående = journalpost(SØKER, Journalstatus.MOTTATT, null);
        utgående.setType("U");
        assertKonflikt(utgående);
    }

    @Test
    void erAlleredeJournalførtMotSaken_gir_konflikt_når_originalen_er_feilregistrert() {
        assertKonflikt(journalpost(SØKER, Journalstatus.FEILREGISTRERT, null));
    }

    @Test
    void verifiserJournalførtMotSaken_godtar_original_som_er_journalført_mot_saken() {
        assertThatCode(() -> kontroll.verifiserJournalførtMotSaken(journalpost(SØKER, Journalstatus.JOURNALFOERT, SAKSNUMMER), SAKSNUMMER))
            .doesNotThrowAnyException();
    }

    @Test
    void verifiserJournalførtMotSaken_avviser_original_som_ikke_er_journalført() {
        assertThatThrownBy(() -> kontroll.verifiserJournalførtMotSaken(journalpost(SØKER, Journalstatus.MOTTATT, null), SAKSNUMMER))
            .isInstanceOfSatisfying(PapirsøknadAvvistException.class, e -> assertThat(e.getÅrsak()).isEqualTo(PapirsøknadAvvistException.Årsak.UGYLDIG));
    }

    private void assertKonflikt(JournalpostInfo original) {
        assertThatThrownBy(() -> kontroll.erAlleredeJournalførtMotSaken(original, SAKSNUMMER))
            .isInstanceOfSatisfying(PapirsøknadAvvistException.class, e -> assertThat(e.getÅrsak()).isEqualTo(PapirsøknadAvvistException.Årsak.KONFLIKT));
    }

    private static JournalpostInfo journalpost(AktørId bruker, Journalstatus status, Saksnummer sak) {
        var info = new JournalpostInfo();
        info.setJournalpostId("999");
        info.setType("I");
        info.setJournalstatus(status);
        if (bruker != null) {
            info.setIdent(bruker);
        }
        if (sak != null) {
            info.setFagsakSystem(Fagsystem.UNG_SAK.getOffisiellKode());
            info.setFagsakId(sak.getVerdi());
        }
        return info;
    }
}
