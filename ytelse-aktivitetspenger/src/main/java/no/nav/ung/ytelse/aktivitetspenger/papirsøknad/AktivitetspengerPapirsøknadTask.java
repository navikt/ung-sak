package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.k9.prosesstask.api.ProsessTask;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskHandler;

import java.util.UUID;

@ApplicationScoped
@ProsessTask(AktivitetspengerPapirsøknadTask.TASKTYPE)
public class AktivitetspengerPapirsøknadTask implements ProsessTaskHandler {

    public static final String TASKTYPE = "avp.papirsoknad";
    public static final String REGISTRERING_ID = "registreringId";

    private AktivitetspengerPapirsøknadTjeneste tjeneste;

    protected AktivitetspengerPapirsøknadTask() {
    }

    @Inject
    public AktivitetspengerPapirsøknadTask(AktivitetspengerPapirsøknadTjeneste tjeneste) {
        this.tjeneste = tjeneste;
    }

    @Override
    public void doTask(ProsessTaskData data) {
        tjeneste.behandle(UUID.fromString(data.getPropertyValue(REGISTRERING_ID)));
    }
}
