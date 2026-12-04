package com.bnp.pf.transformation.scalproxy.service;

import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.Customer;
import com.bnp.pf.transformation.commons.api.message.input.Loan;
import com.bnp.pf.transformation.scalproxy.builder.ContextBuilder;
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
import static org.mockito.Mockito.*;

/**
 * Aceleasi 5 scenarii ca in testul existent. Erorile se citesc din ProxyContext (fara CollectError si
 * GeneralNullOrEmptyCheckService); JSON-ul aplicatiei il construieste acum ApplicationService (saveApplicationRequest(ctx)).
 */
@ExtendWith(MockitoExtension.class)
class IntegrityCheckServiceTest {
    private static final String BUSINESS_KEY = "BK-001";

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

    @Test
    void loanCheckProcess_whenLoanIsValid_shouldSaveApplicationThenCheckScal() {
        integrityCheckService.loanCheckProcess(ctx);

        InOrder inOrder = Mockito.inOrder(applicationService, mappingService);
        inOrder.verify(applicationService).saveApplicationRequest(same(ctx));
        inOrder.verify(mappingService).checkScalProcess(same(ctx), same(loan));
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenNoCustomersAndNoCompanies_shouldSaveApplicationAndSkipWithoutErrors() {
        loan.setCustomers(List.of());
        loan.setCompanies(List.of());

        integrityCheckService.loanCheckProcess(ctx);

        verifyNoInteractions(mappingService);
        assertThat(mockingDetails(applicationService).getInvocations()).hasSize(1);
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenLoanIsMissing_shouldReportLoanNotPresent() {
        application.setLoan(null);

        integrityCheckService.loanCheckProcess(ctx);

        verify(applicationService).saveApplicationRequest(same(ctx));
        assertThat(mockingDetails(mappingService).getInvocations()).isEmpty();
        assertThat(ctx.getErrors())
                .extracting(Error::getErrorCode, Error::getErrorMessage)
                .containsExactly(tuple("400", LOAN_EMPTY));
    }

    @Test
    void loanCheckProcess_whenSaveFails_shouldRegisterErrorAndStop() {
        doThrow(new RuntimeException("db down")).when(applicationService).saveApplicationRequest(any());

        integrityCheckService.loanCheckProcess(ctx);

        verifyNoInteractions(mappingService);
        assertThat(ctx.getErrors()).hasSize(1);
        assertThat(ctx.getErrors().get(0).getErrorCode()).isEqualTo("500");
        assertThat(ctx.getErrors().get(0).getErrorMessage()).contains(BUSINESS_KEY, "db down");
    }

    @Test
    void loanCheckProcess_whenApplicationIsMissing_shouldDoNothing() {
        ctx.setApplication(null);

        integrityCheckService.loanCheckProcess(ctx);

        verifyNoInteractions(applicationService, mappingService);
        assertThat(ctx.getErrors()).isEmpty();
    }
}
