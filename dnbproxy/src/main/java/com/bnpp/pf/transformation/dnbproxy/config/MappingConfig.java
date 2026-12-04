package com.bnpp.pf.transformation.dnbproxy.config;

import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.model.RequestCompany;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnp.pf.transformation.commons.api.message.input.Organisation;
import com.bnpp.pf.transformation.dnbproxy.entity.CompanyCheckEntity;
import com.bnpp.pf.transformation.dnbproxy.entity.CompanyEventEntity;
import org.modelmapper.ModelMapper;
import org.modelmapper.builder.ConfigurableConditionExpression;
import org.modelmapper.convention.MatchingStrategies;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Neschimbat fata de cloud. Organisation -> RequestCompany este maparea din legacy (registru DNB_CCDP, cocNumber,
 * countryCode); entitatile -> GeneralProxyObsDto sunt pentru GET-urile folosite de rat.
 */
@Configuration
public class MappingConfig {

    @Bean
    public ModelMapper modelMapper() {
        ModelMapper modelMapper = new ModelMapper();

        modelMapper.getConfiguration().setMatchingStrategy(MatchingStrategies.LOOSE);
        modelMapper.getConfiguration().setSkipNullEnabled(true);

        modelMapper.emptyTypeMap(Organisation.class, RequestCompany.class).addMappings(mapper -> {
            mapper.map(src -> "DNB_CCDP", RequestCompany::addRegistersItem);
            mapper.<String>map(Organisation::getLegalRegistrationNumber, (dest, v) -> dest.getCompany().setCocNumber(v));
            mapper.<String>map(Organisation::getCountryOfResidence, (dest, v) -> dest.getCompany().setCountryCode(v));

            //Skipped fields
            mapper.skip(RequestCompany::setCallReference);
            mapper.skip(RequestCompany::setRegisters);
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setCustomerReference((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setGraydonCompanyId((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setYearOfFinancialStatement((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setCity((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setDecisionModelId((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setDunsNumber((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setStreet((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setOrderValue((Integer) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setDunsnumber((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setPostalCode((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setHouseNumber((Integer) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setRsinNumber((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setTradeName((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setAccessCode((String) o));
        });

        modelMapper.emptyTypeMap(CompanyCheckEntity.class, GeneralProxyObsDto.class).addMappings(MappingConfig::mapCompanyCheck);
        modelMapper.emptyTypeMap(CompanyEventEntity.class, GeneralProxyObsDto.class).addMappings(MappingConfig::mapCompanyEvent);

        modelMapper.validate();

        return modelMapper;
    }

    private static void mapCompanyCheck(ConfigurableConditionExpression<CompanyCheckEntity, GeneralProxyObsDto> mapper) {
        mapper.map(CompanyCheckEntity::getId, GeneralProxyObsDto::setId);
        mapper.map(CompanyCheckEntity::getFlowId, GeneralProxyObsDto::setFlowId);
        mapper.map(CompanyCheckEntity::getCreation, GeneralProxyObsDto::setCreation);
        mapper.map(CompanyCheckEntity::getBusinessKey, GeneralProxyObsDto::setBusinessKey);
        mapper.map(CompanyCheckEntity::getRequestCompanyJson, GeneralProxyObsDto::setRequestCompanyJson);
        mapper.map(CompanyCheckEntity::getResponseRootJson, GeneralProxyObsDto::setResponseRootJson);
        mapper.map(CompanyCheckEntity::getErrorHandlerJson, GeneralProxyObsDto::setErrorHandlerJson);

        skipFields(mapper);
    }

    private static void mapCompanyEvent(ConfigurableConditionExpression<CompanyEventEntity, GeneralProxyObsDto> mapper) {
        mapper.map(CompanyEventEntity::getId, GeneralProxyObsDto::setId);
        mapper.map(CompanyEventEntity::getFlowId, GeneralProxyObsDto::setFlowId);
        mapper.map(CompanyEventEntity::getCreation, GeneralProxyObsDto::setCreation);
        mapper.map(CompanyEventEntity::getBusinessKey, GeneralProxyObsDto::setBusinessKey);
        mapper.map(CompanyEventEntity::getRequestCompanyJson, GeneralProxyObsDto::setRequestCompanyJson);
        mapper.map(CompanyEventEntity::getResponseRootJson, GeneralProxyObsDto::setResponseRootJson);
        mapper.map(CompanyEventEntity::getErrorHandlerJson, GeneralProxyObsDto::setErrorHandlerJson);

        skipFields(mapper);
    }

    private static <T> void skipFields(ConfigurableConditionExpression<T, GeneralProxyObsDto> mapper) {

        //Skipped fields
        //rat
        mapper.skip(GeneralProxyObsDto::setRequestLoanJson);
        mapper.skip(GeneralProxyObsDto::setRatResponse);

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
