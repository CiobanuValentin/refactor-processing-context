// REFERINTA - test existent (cloud, bkrevaproxy), transcris din pozele din 02.12. Importurile nu erau vizibile.
package com.bnp.pf.transformation.evaproxy.service;

@ExtendWith(MockitoExtension.class)
class IntegrityCheckServiceTest {
    private static final String BUSINESS_KEY = "BK-001";
    @Mock
    private GeneralNullOrEmptyCheckService generalNullOrEmptyCheckService;
    @Mock
    private CollectError collectError;
    @Mock
    private ApplicationService applicationService;
    @Mock
    private MappingService mappingService;
    @Mock
    private OrchestrationMessage orchestrationMessage;

    @InjectMocks
    private IntegrityCheckService integrityCheckService;

    private Application application;
    private ProcessingContext processingContext;

    @BeforeEach
    void setUp() {
        application = ApplicationBuilder.createApplication();
        processingContext = new ProcessingContext();
        processingContext.setApplication(application);
        processingContext.setBusinessKey(BUSINESS_KEY);
    }

    private static Customer customer(String applicantType, LocalDateTime birthDate) {
        Customer customer = new Customer();
        customer.setApplicantType(applicantType);
        customer.setBirthDate(birthDate);
        return customer;
    }

    @Test
    void loanCheckProcess_whenLoanIsValid_shouldSaveApplicationThenCheckEva() {
        application.getLoan().setCustomers(List.of(customer(null, LocalDateTime.of(1990, 1, 1, 0, 0))));

        integrityCheckService.loanCheckProcess(processingContext, orchestrationMessage);

        ArgumentCaptor<String> applicationJson = ArgumentCaptor.forClass(String.class);
        InOrder inOrder = inOrder(applicationService, mappingService);
        inOrder.verify(applicationService).saveApplicationRequest(same(application), same(orchestrationMessage),
                applicationJson.capture(), same(processingContext));
        inOrder.verify(mappingService).checkEva(same(processingContext), same(application.getLoan()));
        assertThat(applicationJson.getValue()).isEqualTo(GsonInstance.createGson().toJson(application));
    }

    @Test
    void loanCheckProcess_whenNoCustomersAndNoCompanies_shouldSaveApplicationAndSkipWithoutErrors() {
        application.getLoan().setCustomers(List.of());
        application.getLoan().setCompanies(List.of());

        integrityCheckService.loanCheckProcess(processingContext, orchestrationMessage);

        verifyNoInteractions(mappingService, collectError);
        assertThat(mockingDetails(applicationService).getInvocations()).hasSize(1);
        assertThat(processingContext.getErrorMap()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenCustomerHasNoBirthDate_shouldRegister400ErrorAndNotCallEva() {
        application.getLoan().setCustomers(List.of(customer(null, null)));

        integrityCheckService.loanCheckProcess(processingContext, orchestrationMessage);

        verify(collectError).addError(same(processingContext), eq("400"), contains(BUSINESS_KEY));
        verify(collectError).addErrorSignal(same(processingContext), any());
        verifyNoInteractions(mappingService);
        assertThat(processingContext.getErrorMap().values())
                .singleElement().asString()
                .startsWith("Unable to process EVA data. Birth date is missing");
    }

    @Test
    void loanCheckProcess_whenCompanyPersonHasNoBirthDate_shouldStillCheckEva() {
        application.getLoan().setCustomers(List.of(customer(COMPANY_PERSON.getApplicant(), null)));

        integrityCheckService.loanCheckProcess(processingContext, orchestrationMessage);

        verify(mappingService).checkEva(same(processingContext), same(application.getLoan()));
        verifyNoInteractions(collectError);
        assertThat(processingContext.getErrorMap()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenLoanIsMissing_shouldReportLoanNotPresent() {
        application.setLoan(null);

        integrityCheckService.loanCheckProcess(processingContext, orchestrationMessage);

        verify(generalNullOrEmptyCheckService).loanNotPresent(processingContext);
        assertThat(mockingDetails(mappingService).getInvocations()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenSaveFails_shouldRegisterErrorAndStop() {
        RuntimeException dbError = new RuntimeException("db down");
        doThrow(dbError).when(applicationService).saveApplicationRequest(any(), any(), any(), any());

        integrityCheckService.loanCheckProcess(processingContext, orchestrationMessage);

        verify(collectError).addError(processingContext, dbError);
        verify(collectError).addErrorSignal(same(processingContext), any());
        verifyNoInteractions(mappingService, generalNullOrEmptyCheckService);
        assertThat(processingContext.getErrorMap().values())
                .singleElement().asString()
                .contains(BUSINESS_KEY, "db down");
    }

    @Test
    void loanCheckProcess_whenApplicationIsMissing_shouldDoNothing() {
        processingContext.setApplication(null);

        integrityCheckService.loanCheckProcess(processingContext, orchestrationMessage);

        verifyNoInteractions(applicationService, mappingService, collectError);
        assertThat(processingContext.getErrorMap()).isEmpty();
    }
}
