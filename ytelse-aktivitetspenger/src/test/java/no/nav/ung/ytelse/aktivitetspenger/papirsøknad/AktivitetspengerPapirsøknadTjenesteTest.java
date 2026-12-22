package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.inject.Instance;
import no.nav.k9.felles.exception.HttpStatuskodeException;
import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.k9.søknad.JsonUtils;
import no.nav.k9.søknad.Søknad;
import no.nav.ung.domenetjenester.arkiv.ArkivTjeneste;
import no.nav.ung.domenetjenester.arkiv.JournalpostInfo;
import no.nav.ung.domenetjenester.arkiv.journal.FerdigstillJournalpostTask;
import no.nav.ung.domenetjenester.arkiv.journal.TilJournalføringTjeneste;
import no.nav.ung.kodeverk.behandling.BehandlingDel;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.kodeverk.produksjonsstyring.OmrådeTema;
import no.nav.ung.kodeverk.produksjonsstyring.OrganisasjonsEnhet;
import no.nav.ung.sak.behandling.FagsakTjeneste;
import no.nav.ung.sak.behandlingslager.aktør.Personinfo;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottattDokument;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.dokument.arkiv.DokumentArkivTjeneste;
import no.nav.ung.sak.domene.person.pdl.PersoninfoAdapter;
import no.nav.ung.sak.domene.person.tps.TpsTjeneste;
import no.nav.ung.sak.formidling.dokarkiv.DokArkivKlient;
import no.nav.ung.sak.formidling.dokarkiv.dto.OpprettJournalpostRequest;
import no.nav.ung.sak.formidling.dokarkiv.dto.OpprettJournalpostResponse;
import no.nav.ung.sak.formidling.pdfgen.PdfGenDokument;
import no.nav.ung.sak.formidling.pdfgen.PdfGenKlient;
import no.nav.ung.sak.mottak.SøknadMottakTjeneste;
import no.nav.ung.sak.mottak.dokumentmottak.DokumentValidatorProvider;
import no.nav.ung.sak.mottak.dokumentmottak.HåndterMottattDokumentTask;
import no.nav.ung.sak.mottak.dokumentmottak.MottatteDokumentTjeneste;
import no.nav.ung.sak.mottak.dokumentmottak.SaksbehandlingDokumentmottakTjeneste;
import no.nav.ung.sak.mottak.dokumentmottak.SøknadParser;
import no.nav.ung.sak.produksjonsstyring.behandlingenhet.BehandlendeEnhetTjeneste;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.PersonIdent;
import no.nav.ung.sak.typer.Saksnummer;
import no.nav.ung.ytelse.aktivitetspenger.mottak.AktivitetspengerSøknadDokumentValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AktivitetspengerPapirsøknadTjenesteTest {

    private static final String FNR = "14430175875";
    private static final AktørId AKTØR_ID = AktørId.dummy();
    private static final Saksnummer SAKSNUMMER = new Saksnummer("AVP123");
    private static final JournalpostId ORIGINAL = new JournalpostId("999");
    private static final LocalDate SØKNADSDATO = LocalDate.of(2026, 12, 1);

    private final ArkivTjeneste arkivTjeneste = mock(ArkivTjeneste.class);
    private final DokumentArkivTjeneste dokumentArkivTjeneste = mock(DokumentArkivTjeneste.class);
    private final TilJournalføringTjeneste journalføringTjeneste = mock(TilJournalføringTjeneste.class);
    private final PapirsøknadJournalpostKontroll journalpostKontroll = mock(PapirsøknadJournalpostKontroll.class);
    private final PersoninfoAdapter personinfoAdapter = mock(PersoninfoAdapter.class);
    private final TpsTjeneste tpsTjeneste = mock(TpsTjeneste.class);
    private final FagsakTjeneste fagsakTjeneste = mock(FagsakTjeneste.class);
    private final SøknadMottakTjeneste søknadMottaker = mock(SøknadMottakTjeneste.class);
    private final PdfGenKlient pdfGenKlient = mock(PdfGenKlient.class);
    private final DokArkivKlient dokArkivKlient = mock(DokArkivKlient.class);
    private final ProsessTaskTjeneste prosessTaskTjeneste = mock(ProsessTaskTjeneste.class);
    private final DokumentValidatorProvider dokumentValidatorProvider = mock(DokumentValidatorProvider.class);
    private final MottatteDokumentTjeneste mottatteDokumentTjeneste = mock(MottatteDokumentTjeneste.class);
    private final SaksbehandlingDokumentmottakTjeneste dokumentmottakTjeneste = new SaksbehandlingDokumentmottakTjeneste(
        prosessTaskTjeneste, dokumentValidatorProvider, mottatteDokumentTjeneste);

    private final JournalpostInfo original = new JournalpostInfo();
    private final Fagsak fagsak = mock(Fagsak.class);
    private AktivitetspengerPapirsøknadTjeneste tjeneste;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        Instance<SøknadMottakTjeneste> mottakere = mock(Instance.class);
        when(mottakere.get()).thenReturn(søknadMottaker);
        tjeneste = new AktivitetspengerPapirsøknadTjeneste(arkivTjeneste, dokumentArkivTjeneste, journalføringTjeneste,
            journalpostKontroll, personinfoAdapter, tpsTjeneste, fagsakTjeneste, mottakere,
            pdfGenKlient, dokArkivKlient, prosessTaskTjeneste);

        when(personinfoAdapter.hentAktørIdForPersonIdent(PersonIdent.fra(FNR))).thenReturn(Optional.of(AKTØR_ID));
        when(tpsTjeneste.hentBrukerForFnr(PersonIdent.fra(FNR), FagsakYtelseType.AKTIVITETSPENGER)).thenReturn(Optional.of(new Personinfo.Builder()
            .medAktørId(AKTØR_ID)
            .medPersonIdent(PersonIdent.fra(FNR))
            .medNavn("Test Testesen")
            .medFødselsdato(LocalDate.of(2000, 1, 1))
            .build()));
        when(arkivTjeneste.hentJournalpostInfo(ORIGINAL)).thenReturn(original);
        when(fagsak.getSaksnummer()).thenReturn(SAKSNUMMER);
        when(fagsak.getId()).thenReturn(123L);
        when(søknadMottaker.finnEllerOpprettFagsakForIkkeDigitalBruker(FagsakYtelseType.AKTIVITETSPENGER, AKTØR_ID, SØKNADSDATO, null)).thenReturn(fagsak);
        when(fagsakTjeneste.finnesEnFagsakSomOverlapper(eq(FagsakYtelseType.AKTIVITETSPENGER), eq(AKTØR_ID), any(), any())).thenReturn(Optional.of(fagsak));
        when(pdfGenKlient.lagDokument(anyString(), anyString(), any(), anyBoolean())).thenReturn(new PdfGenDokument(new byte[]{1}, "<html/>"));
        when(dokArkivKlient.opprettJournalpostOgFerdigstill(any())).thenReturn(new OpprettJournalpostResponse("1001", List.of(), true, null));
        when(dokumentValidatorProvider.finnValidator(Brevkode.AKTIVITETSPENGER_SOKNAD))
            .thenReturn(new AktivitetspengerSøknadDokumentValidator(new SøknadParser()));
        when(mottatteDokumentTjeneste.lagreMottattDokumentPåFagsak(any())).thenReturn(456L);
        original.setType("I");
        original.setJournalstatus(Journalstatus.MOTTATT);
    }

    @Test
    void journalførOriginal_oppretter_sak_for_ikke_digital_bruker_og_journalfører_originalen_mot_den() {
        when(journalpostKontroll.erAlleredeJournalførtMotSaken(original, SAKSNUMMER)).thenReturn(false);

        var journalført = tjeneste.journalførOriginal(PersonIdent.fra(FNR), ORIGINAL, SØKNADSDATO);

        assertThat(journalført.saksnummer()).isEqualTo(SAKSNUMMER);
        assertThat(journalført.journalpostId()).isEqualTo(ORIGINAL);
        verify(søknadMottaker).finnEllerOpprettFagsakForIkkeDigitalBruker(FagsakYtelseType.AKTIVITETSPENGER, AKTØR_ID, SØKNADSDATO, null);
        verify(journalføringTjeneste).tilJournalføring(ORIGINAL, Optional.of(SAKSNUMMER.getVerdi()), OmrådeTema.AVP, AKTØR_ID.getAktørId());
        verifyNoInteractions(prosessTaskTjeneste);
    }

    @Test
    void journalførOriginal_returnerer_saksnummeret_uten_å_journalføre_på_nytt() {
        when(journalpostKontroll.erAlleredeJournalførtMotSaken(original, SAKSNUMMER)).thenReturn(true);

        var journalført = tjeneste.journalførOriginal(PersonIdent.fra(FNR), ORIGINAL, SØKNADSDATO);

        assertThat(journalført.saksnummer()).isEqualTo(SAKSNUMMER);
        assertThat(journalført.journalpostId()).isEqualTo(ORIGINAL);
        verifyNoInteractions(journalføringTjeneste, prosessTaskTjeneste);
    }

    @Test
    void journalførOriginal_knytter_originalen_synkront_og_oppretter_task_for_ferdigstilling_av_kopien() {
        original.setJournalstatus(Journalstatus.JOURNALFOERT);
        var nyJournalpostId = new JournalpostId("1000");
        when(journalføringTjeneste.knyttTilSak(ORIGINAL, SAKSNUMMER, OmrådeTema.AVP, AKTØR_ID.getAktørId())).thenReturn(nyJournalpostId);

        var journalført = tjeneste.journalførOriginal(PersonIdent.fra(FNR), ORIGINAL, SØKNADSDATO);

        assertThat(journalført.saksnummer()).isEqualTo(SAKSNUMMER);
        assertThat(journalført.journalpostId()).isEqualTo(nyJournalpostId);
        verify(journalpostKontroll).verifiserEier(original, AKTØR_ID);
        verify(journalpostKontroll).validerIkkeJournalførMotAnnenSak(original, SAKSNUMMER);
        verify(journalføringTjeneste).knyttTilSak(ORIGINAL, SAKSNUMMER, OmrådeTema.AVP, AKTØR_ID.getAktørId());
        verify(journalføringTjeneste, never()).tilJournalføring(any(), any(), any(), any());
        var taskCaptor = ArgumentCaptor.forClass(ProsessTaskData.class);
        var rekkefølge = inOrder(søknadMottaker, journalføringTjeneste, prosessTaskTjeneste);
        rekkefølge.verify(søknadMottaker).finnEllerOpprettFagsakForIkkeDigitalBruker(FagsakYtelseType.AKTIVITETSPENGER, AKTØR_ID, SØKNADSDATO, null);
        rekkefølge.verify(journalføringTjeneste).knyttTilSak(ORIGINAL, SAKSNUMMER, OmrådeTema.AVP, AKTØR_ID.getAktørId());
        rekkefølge.verify(prosessTaskTjeneste).lagre(taskCaptor.capture());
        assertThat(taskCaptor.getValue().getTaskType()).isEqualTo(FerdigstillJournalpostTask.TASKTYPE);
        assertThat(taskCaptor.getValue().getFagsakId()).isEqualTo(123L);
        assertThat(taskCaptor.getValue().getAktørId()).isEqualTo(AKTØR_ID.getId());
        assertThat(taskCaptor.getValue().getPropertyValue(FerdigstillJournalpostTask.JOURNALPOST_ID)).isEqualTo(nyJournalpostId.getVerdi());
    }

    @Test
    void journalførOriginal_oppretter_ikke_ferdigstillingstask_når_koblingen_feiler() {
        original.setJournalstatus(Journalstatus.JOURNALFOERT);
        when(journalføringTjeneste.knyttTilSak(ORIGINAL, SAKSNUMMER, OmrådeTema.AVP, AKTØR_ID.getAktørId()))
            .thenThrow(new IllegalStateException("kobling feilet"));

        assertThatThrownBy(() -> tjeneste.journalførOriginal(PersonIdent.fra(FNR), ORIGINAL, SØKNADSDATO))
            .hasMessage("kobling feilet");

        verifyNoInteractions(prosessTaskTjeneste);
    }

    @Test
    void journalførOriginal_knytter_ikke_originalen_til_en_annen_ung_sak() {
        original.setJournalstatus(Journalstatus.JOURNALFOERT);
        doThrow(new PapirsøknadAvvistException(PapirsøknadAvvistException.Årsak.KONFLIKT, "annen sak"))
            .when(journalpostKontroll).validerIkkeJournalførMotAnnenSak(original, SAKSNUMMER);

        assertThatThrownBy(() -> tjeneste.journalførOriginal(PersonIdent.fra(FNR), ORIGINAL, SØKNADSDATO))
            .hasMessage("annen sak");
        verifyNoInteractions(journalføringTjeneste, prosessTaskTjeneste);
    }

    @Test
    void journalførOriginal_oppretter_ikke_sak_når_originalen_tilhører_en_annen() {
        doThrow(new IllegalStateException("annen eier")).when(journalpostKontroll).verifiserEier(original, AKTØR_ID);

        assertThatThrownBy(() -> tjeneste.journalførOriginal(PersonIdent.fra(FNR), ORIGINAL, SØKNADSDATO))
            .hasMessage("annen eier");
        verifyNoInteractions(søknadMottaker, journalføringTjeneste, prosessTaskTjeneste);
    }

    @Test
    void hentOriginal_henter_ikke_dokumentet_når_originalen_tilhører_en_annen() {
        doThrow(new IllegalStateException("annen eier")).when(journalpostKontroll).verifiserEier(original, AKTØR_ID);

        assertThatThrownBy(() -> tjeneste.hentOriginal(PersonIdent.fra(FNR), ORIGINAL)).hasMessage("annen eier");
        verifyNoInteractions(dokumentArkivTjeneste);
    }

    @Test
    void registrerSøknad_oppretter_og_ferdigstiller_journalpost_på_saken_som_avp_søknad() {
        var respons = tjeneste.registrerSøknad(papirsøknad(true, false));

        assertThat(respons.journalpostId()).isEqualTo("1001");
        ArgumentCaptor<OpprettJournalpostRequest> captor = ArgumentCaptor.forClass(OpprettJournalpostRequest.class);
        verify(dokArkivKlient).opprettJournalpostOgFerdigstill(captor.capture());
        verify(dokArkivKlient, never()).opprettJournalpost(any());
        OpprettJournalpostRequest request = captor.getValue();
        assertThat(request.tema()).isEqualTo("AVP");
        assertThat(request.kanal()).isEqualTo("NAV_NO");
        assertThat(request.datoMottatt()).isEqualTo(SØKNADSDATO.atStartOfDay());
        assertThat(request.eksternReferanseId()).isEqualTo("ABC-123-999");
        assertThat(request.journalfoerendeEnhet()).isEqualTo("9999");
        assertThat(request.sak()).isEqualTo(OpprettJournalpostRequest.Sak.forSaksnummer(SAKSNUMMER.getVerdi()));
        assertThat(request.bruker().id()).isEqualTo(FNR);

        OpprettJournalpostRequest.Dokument dokument = request.dokumenter().getFirst();
        assertThat(dokument.brevkode()).isEqualTo("NAV 25-13.01");
        assertThat(dokument.dokumentvarianter()).extracting(OpprettJournalpostRequest.DokumentVariantArkivertPDFA::variantformat)
            .containsExactly("ARKIV", "ORIGINAL");
        Søknad søknad = JsonUtils.fromString(new String(dokument.dokumentvarianter().get(1).fysiskDokument(), StandardCharsets.UTF_8), Søknad.class);
        assertThat(søknad.getJournalposter()).singleElement().satisfies(jp -> assertThat(jp.getJournalpostId()).isEqualTo(ORIGINAL.getVerdi()));
    }

    @ParameterizedTest
    @CsvSource({"true,true", "false,false", "false,true"})
    void registrerSøknad_avviser_kombinasjoner_som_ikke_støttes(boolean harBoddINorge, boolean harJobbetUtenforNorge) {
        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(harBoddINorge, harJobbetUtenforNorge)))
            .isInstanceOfSatisfying(PapirsøknadAvvistException.class, e -> assertThat(e.getÅrsak()).isEqualTo(PapirsøknadAvvistException.Årsak.UGYLDIG));
        verifyNoInteractions(dokArkivKlient, mottatteDokumentTjeneste);
    }

    @Test
    void registrerSøknad_avviser_når_saken_ikke_finnes() {
        when(fagsakTjeneste.finnesEnFagsakSomOverlapper(eq(FagsakYtelseType.AKTIVITETSPENGER), eq(AKTØR_ID), any(), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false)))
            .isInstanceOfSatisfying(PapirsøknadAvvistException.class, e -> assertThat(e.getÅrsak()).isEqualTo(PapirsøknadAvvistException.Årsak.UGYLDIG));
        verifyNoInteractions(dokArkivKlient);
    }

    @Test
    void registrerSøknad_oppretter_ikke_journalpost_når_originalen_ikke_er_journalført_mot_saken() {
        doThrow(new IllegalStateException("ikke journalført")).when(journalpostKontroll).verifiserJournalførtMotSaken(original, SAKSNUMMER);

        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false))).hasMessage("ikke journalført");
        verifyNoInteractions(dokArkivKlient);
    }

    @Test
    void registrerSøknad_gir_konflikt_når_søknaden_allerede_er_registrert() {
        when(dokArkivKlient.opprettJournalpostOgFerdigstill(any())).thenThrow(new HttpStatuskodeException("F-1", "Conflict", 409));

        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false)))
            .isInstanceOfSatisfying(PapirsøknadAvvistException.class, e -> assertThat(e.getÅrsak()).isEqualTo(PapirsøknadAvvistException.Årsak.KONFLIKT));
        verifyNoInteractions(mottatteDokumentTjeneste, prosessTaskTjeneste);
    }

    @Test
    void registrerSøknad_feiler_når_journalposten_ikke_ble_ferdigstilt() {
        when(dokArkivKlient.opprettJournalpostOgFerdigstill(any()))
            .thenReturn(new OpprettJournalpostResponse("1001", List.of(), false, null));

        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Journalpost 1001 ble opprettet, men ikke ferdigstilt.");
        verifyNoInteractions(mottatteDokumentTjeneste, prosessTaskTjeneste);
    }

    @Test
    void registrerSøknad_viderefører_andre_feil_fra_dokarkiv() {
        var feil = new HttpStatuskodeException("F-1", "Service unavailable", 503);
        when(dokArkivKlient.opprettJournalpostOgFerdigstill(any())).thenThrow(feil);

        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false)))
            .isSameAs(feil);
        verifyNoInteractions(mottatteDokumentTjeneste, prosessTaskTjeneste);
    }

    @Test
    void registrerSøknad_køer_innsending_av_ferdigstilt_søknad_uten_å_kalle_mottaket() {
        tjeneste.registrerSøknad(papirsøknad(true, false));

        var journalpostCaptor = ArgumentCaptor.forClass(OpprettJournalpostRequest.class);
        var taskCaptor = ArgumentCaptor.forClass(ProsessTaskData.class);
        var rekkefølge = inOrder(dokArkivKlient, prosessTaskTjeneste);
        rekkefølge.verify(dokArkivKlient).opprettJournalpostOgFerdigstill(journalpostCaptor.capture());
        rekkefølge.verify(prosessTaskTjeneste).lagre(taskCaptor.capture());

        var arkivertJson = journalpostCaptor.getValue().dokumenter().getFirst().dokumentvarianter().get(1).fysiskDokument();
        var task = taskCaptor.getValue();
        assertThat(task.getTaskType()).isEqualTo(SendInnAktivitetspengerPapirsøknadTask.TASKTYPE);
        assertThat(task.getFagsakId()).isEqualTo(123L);
        assertThat(task.getSaksnummer()).isEqualTo(SAKSNUMMER.getVerdi());
        assertThat(task.getPropertyValue(SendInnAktivitetspengerPapirsøknadTask.JOURNALPOST_ID)).isEqualTo("1001");
        assertThat(task.getPropertyValue(SendInnAktivitetspengerPapirsøknadTask.MOTTATT_DATO)).isEqualTo(SØKNADSDATO.toString());
        assertThat(task.getPayloadAsString()).isEqualTo(new String(arkivertJson, StandardCharsets.UTF_8));
        verifyNoInteractions(mottatteDokumentTjeneste);
    }

    @Test
    void innsendingstask_sender_søknaden_til_mottaket_og_oppretter_behandlingstask() {
        tjeneste.registrerSøknad(papirsøknad(true, false));
        var taskCaptor = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(prosessTaskTjeneste).lagre(taskCaptor.capture());
        var innsendingstask = taskCaptor.getValue();

        new SendInnAktivitetspengerPapirsøknadTask(dokumentmottakTjeneste).doTask(innsendingstask);

        var dokumentCaptor = ArgumentCaptor.forClass(MottattDokument.class);
        verify(mottatteDokumentTjeneste).lagreMottattDokumentPåFagsak(dokumentCaptor.capture());
        var dokument = dokumentCaptor.getValue();
        assertThat(dokument.getFagsakId()).isEqualTo(123L);
        assertThat(dokument.getJournalpostId()).isEqualTo(new JournalpostId("1001"));
        assertThat(dokument.getType()).isEqualTo(Brevkode.AKTIVITETSPENGER_SOKNAD);
        assertThat(dokument.getMottattDato()).isEqualTo(SØKNADSDATO);
        assertThat(dokument.getMottattTidspunkt()).isEqualTo(SØKNADSDATO.atStartOfDay());
        assertThat(JsonUtils.fromString(dokument.getPayload(), Søknad.class))
            .usingRecursiveComparison()
            .isEqualTo(JsonUtils.fromString(innsendingstask.getPayloadAsString(), Søknad.class));
        verify(prosessTaskTjeneste, times(2)).lagre(taskCaptor.capture());
        var behandlingstask = taskCaptor.getValue();
        assertThat(behandlingstask.getTaskType()).isEqualTo(HåndterMottattDokumentTask.TASKTYPE);
        assertThat(behandlingstask.getFagsakId()).isEqualTo(123L);
        assertThat(behandlingstask.getPropertyValue(HåndterMottattDokumentTask.MOTTATT_DOKUMENT_ID_KEY)).isEqualTo("456");
    }

    @Test
    void innsendingstask_kan_prøves_på_nytt_etter_mottaksfeil_uten_ny_journalføring() {
        tjeneste.registrerSøknad(papirsøknad(true, false));
        var taskCaptor = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(prosessTaskTjeneste).lagre(taskCaptor.capture());
        var innsendingstask = taskCaptor.getValue();
        var feil = new IllegalStateException("Mottaket feilet");
        when(mottatteDokumentTjeneste.lagreMottattDokumentPåFagsak(any())).thenThrow(feil).thenReturn(456L);
        var handler = new SendInnAktivitetspengerPapirsøknadTask(dokumentmottakTjeneste);

        assertThatThrownBy(() -> handler.doTask(innsendingstask)).isSameAs(feil);
        verify(prosessTaskTjeneste).lagre(any(ProsessTaskData.class));

        handler.doTask(innsendingstask);

        var dokumentCaptor = ArgumentCaptor.forClass(MottattDokument.class);
        verify(mottatteDokumentTjeneste, times(2)).lagreMottattDokumentPåFagsak(dokumentCaptor.capture());
        assertThat(dokumentCaptor.getAllValues()).allSatisfy(dokument -> {
            assertThat(dokument.getJournalpostId()).isEqualTo(new JournalpostId("1001"));
            assertThat(dokument.getFagsakId()).isEqualTo(123L);
        });
        verify(dokArkivKlient).opprettJournalpostOgFerdigstill(any());
        verifyNoMoreInteractions(dokArkivKlient);
        verify(prosessTaskTjeneste, times(2)).lagre(taskCaptor.capture());
        assertThat(taskCaptor.getValue().getTaskType()).isEqualTo(HåndterMottattDokumentTask.TASKTYPE);
    }

    private static AktivitetspengerPapirsøknad papirsøknad(boolean harBoddINorge, boolean harJobbetUtenforNorge) {
        return new AktivitetspengerPapirsøknad(PersonIdent.fra(FNR), SØKNADSDATO, true, harBoddINorge, harJobbetUtenforNorge, ORIGINAL, "ABC-123");
    }
}
