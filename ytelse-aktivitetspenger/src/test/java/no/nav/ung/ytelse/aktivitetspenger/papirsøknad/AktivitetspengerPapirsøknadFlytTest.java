package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.k9.felles.integrasjon.saf.Tema;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskStatus;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.k9.søknad.JsonUtils;
import no.nav.ung.domenetjenester.arkiv.ArkivTjeneste;
import no.nav.ung.domenetjenester.arkiv.JournalpostInfo;
import no.nav.ung.domenetjenester.arkiv.journal.TilJournalføringTjeneste;
import no.nav.ung.kodeverk.Fagsystem;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.kodeverk.dokument.DokumentStatus;
import no.nav.ung.sak.behandling.FagsakTjeneste;
import no.nav.ung.sak.behandlingslager.aktør.Personinfo;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottatteDokumentRepository;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakLåsRepository;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakRepository;
import no.nav.ung.sak.db.util.CdiDbAwareTest;
import no.nav.ung.sak.dokument.arkiv.DokumentArkivTjeneste;
import no.nav.ung.sak.domene.person.pdl.PersoninfoAdapter;
import no.nav.ung.sak.domene.person.tps.TpsTjeneste;
import no.nav.ung.sak.formidling.dokarkiv.DokArkivKlient;
import no.nav.ung.sak.formidling.pdfgen.PdfGenKlient;
import no.nav.ung.sak.mottak.SøknadMottakTjeneste;
import no.nav.ung.sak.mottak.dokumentmottak.DokumentValidatorProvider;
import no.nav.ung.sak.mottak.dokumentmottak.HåndterMottattDokumentTask;
import no.nav.ung.sak.mottak.dokumentmottak.MottatteDokumentTjeneste;
import no.nav.ung.sak.mottak.dokumentmottak.SaksbehandlingDokumentmottakTjeneste;
import no.nav.ung.sak.produksjonsstyring.behandlingenhet.BehandlendeEnhetTjeneste;
import no.nav.ung.sak.test.util.fagsak.FagsakBuilder;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.PersonIdent;
import no.nav.ung.sak.typer.Saksnummer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@CdiDbAwareTest
class AktivitetspengerPapirsøknadFlytTest {

    private static final JournalpostId STRUKTURERT = new JournalpostId("1001");
    private static final JournalpostId ORIGINAL = new JournalpostId("999");
    private static final AktivitetspengerPapirsøknad PAPIRSØKNAD = new AktivitetspengerPapirsøknad(
        PersonIdent.fra("00000012327"), LocalDate.of(2026, 12, 1), true, true, false, ORIGINAL, "ABC-123");

    @Inject
    private EntityManager entityManager;
    @Inject
    private DokumentValidatorProvider validatorProvider;
    @Inject
    private ProsessTaskTjeneste taskTjeneste;

    private Fagsak fagsak;
    private String arkivertJson;

    @BeforeEach
    void opprettSak() {
        fagsak = FagsakBuilder.nyFagsak(FagsakYtelseType.AKTIVITETSPENGER)
            .medBruker(new AktørId(Long.toString(ThreadLocalRandom.current().nextLong(8_000_000_000_000L, 9_000_000_000_000L))))
            .medSaksnummer(new Saksnummer("PAPIR" + UUID.randomUUID().toString().substring(0, 8))).build();
        new FagsakRepository(entityManager).opprettNy(fagsak);
        arkivertJson = JsonUtils.toString(AktivitetspengerPapirsøknadMapper.tilSøknad(PAPIRSØKNAD));
        entityManager.getTransaction().commit();
        entityManager.clear();
        entityManager.getTransaction().begin();
    }

    @AfterEach
    void ryddTestdata() {
        if (entityManager.getTransaction().isActive()) {
            entityManager.getTransaction().rollback();
        }
        entityManager.clear();
        entityManager.getTransaction().begin();
        for (var task : mottakstasker()) {
            entityManager.createNativeQuery("delete from prosess_task where id = :id")
                .setParameter("id", task.getId()).executeUpdate();
        }
        for (var dokument : dokumentRepository(entityManager).hentMottatteDokument(fagsak.getId(), List.of(STRUKTURERT), DokumentStatus.values())) {
            entityManager.remove(dokument);
        }
        entityManager.flush();
        entityManager.createNativeQuery("delete from fagsak where id = :id").setParameter("id", fagsak.getId()).executeUpdate();
        entityManager.getTransaction().commit();
    }

    @Test
    void lagrer_dokument_og_task_varig_og_gjenopptar_uten_duplikater_etter_behandling() {
        var tjeneste = tjeneste(entityManager, taskTjeneste);
        tjeneste.registrerSøknad(PAPIRSØKNAD, STRUKTURERT);
        tjeneste.registrerSøknad(PAPIRSØKNAD, STRUKTURERT);
        var dokument = dokumentRepository(entityManager).hentMottatteDokument(fagsak.getId(), List.of(STRUKTURERT), DokumentStatus.values()).getFirst();
        dokumentRepository(entityManager).lagre(dokument, DokumentStatus.GYLDIG);
        entityManager.getTransaction().commit();
        entityManager.clear();
        entityManager.getTransaction().begin();
        tjeneste.registrerSøknad(PAPIRSØKNAD, STRUKTURERT);

        assertThat(dokumentRepository(entityManager).hentMottatteDokument(fagsak.getId(), List.of(STRUKTURERT), DokumentStatus.values()))
            .singleElement().satisfies(d -> {
                assertThat(d.getPayload()).isEqualToIgnoringNewLines(arkivertJson);
                assertThat(d.getType()).isEqualTo(Brevkode.AKTIVITETSPENGER_SOKNAD);
                assertThat(d.getStatus()).isEqualTo(DokumentStatus.GYLDIG);
                assertThat(d.getMottattDato()).isEqualTo(PAPIRSØKNAD.søknadsdato());
                assertThat(d.getMottattTidspunkt()).isEqualTo(PAPIRSØKNAD.søknadsdato().atStartOfDay());
                assertThat(d.getBehandlingId()).isNull();
            });
        assertThat(mottakstasker()).singleElement().satisfies(task ->
            assertThat(task.getPropertyValue(HåndterMottattDokumentTask.MOTTATT_DOKUMENT_ID_KEY)).isEqualTo(dokument.getId().toString()));
    }

    @Test
    void feil_ruller_tilbake_både_dokument_og_task_og_tillater_nytt_forsøk() {
        var feilendeTaskTjeneste = mock(ProsessTaskTjeneste.class);
        doAnswer(invocation -> {
            taskTjeneste.lagre(invocation.<ProsessTaskData>getArgument(0));
            throw new IllegalStateException("Feil etter lagring");
        }).when(feilendeTaskTjeneste).lagre(any(ProsessTaskData.class));

        assertThatThrownBy(() -> tjeneste(entityManager, feilendeTaskTjeneste).registrerSøknad(PAPIRSØKNAD, STRUKTURERT))
            .hasMessageContaining("strukturertJournalpostId=1001");
        entityManager.getTransaction().rollback();
        entityManager.clear();
        entityManager.getTransaction().begin();
        assertThat(dokumentRepository(entityManager).hentMottatteDokument(fagsak.getId(), List.of(STRUKTURERT), DokumentStatus.values())).isEmpty();
        assertThat(mottakstasker()).isEmpty();

        tjeneste(entityManager, taskTjeneste).registrerSøknad(PAPIRSØKNAD, STRUKTURERT);
        entityManager.getTransaction().commit();
        entityManager.clear();
        entityManager.getTransaction().begin();
        assertThat(dokumentRepository(entityManager).hentMottatteDokument(fagsak.getId(), List.of(STRUKTURERT), DokumentStatus.values())).hasSize(1);
        assertThat(mottakstasker()).hasSize(1);
    }

    @Test
    void samtidige_gjenopptakelser_lagrer_ett_dokument_og_oppretter_en_task() throws Exception {
        var tasker = mock(ProsessTaskTjeneste.class);
        var klare = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var entityManagerFactory = entityManager.getEntityManagerFactory();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var forsøk = java.util.stream.IntStream.range(0, 2).mapToObj(i -> executor.submit(() -> {
                try (var em = entityManagerFactory.createEntityManager()) {
                    em.getTransaction().begin();
                    var tjeneste = tjeneste(em, tasker);
                    klare.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Testen startet ikke");
                    }
                    try {
                        tjeneste.registrerSøknad(PAPIRSØKNAD, STRUKTURERT);
                        em.getTransaction().commit();
                    } finally {
                        if (em.getTransaction().isActive()) {
                            em.getTransaction().rollback();
                        }
                    }
                }
                return null;
            })).toList();
            assertThat(klare.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            for (var resultat : forsøk) {
                resultat.get(20, TimeUnit.SECONDS);
            }
        } finally {
            start.countDown();
        }
        assertThat(dokumentRepository(entityManager).hentMottatteDokument(fagsak.getId(), List.of(STRUKTURERT), DokumentStatus.values())).hasSize(1);
        verify(tasker, times(1)).lagre(any(ProsessTaskData.class));
    }

    private List<ProsessTaskData> mottakstasker() {
        return taskTjeneste.finnAlle(HåndterMottattDokumentTask.TASKTYPE, ProsessTaskStatus.KLAR).stream()
            .filter(task -> fagsak.getId().equals(task.getFagsakId())).toList();
    }

    private MottatteDokumentRepository dokumentRepository(EntityManager em) {
        return new MottatteDokumentRepository(em);
    }

    private AktivitetspengerPapirsøknadTjeneste tjeneste(EntityManager em, ProsessTaskTjeneste tasker) {
        var arkiv = mock(ArkivTjeneste.class);
        var original = journalpost();
        when(arkiv.hentJournalpostInfo(ORIGINAL)).thenReturn(original);
        var strukturert = journalpost();
        strukturert.setStrukturertPayload(arkivertJson);
        when(arkiv.hentJournalpostInfo(STRUKTURERT)).thenReturn(strukturert);
        var person = mock(Personinfo.class);
        when(person.getAktørId()).thenReturn(fagsak.getAktørId());
        var tps = mock(TpsTjeneste.class);
        when(tps.hentBrukerForFnr(any(), any())).thenReturn(Optional.of(person));
        var fagsaker = mock(FagsakTjeneste.class);
        when(fagsaker.finnesEnFagsakSomOverlapper(any(), any(), any(), any())).thenReturn(Optional.of(em.find(Fagsak.class, fagsak.getId())));
        @SuppressWarnings("unchecked")
        Instance<SøknadMottakTjeneste> søknadMottaker = mock(Instance.class);
        var dokumenter = dokumentRepository(em);
        return new AktivitetspengerPapirsøknadTjeneste(arkiv, mock(DokumentArkivTjeneste.class), mock(TilJournalføringTjeneste.class),
            new PapirsøknadJournalpostKontroll(), mock(PersoninfoAdapter.class), tps, fagsaker, søknadMottaker,
            mock(BehandlendeEnhetTjeneste.class), mock(PdfGenKlient.class), mock(DokArkivKlient.class),
            new SaksbehandlingDokumentmottakTjeneste(tasker, validatorProvider, new MottatteDokumentTjeneste(dokumenter)),
            dokumenter, new FagsakLåsRepository(em));
    }

    private JournalpostInfo journalpost() {
        var journalpost = new JournalpostInfo();
        journalpost.setJournalstatus(Journalstatus.JOURNALFOERT);
        journalpost.setIdent(fagsak.getAktørId());
        journalpost.setFagsakId(fagsak.getSaksnummer().getVerdi());
        journalpost.setFagsakSystem(Fagsystem.UNG_SAK.getOffisiellKode());
        journalpost.setType("I");
        journalpost.setTema(Tema.AVP);
        journalpost.setBrevkode(Brevkode.AKTIVITETSPENGER_SOKNAD.getOffisiellKode());
        return journalpost;
    }
}
