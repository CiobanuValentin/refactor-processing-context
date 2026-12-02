// REFERINTA - cod existent (cloud, bkrevaproxy, branch feature/proxy-refactorization-2.0), transcris din pozele din 02.12.
// Nu se compileaza si poate contine erori de transcriere. Importurile nu erau vizibile.
// Vazut pana la linia 178; restul (sfarsitul lui fetchCheckEvaPerson, fetchCheckEvaCompany, errorsOf, errorHandlerOf)
// lipseste.
package com.bnp.pf.transformation.evaproxy.service;

@Slf4j
@Service
@RequiredArgsConstructor
public class MappingService {
    private final CheckEvaCompanyRepository checkEvaCompanyRepository;
    private final CheckEvaRepository checkEvaRepository;
    private final CachingService cachingService;
    private final ModelMapper modelMapper;
    private final BuildDTOsUtility buildDTOsUtility;
    private final EvaSoapClient evaSoapClient;
    private final Gson gson;

    public void checkEva(ProcessingContext processingContext, Loan loan) {
        List<Customer> customers = loan.getCustomers();
        if (CollectionUtils.isEmpty(customers)) {
            log.info("No Customers found for businessKey {}", processingContext.getBusinessKey());
        } else {
            for (Customer customer : customers) {
                if (COMPANY_PERSON.getApplicant().equals(customer.getApplicantType())) {
                    log.info("Party Type is U0x, So not processing for CKI with Applicant Type {} business Key {}",
                            customer.getApplicantType(), processingContext.getBusinessKey());
                } else if (Objects.isNull(customer.getBirthDate())) {
                    log.info("Birth date is missing. Not calling EVA for customer with businessKey {}", processingContext.getBusinessKey());
                } else {
                    processEvaRequestAndResponse(processingContext, customer);
                }
            }
        }

        List<Organisation> companies = loan.getCompanies();
        if (CollectionUtils.isEmpty(companies)) {
            log.info("No Companies found for businessKey {}", processingContext.getBusinessKey());
        } else {
            for (Organisation company : companies) {
                processEvaCompanyRequestAndResponse(processingContext, company);
            }
        }
    }

    private void processEvaRequestAndResponse(ProcessingContext processingContext, Customer customer) {
        log.info("Entering into processEvaRequestAndResponse step for businessKey {}", processingContext.getBusinessKey());
        EvaRequest evaRequest = buildDTOsUtility.createEvaRequest(customer);
        String evaRequestJson = gson.toJson(evaRequest);

        Optional<GeneralProxyObsCacheDto> cached = findInCache(evaRequestJson, processingContext.getProducer());
        if (cached.isPresent()) {
            log.info("Information found in cache for customer with businessKey {}, extracting response from cache",
                    processingContext.getBusinessKey());
            saveCheckEva(processingContext, evaRequest, cached.get().getResponseText(), List.of(), cached.get().getCreatedDate());

            return;
        }

        log.info("Performing the SOAP external call for evaRequest with the request: {}", evaRequestJson.replaceAll("\\R", " "));

        EvaResponse response = evaSoapClient.evaRequest(processingContext, evaRequest);
        String responseJson = gson.toJson(response);

        log.info("Response received from external service after performing the evaRequest is: {}", responseJson.replaceAll("\\R", " "));

        List<Error> errors = errorsOf(response);
        if (errors.isEmpty()) {
            saveInCache(evaRequestJson, responseJson, processingContext.getProducer());
        }

        saveCheckEva(processingContext, evaRequest, responseJson, errors, LocalDateTimeUtils.parseLocalDateNow());
    }

    private void processEvaCompanyRequestAndResponse(ProcessingContext processingContext, Organisation company) {
        log.info("Entering into processEvaCompanyRequestAndResponse step for businessKey {}", processingContext.getBusinessKey());
        EvaCompanyRequest evaCompanyRequest = buildDTOsUtility.createEvaCompanyRequest(company);
        String evaCompanyRequestJson = gson.toJson(evaCompanyRequest);

        Optional<GeneralProxyObsCacheDto> cached = findInCache(evaCompanyRequestJson, processingContext.getProducer());

        if (cached.isPresent()) {
            log.info("Information found in cache for company with businessKey {}, extracting response from cache",
                    processingContext.getBusinessKey());

            saveCheckEvaCompany(processingContext, evaCompanyRequest, cached.get().getResponseText(),
                    List.of(), cached.get().getCreatedDate());

            return;
        }

        log.info("Performing the SOAP external call for evaCompanyRequest with the request: {}", evaCompanyRequestJson.replaceAll("\\R", " "));

        EvaResponse response = evaSoapClient.evaCompanyRequest(processingContext, evaCompanyRequest);
        String responseJson = gson.toJson(response);

        log.info("Response received from external service after performing the evaCompanyRequest is: {}", responseJson.replaceAll("\\R", " "));

        List<Error> errors = errorsOf(response);
        if (errors.isEmpty()) {
            saveInCache(evaCompanyRequestJson, responseJson, processingContext.getProducer());
        }

        saveCheckEvaCompany(processingContext, evaCompanyRequest, responseJson, errors, LocalDateTimeUtils.parseLocalDateNow());
    }

    private Optional<GeneralProxyObsCacheDto> findInCache(String requestJson, String producer) {
        Optional<GeneralProxyObsCacheDto> hit = cachingService.searchInCache(requestJson.hashCode())
                .filter(cached -> requestJson.equals(cached.getRequestText()));

        hit.ifPresent(cached ->
                cachingService.updateModifiedDateAndModifiedBy(producer, cached.getRequestHash()));

        return hit;
    }

    private void saveInCache(String requestJson, String responseJson, String producer) {
        cachingService.saveProxyCache(producer, requestJson.hashCode(), requestJson, responseJson);
    }

    private void saveCheckEva(ProcessingContext processingContext, EvaRequest evaRequest,
                              String evaResponse, List<Error> errors, LocalDate localDate) {
        GeneralProxyObsDto checkEvaDto = buildDTOsUtility.createCheckEvaDto(processingContext.getBusinessKey(),
                processingContext.getFlowId(), evaRequest, evaResponse, errorHandlerOf(errors), localDate, gson);

        CheckEvaEntity checkEvaEntity = modelMapper.map(checkEvaDto, CheckEvaEntity.class);
        checkEvaRepository.save(checkEvaEntity);

        log.info("Saving CheckEvaEntity {} into CHECK_EVA_ENTITY table for businessKey {} and flowId {}",
                checkEvaEntity, processingContext.getBusinessKey(), processingContext.getFlowId());
    }

    private void saveCheckEvaCompany(ProcessingContext processingContext, EvaCompanyRequest evaCompanyRequest,
                                     String evaCompanyResponse, List<Error> errors, LocalDate localDate) {
        GeneralProxyObsDto checkEvaCompanyDto = buildDTOsUtility.createCheckEvaCompanyDto(processingContext.getBusinessKey(),
                processingContext.getFlowId(), evaCompanyRequest, evaCompanyResponse, errorHandlerOf(errors), localDate, gson);

        CheckEvaCompanyEntity checkEvaCompanyEntity = modelMapper.map(checkEvaCompanyDto, CheckEvaCompanyEntity.class);
        checkEvaCompanyRepository.save(checkEvaCompanyEntity);

        log.info("Saving CheckEvaCompanyEntity {} into CHECK_EVA_COMPANY_ENTITY table for businessKey {} and flowId {}",
                checkEvaCompanyEntity, processingContext.getBusinessKey(), processingContext.getFlowId());
    }

    public GeneralProxyObsDto fetchCheckEvaPerson(String businessKey, String flowId) {
        return checkEvaRepository.findTopByBusinessKeyAndFlowIdOrderByCreatedDateDesc(businessKey, flowId).map(checkEvaEntity -> {
            log.info("Fetching Check EVA Person with businessKey {} and flowId {}", businessKey, flowId);
            return modelMapper.map(checkEvaEntity, GeneralProxyObsDto.class);
        /* ...restul nu era in poza */
    }

    /* ...fetchCheckEvaCompany, errorsOf(EvaResponse), errorHandlerOf(List<Error>): nu erau in poze */
}
