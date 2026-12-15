package com.bnpp.pf.transformation.ratproxy.datasource;

import com.bnpp.pf.transformation.ratproxy.datasource.model.Loan;
import com.bnpp.pf.transformation.ratproxy.datasource.model.Risk;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Schimbat:
 *  - fara PartialDataFetcher / CollectError: un raspuns 4xx/5xx arunca ResponseStatusException cu statusul primit,
 *    cu acelasi mesaj ca PartialDataFetcherPG.handleException (legacy: RestCallException cu statusul primit);
 *  - validarile din legacy (firstValidation) revin pe toate cele trei PUT-uri: applicationId gol, loan null,
 *    loan.validate(); in cloud doar putCompliance valida. getScore verifica din nou applicationId, ca in legacy;
 *  - toJson arunca la eroare (cloud: trimitea cererea cu body ""; legacy: cu body null);
 *  - cererea si raspunsul se logheaza la debug (cloud: info), ca la celelalte proxy-uri: contin date personale.
 * Ca in legacy si cloud: getScore si putComplianceCompany fac trim pe applicationId, putSanction si putCompliance nu.
 */
@Component
@Slf4j
public class BNPParibasCloverleafAPIImpl implements BNPParibasCloverLeafAPI {

    private static final String CALLING_EXTERNAL_SERVICE = "calling external service...";
    private static final String REQUEST = "external service will be called using the request: {}";
    private static final String RESPONSE = "response received from external service is: {}";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public BNPParibasCloverleafAPIImpl(@Qualifier("createRestClientWithOauth2") RestClient restClient, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    /**
     * Get risk assessments for application
     */
    @Override
    public Risk getScoreWithHttpMessages(String applicationId) {
        validationObject(StringUtils.isEmpty(applicationId), "applicationId is null or empty");
        final String id = applicationId.trim();
        log.info(CALLING_EXTERNAL_SERVICE);

        return restClient.get()
                .uri("/score/{applicationId}", id)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .exchange((request, response) -> {
                    failOnErrorStatus(request, response);
                    String responseBody = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    log.debug(RESPONSE, responseBody.replaceAll("\\R", " "));
                    return objectMapper.readValue(responseBody, Risk.class);
                });
    }

    /**
     * Add or update an application request for the sanction phase
     */
    @Override
    public Boolean putSanctionWithHttpMessages(String applicationId, Loan loan) {
        firstValidation(applicationId, loan);
        return put("/sanction/{applicationId}", applicationId, loan);
    }

    /**
     * Add or update an application request for the compliance phase for companies
     */
    @Override
    public Boolean putComplianceCompanyWithHttpMessages(String applicationId, Loan loan) {
        validationObject(StringUtils.isEmpty(applicationId), "applicationId is null or empty");
        final String id = applicationId.trim();
        firstValidation(id, loan);
        return put("/compliance/company/{applicationId}", id, loan);
    }

    /**
     * Add or update an application request for the compliance phase
     */
    @Override
    public Boolean putComplianceWithHttpMessages(String applicationId, Loan loan) {
        firstValidation(applicationId, loan);
        return put("/compliance/{applicationId}", applicationId, loan);
    }

    /**
     * test rest client connection
     */
    @Override
    public String ping() {
        return restClient.get()
                .uri("/ping")
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .exchange((request, response) -> LocalDateTime.now().toString());
    }

    private Boolean put(String path, String applicationId, Loan loan) {
        final String loanJson = toJson(loan);
        log.info(CALLING_EXTERNAL_SERVICE);
        log.debug(REQUEST, loanJson.replaceAll("\\R", " "));

        return restClient.put()
                .uri(path, applicationId)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(loanJson)
                .exchange((request, response) -> {
                    failOnErrorStatus(request, response);
                    return true;
                });
    }

    private static void firstValidation(String applicationId, Loan loan) {
        validationObject(StringUtils.isEmpty(applicationId), "applicationId is null or empty");
        validationObject(Objects.isNull(loan), "the loan mapped from application is null");
        loan.validate();
    }

    private static void validationObject(boolean empty, String message) {
        if (empty) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
        }
    }

    private void failOnErrorStatus(HttpRequest request,
                                   RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse response) throws IOException {
        if (response.getStatusCode().is4xxClientError() || response.getStatusCode().is5xxServerError()) {
            String message = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8) + ". ErrorCode is: "
                    + response.getStatusCode() + ". External call url is: " + request.getURI();
            log.error(message);
            throw new ResponseStatusException(response.getStatusCode(), message);
        }
    }

    private String toJson(Loan loan) {
        try {
            return objectMapper.writeValueAsString(loan);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Exception while converting Loan object to json : " + e.getMessage(), e);
        }
    }
}
