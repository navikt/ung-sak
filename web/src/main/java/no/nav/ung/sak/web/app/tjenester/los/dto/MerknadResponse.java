package no.nav.ung.sak.web.app.tjenester.los.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import no.nav.ung.kodeverk.produksjonsstyring.MerknadType;
import no.nav.ung.sak.behandlingslager.behandling.merknad.BehandlingMerknad;
import no.nav.ung.sak.behandlingslager.fagsak.merknad.FagsakMerknad;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record MerknadResponse(
    @NotNull
    MerknadRecord hastesak,
    @NotNull
    MerknadRecord utenlandssak
) {
    public MerknadResponse {
        Objects.requireNonNull(hastesak);
        Objects.requireNonNull(utenlandssak);
    }

    public MerknadResponse(List<BehandlingMerknad> behandlingMerknader, List<FagsakMerknad> fagsakMerknader) {
        this(
            MerknadRecord.byggForBehandling(behandlingMerknader.stream().filter(m -> m.merknadType() == MerknadType.HASTESAK).findFirst()),
            MerknadRecord.byggForFagsak(fagsakMerknader.stream().filter(m -> m.merknadType() == MerknadType.UTENLANDSSAK).findFirst())
        );
    }

    public record MerknadRecord(
        boolean aktiv,
        @Size(max = 2000)
        String fritekst
    ) {
        public static MerknadRecord byggForBehandling(Optional<BehandlingMerknad> merknad) {
            if (merknad.isEmpty()) {
                return new MerknadRecord(false, null);
            } else {
                return new MerknadRecord(true, merknad.get().fritekst());
            }
        }

        public static MerknadRecord byggForFagsak(Optional<FagsakMerknad> merknad) {
            if (merknad.isEmpty()) {
                return new MerknadRecord(false, null);
            } else {
                return new MerknadRecord(true, merknad.get().fritekst());
            }
        }
    }
}
