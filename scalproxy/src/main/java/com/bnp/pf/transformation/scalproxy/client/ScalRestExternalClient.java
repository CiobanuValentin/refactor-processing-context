package com.bnp.pf.transformation.scalproxy.client;

import com.bnp.pf.scalproxy.client.api.ScanListApi;
import com.bnp.pf.scalproxy.client.model.*;
import com.bnp.pf.transformation.scalproxy.exception.ScalApiException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;

import java.util.Objects;

// Neschimbat: clientul REST nu folosea CollectError; erorile ajung ca ScalApiException in MappingService.
@Component
@RequiredArgsConstructor
@Slf4j
public class ScalRestExternalClient {
    private final ScanListApi scanListApi;
    private final ObjectMapper objectMapper;

    public CheckResultDto checkEntity(EntityDto entityDto) {
        try {
            log.info("Calling SCAL /scanlist/check/entity for entity with id= {}", entityDto.getId());
            return scanListApi.scanlistCheckEntityPost(entityDto);
        } catch (HttpStatusCodeException e) {
            throw buildException(e);
        } catch (ResourceAccessException e) {
            throw new ScalApiException(0, "SCAL Connection error: " + e.getLocalizedMessage(), e);
        }
    }

    public CheckResultDto checkPerson(CheckPersonQueryDto checkPersonQueryDto) {
        try {
            log.info("Calling SCAL /scanlist/check/person for person1 id= {}",
                    checkPersonQueryDto.getPerson1() != null ? checkPersonQueryDto.getPerson1().getId() : "null");
            return scanListApi.scanlistCheckPersonPost(checkPersonQueryDto);
        } catch (HttpStatusCodeException e) {
            throw buildException(e);
        } catch (ResourceAccessException e) {
            throw new ScalApiException(0, "SCAL Connection error: " + e.getLocalizedMessage(), e);
        }
    }

    public CheckResultDto checkPersonInitial(CheckPersonInitialQueryDto checkPersonInitialQueryDto) {
        try {
            log.info("Calling SCAL /scanlist/check/person-initial for person1 id= {}",
                    checkPersonInitialQueryDto.getPerson1().getId() != null ? checkPersonInitialQueryDto.getPerson1().getId() : "null");
            return scanListApi.scanlistCheckPersonInitialPost(checkPersonInitialQueryDto);
        } catch (HttpStatusCodeException e) {
            throw buildException(e);
        } catch (ResourceAccessException e) {
            throw new ScalApiException(0, "SCAL Connection error: " + e.getLocalizedMessage(), e);
        }
    }

    private ScalApiException buildException(HttpStatusCodeException e) {
        String details = extractProblemDetail(e);
        return new ScalApiException(e.getStatusCode().value(), details, e);
    }

    private String extractProblemDetail(HttpStatusCodeException e) {
        String body = e.getResponseBodyAsString();
        try {
            ProblemDetails problemDetails = objectMapper.readValue(body, ProblemDetails.class);

            if (!Objects.isNull(problemDetails.getDetail()) && !problemDetails.getDetail().isEmpty()) {
                return problemDetails.getDetail();
            }

            if (!Objects.isNull(problemDetails.getTitle()) && !problemDetails.getTitle().isEmpty()) {
                return problemDetails.getTitle();
            }

            return "SCAL error: HTTP " + e.getStatusCode().value();
        } catch (Exception ex) {
            log.warn("Could not parse ProblemDetails from SCAL error response: {}", body, ex);
            return "SCAL error: HTTP " + e.getStatusCode().value();
        }
    }
}
