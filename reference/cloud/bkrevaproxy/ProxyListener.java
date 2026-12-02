// REFERINTA - cod existent (cloud, bkrevaproxy, branch feature/proxy-refactorization-2.0), transcris din pozele din 02.12.
// Nu se compileaza si poate contine erori de transcriere. Importurile nu erau vizibile.
package com.bnp.pf.transformation.evaproxy.controller;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProxyListener {
    private static final String STATUS = "STATUS";

    private final KafkaPublisher kafkaPublisher;
    private final IntegrityCheckService integrityCheckService;
    private final GeneralNullOrEmptyCheckService generalNullOrEmptyCheckService;
    private final ApplicationService applicationService;
    private final CollectError collectError;

    @Value("${kafka.producers[0].topic}")
    private String statusTopic;

    @Value("${kafka.producers[1].topic}")
    private String errorTopic;

    @Value("${app.version:unknown}")
    private String version;

    @Value("${proxy-name}")
    private String proxyName;

    @KafkaListener(topics = "${kafka.consumers[0].topic}",
            containerFactory = "#{kafkaListenerContainerFactory['${kafka.consumers[0].topic}']}")
    public void consume(@Payload @NonNull OrchestrationMessage orchestrationMessage,
                        @Header(name = CORRELATION_HEADER, required = false) String correlation,
                        @Header(KafkaHeaders.RECEIVED_TOPIC) String receivedTopic,
                        @Header(KafkaHeaders.RECEIVED_PARTITION) int receivedPartition,
                        @Header(KafkaHeaders.OFFSET) long receivedOffset) {
        log.info("CONSUME topic = {}, partition = {}, offset = {}, correlation = {}",
                receivedTopic, receivedPartition, receivedOffset, correlation);
        log.info("Received orchestration message from GrantingAPI {}", orchestrationMessage);

        ProcessingContext processingContext = new ProcessingContext();
        processingContext.getIndex().set(1);

        try {
            if (!passesMessageChecks(processingContext, orchestrationMessage, correlation)) {
                rejectBeforeProcessing(processingContext, correlation, eventTime(orchestrationMessage));
                return;
            }

            integrityCheckService.loanCheckProcess(processingContext, orchestrationMessage);

            LocalDateTime eventTime = eventTime(orchestrationMessage);
            if (hasErrors(processingContext)) {
                updateApplicationStatus(processingContext, KO);
                publishStatus(processingContext, correlation, KO, eventTime);
                publishErrors(processingContext, correlation, eventTime);
            } else {
                updateApplicationStatus(processingContext, OK);
                publishStatus(processingContext, correlation, OK, eventTime);
            }
        } catch (RuntimeException e) {
            throw new ProcessingFailedException(processingContext, e.getMessage(), e);
        }
    }

    private boolean passesMessageChecks(ProcessingContext processingContext, OrchestrationMessage orchestrationMessage,
                                        String correlation) {
        generalNullOrEmptyCheckService.correlationEmptyCheck(processingContext, correlation, proxyName, orchestrationMessage);
        if (!hasErrors(processingContext)) {
            generalNullOrEmptyCheckService.applicationEmptyCheck(processingContext);
        }
        if (!hasErrors(processingContext)) {
            generalNullOrEmptyCheckService.businessKeyFlowIdEmptyCheck(processingContext, proxyName);
        }
        return !hasErrors(processingContext);
    }

    private void rejectBeforeProcessing(ProcessingContext processingContext, String correlation, LocalDateTime eventTime) {
        if (correlation != null) {
            publishStatus(processingContext, correlation, KO, eventTime);
        }
        publishErrors(processingContext, correlation, eventTime);
    }

    private void updateApplicationStatus(ProcessingContext processingContext, String status) {
        try {
            applicationService.updateApplicationStatus(processingContext.getBusinessKey(), status);
        } catch (RuntimeException e) {
            log.error("Could not set status {} for application {}: {}",
                    status, processingContext.getBusinessKey(), e.getMessage(), e);
        }
    }

    private void publishStatus(ProcessingContext processingContext, String correlation, String status,
                               LocalDateTime eventTime) {
        Map<CharSequence, CharSequence> properties = new HashMap<>();
        properties.put(STATUS, status);

        Signal statusMessage = statusSignalOf(processingContext);
        statusMessage.setProperties(properties);
        kafkaPublisher.publishToKafka(statusTopic, correlation, statusMessage, eventTime, version);
    }

    private void publishErrors(ProcessingContext processingContext, String correlation, LocalDateTime eventTime) {
        if (CollectionUtils.isEmpty(processingContext.getErrorSignalMap())) {
            List<Error> errors = errorsOf(processingContext);
            log.info("No error signal built for businessKey {}, building it from errors {}",
                    processingContext.getBusinessKey(), errors);
            errors.forEach(error -> processingContext.getErrorMap().put(
                    ERROR_MESSAGE + processingContext.getIndex().getAndIncrement(), error.getErrorMessage()));
            collectError.addErrorSignal(processingContext, errorSignalOf(processingContext));
        }

        processingContext.getErrorSignalMap().values().forEach(errorSignal ->
                kafkaPublisher.publishToKafka(errorTopic, correlation, errorSignal, eventTime, version));
    }

    private static Signal statusSignalOf(ProcessingContext processingContext) {
        return processingContext.getStatusMessage() != null
                ? processingContext.getStatusMessage()
                : signalWithKeys(processingContext);
    }

    private static Signal errorSignalOf(ProcessingContext processingContext) {
        return processingContext.getErrorMessage() != null
                ? processingContext.getErrorMessage()
                : signalWithKeys(processingContext);
    }

    private static Signal signalWithKeys(ProcessingContext processingContext) {
        Signal signal = new Signal();
        signal.setBusinessKey(processingContext.getBusinessKey());
        signal.setFlowId(processingContext.getFlowId());
        return signal;
    }

    private static boolean hasErrors(ProcessingContext processingContext) {
        return !errorsOf(processingContext).isEmpty() || !CollectionUtils.isEmpty(processingContext.getErrorSignalMap());
    }

    private static List<Error> errorsOf(ProcessingContext processingContext) {
        ErrorHandler errorHandler = processingContext.getErrorHandler();
        return errorHandler == null || errorHandler.getErrors() == null ? List.of() : errorHandler.getErrors();
    }

    private static LocalDateTime eventTime(OrchestrationMessage orchestrationMessage) {
        return orchestrationMessage.getMetadata() != null
                ? LocalDateTimeUtils.convertToNewLocalDateTime(orchestrationMessage)
                : LocalDateTime.now();
    }
}
