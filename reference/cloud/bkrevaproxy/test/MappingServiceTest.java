// REFERINTA - test existent (cloud, bkrevaproxy), transcris din pozele din 02.12. Importurile nu erau vizibile.
package com.bnp.pf.transformation.evaproxy.service;

@ExtendWith(MockitoExtension.class)
class MappingServiceTest {
    private static final String BUSINESS_KEY = "BK-001";
    private static final String FLOW_ID = "FLOW-001";
    private static final String PRODUCER = "producer-test";
    private static final Error SOAP_ERROR = new Error("502", "SOAP Down");

    @Mock
    private CheckEvaCompanyRepository checkEvaCompanyRepository;
    @Mock
    private CheckEvaRepository checkEvaRepository;
    @Mock
    private CachingService cachingService;
    @Mock
    private ModelMapper modelMapper;
    @Mock
    private BuildDTOsUtility buildDTOsUtility;
    @Mock
    private EvaSoapClient evaSoapClient;
    @Spy
    private Gson gson = new Gson();

    @InjectMocks
    private MappingService mappingService;

    private ProcessingContext processingContext;
    private Loan loan;

    @BeforeEach
    void setUp() {
        processingContext = new ProcessingContext();
        processingContext.setBusinessKey(BUSINESS_KEY);
        processingContext.setFlowId(FLOW_ID);
        processingContext.setProducer(PRODUCER);
        loan = new Loan();
    }

    private static Customer customerWithBirthDate() {
        Customer customer = new Customer();
        customer.setBirthDate(LocalDateTime.of(1990, 1, 1, 0, 0));
        return customer;
    }

    private static EvaResponse soapErrorResponse() {
        ErrorType errorType = new ErrorType();
        errorType.setCode("502");
        errorType.setMessage("SOAP Down");

        ErrorsType errorsType = new ErrorsType();
        errorsType.getError().add(errorType);

        EvaResponse evaResponse = new EvaResponse();
        evaResponse.setErrors(errorsType);

        return evaResponse;
    }

    @Test
    void checkEva_shouldSkipCompanyPersonsAndCustomersWithoutBirthDate() {
        Customer companyPerson = new Customer();
        companyPerson.setApplicantType(COMPANY_PERSON.getApplicant());
        loan.setCustomers(List.of(companyPerson, new Customer()));

        mappingService.checkEva(processingContext, loan);

        assertThat(mockingDetails(buildDTOsUtility).getInvocations()).isEmpty();
    }

    @Test
    void checkEva_whenCustomersCallEva_shouldCacheOnlySuccessfulResponsesAndSaveEachWithItsOwnErrors() {
        Customer passing = customerWithBirthDate();
        Customer failing = customerWithBirthDate();
        loan.setCustomers(List.of(passing, failing));
        EvaRequest passingRequest = new EvaRequest();
        EvaRequest failingRequest = new EvaRequest();
        when(buildDTOsUtility.createEvaRequest(same(passing))).thenReturn(passingRequest);
        when(buildDTOsUtility.createEvaRequest(same(failing))).thenReturn(failingRequest);
        when(evaSoapClient.evaRequest(same(processingContext), same(passingRequest))).thenReturn(new EvaResponse());
        when(evaSoapClient.evaRequest(same(processingContext), same(failingRequest))).thenReturn(soapErrorResponse());

        mappingService.checkEva(processingContext, loan);

        ArgumentCaptor<ErrorHandler> savedErrors = ArgumentCaptor.forClass(ErrorHandler.class);
        verify(buildDTOsUtility, times(2)).createCheckEvaDto(eq(BUSINESS_KEY), eq(FLOW_ID), any(),
                anyString(), savedErrors.capture(), any(LocalDate.class), same(gson));
        verify(checkEvaRepository, times(2)).save(any());
        verify(cachingService).saveProxyCache(eq(PRODUCER), anyInt(), anyString(), anyString());
        assertThat(savedErrors.getAllValues().get(0).getErrors()).isEmpty();
        assertThat(savedErrors.getAllValues().get(1).getErrors())
                .usingRecursiveFieldByFieldElementComparator()
                .containsExactly(SOAP_ERROR);
    }

    // checkEva_whenCompaniesCallEva_shouldCacheOnlySuccessfulResponsesAndSaveEachWithItsOwnErrors: identic, cu
    // Organisation, createEvaCompanyRequest, evaCompanyRequest, createCheckEvaCompanyDto, checkEvaCompanyRepository.

    @Test
    void checkEva_whenResponsesAreCached_shouldSaveCachedResponsesWithoutCallingEva() {
        Customer customer = customerWithBirthDate();
        Organisation company = new Organisation();
        loan.setCustomers(List.of(customer));
        loan.setCompanies(List.of(company));
        EvaRequest evaRequest = new EvaRequest();
        EvaCompanyRequest evaCompanyRequest = new EvaCompanyRequest();
        when(buildDTOsUtility.createEvaRequest(customer)).thenReturn(evaRequest);
        when(buildDTOsUtility.createEvaCompanyRequest(company)).thenReturn(evaCompanyRequest);

        LocalDate cachedDate = LocalDate.of(2026, 1, 10);
        GeneralProxyObsCacheDto cached = new GeneralProxyObsCacheDto();
        cached.setRequestText("{}");
        cached.setRequestHash(42);
        cached.setResponseText("{\"cached\":true}");
        cached.setCreatedDate(cachedDate);
        when(cachingService.searchInCache("{}".hashCode())).thenReturn(Optional.of(cached));

        mappingService.checkEva(processingContext, loan);

        verify(cachingService, times(2)).updateModifiedDateAndModifiedBy(PRODUCER, 42);
        verify(buildDTOsUtility).createCheckEvaDto(eq(BUSINESS_KEY), eq(FLOW_ID), same(evaRequest),
                eq("{\"cached\":true}"), any(), eq(cachedDate), same(gson));
        verify(buildDTOsUtility).createCheckEvaCompanyDto(eq(BUSINESS_KEY), eq(FLOW_ID), same(evaCompanyRequest),
                eq("{\"cached\":true}"), any(), eq(cachedDate), same(gson));
        assertThat(mockingDetails(evaSoapClient).getInvocations()).isEmpty();
    }

    @Test
    void checkEva_whenCachedRequestBelongsToAnotherClient_shouldIgnoreCacheAndCallEva() {
        Customer customer = customerWithBirthDate();
        loan.setCustomers(List.of(customer));
        EvaRequest evaRequest = new EvaRequest();
        when(buildDTOsUtility.createEvaRequest(customer)).thenReturn(evaRequest);
        GeneralProxyObsCacheDto otherClient = mock(GeneralProxyObsCacheDto.class);
        when(otherClient.getRequestText()).thenReturn("{\"another\":\"client\"}");
        when(cachingService.searchInCache(anyInt())).thenReturn(Optional.of(otherClient));
        when(evaSoapClient.evaRequest(processingContext, evaRequest)).thenReturn(new EvaResponse());

        mappingService.checkEva(processingContext, loan);

        verify(cachingService, never()).updateModifiedDateAndModifiedBy(any(), anyInt());
        assertThat(mockingDetails(evaSoapClient).getInvocations()).hasSize(1);
    }

    @Test
    void fetch_whenEntitiesExist_shouldReturnMappedDtos() {
        CheckEvaEntity personEntity = new CheckEvaEntity();
        CheckEvaCompanyEntity companyEntity = new CheckEvaCompanyEntity();
        GeneralProxyObsDto personDto = new GeneralProxyObsDto();
        GeneralProxyObsDto companyDto = new GeneralProxyObsDto();

        when(checkEvaRepository.findTopByBusinessKeyAndFlowIdOrderByCreatedDateDesc(BUSINESS_KEY, FLOW_ID))
                .thenReturn(Optional.of(personEntity));
        when(checkEvaCompanyRepository.findTopByBusinessKeyAndFlowIdOrderByCreatedDateDesc(BUSINESS_KEY, FLOW_ID))
                .thenReturn(Optional.of(companyEntity));
        when(modelMapper.map(personEntity, GeneralProxyObsDto.class)).thenReturn(personDto);
        when(modelMapper.map(companyEntity, GeneralProxyObsDto.class)).thenReturn(companyDto);

        assertThat(mappingService.fetchCheckEvaPerson(BUSINESS_KEY, FLOW_ID)).isSameAs(personDto);
        assertThat(mappingService.fetchCheckEvaCompany(BUSINESS_KEY, FLOW_ID)).isSameAs(companyDto);
    }

    @Test
    void fetch_whenEntitiesMissing_shouldReturnEmptyDto() {
        assertThat(mappingService.fetchCheckEvaPerson(BUSINESS_KEY, FLOW_ID))
                .usingRecursiveComparison().isEqualTo(new GeneralProxyObsDto());
        assertThat(mappingService.fetchCheckEvaCompany(BUSINESS_KEY, FLOW_ID))
                .usingRecursiveComparison().isEqualTo(new GeneralProxyObsDto());
    }
}
