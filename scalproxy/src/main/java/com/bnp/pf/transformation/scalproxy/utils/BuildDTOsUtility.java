package com.bnp.pf.transformation.scalproxy.utils;

import com.bnp.pf.scalproxy.client.model.EntityDto;
import com.bnp.pf.scalproxy.client.model.PersonDto;
import com.bnp.pf.scalproxy.client.model.PersonInitialDto;
import com.bnp.pf.transformation.commons.api.error.ErrorHandler;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.google.gson.Gson;
import lombok.experimental.UtilityClass;

import java.time.LocalDate;
import java.time.LocalTime;

// Neschimbat.
@UtilityClass
public class BuildDTOsUtility {
    public GeneralProxyObsDto buildCheckEntityDto(String businessKey, String flowId, EntityDto entity, String responseRootJson,
                                                  ErrorHandler errorHandler, Gson gson, LocalDate localDate) {
        GeneralProxyObsDto checkEntityDto = new GeneralProxyObsDto();
        checkEntityDto.setBusinessKey(businessKey);
        checkEntityDto.setFlowId(flowId);
        checkEntityDto.setCreation(localDate.atTime(LocalTime.now()));
        checkEntityDto.setRequestEntityJson(gson.toJson(entity));
        checkEntityDto.setResponseEntityJson(responseRootJson);
        checkEntityDto.setErrorHandlerJson(gson.toJson(errorHandler));
        return checkEntityDto;
    }

    public GeneralProxyObsDto buildCheckPersonDto(String businessKey, String flowId, PersonDto person, String responseRootJson,
                                                  ErrorHandler errorHandler, Gson gson, LocalDate localDate) {
        GeneralProxyObsDto checkPersonDto = new GeneralProxyObsDto();
        checkPersonDto.setBusinessKey(businessKey);
        checkPersonDto.setFlowId(flowId);
        checkPersonDto.setCreation(localDate.atTime(LocalTime.now()));
        checkPersonDto.setRequestPersonJson(gson.toJson(person));
        checkPersonDto.setResponsePersonJson(responseRootJson);
        checkPersonDto.setErrorHandlerJson(gson.toJson(errorHandler));
        return checkPersonDto;
    }

    public GeneralProxyObsDto buildCheckPersonInitialDto(String businessKey, String flowId, PersonInitialDto personInitial,
                                                         String responseRootJson, ErrorHandler errorHandler, Gson gson,
                                                         LocalDate localDate) {
        GeneralProxyObsDto checkPersonInitialDto = new GeneralProxyObsDto();
        checkPersonInitialDto.setBusinessKey(businessKey);
        checkPersonInitialDto.setFlowId(flowId);
        checkPersonInitialDto.setCreation(localDate.atTime(LocalTime.now()));
        checkPersonInitialDto.setRequestPersonInitialJson(gson.toJson(personInitial));
        checkPersonInitialDto.setResponsePersonInitialJson(responseRootJson);
        checkPersonInitialDto.setErrorHandlerJson(gson.toJson(errorHandler));
        return checkPersonInitialDto;
    }
}
