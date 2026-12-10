package no.nav.ung.sak.mottak.dokumentmottak;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.k9.felles.testutilities.cdi.WeldContext;
import no.nav.k9.felles.testutilities.db.NonTransactional;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskStatus;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.kodeverk.dokument.DokumentStatus;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottattDokument;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottatteDokumentRepository;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakRepository;
import no.nav.ung.sak.db.util.CdiDbAwareTest;
import no.nav.ung.sak.test.util.fagsak.FagsakBuilder;
import no.nav.ung.sak.typer.JournalpostId;
import org.junit.jupiter.api.Test;

@CdiDbAwareTest
@NonTransactional
class UtsattDokumentbehandlingSamtidighetTest {

    @Inject
    private EntityManager entityManager;
    @Inject
    private FagsakRepository fagsakRepository;
    @Inject
    private MottatteDokumentRepository dokumentRepository;
    @Inject
    private ProsessTaskTjeneste prosessTaskTjeneste;

    @Test
    void samtidige_gjenopptak_skal_bare_opprette_en_håndteringstask() throws Exception {
        var fagsak = FagsakBuilder.nyFagsak(FagsakYtelseType.AKTIVITETSPENGER).build();
        entityManager.getTransaction().begin();
        fagsakRepository.opprettNy(fagsak);
        var dokument = new MottattDokument.Builder()
            .medFagsakId(fagsak.getId())
            .medJournalPostId(new JournalpostId("1234"))
            .medMottattDato(LocalDate.of(2026, 12, 1))
            .medType(Brevkode.AKTIVITETSPENGER_SOKNAD)
            .build();
        dokumentRepository.lagre(dokument, DokumentStatus.UTSATT_BEHANDLING);
        entityManager.getTransaction().commit();
        entityManager.clear();

        try (var executor = Executors.newFixedThreadPool(2)) {
            var start = new CyclicBarrier(2);
            var første = executor.submit(() -> gjenopptaITransaksjon(fagsak.getId(), start));
            var andre = executor.submit(() -> gjenopptaITransaksjon(fagsak.getId(), start));
            første.get(15, TimeUnit.SECONDS);
            andre.get(15, TimeUnit.SECONDS);

            entityManager.getTransaction().begin();
            assertThat(prosessTaskTjeneste.finnAlle(HåndterMottattDokumentTask.TASKTYPE, ProsessTaskStatus.KLAR).stream()
                .filter(t -> fagsak.getId().equals(t.getFagsakId()))).hasSize(1);
            assertThat(dokumentRepository.hentMottattDokument(dokument.getId()).orElseThrow().getStatus()).isEqualTo(DokumentStatus.BEHANDLER);
            entityManager.getTransaction().rollback();
        } finally {
            ryddTestdata(fagsak.getId(), dokument.getId());
        }
    }

    private void gjenopptaITransaksjon(Long fagsakId, CyclicBarrier start) {
        WeldContext.getInstance().doWithScope(() -> {
            var em = CDI.current().select(EntityManager.class).get();
            em.getTransaction().begin();
            try {
                start.await(10, TimeUnit.SECONDS);
                var taskData = ProsessTaskData.forProsessTask(GjenopptaUtsatteDokumenterTask.class);
                taskData.setFagsakId(fagsakId);
                CDI.current().select(GjenopptaUtsatteDokumenterTask.class, Any.Literal.INSTANCE).get().doTask(taskData);
                em.getTransaction().commit();
                return null;
            } catch (Exception e) {
                if (em.getTransaction().isActive()) {
                    em.getTransaction().rollback();
                }
                throw new IllegalStateException("Gjenopptak i separat transaksjon feilet", e);
            }
        });
    }

    private void ryddTestdata(Long fagsakId, Long dokumentId) {
        if (entityManager.getTransaction().isActive()) {
            entityManager.getTransaction().rollback();
        }
        entityManager.clear();
        entityManager.getTransaction().begin();
        var taskIder = entityManager.createNativeQuery("select prosess_task_id from fagsak_prosess_task where fagsak_id = :fagsakId", Long.class)
            .setParameter("fagsakId", fagsakId).getResultList();
        entityManager.createNativeQuery("delete from fagsak_prosess_task where fagsak_id = :fagsakId")
            .setParameter("fagsakId", fagsakId).executeUpdate();
        if (!taskIder.isEmpty()) {
            entityManager.createNativeQuery("delete from prosess_task where id in (:taskIder)")
                .setParameter("taskIder", taskIder).executeUpdate();
        }
        entityManager.remove(entityManager.find(MottattDokument.class, dokumentId));
        entityManager.flush();
        entityManager.createNativeQuery("delete from fagsak where id = :fagsakId")
            .setParameter("fagsakId", fagsakId).executeUpdate();
        entityManager.getTransaction().commit();
    }
}
