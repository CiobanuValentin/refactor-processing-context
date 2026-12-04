package com.bnp.pf.transformation.scalproxy.service;

import com.bnp.pf.scalproxy.client.model.*;
import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.error.ErrorHandler;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsCacheDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.CachingService;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.Customer;
import com.bnp.pf.transformation.commons.api.message.input.Loan;
import com.bnp.pf.transformation.commons.api.message.input.Organisation;
import com.bnp.pf.transformation.scalproxy.builder.ContextBuilder;
import com.bnp.pf.transformation.scalproxy.client.ScalRestExternalClient;
import com.bnp.pf.transformation.scalproxy.config.gson.GsonConfig;
import com.bnp.pf.transformation.scalproxy.entity.CheckEntity;
import com.bnp.pf.transformation.scalproxy.entity.CheckPersonEntity;
import com.bnp.pf.transformation.scalproxy.entity.CheckPersonInitialEntity;
import com.bnp.pf.transformation.scalproxy.exception.ScalApiException;
import com.bnp.pf.transformation.scalproxy.repository.CheckEntityRepository;
import com.bnp.pf.transformation.scalproxy.repository.CheckPersonInitialRepository;
import com.bnp.pf.transformation.scalproxy.repository.CheckPersonRepository;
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

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.*;

/**
 * Testele checkScalProcess sunt cele existente, cu ProxyContext in loc de ProcessingContext: business key din aplicatie,
 * flowId si producer din mesaj. Erorile se citesc din ctx.getErrors() (inainte: verify pe collectError + errorMap).
 * Testele de fetch sunt rescrise pentru liste.
 */
@ExtendWith(MockitoExtension.class)
class MappingServiceTest {
    private static final String BUSINESS_KEY = "BK-001";
    private static final String FLOW_ID = ContextBuilder.FLOW_ID;
    private static final String PRODUCER = ContextBuilder.PRODUCER;
    private static final String EMPTY_RESPONSE = "SCAL External API call returned an error or empty response";

    @Mock(strictness = Mock.Strictness.LENIENT)
    private ModelMapper modelMapper;
    @Mock
    private CachingService cachingService;
    @Mock
    private ScalRestExternalClient scalRestExternalClient;
    @Mock
    private CheckPersonRepository checkPersonRepository;
    @Mock
    private CheckPersonInitialRepository checkPersonInitialRepository;
    @Mock
    private CheckEntityRepository checkEntityRepository;
    @Spy
    private Gson gson = new GsonConfig().createGson();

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
    private EntityDto givenEntityFor(Organisation organisation) {
        EntityDto entity = new EntityDto();
        when(modelMapper.map(same(organisation), eq(EntityDto.class))).thenReturn(entity);
        return entity;
    }

    private <T> List<GeneralProxyObsDto> savedFor(Class<T> entityClass, int expectedSaves) {
        ArgumentCaptor<GeneralProxyObsDto> saved = ArgumentCaptor.forClass(GeneralProxyObsDto.class);
        verify(modelMapper, times(expectedSaves)).map(saved.capture(), eq(entityClass));
        return saved.getAllValues();
    }

    private String noErrorsJson() {
        ErrorHandler errorHandler = new ErrorHandler();
        errorHandler.setErrors(new ArrayList<>());
        return gson.toJson(errorHandler);
    }

    // =====================================================================================
    // Tests
    // =====================================================================================
    @Test
    void checkScalProcess_whenEntityCheckSucceeds_shouldCacheAndSaveResponseWithoutErrors() {
        Organisation organisation = new Organisation();
        loan.setCompanies(List.of(organisation));
        EntityDto entity = givenEntityFor(organisation);
        CheckResultDto response = new CheckResultDto();
        String requestJson = gson.toJson(entity);
        String responseJson = gson.toJson(response);
        when(scalRestExternalClient.checkEntity(same(entity))).thenReturn(response);

        mappingService.checkScalProcess(ctx, loan);

        GeneralProxyObsDto saved = savedFor(CheckEntity.class, 1).get(0);
        verify(cachingService).saveProxyCache(PRODUCER, requestJson.hashCode(), requestJson, responseJson);
        verify(checkEntityRepository).save(any());
        assertThat(ctx.getErrors()).isEmpty();
        assertThat(saved.getBusinessKey()).isEqualTo(BUSINESS_KEY);
        assertThat(saved.getFlowId()).isEqualTo(FLOW_ID);
        assertThat(saved.getResponseEntityJson()).isEqualTo(responseJson);
        assertThat(saved.getErrorHandlerJson()).isEqualTo(noErrorsJson());
    }

    @Test
    void checkScalProcess_whenPersonCheckFails_shouldSaveErrorOnlyOnThatCheckAndStillCheckOtherCustomers() {
        Customer withFirstName = new Customer();
        withFirstName.setFirstName("John");
        Customer withoutFirstName = new Customer();
        loan.setCustomers(List.of(withFirstName, withoutFirstName));
        PersonDto person = new PersonDto();
        PersonInitialDto personInitial = new PersonInitialDto();
        when(modelMapper.map(same(withFirstName), eq(PersonDto.class))).thenReturn(person);
        when(modelMapper.map(same(withoutFirstName), eq(PersonInitialDto.class))).thenReturn(personInitial);
        when(scalRestExternalClient.checkPerson(any(CheckPersonQueryDto.class)))
                .thenThrow(new ScalApiException(400, "Invalid person", null));
        when(scalRestExternalClient.checkPersonInitial(any(CheckPersonInitialQueryDto.class)))
                .thenReturn(new CheckResultDto());

        mappingService.checkScalProcess(ctx, loan);

        ArgumentCaptor<CheckPersonQueryDto> personQuery = ArgumentCaptor.forClass(CheckPersonQueryDto.class);
        ArgumentCaptor<CheckPersonInitialQueryDto> initialQuery = ArgumentCaptor.forClass(CheckPersonInitialQueryDto.class);
        verify(scalRestExternalClient).checkPerson(personQuery.capture());
        verify(scalRestExternalClient).checkPersonInitial(initialQuery.capture());
        verify(cachingService).saveProxyCache(eq(PRODUCER), anyInt(), anyString(), anyString());
        assertThat(personQuery.getValue().getPerson1()).isSameAs(person);
        assertThat(initialQuery.getValue().getPerson1()).isSameAs(personInitial);
        assertThat(ctx.getErrors())
                .extracting(Error::getErrorCode, Error::getErrorMessage)
                .containsExactly(tuple("502", "Invalid person"));
        assertThat(savedFor(CheckPersonEntity.class, 1).get(0).getErrorHandlerJson()).contains("502", "Invalid person");
        assertThat(savedFor(CheckPersonInitialEntity.class, 1).get(0).getErrorHandlerJson()).isEqualTo(noErrorsJson());
    }

    @Test
    void checkScalProcess_whenScalReturnsNothingOrCallBreaks_shouldRegister502And555ErrorsAndNotCache() {
        Organisation emptyResponse = new Organisation();
        Organisation brokenCall = new Organisation();
        loan.setCompanies(List.of(emptyResponse, brokenCall));
        EntityDto emptyResponseEntity = givenEntityFor(emptyResponse);
        EntityDto brokenCallEntity = givenEntityFor(brokenCall);
        when(scalRestExternalClient.checkEntity(same(emptyResponseEntity))).thenReturn(null);
        when(scalRestExternalClient.checkEntity(same(brokenCallEntity))).thenThrow(new RuntimeException("Read timed out"));

        mappingService.checkScalProcess(ctx, loan);

        List<GeneralProxyObsDto> saved = savedFor(CheckEntity.class, 2);
        verify(cachingService, never()).saveProxyCache(any(), anyInt(), any(), any());
        assertThat(ctx.getErrors())
                .extracting(Error::getErrorCode, Error::getErrorMessage)
                .containsExactly(tuple("502", EMPTY_RESPONSE), tuple("555", "Read timed out"));
        assertThat(saved.get(0).getErrorHandlerJson()).contains("502").doesNotContain("Read timed out");
        assertThat(saved.get(1).getErrorHandlerJson()).contains("555", "Read timed out").doesNotContain(EMPTY_RESPONSE);
    }

    @Test
    void checkScalProcess_whenResponseIsCached_shouldSaveCachedResponseWithoutCallingScal() {
        Organisation organisation = new Organisation();
        loan.setCompanies(List.of(organisation));
        EntityDto entity = givenEntityFor(organisation);
        String requestJson = gson.toJson(entity);
        LocalDate cachedDate = LocalDate.of(2026, 1, 10);
        GeneralProxyObsCacheDto cached = new GeneralProxyObsCacheDto();
        cached.setRequestHash(42);
        cached.setRequestText(requestJson);
        cached.setResponseText("{\"cached\":true}");
        cached.setCreatedDate(cachedDate);
        when(cachingService.searchInCache(requestJson.hashCode())).thenReturn(Optional.of(cached));

        mappingService.checkScalProcess(ctx, loan);

        GeneralProxyObsDto saved = savedFor(CheckEntity.class, 1).get(0);
        verify(cachingService).updateModifiedDateAndModifiedBy(PRODUCER, 42);
        verifyNoInteractions(scalRestExternalClient);
        assertThat(ctx.getErrors()).isEmpty();
        assertThat(saved.getResponseEntityJson()).isEqualTo("{\"cached\":true}");
        assertThat(saved.getErrorHandlerJson()).isEqualTo(noErrorsJson());
        assertThat(saved.getCreation().toLocalDate()).isEqualTo(cachedDate);
    }

    @Test
    void checkScalProcess_whenCachedRequestBelongsToAnotherClient_shouldIgnoreCacheAndCallScal() {
        Customer customer = new Customer();
        loan.setCustomers(List.of(customer));
        when(modelMapper.map(same(customer), eq(PersonInitialDto.class))).thenReturn(new PersonInitialDto());
        GeneralProxyObsCacheDto otherClient = new GeneralProxyObsCacheDto();
        otherClient.setRequestText("{\"another\":\"client\"}");
        when(cachingService.searchInCache(anyInt())).thenReturn(Optional.of(otherClient));
        when(scalRestExternalClient.checkPersonInitial(any(CheckPersonInitialQueryDto.class)))
                .thenReturn(new CheckResultDto());

        mappingService.checkScalProcess(ctx, loan);

        verify(cachingService, never()).updateModifiedDateAndModifiedBy(any(), anyInt());
        assertThat(mockingDetails(scalRestExternalClient).getInvocations()).hasSize(1);
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void checkScalProcess_whenLoanHasNoCompaniesOrCustomers_shouldDoNothing() {
        mappingService.checkScalProcess(ctx, loan);

        verifyNoInteractions(scalRestExternalClient, cachingService);
        assertThat(mockingDetails(modelMapper).getInvocations()).isEmpty();
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void fetch_whenEntitiesExist_shouldReturnAllMappedDtosInRepositoryOrder() {
        CheckEntity newerEntity = new CheckEntity();
        CheckEntity olderEntity = new CheckEntity();
        CheckPersonEntity checkPersonEntity = new CheckPersonEntity();
        CheckPersonInitialEntity checkPersonInitialEntity = new CheckPersonInitialEntity();
        GeneralProxyObsDto newerEntityDto = new GeneralProxyObsDto();
        GeneralProxyObsDto olderEntityDto = new GeneralProxyObsDto();
        GeneralProxyObsDto personDto = new GeneralProxyObsDto();
        GeneralProxyObsDto personInitialDto = new GeneralProxyObsDto();
        when(checkEntityRepository.findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(BUSINESS_KEY, FLOW_ID))
                .thenReturn(List.of(newerEntity, olderEntity));
        when(checkPersonRepository.findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(BUSINESS_KEY, FLOW_ID))
                .thenReturn(List.of(checkPersonEntity));
        when(checkPersonInitialRepository.findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(BUSINESS_KEY, FLOW_ID))
                .thenReturn(List.of(checkPersonInitialEntity));
        when(modelMapper.map(same(newerEntity), eq(GeneralProxyObsDto.class))).thenReturn(newerEntityDto);
        when(modelMapper.map(same(olderEntity), eq(GeneralProxyObsDto.class))).thenReturn(olderEntityDto);
        when(modelMapper.map(same(checkPersonEntity), eq(GeneralProxyObsDto.class))).thenReturn(personDto);
        when(modelMapper.map(same(checkPersonInitialEntity), eq(GeneralProxyObsDto.class))).thenReturn(personInitialDto);

        assertThat(mappingService.fetchCheckEntities(BUSINESS_KEY, FLOW_ID)).containsExactly(newerEntityDto, olderEntityDto);
        assertThat(mappingService.fetchCheckPersons(BUSINESS_KEY, FLOW_ID)).containsExactly(personDto);
        assertThat(mappingService.fetchCheckPersonInitials(BUSINESS_KEY, FLOW_ID)).containsExactly(personInitialDto);
    }

    @Test
    void fetch_whenEntitiesMissing_shouldReturnEmptyLists() {
        when(checkEntityRepository.findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(BUSINESS_KEY, FLOW_ID))
                .thenReturn(List.of());
        when(checkPersonRepository.findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(BUSINESS_KEY, FLOW_ID))
                .thenReturn(List.of());
        when(checkPersonInitialRepository.findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(BUSINESS_KEY, FLOW_ID))
                .thenReturn(List.of());

        assertThat(mappingService.fetchCheckEntities(BUSINESS_KEY, FLOW_ID)).isEmpty();
        assertThat(mappingService.fetchCheckPersons(BUSINESS_KEY, FLOW_ID)).isEmpty();
        assertThat(mappingService.fetchCheckPersonInitials(BUSINESS_KEY, FLOW_ID)).isEmpty();
        assertThat(mockingDetails(modelMapper).getInvocations()).isEmpty();
    }
}
