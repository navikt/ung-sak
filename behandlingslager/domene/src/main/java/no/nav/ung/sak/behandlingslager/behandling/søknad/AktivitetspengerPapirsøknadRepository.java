package no.nav.ung.sak.behandlingslager.behandling.søknad;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import no.nav.k9.felles.jpa.HibernateVerktøy;
import no.nav.ung.sak.typer.JournalpostId;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Dependent
public class AktivitetspengerPapirsøknadRepository {

    private final EntityManager entityManager;

    @Inject
    public AktivitetspengerPapirsøknadRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public Optional<AktivitetspengerPapirsøknad> finn(JournalpostId journalpostId) {
        return HibernateVerktøy.hentUniktResultat(entityManager.createQuery(
                "from AktivitetspengerPapirsøknad where originalJournalpostId = :journalpostId",
                AktivitetspengerPapirsøknad.class)
            .setParameter("journalpostId", journalpostId.getVerdi()));
    }

    public Optional<AktivitetspengerPapirsøknad> finn(UUID id, boolean lås) {
        return Optional.ofNullable(entityManager.find(AktivitetspengerPapirsøknad.class, id,
            lås ? LockModeType.PESSIMISTIC_WRITE : LockModeType.NONE));
    }

    public Optional<AktivitetspengerPapirsøknad> finnSøknadId(String søknadId) {
        return HibernateVerktøy.hentUniktResultat(entityManager.createQuery(
                "from AktivitetspengerPapirsøknad where cast(id as string) = :soknadId",
                AktivitetspengerPapirsøknad.class)
            .setParameter("soknadId", søknadId)
            .setLockMode(LockModeType.PESSIMISTIC_WRITE));
    }

    public void låsJournalpost(JournalpostId journalpostId) {
        entityManager.createNativeQuery("select 1 from pg_advisory_xact_lock(hashtextextended(:nokkel, 0))", Integer.class)
            .setParameter("nokkel", "avp-papirjournalpost:" + journalpostId.getVerdi())
            .getSingleResult();
    }

    public List<AktivitetspengerPapirsøknad> hentForFagsak(Long fagsakId) {
        return entityManager.createQuery(
                "from AktivitetspengerPapirsøknad where fagsakId = :fagsakId order by opprettetTidspunkt, id",
                AktivitetspengerPapirsøknad.class)
            .setParameter("fagsakId", fagsakId)
            .getResultList();
    }

    public void lagre(AktivitetspengerPapirsøknad registrering) {
        entityManager.persist(registrering);
        entityManager.flush();
    }

    public void låsPerson(String aktørId) {
        // Transaksjonslåsen dekker også tilfellet der personen ennå ikke har en fagsak.
        entityManager.createNativeQuery("select 1 from pg_advisory_xact_lock(hashtextextended(:nokkel, 0))", Integer.class)
            .setParameter("nokkel", "avp-papirsoknad:" + aktørId)
            .getSingleResult();
    }
}
