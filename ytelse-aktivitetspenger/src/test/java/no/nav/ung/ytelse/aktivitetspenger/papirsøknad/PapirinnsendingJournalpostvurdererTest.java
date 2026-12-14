package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.k9.felles.integrasjon.saf.Kanal;
import no.nav.k9.felles.integrasjon.saf.Tema;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.ung.domenetjenester.arkiv.HentDataFraJoarkTask;
import no.nav.ung.domenetjenester.arkiv.JournalføringHendelsetype;
import no.nav.ung.domenetjenester.arkiv.JournalpostInfo;
import no.nav.ung.fordel.handler.MottattMelding;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.sak.typer.JournalpostId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

class PapirinnsendingJournalpostvurdererTest {
    private final PapirinnsendingJournalpostvurderer vurderer = new PapirinnsendingJournalpostvurderer();

    @ParameterizedTest
    @EnumSource(value = JournalføringHendelsetype.class, names = {"MOTTATT", "TEMA_ENDRET", "ENDELING_JOURNALFØRT"})
    void skal_håndtere_original_i_vurdererkjeden(JournalføringHendelsetype hendelse) {
        var melding = new MottattMelding(new ProsessTaskData(HentDataFraJoarkTask.class).medSekvens("1"));
        melding.setJournalPostId(new JournalpostId("654321"));
        melding.getProsessTaskData().setGruppe("papirtest");
        melding.setJournalføringHendelsetype(hendelse);
        var info = original();
        if (hendelse == JournalføringHendelsetype.ENDELING_JOURNALFØRT) {
            info.setJournalstatus(Journalstatus.JOURNALFOERT);
        }

        var resultat = vurderer.vurder(melding, info);

        assertThat(resultat.erHåndtert()).isTrue();
        var neste = resultat.håndtertMelding();
        assertThat(neste.getProsessTaskData().getTaskType()).isEqualTo(OpprettPapirinnsendingTask.TASKTYPE);
        assertThat(neste.getProsessTaskData().getSekvens()).isEqualTo("2");
        assertThat(neste.getProsessTaskData().getGruppe()).isEqualTo("papirtest");
        assertThat(neste.getJournalPostId()).isEqualTo(melding.getJournalPostId());
    }

    @Test
    void skal_la_strukturert_søknad_og_andre_journalposter_fortsette() {
        var melding = new MottattMelding(new ProsessTaskData(HentDataFraJoarkTask.class));
        var info = original();
        info.setKanal(Kanal.NAV_NO);
        assertThat(vurderer.vurder(melding, info).erHåndtert()).isFalse();
        info = original();
        info.setTema(Tema.UNG);
        assertThat(vurderer.vurder(melding, info).erHåndtert()).isFalse();
        info = original();
        info.setBrevkode("ukjent");
        assertThat(vurderer.vurder(melding, info).erHåndtert()).isFalse();
        info = original();
        info.setFagsakSystem("annet");
        assertThat(vurderer.vurder(melding, info).erHåndtert()).isFalse();
        info = original();
        info.setJournalstatus(Journalstatus.FEILREGISTRERT);
        assertThat(vurderer.vurder(melding, info).erHåndtert()).isFalse();
    }

    private static JournalpostInfo original() {
        var info = new JournalpostInfo();
        info.setType("I");
        info.setTema(Tema.AVP);
        info.setKanal(Kanal.SKAN_IM);
        info.setBrevkode(Brevkode.AKTIVITETSPENGER_SOKNAD.getOffisiellKode());
        info.setJournalstatus(Journalstatus.MOTTATT);
        return info;
    }
}
