// REFERINTA - cod existent (cloud, bkrevaproxy, branch feature/proxy-refactorization-2.0), transcris din pozele din 02.12.
// Nu se compileaza si poate contine erori de transcriere. Importurile nu erau vizibile.
package com.bnp.pf.transformation.evaproxy.client;

@Slf4j
@Component
@RequiredArgsConstructor
public class EvaSoapClient {
    private static final String EVA_CALL_TYPE = "evaCall";
    private static final String EVA_COMPANY_CALL_TYPE = "evaCompanyCall";

    private static final String SOAP_FAULT_CODE = "502";
    private static final String TECHNICAL_ERROR_CODE = "555";

    private final CollectError collectError;
    private final EVAPort evaPort;

    public EvaResponse evaRequest(ProcessingContext processingContext, EvaRequest evaRequest) {
        return execute(processingContext, () -> evaPort.eva(evaRequest), EVA_CALL_TYPE);
    }

    public EvaResponse evaCompanyRequest(ProcessingContext processingContext, EvaCompanyRequest evaCompanyRequest) {
        return execute(processingContext, () -> evaPort.evaCompany(evaCompanyRequest), EVA_COMPANY_CALL_TYPE);
    }

    private EvaResponse execute(ProcessingContext processingContext, Supplier<EvaResponse> call, String callType) {
        EvaResponse evaResponse;
        try {
            evaResponse = call.get();
        } catch (SOAPFaultException e) {
            String faultMessage = SOAP_ERROR_MESSAGE + ": " + e.getFault().getFaultString();
            log.error("[{}] {}", callType, faultMessage, e);
            return registerTechnicalError(processingContext, SOAP_FAULT_CODE, faultMessage, callType);
        } catch (Exception e) {
            log.error("[{}] Exception occurred: {}", callType, e.getMessage(), e);
            return registerTechnicalError(processingContext, TECHNICAL_ERROR_CODE,
                    "Exception occurred for " + callType + ": " + e.getMessage(), callType);
        }

        if (Objects.isNull(evaResponse)) {
            log.warn("[{}] Null response received from EVA external SOAP call", callType);
            return registerTechnicalError(processingContext, TECHNICAL_ERROR_CODE,
                    "Empty response received for " + callType, callType);
        }

        registerBusinessErrors(processingContext, evaResponse, callType);
        return evaResponse;
    }

    private void registerBusinessErrors(ProcessingContext processingContext, EvaResponse evaResponse, String callType) {
        ErrorsType errorsType = evaResponse.getErrors();

        if (Objects.isNull(errorsType) || CollectionUtils.isEmpty(errorsType.getError())) {
            return;
        }

        for (ErrorType error : errorsType.getError()) {
            log.warn("[{}] EVA business error code={}, message={}", callType, error.getCode(), error.getMessage());
            registerError(processingContext, error.getCode(), error.getMessage(),
                    callType + " returned error " + error.getCode() + ": " + error.getMessage());
        }

        collectError.addErrorSignal(processingContext, processingContext.getErrorMessage());
    }

    private EvaResponse registerTechnicalError(ProcessingContext processingContext, String code,
                                               String message, String callType) {
        registerError(processingContext, code, message,
                "Error when executing the EVA external SOAP call " + callType + " " + message);
        collectError.addErrorSignal(processingContext, processingContext.getErrorMessage());
        return errorResponse(code, message);
    }

    private void registerError(ProcessingContext processingContext, String code, String message, String errorMapMessage) {
        collectError.addError(processingContext, code, message);
        processingContext.getErrorMap().put(ERROR_MESSAGE + processingContext.getIndex().getAndIncrement(), errorMapMessage);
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
