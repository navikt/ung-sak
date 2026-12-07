package no.nav.ung.domenetjenester.arkiv;

import no.nav.k9.felles.integrasjon.saf.Datotype;
import no.nav.k9.felles.integrasjon.saf.DokumentInfo;
import no.nav.k9.felles.integrasjon.saf.Journalpost;
import no.nav.k9.felles.integrasjon.saf.Journalposttype;
import no.nav.k9.felles.integrasjon.saf.Kanal;
import no.nav.k9.felles.integrasjon.saf.Tema;
import no.nav.k9.felles.integrasjon.saf.RelevantDato;
import no.nav.k9.felles.integrasjon.saf.SafTjeneste;
import no.nav.ung.sak.domene.person.pdl.PersoninfoAdapter;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.kodeverk.dokument.Brevkode;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ArkivTjenesteTest {

    @Test
    void skal_ikke_lese_skannet_original_som_strukturert_søknadsdata() {
        var saf = mock(SafTjeneste.class);
        var journalpost = new Journalpost();
        var dokument = mock(DokumentInfo.class);
        journalpost.setJournalposttype(Journalposttype.I);
        journalpost.setTema(Tema.AVP);
        journalpost.setKanal(Kanal.SKAN_IM);
        journalpost.setDokumenter(List.of(dokument));
        journalpost.setRelevanteDatoer(List.of());
        when(dokument.getBrevkode()).thenReturn(Brevkode.AKTIVITETSPENGER_SOKNAD.getOffisiellKode());
        when(saf.hentJournalpostInfo(any(), any())).thenReturn(journalpost);
        var tjeneste = new ArkivTjeneste(saf, mock(PersoninfoAdapter.class));

        var info = tjeneste.hentJournalpostInfo(new JournalpostId("123456"));

        assertThat(info.erSkannetAktivitetspengesøknad()).isTrue();
        assertThat(info.getStrukturertPayload()).isNull();
        verify(dokument, never()).getDokumentvarianter();
        verify(saf, never()).hentDokument(any());
    }

    @Test
    void skal_hente_opprinnelig_mottaksdato_separat_fra_dokumentdato() {
        var saf = mock(SafTjeneste.class);
        var journalpost = new Journalpost();
        var dokument = mock(DokumentInfo.class);
        var mottatt = LocalDateTime.of(2026, 4, 20, 10, 0);
        var dokumentdato = mottatt.minusDays(5);
        journalpost.setJournalposttype(Journalposttype.I);
        journalpost.setDokumenter(List.of(dokument));
        journalpost.setRelevanteDatoer(List.of(
            new RelevantDato(dokumentdato, Datotype.DATO_DOKUMENT),
            new RelevantDato(mottatt, Datotype.DATO_REGISTRERT)));
        when(saf.hentJournalpostInfo(any(), any())).thenReturn(journalpost);
        var tjeneste = new ArkivTjeneste(saf, mock(PersoninfoAdapter.class));

        var info = tjeneste.hentJournalpostMetadata(new JournalpostId("123456"));

        assertThat(info.getMottattTidspunkt()).isEqualTo(mottatt);
        assertThat(info.getForsendelseTidspunkt()).isEqualTo(dokumentdato);
        verify(dokument, never()).getDokumentvarianter();
        verify(saf, never()).hentDokument(any());
    }
}
