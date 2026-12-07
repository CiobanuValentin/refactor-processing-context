// REFERINTA - cod existent (legacy, proxyobs master, bkrckiproxy), transcris din pozele din 07.12.
// Nu se compileaza si poate contine erori de transcriere. Liniile taiate in poza sunt marcate cu /* ...taiat */.
package com.bnp.pf.transformation.ckiproxy.client;

@Slf4j
@Component
public class SoapClient {

    @Autowired
    private CKIPort ckiPort;

    public SingleBkrResponse checkCkiRequest(SingleBkrRequest sbk) {
        var ckiResponse = new SingleBkrResponse();
        final Holder<SingleBkrResponseResult> result = new Holder<>();
        final Holder<ErrorsType> errors = new Holder<>();
        try {
            ckiPort.singleBkrRequest(sbk.getCallReferenceID(), sbk.getSessionID(), sbk.getCallRequestData(), sbk.getBconRequestData(), sbk.getPerson(), /* ...taiat */
                    sbk.isEvaRequest(), sbk.isBkrScoreRequest(), result, errors);
        } catch (SOAPFaultException ex) {
            log.error(API_GATEWAY_ERROR);
            return createErrorsType(ex, ckiResponse, "502", API_GATEWAY_ERROR);
        } catch (Exception ex) {
            log.error("Exception occurred for checkCkiRequest {} ", ex.getMessage());
            return createErrorsType(ex, ckiResponse, "555", null);
        }
        ckiResponse.setErrors(errors.value);
        ckiResponse.setResult(result.value);
        return ckiResponse;
    }

    private SingleBkrResponse createErrorsType(Exception ex, SingleBkrResponse ckiResponse, String code, String message) {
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
        return ckiResponse;
    }
}
