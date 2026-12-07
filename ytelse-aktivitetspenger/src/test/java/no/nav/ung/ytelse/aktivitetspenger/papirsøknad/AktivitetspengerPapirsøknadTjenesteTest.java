package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.event.Event;
import no.nav.ung.sak.behandlingslager.behandling.søknad.PapirinnsendingStatusEvent;
import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.k9.felles.integrasjon.saf.Tema;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskStatus;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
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
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottattDokument;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottatteDokumentRepository;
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
    private final ProsessTaskTjeneste tasks = mock(ProsessTaskTjeneste.class);
    private final TpsTjeneste tps = mock(TpsTjeneste.class);
    private final PdfGenKlient pdf = mock(PdfGenKlient.class);
    private final DokArkivKlient dokArkiv = mock(DokArkivKlient.class);
    private final BehandlendeEnhetTjeneste enhet = mock(BehandlendeEnhetTjeneste.class);
    private final MottatteDokumentRepository dokumenter = mock(MottatteDokumentRepository.class);
    private final Fagsak fagsak = mock(Fagsak.class);
    @SuppressWarnings("unchecked")
    private final Event<PapirinnsendingStatusEvent> oppgaveEvent = mock(Event.class);
    private final AktivitetspengerPapirsøknadTjeneste tjeneste = new AktivitetspengerPapirsøknadTjeneste(
        repository, fagsakRepository, mottaker, personinfo, arkiv, journalføring, tasks, tps, pdf, dokArkiv, enhet, dokumenter, oppgaveEvent);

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
            .medAktørId(AKTØR).medPersonIdent(PersonIdent.fra(FNR)).medNavn("Test Testesen").build()));
        original = new JournalpostInfo();
        original.setIdent(AKTØR);
        original.setType("I");
        original.setTema(Tema.AVP);
        original.setJournalstatus(Journalstatus.MOTTATT);
        original.setMottattTidspunkt(MOTTATT);
        when(arkiv.hentJournalpostMetadata(ORIGINAL)).thenReturn(original);
    }

    @Test
    void skal_finne_eller_opprette_sak_uten_å_sette_ikke_digital_bruker() {
        when(mottaker.finnEllerOpprettFagsak(eq(AKTIVITETSPENGER), eq(AKTØR), eq(START), any())).thenReturn(fagsak);

        var response = tjeneste.journalfør(new JournalførPapirsøknadRequest(FNR, ORIGINAL, START));

        assertThat(response.status()).isEqualTo(PapirsøknadStatus.JOURNALFØRING_PÅGÅR);
        assertThat(response.mottattDato()).isEqualTo(MOTTATT.toLocalDate());
        assertThat(response.saksnummer()).isEqualTo("12345");
        verify(mottaker).finnEllerOpprettFagsak(eq(AKTIVITETSPENGER), eq(AKTØR), eq(START), any());
        verify(mottaker, never()).finnEllerOpprettFagsakForIkkeDigitalBruker(any(), any(), any(), any());
        verify(tasks).lagre(any(ProsessTaskData.class));
        verifyNoInteractions(journalføring);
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
        verify(oppgaveEvent).fire(new PapirinnsendingStatusEvent(oppgave,
            no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.UngSakPapirinnsendingEventDto.Hendelse.OPPDATERT));
    }

    @Test
    void skal_gjenbruke_registrering_ved_retry_av_journalføring() {
        when(repository.finn(ORIGINAL)).thenReturn(Optional.of(registrering));

        var response = tjeneste.journalfør(new JournalførPapirsøknadRequest(FNR, ORIGINAL, START));

        assertThat(response.registreringId()).isEqualTo(registrering.getId());
        verifyNoInteractions(mottaker, journalføring);
        verify(tasks, never()).lagre(any(ProsessTaskData.class));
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
        verifyNoInteractions(mottaker, tasks);
    }

    @Test
    void skal_avvise_allerede_tilknyttet_annet_fagsystem_før_sak_opprettes() {
        original.setFagsakId("99999");
        original.setFagsakSystem("ANNET");
        assertThatThrownBy(() -> tjeneste.journalfør(new JournalførPapirsøknadRequest(FNR, ORIGINAL, START)))
            .isInstanceOf(PapirsøknadValideringsfeil.class).hasMessageContaining("annet fagsystem");
        verifyNoInteractions(mottaker, tasks);
    }

    @Test
    void skal_gjenoppta_etter_at_ekstern_journalføring_lyktes_men_lokal_commit_feilet() {
        original.setJournalstatus(Journalstatus.JOURNALFOERT);
        original.setFagsakId("12345");
        original.setFagsakSystem(Fagsystem.UNG_SAK.getOffisiellKode());

        tjeneste.behandle(registrering.getId());

        assertThat(registrering.getStatus()).isEqualTo(PapirsøknadStatus.KLAR_FOR_REGISTRERING);
        verifyNoInteractions(journalføring);
    }

    @Test
    void skal_journalføre_original_på_riktig_sak() {
        when(journalføring.tilJournalføring(ORIGINAL, Optional.of("12345"), OmrådeTema.AVP, AKTØR.getId())).thenReturn(true);

        tjeneste.behandle(registrering.getId());

        assertThat(registrering.getStatus()).isEqualTo(PapirsøknadStatus.KLAR_FOR_REGISTRERING);
        verify(journalføring).tilJournalføring(ORIGINAL, Optional.of("12345"), OmrådeTema.AVP, AKTØR.getId());
    }

    @Test
    void skal_fryse_opplysninger_og_returnere_dem_etter_gjenåpning() {
        registrering.journalført();
        var request = new SendInnPapirsøknadRequest("12345", registrering.getId(), opplysninger());

        tjeneste.sendInn(request);
        var lagret = registrering.getOpplysninger();
        var response = tjeneste.hent(SAKSNUMMER, registrering.getId());
        tjeneste.sendInn(request);

        assertThat(response.opplysninger()).isEqualTo(opplysninger());
        assertThat(response.status()).isEqualTo(PapirsøknadStatus.INNSENDING_PÅGÅR);
        assertThat(registrering.getOpplysninger()).isEqualTo(lagret);
        assertThat(tjeneste.hentForSak(SAKSNUMMER)).extracting(r -> r.opplysninger()).containsExactly(opplysninger());
        verify(tasks, times(1)).lagre(any(ProsessTaskData.class));
    }

    @Test
    void skal_avvise_ugyldige_medlemskapsopplysninger_før_lagring_og_arkivering() {
        registrering.journalført();
        var ugyldig = new PapirsøknadOpplysninger(START, Språkkode.nb,
            new PapirsøknadOpplysninger.Medlemskap(false, null, null, List.of()), false, List.of(), null);

        assertThatThrownBy(() -> tjeneste.sendInn(new SendInnPapirsøknadRequest("12345", registrering.getId(), ugyldig)))
            .isInstanceOf(PapirsøknadValideringsfeil.class).hasMessageContaining("ugyldige opplysninger");
        assertThat(registrering.getOpplysninger()).isNull();
        assertThat(registrering.getStatus()).isEqualTo(PapirsøknadStatus.KLAR_FOR_REGISTRERING);
        verify(repository, never()).lagre(any());
        verifyNoInteractions(tasks, dokArkiv);
    }

    @Test
    void skal_avvise_endring_av_innsendte_opplysninger() {
        registrering.journalført();
        tjeneste.sendInn(new SendInnPapirsøknadRequest("12345", registrering.getId(), opplysninger()));
        var endret = new PapirsøknadOpplysninger(START, Språkkode.nn, opplysninger().medlemskap(), false, List.of(), null);

        assertThatThrownBy(() -> tjeneste.sendInn(new SendInnPapirsøknadRequest("12345", registrering.getId(), endret)))
            .isInstanceOf(PapirsøknadValideringsfeil.class).hasMessageContaining("kan ikke endres");
        assertThat(tjeneste.hent(SAKSNUMMER, registrering.getId()).opplysninger()).isEqualTo(opplysninger());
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
        verifyNoInteractions(tasks);
    }

    @Test
    void skal_arkivere_pdf_og_json_med_opprinnelig_mottaksdato_og_stabil_referanse() {
        registrering.journalført();
        tjeneste.sendInn(new SendInnPapirsøknadRequest("12345", registrering.getId(), opplysninger()));
        when(enhet.finnBehandlendeEnhetFor(fagsak, BehandlingDel.NAV_KONTOR))
            .thenReturn(new OrganisasjonsEnhet("0100", "Nav"));
        when(pdf.lagDokument(any(), any(), any(), eq(false))).thenReturn(new PdfGenDokument(new byte[]{1, 2}, ""));
        when(dokArkiv.opprettJournalpost(any())).thenReturn(new OpprettJournalpostResponse("987654", List.of(), false, null));

        tjeneste.behandle(registrering.getId());
        tjeneste.behandle(registrering.getId());

        var captor = ArgumentCaptor.forClass(OpprettJournalpostRequest.class);
        verify(dokArkiv, times(1)).opprettJournalpost(captor.capture());
        var request = captor.getValue();
        assertThat(request.eksternReferanseId()).isEqualTo("avp-papirsoknad-" + registrering.getId());
        assertThat(request.tema()).isEqualTo("AVP");
        assertThat(request.behandlingstema()).isEqualTo("ab0574");
        assertThat(request.dokumenter().getFirst().dokumentvarianter()).hasSize(2);
        var json = request.dokumenter().getFirst().dokumentvarianter().get(1).fysiskDokument();
        var søknad = JsonUtils.fromString(new String(json, StandardCharsets.UTF_8), Søknad.class);
        Aktivitetspenger ytelse = søknad.getYtelse();
        assertThat(søknad.getMottattDato().toLocalDateTime()).isEqualTo(MOTTATT);
        assertThat(søknad.getSøknadId().getId()).isEqualTo(registrering.getId().toString());
        assertThat(ytelse.getErBosattITrondheim()).isFalse();
        assertThat(registrering.getStatus()).isEqualTo(PapirsøknadStatus.ARKIVERT);
        assertThat(tjeneste.hent(SAKSNUMMER, registrering.getId()).status()).isEqualTo(PapirsøknadStatus.ARKIVERT);
        when(dokumenter.hentMottatteDokument(10L, List.of(new JournalpostId("987654"))))
            .thenReturn(List.of(mock(MottattDokument.class)));
        assertThat(tjeneste.hent(SAKSNUMMER, registrering.getId()).status()).isEqualTo(PapirsøknadStatus.MOTTATT);
    }

    @Test
    void skal_vise_feilet_status_uten_å_miste_innsendte_opplysninger() {
        registrering.journalført();
        tjeneste.sendInn(new SendInnPapirsøknadRequest("12345", registrering.getId(), opplysninger()));
        var task = ProsessTaskData.forProsessTask(AktivitetspengerPapirsøknadTask.class);
        task.setProperty(AktivitetspengerPapirsøknadTask.REGISTRERING_ID, registrering.getId().toString());
        when(tasks.finnAlle(AktivitetspengerPapirsøknadTask.TASKTYPE, ProsessTaskStatus.FEILET)).thenReturn(List.of(task));

        var response = tjeneste.hent(SAKSNUMMER, registrering.getId());

        assertThat(response.status()).isEqualTo(PapirsøknadStatus.FEILET);
        assertThat(response.opplysninger()).isEqualTo(opplysninger());
    }

    static PapirsøknadOpplysninger opplysninger() {
        return new PapirsøknadOpplysninger(START, Språkkode.nb,
            new PapirsøknadOpplysninger.Medlemskap(true, null, false, List.of()), false, List.of(), null);
    }
}
