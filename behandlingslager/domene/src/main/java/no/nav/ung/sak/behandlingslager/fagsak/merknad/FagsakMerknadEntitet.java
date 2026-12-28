package no.nav.ung.sak.behandlingslager.fagsak.merknad;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import no.nav.ung.kodeverk.produksjonsstyring.MerknadPlassering;
import no.nav.ung.kodeverk.produksjonsstyring.MerknadType;
import no.nav.ung.sak.behandlingslager.BaseEntitet;
import no.nav.ung.sak.behandlingslager.behandling.merknad.MerknadTypeKodeConverter;

@Entity(name = "FagsakMerknad")
@Table(name = "FAGSAK_MERKNAD")
public class FagsakMerknadEntitet extends BaseEntitet {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_FAGSAK_MERKNAD")
    private Long id;

    @Column(name = "fagsak_id", nullable = false, updatable = false)
    private Long fagsakId;

    @Column(name = "aktiv", nullable = false)
    private boolean aktiv = true;

    @Version
    @Column(name = "versjon", nullable = false)
    private long versjon;

    @Column(name = "fritekst", nullable = false)
    private String fritekst;

    @Column(name = "merknad_type", nullable = false, updatable = false)
    @Convert(converter = MerknadTypeKodeConverter.class)
    private MerknadType merknadType;

    @Column(name = "manuelt_registrert", nullable = false, updatable = false)
    private boolean manueltRegistrert;

    FagsakMerknadEntitet() {
    }

    public FagsakMerknadEntitet(Long fagsakId, MerknadType merknadType, String fritekst, boolean manueltRegistrert) {
        if (merknadType.getPlassering() != MerknadPlassering.FAGSAK) {
            throw new IllegalArgumentException("MerknadType " + merknadType + " har plassering " + merknadType.getPlassering() + ", må være FAGSAK for FagsakMerknad");
        }
        this.fagsakId = fagsakId;
        this.merknadType = merknadType;
        this.fritekst = fritekst;
        this.manueltRegistrert = manueltRegistrert;
    }

    public Long getFagsakId() {
        return fagsakId;
    }

    public boolean isAktiv() {
        return aktiv;
    }

    public MerknadType getMerknadType() {
        return merknadType;
    }

    public String getFritekst() {
        return fritekst;
    }

    public boolean isManueltRegistrert() {
        return manueltRegistrert;
    }

    public void deaktiver() {
        this.aktiv = false;
    }
}
