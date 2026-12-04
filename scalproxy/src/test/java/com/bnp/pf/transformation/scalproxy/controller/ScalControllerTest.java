package com.bnp.pf.transformation.scalproxy.controller;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnp.pf.transformation.scalproxy.service.MappingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** Aceleasi trei cazuri ca in testul existent, pe liste; plus cate un caz fara randuri pentru fiecare endpoint. */
@ExtendWith(MockitoExtension.class)
class ScalControllerTest {
    @Mock
    private MappingService mappingService;
    @InjectMocks
    private ScalController scalController;

    @Test
    void getCheckEntities_shouldReturnAllRows() {
        String businessKey = "BK-001";
        String flowId = "001";
        List<GeneralProxyObsDto> expected = List.of(new GeneralProxyObsDto(), new GeneralProxyObsDto());

        when(mappingService.fetchCheckEntities(businessKey, flowId)).thenReturn(expected);

        List<GeneralProxyObsDto> actual = scalController.getCheckEntities(businessKey, flowId);

        assertThat(actual).isEqualTo(expected);
        verify(mappingService).fetchCheckEntities(businessKey, flowId);
        verifyNoMoreInteractions(mappingService);
    }

    @Test
    void getCheckPersons_shouldReturnAllRows() {
        String businessKey = "BK-002";
        String flowId = "002";
        List<GeneralProxyObsDto> expected = List.of(new GeneralProxyObsDto(), new GeneralProxyObsDto());

        when(mappingService.fetchCheckPersons(businessKey, flowId)).thenReturn(expected);

        List<GeneralProxyObsDto> actual = scalController.getCheckPersons(businessKey, flowId);

        assertThat(actual).isEqualTo(expected);
        verify(mappingService).fetchCheckPersons(businessKey, flowId);
        verifyNoMoreInteractions(mappingService);
    }

    @Test
    void getCheckPersonInitials_shouldReturnAllRows() {
        String businessKey = "BK-003";
        String flowId = "003";
        List<GeneralProxyObsDto> expected = List.of(new GeneralProxyObsDto(), new GeneralProxyObsDto());

        when(mappingService.fetchCheckPersonInitials(businessKey, flowId)).thenReturn(expected);

        List<GeneralProxyObsDto> actual = scalController.getCheckPersonInitials(businessKey, flowId);

        assertThat(actual).isEqualTo(expected);
        verify(mappingService).fetchCheckPersonInitials(businessKey, flowId);
        verifyNoMoreInteractions(mappingService);
    }

    @Test
    void getCheckEntities_shouldReturnEmptyList_whenNothingSaved() {
        when(mappingService.fetchCheckEntities("BK-001", "001")).thenReturn(List.of());

        assertThat(scalController.getCheckEntities("BK-001", "001")).isEmpty();
    }

    @Test
    void getCheckPersons_shouldReturnEmptyList_whenNothingSaved() {
        when(mappingService.fetchCheckPersons("BK-002", "002")).thenReturn(List.of());

        assertThat(scalController.getCheckPersons("BK-002", "002")).isEmpty();
    }

    @Test
    void getCheckPersonInitials_shouldReturnEmptyList_whenNothingSaved() {
        when(mappingService.fetchCheckPersonInitials("BK-003", "003")).thenReturn(List.of());

        assertThat(scalController.getCheckPersonInitials("BK-003", "003")).isEmpty();
    }
}
