package no.nav.ung.sak.mottak.dokumentmottak;

import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottattDokument;

import java.util.List;

public record UtsattDokumentVurdering(
    List<MottattDokument> skalUtsettes,
    List<MottattDokument> skalIkkeUtsettes
) {
}
