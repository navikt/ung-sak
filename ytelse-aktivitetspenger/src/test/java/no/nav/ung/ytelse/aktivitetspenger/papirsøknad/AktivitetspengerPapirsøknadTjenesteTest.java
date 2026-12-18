package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.k9.felles.integrasjon.saf.Tema;
import no.nav.k9.søknad.JsonUtils;
import no.nav.k9.søknad.Søknad;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.Aktivitetspenger;
import no.nav.ung.domenetjenester.arkiv.ArkivTjeneste;
import no.nav.ung.domenetjenester.arkiv.JournalpostInfo;
import no.nav.ung.domenetjenester.arkiv.journal.TilJournalføringTjeneste;
import no.nav.ung.kodeverk.Fagsystem;
import no.nav.ung.kodeverk.behandling.BehandlingDel;
import no.nav.ung.kodeverk.geografisk.Språkkode;
import no.nav.ung.kodeverk.produksjonsstyring.OmrådeTema;
import no.nav.ung.kodeverk.produksjonsstyring.OrganisasjonsEnhet;
import no.nav.ung.sak.behandlingslager.aktør.Personinfo;
import no.nav.ung.sak.behandlingslager.behandling.søknad.AktivitetspengerPapirsøknad;
import no.nav.ung.sak.behandlingslager.behandling.søknad.AktivitetspengerPapirsøknadRepository;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakRepository;
import no.nav.ung.sak.domene.person.pdl.PersoninfoAdapter;
import no.nav.ung.sak.domene.person.tps.TpsTjeneste;
import no.nav.ung.sak.formidling.dokarkiv.DokArkivKlient;
import no.nav.ung.sak.formidling.dokarkiv.dto.OpprettJournalpostRequest;
import no.nav.ung.sak.formidling.dokarkiv.dto.OpprettJournalpostResponse;
import no.nav.ung.sak.formidling.pdfgen.PdfGenDokument;
import no.nav.ung.sak.formidling.pdfgen.PdfGenKlient;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.JournalførPapirsøknadRequest;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.HentPapirinnsendingRequest;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirsøknadOpplysninger;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirsøknadStatus;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirinnsendingOppgavestatus;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.UngSakPapirinnsendingEventDto.Hendelse;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.SendInnPapirsøknadRequest;
import no.nav.ung.sak.produksjonsstyring.behandlingenhet.BehandlendeEnhetTjeneste;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.PersonIdent;
import no.nav.ung.sak.typer.Saksnummer;
import no.nav.ung.ytelse.aktivitetspenger.mottak.AktivitetspengerSøknadMottaker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static no.nav.ung.kodeverk.behandling.FagsakYtelseType.AKTIVITETSPENGER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AktivitetspengerPapirsøknadTjenesteTest {

    private static final String FNR = "14430175875";
    private static final AktørId AKTØR = new AktørId("1234567890123");
    private static final Saksnummer SAKSNUMMER = new Saksnummer("12345");
    private static final JournalpostId ORIGINAL = new JournalpostId("123456");
    private static final LocalDate START = LocalDate.of(2026, 5, 1);
    private static final LocalDateTime MOTTATT = LocalDateTime.of(2026, 4, 20, 10, 0);

    private final AktivitetspengerPapirsøknadRepository repository = mock(AktivitetspengerPapirsøknadRepository.class);
    private final FagsakRepository fagsakRepository = mock(FagsakRepository.class);
    private final AktivitetspengerSøknadMottaker mottaker = mock(AktivitetspengerSøknadMottaker.class);
    private final PersoninfoAdapter personinfo = mock(PersoninfoAdapter.class);
    private final ArkivTjeneste arkiv = mock(ArkivTjeneste.class);
    private final TilJournalføringTjeneste journalføring = mock(TilJournalføringTjeneste.class);
    private final TpsTjeneste tps = mock(TpsTjeneste.class);
    private final PdfGenKlient pdf = mock(PdfGenKlient.class);
    private final DokArkivKlient dokArkiv = mock(DokArkivKlient.class);
    private final BehandlendeEnhetTjeneste enhet = mock(BehandlendeEnhetTjeneste.class);
    private final Fagsak fagsak = mock(Fagsak.class);
    private final PapirinnsendingPubliseringTjeneste publisering = mock(PapirinnsendingPubliseringTjeneste.class);
    private final AktivitetspengerPapirsøknadTjeneste tjeneste = new AktivitetspengerPapirsøknadTjeneste(
        repository, fagsakRepository, mottaker, personinfo, arkiv, journalføring, tps, pdf, dokArkiv, enhet, publisering);

    private AktivitetspengerPapirsøknad registrering;
    private JournalpostInfo original;

    @BeforeEach
    void setUp() {
        registrering = new AktivitetspengerPapirsøknad(10L, ORIGINAL, START, MOTTATT);
        when(fagsak.getId()).thenReturn(10L);
        when(fagsak.getAktørId()).thenReturn(AKTØR);
        when(fagsak.getSaksnummer()).thenReturn(SAKSNUMMER);
        when(fagsak.getYtelseType()).thenReturn(AKTIVITETSPENGER);
        when(fagsakRepository.finnEksaktFagsak(10L)).thenReturn(fagsak);
        when(fagsakRepository.hentSakGittSaksnummer(SAKSNUMMER)).thenReturn(Optional.of(fagsak));
        when(personinfo.hentAktørIdForPersonIdent(PersonIdent.fra(FNR))).thenReturn(Optional.of(AKTØR));
        when(repository.finn(registrering.getId(), true)).thenReturn(Optional.of(registrering));
        when(repository.finn(registrering.getId(), false)).thenReturn(Optional.of(registrering));
        when(repository.hentForFagsak(10L)).thenReturn(List.of(registrering));
        when(tps.hentBrukerForAktør(AKTØR, AKTIVITETSPENGER)).thenReturn(Optional.of(new Personinfo.Builder()
            .medAktørId(AKTØR).medPersonIdent(PersonIdent.fra(FNR)).medNavn("Test Testesen")
            .medFødselsdato(LocalDate.of(2000, 1, 1)).build()));
        original = new JournalpostInfo();
        original.setIdent(AKTØR);
        original.setType("I");
        original.setTema(Tema.AVP);
        original.setJournalstatus(Journalstatus.MOTTATT);
        original.setMottattTidspunkt(MOTTATT);
        when(arkiv.hentJournalpostMetadata(ORIGINAL)).thenReturn(original);
        when(journalføring.tilJournalføring(ORIGINAL, Optional.of("12345"), OmrådeTema.AVP, AKTØR.getId())).thenReturn(true);
        when(enhet.finnBehandlendeEnhetFor(fagsak, BehandlingDel.NAV_KONTOR))
            .thenReturn(new OrganisasjonsEnhet("0100", "Nav"));
        when(pdf.lagDokument(any(), any(), any(), eq(false))).thenReturn(new PdfGenDokument(new byte[]{1, 2}, ""));
        when(dokArkiv.opprettJournalpostOgFerdigstill(any()))
            .thenReturn(new OpprettJournalpostResponse("987654", List.of(), true, null));
        when(arkiv.hentJournalpostInfo(new JournalpostId("987654"))).thenAnswer(_ -> strukturert());
    }

    private JournalpostInfo strukturert() {
        var info = new JournalpostInfo();
        info.setIdent(AKTØR);
        info.setType("I");
        info.setTema(Tema.AVP);
        info.setFagsakId("12345");
        info.setFagsakSystem(Fagsystem.UNG_SAK.getOffisiellKode());
        info.setJournalstatus(Journalstatus.JOURNALFOERT);
        info.setMottattTidspunkt(MOTTATT.plusDays(10));
        info.setStrukturertPayload(JsonUtils.toString(PapirsøknadMapper.map(registrering, PersonIdent.fra(FNR), opplysninger())));
        return info;
    }

    @Test
    void skal_opprette_åpen_registrering_fra_original_kun_en_gang() {
        original.setJournalpostId(ORIGINAL.getVerdi());
        tjeneste.opprettFraOriginal(original);
        var captor = ArgumentCaptor.forClass(AktivitetspengerPapirsøknad.class);
        verify(repository).lagre(captor.capture());
        var oppgave = captor.getValue();
        assertThat(oppgave.getStatus()).isEqualTo(PapirsøknadStatus.VENTER_PÅ_JOURNALFØRING);
        assertThat(oppgave.getOppgavestatus()).isEqualTo(PapirinnsendingOppgavestatus.AAPEN);
        assertThat(oppgave.getFagsakId()).isNull();
        assertThat(oppgave.getAktørId()).isEqualTo(AKTØR);
        assertThat(oppgave.getMottattTidspunkt()).isEqualTo(MOTTATT);
        verify(publisering).publiser(oppgave, Hendelse.OPPRETTET);

        when(repository.finn(ORIGINAL)).thenReturn(Optional.of(oppgave));
        tjeneste.opprettFraOriginal(original);
        verify(repository, times(1)).lagre(any());
        verifyNoMoreInteractions(publisering);
    }

    @Test
    void skal_gjenoppta_delvis_journalført_strukturert_søknad() {
        registrering.journalført();
        var info = strukturert();
        info.setJournalstatus(Journalstatus.MOTTATT);
        when(arkiv.hentJournalpostInfo(new JournalpostId("987654"))).thenReturn(info);
        when(dokArkiv.opprettJournalpostOgFerdigstill(any()))
            .thenReturn(new OpprettJournalpostResponse("987654", List.of(), false, null));
        when(journalføring.tilJournalføring(new JournalpostId("987654"), Optional.of("12345"), OmrådeTema.AVP, AKTØR.getId()))
            .thenReturn(true);

        var svar = tjeneste.sendInn(new SendInnPapirsøknadRequest("12345", registrering.getId(), opplysninger()));

        assertThat(svar.status()).isEqualTo(PapirsøknadStatus.INNSENDT);
        assertThat(svar.oppgavestatus()).isEqualTo(PapirinnsendingOppgavestatus.LUKKET);
        verify(journalføring).tilJournalføring(new JournalpostId("987654"), Optional.of("12345"), OmrådeTema.AVP, AKTØR.getId());
    }

    @Test
    void skal_ikke_lukke_ved_mislykket_ferdigstilling() {
        registrering.journalført();
        var info = strukturert();
        info.setJournalstatus(Journalstatus.MOTTATT);
        when(arkiv.hentJournalpostInfo(new JournalpostId("987654"))).thenReturn(info);
        when(dokArkiv.opprettJournalpostOgFerdigstill(any()))
            .thenReturn(new OpprettJournalpostResponse("987654", List.of(), false, null));

        assertThatThrownBy(() -> tjeneste.sendInn(new SendInnPapirsøknadRequest("12345", registrering.getId(), opplysninger())))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining("kunne ikke journalføres");
        assertThat(registrering.getStatus()).isEqualTo(PapirsøknadStatus.KLAR_FOR_REGISTRERING);
        assertThat(registrering.getInnsendtTidspunkt()).isNull();
        assertThat(registrering.getOppgavestatus()).isEqualTo(PapirinnsendingOppgavestatus.AAPEN);
        verifyNoInteractions(publisering);
    }

    @Test
    void skal_avvise_endret_innhold_når_tidligere_forsøk_allerede_ble_arkivert() {
        registrering.journalført();
        var info = strukturert();
        var søknad = JsonUtils.fromString(info.getStrukturertPayload(), Søknad.class);
        søknad.medSpråk(no.nav.k9.søknad.felles.type.Språk.NORSK_NYNORSK);
        info.setStrukturertPayload(JsonUtils.toString(søknad));
        when(arkiv.hentJournalpostInfo(new JournalpostId("987654"))).thenReturn(info);

        assertThatThrownBy(() -> tjeneste.sendInn(new SendInnPapirsøknadRequest("12345", registrering.getId(), opplysninger())))
            .isInstanceOf(PapirsøknadValideringsfeil.class).hasMessageContaining("andre opplysninger");
        assertThat(registrering.getStatus()).isEqualTo(PapirsøknadStatus.KLAR_FOR_REGISTRERING);
        verifyNoInteractions(publisering);
    }

    @Test
    void skal_gjenoppta_innsending_etter_tapt_arkivsvar() {
        registrering.journalført();
        when(dokArkiv.opprettJournalpostOgFerdigstill(any()))
            .thenThrow(new IllegalStateException("Tapt svar"))
            .thenReturn(new OpprettJournalpostResponse("987654", List.of(), true, null));
        var request = new SendInnPapirsøknadRequest("12345", registrering.getId(), opplysninger());

        assertThatThrownBy(() -> tjeneste.sendInn(request)).isInstanceOf(IllegalStateException.class);
        assertThat(registrering.getInnsendtTidspunkt()).isNull();
        assertThat(tjeneste.sendInn(request).status()).isEqualTo(PapirsøknadStatus.INNSENDT);

        var captor = ArgumentCaptor.forClass(OpprettJournalpostRequest.class);
        verify(dokArkiv, times(2)).opprettJournalpostOgFerdigstill(captor.capture());
        assertThat(captor.getAllValues()).extracting(OpprettJournalpostRequest::eksternReferanseId)
            .containsOnly("avp-papirsoknad-" + registrering.getId());
        verify(publisering, times(1)).publiser(registrering, Hendelse.LUKKET);
    }

    @Test
    void skal_beholde_ventestatus_ved_feil_i_originaljournalføring() {
        when(mottaker.finnEllerOpprettFagsak(eq(AKTIVITETSPENGER), eq(AKTØR), eq(START), any())).thenReturn(fagsak);
        when(journalføring.tilJournalføring(ORIGINAL, Optional.of("12345"), OmrådeTema.AVP, AKTØR.getId())).thenReturn(false);
        var oppgave = new AktivitetspengerPapirsøknad(AKTØR, ORIGINAL, MOTTATT);
        when(repository.finn(ORIGINAL)).thenReturn(Optional.of(oppgave));

        assertThatThrownBy(() -> tjeneste.journalfør(new JournalførPapirsøknadRequest(FNR, ORIGINAL, START)))
            .isInstanceOf(IllegalStateException.class);
        assertThat(oppgave.getStatus()).isEqualTo(PapirsøknadStatus.VENTER_PÅ_JOURNALFØRING);
        verify(repository, never()).lagre(any());
        verifyNoInteractions(publisering);
    }

    @Test
    void skal_finne_eller_opprette_sak_uten_å_sette_ikke_digital_bruker() {
        when(mottaker.finnEllerOpprettFagsak(eq(AKTIVITETSPENGER), eq(AKTØR), eq(START), any())).thenReturn(fagsak);

        var response = tjeneste.journalfør(new JournalførPapirsøknadRequest(FNR, ORIGINAL, START));

        assertThat(response.status()).isEqualTo(PapirsøknadStatus.KLAR_FOR_REGISTRERING);
        assertThat(response.mottattDato()).isEqualTo(MOTTATT.toLocalDate());
        assertThat(response.saksnummer()).isEqualTo("12345");
        verify(mottaker).finnEllerOpprettFagsak(eq(AKTIVITETSPENGER), eq(AKTØR), eq(START), any());
        verify(mottaker, never()).finnEllerOpprettFagsakForIkkeDigitalBruker(any(), any(), any(), any());
        verify(journalføring).tilJournalføring(ORIGINAL, Optional.of("12345"), OmrådeTema.AVP, AKTØR.getId());
    }

    @Test
    void skal_kunne_åpne_oppgaven_uten_saksnummer_kun_for_riktig_person() {
        var oppgave = new AktivitetspengerPapirsøknad(AKTØR, ORIGINAL, MOTTATT);
        when(repository.finn(oppgave.getId(), false)).thenReturn(Optional.of(oppgave));

        var response = tjeneste.hentOppgave(new HentPapirinnsendingRequest(oppgave.getId(), FNR));

        assertThat(response.registreringId()).isEqualTo(oppgave.getId());
        assertThat(response.saksnummer()).isNull();
        assertThat(response.startdato()).isNull();
        assertThat(response.originalJournalpostId()).isEqualTo(ORIGINAL);

        when(personinfo.hentAktørIdForPersonIdent(PersonIdent.fra(FNR))).thenReturn(Optional.of(new AktørId("9999999999999")));
        assertThatThrownBy(() -> tjeneste.hentOppgave(new HentPapirinnsendingRequest(oppgave.getId(), FNR)))
            .isInstanceOf(PapirsøknadValideringsfeil.class).hasMessageContaining("for personen");
    }

    @Test
    void skal_beholde_oppgavens_eksterne_id_ved_journalføring_på_ny_sak() {
        var oppgave = new AktivitetspengerPapirsøknad(AKTØR, ORIGINAL, MOTTATT);
        when(repository.finn(ORIGINAL)).thenReturn(Optional.of(oppgave));
        when(mottaker.finnEllerOpprettFagsak(eq(AKTIVITETSPENGER), eq(AKTØR), eq(START), any())).thenReturn(fagsak);

        var response = tjeneste.journalfør(new JournalførPapirsøknadRequest(FNR, ORIGINAL, START));

        assertThat(response.registreringId()).isEqualTo(oppgave.getId());
        assertThat(oppgave.getFagsakId()).isEqualTo(10L);
        assertThat(oppgave.getStatus()).isEqualTo(PapirsøknadStatus.KLAR_FOR_REGISTRERING);
        verify(publisering).publiser(oppgave, Hendelse.OPPDATERT);
    }

    @Test
    void skal_gjenbruke_registrering_ved_retry_av_journalføring() {
        registrering.journalført();
        when(repository.finn(ORIGINAL)).thenReturn(Optional.of(registrering));

        var response = tjeneste.journalfør(new JournalførPapirsøknadRequest(FNR, ORIGINAL, START));

        assertThat(response.registreringId()).isEqualTo(registrering.getId());
        verifyNoInteractions(mottaker, journalføring);
        verifyNoInteractions(publisering);
    }

    @Test
    void skal_avvise_journalpost_for_annen_person_og_manglende_mottaksdato() {
        original.setIdent(new AktørId("9999999999999"));
        assertThatThrownBy(() -> tjeneste.journalfør(new JournalførPapirsøknadRequest(FNR, ORIGINAL, START)))
            .isInstanceOf(PapirsøknadValideringsfeil.class).hasMessageContaining("annen person");
        original.setIdent(AKTØR);
        original.setMottattTidspunkt(null);
        assertThatThrownBy(() -> tjeneste.journalfør(new JournalførPapirsøknadRequest(FNR, ORIGINAL, START)))
            .isInstanceOf(PapirsøknadValideringsfeil.class).hasMessageContaining("mottaksdato");
        verifyNoInteractions(mottaker, publisering);
    }

    @Test
    void skal_avvise_allerede_tilknyttet_annet_fagsystem_før_sak_opprettes() {
        original.setFagsakId("99999");
        original.setFagsakSystem("ANNET");
        assertThatThrownBy(() -> tjeneste.journalfør(new JournalførPapirsøknadRequest(FNR, ORIGINAL, START)))
            .isInstanceOf(PapirsøknadValideringsfeil.class).hasMessageContaining("annet fagsystem");
        verifyNoInteractions(mottaker, publisering);
    }

    @Test
    void skal_gjenoppta_etter_at_ekstern_journalføring_lyktes_men_lokal_commit_feilet() {
        original.setJournalstatus(Journalstatus.JOURNALFOERT);
        original.setFagsakId("12345");
        original.setFagsakSystem(Fagsystem.UNG_SAK.getOffisiellKode());

        when(repository.finn(ORIGINAL)).thenReturn(Optional.of(registrering));
        tjeneste.journalfør(new JournalførPapirsøknadRequest(FNR, ORIGINAL, START));

        assertThat(registrering.getStatus()).isEqualTo(PapirsøknadStatus.KLAR_FOR_REGISTRERING);
        verifyNoInteractions(journalføring);
    }

    @Test
    void skal_journalføre_original_på_riktig_sak() {
        when(journalføring.tilJournalføring(ORIGINAL, Optional.of("12345"), OmrådeTema.AVP, AKTØR.getId())).thenReturn(true);

        when(repository.finn(ORIGINAL)).thenReturn(Optional.of(registrering));
        tjeneste.journalfør(new JournalførPapirsøknadRequest(FNR, ORIGINAL, START));

        assertThat(registrering.getStatus()).isEqualTo(PapirsøknadStatus.KLAR_FOR_REGISTRERING);
        verify(journalføring).tilJournalføring(ORIGINAL, Optional.of("12345"), OmrådeTema.AVP, AKTØR.getId());
    }

    @Test
    void skal_returnere_status_uten_skjemasvar_og_kontrollere_gjentaking_mot_arkivet() {
        registrering.journalført();
        var request = new SendInnPapirsøknadRequest("12345", registrering.getId(), opplysninger());

        tjeneste.sendInn(request);
        var response = tjeneste.hent(SAKSNUMMER, registrering.getId());
        tjeneste.sendInn(request);

        assertThat(response.status()).isEqualTo(PapirsøknadStatus.INNSENDT);
        assertThat(response.oppgavestatus()).isEqualTo(PapirinnsendingOppgavestatus.LUKKET);
        assertThat(JsonUtils.toString(response)).doesNotContain("opplysninger", "medlemskap", "søkerIdent", "søkerNavn");
        assertThat(tjeneste.hentForSak(SAKSNUMMER)).containsExactly(response);
        verify(arkiv, times(2)).hentJournalpostInfo(new JournalpostId("987654"));
        verify(dokArkiv, times(1)).opprettJournalpostOgFerdigstill(any());
        verify(publisering, times(1)).publiser(registrering, Hendelse.LUKKET);
    }

    @Test
    void skal_beholde_innsendt_status_ved_arkivfeil_og_kunne_hente_status_uten_arkivkall() {
        registrering.journalført();
        var request = new SendInnPapirsøknadRequest("12345", registrering.getId(), opplysninger());
        var innsendt = tjeneste.sendInn(request);
        when(arkiv.hentJournalpostInfo(new JournalpostId("987654")))
            .thenThrow(new IllegalStateException("Arkiv utilgjengelig"));

        assertThatThrownBy(() -> tjeneste.sendInn(request))
            .isInstanceOf(IllegalStateException.class).hasMessage("Arkiv utilgjengelig");

        clearInvocations(arkiv, tps);
        assertThat(tjeneste.hent(SAKSNUMMER, registrering.getId())).isEqualTo(innsendt);
        assertThat(tjeneste.hentForSak(SAKSNUMMER)).containsExactly(innsendt);
        verifyNoInteractions(arkiv, tps);
        verify(dokArkiv, times(1)).opprettJournalpostOgFerdigstill(any());
        verify(publisering, times(1)).publiser(registrering, Hendelse.LUKKET);
    }

    @Test
    void skal_avvise_ugyldige_medlemskapsopplysninger_før_lagring_og_arkivering() {
        registrering.journalført();
        var ugyldig = new PapirsøknadOpplysninger(START, Språkkode.nb,
            new PapirsøknadOpplysninger.Medlemskap(false, null, null, List.of()), false, List.of(), null);

        assertThatThrownBy(() -> tjeneste.sendInn(new SendInnPapirsøknadRequest("12345", registrering.getId(), ugyldig)))
            .isInstanceOf(PapirsøknadValideringsfeil.class).hasMessageContaining("ugyldige opplysninger");
        assertThat(registrering.getInnsendtTidspunkt()).isNull();
        assertThat(registrering.getStatus()).isEqualTo(PapirsøknadStatus.KLAR_FOR_REGISTRERING);
        verify(repository, never()).lagre(any());
        verifyNoInteractions(publisering, dokArkiv);
    }

    @Test
    void skal_avvise_endring_av_innsendte_opplysninger() {
        registrering.journalført();
        tjeneste.sendInn(new SendInnPapirsøknadRequest("12345", registrering.getId(), opplysninger()));
        var endret = new PapirsøknadOpplysninger(START, Språkkode.nn, opplysninger().medlemskap(), false, List.of(), null);

        assertThatThrownBy(() -> tjeneste.sendInn(new SendInnPapirsøknadRequest("12345", registrering.getId(), endret)))
            .isInstanceOf(PapirsøknadValideringsfeil.class).hasMessageContaining("kan ikke endres");
        assertThat(tjeneste.hent(SAKSNUMMER, registrering.getId()).status()).isEqualTo(PapirsøknadStatus.INNSENDT);
        verify(dokArkiv, times(1)).opprettJournalpostOgFerdigstill(any());
        verify(publisering, times(1)).publiser(registrering, Hendelse.LUKKET);
    }

    @Test
    void skal_ikke_tillate_lesing_eller_innsending_på_en_annen_sak() {
        var annenSak = mock(Fagsak.class);
        when(annenSak.getId()).thenReturn(20L);
        when(annenSak.getYtelseType()).thenReturn(AKTIVITETSPENGER);
        when(fagsakRepository.hentSakGittSaksnummer(new Saksnummer("54321"))).thenReturn(Optional.of(annenSak));

        assertThatThrownBy(() -> tjeneste.hent(new Saksnummer("54321"), registrering.getId()))
            .isInstanceOf(PapirsøknadValideringsfeil.class).hasMessageContaining("på saken");
        assertThatThrownBy(() -> tjeneste.sendInn(new SendInnPapirsøknadRequest("54321", registrering.getId(), opplysninger())))
            .isInstanceOf(PapirsøknadValideringsfeil.class).hasMessageContaining("på saken");
        verifyNoInteractions(publisering);
    }

    @Test
    void skal_arkivere_pdf_og_json_med_opprinnelig_mottaksdato_og_stabil_referanse() {
        registrering.journalført();
        var innsending = new SendInnPapirsøknadRequest("12345", registrering.getId(), opplysninger());
        tjeneste.sendInn(innsending);
        tjeneste.sendInn(innsending);

        var captor = ArgumentCaptor.forClass(OpprettJournalpostRequest.class);
        verify(dokArkiv, times(1)).opprettJournalpostOgFerdigstill(captor.capture());
        var request = captor.getValue();
        assertThat(request.eksternReferanseId()).isEqualTo("avp-papirsoknad-" + registrering.getId());
        assertThat(request.tema()).isEqualTo("AVP");
        assertThat(request.behandlingstema()).isEqualTo("ab0574");
        assertThat(request.sak()).isEqualTo(OpprettJournalpostRequest.Sak.forSaksnummer("12345"));
        assertThat(request.dokumenter().getFirst().dokumentvarianter()).hasSize(2);
        var json = request.dokumenter().getFirst().dokumentvarianter().get(1).fysiskDokument();
        var søknad = JsonUtils.fromString(new String(json, StandardCharsets.UTF_8), Søknad.class);
        Aktivitetspenger ytelse = søknad.getYtelse();
        assertThat(søknad.getMottattDato().withZoneSameInstant(ZoneId.of("Europe/Oslo")).toLocalDateTime()).isEqualTo(MOTTATT);
        assertThat(søknad.getSøknadId().getId()).isEqualTo(registrering.getId().toString());
        assertThat(ytelse.getErBosattITrondheim()).isFalse();
        assertThat(registrering.getStatus()).isEqualTo(PapirsøknadStatus.INNSENDT);
        assertThat(tjeneste.hent(SAKSNUMMER, registrering.getId()).status()).isEqualTo(PapirsøknadStatus.INNSENDT);
        assertThat(registrering.getOppgavestatus()).isEqualTo(PapirinnsendingOppgavestatus.LUKKET);
    }

    @Test
    void skal_beholde_klar_status_og_åpen_oppgave_ved_arkivfeil() {
        registrering.journalført();
        when(dokArkiv.opprettJournalpostOgFerdigstill(any())).thenThrow(new IllegalStateException("Arkivfeil"));

        assertThatThrownBy(() -> tjeneste.sendInn(new SendInnPapirsøknadRequest("12345", registrering.getId(), opplysninger())))
            .isInstanceOf(IllegalStateException.class);
        var response = tjeneste.hent(SAKSNUMMER, registrering.getId());

        assertThat(response.status()).isEqualTo(PapirsøknadStatus.KLAR_FOR_REGISTRERING);
        assertThat(response.oppgavestatus()).isEqualTo(PapirinnsendingOppgavestatus.AAPEN);
        assertThat(response.strukturertJournalpostId()).isNull();
        verifyNoInteractions(publisering);
    }

    static PapirsøknadOpplysninger opplysninger() {
        return new PapirsøknadOpplysninger(START, Språkkode.nb,
            new PapirsøknadOpplysninger.Medlemskap(true, null, false, List.of()), false, List.of(), null);
    }

    static PersonIdent søkerIdent() {
        return PersonIdent.fra(FNR);
    }
}
