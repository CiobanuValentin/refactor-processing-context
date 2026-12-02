package com.bnp.pf.transformation.evaproxy.service;

import static com.bnp.pf.transformation.commons.api.model.ApplicantType.COMPANY_PERSON;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;

import com.google.gson.Gson;

// TODO: importurile pentru ApplicantType, Customer, Organisation, Error, ErrorHandler, CachingService si
// GeneralProxyObsCacheDto sunt presupuse - pastreaza-le pe cele din testul actual.
import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.error.ErrorHandler;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsCacheDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.CachingService;
import com.bnp.pf.transformation.commons.api.message.input.Loan;
import com.bnp.pf.transformation.commons.api.model.Customer;
import com.bnp.pf.transformation.commons.api.model.Organisation;
import com.bnp.pf.transformation.evaproxy.builder.ContextBuilder;
import com.bnp.pf.transformation.evaproxy.client.EvaSoapClient;
import com.bnp.pf.transformation.evaproxy.entity.CheckEvaCompanyEntity;
import com.bnp.pf.transformation.evaproxy.entity.CheckEvaEntity;
import com.bnp.pf.transformation.evaproxy.repository.CheckEvaCompanyRepository;
import com.bnp.pf.transformation.evaproxy.repository.CheckEvaRepository;
import com.bnp.pf.transformation.evaproxy.utils.BuildDTOsUtility;

import urn.bkr.wsdl.bkr.ErrorType;
import urn.bkr.wsdl.bkr.ErrorsType;
import urn.bkr.wsdl.eva.EvaCompanyRequest;
import urn.bkr.wsdl.eva.EvaRequest;
import urn.bkr.wsdl.eva.EvaResponse;

/**
 * Testele checkEva sunt cele existente (pozele din 02.12), cu ProxyContext in loc de ProcessingContext: business key
 * din aplicatie, flowId si producer din mesaj. Testele de fetch sunt rescrise pentru liste. In plus: fara clienti si
 * fara companii.
 */
@ExtendWith(MockitoExtension.class)
class MappingServiceTest {
    private static final String BUSINESS_KEY = "BK-001";
    private static final String FLOW_ID = ContextBuilder.FLOW_ID;
    private static final String PRODUCER = ContextBuilder.PRODUCER;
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

    private ProxyContext ctx;
    private Loan loan;

    @BeforeEach
    void setUp() {
        ctx = ContextBuilder.context(ContextBuilder.application(BUSINESS_KEY));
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
    void checkEva_whenNoCustomersAndNoCompanies_shouldDoNothing() {
        mappingService.checkEva(ctx, loan);

        assertThat(mockingDetails(buildDTOsUtility).getInvocations()).isEmpty();
        assertThat(mockingDetails(evaSoapClient).getInvocations()).isEmpty();
    }

    @Test
    void checkEva_shouldSkipCompanyPersonsAndCustomersWithoutBirthDate() {
        Customer companyPerson = new Customer();
        companyPerson.setApplicantType(COMPANY_PERSON.getApplicant());
        loan.setCustomers(List.of(companyPerson, new Customer()));

        mappingService.checkEva(ctx, loan);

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
        when(evaSoapClient.evaRequest(same(ctx), same(passingRequest))).thenReturn(new EvaResponse());
        when(evaSoapClient.evaRequest(same(ctx), same(failingRequest))).thenReturn(soapErrorResponse());

        mappingService.checkEva(ctx, loan);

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

    @Test
    void checkEva_whenCompaniesCallEva_shouldCacheOnlySuccessfulResponsesAndSaveEachWithItsOwnErrors() {
        Organisation passing = new Organisation();
        Organisation failing = new Organisation();
        loan.setCompanies(List.of(passing, failing));
        EvaCompanyRequest passingRequest = new EvaCompanyRequest();
        EvaCompanyRequest failingRequest = new EvaCompanyRequest();
        when(buildDTOsUtility.createEvaCompanyRequest(same(passing))).thenReturn(passingRequest);
        when(buildDTOsUtility.createEvaCompanyRequest(same(failing))).thenReturn(failingRequest);
        when(evaSoapClient.evaCompanyRequest(same(ctx), same(passingRequest))).thenReturn(new EvaResponse());
        when(evaSoapClient.evaCompanyRequest(same(ctx), same(failingRequest))).thenReturn(soapErrorResponse());

        mappingService.checkEva(ctx, loan);

        ArgumentCaptor<ErrorHandler> savedErrors = ArgumentCaptor.forClass(ErrorHandler.class);
        verify(buildDTOsUtility, times(2)).createCheckEvaCompanyDto(eq(BUSINESS_KEY), eq(FLOW_ID),
                any(), anyString(), savedErrors.capture(), any(LocalDate.class), same(gson));
        verify(checkEvaCompanyRepository, times(2)).save(any());
        verify(cachingService).saveProxyCache(eq(PRODUCER), anyInt(), anyString(), anyString());
        assertThat(savedErrors.getAllValues().get(0).getErrors()).isEmpty();
        assertThat(savedErrors.getAllValues().get(1).getErrors())
                .usingRecursiveFieldByFieldElementComparator()
                .containsExactly(SOAP_ERROR);
    }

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

        mappingService.checkEva(ctx, loan);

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
        when(evaSoapClient.evaRequest(ctx, evaRequest)).thenReturn(new EvaResponse());

        mappingService.checkEva(ctx, loan);

        verify(cachingService, never()).updateModifiedDateAndModifiedBy(any(), anyInt());
        assertThat(mockingDetails(evaSoapClient).getInvocations()).hasSize(1);
    }

    @Test
    void fetch_whenEntitiesExist_shouldReturnOneDtoPerEntity_newestFirst() {
        CheckEvaEntity latestPerson = new CheckEvaEntity();
        CheckEvaEntity olderPerson = new CheckEvaEntity();
        CheckEvaCompanyEntity companyEntity = new CheckEvaCompanyEntity();
        GeneralProxyObsDto latestPersonDto = new GeneralProxyObsDto();
        GeneralProxyObsDto olderPersonDto = new GeneralProxyObsDto();
        GeneralProxyObsDto companyDto = new GeneralProxyObsDto();

        when(checkEvaRepository.findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(BUSINESS_KEY, FLOW_ID))
                .thenReturn(List.of(latestPerson, olderPerson));
        when(checkEvaCompanyRepository.findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(BUSINESS_KEY, FLOW_ID))
                .thenReturn(List.of(companyEntity));
        when(modelMapper.map(same(latestPerson), eq(GeneralProxyObsDto.class))).thenReturn(latestPersonDto);
        when(modelMapper.map(same(olderPerson), eq(GeneralProxyObsDto.class))).thenReturn(olderPersonDto);
        when(modelMapper.map(same(companyEntity), eq(GeneralProxyObsDto.class))).thenReturn(companyDto);

        assertThat(mappingService.fetchCheckEvaPersons(BUSINESS_KEY, FLOW_ID))
                .usingElementComparator((a, b) -> a == b ? 0 : 1)
                .containsExactly(latestPersonDto, olderPersonDto);
        assertThat(mappingService.fetchCheckEvaCompanies(BUSINESS_KEY, FLOW_ID))
                .usingElementComparator((a, b) -> a == b ? 0 : 1)
                .containsExactly(companyDto);
    }

    @Test
    void fetch_whenEntitiesMissing_shouldReturnEmptyLists() {
        assertThat(mappingService.fetchCheckEvaPersons(BUSINESS_KEY, FLOW_ID)).isEmpty();
        assertThat(mappingService.fetchCheckEvaCompanies(BUSINESS_KEY, FLOW_ID)).isEmpty();
        assertThat(mockingDetails(modelMapper).getInvocations()).isEmpty();
    }
}
