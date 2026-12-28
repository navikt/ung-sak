package no.nav.ung.sak.behandlingslager.behandling.merknad;

import no.nav.ung.kodeverk.produksjonsstyring.MerknadPlassering;
import no.nav.ung.kodeverk.produksjonsstyring.MerknadType;

public record BehandlingMerknad(MerknadType merknadType, String fritekst, boolean manueltRegistrert) {
    public BehandlingMerknad {
        if (merknadType != null && merknadType.getPlassering() != MerknadPlassering.BEHANDLING) {
            throw new IllegalArgumentException("MerknadType " + merknadType + " har plassering " + merknadType.getPlassering() + ", må være BEHANDLING for BehandlingMerknad");
        }
    }

    BehandlingMerknad(BehandlingMerknadEntitet e) {
        this(e.getMerknadType(), e.getFritekst(), e.isManueltRegistrert());
    }
}
