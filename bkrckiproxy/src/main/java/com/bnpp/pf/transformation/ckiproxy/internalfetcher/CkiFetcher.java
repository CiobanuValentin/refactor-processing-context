package com.bnpp.pf.transformation.ckiproxy.internalfetcher;

import com.bnp.pf.transformation.commons.api.applicationbuilder.dto.CheckCkiPersonDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.builder.ProxyDtoBuilder;
import com.bnpp.pf.transformation.ckiproxy.service.MappingService;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Datele CKI in forma asteptata de Arval pe ARVAL_APPLICATION_STATUS (scope bkr_cki_data, proprietatea "data"):
 * o lista de CheckCkiPersonDto, cate unul pentru fiecare rand salvat (client verificat).
 *
 * Inainte intorcea un singur CheckCkiPersonDto si era folosit doar de ApplicationBuilderPG (sters).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CkiFetcher {
    /**
     * Aceeasi configurare ca JsonUtil din arvalnl, care citeste acest JSON. Se scrie cu Jackson (nu cu Gson) ca
     * numele proprietatilor claselor generate din WSDL sa fie aceleasi la scriere si la citire.
     */
    private static final ObjectMapper ARVAL_JSON = JsonMapper.builder()
            .defaultPropertyInclusion(JsonInclude.Value.construct(JsonInclude.Include.NON_NULL, JsonInclude.Include.NON_NULL))
            .addModule(new JavaTimeModule())
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false)
            .build();

    private final MappingService mappingService;
    private final ProxyDtoBuilder proxyDtoBuilder;

    public List<CheckCkiPersonDto> getCkiData(String businessKey, String flowId) {
        return mappingService.fetchCheckCkiRequestsAndResponses(businessKey, flowId).stream()
                .map(proxyDtoBuilder::buildCheckCkiPersonDto)
                .toList();
    }

    /** @throws IllegalStateException daca lista nu poate fi serializata */
    public String getCkiDataJson(String businessKey, String flowId) {
        try {
            return ARVAL_JSON.writeValueAsString(getCkiData(businessKey, flowId));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize CKI data for Arval: " + e.getMessage(), e);
        }
    }
}
