// REFERINTA - cod existent (cloud, bkrckiproxy, branch arval), transcris din pozele din 07.12.
// Nu se compileaza si poate contine erori de transcriere. Importurile nu erau vizibile; liniile taiate: /* ...taiat */.
package com.bnpp.pf.transformation.ckiproxy.controller;

@Component
@Slf4j
@RequiredArgsConstructor
public class ProxyConsumer {

    private final MappingService mappingService;
    private final KafkaPublisher kafkaPublisher;
    private final CkiNullOrEmptyCheckService ckiNullOrEmptyCheckService;
    private final GeneralNullOrEmptyCheckService generalNullOrEmptyCheckService;
    private final ApplicationService applicationService;

    @Value("${kafka.producers[0].topic}")
    private String grantingStatusTopic;

    @Value("${kafka.producers[2].topic}")
    private String arvalStatusTopic;

    @Value("${kafka.producers[1].topic}")
    private String errorTopic;

    @Value("${app.version:unknown}")
    private String version;

    @Value("${proxy-name}")
    private String proxyName;

    private static final String SCOPE_KEY = "scope";
    private static final String BKR_CKI_DATA_SCOPE = "bkr_cki_data";
    private static final String APPLICATION_DATA_SCOPE = "application_data";

    @KafkaListener(topics = "${kafka.consumers[0].topic}", containerFactory = "#{kafkaListenerContainerFactory['${kafka.consumers[0].topic}']}")
    public void consumeGranting(@Payload OrchestrationMessage orchestrationMessage, @Header(CORRELATION_HEADER) String correlation) {
        log.debug("Received orchestration message {} ", orchestrationMessage);

        ProcessingContext processingContext = new ProcessingContext();
        try {
            generalNullOrEmptyCheckService.correlationEmptyCheck(processingContext, correlation, proxyName, orchestrationMessage);
            generalNullOrEmptyCheckService.applicationEmptyCheck(processingContext);
            ckiNullOrEmptyCheckService.businessKeyFlowIdEmptyCheck(processingContext, orchestrationMessage, proxyName);
            Loan loan = ckiNullOrEmptyCheckService.loanCheck(processingContext);

            mappingService.checkCki(processingContext, processingContext.getApplication(), processingContext.getFlowId(),
                    processingContext.getProducer(), processingContext.getBusinessKey(),
                    processingContext.getIndex(), processingContext.getErrorMessage(), loan);

            Signal statusMessage = processingContext.getStatusMessage();
            Map<String, Signal> errorSignalMap = processingContext.getErrorSignalMap();
            List<Error> errors = processingContext.getErrorHandler().getErrors();

            LocalDateTime newLocalDateTime = LocalDateTimeUtils.convertToNewLocalDateTime(orchestrationMessage);
            if (CollectionUtils.isEmpty(errors) && CollectionUtils.isEmpty(errorSignalMap)) {
                applicationService.updateApplicationStatus(processingContext.getBusinessKey(), OK);
                kafkaPublisher.publishToKafka(grantingStatusTopic, correlation, statusMessage, newLocalDateTime, version);
                if (processingContext.getFlowId().startsWith(ARVAL_NL_FLOW_ID_PREFIX)) {
                    ArvalSignal arvalStatusMessage = mapSignalToArvalSignal(statusMessage);
                    Map<CharSequence, CharSequence> propertiesCki = arvalStatusMessage.getProperties();
                    propertiesCki.put(SCOPE_KEY, BKR_CKI_DATA_SCOPE);
                    arvalStatusMessage.setProperties(propertiesCki);
                    kafkaPublisher.arvalPublishToKafka(arvalStatusTopic, correlation, arvalStatusMessage, newLocalDateTime, version);
                }
            } else {
                applicationService.updateApplicationStatus(processingContext.getBusinessKey(), KO);

                //removing elements from a map is dangerous, use an Iterator to avoid ConcurrentModificationException
                Iterator<Map.Entry<String, Signal>> errorSignalIterator = errorSignalMap.entrySet().iterator();
                statusMessage.setProperties(new HashMap<>());
                statusMessage.getProperties().put(STATUS, KO);
                kafkaPublisher.publishToKafka(grantingStatusTopic, correlation, statusMessage, newLocalDateTime, version);
                while (errorSignalIterator.hasNext()) {
                    Map.Entry<String, Signal> next = errorSignalIterator.next();
                    kafkaPublisher.publishToKafka(errorTopic, correlation, next.getValue(), LocalDateTime.now(), version);
                    errorSignalIterator.remove();
                }
            }
        } catch (RuntimeException e) {
            throw new ProcessingFailedException(processingContext, e.getMessage(), e);
        }
    }

    private ArvalSignal mapSignalToArvalSignal(Signal statusMessage) {
        ArvalSignal arvalSignal = new ArvalSignal();
        arvalSignal.setProperties(statusMessage.getProperties());
        arvalSignal.setBusinessKey(statusMessage.getBusinessKey());
        arvalSignal.setFlowId(statusMessage.getFlowId());
        arvalSignal.setCommand(statusMessage.getCommand());
        return arvalSignal;
    }

    @KafkaListener(topics = "${kafka.consumers[1].topic}", containerFactory = "#{kafkaListenerContainerFactory['${kafka.consumers[1].topic}']}")
    public void consumeArval(@Payload ArvalOrchestrationMessage arvalOrchestrationMessage, @Header(CORRELATION_HEADER) String correlation) {
        log.debug("Received arval message {} ", arvalOrchestrationMessage);

        ArvalProcessingContext arvalProcessingContext = new ArvalProcessingContext();
        try {
            generalNullOrEmptyCheckService.arvalCorrelationEmptyCheck(arvalProcessingContext, correlation, proxyName, arvalOrchestrationMessage);
            generalNullOrEmptyCheckService.arvalApplicationEmptyCheck(arvalProcessingContext);
            if (!generalNullOrEmptyCheckService.arvalBusinessKeyFlowIdEmptyCheck(arvalProcessingContext, proxyName)) {
                ckiNullOrEmptyCheckService.arvalSaveApplication(arvalOrchestrationMessage, arvalProcessingContext);
            }

            ArvalSignal arvalStatusMessage = arvalProcessingContext.getArvalStatusMessage();
            Map<String, ArvalSignal> arvalErrorSignalMap = arvalProcessingContext.getArvalErrorSignalMap();
            List<Error> errors = arvalProcessingContext.getErrorHandler().getErrors();

            LocalDateTime newLocalDateTime = LocalDateTimeUtils.arvalConvertToNewLocalDateTime(arvalOrchestrationMessage);
            if (CollectionUtils.isEmpty(errors) && CollectionUtils.isEmpty(arvalErrorSignalMap)) {
                applicationService.updateApplicationStatus(arvalProcessingContext.getBusinessKey(), OK);
                Map<CharSequence, CharSequence> propertiesApp = new HashMap<>(arvalStatusMessage.getProperties());
                propertiesApp.put(SCOPE_KEY, APPLICATION_DATA_SCOPE);
                arvalStatusMessage.setProperties(propertiesApp);
                kafkaPublisher.arvalPublishToKafka(arvalStatusTopic, correlation, arvalStatusMessage, newLocalDateTime, version);
            } else {
                applicationService.updateApplicationStatus(arvalProcessingContext.getBusinessKey(), KO);

                //removing elements from a map is dangerous, use an Iterator to avoid ConcurrentModificationException
                Iterator<Map.Entry<String, ArvalSignal>> errorSignalIterator = arvalErrorSignalMap.entrySet().iterator();
                arvalStatusMessage.setProperties(new HashMap<>());
                arvalStatusMessage.getProperties().put(STATUS, KO);
                kafkaPublisher.arvalPublishToKafka(arvalStatusTopic, correlation, arvalStatusMessage, newLocalDateTime, version);

                while (errorSignalIterator.hasNext()) {
                    Map.Entry<String, ArvalSignal> next = errorSignalIterator.next();
                    kafkaPublisher.arvalPublishToKafka(errorTopic, correlation, next.getValue(), LocalDateTime.now(), version);
                    errorSignalIterator.remove();
                }
            }
        } catch (RuntimeException e) {
            throw new ArvalProcessingFailedException(arvalProcessingContext, e.getMessage(), e);
        }
    }
}
