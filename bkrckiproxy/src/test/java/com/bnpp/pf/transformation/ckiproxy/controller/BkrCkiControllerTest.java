package com.bnpp.pf.transformation.ckiproxy.controller;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnpp.pf.transformation.ckiproxy.service.ArvalApplicationLoader;
import com.bnpp.pf.transformation.ckiproxy.service.MappingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/** /checkCki intoarce acum toate randurile (cate unul pentru fiecare client verificat), nu doar ultimul. */
@ExtendWith(MockitoExtension.class)
class BkrCkiControllerTest {
    @Mock
    private MappingService mappingService;
    @Mock
    private ArvalApplicationLoader arvalApplicationLoader;
    @InjectMocks
    private BkrCkiController bkrCkiController;

    @Test
    void getCheckCkiRequestsAndResponses_shouldReturnAllRows() {
        String businessKey = "BK-001";
        String flowId = "001";
        List<GeneralProxyObsDto> expected = List.of(new GeneralProxyObsDto(), new GeneralProxyObsDto());

        when(mappingService.fetchCheckCkiRequestsAndResponses(businessKey, flowId)).thenReturn(expected);

        List<GeneralProxyObsDto> actual = bkrCkiController.getCheckCkiRequestsAndResponses(businessKey, flowId);

        assertThat(actual).isEqualTo(expected);
        verify(mappingService).fetchCheckCkiRequestsAndResponses(businessKey, flowId);
        verifyNoMoreInteractions(mappingService);
    }

    @Test
    void getCheckCkiRequestsAndResponses_shouldReturnEmptyList_whenNothingSaved() {
        when(mappingService.fetchCheckCkiRequestsAndResponses("BK-001", "001")).thenReturn(List.of());

        assertThat(bkrCkiController.getCheckCkiRequestsAndResponses("BK-001", "001")).isEmpty();
    }

    // =====================================================================================
    // GET /application - aplicatia salvata, pentru sed pe flow-urile Arval NL
    // =====================================================================================
    @Test
    void getSavedApplication_shouldReturnTheSavedJson() {
        String json = "{\"businessKey\":\"123456\"}";
        when(arvalApplicationLoader.findSavedApplicationJson("123456")).thenReturn(Optional.of(json));

        ResponseEntity<String> response = bkrCkiController.getSavedApplication("123456");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(json);
    }

    @Test
    void getSavedApplication_whenNothingSaved_shouldReturnNotFound() {
        when(arvalApplicationLoader.findSavedApplicationJson("123456")).thenReturn(Optional.empty());

        ResponseEntity<String> response = bkrCkiController.getSavedApplication("123456");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNull();
    }

    @Test
    void getSavedApplication_whenBusinessKeyIsNotNumeric_shouldReturnBadRequest() {
        when(arvalApplicationLoader.findSavedApplicationJson("BK-001")).thenThrow(new NumberFormatException("For input string: \"BK-001\""));

        ResponseEntity<String> response = bkrCkiController.getSavedApplication("BK-001");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
