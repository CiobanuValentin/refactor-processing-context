package com.bnpp.pf.transformation.ckiproxy.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.bnp.pf.transformation.commons.api.generalproxyobs.kafka.KafkaPublisher;
import com.bnp.pf.transformation.kafkaautoconfigure.service.ProducerService;

class ProxyObsBeansConfigTest {
    private final ProxyObsBeansConfig config = new ProxyObsBeansConfig();

    @Test
    void proxyContextValidator_shouldBeCreated() {
        assertThat(config.proxyContextValidator()).isNotNull();
    }

    @Test
    void kafkaPublisherAndResultPublisher_shouldBeCreated() {
        KafkaPublisher kafkaPublisher = config.kafkaPublisher(Map.of("status-topic", mock(ProducerService.class)), "BKRCKI");

        assertThat(kafkaPublisher).isNotNull();
        assertThat(config.proxyResultPublisher(kafkaPublisher)).isNotNull();
    }
}
