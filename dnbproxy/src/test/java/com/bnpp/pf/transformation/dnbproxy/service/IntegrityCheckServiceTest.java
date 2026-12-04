package com.bnpp.pf.transformation.dnbproxy.service;

import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.error.ErrorHandler;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.Customer;
import com.bnp.pf.transformation.commons.api.message.input.Loan;
import com.bnp.pf.transformation.commons.api.message.input.Organisation;
import com.bnpp.pf.transformation.dnbproxy.builder.ContextBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.LOAN_EMPTY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * Logica din ProxyListener legacy: comanda, loan, companii, ordinea DNB / Event Indicator si erorile publicate.
 * MappingService e mock: intoarce ErrorHandler-ele randurilor esuate, ca in legacy.
 */
@ExtendWith(MockitoExtension.class)
class IntegrityCheckServiceTest {
    private static final String BUSINESS_KEY = "123456";

    @Mock
    private ApplicationService applicationService;
    @Mock
    private MappingService mappingService;

    @InjectMocks
    private IntegrityCheckService integrityCheckService;

    private Application application;
    private Loan loan;
    private ProxyContext ctx;

    @BeforeEach
    void setUp() {
        loan = new Loan();
        loan.setCompanies(List.of(new Organisation()));
        application = new Application();
        application.setLoan(loan);
        application.setBusinessKey(BUSINESS_KEY);

        ctx = ContextBuilder.context(application);
    }

    private static ErrorHandler failedRow(String code, String message) {
        ErrorHandler errorHandler = new ErrorHandler();
        errorHandler.setErrors(new ArrayList<>());
        errorHandler.addError(code, message);
        return errorHandler;
    }

    // =====================================================================================
    // Comanda
    // =====================================================================================
    @ParameterizedTest
    @ValueSource(strings = {"scal", "", "dnb eventindicator"})
    void loanCheckProcess_whenCommandIsInvalid_shouldRegisterLegacyMessageAndStop(String command) {
        integrityCheckService.loanCheckProcess(ctx, command);

        verifyNoInteractions(applicationService, mappingService);
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("400", command
                        + " is Not a valid command from CAMUNDA, valid commands are dnb, eventindicator, dnb_eventindicator, eventindicator_dnb"));
    }

    @Test
    void loanCheckProcess_whenCommandIsMissing_shouldRegisterLegacyMessageWithNull() {
        integrityCheckService.loanCheckProcess(ctx, null);

        verifyNoInteractions(applicationService, mappingService);
        assertThat(ctx.getErrors())
                .extracting(Error::getErrorMessage)
                .containsExactly("null" + IntegrityCheckService.INVALID_COMMAND_SUFFIX);
    }

    @Test
    void loanCheckProcess_whenCommandHasUpperCase_shouldBeAcceptedLikeEqualsIgnoreCase() {
        when(mappingService.checkCompany(ctx, loan)).thenReturn(List.of());

        integrityCheckService.loanCheckProcess(ctx, "DNB");

        verify(mappingService).checkCompany(ctx, loan);
        verifyNoMoreInteractions(mappingService);
        assertThat(ctx.getErrors()).isEmpty();
    }

    // =====================================================================================
    // Aplicatie, loan, companii
    // =====================================================================================
    @Test
    void loanCheckProcess_whenApplicationIsMissing_shouldDoNothing() {
        ctx.setApplication(null);

        integrityCheckService.loanCheckProcess(ctx, "dnb");

        verifyNoInteractions(applicationService, mappingService);
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenSaveFails_shouldRegisterErrorAndStop() {
        doThrow(new RuntimeException("db down")).when(applicationService).saveApplicationRequest(any());

        integrityCheckService.loanCheckProcess(ctx, "dnb");

        verifyNoInteractions(mappingService);
        assertThat(ctx.getErrors()).hasSize(1);
        assertThat(ctx.getErrors().get(0).getCode()).isEqualTo("500");
        assertThat(ctx.getErrors().get(0).getErrorMessage()).contains(BUSINESS_KEY, ContextBuilder.FLOW_ID, "db down");
    }

    @Test
    void loanCheckProcess_whenLoanIsMissing_shouldSaveApplicationAndReportLoanEmpty() {
        application.setLoan(null);

        integrityCheckService.loanCheckProcess(ctx, "dnb");

        verify(applicationService).saveApplicationRequest(same(ctx));
        verifyNoInteractions(mappingService);
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("400", LOAN_EMPTY));
    }

    @Test
    void loanCheckProcess_whenNoCompaniesButCustomers_shouldSkipWithoutErrorsLikeLegacy() {
        loan.setCompanies(null);
        loan.setCustomers(List.of(new Customer()));

        integrityCheckService.loanCheckProcess(ctx, "dnb");

        verify(applicationService).saveApplicationRequest(same(ctx));
        verifyNoInteractions(mappingService);
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenCompaniesListIsEmpty_shouldSkipWithoutErrors() {
        loan.setCompanies(List.of());

        integrityCheckService.loanCheckProcess(ctx, "eventindicator");

        verifyNoInteractions(mappingService);
        assertThat(ctx.getErrors()).isEmpty();
    }

    // =====================================================================================
    // Comenzile
    // =====================================================================================
    @Test
    void loanCheckProcess_whenDnb_shouldSaveApplicationThenCheckCompanyAndRegisterItsErrors() {
        when(mappingService.checkCompany(ctx, loan)).thenReturn(List.of(
                failedRow("E001", "Company not found"), failedRow("E002", "Invalid country")));

        integrityCheckService.loanCheckProcess(ctx, "dnb");

        InOrder inOrder = inOrder(applicationService, mappingService);
        inOrder.verify(applicationService).saveApplicationRequest(same(ctx));
        inOrder.verify(mappingService).checkCompany(ctx, loan);
        verifyNoMoreInteractions(mappingService);
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("E001", "Company not found"), tuple("E002", "Invalid country"));
    }

    @Test
    void loanCheckProcess_whenEventIndicator_shouldOnlyCheckEventIndicator() {
        when(mappingService.checkEventIndicator(ctx, loan)).thenReturn(List.of(failedRow("E100", "No events")));

        integrityCheckService.loanCheckProcess(ctx, "eventindicator");

        verify(mappingService).checkEventIndicator(ctx, loan);
        verify(mappingService, never()).checkCompany(any(), any());
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("E100", "No events"));
    }

    @Test
    void loanCheckProcess_whenDnbEventIndicator_shouldRunBothAndReportDnbThenEventIndicatorErrors() {
        when(mappingService.checkCompany(ctx, loan)).thenReturn(List.of(failedRow("E001", "Company not found")));
        when(mappingService.checkEventIndicator(ctx, loan)).thenReturn(List.of(failedRow("E100", "No events")));

        integrityCheckService.loanCheckProcess(ctx, "dnb_eventindicator");

        InOrder inOrder = inOrder(mappingService);
        inOrder.verify(mappingService).checkCompany(ctx, loan);
        inOrder.verify(mappingService).checkEventIndicator(ctx, loan);
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("E001", "Company not found"), tuple("E100", "No events"));
    }

    @Test
    void loanCheckProcess_whenDnbEventIndicatorAndOnlyDnbFails_shouldReportDnbErrors() {
        when(mappingService.checkCompany(ctx, loan)).thenReturn(List.of(failedRow("E001", "Company not found")));
        when(mappingService.checkEventIndicator(ctx, loan)).thenReturn(List.of());

        integrityCheckService.loanCheckProcess(ctx, "dnb_eventindicator");

        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("E001", "Company not found"));
    }

    @Test
    void loanCheckProcess_whenDnbEventIndicatorAndBothSucceed_shouldEndWithoutErrors() {
        when(mappingService.checkCompany(ctx, loan)).thenReturn(List.of());
        when(mappingService.checkEventIndicator(ctx, loan)).thenReturn(List.of());

        integrityCheckService.loanCheckProcess(ctx, "dnb_eventindicator");

        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenEventIndicatorDnbAndEventIndicatorSucceeds_shouldRunDnbAndReportItsErrors() {
        when(mappingService.checkEventIndicator(ctx, loan)).thenReturn(List.of());
        when(mappingService.checkCompany(ctx, loan)).thenReturn(List.of(failedRow("E001", "Company not found")));

        integrityCheckService.loanCheckProcess(ctx, "eventindicator_dnb");

        InOrder inOrder = inOrder(mappingService);
        inOrder.verify(mappingService).checkEventIndicator(ctx, loan);
        inOrder.verify(mappingService).checkCompany(ctx, loan);
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("E001", "Company not found"));
    }

    @Test
    void loanCheckProcess_whenEventIndicatorDnbAndEventIndicatorFails_shouldNotRunDnb() {
        when(mappingService.checkEventIndicator(ctx, loan)).thenReturn(List.of(failedRow("E100", "No events")));

        integrityCheckService.loanCheckProcess(ctx, "eventindicator_dnb");

        verify(mappingService, never()).checkCompany(any(), any());
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("E100", "No events"));
    }
}
