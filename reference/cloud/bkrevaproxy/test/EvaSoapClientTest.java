// REFERINTA - cod existent (cloud, bkrevaproxy, branch feature/proxy-refactorization-2.0), transcris din pozele din 02.12.
// Nu se compileaza si poate contine erori de transcriere. Importurile nu erau vizibile.
// Folderul src/test/java/com/bnp/pf/transformation/evaproxy/: builder/ApplicationBuilder, client/EvaSoapClientTest,
// controller/{BkrEvaControllerTest, ProxyListenerTest}, service/{IntegrityCheckServiceTest, MappingServiceTest}.
package com.bnp.pf.transformation.evaproxy.client;

@ExtendWith(MockitoExtension.class)
class EvaSoapClientTest {
    private static final String TECHNICAL_ERROR_PREFIX = "Error when executing the EVA external SOAP call evaCall ";

    @Mock
    private CollectError collectError;
    @Mock
    private EVAPort evaPort;

    @InjectMocks
    private EvaSoapClient evaSoapClient;

    private ProcessingContext processingContext;
    private EvaRequest evaRequest;
    private int initialIndex;

    @BeforeEach
    void setUp() {
        processingContext = new ProcessingContext();
        evaRequest = new EvaRequest();
        initialIndex = processingContext.getIndex().get();
    }

    private static ErrorType errorType(String code, String message) {
        ErrorType errorType = new ErrorType();
        errorType.setCode(code);
        errorType.setMessage(message);

        return errorType;
    }

    private String registeredTechnicalMessage(String code) {
        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(collectError).addError(same(processingContext), eq(code), message.capture());
        verify(collectError).addErrorSignal(same(processingContext), any());

        return message.getValue();
    }

    @Test
    void evaRequest_whenResponseHasNoErrors_shouldReturnItAndRegisterNothing() {
        EvaResponse evaResponse = new EvaResponse();
        evaResponse.setErrors(new ErrorsType());
        when(evaPort.eva(evaRequest)).thenReturn(evaResponse);

        EvaResponse result = evaSoapClient.evaRequest(processingContext, evaRequest);

        verifyNoInteractions(collectError);
        assertThat(processingContext.getErrorMap()).isEmpty();
        assertThat(result).isSameAs(evaResponse);
    }

    @Test
    void evaCompanyRequest_whenResponseHasBusinessErrors_shouldRegisterEachErrorAndOneSignal() {
        EvaCompanyRequest evaCompanyRequest = new EvaCompanyRequest();

        ErrorsType errors = new ErrorsType();
        errors.getError().add(errorType("E1", "Unknown company"));
        errors.getError().add(errorType("E2", "Invalid COC"));

        EvaResponse evaResponse = new EvaResponse();
        evaResponse.setErrors(errors);
        when(evaPort.evaCompany(evaCompanyRequest)).thenReturn(evaResponse);

        EvaResponse result = evaSoapClient.evaCompanyRequest(processingContext, evaCompanyRequest);

        verify(collectError).addError(processingContext, "E1", "Unknown company");
        verify(collectError).addError(processingContext, "E2", "Invalid COC");
        verify(collectError).addErrorSignal(same(processingContext), any());

        assertThat(result).isSameAs(evaResponse);
        assertThat(processingContext.getErrorMap()).containsOnly(
                entry(ERROR_MESSAGE + initialIndex, "evaCompanyCall returned error E1: Unknown company"),
                entry(ERROR_MESSAGE + (initialIndex + 1), "evaCompanyCall returned error E2: Invalid COC"));
    }

    @Test
    void evaRequest_whenSoapFault_shouldReturnAndRegister502Error() {
        SOAPFault fault = mock(SOAPFault.class);
        when(fault.getFaultString()).thenReturn("Service unavailable");
        SOAPFaultException soapFault = new SOAPFaultException(fault);
        when(evaPort.eva(evaRequest)).thenThrow(soapFault);

        EvaResponse result = evaSoapClient.evaRequest(processingContext, evaRequest);

        String mesasge = registeredTechnicalMessage("502");
        assertThat(mesasge).endsWith(": Service unavailable");
        assertThat(processingContext.getErrorMap())
                .containsOnly(entry(ERROR_MESSAGE + initialIndex, TECHNICAL_ERROR_PREFIX + mesasge));
        assertThat(result.getErrors().getError())
                .extracting(ErrorType::getCode, ErrorType::getMessage)
                .containsExactly(tuple("502", mesasge));
    }

    @Test
    void evaRequest_whenUnexpectedException_shouldReturnAndRegister555Error() {
        when(evaPort.eva(evaRequest)).thenThrow(new RuntimeException("Read timed out"));
        EvaResponse result = evaSoapClient.evaRequest(processingContext, evaRequest);

        String message = registeredTechnicalMessage("555");
        assertThat(message).isEqualTo("Exception occurred for evaCall: Read timed out");
        /* ...aceleasi verificari pe errorMap si result ca mai sus, cu 555 */
    }

    @Test
    void evaRequest_WhenResponseIsNull_shouldReturnAndRegister555Error() {
        when(evaPort.eva(evaRequest)).thenReturn(null);
        EvaResponse result = evaSoapClient.evaRequest(processingContext, evaRequest);

        String message = registeredTechnicalMessage("555");
        assertThat(message).isEqualTo("Empty response received for evaCall");
        /* ...aceleasi verificari pe errorMap si result ca mai sus, cu 555 */
    }
}
