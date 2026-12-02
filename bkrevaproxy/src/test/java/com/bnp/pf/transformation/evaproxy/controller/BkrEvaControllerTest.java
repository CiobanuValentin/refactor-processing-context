package com.bnp.pf.transformation.evaproxy.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnp.pf.transformation.evaproxy.service.MappingService;

@ExtendWith(MockitoExtension.class)
class BkrEvaControllerTest {
    private static final String BUSINESS_KEY = "BK-123";
    private static final String FLOW_ID = "FL-456";

    @Mock
    private MappingService mappingService;
    @InjectMocks
    private BkrEvaController bkrEvaController;

    @Test
    void getEvaPersons_shouldReturnAllRows() {
        List<GeneralProxyObsDto> rows = List.of(new GeneralProxyObsDto(), new GeneralProxyObsDto());
        when(mappingService.fetchCheckEvaPersons(BUSINESS_KEY, FLOW_ID)).thenReturn(rows);

        assertEquals(rows, bkrEvaController.getEvaPersons(BUSINESS_KEY, FLOW_ID));
        verify(mappingService, times(1)).fetchCheckEvaPersons(BUSINESS_KEY, FLOW_ID);
    }

    @Test
    void getEvaPersons_shouldReturnEmptyList_whenNothingSaved() {
        when(mappingService.fetchCheckEvaPersons(BUSINESS_KEY, FLOW_ID)).thenReturn(List.of());

        assertEquals(List.of(), bkrEvaController.getEvaPersons(BUSINESS_KEY, FLOW_ID));
    }

    @Test
    void getEvaCompanies_shouldReturnAllRows() {
        List<GeneralProxyObsDto> rows = List.of(new GeneralProxyObsDto(), new GeneralProxyObsDto());
        when(mappingService.fetchCheckEvaCompanies(BUSINESS_KEY, FLOW_ID)).thenReturn(rows);

        assertEquals(rows, bkrEvaController.getEvaCompanies(BUSINESS_KEY, FLOW_ID));
        verify(mappingService, times(1)).fetchCheckEvaCompanies(BUSINESS_KEY, FLOW_ID);
    }

    @Test
    void getEvaCompanies_shouldReturnEmptyList_whenNothingSaved() {
        when(mappingService.fetchCheckEvaCompanies(BUSINESS_KEY, FLOW_ID)).thenReturn(List.of());

        assertEquals(List.of(), bkrEvaController.getEvaCompanies(BUSINESS_KEY, FLOW_ID));
    }
}
