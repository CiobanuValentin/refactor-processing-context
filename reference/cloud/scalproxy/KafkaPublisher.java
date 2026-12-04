// Transcris din poze (04.12) - cloud scalproxy, doar referinta. Se sterge (se foloseste cel din common).
package com.bnp.pf.transformation.scalproxy.kafka;

import com.bnp.pf.transformation.commons.api.utils.OrchestrationMetaDataHandler;
import com.bnp.pf.transformation.kafkaautoconfigure.service.ProducerService;
import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnp.pf.transformation.orchestrator.avro.Signal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.*;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.CORRELATION_HEADER;
import static com.bnp.pf.transformation.commons.api.utils.OrchestrationMetaDataHandler.addKey;

@Component
@Slf4j
@RequiredArgsConstructor
public class KafkaPublisher {
    @Value("${proxy-name}")
    private String proxyName;
    private final Map<String, ProducerService> producerServices;

    public void publishToKafka(String topicName, String correlation, Signal response, LocalDateTime creation, String version) {

        Map<CharSequence, CharSequence> propertiesMap = response.getProperties();
        Set<CharSequence> uniques = new HashSet<>(propertiesMap.values());
        List<CharSequence> duplicates = propertiesMap.values().stream().toList();

        if (uniques.size() != duplicates.size()) {
            Map<CharSequence, CharSequence> tmpReverseMap = new HashMap<>();
            Map<CharSequence, CharSequence> result = new HashMap<>();

            propertiesMap.keySet().forEach(key -> tmpReverseMap.put(propertiesMap.get(key), key));
            tmpReverseMap.keySet().forEach(key -> result.put(tmpReverseMap.get(key), key));
            response.setProperties(result);
        }

        OrchestrationMessage messageToSend = new OrchestrationMessage();
        messageToSend.setData(response);
        OrchestrationMetaDataHandler.addMetaData(messageToSend, proxyName, version, creation);

        log.info("Publishing in topic {} the message {}", topicName, messageToSend);
        producerServices.get(topicName).produce(messageToSend, Collections.singletonMap(CORRELATION_HEADER, correlation), addKey(response.getFlowId()));
    }
}
