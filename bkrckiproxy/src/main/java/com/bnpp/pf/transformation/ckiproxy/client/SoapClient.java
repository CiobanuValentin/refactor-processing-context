package com.bnpp.pf.transformation.ckiproxy.client;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.SOAP_ERROR_MESSAGE;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import jakarta.xml.ws.Holder;
import jakarta.xml.ws.soap.SOAPFaultException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

// TODO: importurile pentru clasele generate din WSDL (CKIPort, SingleBkrRequest, SingleBkrResponse,
// SingleBkrResponseResult, ErrorType, ErrorsType) si pentru Holder / SOAPFaultException (jakarta / javax) lipsesc
// sau sunt presupuse - pastreaza-le pe cele din clasa actuala.

/**
 * Apelul SOAP catre CKI, neschimbat. Erorile se inregistreaza in context cu acelasi text care ajungea pana acum pe
 * topicul de error (cel din errorMap); raspunsul intors pastreaza, ca inainte, codul si mesajul brut.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SoapClient {
    private static final String SOAP_FAULT_CODE = "502";
    private static final String TECHNICAL_ERROR_CODE = "555";

    private final CKIPort ckiPort;

    public SingleBkrResponse checkCkiRequest(ProxyContext ctx, SingleBkrRequest sbk) {
        var ckiResponse = new SingleBkrResponse();
        final Holder<SingleBkrResponseResult> result = new Holder<>();
        final Holder<ErrorsType> errors = new Holder<>();
        try {
            log.info("calling external service....");
            ckiPort.singleBkrRequest(sbk.getCallReferenceID(), sbk.getSessionID(), sbk.getCallRequestData(), sbk.getBconRequestData(), sbk.getPerson(),
                    sbk.isEvaRequest(), sbk.isBkrScoreRequest(), result, errors);
        } catch (SOAPFaultException ex) {
            log.error(SOAP_ERROR_MESSAGE);
            return technicalError(ctx, ex, ckiResponse, SOAP_FAULT_CODE, SOAP_ERROR_MESSAGE);
        } catch (Exception ex) {
            log.error("Exception occurred for checkCkiRequest {} ", ex.getMessage());
            return technicalError(ctx, ex, ckiResponse, TECHNICAL_ERROR_CODE, "Exception occurred for checkCkiRequest " + ex.getMessage());
        }
        ckiResponse.setErrors(errors.value);
        ckiResponse.setResult(result.value);
        registerBusinessErrors(ctx, ckiResponse);
        return ckiResponse;
    }

    private void registerBusinessErrors(ProxyContext ctx, SingleBkrResponse ckiResponse) {
        ErrorsType errorsType = ckiResponse.getErrors();
        if (errorsType == null || errorsType.getError() == null || errorsType.getError().isEmpty()) {
            return;
        }
        errorsType.getError().forEach(error -> {
            log.warn("CKI Business Error code = {} message = {}", error.getCode(), error.getMessage());
            ctx.addError(error.getCode(), "CKI Returned error " + error.getCode() + ":" + error.getMessage());
        });
    }

    private SingleBkrResponse technicalError(ProxyContext ctx, Exception ex, SingleBkrResponse ckiResponse, String code, String message) {
        var errorsType = new ErrorsType();
        var errorType = new ErrorType();
        errorType.setCode(code);
        errorType.setMessage(message);
        errorsType.getError().add(errorType);
        ckiResponse.setErrors(errorsType);

        ctx.addError(code, "error when executing external soap call singleBkrRequest() " + ex.getMessage());

        return ckiResponse;
    }
}
