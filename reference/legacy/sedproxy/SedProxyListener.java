// REFERINTA - cod existent (legacy, sedproxy master), transcris din pozele din 14.12.
// Nu se compileaza si poate contine erori de transcriere. Liniile taiate in poza: /* ...taiat */. Importurile nu erau vizibile.
package com.bnp.pf.transformation.sedproxy.controller;

@Component
@Slf4j
public class SedProxyListener {

    private static final String CORRELATION_HEADER = "X-Correlation";
    private static final String STATUS = "STATUS";
    private static final String OK = "OK";
    private static final String ERROR_MESSAGE = "Error_message_";
    private static final String PROXY_NAME = "SED";
    private final SedProcessorService sedProcessorService;
    private final ApplicationRepository applicationRepository;
    private final OrchestrationMessageService orchestrationMessageService;
    private final ApplicationBuilder applicationBuilder;
    @Value("${kafka.producers[0].topic}")
    private String statusTopic;
    @Value("${kafka.producers[1].topic}")
    private String errorTopic;

    public SedProxyListener(SedProcessorService sedProcessorService, ApplicationRepository applicationRepository, OrchestrationMessageService orchestrationMessageSer/* ...taiat */) {
        this.sedProcessorService = sedProcessorService;
        this.applicationRepository = applicationRepository;
        this.orchestrationMessageService = orchestrationMessageService;
        this.applicationBuilder = applicationBuilder;
    }

    @KafkaListener(topics = "${kafka.consumers[0].topic}", containerFactory = "#{kafkaListenerContainerFactory['${kafka.consumers[0].topic}']}")
    public void consume(@Payload OrchestrationMessage signal, @Header(CORRELATION_HEADER) String correlation) {
        log.debug("Received orchestration message {} ", signal);
        var orchMessage = signal == null ? null : signal.getData();
        var index = new AtomicInteger(1);
        var errorMessage = new Signal();
        var statusMessage = new Signal();
        var businessKey = orchMessage != null ? orchMessage.getBusinessKey() : null;
        var flowId = orchMessage != null ? orchMessage.getFlowId() : null;
        var creation = signal != null && signal.getMetadata() != null ? LocalDateTime.parse(signal.getMetadata().getEventTimeIso8601(), format) : LocalDateTime.now()/* ...taiat */;

        Map<CharSequence, CharSequence> statusResponseParameters = new HashMap<>();
        Map<CharSequence, CharSequence> errorResponseParameters = new HashMap<>();

        assert flowId != null;
        assert businessKey != null;

        if (orchestrationMessageService.checkDataMessage(PROXY_NAME, correlation, orchMessage, index, errorMessage, businessKey, flowId, creation, statusResponsePara/* ...taiat: restul argumentelor si corpul if-ului (probabil return) */

        statusMessage.setBusinessKey(businessKey);
        errorMessage.setBusinessKey(businessKey);
        statusMessage.setFlowId(flowId);
        errorMessage.setFlowId(flowId);

        //DEFAULT STATUS RESPONSE UNLESS REPLACED BY STATUS OK BELOW
        statusResponseParameters.put(STATUS, NOT_OK);

        Optional<Application> application = getApplicationPresent(index, businessKey, flowId, statusResponseParameters, errorResponseParameters);

        if (application.isPresent()) {
            var found = application.get();

            if (found.getLoan() == null) {
                errorResponseParameters.put(ERROR_MESSAGE + index.getAndIncrement(), "Application Loan is empty");
            } else {
                //If both customers and companies lists are empty, we can't process
                if ((found.getLoan().getCustomers() == null || found.getLoan().getCustomers().isEmpty()) && (found.getLoan().getCompanies() == null || found.getLoan(/* ...taiat */) {
                    errorResponseParameters.put(ERROR_MESSAGE + index.getAndIncrement(), "There are no customers or companies in the application");
                } else {
                    ProcessorResponseEnveloppe processorResponse = sedProcessorService.processor(found, convertToString(flowId));

                    if (processorResponse.getBnpOutputMessage() != null && processorResponse.getError().getErrors().isEmpty()) {
                        statusResponseParameters.put(STATUS, OK);
                    } else {
                        for (var error : processorResponse.getError().getErrors()) {
                            errorResponseParameters.put(ERROR_MESSAGE + index.getAndIncrement(), error.getErrorMessage());
                        }
                    }
                }
            }
        }
        orchestrationMessageService.publishMessage(PROXY_NAME, statusTopic, correlation, orchMessage, statusResponseParameters, creation);

        if (statusResponseParameters.containsValue(NOT_OK)) {
            orchestrationMessageService.publishMessage(PROXY_NAME, errorTopic, correlation, errorMessage, errorResponseParameters, creation);
        }
    }

    private Optional<Application> getApplicationPresent(AtomicInteger sequInteger, CharSequence businessKey, CharSequence flowId, Map<CharSequence, CharSequence> statusResponseParameters, Map<CharSequer/* ...taiat */) {
        Optional<Application> application;

        if (flowId.toString().startsWith(ARVAL_NL_FLOW_ID_PREFIX)) {
            application = Optional.ofNullable(applicationBuilder.buildApplication(convertToString(businessKey), convertToString(flowId)));
            if (application.isPresent()) {
                applicationRepository.save(application.get());
                log.info("Updated Application object in elasticsearch for business key {} and flowId {}", businessKey, flowId);
            }
        } else {
            application = applicationRepository.findById(convertToString(businessKey));
        }

        if (application.isEmpty()) {
            log.error("Application for the Business key {} not found", businessKey);
            statusResponseParameters.put(STATUS, NOT_OK);
            errorResponseParameters.put(addErrorCount(sequInteger), APP_NOT_FOUND);
        }
        return application;
    }

    private String addErrorCount(AtomicInteger sequInteger) { return ERROR_MESSAGE + sequInteger.getAndIncrement(); }
}
