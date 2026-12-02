package com.bnp.pf.transformation.evaproxy.client;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.SOAP_ERROR_MESSAGE;

import java.util.Objects;
import java.util.function.Supplier;

import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Component;

import jakarta.xml.ws.soap.SOAPFaultException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;

// TODO: pachetul claselor generate din WSDL (urn.bkr.wsdl.eva) si SOAPFaultException (jakarta / javax) sunt
// presupuse - pastreaza importurile din clasa actuala.
import urn.bkr.wsdl.eva.EVAPort;
import urn.bkr.wsdl.eva.ErrorType;
import urn.bkr.wsdl.eva.ErrorsType;
import urn.bkr.wsdl.eva.EvaCompanyRequest;
import urn.bkr.wsdl.eva.EvaRequest;
import urn.bkr.wsdl.eva.EvaResponse;

/**
 * Apelurile SOAP catre EVA (persoana si companie). Erorile se inregistreaza in context cu acelasi text care ajungea
 * pana acum pe topicul de error (cel din errorMap); raspunsul intors pastreaza, ca inainte, codul si mesajul brut.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EvaSoapClient {
    private static final String EVA_CALL_TYPE = "evaCall";
    private static final String EVA_COMPANY_CALL_TYPE = "evaCompanyCall";

    private static final String SOAP_FAULT_CODE = "502";
    private static final String TECHNICAL_ERROR_CODE = "555";

    private final EVAPort evaPort;

    public EvaResponse evaRequest(ProxyContext ctx, EvaRequest evaRequest) {
        return execute(ctx, () -> evaPort.eva(evaRequest), EVA_CALL_TYPE);
    }

    public EvaResponse evaCompanyRequest(ProxyContext ctx, EvaCompanyRequest evaCompanyRequest) {
        return execute(ctx, () -> evaPort.evaCompany(evaCompanyRequest), EVA_COMPANY_CALL_TYPE);
    }

    private EvaResponse execute(ProxyContext ctx, Supplier<EvaResponse> call, String callType) {
        EvaResponse evaResponse;
        try {
            evaResponse = call.get();
        } catch (SOAPFaultException e) {
            String faultMessage = SOAP_ERROR_MESSAGE + ": " + e.getFault().getFaultString();
            log.error("[{}] {}", callType, faultMessage, e);
            return technicalError(ctx, SOAP_FAULT_CODE, faultMessage, callType);
        } catch (Exception e) {
            log.error("[{}] Exception occurred: {}", callType, e.getMessage(), e);
            return technicalError(ctx, TECHNICAL_ERROR_CODE,
                    "Exception occurred for " + callType + ": " + e.getMessage(), callType);
        }

        if (Objects.isNull(evaResponse)) {
            log.warn("[{}] Null response received from EVA external SOAP call", callType);
            return technicalError(ctx, TECHNICAL_ERROR_CODE, "Empty response received for " + callType, callType);
        }

        registerBusinessErrors(ctx, evaResponse, callType);
        return evaResponse;
    }

    private void registerBusinessErrors(ProxyContext ctx, EvaResponse evaResponse, String callType) {
        ErrorsType errorsType = evaResponse.getErrors();

        if (Objects.isNull(errorsType) || CollectionUtils.isEmpty(errorsType.getError())) {
            return;
        }

        for (ErrorType error : errorsType.getError()) {
            log.warn("[{}] EVA business error code={}, message={}", callType, error.getCode(), error.getMessage());
            ctx.addError(error.getCode(), callType + " returned error " + error.getCode() + ": " + error.getMessage());
        }
    }

    private EvaResponse technicalError(ProxyContext ctx, String code, String message, String callType) {
        ctx.addError(code, "Error when executing the EVA external SOAP call " + callType + " " + message);
        return errorResponse(code, message);
    }

    private static EvaResponse errorResponse(String code, String message) {
        ErrorType errorType = new ErrorType();
        errorType.setCode(code);
        errorType.setMessage(message);

        ErrorsType errorsType = new ErrorsType();
        errorsType.getError().add(errorType);

        EvaResponse evaResponse = new EvaResponse();
        evaResponse.setErrors(errorsType);

        return evaResponse;
    }
}
