// REFERINTA - cod existent (cloud, dnbproxy-cloud-project, branch 133 on refactor), transcris din poze (04.12).
// Nu se compileaza. Doua fisiere: controller/ProxyListener si service/DnbNullOrEmptyCheckService.

// ===================== controller/ProxyListener =====================
@RequiredArgsConstructor
@Slf4j
@Component
public class ProxyListener {

    private final KafkaPublisher kafkaPublisher;
    private final DnbNullOrEmptyCheckService dnbNullOrEmptyCheckService;
    private final GeneralNullOrEmptyCheckService generalNullOrEmptyCheckService;
    private final ApplicationService applicationService;

    @Value("${kafka.producers[0].topic}")
    private String statusTopic;

    @Value("${kafka.producers[1].topic}")
    private String errorTopic;

    @Value("${app.version:unknown}")
    private String version;

    @Value("${proxy-name}")
    private String proxyName;

    @KafkaListener(topics = "${kafka.consumers[0].topic}", containerFactory = "#{kafkaListenerContainerFactory['${kafka.consumers[0].topic}']}")
    public void consume(@Payload @NonNull OrchestrationMessage orchestrationMessage, @Header(CORRELATION_HEADER) String correlation) {
        log.info("Received signal from Granting Api {}", orchestrationMessage);

        ProcessingContext processingContext = new ProcessingContext();

        try {
            generalNullOrEmptyCheckService.correlationEmptyCheck(processingContext, correlation, proxyName, orchestrationMessage);
            generalNullOrEmptyCheckService.applicationEmptyCheck(processingContext);
            dnbNullOrEmptyCheckService.businessKeyFlowIdEmptyCheck(processingContext, proxyName);
            applicationService.saveApplicationRequest(processingContext.getApplication(), orchestrationMessage, processingContext.getApplicationJson(), processingContext);
            dnbNullOrEmptyCheckService.loanCheckProcess(processingContext);

            Map<String, Signal> errorSignalMap = processingContext.getErrorSignalMap();
            Signal statusMessage = processingContext.getStatusMessage();
            List<Error> errors = processingContext.getErrorHandler().getErrors();

            LocalDateTime newLocalDateTime = LocalDateTimeUtils.convertToNewLocalDateTime(orchestrationMessage);
            if (CollectionUtils.isEmpty(errors) && CollectionUtils.isEmpty(errorSignalMap)) {
                applicationService.updateApplicationStatus(processingContext.getBusinessKey(), OK);
                kafkaPublisher.publishToKafka(statusTopic, correlation, statusMessage, newLocalDateTime, version);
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
        } catch (RuntimeException e) {
            throw new ProcessingFailedException(processingContext, e.getMessage(), e);
        }
    }
}

// ===================== service/DnbNullOrEmptyCheckService =====================
@Component
@Slf4j
@RequiredArgsConstructor
@Getter
@Setter
public class DnbNullOrEmptyCheckService {

    private final MappingService mappingService;
    private final CollectError collectError;
    private final GeneralNullOrEmptyCheckService generalNullOrEmptyCheckService;

    private Gson gson = GsonInstance.createGson();

    public void businessKeyFlowIdEmptyCheck(ProcessingContext processingContext, String proxyName) {
        generalNullOrEmptyCheckService.businessKeyFlowIdEmptyCheck(processingContext, proxyName);
        verifyCommand(processingContext);
    }

    private void verifyCommand(ProcessingContext processingContext) {

        String command = String.valueOf(processingContext.getSignal().getCommand());
        command = StringUtils.isEmpty(command) ? StringUtils.EMPTY : command.toLowerCase();

        if (DNB.equals(command) || EVENTINDICATOR.equals(command) || DNB_EVENTINDICATOR.equals(command) || EVENTINDICATOR_DNB.equals(command)) {
            log.info("{} is a Valid command from CAMUNDA", command);
        } else {
            String message = "'" + command + "'" + " is Not a valid command from CAMUNDA, valid commands are: dnb, eventindicator, dnb_eventindicator, eventindicator_dnb";
            log.error(message);
            collectError.addError(processingContext, String.valueOf(HttpStatus.BAD_REQUEST.value()), message);
            processingContext.getErrorMap().put(ERROR_MESSAGE + processingContext.getIndex().getAndIncrement(), message);
            collectError.addErrorSignal(processingContext, processingContext.getErrorMessage());
        }
    }

    public void loanCheckProcess(ProcessingContext processingContext) {

        Loan loan = processingContext.getApplication().getLoan();
        String command = String.valueOf(processingContext.getSignal().getCommand());   // BUG: fara toLowerCase aici, switch-ul e case sensitive
        Optional.ofNullable(loan)
                .ifPresentOrElse(loanPresent -> {
                            //If both customers and companies lists are empty, we can't process
                            // BUG: legacy verifica doar companiile
                            if (CollectionUtils.isEmpty(loanPresent.getCustomers()) && CollectionUtils.isEmpty(loanPresent.getCompanies())) {
                                //When the customers list AND the companies list is empty, the proxy will just skip by returning an OK in order to not block the scoring process
                                log.warn("There are no customers or companies in the application {}", processingContext.getBusinessKey());
                            } else {
                                mappingService.processCommand(processingContext, loanPresent, processingContext.getFlowId(), command, processingContext.getBusinessKey(),
                                        processingContext.getProducer(), processingContext.getIndex(), processingContext.getErrorMessage());
                            }
                        },
                        () -> generalNullOrEmptyCheckService.loanNotPresent(processingContext));
    }
}
