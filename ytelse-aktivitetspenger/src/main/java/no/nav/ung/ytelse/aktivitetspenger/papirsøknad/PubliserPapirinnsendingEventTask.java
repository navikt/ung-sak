package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.k9.prosesstask.api.ProsessTask;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskHandler;

@ApplicationScoped
@ProsessTask("avp.papirinnsending.publiser")
public class PubliserPapirinnsendingEventTask implements ProsessTaskHandler {
    public static final String EKSTERN_ID = "eksternId";
    private PapirinnsendingKafkaProducer producer;

    protected PubliserPapirinnsendingEventTask() {
    }

    @Inject
    public PubliserPapirinnsendingEventTask(PapirinnsendingKafkaProducer producer) {
        this.producer = producer;
    }

    @Override
    public void doTask(ProsessTaskData data) {
        producer.send(data.getPropertyValue(EKSTERN_ID), data.getPayloadAsString());
    }
}
