// REFERINTA - cod existent (cloud, bkrckiproxy, branch arval), transcris din pozele din 07.12.
// Nu se compileaza si poate contine erori de transcriere. Importurile nu erau vizibile; liniile taiate: /* ...taiat */.
package com.bnpp.pf.transformation.ckiproxy.client;

@Component
@RequiredArgsConstructor
public class SoapClient {

    private final CKIPort ckiPort;
    private final CollectError collectError;

    public SingleBkrResponse checkCkiRequest(ProcessingContext processingContext, SingleBkrRequest sbk, AtomicInteger index, Signal errorMessage) {
        var ckiResponse = new SingleBkrResponse();
        final Holder<SingleBkrResponseResult> result = new Holder<>();
        final Holder<ErrorsType> errors = new Holder<>();
        try {
            log.info("calling external service....");
            ckiPort.singleBkrRequest(sbk.getCallReferenceID(), sbk.getSessionID(), sbk.getCallRequestData(), sbk.getBconRequestData(), sbk.getPerson(),
                    sbk.isEvaRequest(), sbk.isBkrScoreRequest(), result, errors);
        } catch (SOAPFaultException ex) {
            log.error(SOAP_ERROR_MESSAGE);
            return createErrorsType(processingContext, ex, ckiResponse, "502", SOAP_ERROR_MESSAGE, index, errorMessage);
        } catch (Exception ex) {
            log.error("Exception occurred for checkCkiRequest {} ", ex.getMessage());
            return createErrorsType(processingContext, ex, ckiResponse, "555", "Exception occurred for checkCkiRequest " + ex.getMessage(), index, err/* ...taiat */);
        }
        ckiResponse.setErrors(errors.value);
        ckiResponse.setResult(result.value);
        registerBusinessErrors(processingContext, ckiResponse, index, errorMessage);
        return ckiResponse;
    }

    private void registerBusinessErrors(ProcessingContext processingContext, SingleBkrResponse ckiResponse, AtomicInteger index, Signal errorMessage) {
        ErrorsType errorsType = ckiResponse.getErrors();
        if (errorsType == null || errorsType.getError() == null || errorsType.getError().isEmpty()) {
            return;
        }
        errorsType.getError().forEach(error -> {
            log.warn("CKI Business Error code = {} message = {}", error.getCode(), error.getMessage());
            collectError.addError(processingContext, error.getCode(), error.getMessage());
            processingContext.getErrorMap().put(ERROR_MESSAGE + index.getAndIncrement(), "CKI Returned error " + error.getCode() + ":" + error.getMessage());
        });
        collectError.addErrorSignal(processingContext, errorMessage);
    }

    private SingleBkrResponse createErrorsType(ProcessingContext processingContext, Exception ex, SingleBkrResponse ckiResponse, String code, String message, AtomicI/* ...taiat */) {
        ckiResponse = ckiResponse != null ? ckiResponse : new SingleBkrResponse();
        var errorsType = new ErrorsType();
        var errorType = new ErrorType();
        errorType.setCode(code);
        if (message != null) {
            errorType.setMessage(message);
        } else {
            errorType.setMessage(ex.getMessage());
        }
        errorsType.getError().add(errorType);
        ckiResponse.setErrors(errorsType);

        collectError.addError(processingContext, code, message);
        processingContext.getErrorMap().put(ERROR_MESSAGE + index.getAndIncrement(), "error when executing external soap call singleBkrRequest() " + ex.getMessage());
        collectError.addErrorSignal(processingContext, errorMessage);

        return ckiResponse;
    }
}
