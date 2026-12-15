package com.bnpp.pf.transformation.ratproxy.config;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnpp.pf.transformation.ratproxy.entity.CheckLoanComplianceEntity;
import com.bnpp.pf.transformation.ratproxy.entity.CheckLoanSanctionEntity;
import org.modelmapper.ModelMapper;
import org.modelmapper.builder.ConfigurableConditionExpression;
import org.modelmapper.convention.MatchingStrategies;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Neschimbat fata de cloud: entitatile -> GeneralProxyObsDto, cu campurile celorlalte proxy-uri sarite.
 * Directia GeneralProxyObsDto -> entitate (la salvare) merge pe potrivirea LOOSE, ca inainte.
 */
@Configuration
public class MappingConfig {

    @Bean
    public ModelMapper modelMapper() {
        ModelMapper modelMapper = new ModelMapper();

        modelMapper.getConfiguration().setMatchingStrategy(MatchingStrategies.LOOSE);
        modelMapper.getConfiguration().setSkipNullEnabled(true);

        modelMapper.emptyTypeMap(CheckLoanComplianceEntity.class, GeneralProxyObsDto.class).addMappings(MappingConfig::mapCompliance);
        modelMapper.emptyTypeMap(CheckLoanSanctionEntity.class, GeneralProxyObsDto.class).addMappings(MappingConfig::mapSanction);

        return modelMapper;
    }

    private static void mapCompliance(ConfigurableConditionExpression<CheckLoanComplianceEntity, GeneralProxyObsDto> mapper) {
        mapper.map(CheckLoanComplianceEntity::getId, GeneralProxyObsDto::setId);
        mapper.map(CheckLoanComplianceEntity::getFlowId, GeneralProxyObsDto::setFlowId);
        mapper.map(CheckLoanComplianceEntity::getCreation, GeneralProxyObsDto::setCreation);
        mapper.map(CheckLoanComplianceEntity::getBusinessKey, GeneralProxyObsDto::setBusinessKey);
        mapper.map(CheckLoanComplianceEntity::getErrorHandlerJson, GeneralProxyObsDto::setErrorHandlerJson);
        mapper.map(CheckLoanComplianceEntity::getRequestLoanJson, GeneralProxyObsDto::setRequestLoanJson);
        mapper.map(CheckLoanComplianceEntity::getRatResponse, GeneralProxyObsDto::setRatResponse);

        skipFields(mapper);
    }

    private static void mapSanction(ConfigurableConditionExpression<CheckLoanSanctionEntity, GeneralProxyObsDto> mapper) {
        mapper.map(CheckLoanSanctionEntity::getId, GeneralProxyObsDto::setId);
        mapper.map(CheckLoanSanctionEntity::getFlowId, GeneralProxyObsDto::setFlowId);
        mapper.map(CheckLoanSanctionEntity::getCreation, GeneralProxyObsDto::setCreation);
        mapper.map(CheckLoanSanctionEntity::getBusinessKey, GeneralProxyObsDto::setBusinessKey);
        mapper.map(CheckLoanSanctionEntity::getErrorHandlerJson, GeneralProxyObsDto::setErrorHandlerJson);
        mapper.map(CheckLoanSanctionEntity::getRequestLoanJson, GeneralProxyObsDto::setRequestLoanJson);
        mapper.map(CheckLoanSanctionEntity::getRatResponse, GeneralProxyObsDto::setRatResponse);

        skipFields(mapper);
    }

    private static <T> void skipFields(ConfigurableConditionExpression<T, GeneralProxyObsDto> mapper) {

        //Skipped fields
        //dnb
        mapper.skip(GeneralProxyObsDto::setRequestCompanyJson);
        mapper.skip(GeneralProxyObsDto::setResponseRootJson);

        //cki
        mapper.skip(GeneralProxyObsDto::setSingleBkrRequestJson);
        mapper.skip(GeneralProxyObsDto::setSingleBkrResponseJson);

        //sed
        mapper.skip(GeneralProxyObsDto::setExpertiseRequestJson);
        mapper.skip(GeneralProxyObsDto::setExpertiseReturnJson);

        //scal
        mapper.skip(GeneralProxyObsDto::setRequestEntityJson);
        mapper.skip(GeneralProxyObsDto::setResponseEntityJson);
        mapper.skip(GeneralProxyObsDto::setRequestPersonJson);
        mapper.skip(GeneralProxyObsDto::setResponsePersonJson);
        mapper.skip(GeneralProxyObsDto::setRequestPersonInitialJson);
        mapper.skip(GeneralProxyObsDto::setResponsePersonInitialJson);

        //rvdr
        mapper.skip(GeneralProxyObsDto::setRequestCreditCheckEntityJson);
        mapper.skip(GeneralProxyObsDto::setResponseCreditCheckJson);

        //eva
        mapper.skip(GeneralProxyObsDto::setRequestCheckEvaCompanyJson);
        mapper.skip(GeneralProxyObsDto::setResponseCheckEvaCompanyJson);
        mapper.skip(GeneralProxyObsDto::setRequestCheckEvaJson);
        mapper.skip(GeneralProxyObsDto::setResponseCheckEvaJson);

        //vis
        mapper.skip(GeneralProxyObsDto::setRequestVisJson);
        mapper.skip(GeneralProxyObsDto::setResponseVisJson);
    }
}
