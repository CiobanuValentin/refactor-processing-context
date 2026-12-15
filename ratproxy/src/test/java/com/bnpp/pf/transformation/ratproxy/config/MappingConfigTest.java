package com.bnpp.pf.transformation.ratproxy.config;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnpp.pf.transformation.ratproxy.entity.CheckLoanComplianceEntity;
import com.bnpp.pf.transformation.ratproxy.entity.CheckLoanSanctionEntity;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;

import static org.assertj.core.api.Assertions.assertThat;

class MappingConfigTest {

    private final ModelMapper modelMapper = new MappingConfig().modelMapper();

    @Test
    void sanctionEntity_shouldMapToDto() {
        CheckLoanSanctionEntity entity = CheckLoanSanctionEntity.builder()
                .id(1).flowId("FLOW-1").businessKey("123456")
                .requestLoanJson("{\"loan\":1}").ratResponse(true).errorHandlerJson("{\"errors\":[]}")
                .build();

        GeneralProxyObsDto dto = modelMapper.map(entity, GeneralProxyObsDto.class);

        assertThat(dto.getFlowId()).isEqualTo("FLOW-1");
        assertThat(dto.getBusinessKey()).isEqualTo("123456");
        assertThat(dto.getRequestLoanJson()).isEqualTo("{\"loan\":1}");
        assertThat(dto.getRatResponse()).isTrue();
        assertThat(dto.getErrorHandlerJson()).isEqualTo("{\"errors\":[]}");
    }

    @Test
    void dto_shouldMapToComplianceEntity_whenSaving() {
        GeneralProxyObsDto dto = new GeneralProxyObsDto();
        dto.setFlowId("FLOW-1");
        dto.setBusinessKey("123456");
        dto.setRequestLoanJson("{\"loan\":2}");
        dto.setRatResponse(false);
        dto.setErrorHandlerJson("{\"errors\":[]}");

        CheckLoanComplianceEntity entity = modelMapper.map(dto, CheckLoanComplianceEntity.class);

        assertThat(entity.getFlowId()).isEqualTo("FLOW-1");
        assertThat(entity.getBusinessKey()).isEqualTo("123456");
        assertThat(entity.getRequestLoanJson()).isEqualTo("{\"loan\":2}");
        assertThat(entity.getRatResponse()).isFalse();
        assertThat(entity.getErrorHandlerJson()).isEqualTo("{\"errors\":[]}");
    }
}
