// REFERINTA - cod existent (legacy, proxyobs master, bkrevaproxy), transcris din pozele din 02.12.
// Nu se compileaza si poate contine erori de transcriere. Liniile taiate in poza sunt marcate cu /* ...taiat */.
// Vazut: liniile 29-156. ProxyConsumer NU a fost vazut.
package com.bnp.pf.transformation.evaproxy.service;

@Service
@Slf4j
public class MappingService {

    private final CachingService cachingService;
    private final EvaSoapClient evaSoapClient;
    private final CheckEvaRequestAndResponseRepository evaRequestRepo;
    private final CheckEvaCompanyRequestAndResponseRepository evaCompanyRequestRepo;
    @Value("${bkreva.company}")
    private String company;

    /* ...constructor */

    public List<ErrorHandler> checkEva(Application application, String flowId) {
        List<Customer> customers = application.getLoan().getCustomers();
        var errors = new ArrayList<>();

        if (customers != null && !customers.isEmpty()) {
            for (Customer customer : customers) {
                if (!COMPANY_PERSON.getApplicant().equals(customer.getApplicantType())) {
                    processEvaRequestAndResponse(application, errors, customer, flowId);
                } else {
                    log.info("Party Type is U0x, So not processing for CKI with Applicant Type {} business Key {}", customer.getApplicantType(), application.getLoan().getBusi/* ...taiat */);
                }
            }
        } else {
            log.info("No Customers found for business key {}", application.getBusinessKey());
        }

        List<Organisation> companies = application.getLoan().getCompanies();
        if (companies != null && !companies.isEmpty()) {
            for (Organisation org : companies) {
                processEvaCompanyRequestAndResponse(application, errors, org, flowId);
            }
        } else {
            log.info("No Companies found for business key {}", application.getBusinessKey());
        }
        return errors;
    }

    private void processEvaCompanyRequestAndResponse(Application application, List<ErrorHandler> errors, Organisation org, String flowId) {
        var evaCompanyRequest = createEvaCompanyRequest(org);
        var response = cachingService.checkEvaCompanyRequest(evaCompanyRequest);
        if (Objects.isNull(response) || Objects.isNull(response.getResponse()) || (Objects.nonNull(response.getResponse().getErrors()) && !response.getResponse().getErrors()./* ...taiat, vezi conditia de la persoana */) {
            log.info("Invoking the EvaCompanyRequest for Company {} for business key {} ", org.getStatutoryName(), application.getBusinessKey());
            EvaResponse evaCompanyResponse = evaSoapClient.checkEvaCompanyRequest(evaCompanyRequest);
            ErrorHandler requestErrors = processErrors(evaCompanyResponse);
            if (requestErrors.getErrors() != null && !requestErrors.getErrors().isEmpty()) {
                errors.add(requestErrors);
            }
            createAndSaveEvaCompany(application, evaCompanyResponse, evaCompanyRequest, null, requestErrors, flowId);
        } else {
            log.info("Found response in cache for Company {} for business key {}, No need to call EvaCompany, updating with flowid {}", org.getStatutoryName(), application.ge/* ...taiat */);
            createAndSaveEvaCompany(application, response.getResponse(), response.getRequest(), response.getTime(), response.getErrors(), flowId);
        }
    }

    private void processEvaRequestAndResponse(Application application, List<ErrorHandler> errors, Customer customer, String flowId) {
        var evaRequest = createEvaRequest(customer);
        var response = cachingService.checkEvaRequest(evaRequest);

        if (Objects.isNull(response) || Objects.isNull(response.getResponse()) || (Objects.nonNull(response.getResponse().getErrors()) && !response.getResponse().getErrors().getError().isEmpty())) {
            log.info("Invoking the EvaRequest for Customer {} for business key {} ", customer.getFirstName(), application.getBusinessKey());
            var evaResponse = evaSoapClient.checkEvaRequest(evaRequest);
            ErrorHandler requestErrors = processErrors(evaResponse);
            if (requestErrors.getErrors() != null && !requestErrors.getErrors().isEmpty()) {
                errors.add(requestErrors);
            }
            createAndSaveEva(application, evaResponse, evaRequest, null, requestErrors, flowId);
        } else {
            log.info("Found response in cache for Customer {} for business key {}, No need to call External API, , updating with flowid {}", customer.getLastName(), application.getBusinessKey(), flowId);
            createAndSaveEva(application, response.getResponse(), response.getRequest(), response.getTime(), response.getErrors(), flowId);
        }
    }

    private ErrorHandler processErrors(EvaResponse evaCompanyResponse) {
        var listErrMessage = new ErrorHandler();
        if (evaCompanyResponse != null && evaCompanyResponse.getErrors() != null && !evaCompanyResponse.getErrors().getError().isEmpty()) {
            for (ErrorType errorType : evaCompanyResponse.getErrors().getError()) {
                listErrMessage.addError(errorType.getCode(), errorType.getMessage());
            }
        }
        return listErrMessage;
    }

    private void createAndSaveEvaCompany(Application application, EvaResponse evaCompanyResponse, EvaCompanyRequest evaCompanyRequest, LocalDateTime creation, ErrorHandler error, String flowId) {
        var evaCompanyRequestAndResponse = new CheckEvaCompanyRequestAndResponse();
        evaCompanyRequestAndResponse.setBusinessKey(application.getBusinessKey());
        evaCompanyRequestAndResponse.setFlowId(flowId);
        evaCompanyRequestAndResponse.setErrors(error);
        evaCompanyRequestAndResponse.setRequest(evaCompanyRequest);
        evaCompanyRequestAndResponse.setResponse(evaCompanyResponse);
        evaCompanyRequestAndResponse.setTime(creation == null ? LocalDateTime.now() : creation);
        evaCompanyRequestRepo.save(evaCompanyRequestAndResponse);
    }

    private void createAndSaveEva(Application application, EvaResponse evaResponse, EvaRequest evaRequest, LocalDateTime creation, ErrorHandler error, String flowId) {
        var evaRequestAndResponse = new CheckEvaRequestAndResponse();
        evaRequestAndResponse.setBusinessKey(application.getBusinessKey());
        evaRequestAndResponse.setFlowId(flowId);
        evaRequestAndResponse.setRequest(evaRequest);
        evaRequestAndResponse.setErrors(error);
        evaRequestAndResponse.setResponse(evaResponse);
        evaRequestAndResponse.setTime(creation == null ? LocalDateTime.now() : creation);
        evaRequestRepo.save(evaRequestAndResponse);
    }

    private EvaRequest createEvaRequest(Customer customer) {
        var evaRequest = new EvaRequest();

        evaRequest.setCallRequestData(createCallRequestData());
        var personRequestData = new EvaPersonRequestData();
        personRequestData.setName(customer.getLastName());
        personRequestData.setDateOfBirth(getDateOfBirth(customer.getBirthDate()));   // fara verificare de null
        evaRequest.setEvaPersonRequestData(personRequestData);

        return evaRequest;
    }

    private CallRequestDataType createCallRequestData() {
        var callRequest = new CallRequestDataType();
        callRequest.setCompany(company);
        callRequest.setChannel(company);
        /* ...restul nu era in poza */
    }
}
