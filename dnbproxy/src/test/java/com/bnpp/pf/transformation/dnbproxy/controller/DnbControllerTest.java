package com.bnpp.pf.transformation.dnbproxy.controller;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnpp.pf.transformation.dnbproxy.service.MappingService;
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

@ExtendWith(MockitoExtension.class)
class DnbControllerTest {
    private static final String BUSINESS_KEY = "123456";
    private static final String FLOW_ID = "FLOW-1";

    @Mock
    private MappingService mappingService;
    @InjectMocks
    private DnbController dnbController;

    @Test
    void getCompanyChecks_shouldReturnAllRows() {
        List<GeneralProxyObsDto> expected = List.of(new GeneralProxyObsDto(), new GeneralProxyObsDto());
        when(mappingService.fetchCompanyChecks(BUSINESS_KEY, FLOW_ID)).thenReturn(expected);

        assertThat(dnbController.getCompanyChecks(BUSINESS_KEY, FLOW_ID)).isEqualTo(expected);
        verify(mappingService).fetchCompanyChecks(BUSINESS_KEY, FLOW_ID);
        verifyNoMoreInteractions(mappingService);
    }

    @Test
    void getCompanyEvents_shouldReturnAllRows() {
        List<GeneralProxyObsDto> expected = List.of(new GeneralProxyObsDto(), new GeneralProxyObsDto());
        when(mappingService.fetchCompanyEvents(BUSINESS_KEY, FLOW_ID)).thenReturn(expected);

        assertThat(dnbController.getCompanyEvents(BUSINESS_KEY, FLOW_ID)).isEqualTo(expected);
        verify(mappingService).fetchCompanyEvents(BUSINESS_KEY, FLOW_ID);
        verifyNoMoreInteractions(mappingService);
    }

    @Test
    void getCompanyChecks_shouldReturnEmptyList_whenNothingSaved() {
        when(mappingService.fetchCompanyChecks(BUSINESS_KEY, FLOW_ID)).thenReturn(List.of());

        assertThat(dnbController.getCompanyChecks(BUSINESS_KEY, FLOW_ID)).isEmpty();
    }

    @Test
    void getCompanyEvents_shouldReturnEmptyList_whenNothingSaved() {
        when(mappingService.fetchCompanyEvents(BUSINESS_KEY, FLOW_ID)).thenReturn(List.of());

        assertThat(dnbController.getCompanyEvents(BUSINESS_KEY, FLOW_ID)).isEmpty();
    }
}
