package com.bnp.pf.transformation.evaproxy.service;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.LOAN_EMPTY;
import static com.bnp.pf.transformation.commons.api.model.ApplicantType.COMPANY_PERSON;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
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
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

// TODO: scris inainte de a vedea testul existent din eva. Importurile pentru Error, ApplicantType, Customer si
// Organisation sunt presupuse. birthDate este LocalDateTime (confirmat din BuildDTOsUtility.getDateOfBirth).
import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.Loan;
import com.bnp.pf.transformation.commons.api.model.Customer;
import com.bnp.pf.transformation.commons.api.model.Organisation;
import com.bnp.pf.transformation.evaproxy.builder.ContextBuilder;

/** Aceleasi verificari ca in cloud, in aceeasi ordine; erorile se citesc din ProxyContext. */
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
    void init() {
        loan = new Loan();
        loan.setCustomers(List.of(person(LocalDateTime.of(1990, 1, 1, 0, 0))));
        loan.setCompanies(List.of(new Organisation()));
        application = ContextBuilder.application(BUSINESS_KEY);
        application.setLoan(loan);
        ctx = ContextBuilder.context(application);
    }

    private static Customer person(LocalDateTime birthDate) {
        Customer customer = new Customer();
        customer.setBirthDate(birthDate);

        return customer;
    }

    private static Customer companyPerson() {
        Customer customer = new Customer();
        customer.setApplicantType(COMPANY_PERSON.getApplicant());

        return customer;
    }

    @Test
    void loanCheckProcess_whenCustomersAndCompaniesPresent_shouldSaveApplicationThenCheckEva() {
        integrityCheckService.loanCheckProcess(ctx);

        InOrder inOrder = Mockito.inOrder(applicationService, mappingService);
        inOrder.verify(applicationService).saveApplicationRequest(same(ctx));
        inOrder.verify(mappingService).checkEva(same(ctx), same(loan));
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenOnlyCompanies_shouldCheckEva() {
        loan.setCustomers(List.of());

        integrityCheckService.loanCheckProcess(ctx);

        verify(mappingService).checkEva(same(ctx), same(loan));
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenNoCustomersAndNoCompanies_shouldSkipEvaWithoutError() {
        loan.setCustomers(List.of());
        loan.setCompanies(null);

        integrityCheckService.loanCheckProcess(ctx);

        verify(applicationService).saveApplicationRequest(same(ctx));
        verifyNoInteractions(mappingService);
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenCustomerHasNoBirthDate_shouldRegisterErrorAndSkipEva() {
        loan.setCustomers(List.of(person(LocalDateTime.of(1990, 1, 1, 0, 0)), person(null)));

        integrityCheckService.loanCheckProcess(ctx);

        verifyNoInteractions(mappingService);
        assertThat(ctx.getErrors())
                .extracting(Error::getErrorCode, Error::getErrorMessage)
                .containsExactly(tuple("400",
                        "Unable to process EVA data. Birth date is missing for a customer in Application with businessKey: "
                                + BUSINESS_KEY));
    }

    @Test
    void loanCheckProcess_whenOnlyCompanyPersonHasNoBirthDate_shouldCheckEva() {
        loan.setCustomers(List.of(companyPerson()));

        integrityCheckService.loanCheckProcess(ctx);

        verify(mappingService).checkEva(same(ctx), same(loan));
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenLoanIsNull_shouldSaveApplicationAndReportLoanNotPresent() {
        application.setLoan(null);

        integrityCheckService.loanCheckProcess(ctx);

        verify(applicationService).saveApplicationRequest(same(ctx));
        verifyNoInteractions(mappingService);
        assertThat(ctx.getErrors())
                .extracting(Error::getErrorCode, Error::getErrorMessage)
                .containsExactly(tuple("400", LOAN_EMPTY));
    }

    @Test
    void loanCheckProcess_whenApplicationIsNull_shouldDoNothing() {
        ctx.setApplication(null);

        integrityCheckService.loanCheckProcess(ctx);

        verifyNoInteractions(applicationService, mappingService);
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenSaveFails_shouldRegisterErrorAndSkipEva() {
        doThrow(new RuntimeException("Database down")).when(applicationService).saveApplicationRequest(any());

        integrityCheckService.loanCheckProcess(ctx);

        verifyNoInteractions(mappingService);
        assertThat(ctx.getErrors()).hasSize(1);
        assertThat(ctx.getErrors().get(0).getErrorCode()).isEqualTo("500");
        assertThat(ctx.getErrors().get(0).getErrorMessage()).contains("Database down", BUSINESS_KEY);
    }
}
