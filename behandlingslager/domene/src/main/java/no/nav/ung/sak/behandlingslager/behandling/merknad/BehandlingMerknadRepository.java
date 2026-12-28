package no.nav.ung.sak.behandlingslager.behandling.merknad;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import no.nav.ung.kodeverk.produksjonsstyring.MerknadType;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Dependent
public class BehandlingMerknadRepository {

    private EntityManager entityManager;

    @Inject
    public BehandlingMerknadRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public Set<MerknadType> hentMerknadTyper(Long behandlingId) {
        return hentBehandlingMerknader(behandlingId).stream().map(BehandlingMerknad::merknadType).collect(Collectors.toSet());
    }

    public List<BehandlingMerknad> hentBehandlingMerknader(Long behandlingId) {
        return hentMerknader(behandlingId).stream().map(BehandlingMerknad::new).toList();
    }

    public void registrerMerknad(Long behandlingId, MerknadType merknadType, String fritekst, boolean manueltRegistrert) {
        deaktiver(behandlingId, merknadType);
        entityManager.persist(new BehandlingMerknadEntitet(behandlingId, merknadType, fritekst, manueltRegistrert));
        entityManager.flush();
    }

    public void deaktiver(Long behandlingId, MerknadType merknadType) {
        hentMerknader(behandlingId)
            .stream()
            .filter(m -> m.getMerknadType() == merknadType)
            .forEach(this::deaktiver);
    }

    private void deaktiver(BehandlingMerknadEntitet merknad) {
        merknad.deaktiver();
        entityManager.persist(merknad);
        entityManager.flush();
    }

    private List<BehandlingMerknadEntitet> hentMerknader(Long behandlingId) {
        TypedQuery<BehandlingMerknadEntitet> query = entityManager.createQuery(
                "SELECT merknad FROM BehandlingMerknad merknad WHERE merknad.behandlingId = :behandling_id AND merknad.aktiv = TRUE",
                BehandlingMerknadEntitet.class)
            .setParameter("behandling_id", behandlingId);
        return query.getResultList();
    }
}
