package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.inject.Instance;
import no.nav.k9.felles.exception.HttpStatuskodeException;
import no.nav.k9.felles.exception.ManglerTilgangException;
import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.k9.søknad.JsonUtils;
import no.nav.k9.søknad.Søknad;
import no.nav.ung.domenetjenester.arkiv.ArkivTjeneste;
import no.nav.ung.domenetjenester.arkiv.JournalpostInfo;
import no.nav.ung.domenetjenester.arkiv.journal.TilJournalføringTjeneste;
import no.nav.ung.kodeverk.Fagsystem;
import no.nav.ung.kodeverk.behandling.BehandlingDel;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.produksjonsstyring.OmrådeTema;
import no.nav.ung.kodeverk.produksjonsstyring.OrganisasjonsEnhet;
import no.nav.ung.sak.behandling.FagsakTjeneste;
import no.nav.ung.sak.behandlingslager.aktør.Personinfo;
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
import no.nav.ung.sak.produksjonsstyring.behandlingenhet.BehandlendeEnhetTjeneste;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.PersonIdent;
import no.nav.ung.sak.typer.Saksnummer;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AktivitetspengerPapirsøknadTjenesteTest {

    private static final String FNR = "14430175875";
    private static final AktørId AKTØR_ID = AktørId.dummy();
    private static final Saksnummer SAKSNUMMER = new Saksnummer("AVP123");
    private static final JournalpostId ORIGINAL = new JournalpostId("999");
    private static final LocalDate SØKNADSDATO = LocalDate.of(2026, 12, 1);

    private final ArkivTjeneste arkivTjeneste = mock(ArkivTjeneste.class);
    private final DokumentArkivTjeneste dokumentArkivTjeneste = mock(DokumentArkivTjeneste.class);
    private final TilJournalføringTjeneste journalføringTjeneste = mock(TilJournalføringTjeneste.class);
    private final PapirsøknadJournalpostKontroll journalpostKontroll = new PapirsøknadJournalpostKontroll();
    private final PersoninfoAdapter personinfoAdapter = mock(PersoninfoAdapter.class);
    private final TpsTjeneste tpsTjeneste = mock(TpsTjeneste.class);
    private final FagsakTjeneste fagsakTjeneste = mock(FagsakTjeneste.class);
    private final SøknadMottakTjeneste søknadMottaker = mock(SøknadMottakTjeneste.class);
    private final BehandlendeEnhetTjeneste behandlendeEnhetTjeneste = mock(BehandlendeEnhetTjeneste.class);
    private final PdfGenKlient pdfGenKlient = mock(PdfGenKlient.class);
    private final DokArkivKlient dokArkivKlient = mock(DokArkivKlient.class);

    private final JournalpostInfo original = new JournalpostInfo();
    private final Fagsak fagsak = mock(Fagsak.class);
    private AktivitetspengerPapirsøknadTjeneste tjeneste;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        Instance<SøknadMottakTjeneste> mottakere = mock(Instance.class);
        when(mottakere.get()).thenReturn(søknadMottaker);
        var papirsøknadFagsakTjeneste = new PapirsøknadFagsakTjeneste(fagsakTjeneste, søknadMottaker, journalpostKontroll, behandlendeEnhetTjeneste);
        tjeneste = new AktivitetspengerPapirsøknadTjeneste(arkivTjeneste, dokumentArkivTjeneste, journalføringTjeneste,
            journalpostKontroll, personinfoAdapter, tpsTjeneste, papirsøknadFagsakTjeneste, mottakere,
            pdfGenKlient, dokArkivKlient);

        when(personinfoAdapter.hentAktørIdForPersonIdent(PersonIdent.fra(FNR))).thenReturn(Optional.of(AKTØR_ID));
        when(tpsTjeneste.hentBrukerForFnr(PersonIdent.fra(FNR), FagsakYtelseType.AKTIVITETSPENGER)).thenReturn(Optional.of(new Personinfo.Builder()
            .medAktørId(AKTØR_ID)
            .medPersonIdent(PersonIdent.fra(FNR))
            .medNavn("Test Testesen")
            .medFødselsdato(LocalDate.of(2000, 1, 1))
            .build()));
        when(arkivTjeneste.hentJournalpostInfo(ORIGINAL)).thenReturn(original);
        original.setJournalpostId(ORIGINAL.getVerdi());
        original.setType("I");
        original.setJournalstatus(Journalstatus.MOTTATT);
        original.setIdent(AKTØR_ID);
        when(fagsak.getSaksnummer()).thenReturn(SAKSNUMMER);
        when(søknadMottaker.finnEllerOpprettFagsakForIkkeDigitalBruker(FagsakYtelseType.AKTIVITETSPENGER, AKTØR_ID, SØKNADSDATO, null)).thenReturn(fagsak);
        when(fagsakTjeneste.finnesEnFagsakSomOverlapper(eq(FagsakYtelseType.AKTIVITETSPENGER), eq(AKTØR_ID), any(), any())).thenReturn(Optional.of(fagsak));
        when(behandlendeEnhetTjeneste.finnBehandlendeEnhetFor(fagsak, BehandlingDel.SENTRAL)).thenReturn(new OrganisasjonsEnhet("4863", "Nav"));
        when(pdfGenKlient.lagDokument(anyString(), anyString(), any(), anyBoolean())).thenReturn(new PdfGenDokument(new byte[]{1}, "<html/>"));
        when(dokArkivKlient.opprettJournalpost(any())).thenReturn(new OpprettJournalpostResponse("1001", List.of(), false, null));
    }

    @Test
    void journalførOriginal_oppretter_sak_for_ikke_digital_bruker_og_journalfører_originalen_mot_den() {
        Saksnummer saksnummer = tjeneste.journalførOriginal(PersonIdent.fra(FNR), ORIGINAL, SØKNADSDATO);

        assertThat(saksnummer).isEqualTo(SAKSNUMMER);
        verify(søknadMottaker).finnEllerOpprettFagsakForIkkeDigitalBruker(FagsakYtelseType.AKTIVITETSPENGER, AKTØR_ID, SØKNADSDATO, null);
        verify(journalføringTjeneste).tilJournalføring(ORIGINAL, Optional.of(SAKSNUMMER.getVerdi()), OmrådeTema.AVP, AKTØR_ID.getAktørId());
    }

    @Test
    void journalførOriginal_returnerer_saksnummeret_uten_å_journalføre_på_nytt() {
        journalførtMot(SAKSNUMMER);

        Saksnummer saksnummer = tjeneste.journalførOriginal(PersonIdent.fra(FNR), ORIGINAL, SØKNADSDATO);

        assertThat(saksnummer).isEqualTo(SAKSNUMMER);
        verify(journalføringTjeneste, never()).tilJournalføring(any(), any(), any(), any());
    }

    @Test
    void journalførOriginal_oppretter_ikke_sak_når_originalen_tilhører_en_annen() {
        original.setIdent(AktørId.dummy());

        assertThatThrownBy(() -> tjeneste.journalførOriginal(PersonIdent.fra(FNR), ORIGINAL, SØKNADSDATO))
            .isInstanceOf(ManglerTilgangException.class);
        verifyNoInteractions(søknadMottaker, journalføringTjeneste);
    }

    @Test
    void hentOriginal_henter_ikke_dokumentet_når_originalen_tilhører_en_annen() {
        original.setIdent(AktørId.dummy());

        assertThatThrownBy(() -> tjeneste.hentOriginal(PersonIdent.fra(FNR), ORIGINAL)).isInstanceOf(ManglerTilgangException.class);
        verifyNoInteractions(dokumentArkivTjeneste);
    }

    @Test
    void registrerSøknad_oppretter_journalpost_som_mottaket_behandler_som_avp_søknad() {
        var respons = tjeneste.registrerSøknad(papirsøknad(true, false));

        assertThat(respons.journalpostId()).isEqualTo("1001");
        verifyNoInteractions(søknadMottaker, journalføringTjeneste);
        ArgumentCaptor<OpprettJournalpostRequest> captor = ArgumentCaptor.forClass(OpprettJournalpostRequest.class);
        verify(dokArkivKlient).opprettJournalpost(captor.capture());
        OpprettJournalpostRequest request = captor.getValue();
        assertThat(request.tema()).isEqualTo("AVP");
        assertThat(request.kanal()).isEqualTo("NAV_NO");
        assertThat(request.eksternReferanseId()).isEqualTo("ABC-123-999");
        assertThat(request.journalfoerendeEnhet()).isEqualTo("4863");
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
        verifyNoInteractions(dokArkivKlient);
    }

    @Test
    void registrerSøknad_oppretter_sak_for_ikke_digital_bruker_før_originalen_er_journalført() {
        when(fagsakTjeneste.finnesEnFagsakSomOverlapper(eq(FagsakYtelseType.AKTIVITETSPENGER), eq(AKTØR_ID), any(), any())).thenReturn(Optional.empty());

        assertThat(tjeneste.registrerSøknad(papirsøknad(true, false)).journalpostId()).isEqualTo("1001");

        var rekkefølge = inOrder(søknadMottaker, dokArkivKlient);
        rekkefølge.verify(søknadMottaker).finnEllerOpprettFagsakForIkkeDigitalBruker(FagsakYtelseType.AKTIVITETSPENGER, AKTØR_ID, SØKNADSDATO, null);
        rekkefølge.verify(dokArkivKlient).opprettJournalpost(any());
        verifyNoInteractions(journalføringTjeneste);
    }

    @Test
    void registrerSøknad_avviser_original_som_er_journalført_mot_en_annen_sak() {
        journalførtMot(new Saksnummer("ANNEN1"));

        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false)))
            .isInstanceOfSatisfying(PapirsøknadAvvistException.class, e -> assertThat(e.getÅrsak()).isEqualTo(PapirsøknadAvvistException.Årsak.KONFLIKT));
        verifyNoInteractions(søknadMottaker, dokArkivKlient);
    }

    @Test
    void registrerSøknad_avviser_original_med_en_annen_eier() {
        original.setIdent(AktørId.dummy());

        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false))).isInstanceOf(ManglerTilgangException.class);
        verifyNoInteractions(søknadMottaker, dokArkivKlient);
    }

    @Test
    void registrerSøknad_gir_konflikt_når_søknaden_allerede_er_registrert() {
        when(dokArkivKlient.opprettJournalpost(any())).thenThrow(new HttpStatuskodeException("F-1", "Conflict", 409));

        assertThatThrownBy(() -> tjeneste.registrerSøknad(papirsøknad(true, false)))
            .isInstanceOfSatisfying(PapirsøknadAvvistException.class, e -> assertThat(e.getÅrsak()).isEqualTo(PapirsøknadAvvistException.Årsak.KONFLIKT));
    }

    private void journalførtMot(Saksnummer saksnummer) {
        original.setJournalstatus(Journalstatus.JOURNALFOERT);
        original.setFagsakSystem(Fagsystem.UNG_SAK.getOffisiellKode());
        original.setFagsakId(saksnummer.getVerdi());
    }

    private static AktivitetspengerPapirsøknad papirsøknad(boolean harBoddINorge, boolean harJobbetUtenforNorge) {
        return new AktivitetspengerPapirsøknad(PersonIdent.fra(FNR), SØKNADSDATO, true, harBoddINorge, harJobbetUtenforNorge, ORIGINAL, "ABC-123");
    }
}
