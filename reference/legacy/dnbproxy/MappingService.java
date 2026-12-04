// REFERINTA - cod existent (legacy, dnbproxy-legacy master), transcris din poze (04.12). Nu se compileaza.
// com.bnp.pf.transformation.dnbproxy.service
package com.bnp.pf.transformation.dnbproxy.service;

import com.bnp.pf.transformation.commons.api.exception.ErrorHandler;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.Organisation;
import com.bnp.pf.transformation.dnbproxy.api.WrapperControllerV2Api;
import com.bnp.pf.transformation.dnbproxy.dto.CompanyCheckDto;
import com.bnp.pf.transformation.dnbproxy.dto.CompanyEventDto;
import com.bnp.pf.transformation.dnbproxy.model.Company;
import com.bnp.pf.transformation.dnbproxy.model.ErrorType;
import com.bnp.pf.transformation.dnbproxy.model.RequestCompany;
import com.bnp.pf.transformation.dnbproxy.repository.CompanyCheckRepository;
import com.bnp.pf.transformation.dnbproxy.repository.CompanyEventRepository;
import lombok.extern.slf4j.Slf4j;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import javax.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
@Slf4j
public class MappingService {
    private final ModelMapper modelMapper;
    private final CachingService cachingService;
    private final WrapperControllerV2Api restClient;
    private final CompanyCheckRepository companyCheckRepo;
    private final CompanyEventRepository companyEventRepo;
    private final String apiUrl;

    public MappingService(ModelMapper mapper, CachingService cachingService, WrapperControllerV2Api restClient,
                          CompanyCheckRepository companyCheckRepo, CompanyEventRepository companyEventRepo, @Value("${dnb.baseUrl}") String apiUrl) {
        this.modelMapper = mapper;
        this.cachingService = cachingService;
        this.restClient = restClient;
        this.companyCheckRepo = companyCheckRepo;
        this.apiUrl = apiUrl;
        this.companyEventRepo = companyEventRepo;
    }

    @PostConstruct
    private void setApiClientUrl() { restClient.getApiClient().setBasePath(apiUrl); }

    public List<ErrorHandler> checkCompany(Application application, String flowId) {

        var checkCompanyErrors = new ArrayList<ErrorHandler>();

        List<Organisation> companies = application.getLoan().getCompanies();

        for (Organisation company : companies) {

            var request = modelMapper.map(company, RequestCompany.class);

            CompanyCheckDto requestAndResponse = cachingService.companyRequestCheck(request);

            if (Objects.isNull(requestAndResponse) || Objects.isNull(requestAndResponse.getResponse()) ||
                    (Objects.nonNull(requestAndResponse.getResponse().getErrors()) && !requestAndResponse.getResponse().getErrors().getError().isEmpty())) {
                requestAndResponse = new CompanyCheckDto();
                requestAndResponse.setRequest(request);
                requestAndResponse.setBusinessKey(application.getBusinessKey());
                requestAndResponse.setTime(LocalDateTime.now());
                requestAndResponse.setErrors(new ErrorHandler());
                requestAndResponse.setFlowId(flowId);

                try {
                    var responseRoot = restClient.executeRequestDnBUsingPOST(request);

                    if (responseRoot != null && responseRoot.getCompanyResponse() != null
                            && responseRoot.getCompanyResponse().getDunsresponse() != null) {
                        if (responseRoot.getCompanyResponse().getDunsresponse() != null && responseRoot.getCompanyResponse().getDunsresponse().getCcdpResponse() != null) {
                            requestAndResponse.setResponse(responseRoot);
                        } else if (responseRoot.getCompanyResponse().getDunsresponse().getErrors() != null) {
                            for (ErrorType error : responseRoot.getCompanyResponse().getDunsresponse().getErrors().getError()) {
                                log.error("DNB External API for company: {} -> Error code: {}, message: {}", company.getStatutoryName(), error.getCode(), error.getMessage());
                                requestAndResponse.getErrors().addError(error.getCode(), error.getMessage());
                            }
                            checkCompanyErrors.add(requestAndResponse.getErrors());
                        }
                    }
                } catch (RestClientException exception) {
                    requestAndResponse.getErrors().addError(exception);
                    checkCompanyErrors.add(requestAndResponse.getErrors());
                    log.error("Check company request failed for {}, error message {}", company.getStatutoryName(), exception.getLocalizedMessage());
                } catch (Exception exception) {
                    requestAndResponse.getErrors().addError(exception);
                    checkCompanyErrors.add(requestAndResponse.getErrors());
                    log.error("Check company request failed for {}, error message {}", company.getStatutoryName(), exception.getLocalizedMessage());
                }

                companyCheckRepo.save(requestAndResponse);
            } else {
                var auditCopy = new CompanyCheckDto();
                auditCopy.setBusinessKey(application.getBusinessKey());
                auditCopy.setFlowId(flowId);
                auditCopy.setErrors(requestAndResponse.getErrors());
                auditCopy.setRequest(requestAndResponse.getRequest());
                auditCopy.setResponse(requestAndResponse.getResponse());
                auditCopy.setTime(requestAndResponse.getTime());
                companyCheckRepo.save(auditCopy);
            }
        }

        return checkCompanyErrors;
    }

    public List<ErrorHandler> checkEventIndicator(Application application, String flowId) {
        log.debug("Entering into Event Indicator for businessKey {} ", application.getBusinessKey());
        var checkCompanyErrors = new ArrayList<ErrorHandler>();

        List<Organisation> companies = application.getLoan().getCompanies();
        if (companies != null && !companies.isEmpty()) {
            for (Organisation organisation : companies) {
                var request = createRequest(organisation);

                CompanyEventDto reqAndResp = cachingService.companyEventCheck(request);
                if (Objects.isNull(reqAndResp) || Objects.isNull(reqAndResp.getResponse()) ||
                        (Objects.nonNull(reqAndResp.getResponse().getErrors()) && !reqAndResp.getResponse().getErrors().getError().isEmpty())) {
                    reqAndResp = createCompanyEventDto(application.getBusinessKey(), request, flowId);

                    try {
                        log.debug("Calling event Indicator with the company {} ", request.getCompany().getCocNumber());
                        var response = restClient.executeRequestDnBUsingPOST(request);
                        log.debug("response received for the event Indicator with the company {} ", request.getCompany().getCocNumber());

                        if (response != null && response.getCompanyResponse() != null && response.getCompanyResponse().getDunsresponse() != null) {
                            if (response.getCompanyResponse().getDunsresponse() != null && response.getCompanyResponse().getDunsresponse().getEventTriggerResponse() != null) {
                                reqAndResp.setResponse(response);
                            } else if (response.getCompanyResponse().getDunsresponse().getErrors() != null) {
                                for (ErrorType error : response.getCompanyResponse().getDunsresponse().getErrors().getError()) {
                                    log.error("DNB External API for Event Indicator for company: {} -> Error code: {}, message: {}", organisation.getStatutoryName(), error.getCode(), error.getMessage());
                                    reqAndResp.getErrors().addError(error.getCode(), error.getMessage());
                                }
                                checkCompanyErrors.add(reqAndResp.getErrors());
                            }
                        }
                    } catch (Exception exception) {
                        reqAndResp.getErrors().addError(exception);
                        checkCompanyErrors.add(reqAndResp.getErrors());
                        log.error("Check company request failed for {}, error message {}", organisation.getStatutoryName(), exception.getLocalizedMessage());
                    }
                    companyEventRepo.save(reqAndResp);
                } else {
                    var eventAuditCopy = createCompanyEventDto(application.getBusinessKey(), request, flowId);
                    eventAuditCopy.setErrors(reqAndResp.getErrors());
                    eventAuditCopy.setResponse(reqAndResp.getResponse());
                    eventAuditCopy.setTime(reqAndResp.getTime());
                    companyEventRepo.save(eventAuditCopy);
                }
            }
        }
        return checkCompanyErrors;
    }

    private CompanyEventDto createCompanyEventDto(String businessKey, RequestCompany request, String flowId) {
        var eventDto = new CompanyEventDto();
        eventDto.setRequest(request);
        eventDto.setBusinessKey(businessKey);
        eventDto.setTime(LocalDateTime.now());
        eventDto.setErrors(new ErrorHandler());
        eventDto.setFlowId(flowId);
        return eventDto;
    }

    private RequestCompany createRequest(Organisation org) {
        var request = new RequestCompany();
        var company = new Company();
        company.setCountryCode(org.getCountryOfResidence());
        company.setCocNumber(org.getLegalRegistrationNumber());
        request.setCompany(company);
        request.addRegistersItem("DNB_GBKVK");//This need to change based on the Input for Calling either DNB OR Event Indicator.
        return request;
    }
}
