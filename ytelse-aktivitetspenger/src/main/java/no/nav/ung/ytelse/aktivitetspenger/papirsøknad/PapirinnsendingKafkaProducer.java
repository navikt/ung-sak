package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.k9.felles.integrasjon.kafka.GenerellKafkaProducer;
import no.nav.k9.felles.integrasjon.kafka.KafkaPropertiesBuilder;
import no.nav.k9.felles.konfigurasjon.konfig.KonfigVerdi;
import org.apache.kafka.clients.producer.ProducerRecord;

@ApplicationScoped
public class PapirinnsendingKafkaProducer {
    private GenerellKafkaProducer producer;
    private String topic;

    protected PapirinnsendingKafkaProducer() {
    }

    @Inject
    public PapirinnsendingKafkaProducer(
        @KonfigVerdi(value = "kafka.papirinnsending.aiven.topic",
            defaultVerdi = "k9saksbehandling.ung-sak-papirinnsending") String topic,
        @KonfigVerdi("KAFKA_BROKERS") String brokers,
        @KonfigVerdi(value = "KAFKA_TRUSTSTORE_PATH", required = false) String truststore,
        @KonfigVerdi(value = "KAFKA_CREDSTORE_PASSWORD", required = false) String password,
        @KonfigVerdi(value = "KAFKA_KEYSTORE_PATH", required = false) String keystore) {
        this.topic = topic;
        var properties = new KafkaPropertiesBuilder().clientId("KP-" + topic)
            .bootstrapServers(brokers).truststorePath(truststore).truststorePassword(password)
            .keystorePath(keystore).keystorePassword(password).buildForProducerAiven();
        producer = new GenerellKafkaProducer(topic, properties);
    }

    public void send(String eksternId, String json) {
        producer.runProducerWithSingleJson(new ProducerRecord<String, String>(topic, eksternId, json));
        producer.flush();
    }
}
