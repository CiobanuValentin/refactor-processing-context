// REFERINTA - cod existent (cloud, dnbproxy-cloud-project, branch 133 on refactor), transcris din poze (04.12).
// Nu se compileaza. Comentariile "BUG" sunt adaugate aici, la comparatia cu legacy (reference/legacy/dnbproxy).
package com.bnpp.pf.transformation.dnbproxy.service;

@RequiredArgsConstructor
@Slf4j
@Service
public class MappingService {

    private final WrapperControllerV2Api wrapperControllerV2Api;
    private final ModelMapper modelMapper;
    private final CachingService cachingService;
    private final CompanyCheckRepository companyCheckRepo;
    private final CompanyEventRepository companyEventRepo;
    private final CollectError collectError;

    private final Gson gson = GsonInstance.createGson();
    private final AtomicReference<GeneralProxyObsDto> generalProxyObsDtoAtomicReference = new AtomicReference<>(new GeneralProxyObsDto());

    // BUG: bucla e pe companie si switch-ul inauntru; legacy rula intai pasul intreg (toate companiile), apoi celalalt.
    public void processCommand(ProcessingContext processingContext, Loan loan, String flowId, String command,
                               String businessKey, String producer, AtomicInteger index, Signal errorMessage) {

        List<Organisation> companies = loan.getCompanies();   // BUG: null cand exista doar clienti -> NPE

        for (Organisation company : companies) {
            switch (command) {
                case DNB, EVENTINDICATOR ->
                        dnbOrEvent(processingContext, flowId, businessKey, company, producer, index, command, errorMessage);

                case DNB_EVENTINDICATOR -> {
                    // BUG fata de legacy: legacy ignora erorile DNB la dnb_eventindicator (intorcea doar cele de event)
                    dnbOrEvent(processingContext, flowId, businessKey, company, producer, index, DNB, errorMessage);
                    dnbOrEvent(processingContext, flowId, businessKey, company, producer, index, EVENTINDICATOR, errorMessage);
                }

                case EVENTINDICATOR_DNB -> {
                    dnbOrEvent(processingContext, flowId, businessKey, company, producer, index, EVENTINDICATOR, errorMessage);
                    // BUG: verifica toate erorile din context (si ale companiilor anterioare), per companie
                    if (processingContext.getErrorHandler().getErrors().isEmpty()) {
                        dnbOrEvent(processingContext, flowId, businessKey, company, producer, index, DNB, errorMessage);
                    }
                }

                default -> {
                    //for fixing sonar
                }
            }
        }
    }

    public void dnbOrEvent(ProcessingContext processingContext, String flowId, String businessKey, Organisation organisation,
                           String producer, AtomicInteger index, String command, Signal errorMessage) {

        log.info("Entering into {} for businessKey {} ", command, businessKey);

        RequestCompany requestCompany;
        if (command.equals(DNB)) {
            requestCompany = modelMapper.map(organisation, RequestCompany.class);
        } else {
            requestCompany = createRequest(organisation);
        }

        //search in cache first
        // BUG: cheia e hashCode()-ul obiectului (nu al JSON-ului) si nu se compara requestText-ul
        cachingService.searchInCache(requestCompany.hashCode()).ifPresentOrElse(generalProxyCacheDtoPresent -> {
                    log.info("cache found, extracting the response from the cache");
                    cachingService.updateModifiedDateAndModifiedBy(producer, generalProxyCacheDtoPresent.getRequestHash());
                    saveCompany(processingContext, businessKey, flowId, requestCompany, null, generalProxyCacheDtoPresent, command);
                },
                () -> {
                    String responseRootJson = callExternalRestService(processingContext, organisation, index, requestCompany, command, businessKey, flowId, errorMessage);
                    ResponseRoot responseRoot = gson.fromJson(responseRootJson, ResponseRoot.class);
                    // BUG: pune in cache si raspunsurile fara ccdp / eventTrigger si pe cele cu erori in dunsresponse
                    if (Objects.isNull(responseRoot.getErrors())) {
                        cachingService.saveProxyCache(producer, requestCompany.hashCode(), gson.toJson(requestCompany), responseRootJson);
                    } else {
                        log.info("we have errors in response from the external service, so we will not save in the cache");
                    }
                    saveCompany(processingContext, businessKey, flowId, requestCompany, responseRootJson, null, command);
                });
    }

    private String callExternalRestService(ProcessingContext processingContext, Organisation organisation, AtomicInteger index,
                                           RequestCompany requestCompany, String command, String businessKey, String flowId, Signal errorMessage) {

        String responseRootJson = StringUtils.EMPTY;
        String companyCheckOrEvent = command.equals(DNB) ? " company check" : " company event";

        try {
            log.info("Calling {} with the company cocNumber {} ", command, requestCompany.getCompany().getCocNumber());
            String requestCompanyJson = gson.toJson(requestCompany);
            log.info("calling external service with the request: {}", requestCompanyJson.replaceAll("\\R", " "));

            ResponseRoot responseRoot = wrapperControllerV2Api.executeRequestDnBUsingPOST(requestCompany);
            registerBusinessErrors(processingContext, responseRoot, index, errorMessage);   // BUG: legacy nu trata erorile de pe root ca erori
            responseRootJson = gson.toJson(responseRoot);
            log.info("response received for {} with the company cocNumber {} ", command, requestCompany.getCompany().getCocNumber());
            log.info("response received from external service is: {}", responseRootJson.replaceAll("\\R", " "));

            if (command.equals(DNB)) {
                populateCompanyCheckWithErrors(processingContext, responseRoot, organisation, index, errorMessage, command, companyCheckOrEvent);
            } else {
                populateCompanyEventWithErrors(processingContext, responseRoot, organisation, index, errorMessage, command, companyCheckOrEvent);
            }
        } catch (Exception exception) {
            log.error("error when executing external rest call executeRequestDnBUsingPOST(requestCompany) for {}{} failed for {}, error message is: {}",
                    command, companyCheckOrEvent, organisation.getStatutoryName(), exception.getMessage());

            collectError.addError(processingContext, exception);
            processingContext.getErrorMap().put(ERROR_MESSAGE + index.getAndIncrement(), "error when executing external rest call executeRequestDnBUsingPOST(requestCompany) " +
                    exception.getMessage() + FOR_COMMAND + command + AND_FOR + companyCheckOrEvent);
            collectError.addErrorSignal(processingContext, errorMessage);
            saveCompany(processingContext, businessKey, flowId, requestCompany, responseRootJson, null, command);
            // BUG: legacy continua cu urmatoarea companie; aici exceptia opreste tot mesajul
            throw new RestClientException("error when executing external rest call executeRequestDnBUsingPOST(requestCompany) " +
                    exception.getMessage() + FOR_COMMAND + command + AND_FOR + companyCheckOrEvent);
        }

        return responseRootJson;
    }

    private void registerBusinessErrors(ProcessingContext processingContext, ResponseRoot responseRoot, AtomicInteger index, Signal errorMessage) {
        ErrorsType errorsType = responseRoot.getErrors();
        if (errorsType == null || errorsType.getError() == null || errorsType.getError().isEmpty()) {
            return;
        }
        errorsType.getError().forEach(error -> {
            log.warn("DNB Business Error code = {} message = {}", error.getCode(), error.getMessage());
            collectError.addError(processingContext, error.getCode(), error.getMessage());
            processingContext.getErrorMap().put(ERROR_MESSAGE + index.getAndIncrement(), "DNB Returned error " + error.getCode() + ":" + error.getMessage());
        });
        collectError.addErrorSignal(processingContext, errorMessage);
    }

    // BUG: conditia cere si eventTriggerResponse != null si errors != null; legacy: eventTrigger -> raspuns, altfel errors -> erori
    private void populateCompanyEventWithErrors(ProcessingContext processingContext, ResponseRoot responseRoot, Organisation organisation,
                                                AtomicInteger index, Signal errorMessage, String command, String companyCheckOrEvent) {

        if (Objects.nonNull(responseRoot.getCompanyResponse()) &&
                Objects.nonNull(responseRoot.getCompanyResponse().getDunsresponse()) &&
                Objects.nonNull(responseRoot.getCompanyResponse().getDunsresponse().getEventTriggerResponse()) &&
                Objects.nonNull(responseRoot.getCompanyResponse().getDunsresponse().getErrors())) {

            for (ErrorType error : responseRoot.getCompanyResponse().getDunsresponse().getErrors().getError()) {
                log.error("DNB External API for Event Indicator for company: {} -> Error code: {}, message: {}",
                        organisation.getStatutoryName(), error.getCode(), error.getMessage());

                collectError.addError(processingContext, error.getCode(), error.getMessage() + FOR_COMMAND + command + AND_FOR + companyCheckOrEvent);
                processingContext.getErrorMap().put(ERROR_MESSAGE + index.getAndIncrement(), error.getMessage() + FOR_COMMAND + command + AND_FOR + companyCheckOrEvent);
                collectError.addErrorSignal(processingContext, errorMessage);
            }
        }
    }

    // BUG: aceeasi conditie gresita, cu ccdpResponse
    private void populateCompanyCheckWithErrors(ProcessingContext processingContext, ResponseRoot responseRoot, Organisation organisation,
                                                AtomicInteger index, Signal errorMessage, String command, String companyCheckOrEvent) {

        if (Objects.nonNull(responseRoot.getCompanyResponse()) &&
                Objects.nonNull(responseRoot.getCompanyResponse().getDunsresponse()) &&
                Objects.nonNull(responseRoot.getCompanyResponse().getDunsresponse().getCcdpResponse()) &&
                Objects.nonNull(responseRoot.getCompanyResponse().getDunsresponse().getErrors())) {

            for (ErrorType error : responseRoot.getCompanyResponse().getDunsresponse().getErrors().getError()) {
                log.error("DNB External API for company check: {} -> Error code: {}, message: {}", organisation.getStatutoryName(),
                        error.getCode(), error.getMessage());

                collectError.addError(processingContext, error.getCode(), error.getMessage() + FOR_COMMAND + command + AND_FOR + companyCheckOrEvent);
                processingContext.getErrorMap().put(ERROR_MESSAGE + index.getAndIncrement(), error.getMessage() + FOR_COMMAND + command + AND_FOR + companyCheckOrEvent);
                collectError.addErrorSignal(processingContext, errorMessage);
            }
        }
    }

    private RequestCompany createRequest(Organisation org) {
        RequestCompany request = new RequestCompany();
        Company company = new Company();
        company.setCountryCode(org.getCountryOfResidence());
        company.setCocNumber(org.getLegalRegistrationNumber());
        request.setCompany(company);
        request.addRegistersItem("DNB_GBKVK");//This need to change based on the Input for Calling either DNB OR Event Indicator.
        return request;
    }

    private void saveCompany(ProcessingContext processingContext, String businessKey, String flowId, RequestCompany requestCompany,
                             String responseRootJson, GeneralProxyObsCacheDto generalProxyObsCacheDto, String command) {

        ErrorHandler errorHandler = collectError.removeDuplicateErrors(processingContext);   // BUG: erorile intregului mesaj, nu ale companiei

        GeneralProxyObsDto generalProxyObsDto = new GeneralProxyObsDto();
        generalProxyObsDto.setRequestCompanyJson(gson.toJson(requestCompany));
        generalProxyObsDto.setBusinessKey(businessKey);
        generalProxyObsDto.setFlowId(flowId);
        generalProxyObsDto.setErrorHandlerJson(gson.toJson(errorHandler));
        if (Objects.isNull(generalProxyObsCacheDto)) {
            generalProxyObsDto.setResponseRootJson(responseRootJson);   // BUG: legacy salva raspunsul doar daca avea ccdp / eventTrigger
        } else {
            generalProxyObsDto.setResponseRootJson(generalProxyObsCacheDto.getResponseText());
        }

        if (command.equals(DNB)) {
            CompanyCheckEntity companyCheckEntity = modelMapper.map(generalProxyObsDto, CompanyCheckEntity.class);
            companyCheckRepo.save(companyCheckEntity);
            log.info("Saving CompanyCheckEntity in table company_check: {}", companyCheckEntity);
        } else {
            CompanyEventEntity companyEventEntity = modelMapper.map(generalProxyObsDto, CompanyEventEntity.class);
            companyEventRepo.save(companyEventEntity);
            log.info("Saving CompanyEventEntity in table company_event: {}", companyEventEntity);
        }
    }

    //method used in RAT proxy
    // BUG: AtomicReference camp al serviciului (singleton): intoarce rezultatul cererii anterioare daca nu gaseste nimic
    public GeneralProxyObsDto fetchCompanyCheck(String businessKey, String flowId) {
        companyCheckRepo.findTopByBusinessKeyAndFlowIdOrderByCreationDesc(businessKey, flowId)
                .ifPresentOrElse(companyCheckEntity -> {
                            log.info("CompanyCheckEntity is: {} when calling findTopByBusinessKeyAndFlowIdOrderByCreationDesc()", companyCheckEntity);
                            generalProxyObsDtoAtomicReference.set(modelMapper.map(companyCheckEntity, GeneralProxyObsDto.class));
                        },
                        () -> log.info("CompanyCheckEntity not present when calling findTopByBusinessKeyAndFlowIdOrderByCreationDesc()"));

        return generalProxyObsDtoAtomicReference.get();
    }

    //method used in RAT proxy
    public GeneralProxyObsDto fetchCompanyEvent(String businessKey, String flowId) {
        companyEventRepo.findTopByBusinessKeyAndFlowIdOrderByCreationDesc(businessKey, flowId)
                .ifPresentOrElse(companyEventEntity -> {
                            log.info("CompanyEventEntity is: {} when calling findTopByBusinessKeyAndFlowIdOrderByCreationDesc()", companyEventEntity);
                            generalProxyObsDtoAtomicReference.set(modelMapper.map(companyEventEntity, GeneralProxyObsDto.class));
                        },
                        () -> log.info("CompanyEventEntity not present when calling findTopByBusinessKeyAndFlowIdOrderByCreationDesc()"));

        return generalProxyObsDtoAtomicReference.get();
    }
}
