package com.bnpp.pf.transformation.sedproxy.service;

import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import com.bnpp.pf.transformation.sedproxy.entity.CheckExpertiseEntity;
import com.bnpp.pf.transformation.sedproxy.repository.CheckExpertiseRepository;

/**
 * Datele SED in forma asteptata de Arval pe ARVAL_APPLICATION_STATUS (scope sed_data, proprietatea "data"):
 * o lista de CheckSedExpertiseDto, cate unul pentru fiecare rand din CHECK_EXPERTISE.
 *
 * CheckSedExpertiseDto (common-api, citit de arvalnl cu Jackson) are:
 *   requestId, flowId, creation, businessKey, errors, time           (RequestAndResponseBase)
 *   request  = desservicev1.Expertise       -> { "expertiseData": { expertiseInformation, headerMap, dataMap } }
 *   response = desservicev1.ExpertiseReturn -> { expertiseInformation, error, errorMessage, responseMap }
 *
 * Sed salveaza cererea ca ExpertiseData (DTO-ul REST), fara invelisul "expertiseData"; aici se adauga invelisul.
 * JSON-ul se compune direct din ce e salvat, fara clasele din common: ProxyDtoBuilder nu are buildCheckSedExpertiseDto,
 * iar common-api nu se modifica.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ArvalSedDataService {
    private static final ObjectMapper JSON = new ObjectMapper();

    private final CheckExpertiseRepository checkExpertiseRepository;

    /** @throws IllegalStateException daca un rand salvat nu poate fi citit sau lista nu poate fi serializata */
    public String getSedDataJson(String businessKey, String flowId) {
        List<CheckExpertiseEntity> rows =
                checkExpertiseRepository.findAllByBusinessKeyAndFlowIdOrderByCreationDesc(businessKey, flowId);
        log.debug("Found {} CheckExpertiseEntity rows for businessKey {} and flowId {}", rows.size(), businessKey, flowId);

        ArrayNode data = JSON.createArrayNode();
        try {
            for (CheckExpertiseEntity row : rows) {
                data.add(toCheckSedExpertise(row));
            }
            return JSON.writeValueAsString(data);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to build SED data for Arval: " + e.getMessage(), e);
        }
    }

    private ObjectNode toCheckSedExpertise(CheckExpertiseEntity row) throws JsonProcessingException {
        ObjectNode dto = JSON.createObjectNode();
        dto.put("requestId", String.valueOf(row.getId()));
        dto.put("flowId", row.getFlowId());
        if (row.getCreation() != null) {
            // ISO-8601, cum citeste JavaTimeModule din arvalnl
            dto.put("creation", row.getCreation().toString());
        }
        dto.put("businessKey", row.getBusinessKey());

        JsonNode errors = parse(row.getErrorHandlerJson());
        if (errors != null) {
            dto.set("errors", errors);
        }
        JsonNode expertiseData = parse(row.getExpertiseRequestJson());
        if (expertiseData != null) {
            dto.putObject("request").set("expertiseData", expertiseData);
        }
        JsonNode response = parse(row.getExpertiseReturnJson());
        if (response != null) {
            dto.set("response", response);
        }
        return dto;
    }

    private static JsonNode parse(String json) throws JsonProcessingException {
        if (StringUtils.isBlank(json)) {
            return null;
        }
        JsonNode node = JSON.readTree(json);
        return node == null || node.isNull() || node.isMissingNode() ? null : node;
    }
}
