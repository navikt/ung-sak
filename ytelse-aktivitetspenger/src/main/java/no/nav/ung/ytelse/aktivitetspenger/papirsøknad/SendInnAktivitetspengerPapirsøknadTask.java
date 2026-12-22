package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.k9.prosesstask.api.ProsessTask;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskHandler;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakProsesstaskRekkefølge;
import no.nav.ung.sak.mottak.dokumentmottak.InngåendeSaksdokument;
import no.nav.ung.sak.mottak.dokumentmottak.SaksbehandlingDokumentmottakTjeneste;
import no.nav.ung.sak.typer.JournalpostId;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import static no.nav.ung.kodeverk.behandling.FagsakYtelseType.AKTIVITETSPENGER;

@ApplicationScoped
@ProsessTask(SendInnAktivitetspengerPapirsøknadTask.TASKTYPE)
@FagsakProsesstaskRekkefølge(gruppeSekvens = false)
public class SendInnAktivitetspengerPapirsøknadTask implements ProsessTaskHandler {

    public static final String TASKTYPE = "aktivitetspenger.papirsoknad.sendInn";
    public static final String JOURNALPOST_ID = "journalpostId";
    public static final String MOTTATT_DATO = "mottattDato";

    private SaksbehandlingDokumentmottakTjeneste dokumentmottakTjeneste;

    SendInnAktivitetspengerPapirsøknadTask() {
        // CDI
    }

    @Inject
    public SendInnAktivitetspengerPapirsøknadTask(SaksbehandlingDokumentmottakTjeneste dokumentmottakTjeneste) {
        this.dokumentmottakTjeneste = dokumentmottakTjeneste;
    }

    @Override
    public void doTask(ProsessTaskData prosessTaskData) {
        var fagsakId = Objects.requireNonNull(prosessTaskData.getFagsakId(), "Mangler fagsakId");
        var journalpostId = new JournalpostId(Objects.requireNonNull(prosessTaskData.getPropertyValue(JOURNALPOST_ID), "Mangler journalpostId"));
        var mottattDato = LocalDate.parse(Objects.requireNonNull(prosessTaskData.getPropertyValue(MOTTATT_DATO), "Mangler mottattDato"));
        var payload = Objects.requireNonNull(prosessTaskData.getPayloadAsString(), "Mangler søknadspayload");

        var dokument = InngåendeSaksdokument.builder()
            .medFagsak(fagsakId, AKTIVITETSPENGER)
            .medElektroniskSøknad(true)
            .medType(Brevkode.AKTIVITETSPENGER_SOKNAD)
            .medJournalpostId(journalpostId)
            .medPayload(payload)
            .medForsendelseMottatt(mottattDato)
            .medForsendelseMottatt(mottattDato.atStartOfDay())
            .build();
        dokumentmottakTjeneste.dokumenterAnkommet(List.of(dokument));
    }
}
