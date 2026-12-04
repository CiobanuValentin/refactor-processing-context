package com.bnp.pf.transformation.evaproxy.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import jakarta.xml.soap.SOAPFault;
import jakarta.xml.ws.soap.SOAPFaultException;

import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.evaproxy.builder.ContextBuilder;

// ErrorType / ErrorsType sunt cele din WSDL (urn.bkr.wsdl.bkr), NU ErrorType din common-api.
import urn.bkr.wsdl.eva.EVAPort;
import urn.bkr.wsdl.bkr.ErrorType;
import urn.bkr.wsdl.bkr.ErrorsType;
import urn.bkr.wsdl.eva.EvaCompanyRequest;
import urn.bkr.wsdl.eva.EvaRequest;
import urn.bkr.wsdl.eva.EvaResponse;

/**
 * Aceleasi 5 scenarii ca in testul existent (pozele din 02.12), plus varianta de companie pentru raspuns fara erori
 * si raspuns null si cazul cu element de erori gol. Erorile se citesc din ProxyContext: textul din context e cel care
 * ajungea pe topicul de error (errorMap), raspunsul intors pastreaza codul si mesajul brut.
 */
@ExtendWith(MockitoExtension.class)
class EvaSoapClientTest {
    private static final String EVA_CALL = "evaCall";
    private static final String EVA_COMPANY_CALL = "evaCompanyCall";

    @Mock
    private EVAPort evaPort;

    @InjectMocks
    private EvaSoapClient evaSoapClient;

    private ProxyContext ctx;
    private EvaRequest request;
    private EvaCompanyRequest companyRequest;

    @BeforeEach
    void setUp() {
        ctx = ContextBuilder.context(ContextBuilder.application("BK-001"));
        request = new EvaRequest();
        companyRequest = new EvaCompanyRequest();
    }

    private static ErrorType errorType(String code, String message) {
        ErrorType errorType = new ErrorType();
        errorType.setCode(code);
        errorType.setMessage(message);

        return errorType;
    }

    /** Verifica raspunsul de eroare construit de client si eroarea din context, cu prefixul de pe topic. */
    private void assertTechnicalError(EvaResponse result, String callType, String code, String message) {
        assertThat(result.getErrors().getError())
                .extracting(ErrorType::getCode, ErrorType::getMessage)
                .containsExactly(tuple(code, message));
        assertThat(ctx.getErrors())
                .extracting(Error::getErrorCode, Error::getErrorMessage)
                .containsExactly(tuple(code, "Error when executing the EVA external SOAP call " + callType + " " + message));
    }

    @Test
    void evaRequest_whenResponseHasNoErrors_shouldReturnItAndRegisterNothing() {
        EvaResponse response = new EvaResponse();
        when(evaPort.eva(request)).thenReturn(response);

        EvaResponse result = evaSoapClient.evaRequest(ctx, request);

        assertThat(result).isSameAs(response);
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void evaCompanyRequest_whenResponseHasNoErrors_shouldReturnItAndRegisterNothing() {
        EvaResponse response = new EvaResponse();
        when(evaPort.evaCompany(companyRequest)).thenReturn(response);

        EvaResponse result = evaSoapClient.evaCompanyRequest(ctx, companyRequest);

        assertThat(result).isSameAs(response);
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void evaRequest_whenResponseHasBusinessErrors_shouldRegisterEachError() {
        ErrorsType errors = new ErrorsType();
        errors.getError().add(errorType("E1", "Invalid client"));
        errors.getError().add(errorType("E2", "Limit exceeded"));
        EvaResponse response = new EvaResponse();
        response.setErrors(errors);
        when(evaPort.eva(request)).thenReturn(response);

        EvaResponse result = evaSoapClient.evaRequest(ctx, request);

        assertThat(result).isSameAs(response);
        assertThat(ctx.getErrors())
                .extracting(Error::getErrorCode, Error::getErrorMessage)
                .containsExactly(
                        tuple("E1", EVA_CALL + " returned error E1: Invalid client"),
                        tuple("E2", EVA_CALL + " returned error E2: Limit exceeded"));
    }

    @Test
    void evaCompanyRequest_whenResponseHasBusinessErrors_shouldRegisterThemWithCompanyCallType() {
        ErrorsType errors = new ErrorsType();
        errors.getError().add(errorType("E1", "Unknown company"));
        EvaResponse response = new EvaResponse();
        response.setErrors(errors);
        when(evaPort.evaCompany(companyRequest)).thenReturn(response);

        evaSoapClient.evaCompanyRequest(ctx, companyRequest);

        assertThat(ctx.getErrors())
                .extracting(Error::getErrorCode, Error::getErrorMessage)
                .containsExactly(tuple("E1", EVA_COMPANY_CALL + " returned error E1: Unknown company"));
    }

    @Test
    void evaRequest_whenErrorsElementIsEmpty_shouldRegisterNothing() {
        EvaResponse response = new EvaResponse();
        response.setErrors(new ErrorsType());
        when(evaPort.eva(request)).thenReturn(response);

        evaSoapClient.evaRequest(ctx, request);

        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void evaRequest_whenSoapFault_shouldReturnAndRegister502Error() {
        SOAPFault fault = mock(SOAPFault.class);
        when(fault.getFaultString()).thenReturn("Service unavailable");
        // Exceptia se creeaza inainte de when(...): constructorul ei apeleaza mock-ul fault, iar un apel pe alt mock
        // in mijlocul unui stubbing da UnfinishedStubbingException.
        SOAPFaultException soapFault = new SOAPFaultException(fault);
        when(evaPort.eva(request)).thenThrow(soapFault);

        EvaResponse result = evaSoapClient.evaRequest(ctx, request);

        String message = result.getErrors().getError().get(0).getMessage();
        assertThat(message).endsWith(": Service unavailable");
        assertTechnicalError(result, EVA_CALL, "502", message);
    }

    @Test
    void evaRequest_whenUnexpectedException_shouldReturnAndRegister555Error() {
        when(evaPort.eva(request)).thenThrow(new RuntimeException("Read timed out"));

        EvaResponse result = evaSoapClient.evaRequest(ctx, request);

        assertTechnicalError(result, EVA_CALL, "555", "Exception occurred for " + EVA_CALL + ": Read timed out");
    }

    @Test
    void evaCompanyRequest_whenResponseIsNull_shouldReturnAndRegister555Error() {
        when(evaPort.evaCompany(companyRequest)).thenReturn(null);

        EvaResponse result = evaSoapClient.evaCompanyRequest(ctx, companyRequest);

        assertTechnicalError(result, EVA_COMPANY_CALL, "555", "Empty response received for " + EVA_COMPANY_CALL);
    }

    @Test
    void evaRequest_whenResponseIsNull_shouldReturnAndRegister555Error() {
        when(evaPort.eva(request)).thenReturn(null);

        EvaResponse result = evaSoapClient.evaRequest(ctx, request);

        assertTechnicalError(result, EVA_CALL, "555", "Empty response received for " + EVA_CALL);
    }
}
