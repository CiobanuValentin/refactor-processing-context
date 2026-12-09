package com.bnpp.pf.transformation.ckiproxy.service;

import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.Customer;
import com.bnp.pf.transformation.commons.api.message.input.Loan;
import com.bnp.pf.transformation.commons.api.message.input.Organisation;
import com.bnpp.pf.transformation.ckiproxy.builder.ContextBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.LOAN_EMPTY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Inlocuieste testul lui CkiNullOrEmptyCheckService. Aplicatia vine din context (nu mai e construita cu
 * ApplicationBuilderPG si nu mai e tinuta pe bean); erorile se citesc din ProxyContext.
 */
@ExtendWith(MockitoExtension.class)
class IntegrityCheckServiceTest {
    private static final String BUSINESS_KEY = "BK-001";
    private static final String SAVE_ERROR = "Error occurred when trying to save application to database. Business Key "
            + BUSINESS_KEY + ", flow ID " + ContextBuilder.FLOW_ID + ": db down";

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
        loan.setCustomers(List.of(new Customer()));
        application = new Application();
        application.setLoan(loan);
        application.setBusinessKey(BUSINESS_KEY);

        ctx = ContextBuilder.context(application);
    }

    // =====================================================================================
    // loanCheckProcess - fluxul granting
    // =====================================================================================
    @Test
    void loanCheckProcess_whenLoanIsValid_shouldSaveApplicationThenCheckCki() {
        integrityCheckService.loanCheckProcess(ctx);

        InOrder inOrder = Mockito.inOrder(applicationService, mappingService);
        inOrder.verify(applicationService).saveApplicationRequest(same(ctx));
        inOrder.verify(mappingService).checkCki(same(ctx), same(application), same(loan));
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenOnlyCompaniesArePresent_shouldStillCheckCki() {
        loan.setCustomers(List.of());
        loan.setCompanies(List.of(new Organisation()));

        integrityCheckService.loanCheckProcess(ctx);

        verify(mappingService).checkCki(same(ctx), same(application), same(loan));
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenNoCustomersAndNoCompanies_shouldSaveApplicationAndSkipWithoutErrors() {
        loan.setCustomers(List.of());
        loan.setCompanies(List.of());

        integrityCheckService.loanCheckProcess(ctx);

        verify(applicationService).saveApplicationRequest(same(ctx));
        verifyNoInteractions(mappingService);
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenCustomersAndCompaniesAreNull_shouldSkipWithoutErrors() {
        loan.setCustomers(null);
        loan.setCompanies(null);

        integrityCheckService.loanCheckProcess(ctx);

        verifyNoInteractions(mappingService);
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenLoanIsNull_shouldRegisterErrorAndNotCheckCki() {
        application.setLoan(null);

        integrityCheckService.loanCheckProcess(ctx);

        verify(applicationService).saveApplicationRequest(same(ctx));
        verifyNoInteractions(mappingService);
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("400", LOAN_EMPTY));
    }

    @Test
    void loanCheckProcess_whenApplicationIsNull_shouldDoNothing() {
        ProxyContext emptyCtx = ContextBuilder.context(null);

        integrityCheckService.loanCheckProcess(emptyCtx);

        verifyNoInteractions(applicationService, mappingService);
        assertThat(emptyCtx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenSavingApplicationFails_shouldRegisterErrorAndNotCheckCki() {
        doThrow(new RuntimeException("db down")).when(applicationService).saveApplicationRequest(any());

        integrityCheckService.loanCheckProcess(ctx);

        verifyNoInteractions(mappingService);
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("500", SAVE_ERROR));
    }

    // =====================================================================================
    // saveArvalApplication - fluxul ARVAL_APPLICATION
    // =====================================================================================
    @Test
    void saveArvalApplication_shouldSaveTheApplicationFromTheMessageWithoutCheckingCki() {
        integrityCheckService.saveArvalApplication(ctx);

        verify(applicationService).saveApplicationRequest(same(ctx));
        verifyNoInteractions(mappingService);
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void saveArvalApplication_whenApplicationIsNull_shouldDoNothing() {
        ProxyContext emptyCtx = ContextBuilder.context(null);

        integrityCheckService.saveArvalApplication(emptyCtx);

        verifyNoInteractions(applicationService, mappingService);
        assertThat(emptyCtx.getErrors()).isEmpty();
    }

    @Test
    void saveArvalApplication_whenSavingFails_shouldRegisterError() {
        doThrow(new RuntimeException("db down")).when(applicationService).saveApplicationRequest(any());

        integrityCheckService.saveArvalApplication(ctx);

        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("500", SAVE_ERROR));
    }
}
