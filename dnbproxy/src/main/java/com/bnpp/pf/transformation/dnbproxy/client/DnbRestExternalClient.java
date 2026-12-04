package com.bnpp.pf.transformation.dnbproxy.client;

import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.model.RequestCompany;
import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.model.ResponseRoot;
import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.restclient.WrapperControllerV2Api;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Nou (ca ScalRestExternalClient): singurul loc care apeleaza API-ul DNB. Acelasi endpoint pentru ambele verificari;
 * registrul din cerere (DNB_CCDP / DNB_GBKVK) alege intre DNB si Event Indicator.
 *
 * Exceptiile nu se traduc: legacy trata RestClientException si orice alta exceptie la fel
 * (ErrorHandler.addError(exception)), iar asta se face in MappingService.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DnbRestExternalClient {
    private final WrapperControllerV2Api wrapperControllerV2Api;

    public ResponseRoot executeRequestDnB(RequestCompany requestCompany) {
        log.debug("Calling DNB executeRequestDnBUsingPOST for registers {} and cocNumber {}",
                requestCompany.getRegisters(), cocNumberOf(requestCompany));
        ResponseRoot responseRoot = wrapperControllerV2Api.executeRequestDnBUsingPOST(requestCompany);
        log.debug("Response received from DNB for cocNumber {}", cocNumberOf(requestCompany));
        return responseRoot;
    }

    private static String cocNumberOf(RequestCompany requestCompany) {
        return Objects.isNull(requestCompany.getCompany()) ? null : requestCompany.getCompany().getCocNumber();
    }
}
