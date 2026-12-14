// REFERINTA - cloud sedproxy (branch arval-process-context), transcris din pozele din 14.12 (liniile 37-120, complet).
// Varianta veche (20.11): SedProxyListener-2026-11-20.java. Nu se compileaza. Importurile nu erau vizibile.
package com.bnpp.pf.transformation.sedproxy.controller;

@RequiredArgsConstructor
@Component
@Slf4j
public class SedProxyListener {

    private final KafkaPublisher kafkaPublisher;
    private final SedNullOrEmptyCheckService ckiNullOrEmptyCheckService;   // acelasi tip ca sedNullOrEmptyCheckService
    private final GeneralNullOrEmptyCheckService generalNullOrEmptyCheckService;
    private final SedNullOrEmptyCheckService sedNullOrEmptyCheckService;
    private final ApplicationService applicationService;

    @Value("${kafka.producers[0].topic}")
    private String statusTopic;

    @Value("${kafka.producers[2].topic}")
    private String arvalStatusTopic;

    @Value("${kafka.producers[1].topic}")
    private String errorTopic;

    @Value("${app.version:unknown}")
    private String version;

    @Value("${proxy-name}")
    private String proxyName;

    @KafkaListener(topics = "${kafka.consumers[0].topic}", containerFactory = "#{kafkaListenerContainerFactory['${kafka.consumers[0].topic}']}")
    public void consume(@Payload OrchestrationMessage orchestrationMessage, @Header(CORRELATION_HEADER) String correlation) {
        log.debug("Received orchestration message {} ", orchestrationMessage);
        ProcessingContext processingContext = new ProcessingContext();

        try{
            generalNullOrEmptyCheckService.correlationEmptyCheck(processingContext, correlation, proxyName, orchestrationMessage);
            generalNullOrEmptyCheckService.applicationEmptyCheck(processingContext);
            sedNullOrEmptyCheckService.businessKeyFlowIdEmptyCheck(orchestrationMessage, processingContext, proxyName);
            ckiNullOrEmptyCheckService.loanCheckProcessor(processingContext);

            Signal statusMessage = processingContext.getStatusMessage();
            Map<String, Signal> errorSignalMap = processingContext.getErrorSignalMap();
            List<Error> errors = processingContext.getErrorHandler().getErrors();

            LocalDateTime newLocalDateTime = LocalDateTimeUtils.convertToNewLocalDateTime(orchestrationMessage);
            if (CollectionUtils.isEmpty(errors) && CollectionUtils.isEmpty(errorSignalMap)) {
                applicationService.updateApplicationStatus(processingContext.getBusinessKey(), OK);
                kafkaPublisher.publishToKafka(statusTopic, correlation, statusMessage, newLocalDateTime, version);
                if (processingContext.getFlowId().startsWith(ARVAL_NL_FLOW_ID_PREFIX)) {
                    ArvalSignal arvalStatusMessage = mapSignalToArvalSignal(statusMessage);
                    //to avoid UnsupportedOperationException
                    Map<CharSequence, CharSequence> propertiesCki = new HashMap<>(arvalStatusMessage.getProperties());
                    propertiesCki.put(SCOPE_KEY, SED_DATA_SCOPE);
                    arvalStatusMessage.setProperties(propertiesCki);
                    kafkaPublisher.arvalPublishToKafka(arvalStatusTopic, correlation, arvalStatusMessage, newLocalDateTime, version);
                }
            } else {
                applicationService.updateApplicationStatus(processingContext.getBusinessKey(), KO);

                //removing elements from a map is dangerous, use an Iterator to avoid ConcurrentModificationException
                Iterator<Map.Entry<String, Signal>> errorSignalIterator = errorSignalMap.entrySet().iterator();
                statusMessage.setProperties(new HashMap<>());
                statusMessage.getProperties().put(STATUS, KO);
                kafkaPublisher.publishToKafka(statusTopic, correlation, statusMessage, newLocalDateTime, version);

                while (errorSignalIterator.hasNext()) {
                    Map.Entry<String, Signal> next = errorSignalIterator.next();
                    kafkaPublisher.publishToKafka(errorTopic, correlation, next.getValue(), LocalDateTime.now(), version);
                    errorSignalIterator.remove();
                }
            }
        } catch (RuntimeException e){
            throw new ProcessingFailedException(processingContext, e.getMessage(), e);
        }
    }

    private ArvalSignal mapSignalToArvalSignal(Signal statusMessage) {
        ArvalSignal arvalNLSignal = new ArvalSignal();
        arvalNLSignal.setProperties(statusMessage.getProperties());
        arvalNLSignal.setBusinessKey(statusMessage.getBusinessKey());
        arvalNLSignal.setFlowId(statusMessage.getFlowId());
        arvalNLSignal.setCommand(statusMessage.getCommand());
        return arvalNLSignal;
    }
}
