// REFERINTA - cod existent (legacy, sedproxy master), transcris din pozele din 14.12 (liniile 22-133, complet).
// Nu se compileaza si poate contine erori de transcriere. Liniile taiate in poza: /* ...taiat */. Importurile nu erau vizibile.
package com.bnp.pf.transformation.sedproxy.service;

@Service
@Slf4j
public class SedProcessorService {
    @Autowired
    private DESSoapClient desSoapClient;
    @Autowired
    private BnpOutputMessageRepository bnpOutputMessageRepository;
    @Autowired
    private ExpertiseRepository expertiseRepository;

    public ProcessorResponseEnveloppe processor(Application application, String flowId) {
        var checkExpertiseDto = new CheckExpertiseDto();
        checkExpertiseDto.setBusinessKey(application.getBusinessKey());
        checkExpertiseDto.setFlowId(flowId);
        checkExpertiseDto.setErrors(new ErrorHandler());
        BnpOutputMessage bnpOutputMessage = null;

        if (areParametersProvided(application)) {
            final var expertise = SedMappingService.mapApplicationToExpertise(application, flowId);
            checkExpertiseDto.setRequest(expertise);

            ExpertiseReturn expertiseReturn;

            try {
                expertiseReturn = desSoapClient.expertise(expertise.getExpertiseData(), application.getSedParameters().getUrl());
                log.info("ExpertiseReturn : {}", expertiseReturn);

                if (expertiseReturn.isError()) {
                    throw new Exception(expertiseReturn.getErrorMessage());
                } else {
                    bnpOutputMessage = SedMappingService.mapExpertiseReturnToBnpOutputMessage(expertiseReturn, application.getBusinessKey(), "Expert System Full Check");

                    final var riskAssessments = application.getLoan().getRiskAssessments();

                    if (riskAssessments != null) {
                        for (var riskAssessment : riskAssessments) {
                            bnpOutputMessage.getScoringResult().addRiskAssessment(riskAssessment);
                        }
                    }
                    //Adding Customer Specific RiskAssessments for bkr
                    List<Customer> customers = application.getLoan().getCustomers();
                    if (customers != null && !customers.isEmpty()) {
                        for (var customer : customers) {
                            if (customer.getRiskAssessments() != null && !customer.getRiskAssessments().isEmpty()) {
                                for (var riskAssessment : customer.getRiskAssessments()) {
                                    if ("bkr".equals(riskAssessment.getClassificationInstrumentCode())) {
                                        bnpOutputMessage.getScoringResult().addRiskAssessment(riskAssessment);
                                    }
                                    if ("rat.compliance".equals(riskAssessment.getClassificationInstrumentCode())) {
                                        bnpOutputMessage.getScoringResult().addRiskAssessment(riskAssessment);
                                    }
                                }
                            }
                        }
                    }

                    //Adding Customer Specific RiskAssessments for rat complaince
                    List<Organisation> companies = application.getLoan().getCompanies();
                    if (companies != null && !companies.isEmpty()) {
                        for (var organisation : companies) {
                            if (organisation.getRiskAssessments() != null && !organisation.getRiskAssessments().isEmpty()) {
                                for (var riskAssessment : organisation.getRiskAssessments()) {
                                    if ("rat.compliance".equals(riskAssessment.getClassificationInstrumentCode())) {
                                        bnpOutputMessage.getScoringResult().addRiskAssessment(riskAssessment);
                                    }
                                }
                            }
                        }
                    }

                    bnpOutputMessage.setChannel(application.getChannel());
                    bnpOutputMessage.setBusinessKey(application.getLoan().getBusinessKey());

                    log.info("Saving in elastichSearch {}", bnpOutputMessage);

                    bnpOutputMessageRepository.save(bnpOutputMessage);

                    checkExpertiseDto.setResponse(expertiseReturn);
                }
            } catch (SOAPFaultException e) {
                if (e.getMessage() == null || e.getMessage().trim().isEmpty()) {
                    String errMsg = String.format("External API request triggered a SOAP Fault Exception (Check API gateway) for business key {%s} and correlation ID {%s}, error message {%s}", applicati/* ...taiat */);
                    var soapError = new com.bnp.pf.transformation.commons.api.exception.Error("503", errMsg);
                    checkExpertiseDto.getErrors().addError(soapError);
                } else {
                    checkExpertiseDto.getErrors().addError(e);
                }
                log.error("External API request triggered a SOAP Fault Exception (Check API gateway) for business key {} and correlation ID {}, error message {}", application.getBusinessKey(), flowId, e/* ...taiat */);
            } catch (Exception e) {
                if (e.getMessage() == null || e.getMessage().trim().isEmpty()) {
                    String errMsg = String.format("SED request failed for business key {%s} and correlation ID {%s}, error message {%s}", application.getBusinessKey(), flowId, e.getLocalizedMessage());
                    var soapError = new com.bnp.pf.transformation.commons.api.exception.Error("503", errMsg);
                    checkExpertiseDto.getErrors().addError(soapError);
                }
                checkExpertiseDto.getErrors().addError(e);
                log.error("SED request failed for business key {} and correlation ID {}, error message {}", application.getBusinessKey(), flowId, e.getLocalizedMessage());
            }
        } else {
            log.error("Parameters for SED request not provided in the application request for business key {} and flowId {}", application.getBusinessKey(), flowId);
            checkExpertiseDto.getErrors().addError("400", "SED Parameters not received");
        }

        expertiseRepository.save(checkExpertiseDto);

        return new ProcessorResponseEnveloppe(bnpOutputMessage, checkExpertiseDto.getErrors());
    }

    private boolean areParametersProvided(Application application) {
        var sedParameters = application.getSedParameters();
        return sedParameters != null && !(StringUtils.isEmpty(sedParameters.getApplication()) || StringUtils.isEmpty(sedParameters.getCountry()) || StringUtils.isEmpty(sedParameters.getOrganisation()) |/* ...taiat */;
    }
}
