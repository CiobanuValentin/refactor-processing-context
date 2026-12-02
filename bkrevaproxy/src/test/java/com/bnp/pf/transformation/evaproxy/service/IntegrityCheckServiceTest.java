package com.bnp.pf.transformation.evaproxy.service;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.LOAN_EMPTY;
import static com.bnp.pf.transformation.commons.api.model.ApplicantType.COMPANY_PERSON;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// TODO: importurile pentru Error, ApplicantType si Customer sunt presupuse - pastreaza-le pe cele din testul actual.
import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.model.Customer;
import com.bnp.pf.transformation.evaproxy.builder.ApplicationBuilder;
import com.bnp.pf.transformation.evaproxy.builder.ContextBuilder;

/**
 * Aceleasi 7 scenarii ca in testul existent (pozele din 02.12), plus "doar companii". Erorile se citesc din
 * ProxyContext; JSON-ul aplicatiei il construieste acum ApplicationService (saveApplicationRequest(ctx)).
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
    private ProxyContext ctx;

    @BeforeEach
    void setUp() {
        application = ApplicationBuilder.createApplication();
        application.setBusinessKey(BUSINESS_KEY);
        ctx = ContextBuilder.context(application);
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

        integrityCheckService.loanCheckProcess(ctx);

        InOrder inOrder = inOrder(applicationService, mappingService);
        inOrder.verify(applicationService).saveApplicationRequest(same(ctx));
        inOrder.verify(mappingService).checkEva(same(ctx), same(application.getLoan()));
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenOnlyCompanies_shouldCheckEva() {
        application.getLoan().setCustomers(List.of());

        integrityCheckService.loanCheckProcess(ctx);

        verify(mappingService).checkEva(same(ctx), same(application.getLoan()));
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenNoCustomersAndNoCompanies_shouldSaveApplicationAndSkipWithoutErrors() {
        application.getLoan().setCustomers(List.of());
        application.getLoan().setCompanies(List.of());

        integrityCheckService.loanCheckProcess(ctx);

        verify(applicationService).saveApplicationRequest(same(ctx));
        verifyNoInteractions(mappingService);
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenCustomerHasNoBirthDate_shouldRegister400ErrorAndNotCallEva() {
        application.getLoan().setCustomers(List.of(customer(null, null)));

        integrityCheckService.loanCheckProcess(ctx);

        verifyNoInteractions(mappingService);
        assertThat(ctx.getErrors())
                .extracting(Error::getErrorCode, Error::getErrorMessage)
                .containsExactly(tuple("400",
                        "Unable to process EVA data. Birth date is missing for a customer in Application with businessKey: "
                                + BUSINESS_KEY));
    }

    @Test
    void loanCheckProcess_whenCompanyPersonHasNoBirthDate_shouldStillCheckEva() {
        application.getLoan().setCustomers(List.of(customer(COMPANY_PERSON.getApplicant(), null)));

        integrityCheckService.loanCheckProcess(ctx);

        verify(mappingService).checkEva(same(ctx), same(application.getLoan()));
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenLoanIsMissing_shouldReportLoanNotPresent() {
        application.setLoan(null);

        integrityCheckService.loanCheckProcess(ctx);

        verify(applicationService).saveApplicationRequest(same(ctx));
        verifyNoInteractions(mappingService);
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
