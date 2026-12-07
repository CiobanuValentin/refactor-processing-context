package com.bnpp.pf.transformation.dnbproxy.service;

import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.model.Company;
import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.model.ErrorType;
import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.model.RequestCompany;
import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.model.ResponseRoot;
import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.error.ErrorHandler;
import com.bnp.pf.transformation.commons.api.generalproxyobs.builder.gson.GsonInstance;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsCacheDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.CachingService;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.Loan;
import com.bnp.pf.transformation.commons.api.message.input.Organisation;
import com.bnpp.pf.transformation.dnbproxy.builder.ContextBuilder;
import com.bnpp.pf.transformation.dnbproxy.client.DnbRestExternalClient;
import com.bnpp.pf.transformation.dnbproxy.entity.CompanyCheckEntity;
import com.bnpp.pf.transformation.dnbproxy.entity.CompanyEventEntity;
import com.bnpp.pf.transformation.dnbproxy.repository.CompanyCheckRepository;
import com.bnpp.pf.transformation.dnbproxy.repository.CompanyEventRepository;
import com.google.gson.Gson;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import org.springframework.web.client.ResourceAccessException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Regulile din MappingService legacy, pe randuri Postgres si cache-ul din common.
 * ResponseRoot e mock cu deep stubs (clasele intermediare companyResponse / dunsresponse nu sunt construite aici);
 * Gson-ul e cel real, cu JSON-ul raspunsului fixat pentru mock.
 */
@ExtendWith(MockitoExtension.class)
class MappingServiceTest {
    private static final String BUSINESS_KEY = "123456";
    private static final String FLOW_ID = ContextBuilder.FLOW_ID;
    private static final String PRODUCER = ContextBuilder.PRODUCER;
    private static final String RESPONSE_JSON = "{\"companyResponse\":\"dnb\"}";

    @Mock(strictness = Mock.Strictness.LENIENT)
    private ModelMapper modelMapper;
    @Mock
    private CachingService cachingService;
    @Mock
    private DnbRestExternalClient dnbRestExternalClient;
    @Mock
    private CompanyCheckRepository companyCheckRepository;
    @Mock
    private CompanyEventRepository companyEventRepository;
    @Spy
    private Gson gson = GsonInstance.createGson();

    @InjectMocks
    private MappingService mappingService;

    private ProxyContext ctx;
    private Loan loan;

    @BeforeEach
    void setUp() {
        Application application = new Application();
        application.setBusinessKey(BUSINESS_KEY);
        ctx = ContextBuilder.context(application);
        loan = new Loan();
    }

    // =====================================================================================
    // Helpers
    // =====================================================================================
    private static Organisation organisation(String cocNumber) {
        Organisation organisation = new Organisation();
        organisation.setStatutoryName("Company " + cocNumber);
        organisation.setLegalRegistrationNumber(cocNumber);
        organisation.setCountryOfResidence("NL");
        return organisation;
    }

    /** Cererea DNB pe care o face MappingConfig (mock aici): registrul DNB_CCDP, cocNumber, countryCode. */
    private RequestCompany givenDnbRequestFor(Organisation organisation) {
        Company company = new Company();
        company.setCocNumber(organisation.getLegalRegistrationNumber());
        company.setCountryCode(organisation.getCountryOfResidence());
        RequestCompany request = new RequestCompany();
        request.setCompany(company);
        request.addRegistersItem("DNB_CCDP");
        when(modelMapper.map(same(organisation), eq(RequestCompany.class))).thenReturn(request);
        return request;
    }

    /** Raspuns valid: ccdpResponse si eventTriggerResponse prezente, fara erori pe root. */
    private ResponseRoot validResponse() {
        ResponseRoot root = mock(ResponseRoot.class, RETURNS_DEEP_STUBS);
        lenient().when(root.getErrors()).thenReturn(null);
        // lenient: gson e spy, iar toJson se cheama si cu alte argumente (cererea, ErrorHandler-ul)
        lenient().doReturn(RESPONSE_JSON).when(gson).toJson(root);
        return root;
    }

    /** dunsresponse fara ccdp / eventTrigger, cu erorile date. */
    private static ResponseRoot dunsErrors(ErrorType... errors) {
        ResponseRoot root = mock(ResponseRoot.class, RETURNS_DEEP_STUBS);
        lenient().when(root.getCompanyResponse().getDunsresponse().getCcdpResponse()).thenReturn(null);
        lenient().when(root.getCompanyResponse().getDunsresponse().getEventTriggerResponse()).thenReturn(null);
        when(root.getCompanyResponse().getDunsresponse().getErrors().getError()).thenReturn(List.of(errors));
        return root;
    }

    private static ErrorType errorType(String code, String message) {
        ErrorType errorType = new ErrorType();
        errorType.setCode(code);
        errorType.setMessage(message);
        return errorType;
    }

    private String errorHandlerJson(ErrorHandler errorHandler) {
        return gson.toJson(errorHandler);
    }

    private String noErrorsJson() {
        ErrorHandler errorHandler = new ErrorHandler();
        errorHandler.setErrors(new ArrayList<>());
        return errorHandlerJson(errorHandler);
    }

    private List<CompanyCheckEntity> savedChecks(int expected) {
        ArgumentCaptor<CompanyCheckEntity> saved = ArgumentCaptor.forClass(CompanyCheckEntity.class);
        verify(companyCheckRepository, times(expected)).save(saved.capture());
        return saved.getAllValues();
    }

    private List<CompanyEventEntity> savedEvents(int expected) {
        ArgumentCaptor<CompanyEventEntity> saved = ArgumentCaptor.forClass(CompanyEventEntity.class);
        verify(companyEventRepository, times(expected)).save(saved.capture());
        return saved.getAllValues();
    }

    // =====================================================================================
    // checkCompany (DNB)
    // =====================================================================================
    @Test
    void checkCompany_whenDnbReturnsCcdp_shouldSaveResponseAndCacheIt() {
        Organisation company = organisation("11111111");
        loan.setCompanies(List.of(company));
        RequestCompany request = givenDnbRequestFor(company);
        String requestJson = gson.toJson(request);
        ResponseRoot response = validResponse();
        when(dnbRestExternalClient.executeRequestDnB(same(request))).thenReturn(response);

        List<ErrorHandler> failed = mappingService.checkCompany(ctx, loan);

        assertThat(failed).isEmpty();
        verify(cachingService).saveProxyCache(PRODUCER, requestJson.hashCode(), requestJson, RESPONSE_JSON);
        CompanyCheckEntity saved = savedChecks(1).get(0);
        assertThat(saved.getBusinessKey()).isEqualTo(BUSINESS_KEY);
        assertThat(saved.getFlowId()).isEqualTo(FLOW_ID);
        assertThat(saved.getRequestCompanyJson()).isEqualTo(requestJson);
        assertThat(saved.getResponseRootJson()).isEqualTo(RESPONSE_JSON);
        assertThat(saved.getErrorHandlerJson()).isEqualTo(noErrorsJson());
        assertThat(saved.getCreation()).isNotNull();
        verifyNoInteractions(companyEventRepository);
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void checkCompany_whenDnbReturnsErrors_shouldSaveThemWithoutResponseReturnTheRowAndNotCache() {
        Organisation company = organisation("11111111");
        loan.setCompanies(List.of(company));
        RequestCompany request = givenDnbRequestFor(company);
        // construit inainte de when(...): dunsErrors stubbeaza un mock, nu poate sta in thenReturn (UnfinishedStubbing)
        ResponseRoot errors = dunsErrors(errorType("E001", "Company not found"), errorType("E002", "Invalid country"));
        when(dnbRestExternalClient.executeRequestDnB(same(request))).thenReturn(errors);

        List<ErrorHandler> failed = mappingService.checkCompany(ctx, loan);

        assertThat(failed).hasSize(1);
        assertThat(failed.get(0).getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("E001", "Company not found"), tuple("E002", "Invalid country"));
        verify(cachingService, never()).saveProxyCache(any(), anyInt(), any(), any());
        CompanyCheckEntity saved = savedChecks(1).get(0);
        assertThat(saved.getResponseRootJson()).isNull();
        assertThat(saved.getErrorHandlerJson()).isEqualTo(errorHandlerJson(failed.get(0)));
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void checkCompany_whenCallThrows_shouldSaveTheExceptionOnThatRowAndContinueWithNextCompany() {
        Organisation broken = organisation("11111111");
        Organisation working = organisation("22222222");
        loan.setCompanies(List.of(broken, working));
        RequestCompany brokenRequest = givenDnbRequestFor(broken);
        RequestCompany workingRequest = givenDnbRequestFor(working);
        ResourceAccessException exception = new ResourceAccessException("Read timed out");
        when(dnbRestExternalClient.executeRequestDnB(same(brokenRequest))).thenThrow(exception);
        ResponseRoot response = validResponse();
        when(dnbRestExternalClient.executeRequestDnB(same(workingRequest))).thenReturn(response);

        List<ErrorHandler> failed = mappingService.checkCompany(ctx, loan);

        ErrorHandler expected = new ErrorHandler();
        expected.setErrors(new ArrayList<>());
        expected.addError(exception);
        assertThat(failed).hasSize(1);
        assertThat(errorHandlerJson(failed.get(0))).isEqualTo(errorHandlerJson(expected));

        List<CompanyCheckEntity> saved = savedChecks(2);
        assertThat(saved.get(0).getResponseRootJson()).isNull();
        assertThat(saved.get(0).getErrorHandlerJson()).isEqualTo(errorHandlerJson(expected));
        assertThat(saved.get(1).getResponseRootJson()).isEqualTo(RESPONSE_JSON);
        assertThat(saved.get(1).getErrorHandlerJson()).isEqualTo(noErrorsJson());
        // calculat inainte de verify: gson e spy, iar un apel pe el intre matchere da InvalidUseOfMatchers
        String workingRequestJson = gson.toJson(workingRequest);
        verify(cachingService).saveProxyCache(eq(PRODUCER), anyInt(), eq(workingRequestJson), eq(RESPONSE_JSON));
    }

    @Test
    void checkCompany_whenDnbReturnsNothing_shouldSaveRowWithoutResponseOrErrorsLikeLegacy() {
        Organisation company = organisation("11111111");
        loan.setCompanies(List.of(company));
        RequestCompany request = givenDnbRequestFor(company);
        when(dnbRestExternalClient.executeRequestDnB(same(request))).thenReturn(null);

        List<ErrorHandler> failed = mappingService.checkCompany(ctx, loan);

        assertThat(failed).isEmpty();
        verify(cachingService, never()).saveProxyCache(any(), anyInt(), any(), any());
        CompanyCheckEntity saved = savedChecks(1).get(0);
        assertThat(saved.getResponseRootJson()).isNull();
        assertThat(saved.getErrorHandlerJson()).isEqualTo(noErrorsJson());
    }

    @Test
    void checkCompany_whenCcdpPresentButRootHasErrors_shouldSaveResponseButNotCacheIt() {
        Organisation company = organisation("11111111");
        loan.setCompanies(List.of(company));
        RequestCompany request = givenDnbRequestFor(company);
        ResponseRoot response = mock(ResponseRoot.class, RETURNS_DEEP_STUBS);
        when(response.getErrors().getError()).thenReturn(List.of(errorType("W01", "Partial data")));
        lenient().doReturn(RESPONSE_JSON).when(gson).toJson(response);
        when(dnbRestExternalClient.executeRequestDnB(same(request))).thenReturn(response);

        List<ErrorHandler> failed = mappingService.checkCompany(ctx, loan);

        assertThat(failed).isEmpty();
        verify(cachingService, never()).saveProxyCache(any(), anyInt(), any(), any());
        assertThat(savedChecks(1).get(0).getResponseRootJson()).isEqualTo(RESPONSE_JSON);
    }

    @Test
    void checkCompany_whenResponseIsCached_shouldSaveCachedResponseWithoutCallingDnb() {
        Organisation company = organisation("11111111");
        loan.setCompanies(List.of(company));
        RequestCompany request = givenDnbRequestFor(company);
        String requestJson = gson.toJson(request);
        LocalDate cachedDate = LocalDate.of(2026, 11, 20);
        GeneralProxyObsCacheDto cached = new GeneralProxyObsCacheDto();
        cached.setRequestHash(42);
        cached.setRequestText(requestJson);
        cached.setResponseText(RESPONSE_JSON);
        cached.setCreatedDate(cachedDate);
        when(cachingService.searchInCache(requestJson.hashCode())).thenReturn(Optional.of(cached));

        List<ErrorHandler> failed = mappingService.checkCompany(ctx, loan);

        assertThat(failed).isEmpty();
        verify(cachingService).updateModifiedDateAndModifiedBy(PRODUCER, 42);
        verify(cachingService, never()).saveProxyCache(any(), anyInt(), any(), any());
        verifyNoInteractions(dnbRestExternalClient);
        CompanyCheckEntity saved = savedChecks(1).get(0);
        assertThat(saved.getRequestCompanyJson()).isEqualTo(requestJson);
        assertThat(saved.getResponseRootJson()).isEqualTo(RESPONSE_JSON);
        assertThat(saved.getErrorHandlerJson()).isEqualTo(noErrorsJson());
        assertThat(saved.getCreation().toLocalDate()).isEqualTo(cachedDate);
    }

    @Test
    void checkCompany_whenCachedRequestBelongsToAnotherCompany_shouldIgnoreCacheAndCallDnb() {
        Organisation company = organisation("11111111");
        loan.setCompanies(List.of(company));
        RequestCompany request = givenDnbRequestFor(company);
        GeneralProxyObsCacheDto otherCompany = new GeneralProxyObsCacheDto();
        otherCompany.setRequestText("{\"company\":{\"cocNumber\":\"99999999\"}}");
        when(cachingService.searchInCache(anyInt())).thenReturn(Optional.of(otherCompany));
        ResponseRoot response = validResponse();
        when(dnbRestExternalClient.executeRequestDnB(same(request))).thenReturn(response);

        mappingService.checkCompany(ctx, loan);

        verify(cachingService, never()).updateModifiedDateAndModifiedBy(any(), anyInt());
        verify(dnbRestExternalClient).executeRequestDnB(same(request));
        assertThat(savedChecks(1).get(0).getResponseRootJson()).isEqualTo(RESPONSE_JSON);
    }

    // =====================================================================================
    // checkEventIndicator
    // =====================================================================================
    @Test
    void checkEventIndicator_shouldSendGbkvkRequestAndSaveEventTriggerResponse() {
        Organisation company = organisation("11111111");
        loan.setCompanies(List.of(company));
        ResponseRoot response = validResponse();
        when(dnbRestExternalClient.executeRequestDnB(any())).thenReturn(response);

        List<ErrorHandler> failed = mappingService.checkEventIndicator(ctx, loan);

        ArgumentCaptor<RequestCompany> request = ArgumentCaptor.forClass(RequestCompany.class);
        verify(dnbRestExternalClient).executeRequestDnB(request.capture());
        assertThat(request.getValue().getRegisters()).containsExactly("DNB_GBKVK");
        assertThat(request.getValue().getCompany().getCocNumber()).isEqualTo("11111111");
        assertThat(request.getValue().getCompany().getCountryCode()).isEqualTo("NL");
        verifyNoInteractions(modelMapper);

        assertThat(failed).isEmpty();
        String requestJson = gson.toJson(request.getValue());
        verify(cachingService).saveProxyCache(PRODUCER, requestJson.hashCode(), requestJson, RESPONSE_JSON);
        CompanyEventEntity saved = savedEvents(1).get(0);
        assertThat(saved.getBusinessKey()).isEqualTo(BUSINESS_KEY);
        assertThat(saved.getFlowId()).isEqualTo(FLOW_ID);
        assertThat(saved.getRequestCompanyJson()).isEqualTo(requestJson);
        assertThat(saved.getResponseRootJson()).isEqualTo(RESPONSE_JSON);
        assertThat(saved.getErrorHandlerJson()).isEqualTo(noErrorsJson());
        verifyNoInteractions(companyCheckRepository);
    }

    @Test
    void checkEventIndicator_whenOnlyCcdpPresent_shouldUseDunsErrorsNotTheCcdpResponse() {
        Organisation company = organisation("11111111");
        loan.setCompanies(List.of(company));
        ResponseRoot response = mock(ResponseRoot.class, RETURNS_DEEP_STUBS);
        when(response.getCompanyResponse().getDunsresponse().getEventTriggerResponse()).thenReturn(null);
        when(response.getCompanyResponse().getDunsresponse().getErrors().getError())
                .thenReturn(List.of(errorType("E100", "No events")));
        when(dnbRestExternalClient.executeRequestDnB(any())).thenReturn(response);

        List<ErrorHandler> failed = mappingService.checkEventIndicator(ctx, loan);

        assertThat(failed).hasSize(1);
        assertThat(failed.get(0).getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("E100", "No events"));
        verify(cachingService, never()).saveProxyCache(any(), anyInt(), any(), any());
        assertThat(savedEvents(1).get(0).getResponseRootJson()).isNull();
    }

    @Test
    void checkEventIndicator_whenOneCompanyFails_shouldReturnOnlyThatRow() {
        Organisation failing = organisation("11111111");
        Organisation working = organisation("22222222");
        loan.setCompanies(List.of(failing, working));
        ResponseRoot errors = dunsErrors(errorType("E100", "No events"));
        ResponseRoot response = validResponse();
        when(dnbRestExternalClient.executeRequestDnB(any())).thenReturn(errors, response);

        List<ErrorHandler> failed = mappingService.checkEventIndicator(ctx, loan);

        assertThat(failed).hasSize(1);
        List<CompanyEventEntity> saved = savedEvents(2);
        assertThat(saved.get(0).getErrorHandlerJson()).contains("E100", "No events");
        assertThat(saved.get(1).getErrorHandlerJson()).isEqualTo(noErrorsJson());
        assertThat(saved.get(1).getResponseRootJson()).isEqualTo(RESPONSE_JSON);
    }

    @Test
    void checkEventIndicator_whenNoCompanies_shouldDoNothing() {
        assertThat(mappingService.checkEventIndicator(ctx, loan)).isEmpty();

        verifyNoInteractions(dnbRestExternalClient, cachingService, companyEventRepository);
    }

    // =====================================================================================
    // fetch (GET-urile pentru rat)
    // =====================================================================================
    @Test
    void fetch_whenRowsExist_shouldReturnAllMappedDtosInRepositoryOrder() {
        CompanyCheckEntity newerCheck = new CompanyCheckEntity();
        CompanyCheckEntity olderCheck = new CompanyCheckEntity();
        CompanyEventEntity event = new CompanyEventEntity();
        GeneralProxyObsDto newerCheckDto = new GeneralProxyObsDto();
        GeneralProxyObsDto olderCheckDto = new GeneralProxyObsDto();
        GeneralProxyObsDto eventDto = new GeneralProxyObsDto();
        when(companyCheckRepository.findAllByBusinessKeyAndFlowIdOrderByCreationDesc(BUSINESS_KEY, FLOW_ID))
                .thenReturn(List.of(newerCheck, olderCheck));
        when(companyEventRepository.findAllByBusinessKeyAndFlowIdOrderByCreationDesc(BUSINESS_KEY, FLOW_ID))
                .thenReturn(List.of(event));
        when(modelMapper.map(same(newerCheck), eq(GeneralProxyObsDto.class))).thenReturn(newerCheckDto);
        when(modelMapper.map(same(olderCheck), eq(GeneralProxyObsDto.class))).thenReturn(olderCheckDto);
        when(modelMapper.map(same(event), eq(GeneralProxyObsDto.class))).thenReturn(eventDto);

        assertThat(mappingService.fetchCompanyChecks(BUSINESS_KEY, FLOW_ID)).containsExactly(newerCheckDto, olderCheckDto);
        assertThat(mappingService.fetchCompanyEvents(BUSINESS_KEY, FLOW_ID)).containsExactly(eventDto);
    }

    @Test
    void fetch_whenRowsMissing_shouldReturnEmptyLists() {
        when(companyCheckRepository.findAllByBusinessKeyAndFlowIdOrderByCreationDesc(BUSINESS_KEY, FLOW_ID))
                .thenReturn(List.of());
        when(companyEventRepository.findAllByBusinessKeyAndFlowIdOrderByCreationDesc(BUSINESS_KEY, FLOW_ID))
                .thenReturn(List.of());

        assertThat(mappingService.fetchCompanyChecks(BUSINESS_KEY, FLOW_ID)).isEmpty();
        assertThat(mappingService.fetchCompanyEvents(BUSINESS_KEY, FLOW_ID)).isEmpty();
        assertThat(mockingDetails(modelMapper).getInvocations()).isEmpty();
    }
}
