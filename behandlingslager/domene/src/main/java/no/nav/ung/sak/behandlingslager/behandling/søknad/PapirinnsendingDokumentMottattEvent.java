package no.nav.ung.sak.behandlingslager.behandling.søknad;

import no.nav.ung.sak.typer.JournalpostId;

public record PapirinnsendingDokumentMottattEvent(Long fagsakId, JournalpostId journalpostId, String payload) {
    @Override
    public String toString() {
        return "PapirinnsendingDokumentMottattEvent[journalpostId=" + journalpostId + "]";
    }
}
