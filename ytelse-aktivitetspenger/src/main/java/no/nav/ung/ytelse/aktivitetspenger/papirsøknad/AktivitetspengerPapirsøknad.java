package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.PersonIdent;

import java.time.LocalDate;
import java.util.Objects;

public record AktivitetspengerPapirsøknad(
    PersonIdent søker,
    LocalDate søknadsdato,
    boolean erBosattITrondheim,
    boolean harBoddINorge,
    boolean harJobbetUtenforNorge,
    JournalpostId originalJournalpostId,
    String portenReferanse
) {

    public AktivitetspengerPapirsøknad {
        Objects.requireNonNull(søker, "søker");
        Objects.requireNonNull(søknadsdato, "søknadsdato");
        Objects.requireNonNull(originalJournalpostId, "originalJournalpostId");
        Objects.requireNonNull(portenReferanse, "portenReferanse");
    }

    @Override
    public String toString() {
        return "AktivitetspengerPapirsøknad{søknadsdato=" + søknadsdato
            + ", originalJournalpostId=" + originalJournalpostId.getVerdi()
            + ", portenReferanse=" + portenReferanse + "}";
    }
}
