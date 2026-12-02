package no.nav.ung.sak.web.server.abac;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import no.nav.k9.felles.konfigurasjon.env.Cluster;
import no.nav.k9.felles.konfigurasjon.env.Environment;

class InternAzureConsumerTest {

    private static final Cluster CLUSTER = Environment.current().getCluster();

    private final AppPdpRequestBuilderImpl builder = new AppPdpRequestBuilderImpl();

    @Test
    void skal_godta_app_i_k9saksbehandling() {
        assertThat(builder.internAzureConsumer(CLUSTER.clusterName() + ":k9saksbehandling:k9-los-api")).isTrue();
    }

    @Test
    void skal_kreve_eksakt_namespace() {
        assertThat(builder.internAzureConsumer(CLUSTER.clusterName() + ":k9saksbehandling-annet:app")).isFalse();
    }

    @Test
    void skal_ikke_godta_dusseldorf() {
        assertThat(builder.internAzureConsumer("dev-gcp:dusseldorf:k9-sak-innsyn-api")).isFalse();
        assertThat(builder.internAzureConsumer("prod-gcp:dusseldorf:k9-sak-innsyn-api")).isFalse();
    }
}
