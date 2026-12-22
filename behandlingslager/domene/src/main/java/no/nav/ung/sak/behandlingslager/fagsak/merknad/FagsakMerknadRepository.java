package no.nav.ung.sak.behandlingslager.fagsak.merknad;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import no.nav.ung.kodeverk.produksjonsstyring.MerknadType;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Dependent
public class FagsakMerknadRepository {

    private EntityManager entityManager;

    @Inject
    public FagsakMerknadRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public Set<MerknadType> hentMerknadTyper(Long fagsakId) {
        return hentFagsakMerknader(fagsakId).stream().map(FagsakMerknad::merknadType).collect(Collectors.toSet());
    }

    public List<FagsakMerknad> hentFagsakMerknader(Long fagsakId) {
        return hentMerknader(fagsakId).stream().map(FagsakMerknad::new).toList();
    }

    public void registrerMerknad(Long fagsakId, MerknadType merknadType, String fritekst, boolean manueltRegistrert) {
        deaktiver(fagsakId, merknadType);
        entityManager.persist(new FagsakMerknadEntitet(fagsakId, merknadType, fritekst, manueltRegistrert));
        entityManager.flush();
    }

    public void deaktiver(Long fagsakId, MerknadType merknadType) {
        hentMerknader(fagsakId)
            .stream()
            .filter(m -> m.getMerknadType() == merknadType)
            .forEach(this::deaktiver);
    }

    public boolean harBrukerSattEllerFjernetMerknad(Long fagsakId, MerknadType merknadType) {
        TypedQuery<Long> query = entityManager.createQuery(
                "SELECT COUNT(merknad) FROM FagsakMerknad merknad WHERE merknad.fagsakId = :fagsak_id AND merknad.merknadType = :merknad_type AND merknad.manueltRegistrert = TRUE",
                Long.class)
            .setParameter("fagsak_id", fagsakId)
            .setParameter("merknad_type", merknadType);
        return query.getSingleResult() > 0;
    }

    private void deaktiver(FagsakMerknadEntitet merknad) {
        merknad.deaktiver();
        entityManager.persist(merknad);
        entityManager.flush();
    }

    private List<FagsakMerknadEntitet> hentMerknader(Long fagsakId) {
        TypedQuery<FagsakMerknadEntitet> query = entityManager.createQuery(
                "SELECT merknad FROM FagsakMerknad merknad WHERE merknad.fagsakId = :fagsak_id AND merknad.aktiv = TRUE",
                FagsakMerknadEntitet.class)
            .setParameter("fagsak_id", fagsakId);
        return query.getResultList();
    }
}
