package com.bnpp.pf.transformation.ckiproxy.controller;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnpp.pf.transformation.ckiproxy.service.MappingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/** /checkCki intoarce acum toate randurile (cate unul pentru fiecare client verificat), nu doar ultimul. */
@ExtendWith(MockitoExtension.class)
class BkrCkiControllerTest {
    @Mock
    private MappingService mappingService;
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
}
