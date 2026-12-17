package com.bnpp.pf.transformation.sedproxy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.bnpp.pf.transformation.sedproxy.entity.CheckExpertiseEntity;
import com.bnpp.pf.transformation.sedproxy.repository.CheckExpertiseRepository;

/**
 * "data" pentru Arval (scope sed_data): lista de CheckSedExpertiseDto ca JSON, cate un element pentru fiecare rand
 * din CHECK_EXPERTISE, cu cererea invelita in "expertiseData" (forma lui desservicev1.Expertise).
 */
@ExtendWith(MockitoExtension.class)
class ArvalSedDataServiceTest {
    private static final String BUSINESS_KEY = "123456";
    private static final String FLOW_ID = "arvl-FLOW-1";
    private static final String REQUEST_JSON = "{\"expertiseInformation\":{\"callId\":\"123456\"},"
            + "\"headerMap\":[{\"key\":\"currency\",\"value\":\"EUR\"}],\"dataMap\":[{\"key\":\"OfferNumber\",\"value\":\"123456\"}]}";
    private static final String RETURN_JSON = "{\"expertiseInformation\":{\"callId\":\"123456\"},\"error\":false,"
            + "\"responseMap\":[{\"key\":\"DECISION\",\"value\":\"1\"}]}";
    private static final String ERRORS_JSON = "{\"errors\":[{\"code\":\"400\",\"errorMessage\":\"SED Parameters not received\"}]}";

    @Mock
    private CheckExpertiseRepository checkExpertiseRepository;

    @InjectMocks
    private ArvalSedDataService arvalSedDataService;

    private final ObjectMapper json = new ObjectMapper();

    private static CheckExpertiseEntity row(Integer id, String request, String response, String errors) {
        CheckExpertiseEntity row = new CheckExpertiseEntity();
        row.setId(id);
        row.setFlowId(FLOW_ID);
        row.setBusinessKey(BUSINESS_KEY);
        row.setCreation(LocalDateTime.of(2026, 12, 16, 10, 30, 15));
        row.setExpertiseRequestJson(request);
        row.setExpertiseReturnJson(response);
        row.setErrorHandlerJson(errors);
        return row;
    }

    private void givenRows(CheckExpertiseEntity... rows) {
        when(checkExpertiseRepository.findAllByBusinessKeyAndFlowIdOrderByCreationDesc(BUSINESS_KEY, FLOW_ID)).thenReturn(List.of(rows));
    }

    @Test
    void getSedDataJson_shouldBuildOneCheckSedExpertiseForEachRow() throws Exception {
        givenRows(row(7, REQUEST_JSON, RETURN_JSON, "{\"errors\":[]}"), row(3, REQUEST_JSON, RETURN_JSON, null));

        JsonNode data = json.readTree(arvalSedDataService.getSedDataJson(BUSINESS_KEY, FLOW_ID));

        assertThat(data.isArray()).isTrue();
        assertThat(data.size()).isEqualTo(2);
        assertThat(data.get(0).get("requestId").asText()).isEqualTo("7");
        assertThat(data.get(1).get("requestId").asText()).isEqualTo("3");
    }

    @Test
    void getSedDataJson_shouldUseTheShapeArvalReads() throws Exception {
        givenRows(row(7, REQUEST_JSON, RETURN_JSON, ERRORS_JSON));

        JsonNode dto = json.readTree(arvalSedDataService.getSedDataJson(BUSINESS_KEY, FLOW_ID)).get(0);

        assertThat(dto.get("flowId").asText()).isEqualTo(FLOW_ID);
        assertThat(dto.get("businessKey").asText()).isEqualTo(BUSINESS_KEY);
        assertThat(dto.get("creation").asText()).isEqualTo("2026-12-16T10:30:15");
        // cererea salvata (ExpertiseData) e invelita in "expertiseData", ca in desservicev1.Expertise
        assertThat(dto.get("request").get("expertiseData")).isEqualTo(json.readTree(REQUEST_JSON));
        assertThat(dto.get("response")).isEqualTo(json.readTree(RETURN_JSON));
        assertThat(dto.get("response").get("error").asBoolean()).isFalse();
        assertThat(dto.get("errors").get("errors").get(0).get("code").asText()).isEqualTo("400");
    }

    /** Rand salvat la esec (fara cerere / raspuns): campurile lipsa nu se scriu deloc. */
    @Test
    void getSedDataJson_whenRowHasNoRequestOrResponse_shouldLeaveThemOut() throws Exception {
        CheckExpertiseEntity row = row(7, null, " ", "null");
        row.setCreation(null);
        givenRows(row);

        JsonNode dto = json.readTree(arvalSedDataService.getSedDataJson(BUSINESS_KEY, FLOW_ID)).get(0);

        assertThat(dto.has("request")).isFalse();
        assertThat(dto.has("response")).isFalse();
        assertThat(dto.has("errors")).isFalse();
        assertThat(dto.has("creation")).isFalse();
        assertThat(dto.get("requestId").asText()).isEqualTo("7");
    }

    @Test
    void getSedDataJson_whenNothingSaved_shouldReturnEmptyJsonArray() {
        givenRows();

        assertThat(arvalSedDataService.getSedDataJson(BUSINESS_KEY, FLOW_ID)).isEqualTo("[]");
    }

    @Test
    void getSedDataJson_whenSavedJsonIsBroken_shouldThrowIllegalState() {
        givenRows(row(7, "{not json", RETURN_JSON, null));

        assertThatThrownBy(() -> arvalSedDataService.getSedDataJson(BUSINESS_KEY, FLOW_ID))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Unable to build SED data for Arval");
    }
}
