package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.inject.Instance;
import no.nav.k9.felles.exception.HttpStatuskodeException;
import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.k9.felles.integrasjon.saf.Tema;
import no.nav.k9.søknad.JsonUtils;
import no.nav.k9.søknad.Søknad;
import no.nav.ung.domenetjenester.arkiv.ArkivTjeneste;
import no.nav.ung.domenetjenester.arkiv.JournalpostInfo;
import no.nav.ung.domenetjenester.arkiv.journal.TilJournalføringTjeneste;
import no.nav.ung.kodeverk.behandling.BehandlingDel;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.Fagsystem;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.kodeverk.dokument.DokumentStatus;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottattDokument;
import no.nav.ung.kodeverk.produksjonsstyring.OmrådeTema;
import no.nav.ung.kodeverk.produksjonsstyring.OrganisasjonsEnhet;
import no.nav.ung.sak.behandling.FagsakTjeneste;
import no.nav.ung.sak.behandlingslager.aktør.Personinfo;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakLåsRepository;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottatteDokumentRepository;
import no.nav.ung.sak.mottak.dokumentmottak.SaksbehandlingDokumentmottakTjeneste;
import no.nav.ung.sak.mottak.dokumentmottak.InngåendeSaksdokument;
import no.nav.ung.sak.dokument.arkiv.DokumentArkivTjeneste;
import no.nav.ung.sak.domene.person.pdl.PersoninfoAdapter;
import no.nav.ung.sak.domene.person.tps.TpsTjeneste;
import no.nav.ung.sak.formidling.dokarkiv.DokArkivKlient;
import no.nav.ung.sak.formidling.dokarkiv.dto.OpprettJournalpostRequest;
import no.nav.ung.sak.formidling.dokarkiv.dto.OpprettJournalpostResponse;
import no.nav.ung.sak.formidling.pdfgen.PdfGenDokument;
import no.nav.ung.sak.formidling.pdfgen.PdfGenKlient;
import no.nav.ung.sak.mottak.SøknadMottakTjeneste;
import no.nav.ung.sak.produksjonsstyring.behandlingenhet.BehandlendeEnhetTjeneste;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.PersonIdent;
import no.nav.ung.sak.typer.Saksnummer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.doCallRealMethod;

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
    private final BehandlendeEnhetTjeneste behandlendeEnhetTjeneste = mock(BehandlendeEnhetTjeneste.class);
    private final PdfGenKlient pdfGenKlient = mock(PdfGenKlient.class);
    private final DokArkivKlient dokArkivKlient = mock(DokArkivKlient.class);
    private final SaksbehandlingDokumentmottakTjeneste dokumentmottakTjeneste = mock(SaksbehandlingDokumentmottakTjeneste.class);
    private final MottatteDokumentRepository mottatteDokumentRepository = mock(MottatteDokumentRepository.class);
    private final FagsakLåsRepository fagsakLåsRepository = mock(FagsakLåsRepository.class);

    private final JournalpostInfo original = new JournalpostInfo();
    private final Fagsak fagsak = mock(Fagsak.class);
    private AktivitetspengerPapirsøknadTjeneste tjeneste;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        Instance<SøknadMottakTjeneste> mottakere = mock(Instance.class);
        when(mottakere.get()).thenReturn(søknadMottaker);
        tjeneste = new AktivitetspengerPapirsøknadTjeneste(arkivTjeneste, dokumentArkivTjeneste, journalføringTjeneste,
            journalpostKontroll, personinfoAdapter, tpsTjeneste, fagsakTjeneste, mottakere, behandlendeEnhetTjeneste,
            pdfGenKlient, dokArkivKlient, dokumentmottakTjeneste, mottatteDokumentRepository, fagsakLåsRepository);

        when(personinfoAdapter.hentAktørIdForPersonIdent(PersonIdent.fra(FNR))).thenReturn(Optional.of(AKTØR_ID));
        when(tpsTjeneste.hentBrukerForFnr(PersonIdent.fra(FNR), FagsakYtelseType.AKTIVITETSPENGER)).thenReturn(Optional.of(new Personinfo.Builder()
            .medAktørId(AKTØR_ID)
            .medPersonIdent(PersonIdent.fra(FNR))
            .medNavn("Test Testesen")
            .medFødselsdato(LocalDate.of(2000, 1, 1))
            .build()));
        when(arkivTjeneste.hentJournalpostInfo(ORIGINAL)).thenReturn(original);
        when(fagsak.getSaksnummer()).thenReturn(SAKSNUMMER);
        when(søknadMottaker.finnEllerOpprettFagsakForIkkeDigitalBruker(FagsakYtelseType.AKTIVITETSPENGER, AKTØR_ID, SØKNADSDATO, null)).thenReturn(fagsak);
        when(fagsakTjeneste.finnesEnFagsakSomOverlapper(eq(FagsakYtelseType.AKTIVITETSPENGER), eq(AKTØR_ID), any(), any())).thenReturn(Optional.of(fagsak));
        when(behandlendeEnhetTjeneste.finnBehandlendeEnhetFor(fagsak, BehandlingDel.SENTRAL)).thenReturn(new OrganisasjonsEnhet("4863", "Nav"));
        when(pdfGenKlient.lagDokument(anyString(), anyString(), any(), anyBoolean())).thenReturn(new PdfGenDokument(new byte[]{1}, "<html/>"));
        when(dokArkivKlient.opprettJournalpostOgFerdigstill(any())).thenReturn(new OpprettJournalpostResponse("1001", List.of(), true, null));
        when(fagsak.getId()).thenReturn(123L);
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
    }

    @Test
    void journalførOriginal_returnerer_saksnummeret_uten_å_journalføre_på_nytt() {
        when(journalpostKontroll.erAlleredeJournalførtMotSaken(original, SAKSNUMMER)).thenReturn(true);

        var journalført = tjeneste.journalførOriginal(PersonIdent.fra(FNR), ORIGINAL, SØKNADSDATO);

        assertThat(journalført.saksnummer()).isEqualTo(SAKSNUMMER);
        assertThat(journalført.journalpostId()).isEqualTo(ORIGINAL);
        verifyNoInteractions(journalføringTjeneste);
    }

    @Test
    void journalførOriginal_knytter_allerede_journalført_original_til_saken_og_returnerer_ny_journalpostId() {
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
    }

    @Test
    void journalførOriginal_knytter_ikke_originalen_til_en_annen_ung_sak() {
        original.setJournalstatus(Journalstatus.JOURNALFOERT);
        doThrow(new PapirsøknadAvvistException(PapirsøknadAvvistException.Årsak.KONFLIKT, "annen sak"))
            .when(journalpostKontroll).validerIkkeJournalførMotAnnenSak(original, SAKSNUMMER);

        assertThatThrownBy(() -> tjeneste.journalførOriginal(PersonIdent.fra(FNR), ORIGINAL, SØKNADSDATO))
            .hasMessage("annen sak");
        verifyNoInteractions(journalføringTjeneste);
    }

    @Test
    void journalførOriginal_oppretter_ikke_sak_når_originalen_tilhører_en_annen() {
        doThrow(new IllegalStateException("annen eier")).when(journalpostKontroll).verifiserEier(original, AKTØR_ID);

        assertThatThrownBy(() -> tjeneste.journalførOriginal(PersonIdent.fra(FNR), ORIGINAL, SØKNADSDATO))
            .hasMessage("annen eier");
        verifyNoInteractions(søknadMottaker, journalføringTjeneste);
    }

    @Test
    void hentOriginal_henter_ikke_dokumentet_når_originalen_tilhører_en_annen() {
        doThrow(new IllegalStateException("annen eier")).when(journalpostKontroll).verifiserEier(original, AKTØR_ID);

        assertThatThrownBy(() -> tjeneste.hentOriginal(PersonIdent.fra(FNR), ORIGINAL)).hasMessage("annen eier");
        verifyNoInteractions(dokumentArkivTjeneste);
    }

    @Test
    void registrerSøknad_oppretter_journalpost_som_mottaket_behandler_som_avp_søknad() {
        var respons = tjeneste.registrerSøknad(papirsøknad(true, false));

        assertThat(respons.journalpostId()).isEqualTo("1001");
        ArgumentCaptor<OpprettJournalpostRequest> captor = ArgumentCaptor.forClass(OpprettJournalpostRequest.class);
        verify(dokArkivKlient).opprettJournalpostOgFerdigstill(captor.capture());
        OpprettJournalpostRequest request = captor.getValue();
        assertThat(request.tema()).isEqualTo("AVP");
        assertThat(request.kanal()).isEqualTo("NAV_NO");
        assertThat(request.datoMottatt()).isEqualTo(SØKNADSDATO.atStartOfDay());
        assertThat(request.eksternReferanseId()).isEqualTo("ABC-123-999");
        assertThat(request.journalfoerendeEnhet()).isEqualTo("4863");
        assertThat(request.bruker().id()).isEqualTo(FNR);
        assertThat(request.sak()).isEqualTo(OpprettJournalpostRequest.Sak.forSaksnummer(SAKSNUMMER.getVerdi()));

        OpprettJournalpostRequest.Dokument dokument = request.dokumenter().getFirst();
        assertThat(dokument.brevkode()).isEqualTo("NAV 25-13.01");
        assertThat(dokument.dokumentvarianter()).extracting(OpprettJournalpostRequest.DokumentVariantArkivertPDFA::variantformat)
            .containsExactly("ARKIV", "ORIGINAL");
        Søknad søknad = JsonUtils.fromString(new String(dokument.dokumentvarianter().get(1).fysiskDokument(), StandardCharsets.UTF_8), Søknad.class);
        assertThat(søknad.getJournalposter()).singleElement().satisfies(jp -> assertThat(jp.getJournalpostId()).isEqualTo(ORIGINAL.getVerdi()));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<InngåendeSaksdokument>> mottak = ArgumentCaptor.forClass(List.class);
        var rekkefølge = inOrder(dokArkivKlient, fagsakLåsRepository, dokumentmottakTjeneste);
        rekkefølge.verify(dokArkivKlient).opprettJournalpostOgFerdigstill(any());
        rekkefølge.verify(dokumentmottakTjeneste).dokumenterAnkommet(mottak.capture());
        assertThat(mottak.getValue()).singleElement().satisfies(d -> {
            assertThat(d.getFagsakId()).isEqualTo(123L);
            assertThat(d.getJournalpostId()).isEqualTo(new JournalpostId("1001"));
            assertThat(d.getType()).isEqualTo(Brevkode.AKTIVITETSPENGER_SOKNAD);
            assertThat(d.getFagsakYtelseType()).isEqualTo(FagsakYtelseType.AKTIVITETSPENGER);
            assertThat(d.getForsendelseMottatt()).isEqualTo(SØKNADSDATO);
            assertThat(d.getForsendelseMottattTidspunkt()).isEqualTo(SØKNADSDATO.atStartOfDay());
            assertThat(d.getPayload()).isEqualTo(new String(dokument.dokumentvarianter().get(1).fysiskDokument(), StandardCharsets.UTF_8));
        });
    }

    @ParameterizedTest
    @CsvSource({"true,true", "false,false", "false,true"})
    void registrerSøknad_avviser_kombinasjoner_som_ikke_støttes(boolean harBoddINorge, boolean harJobbetUtenforNorge) {
        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(harBoddINorge, harJobbetUtenforNorge)))
            .isInstanceOfSatisfying(PapirsøknadAvvistException.class, e -> assertThat(e.getÅrsak()).isEqualTo(PapirsøknadAvvistException.Årsak.UGYLDIG));
        verifyNoInteractions(dokArkivKlient);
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
        verifyNoInteractions(dokumentmottakTjeneste);
    }

    @Test
    void sender_ikke_til_mottaket_når_journalposten_ikke_ble_ferdigstilt() {
        when(dokArkivKlient.opprettJournalpostOgFerdigstill(any()))
            .thenReturn(new OpprettJournalpostResponse("1001", List.of(), false, "ikke ferdigstilt"));

        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false)))
            .isInstanceOfSatisfying(PapirsøknadAvvistException.class,
                e -> assertThat(e.getÅrsak()).isEqualTo(PapirsøknadAvvistException.Årsak.REGISTRERING_FEILET))
            .hasMessageContaining("strukturertJournalpostId=1001");
        verifyNoInteractions(dokumentmottakTjeneste);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "ugyldig/id"})
    void avviser_ugyldig_journalpostId_fra_dokarkiv(String id) {
        when(dokArkivKlient.opprettJournalpostOgFerdigstill(any())).thenReturn(new OpprettJournalpostResponse(id, List.of(), true, null));
        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false)))
            .isInstanceOf(PapirsøknadAvvistException.class);
        verifyNoInteractions(dokumentmottakTjeneste);
    }

    @Test
    void tom_respons_fra_dokarkiv_stopper_mottaket() {
        when(dokArkivKlient.opprettJournalpostOgFerdigstill(any())).thenReturn(null);
        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false)))
            .hasMessageContaining("Finn journalposten i arkivet");
        verifyNoInteractions(dokumentmottakTjeneste);
    }

    @Test
    void gir_gjenopptakelsesId_uten_underliggende_feilmelding_når_mottaket_feiler() {
        doThrow(new IllegalArgumentException("sensitiv payload")).when(dokumentmottakTjeneste).dokumenterAnkommet(any());

        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false)))
            .isInstanceOf(PapirsøknadAvvistException.class)
            .hasMessageContaining("strukturertJournalpostId=1001")
            .hasMessageNotContaining("sensitiv")
            .hasNoCause();
    }

    @Test
    void pdf_feil_oppretter_ikke_journalpost_eller_mottak() {
        when(pdfGenKlient.lagDokument(anyString(), anyString(), any(), anyBoolean())).thenThrow(new IllegalStateException("pdf feilet"));
        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false))).hasMessage("pdf feilet");
        verifyNoInteractions(dokArkivKlient, dokumentmottakTjeneste);
    }

    @Test
    void feil_ved_opprettelse_sender_ikke_til_mottaket() {
        when(dokArkivKlient.opprettJournalpostOgFerdigstill(any())).thenThrow(new IllegalStateException("opprettelse feilet"));
        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false))).hasMessage("opprettelse feilet");
        verifyNoInteractions(dokumentmottakTjeneste);
    }

    @Test
    void gjenopptar_med_samme_arkiverte_json_uten_å_opprette_journalpost() {
        var arkivert = strukturertJournalpost();

        var respons = tjeneste.registrerSøknad(papirsøknad(true, false), new JournalpostId("1001"));

        assertThat(respons.journalpostId()).isEqualTo("1001");
        verifyNoInteractions(pdfGenKlient, dokArkivKlient, journalføringTjeneste);
        verify(dokumentmottakTjeneste).dokumenterAnkommet(org.mockito.ArgumentMatchers.argThat(
            dokumenter -> dokumenter.size() == 1 && dokumenter.iterator().next().getPayload().equals(arkivert.getStrukturertPayload())));
    }

    @Test
    void gjenopptakelse_godtar_annen_jsonformatering_og_beholder_arkivert_søknadId() {
        var arkivert = strukturertJournalpost();
        arkivert.setStrukturertPayload(arkivert.getStrukturertPayload().replace("\n", "").replace(" : ", ":"));
        tjeneste.registrerSøknad(papirsøknad(true, false), new JournalpostId("1001"));
        verify(dokumentmottakTjeneste).dokumenterAnkommet(org.mockito.ArgumentMatchers.argThat(
            dokumenter -> dokumenter.iterator().next().getPayload().equals(arkivert.getStrukturertPayload())));
    }

    @Test
    void gjenopptakelse_ferdigstiller_mottatt_journalpost_før_mottak() {
        var arkivert = strukturertJournalpost();
        arkivert.setJournalstatus(Journalstatus.MOTTATT);
        var ferdigstilt = new JournalpostInfo();
        ferdigstilt.setJournalstatus(Journalstatus.JOURNALFOERT);
        ferdigstilt.setFagsakSystem(Fagsystem.UNG_SAK.getOffisiellKode());
        ferdigstilt.setFagsakId(SAKSNUMMER.getVerdi());
        when(arkivTjeneste.hentJournalpostInfo(new JournalpostId("1001"))).thenReturn(arkivert, ferdigstilt);
        doCallRealMethod().when(journalpostKontroll).verifiserJournalførtMotSaken(any(), any());
        original.setJournalstatus(Journalstatus.JOURNALFOERT);
        original.setFagsakSystem(Fagsystem.UNG_SAK.getOffisiellKode());
        original.setFagsakId(SAKSNUMMER.getVerdi());

        tjeneste.registrerSøknad(papirsøknad(true, false), new JournalpostId("1001"));

        var rekkefølge = inOrder(journalføringTjeneste, dokumentmottakTjeneste);
        rekkefølge.verify(journalføringTjeneste).tilJournalføring(new JournalpostId("1001"), Optional.of(SAKSNUMMER.getVerdi()), OmrådeTema.AVP, AKTØR_ID.getAktørId());
        rekkefølge.verify(dokumentmottakTjeneste).dokumenterAnkommet(any());
        verifyNoInteractions(pdfGenKlient, dokArkivKlient);
    }

    @Test
    void gjenopptakelse_stopper_hvis_ferdigstilling_ikke_lykkes() {
        var arkivert = strukturertJournalpost();
        arkivert.setJournalstatus(Journalstatus.MOTTATT);
        when(journalføringTjeneste.tilJournalføring(any(), any(), any(), any())).thenThrow(new IllegalStateException("feil"));
        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false), new JournalpostId("1001")))
            .hasMessageContaining("strukturertJournalpostId=1001");
        verifyNoInteractions(dokumentmottakTjeneste, dokArkivKlient, pdfGenKlient);
    }

    @Test
    void gjenopptakelse_krever_bekreftet_journalført_status_etter_ferdigstilling() {
        var arkivert = strukturertJournalpost();
        arkivert.setJournalstatus(Journalstatus.MOTTATT);
        original.setJournalstatus(Journalstatus.JOURNALFOERT);
        original.setFagsakSystem(Fagsystem.UNG_SAK.getOffisiellKode());
        original.setFagsakId(SAKSNUMMER.getVerdi());
        doCallRealMethod().when(journalpostKontroll).verifiserJournalførtMotSaken(any(), any());

        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false), new JournalpostId("1001")))
            .hasMessageContaining("strukturertJournalpostId=1001");
        verifyNoInteractions(dokumentmottakTjeneste);
    }

    @Test
    void gjenopptakelse_avviser_mottak_med_annen_brevkode() {
        strukturertJournalpost();
        var eksisterende = mock(MottattDokument.class);
        when(eksisterende.getType()).thenReturn(Brevkode.UDEFINERT);
        when(mottatteDokumentRepository.hentMottatteDokument(123L, List.of(new JournalpostId("1001")), DokumentStatus.values()))
            .thenReturn(List.of(eksisterende));
        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false), new JournalpostId("1001")))
            .hasMessageContaining("annen dokumenttype");
        verifyNoInteractions(dokumentmottakTjeneste);
    }

    @ParameterizedTest
    @EnumSource(value = DokumentStatus.class, names = {"MOTTATT", "BEHANDLER", "GYLDIG"})
    void gjenopptar_ikke_allerede_registrert_mottak(DokumentStatus status) {
        strukturertJournalpost();
        var eksisterende = mock(MottattDokument.class);
        when(eksisterende.getType()).thenReturn(Brevkode.AKTIVITETSPENGER_SOKNAD);
        when(eksisterende.getStatus()).thenReturn(status);
        when(mottatteDokumentRepository.hentMottatteDokument(123L, List.of(new JournalpostId("1001")), DokumentStatus.values()))
            .thenReturn(List.of(eksisterende));

        assertThat(tjeneste.registrerSøknad(papirsøknad(true, false), new JournalpostId("1001")).journalpostId()).isEqualTo("1001");
        verifyNoInteractions(dokumentmottakTjeneste);
    }

    @ParameterizedTest
    @EnumSource(value = DokumentStatus.class, names = {"HENLAGT", "UGYLDIG"})
    void gjenoppretter_ikke_henlagt_eller_ugyldig_mottak(DokumentStatus status) {
        strukturertJournalpost();
        var eksisterende = mock(MottattDokument.class);
        when(eksisterende.getType()).thenReturn(Brevkode.AKTIVITETSPENGER_SOKNAD);
        when(eksisterende.getStatus()).thenReturn(status);
        when(mottatteDokumentRepository.hentMottatteDokument(123L, List.of(new JournalpostId("1001")), DokumentStatus.values()))
            .thenReturn(List.of(eksisterende));

        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false), new JournalpostId("1001")))
            .hasMessageContaining("manuelt");
        verifyNoInteractions(dokumentmottakTjeneste);
    }

    @ParameterizedTest
    @ValueSource(strings = {"eier", "manglerEier", "sak", "fagsystem", "type", "tema", "brevkode", "status", "payload", "ugyldigJson", "original", "søknadsdato", "opplysninger"})
    void avviser_gjenopptakelse_med_feil_metadata_eller_innhold(String feil) {
        var arkivert = strukturertJournalpost();
        switch (feil) {
            case "eier" -> arkivert.setIdent(AktørId.dummy());
            case "manglerEier" -> arkivert.setIdent(null);
            case "sak" -> arkivert.setFagsakId("ANNEN");
            case "fagsystem" -> arkivert.setFagsakSystem("FS22");
            case "type" -> arkivert.setType("U");
            case "tema" -> arkivert.setTema(Tema.UNG);
            case "brevkode" -> arkivert.setBrevkode("ANNEN");
            case "status" -> arkivert.setJournalstatus(Journalstatus.FEILREGISTRERT);
            case "payload" -> arkivert.setStrukturertPayload(null);
            case "ugyldigJson" -> arkivert.setStrukturertPayload("ikke JSON sensitiv");
            case "original" -> arkivert.setStrukturertPayload(arkivert.getStrukturertPayload().replace("\"999\"", "\"888\""));
            case "søknadsdato" -> arkivert.setStrukturertPayload(arkivert.getStrukturertPayload().replace("2026-12-01", "2026-11-01"));
            case "opplysninger" -> arkivert.setStrukturertPayload(JsonUtils.toString(AktivitetspengerPapirsøknadMapper.tilSøknad(
                new AktivitetspengerPapirsøknad(PersonIdent.fra(FNR), SØKNADSDATO, false, true, false, ORIGINAL, "ABC-123"),
                JsonUtils.fromString(arkivert.getStrukturertPayload(), Søknad.class).getSøknadId())));
            default -> throw new IllegalArgumentException(feil);
        }
        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false), new JournalpostId("1001")))
            .isInstanceOf(PapirsøknadAvvistException.class).hasMessageNotContaining(FNR).hasNoCause();
        verifyNoInteractions(dokumentmottakTjeneste, journalføringTjeneste, dokArkivKlient, pdfGenKlient);
    }

    private JournalpostInfo strukturertJournalpost() {
        var arkivert = new JournalpostInfo();
        arkivert.setJournalpostId("1001");
        arkivert.setIdent(AKTØR_ID);
        arkivert.setFagsakId(SAKSNUMMER.getVerdi());
        arkivert.setFagsakSystem(Fagsystem.UNG_SAK.getOffisiellKode());
        arkivert.setType("I");
        arkivert.setTema(Tema.AVP);
        arkivert.setBrevkode(Brevkode.AKTIVITETSPENGER_SOKNAD.getOffisiellKode());
        arkivert.setJournalstatus(Journalstatus.JOURNALFOERT);
        arkivert.setStrukturertPayload(JsonUtils.toString(AktivitetspengerPapirsøknadMapper.tilSøknad(papirsøknad(true, false))));
        when(arkivTjeneste.hentJournalpostInfo(new JournalpostId("1001"))).thenReturn(arkivert);
        doCallRealMethod().when(journalpostKontroll).verifiserStrukturertSøknad(any(), any(), any(), any());
        return arkivert;
    }

    private static AktivitetspengerPapirsøknad papirsøknad(boolean harBoddINorge, boolean harJobbetUtenforNorge) {
        return new AktivitetspengerPapirsøknad(PersonIdent.fra(FNR), SØKNADSDATO, true, harBoddINorge, harJobbetUtenforNorge, ORIGINAL, "ABC-123");
    }
}
