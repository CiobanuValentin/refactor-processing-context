package com.bnpp.pf.transformation.dnbproxy.config;

import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.model.RequestCompany;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnp.pf.transformation.commons.api.message.input.Organisation;
import com.bnpp.pf.transformation.dnbproxy.entity.CompanyCheckEntity;
import com.bnpp.pf.transformation.dnbproxy.entity.CompanyEventEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/** Cererea DNB (din legacy) si maparea randurilor pentru GET-urile citite de rat. */
class MappingConfigTest {
    private ModelMapper modelMapper;

    @BeforeEach
    void setUp() {
        modelMapper = new MappingConfig().modelMapper();
    }

    @Test
    void organisationToRequestCompany_shouldBuildTheCcdpRequestLikeLegacy() {
        Organisation organisation = new Organisation();
        organisation.setLegalRegistrationNumber("11111111");
        organisation.setCountryOfResidence("NL");
        organisation.setStatutoryName("Company BV");

        RequestCompany request = modelMapper.map(organisation, RequestCompany.class);

        assertThat(request.getRegisters()).containsExactly("DNB_CCDP");
        assertThat(request.getCompany().getCocNumber()).isEqualTo("11111111");
        assertThat(request.getCompany().getCountryCode()).isEqualTo("NL");
        assertThat(request.getCompany().getTradeName()).isNull();
    }

    @Test
    void companyCheckEntityToDto_shouldCopyTheRow() {
        LocalDateTime creation = LocalDateTime.of(2026, 12, 4, 10, 0);
        CompanyCheckEntity entity = CompanyCheckEntity.builder()
                .id(7).flowId("FLOW-1").creation(creation).businessKey("123456")
                .requestCompanyJson("{\"request\":1}").responseRootJson("{\"response\":1}").errorHandlerJson("{\"errors\":[]}")
                .build();

        GeneralProxyObsDto dto = modelMapper.map(entity, GeneralProxyObsDto.class);

        assertThat(dto.getFlowId()).isEqualTo("FLOW-1");
        assertThat(dto.getCreation()).isEqualTo(creation);
        assertThat(dto.getBusinessKey()).isEqualTo("123456");
        assertThat(dto.getRequestCompanyJson()).isEqualTo("{\"request\":1}");
        assertThat(dto.getResponseRootJson()).isEqualTo("{\"response\":1}");
        assertThat(dto.getErrorHandlerJson()).isEqualTo("{\"errors\":[]}");
        assertThat(dto.getRequestEntityJson()).isNull();
    }

    @Test
    void companyEventEntityToDto_shouldCopyTheRow() {
        CompanyEventEntity entity = CompanyEventEntity.builder()
                .flowId("FLOW-1").businessKey("123456")
                .requestCompanyJson("{\"request\":2}").errorHandlerJson("{\"errors\":[]}")
                .build();

        GeneralProxyObsDto dto = modelMapper.map(entity, GeneralProxyObsDto.class);

        assertThat(dto.getRequestCompanyJson()).isEqualTo("{\"request\":2}");
        assertThat(dto.getResponseRootJson()).isNull();
        assertThat(dto.getErrorHandlerJson()).isEqualTo("{\"errors\":[]}");
    }
}
