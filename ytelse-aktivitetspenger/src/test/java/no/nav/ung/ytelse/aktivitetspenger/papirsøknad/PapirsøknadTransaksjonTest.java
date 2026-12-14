package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.k9.prosesstask.api.ProsessTask;
import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.k9.felles.integrasjon.saf.Tema;
import no.nav.k9.søknad.JsonUtils;
import no.nav.ung.domenetjenester.arkiv.ArkivTjeneste;
import no.nav.ung.domenetjenester.arkiv.JournalpostInfo;
import no.nav.ung.domenetjenester.arkiv.journal.TilJournalføringTjeneste;
import no.nav.ung.domenetjenester.arkiv.journalpostvurderer.PapirinnsendingVurderer;
import no.nav.ung.kodeverk.Fagsystem;
import no.nav.ung.kodeverk.behandling.BehandlingDel;
import no.nav.ung.kodeverk.produksjonsstyring.OrganisasjonsEnhet;
import no.nav.ung.sak.behandlingslager.aktør.Personinfo;
import no.nav.ung.sak.behandlingslager.behandling.søknad.AktivitetspengerPapirsøknad;
import no.nav.ung.sak.behandlingslager.behandling.søknad.AktivitetspengerPapirsøknadRepository;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakRepository;
import no.nav.ung.sak.db.util.CdiDbAwareTest;
import no.nav.ung.sak.domene.person.pdl.PersoninfoAdapter;
import no.nav.ung.sak.domene.person.tps.TpsTjeneste;
import no.nav.ung.sak.formidling.dokarkiv.DokArkivKlient;
import no.nav.ung.sak.formidling.dokarkiv.dto.OpprettJournalpostResponse;
import no.nav.ung.sak.formidling.pdfgen.PdfGenDokument;
import no.nav.ung.sak.formidling.pdfgen.PdfGenKlient;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirinnsendingOppgavestatus;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirsøknadStatus;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.SendInnPapirsøknadRequest;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.UngSakPapirinnsendingEventDto.Hendelse;
import no.nav.ung.sak.produksjonsstyring.behandlingenhet.BehandlendeEnhetTjeneste;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.Saksnummer;
import no.nav.ung.ytelse.aktivitetspenger.mottak.AktivitetspengerSøknadMottaker;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static no.nav.ung.kodeverk.behandling.FagsakYtelseType.AKTIVITETSPENGER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@CdiDbAwareTest
class PapirsøknadTransaksjonTest {
    @Inject
    private EntityManager entityManager;

    @Inject
    private PapirinnsendingVurderer vurderer;

    @Inject
    @ProsessTask(OpprettPapirinnsendingTask.TASKTYPE)
    private OpprettPapirinnsendingTask opprettPapirinnsendingTask;

    @Test
    void skal_koble_vurdereren_over_modulgrensen() {
        assertThat(vurderer).isInstanceOf(PapirinnsendingJournalpostvurderer.class);
        assertThat(opprettPapirinnsendingTask).isNotNull();
        assertThat(PapirsøknadStatus.values()).containsExactly(PapirsøknadStatus.VENTER_PÅ_JOURNALFØRING,
            PapirsøknadStatus.KLAR_FOR_REGISTRERING, PapirsøknadStatus.INNSENDT);
    }

    @Test
    void skal_rulle_tilbake_lokal_innsending_og_gjenoppta_arkivert_søknad_i_ny_transaksjon() throws Exception {
        var factory = entityManager.getEntityManagerFactory();
        UUID id;
        Long fagsakId;
        String saksnummer;
        AktørId aktør;
        JournalpostInfo arkivert;
        try (var seed = factory.createEntityManager()) {
            seed.getTransaction().begin();
            aktør = AktørId.dummy();
            var fagsak = Fagsak.opprettNy(AKTIVITETSPENGER, aktør, new Saksnummer("987650001"),
                LocalDate.of(2026, 5, 1), LocalDate.of(2027, 4, 30));
            new FagsakRepository(seed).opprettNy(fagsak);
            var r = new AktivitetspengerPapirsøknad(aktør, new JournalpostId("654320"),
                LocalDateTime.of(2026, 4, 20, 0, 30));
            r.knyttTilSak(fagsak.getId(), LocalDate.of(2026, 5, 1));
            r.journalført();
            new AktivitetspengerPapirsøknadRepository(seed).lagre(r);
            id = r.getId();
            fagsakId = fagsak.getId();
            saksnummer = fagsak.getSaksnummer().getVerdi();
            arkivert = new JournalpostInfo();
            arkivert.setIdent(aktør);
            arkivert.setType("I");
            arkivert.setTema(Tema.AVP);
            arkivert.setJournalstatus(Journalstatus.JOURNALFOERT);
            arkivert.setFagsakId(saksnummer);
            arkivert.setFagsakSystem(Fagsystem.UNG_SAK.getOffisiellKode());
            arkivert.setMottattTidspunkt(LocalDateTime.of(2026, 5, 2, 12, 0));
            arkivert.setStrukturertPayload(JsonUtils.toString(PapirsøknadMapper.map(r,
                AktivitetspengerPapirsøknadTjenesteTest.søkerIdent(), AktivitetspengerPapirsøknadTjenesteTest.opplysninger())));
            seed.getTransaction().commit();
        }
        var dokarkiv = mock(DokArkivKlient.class);
        when(dokarkiv.opprettJournalpostOgFerdigstill(any()))
            .thenReturn(new OpprettJournalpostResponse("987654", List.of(), true, null));
        var publisering = mock(PapirinnsendingPubliseringTjeneste.class);
        var request = new SendInnPapirsøknadRequest(saksnummer, id, AktivitetspengerPapirsøknadTjenesteTest.opplysninger());
        try {
            doThrow(new IllegalStateException("Lokal feil etter journalføring")).when(publisering).publiser(any(), eq(Hendelse.LUKKET));
            try (var forsøk = factory.createEntityManager()) {
                forsøk.getTransaction().begin();
                try {
                    var tjeneste = tjeneste(forsøk, aktør, dokarkiv, publisering, arkivert);
                    assertThatThrownBy(() -> tjeneste.sendInn(request)).isInstanceOf(IllegalStateException.class)
                        .hasMessage("Lokal feil etter journalføring");
                } finally {
                    forsøk.getTransaction().rollback();
                }
            }
            try (var executor = Executors.newSingleThreadExecutor(); var nyttForsøk = factory.createEntityManager()) {
                nyttForsøk.getTransaction().begin();
                try {
                    var før = new AktivitetspengerPapirsøknadRepository(nyttForsøk).finn(id, false).orElseThrow();
                    assertThat(før.getStatus()).isEqualTo(PapirsøknadStatus.KLAR_FOR_REGISTRERING);
                    assertThat(før.getOppgavestatus()).isEqualTo(PapirinnsendingOppgavestatus.AAPEN);
                    assertThat(før.getInnsendtTidspunkt()).isNull();
                    assertThat(før.getStrukturertJournalpostId()).isNull();
                    reset(publisering);
                    var tjeneste = tjeneste(nyttForsøk, aktør, dokarkiv, publisering, arkivert);
                    assertThat(tjeneste.sendInn(request).status()).isEqualTo(PapirsøknadStatus.INNSENDT);
                    assertThat(tjeneste.sendInn(request).oppgavestatus()).isEqualTo(PapirinnsendingOppgavestatus.LUKKET);
                    var startet = new CountDownLatch(1);
                    var samtidig = executor.submit(() -> {
                        try (var em = factory.createEntityManager()) {
                            em.getTransaction().begin();
                            try {
                                em.createNativeQuery("set local lock_timeout = '5s'").executeUpdate();
                                startet.countDown();
                                var svar = tjeneste(em, aktør, dokarkiv, publisering, arkivert).sendInn(request);
                                em.getTransaction().commit();
                                return svar;
                            } finally {
                                if (em.getTransaction().isActive()) {
                                    em.getTransaction().rollback();
                                }
                            }
                        }
                    });
                    assertThat(startet.await(5, TimeUnit.SECONDS)).isTrue();
                    assertThatThrownBy(() -> samtidig.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                    nyttForsøk.getTransaction().commit();
                    assertThat(samtidig.get(5, TimeUnit.SECONDS).oppgavestatus()).isEqualTo(PapirinnsendingOppgavestatus.LUKKET);
                } finally {
                    if (nyttForsøk.getTransaction().isActive()) {
                        nyttForsøk.getTransaction().rollback();
                    }
                }
            }
            try (var kontroll = factory.createEntityManager()) {
                var lagret = new AktivitetspengerPapirsøknadRepository(kontroll).finn(id, false).orElseThrow();
                assertThat(lagret.getStatus()).isEqualTo(PapirsøknadStatus.INNSENDT);
                assertThat(lagret.getStrukturertJournalpostId()).isEqualTo(new JournalpostId("987654"));
                assertThat(lagret.getMottattTidspunkt()).isEqualTo(LocalDateTime.of(2026, 4, 20, 0, 30));
            }
            verify(dokarkiv, times(2)).opprettJournalpostOgFerdigstill(any());
            verify(publisering, times(1)).publiser(any(), eq(Hendelse.LUKKET));
        } finally {
            try (var cleanup = factory.createEntityManager()) {
                cleanup.getTransaction().begin();
                cleanup.createNativeQuery("set local lock_timeout = '5s'").executeUpdate();
                cleanup.remove(cleanup.find(AktivitetspengerPapirsøknad.class, id));
                cleanup.flush();
                cleanup.createQuery("delete from Fagsak f where f.id = :id")
                    .setParameter("id", fagsakId).executeUpdate();
                cleanup.getTransaction().commit();
            }
        }
    }

    private static AktivitetspengerPapirsøknadTjeneste tjeneste(EntityManager em, AktørId aktør,
            DokArkivKlient dokarkiv, PapirinnsendingPubliseringTjeneste publisering, JournalpostInfo arkivert) {
        var arkiv = mock(ArkivTjeneste.class);
        when(arkiv.hentJournalpostInfo(any())).thenReturn(arkivert);
        var tps = mock(TpsTjeneste.class);
        var person = mock(Personinfo.class);
        when(person.getPersonIdent()).thenReturn(AktivitetspengerPapirsøknadTjenesteTest.søkerIdent());
        when(person.getNavn()).thenReturn("Test");
        when(tps.hentBrukerForAktør(aktør, AKTIVITETSPENGER)).thenReturn(Optional.of(person));
        var pdf = mock(PdfGenKlient.class);
        when(pdf.lagDokument(any(), any(), any(), eq(false))).thenReturn(new PdfGenDokument(new byte[]{1}, ""));
        var enhet = mock(BehandlendeEnhetTjeneste.class);
        when(enhet.finnBehandlendeEnhetFor(any(), eq(BehandlingDel.NAV_KONTOR))).thenReturn(new OrganisasjonsEnhet("0100", "Nav"));
        return new AktivitetspengerPapirsøknadTjeneste(new AktivitetspengerPapirsøknadRepository(em), new FagsakRepository(em),
            mock(AktivitetspengerSøknadMottaker.class), mock(PersoninfoAdapter.class), arkiv,
            mock(TilJournalføringTjeneste.class), tps, pdf, dokarkiv, enhet, publisering);
    }
}
