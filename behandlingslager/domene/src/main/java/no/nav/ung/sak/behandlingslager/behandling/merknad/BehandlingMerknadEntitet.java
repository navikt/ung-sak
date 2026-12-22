package no.nav.ung.sak.behandlingslager.behandling.merknad;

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

@Entity(name = "BehandlingMerknad")
@Table(name = "BEHANDLING_MERKNAD")
public class BehandlingMerknadEntitet extends BaseEntitet {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_BEHANDLING_MERKNAD")
    private Long id;

    @Column(name = "behandling_id", nullable = false, updatable = false)
    private Long behandlingId;

    @Column(name = "aktiv", nullable = false)
    private boolean aktiv = true;

    @Version
    @Column(name = "versjon", nullable = false)
    private long versjon;

    @Column(name = "fritekst", nullable = false)
    private String fritekst;

    @Column(name = "merknad_type_kode", nullable = false, updatable = false)
    @Convert(converter = MerknadTypeKodeConverter.class)
    private MerknadType merknadType;

    @Column(name = "manuelt_registrert", nullable = false, updatable = false)
    private boolean manueltRegistrert;

    BehandlingMerknadEntitet() {
    }

    public BehandlingMerknadEntitet(Long behandlingId, MerknadType merknadType, String fritekst, boolean manueltRegistrert) {
        if (merknadType.getPlassering() != MerknadPlassering.BEHANDLING) {
            throw new IllegalArgumentException("MerknadType " + merknadType + " har plassering " + merknadType.getPlassering() + ", må være BEHANDLING for BehandlingMerknad");
        }
        this.behandlingId = behandlingId;
        this.merknadType = merknadType;
        this.fritekst = fritekst;
        this.manueltRegistrert = manueltRegistrert;
    }

    public Long getBehandlingId() {
        return behandlingId;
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
