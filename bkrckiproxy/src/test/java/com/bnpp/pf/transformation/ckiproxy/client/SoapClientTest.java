package com.bnpp.pf.transformation.ckiproxy.client;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.SOAP_ERROR_MESSAGE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnpp.pf.transformation.ckiproxy.builder.ContextBuilder;
import jakarta.xml.soap.SOAPFault;
import jakarta.xml.ws.Holder;
import jakarta.xml.ws.soap.SOAPFaultException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import urn.bkr.wsdl.bkr.CallRequestDataType;
import urn.bkr.wsdl.bkr.ErrorType;
import urn.bkr.wsdl.bkr.ErrorsType;
import urn.bkr.wsdl.cki.CKIPort;
import urn.bkr.wsdl.cki.SingleBkrRequest;
import urn.bkr.wsdl.cki.SingleBkrResponse;
import urn.bkr.wsdl.cki.SingleBkrResponseResult;
import urn.bkr.wsdl.cki.SinglePersonRequestData;

/**
 * In loc de CollectError + errorMap, erorile se citesc din ProxyContext. Textul din context e cel care ajungea pe
 * topicul de error; raspunsul intors pastreaza codul si mesajul brut, ca inainte.
 *
 * CKIPort.singleBkrRequest are 9 parametri (ultimii doi sunt Holder pentru rezultat si erori), deci portul e un mock
 * cu raspuns implicit: fiecare test spune ce face apelul SOAP, fara matchers.
 */
class SoapClientTest {
    private static final String TECHNICAL_PREFIX = "error when executing external soap call singleBkrRequest() ";
    private static final int RESULT_HOLDER = 7;
    private static final int ERRORS_HOLDER = 8;

    private ProxyContext ctx;
    private SingleBkrRequest request;
    private Object[] soapArguments;

    @BeforeEach
    void setUp() {
        Application application = new Application();
        application.setBusinessKey("BK-001");
        ctx = ContextBuilder.context(application);

        request = new SingleBkrRequest();
        request.setCallRequestData(new CallRequestDataType());
        request.setPerson(new SinglePersonRequestData());
        request.setEvaRequest(false);
    }

    /** Clientul cu un port care raspunde cu rezultatul si erorile date (puse in Holder, ca serviciul real). */
    private SoapClient clientAnswering(SingleBkrResponseResult result, ErrorsType errors) {
        Answer<Object> answer = invocation -> {
            soapArguments = invocation.getArguments();
            Holder<SingleBkrResponseResult> resultHolder = invocation.getArgument(RESULT_HOLDER);
            Holder<ErrorsType> errorsHolder = invocation.getArgument(ERRORS_HOLDER);
            resultHolder.value = result;
            errorsHolder.value = errors;
            return null;
        };
        return new SoapClient(mock(CKIPort.class, answer));
    }

    private SoapClient clientThrowing(RuntimeException exception) {
        Answer<Object> answer = invocation -> {
            throw exception;
        };
        return new SoapClient(mock(CKIPort.class, answer));
    }

    private static ErrorType errorType(String code, String message) {
        ErrorType errorType = new ErrorType();
        errorType.setCode(code);
        errorType.setMessage(message);

        return errorType;
    }

    @Test
    void checkCkiRequest_whenResponseHasNoErrors_shouldReturnItAndRegisterNothing() {
        SingleBkrResponseResult result = new SingleBkrResponseResult();

        SingleBkrResponse response = clientAnswering(result, null).checkCkiRequest(ctx, request);

        assertThat(ctx.getErrors()).isEmpty();
        assertThat(response.getResult()).isSameAs(result);
        assertThat(response.getErrors()).isNull();
    }

    @Test
    void checkCkiRequest_shouldSendTheRequestFields() {
        clientAnswering(new SingleBkrResponseResult(), null).checkCkiRequest(ctx, request);

        assertThat(soapArguments).hasSize(9);
        assertThat(soapArguments[2]).isSameAs(request.getCallRequestData());
        assertThat(soapArguments[4]).isSameAs(request.getPerson());
    }

    @Test
    void checkCkiRequest_whenResponseHasEmptyErrorList_shouldRegisterNothing() {
        SingleBkrResponse response = clientAnswering(new SingleBkrResponseResult(), new ErrorsType()).checkCkiRequest(ctx, request);

        assertThat(ctx.getErrors()).isEmpty();
        assertThat(response.getResult()).isNotNull();
    }

    @Test
    void checkCkiRequest_whenResponseHasBusinessErrors_shouldRegisterEachError() {
        ErrorsType errors = new ErrorsType();
        errors.getError().add(errorType("E1", "Invalid client"));
        errors.getError().add(errorType("E2", "Unknown address"));

        SingleBkrResponse response = clientAnswering(null, errors).checkCkiRequest(ctx, request);

        assertThat(response.getErrors()).isSameAs(errors);
        assertThat(response.getResult()).isNull();
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(
                        tuple("E1", "CKI Returned error E1:Invalid client"),
                        tuple("E2", "CKI Returned error E2:Unknown address"));
    }

    @Test
    void checkCkiRequest_whenSoapFault_shouldReturn502AndRegisterError() {
        // Exceptia se construieste inainte de orice stubbing pe port: constructorul ei apeleaza mock-ul SOAPFault.
        SOAPFault fault = mock(SOAPFault.class);
        when(fault.getFaultString()).thenReturn("Service unavailable");
        SOAPFaultException soapFaultException = new SOAPFaultException(fault);

        SingleBkrResponse response = clientThrowing(soapFaultException).checkCkiRequest(ctx, request);

        assertThat(response.getResult()).isNull();
        assertThat(response.getErrors().getError())
                .extracting(ErrorType::getCode, ErrorType::getMessage)
                .containsExactly(tuple("502", SOAP_ERROR_MESSAGE));
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("502", TECHNICAL_PREFIX + soapFaultException.getMessage()));
    }

    @Test
    void checkCkiRequest_whenUnexpectedException_shouldReturn555AndRegisterError() {
        SingleBkrResponse response = clientThrowing(new RuntimeException("Read timed out")).checkCkiRequest(ctx, request);

        assertThat(response.getResult()).isNull();
        assertThat(response.getErrors().getError())
                .extracting(ErrorType::getCode, ErrorType::getMessage)
                .containsExactly(tuple("555", "Exception occurred for checkCkiRequest Read timed out"));
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("555", TECHNICAL_PREFIX + "Read timed out"));
    }
}
