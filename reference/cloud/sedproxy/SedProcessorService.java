// REFERINTA - cloud sedproxy (branch arval-process-context), transcris din pozele din 14.12 (liniile 34-177, complet,
// in afara de sfarsitul conditiei din areParametersProvided). Nu se compileaza. Importurile nu erau vizibile.
package com.bnpp.pf.transformation.sedproxy.service;

@Service
@Slf4j
@RequiredArgsConstructor
public class SedProcessorService {

    private final BnpOutputMessageRepository bnpOutputMessageRepository;
    private final CheckExpertiseRepository checkExpertiseRepository;
    private final CollectError collectError;
    private final ModelMapper modelMapper;
    private final SedMappingService sedMappingService;
    private final RestExternalService restExternalService;

    private final Gson gson = GsonInstance.createGson();

    public void processor(Application application, String flowId, AtomicInteger index, Signal errorMessage, ProcessingContext processingContext) {
        GeneralProxyObsDto generalProxyObsDto = new GeneralProxyObsDto();
        generalProxyObsDto.setBusinessKey(application.getBusinessKey());
        generalProxyObsDto.setFlowId(flowId);
        BnpOutputMessageDto bnpOutputMessageDto;

        if (areParametersProvided(application)) {
            final ExpertiseData expertiseData = sedMappingService.mapApplicationToExpertise(application, flowId);
            generalProxyObsDto.setExpertiseRequestJson(gson.toJson(expertiseData));

            ExpertiseReturn expertiseReturn;
            ScoringResult scoringResult = new ScoringResult();

            try {
                expertiseReturn = restExternalService.expertise(expertiseData, flowId);
                log.info("ExpertiseReturn : {}", expertiseReturn);

                if (expertiseReturn.isError()) {
                    String message = expertiseReturn.getErrorMessage();
                    log.error(message);
                    collectError.addError(processingContext, String.valueOf(HttpStatus.BAD_REQUEST.value()), message);
                    processingContext.getErrorMap().put(ERROR_MESSAGE + index.getAndIncrement(), message);
                    collectError.addErrorSignal(processingContext, errorMessage);
                    throw new RestClientException(expertiseReturn.getErrorMessage());   // prinsa mai jos: a doua eroare pentru acelasi esec
                } else {
                    bnpOutputMessageDto = sedMappingService.mapExpertiseReturnToBnpOutputMessage(expertiseReturn, application.getBusinessKey(), "Expert System Full Check");

                    final var riskAssessments = application.getLoan().getRiskAssessments();

                    if (riskAssessments != null) {
                        for (var riskAssessment : riskAssessments) {
                            // ATENTIE: scoringResult e recitit din JSON la fiecare pas, deci ramane doar ultimul risk assessment de pe loan
                            scoringResult = gson.fromJson(bnpOutputMessageDto.getScoringResultJson(), ScoringResult.class);
                            scoringResult.addRiskAssessment(riskAssessment);
                        }
                    }
                    //Adding Customer Specific RiskAssessments for bkr
                    addCustomerForBkr(application, scoringResult);

                    //Adding Customer Specific RiskAssessments for rat complaince
                    addCustomerForRat(application, scoringResult);

                    // ATENTIE: scoringResult nu mai e scris inapoi in bnpOutputMessageDto.scoringResultJson

                    bnpOutputMessageDto.setChannel(application.getChannel());
                    bnpOutputMessageDto.setBusinessKey(application.getLoan().getBusinessKey());

                    BnpOutputMessageEntity bnpOutputMessageEntity = modelMapper.map(bnpOutputMessageDto, BnpOutputMessageEntity.class);
                    log.info("Saving BnpOutputMessageEntity in table bnp_output_message: {}", bnpOutputMessageEntity);
                    bnpOutputMessageRepository.save(bnpOutputMessageEntity);

                    //put bnpOutputMessageDto object to signal properties before publishing to kafka
                    processingContext.getStatusMessage().getProperties().put("bnpOutputMessage", gson.toJson(bnpOutputMessageDto));

                    generalProxyObsDto.setExpertiseReturnJson(gson.toJson(expertiseReturn));
                }
            } catch (RestClientException e) {
                populateCollectError(e, index, errorMessage, application, flowId, processingContext);
                log.error("External API request triggered a RestClientException (Check API gateway) for business key {} and correlation ID {}, error message {}", application.getBusinessKey(), flowId, /* ...taiat */);
            }
        } else {
            log.error("Parameters for SED request not provided in the application request for business key {} and flowId {}", application.getBusinessKey(), flowId);
            String errMsg = "SED Parameters not received";
            log.error(errMsg);
            collectError.addError(processingContext, String.valueOf(HttpStatus.BAD_REQUEST.value()), errMsg);
            processingContext.getErrorMap().put(ERROR_MESSAGE + index.getAndIncrement(), errMsg);
            collectError.addErrorSignal(processingContext, errorMessage);
        }

        generalProxyObsDto.setErrorHandlerJson(gson.toJson(processingContext.getErrorHandler()));
        CheckExpertiseEntity checkExpertiseEntity = modelMapper.map(generalProxyObsDto, CheckExpertiseEntity.class);
        log.info("Saving CheckExpertiseEntity in table check_expertise: {}", checkExpertiseEntity);
        checkExpertiseRepository.save(checkExpertiseEntity);
    }

    private boolean areParametersProvided(Application application) {
        var sedParameters = application.getSedParameters();
        return sedParameters != null && !(StringUtils.isEmpty(sedParameters.getApplication()) || StringUtils.isEmpty(sedParameters.getCountry()) || StringUtils.isEmpty(sedParameters.getOrganisation()/* ...taiat */;
    }

    private void addCustomerForBkr(Application application, ScoringResult scoringResult) {
        List<Customer> customers = application.getLoan().getCustomers();
        if (customers != null && !customers.isEmpty()) {
            for (var customer : customers) {
                if (customer.getRiskAssessments() != null && !customer.getRiskAssessments().isEmpty()) {
                    verifyBkrAndRatCompliance(customer, scoringResult);
                }
            }
        }
    }

    private void addCustomerForRat(Application application, ScoringResult scoringResult) {
        List<Organisation> companies = application.getLoan().getCompanies();
        if (companies != null && !companies.isEmpty()) {
            for (var organisation : companies) {
                verifyRatCompliance(organisation, scoringResult);
            }
        }
    }

    private void verifyRatCompliance(Organisation organisation, ScoringResult scoringResult) {
        if (organisation.getRiskAssessments() != null && !organisation.getRiskAssessments().isEmpty()) {
            for (var riskAssessment : organisation.getRiskAssessments()) {
                if ("rat.compliance".equals(riskAssessment.getClassificationInstrumentCode())) {
                    scoringResult.addRiskAssessment(riskAssessment);
                }
            }
        }
    }

    private void verifyBkrAndRatCompliance(Customer customer, ScoringResult scoringResult) {
        for (var riskAssessment : customer.getRiskAssessments()) {
            if ("bkr".equals(riskAssessment.getClassificationInstrumentCode())) {
                scoringResult.addRiskAssessment(riskAssessment);
            }
            if ("rat.compliance".equals(riskAssessment.getClassificationInstrumentCode())) {
                scoringResult.addRiskAssessment(riskAssessment);
            }
        }
    }

    private void populateCollectError(RestClientException e, AtomicInteger index, Signal errorMessage, Application application, String flowId, ProcessingContext processingContext) {
        if (e.getMessage() == null || e.getMessage().trim().isEmpty()) {
            String errMsg = "External API request triggered a RestClientException (Check API gateway) for business key {%s} and correlation ID {%s}, error message {%s}".formatted(application.getBusin/* ...taiat */);
            log.error(errMsg);
            collectError.addError(processingContext, String.valueOf(HttpStatus.SERVICE_UNAVAILABLE.value()), errMsg);
            processingContext.getErrorMap().put(ERROR_MESSAGE + index.getAndIncrement(), errMsg);
            collectError.addErrorSignal(processingContext, errorMessage);
        } else {
            collectError.addError(processingContext, e);
        }
    }
}
