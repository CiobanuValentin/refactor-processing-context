// REFERINTA - cod existent (cloud, bkrevaproxy, branch feature/proxy-refactorization-2.0), transcris din pozele din 02.12.
// Nu se compileaza si poate contine erori de transcriere. Importurile nu erau vizibile.
package com.bnp.pf.transformation.evaproxy.kafka;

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
