package com.bnpp.pf.transformation.ckiproxy.service;

import static com.bnp.pf.transformation.commons.api.message.input.ApplicantType.COMPANY_PERSON;
import static com.bnp.pf.transformation.commons.api.message.input.ApplicantType.CO_HOLDER;
import static com.bnp.pf.transformation.commons.api.message.input.LegalStructureType.CV;
import static com.bnp.pf.transformation.commons.api.message.input.LegalStructureType.EENMANSZAAK;
import static com.bnp.pf.transformation.commons.api.message.input.LegalStructureType.VOF;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.error.ErrorHandler;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsCacheDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.CachingService;
import com.bnp.pf.transformation.commons.api.message.input.Address;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.CkiParameters;
import com.bnp.pf.transformation.commons.api.message.input.Customer;
import com.bnp.pf.transformation.commons.api.message.input.Loan;
import com.bnp.pf.transformation.commons.api.message.input.Organisation;
import com.bnpp.pf.transformation.ckiproxy.builder.ContextBuilder;
import com.bnpp.pf.transformation.ckiproxy.client.SoapClient;
import com.bnpp.pf.transformation.ckiproxy.dto.CheckCkiRequestAndResponseDto;
import com.bnpp.pf.transformation.ckiproxy.entity.CheckCkiRequestAndResponseEntity;
import com.bnpp.pf.transformation.ckiproxy.repository.CheckCkiRequestAndResponseRepository;
import com.google.gson.Gson;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import urn.bkr.wsdl.bkr.ErrorType;
import urn.bkr.wsdl.bkr.ErrorsType;
import urn.bkr.wsdl.bkr.HouseNumberType;
import urn.bkr.wsdl.bkr.ZipCodeType;
import urn.bkr.wsdl.cki.SingleBkrRequest;
import urn.bkr.wsdl.cki.SingleBkrResponse;
import urn.bkr.wsdl.cki.SingleBkrResponseResult;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Regulile din legacy (eligibilitate, construirea cererii, cache doar pentru raspunsuri fara erori, un rand salvat
 * pentru fiecare client verificat), pe ProxyContext.
 *
 * Address este mock: tipul lui getHouseNumber nu conteaza aici, iar cererea SOAP se construieste din obiecte reale.
 */
@ExtendWith(MockitoExtension.class)
class MappingServiceTest {
    private static final String BUSINESS_KEY = "BK-001";
    private static final String FLOW_ID = ContextBuilder.FLOW_ID;
    private static final String PRODUCER = ContextBuilder.PRODUCER;
    private static final String CONSUMER_CREDIT = "2";
    private static final String PERSON = "PERSON";
    private static final String PARAMETERS_MISSING = "Parameters for CKI request not provided in the application request for business key "
            + BUSINESS_KEY + " and flowId " + FLOW_ID;

    @Mock
    private CachingService cachingService;
    @Mock
    private SoapClient soapClient;
    @Mock
    private CheckCkiRequestAndResponseRepository ckiRequestRepo;
    @Mock
    private ModelMapper modelMapper;

    @InjectMocks
    private MappingService mappingService;

    @Captor
    private ArgumentCaptor<SingleBkrRequest> sentRequest;
    @Captor
    private ArgumentCaptor<CheckCkiRequestAndResponseDto> savedRow;
    @Captor
    private ArgumentCaptor<Integer> cacheKey;
    @Captor
    private ArgumentCaptor<String> cachedRequest;
    @Captor
    private ArgumentCaptor<String> cachedResponse;

    private final Gson gson = new Gson();

    private Application application;
    private Loan loan;
    private ProxyContext ctx;

    @BeforeEach
    void setUp() {
        loan = new Loan();
        loan.setBusinessKey(BUSINESS_KEY);
        loan.setCreditType(CONSUMER_CREDIT);
        application = new Application();
        application.setBusinessKey(BUSINESS_KEY);
        application.setLoan(loan);
        application.setCkiParameters(parameters("COMP", "WEB", "LBL"));

        ctx = ContextBuilder.context(application);
    }

    // =====================================================================================
    // Helpers
    // =====================================================================================
    private static CkiParameters parameters(String company, String channel, String label) {
        CkiParameters parameters = new CkiParameters();
        parameters.setCompany(company);
        parameters.setChannel(channel);
        parameters.setLabel(label);

        return parameters;
    }

    private static Address address(String zipCode, String suffix) {
        Address address = mock(Address.class);
        lenient().when(address.getZipCode()).thenReturn(zipCode);
        lenient().when(address.getHouseNumberSuffixCode()).thenReturn(suffix);

        return address;
    }

    private static Customer customer(String lastName, String applicantType) {
        Customer customer = new Customer();
        customer.setLastName(lastName);
        customer.setFirstName("First" + lastName);
        customer.setInitialsName("J.P.");
        customer.setBirthDate(LocalDateTime.of(1985, 3, 15, 0, 0));
        customer.setApplicantType(applicantType);
        customer.setAddresses(List.of(address("1234AB", "A")));

        return customer;
    }

    private static Organisation company(String legalStructure) {
        Organisation company = new Organisation();
        company.setLegalStructure(legalStructure);

        return company;
    }

    private static SingleBkrResponse okResponse() {
        SingleBkrResponse response = new SingleBkrResponse();
        response.setResult(new SingleBkrResponseResult());

        return response;
    }

    private static SingleBkrResponse errorResponse(String code, String message) {
        ErrorType error = new ErrorType();
        error.setCode(code);
        error.setMessage(message);
        ErrorsType errors = new ErrorsType();
        errors.getError().add(error);
        SingleBkrResponse response = new SingleBkrResponse();
        response.setErrors(errors);

        return response;
    }

    /** Cache gol, apelul SOAP raspunde pe rand cu raspunsurile date, randurile se pot salva. */
    private void givenSoapResponses(SingleBkrResponse first, SingleBkrResponse... next) {
        when(cachingService.searchInCache(anyInt())).thenReturn(Optional.empty());
        when(soapClient.checkCkiRequest(same(ctx), any(SingleBkrRequest.class))).thenReturn(first, next);
        givenRowsCanBeSaved();
    }

    private void givenRowsCanBeSaved() {
        when(modelMapper.map(any(CheckCkiRequestAndResponseDto.class), eq(CheckCkiRequestAndResponseEntity.class)))
                .thenAnswer(invocation -> new CheckCkiRequestAndResponseEntity());
    }

    private List<SingleBkrRequest> sentRequests(int expected) {
        verify(soapClient, times(expected)).checkCkiRequest(same(ctx), sentRequest.capture());
        return sentRequest.getAllValues();
    }

    private List<CheckCkiRequestAndResponseDto> savedRows(int expected) {
        verify(modelMapper, times(expected)).map(savedRow.capture(), eq(CheckCkiRequestAndResponseEntity.class));
        verify(ckiRequestRepo, times(expected)).save(any(CheckCkiRequestAndResponseEntity.class));
        return savedRow.getAllValues();
    }

    private List<Error> errorsOf(CheckCkiRequestAndResponseDto row) {
        List<Error> errors = gson.fromJson(row.getErrorHandlerJson(), ErrorHandler.class).getErrors();
        return errors == null ? List.of() : errors;
    }

    private void verifyNothingChecked() {
        verifyNoInteractions(cachingService, soapClient, ckiRequestRepo, modelMapper);
    }

    // =====================================================================================
    // checkCki - cand nu se verifica nimic
    // =====================================================================================
    @Test
    void checkCki_whenLoanIsNull_shouldDoNothing() {
        mappingService.checkCki(ctx, application, null);

        verifyNothingChecked();
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void checkCki_whenNoCustomers_shouldDoNothing() {
        loan.setCustomers(List.of());

        mappingService.checkCki(ctx, application, loan);

        verifyNothingChecked();
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void checkCki_whenParametersAreMissing_shouldRegisterErrorAndNotCallCki() {
        application.setCkiParameters(null);
        loan.setCustomers(List.of(customer("Jansen", PERSON)));

        mappingService.checkCki(ctx, application, loan);

        verifyNothingChecked();
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("400", PARAMETERS_MISSING));
    }

    @Test
    void checkCki_whenOneParameterIsEmpty_shouldRegisterErrorAndNotCallCki() {
        loan.setCustomers(List.of(customer("Jansen", PERSON)));

        for (CkiParameters incomplete : List.of(parameters("", "WEB", "LBL"), parameters("COMP", null, "LBL"), parameters("COMP", "WEB", ""))) {
            ProxyContext context = ContextBuilder.context(application);
            application.setCkiParameters(incomplete);

            mappingService.checkCki(context, application, loan);

            assertThat(context.getErrors())
                    .extracting(Error::getCode, Error::getErrorMessage)
                    .containsExactly(tuple("400", PARAMETERS_MISSING));
        }
        verifyNothingChecked();
    }

    /** creditType 1 sau 3 fara companie VOF / EENMANSZAAK / CV: neeligibil, doar log, fara eroare. */
    @Test
    void checkCki_whenBusinessCreditWithoutEligibleCompany_shouldSkipWithoutErrors() {
        loan.setCustomers(List.of(customer("Jansen", CO_HOLDER.getApplicant())));

        for (String creditType : List.of("1", "3")) {
            loan.setCreditType(creditType);

            loan.setCompanies(null);
            mappingService.checkCki(ctx, application, loan);

            loan.setCompanies(List.of());
            mappingService.checkCki(ctx, application, loan);

            loan.setCompanies(List.of(company("BV")));
            mappingService.checkCki(ctx, application, loan);
        }

        verifyNothingChecked();
        assertThat(ctx.getErrors()).isEmpty();
    }

    /** Neeligibil si fara parametri: ramane eroarea de parametri (ca in cloud). */
    @Test
    void checkCki_whenNotEligibleAndParametersMissing_shouldRegisterParametersError() {
        application.setCkiParameters(null);
        loan.setCreditType("1");
        loan.setCustomers(List.of(customer("Jansen", PERSON)));

        mappingService.checkCki(ctx, application, loan);

        verifyNothingChecked();
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("400", PARAMETERS_MISSING));
    }

    @Test
    void checkCki_whenCustomerIsCompanyPerson_shouldSkipThatCustomer() {
        loan.setCustomers(List.of(customer("Jansen", COMPANY_PERSON.getApplicant())));

        mappingService.checkCki(ctx, application, loan);

        verifyNothingChecked();
        assertThat(ctx.getErrors()).isEmpty();
    }

    // =====================================================================================
    // checkCki - cine se verifica
    // =====================================================================================
    @Test
    void checkCki_whenConsumerCredit_shouldCheckEveryCustomerExceptCompanyPersons() {
        loan.setCustomers(List.of(customer("Jansen", PERSON), customer("Bakker", COMPANY_PERSON.getApplicant()), customer("Visser", CO_HOLDER.getApplicant())));
        givenSoapResponses(okResponse(), okResponse());

        mappingService.checkCki(ctx, application, loan);

        assertThat(sentRequests(2)).extracting(request -> request.getPerson().getName()).containsExactly("Jansen", "Visser");
        assertThat(savedRows(2)).hasSize(2);
        assertThat(ctx.getErrors()).isEmpty();
    }

    /** creditType 1 sau 3 cu companie VOF / EENMANSZAAK / CV: se verifica doar co-titularii. */
    @Test
    void checkCki_whenBusinessCreditWithEligibleCompany_shouldCheckOnlyCoHolders() {
        loan.setCreditType("3");
        loan.setCustomers(List.of(customer("Jansen", PERSON), customer("Visser", CO_HOLDER.getApplicant()), customer("Bakker", COMPANY_PERSON.getApplicant())));
        givenSoapResponses(okResponse(), okResponse(), okResponse());

        for (String legalStructure : List.of(VOF.getValue(), EENMANSZAAK.getValue(), CV.getValue())) {
            loan.setCompanies(List.of(company("BV"), company(legalStructure)));

            mappingService.checkCki(ctx, application, loan);
        }

        assertThat(sentRequests(3)).extracting(request -> request.getPerson().getName()).containsOnly("Visser");
    }

    // =====================================================================================
    // checkCki - cererea SOAP
    // =====================================================================================
    @Test
    void checkCki_shouldBuildTheRequestFromCustomerAndParameters() {
        loan.setCustomers(List.of(customer("Jansen", PERSON)));
        givenSoapResponses(okResponse());

        mappingService.checkCki(ctx, application, loan);

        SingleBkrRequest request = sentRequests(1).get(0);
        assertThat(request.isEvaRequest()).isFalse();
        assertThat(request.getCallRequestData().getCompany()).isEqualTo("COMP");
        assertThat(request.getCallRequestData().getChannel()).isEqualTo("WEB");
        assertThat(request.getCallRequestData().getLabel()).isEqualTo("LBL");
        assertThat(request.getPerson().getName()).isEqualTo("Jansen");
        assertThat(request.getPerson().getInitials()).isEqualTo("JP");
        assertThat(request.getPerson().getDateOfBirth().getDay()).isEqualTo((short) 15);
        assertThat(request.getPerson().getDateOfBirth().getMonth()).isEqualTo((short) 3);
        assertThat(request.getPerson().getDateOfBirth().getYear()).isEqualTo((short) 1985);
        assertThat(request.getPerson().getAddress().getZipCode().getN()).isEqualTo(1234);
        assertThat(request.getPerson().getAddress().getZipCode().getA()).isEqualTo("AB");
        assertThat(request.getPerson().getAddress().getHouseNumber().getA()).isEqualTo("A");
    }

    @Test
    void checkCki_whenInitialsAreMissing_shouldSendEmptyInitials() {
        Customer withoutInitials = customer("Jansen", PERSON);
        withoutInitials.setInitialsName(null);
        Customer blankInitials = customer("Visser", PERSON);
        blankInitials.setInitialsName("  ");
        loan.setCustomers(List.of(withoutInitials, blankInitials));
        givenSoapResponses(okResponse(), okResponse());

        mappingService.checkCki(ctx, application, loan);

        assertThat(sentRequests(2)).extracting(request -> request.getPerson().getInitials()).containsExactly("", "");
    }

    // =====================================================================================
    // checkCki - salvare si cache
    // =====================================================================================
    @Test
    void checkCki_whenResponseHasNoErrors_shouldCacheItAndSaveTheRow() {
        loan.setCustomers(List.of(customer("Jansen", PERSON)));
        SingleBkrResponse response = okResponse();
        givenSoapResponses(response);

        mappingService.checkCki(ctx, application, loan);

        SingleBkrRequest request = sentRequests(1).get(0);
        CheckCkiRequestAndResponseDto row = savedRows(1).get(0);
        assertThat(row.getBusinessKey()).isEqualTo(BUSINESS_KEY);
        assertThat(row.getFlowId()).isEqualTo(FLOW_ID);
        assertThat(row.getSingleBkrRequestJson()).contains("Jansen");
        assertThat(row.getSingleBkrResponseJson()).isNotBlank();
        assertThat(errorsOf(row)).isEmpty();

        // cheia de cache ramane hashCode-ul cererii (cel generat pe continut), ca randurile existente sa fie gasite
        verify(cachingService).searchInCache(request.hashCode());
        verify(cachingService).saveProxyCache(PRODUCER, request.hashCode(), row.getSingleBkrRequestJson(), row.getSingleBkrResponseJson());
        verify(cachingService, never()).updateModifiedDateAndModifiedBy(anyString(), anyInt());
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void checkCki_whenResponseHasErrors_shouldSaveTheRowWithErrorsAndNotCacheIt() {
        loan.setCustomers(List.of(customer("Jansen", PERSON)));
        givenSoapResponses(errorResponse("E1", "Invalid client"));

        mappingService.checkCki(ctx, application, loan);

        CheckCkiRequestAndResponseDto row = savedRows(1).get(0);
        assertThat(errorsOf(row))
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("E1", "Invalid client"));
        verify(cachingService, never()).saveProxyCache(any(), anyInt(), any(), any());
    }

    /** Pe fiecare rand se salveaza erorile acelui client (ca in legacy), nu toate erorile adunate pana atunci. */
    @Test
    void checkCki_whenOnlyOneCustomerFails_shouldSaveErrorsOnlyOnThatCustomersRow() {
        loan.setCustomers(List.of(customer("Jansen", PERSON), customer("Visser", PERSON)));
        givenSoapResponses(errorResponse("E1", "Invalid client"), okResponse());

        mappingService.checkCki(ctx, application, loan);

        List<CheckCkiRequestAndResponseDto> rows = savedRows(2);
        assertThat(rows.get(0).getSingleBkrRequestJson()).contains("Jansen");
        assertThat(errorsOf(rows.get(0))).hasSize(1);
        assertThat(rows.get(1).getSingleBkrRequestJson()).contains("Visser");
        assertThat(errorsOf(rows.get(1))).isEmpty();
        // doar raspunsul fara erori ajunge in cache
        verify(cachingService).saveProxyCache(eq(PRODUCER), anyInt(), eq(rows.get(1).getSingleBkrRequestJson()), eq(rows.get(1).getSingleBkrResponseJson()));
    }

    @Test
    void checkCki_whenSameRequestIsInCache_shouldUseCachedResponseWithoutCallingCki() {
        loan.setCustomers(List.of(customer("Jansen", PERSON)));
        // prima rulare: cache gol, raspunsul se salveaza in cache
        givenSoapResponses(okResponse());
        mappingService.checkCki(ctx, application, loan);
        verify(cachingService).saveProxyCache(eq(PRODUCER), cacheKey.capture(), cachedRequest.capture(), cachedResponse.capture());

        // a doua rulare: aceeasi cerere se gaseste in cache
        GeneralProxyObsCacheDto cached = mock(GeneralProxyObsCacheDto.class);
        when(cached.getRequestText()).thenReturn(cachedRequest.getValue());
        when(cached.getResponseText()).thenReturn("{\"cached\":true}");
        when(cachingService.searchInCache(cacheKey.getValue())).thenReturn(Optional.of(cached));

        mappingService.checkCki(ctx, application, loan);

        sentRequests(1);
        verify(cachingService).updateModifiedDateAndModifiedBy(PRODUCER, cacheKey.getValue());
        verify(cachingService).saveProxyCache(any(), anyInt(), any(), any());
        List<CheckCkiRequestAndResponseDto> rows = savedRows(2);
        assertThat(rows.get(1).getSingleBkrRequestJson()).isEqualTo(cachedRequest.getValue());
        assertThat(rows.get(1).getSingleBkrResponseJson()).isEqualTo("{\"cached\":true}");
        assertThat(rows.get(1).getBusinessKey()).isEqualTo(BUSINESS_KEY);
        assertThat(rows.get(1).getFlowId()).isEqualTo(FLOW_ID);
        assertThat(errorsOf(rows.get(1))).isEmpty();
        assertThat(ctx.getErrors()).isEmpty();
    }

    /** Acelasi hash, alta cerere: randul din cache nu se foloseste (cloud intorcea raspunsul altui client). */
    @Test
    void checkCki_whenCachedRowBelongsToAnotherRequest_shouldCallCki() {
        loan.setCustomers(List.of(customer("Jansen", PERSON)));
        GeneralProxyObsCacheDto cached = mock(GeneralProxyObsCacheDto.class);
        when(cached.getRequestText()).thenReturn("{\"person\":{\"name\":\"Altcineva\"}}");
        when(cachingService.searchInCache(anyInt())).thenReturn(Optional.of(cached));
        when(soapClient.checkCkiRequest(same(ctx), any(SingleBkrRequest.class))).thenReturn(okResponse());
        givenRowsCanBeSaved();

        mappingService.checkCki(ctx, application, loan);

        sentRequests(1);
        savedRows(1);
        verify(cachingService, never()).updateModifiedDateAndModifiedBy(anyString(), anyInt());
        verify(cachingService).saveProxyCache(eq(PRODUCER), anyInt(), anyString(), anyString());
    }

    // =====================================================================================
    // Eligibilitate (metodele publice din legacy)
    // =====================================================================================
    @Test
    void isEligibleCustomers_shouldFollowLegacyRules() {
        loan.setCreditType(CONSUMER_CREDIT);
        assertThat(mappingService.isEligibleCustomers(loan)).isTrue();

        loan.setCreditType("1");
        loan.setCompanies(null);
        assertThat(mappingService.isEligibleCustomers(loan)).isFalse();

        loan.setCompanies(new ArrayList<>());
        assertThat(mappingService.isEligibleCustomers(loan)).isFalse();

        loan.setCompanies(List.of(company("BV")));
        assertThat(mappingService.isEligibleCustomers(loan)).isFalse();

        loan.setCompanies(List.of(company(VOF.getValue())));
        assertThat(mappingService.isEligibleCustomers(loan)).isTrue();

        loan.setCreditType("3");
        loan.setCompanies(List.of(company(CV.getValue())));
        assertThat(mappingService.isEligibleCustomers(loan)).isTrue();
    }

    @Test
    void isEligibleCustomersCoHolder_shouldFollowLegacyRules() {
        Customer coHolder = customer("Visser", CO_HOLDER.getApplicant());
        Customer person = customer("Jansen", PERSON);

        loan.setCreditType(CONSUMER_CREDIT);
        assertThat(mappingService.isEligibleCustomersCoHolder(loan, person)).isTrue();

        loan.setCreditType("1");
        loan.setCompanies(List.of(company(VOF.getValue())));
        assertThat(mappingService.isEligibleCustomersCoHolder(loan, coHolder)).isTrue();
        assertThat(mappingService.isEligibleCustomersCoHolder(loan, person)).isFalse();

        loan.setCompanies(null);
        assertThat(mappingService.isEligibleCustomersCoHolder(loan, coHolder)).isFalse();
    }

    // =====================================================================================
    // Adresa
    // =====================================================================================
    @Test
    void getZipCode_shouldSplitDigitsAndLetters() {
        ZipCodeType full = mappingService.getZipCode(address("1234AB", null));
        assertThat(full.getN()).isEqualTo(1234);
        assertThat(full.getA()).isEqualTo("AB");

        ZipCodeType digitsOnly = mappingService.getZipCode(address("1234", null));
        assertThat(digitsOnly.getN()).isEqualTo(1234);
        assertThat(digitsOnly.getA()).isEmpty();

        ZipCodeType tooShort = mappingService.getZipCode(address("12", null));
        assertThat(tooShort.getN()).isZero();
        assertThat(tooShort.getA()).isEmpty();

        ZipCodeType missing = mappingService.getZipCode(address(null, null));
        assertThat(missing.getN()).isZero();
        assertThat(missing.getA()).isEmpty();
    }

    @Test
    void getHouseNumberType_shouldSetSuffixOnlyWhenPresent() {
        HouseNumberType withSuffix = mappingService.getHouseNumberType(address("1234AB", "bis"));
        assertThat(withSuffix.getA()).isEqualTo("bis");

        assertThat(mappingService.getHouseNumberType(address("1234AB", "")).getA()).isNull();
        assertThat(mappingService.getHouseNumberType(address("1234AB", null)).getA()).isNull();
    }

    // =====================================================================================
    // fetchCheckCkiRequestsAndResponses
    // =====================================================================================
    @Test
    void fetchCheckCkiRequestsAndResponses_shouldReturnAllRowsNewestFirst() {
        // mock-uri, ca sa fie distincte indiferent de equals-ul claselor
        CheckCkiRequestAndResponseEntity newest = mock(CheckCkiRequestAndResponseEntity.class);
        CheckCkiRequestAndResponseEntity oldest = mock(CheckCkiRequestAndResponseEntity.class);
        GeneralProxyObsDto newestDto = mock(GeneralProxyObsDto.class);
        GeneralProxyObsDto oldestDto = mock(GeneralProxyObsDto.class);
        when(ckiRequestRepo.findAllByBusinessKeyAndFlowIdOrderByCreationDesc(BUSINESS_KEY, FLOW_ID)).thenReturn(List.of(newest, oldest));
        when(modelMapper.map(newest, GeneralProxyObsDto.class)).thenReturn(newestDto);
        when(modelMapper.map(oldest, GeneralProxyObsDto.class)).thenReturn(oldestDto);

        List<GeneralProxyObsDto> actual = mappingService.fetchCheckCkiRequestsAndResponses(BUSINESS_KEY, FLOW_ID);

        assertThat(actual).hasSize(2);
        assertThat(actual.get(0)).isSameAs(newestDto);
        assertThat(actual.get(1)).isSameAs(oldestDto);
    }

    @Test
    void fetchCheckCkiRequestsAndResponses_whenNothingSaved_shouldReturnEmptyList() {
        when(ckiRequestRepo.findAllByBusinessKeyAndFlowIdOrderByCreationDesc(BUSINESS_KEY, FLOW_ID)).thenReturn(List.of());

        assertThat(mappingService.fetchCheckCkiRequestsAndResponses(BUSINESS_KEY, FLOW_ID)).isEmpty();
        verifyNoInteractions(modelMapper);
    }
}
