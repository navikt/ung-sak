package no.nav.ung.sak.behandlingslager.fagsak.merknad;

import no.nav.ung.kodeverk.produksjonsstyring.MerknadPlassering;
import no.nav.ung.kodeverk.produksjonsstyring.MerknadType;

public record FagsakMerknad(MerknadType merknadType, String fritekst, boolean manueltRegistrert) {
    public FagsakMerknad {
        if (merknadType != null && merknadType.getPlassering() != MerknadPlassering.FAGSAK) {
            throw new IllegalArgumentException("MerknadType " + merknadType + " har plassering " + merknadType.getPlassering() + ", må være FAGSAK for FagsakMerknad");
        }
    }

    FagsakMerknad(FagsakMerknadEntitet e) {
        this(e.getMerknadType(), e.getFritekst(), e.isManueltRegistrert());
    }
}
