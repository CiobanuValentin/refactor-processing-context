// REFERINTA - cod existent (legacy, proxyobs master, bkrevaproxy), transcris din pozele din 02.12.
// Nu se compileaza si poate contine erori de transcriere. Liniile taiate in poza sunt marcate cu /* ...taiat */.
package com.bnp.pf.transformation.evaproxy.consumer;

@Component
@Slf4j
public class ProxyConsumer {

    private final Map<String, ProducerService> producerServices;
    private final ApplicationRepository applicationRepository;
    private final MappingService mappingService;

    // ATENTIE: in legacy statusul e pe producers[1] si error pe producers[0] (in cloud: invers).
    @Value("${kafka.producers[1].topic}")
    private String statusTopic;

    @Value("${kafka.producers[0].topic}")
    private String errorTopic;

    @Value("${app.version:unknown}")
    private String version;

    /* ...constructor */

    @KafkaListener(topics = "${kafka.consumers[0].topic}", containerFactory = "#{kafkaListenerContainerFactory['${kafka.consumers[0].topic}']}")
    public void consume(@Payload OrchestrationMessage signal, @Header(CORRELATION_HEADER) String correlation) {
        log.debug("Received signal from Camunda {}", signal);
        var orchMessage = signal == null ? null : signal.getData();
        var sequInteger = new AtomicInteger(1);
        var errorMessage = new Signal();
        Map<CharSequence, CharSequence> statusResponseParameters = new HashMap<>();
        Map<CharSequence, CharSequence> errorResponseParameters = new HashMap<>();

        Optional<Application> application;

        if (Objects.isNull(correlation)) {
            errorResponseParameters.put(addErrorCount(sequInteger), CORR_ID_EMPTY);
            log.error(CORR_ID_EMPTY);
            publishMessage(errorTopic, null, errorMessage, errorResponseParameters, LocalDateTime.now());
            return;
        }

        if (Objects.isNull(orchMessage)) {
            errorResponseParameters.put(addErrorCount(sequInteger), ORCH_MSG_EMPTY);
            log.error(ORCH_MSG_EMPTY);
            statusResponseParameters.put(STATUS, NOT_OK);
            publishMessage(statusTopic, correlation, new Signal(), statusResponseParameters, LocalDateTime.now());
            publishMessage(errorTopic, correlation, errorMessage, errorResponseParameters, LocalDateTime.now());
            return;
        }

        log.debug("Process started for the business key {} ", orchMessage.getBusinessKey());

        var businessKey = orchMessage.getBusinessKey();
        var flowId = orchMessage.getFlowId();
        var creation = signal.getMetadata() != null ? LocalDateTime.parse(signal.getMetadata().getEventTimeIso8601(), format) : LocalDateTime.now();

        if (Objects.isNull(flowId)) {
            errorResponseParameters.put(addErrorCount(sequInteger), FLOW_ID_EMPTY);
            log.error(FLOW_ID_EMPTY);
            statusResponseParameters.put(STATUS, NOT_OK);
            publishMessage(statusTopic, correlation, orchMessage, statusResponseParameters, creation);
            publishMessage(errorTopic, correlation, errorMessage, errorResponseParameters, creation);
            return;
        }

        orchMessage.setFlowId(flowId);
        errorMessage.setFlowId(flowId);

        if (Objects.isNull(businessKey)) {
            errorResponseParameters.put(addErrorCount(sequInteger), BUSS_KEY_EMPTY);
            log.error(BUSS_KEY_EMPTY);
            statusResponseParameters.put(STATUS, NOT_OK);
            publishMessage(statusTopic, correlation, orchMessage, statusResponseParameters, creation);
            publishMessage(errorTopic, correlation, errorMessage, errorResponseParameters, creation);
            return;
        }

        errorMessage.setBusinessKey(businessKey);

        application = applicationRepository.findById(convertToString(businessKey));

        if (application.isPresent()) {
            // fara verificare de loan null, de clienti / companii sau de data de nastere
            var errors = mappingService.checkEva(application.get(), convertToString(flowId));
            if (!errors.isEmpty()) {
                for (var requestErrors : errors) {
                    for (var error : requestErrors.getErrors()) {
                        String message = "EVA PROXY External API error for Business Key " + businessKey + " and flow ID " + flowId + " - Code: " + error.getCode() + ", message: " + error.getErrorMessag/* ...taiat */;
                        log.error(message);
                        errorResponseParameters.put(addErrorCount(sequInteger), error.getErrorMessage());
                    }
                }
                statusResponseParameters.put(STATUS, NOT_OK);
            } else
                statusResponseParameters.put(STATUS, OK);
        } else {
            log.error("Application for the Business key {} not found", businessKey);
            statusResponseParameters.put(STATUS, NOT_OK);
            errorResponseParameters.put(addErrorCount(sequInteger), APP_NOT_FOUND);
        }

        log.debug("Publishing the message for the business key {} and flow ID {}", businessKey, flowId);

        publishMessage(statusTopic, correlation, orchMessage, statusResponseParameters, creation);

        if (statusResponseParameters.containsValue(NOT_OK)) {
            publishMessage(errorTopic, correlation, errorMessage, errorResponseParameters, creation);
        }

        log.debug("Process completed for the business key {} ", businessKey);
    }

    private String addErrorCount(AtomicInteger sequInteger) { return ERROR_MESSAGE + sequInteger.getAndIncrement(); }

    private void publishMessage(String topicName, String correlation, Signal response, Map<CharSequence, CharSequence> responseParameters, LocalDateTime creation) {
        response.setCommand(COMMAND);
        response.setProperties(responseParameters);

        OrchestrationMessage messageToSend = new OrchestrationMessage();
        messageToSend.setData(response);
        addMetaData(messageToSend, COMMAND, version, creation);

        log.debug("Publishing in topic {} the message {}", topicName, messageToSend);
        producerServices.get(topicName).produce(messageToSend, Collections.singletonMap(CORRELATION_HEADER, correlation), addKey(response.getFlowId()));
    }
}
