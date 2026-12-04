// Transcris din poze (04.12) - cloud scalproxy, doar referinta.
package com.bnp.pf.transformation.scalproxy.controller;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnp.pf.transformation.scalproxy.service.MappingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ScalControllerTest {
    @Mock
    private MappingService mappingService;
    @InjectMocks
    private ScalController scalController;

    @Test
    void getCheckEntity_shouldReturnCheckEntityDto() {
        String businessKey = "BK-001";
        String flowId = "001";
        GeneralProxyObsDto expectedCheckEntityDto = new GeneralProxyObsDto();

        when(mappingService.fetchCheckEntity(businessKey, flowId)).thenReturn(expectedCheckEntityDto);

        GeneralProxyObsDto actualCheckEntityDto = scalController.getCheckEntity(businessKey, flowId);

        assertThat(actualCheckEntityDto).isEqualTo(expectedCheckEntityDto);
        verify(mappingService).fetchCheckEntity(businessKey, flowId);
        verifyNoMoreInteractions(mappingService);
    }

    @Test
    void getCheckPerson_shouldReturnCheckPersonDto() {
        String businessKey = "BK-002";
        String flowId = "002";
        GeneralProxyObsDto expectedCheckPersonDto = new GeneralProxyObsDto();

        when(mappingService.fetchCheckPerson(businessKey, flowId)).thenReturn(expectedCheckPersonDto);

        GeneralProxyObsDto actualCheckPersonDto = scalController.getCheckPerson(businessKey, flowId);

        assertThat(actualCheckPersonDto).isEqualTo(expectedCheckPersonDto);
        verify(mappingService).fetchCheckPerson(businessKey, flowId);
        verifyNoMoreInteractions(mappingService);
    }

    @Test
    void getCheckPersonInitial_shouldReturnCheckPersonInitialDto() {
        String businessKey = "BK-003";
        String flowId = "003";
        GeneralProxyObsDto expectedCheckPersonInitialDto = new GeneralProxyObsDto();

        when(mappingService.fetchCheckPersonInitial(businessKey, flowId)).thenReturn(expectedCheckPersonInitialDto);

        GeneralProxyObsDto actualCheckPersonInitialDto = scalController.getCheckPersonInitial(businessKey, flowId);

        assertThat(actualCheckPersonInitialDto).isEqualTo(expectedCheckPersonInitialDto);
        verify(mappingService).fetchCheckPersonInitial(businessKey, flowId);
        verifyNoMoreInteractions(mappingService);
    }
}
