package com.bnpp.pf.transformation.ratproxy.service;

import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.generalproxyobs.aggregation.ApplicationAggregator;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnpp.pf.transformation.ratproxy.builder.ContextBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Ordinea pasilor si oprirea la primul pas esuat. Ce face fiecare pas e testat in RatMappingServiceTest.
 */
@ExtendWith(MockitoExtension.class)
class IntegrityCheckServiceTest {

    @Mock
    private ApplicationAggregator applicationAggregator;
    @Mock
    private RatMappingService ratMappingService;
    @Mock
    private ApplicationService applicationService;

    @InjectMocks
    private IntegrityCheckService integrityCheckService;

    private Application application;
    private ProxyContext ctx;

    @BeforeEach
    void setUp() {
        application = ContextBuilder.application("BV");
        ctx = ContextBuilder.context(application);
    }

    private void allStepsSucceed() {
        when(applicationAggregator.enrich(ctx, IntegrityCheckService.SOURCES)).thenReturn(true);
        when(ratMappingService.processRatSanctionData(ctx)).thenReturn(true);
    }

    @Test
    void sources_shouldKeepTheLegacyOrder() {
        assertThat(IntegrityCheckService.SOURCES).extracting(Enum::name).containsExactly(
                "SCAL_PERSON", "SCAL_PERSON_INITIAL", "SCAL_ENTITY", "DNB", "RVDR", "VIS",
                "EVA_PERSON", "EVA_COMPANY", "CKI", "EVENT_INDICATOR");
    }

    @Test
    void loanCheckProcess_whenAllStepsSucceed_shouldRunThemInOrderAndSaveTheApplication() {
        allStepsSucceed();
        when(ratMappingService.processRatComplianceData(ctx)).thenReturn(true);
        when(ratMappingService.getScoreResult(ctx)).thenReturn(true);

        integrityCheckService.loanCheckProcess(ctx);

        InOrder inOrder = inOrder(applicationAggregator, ratMappingService, applicationService);
        inOrder.verify(applicationAggregator).enrich(ctx, IntegrityCheckService.SOURCES);
        inOrder.verify(ratMappingService).processRatSanctionData(ctx);
        inOrder.verify(ratMappingService).processRatComplianceData(ctx);
        inOrder.verify(ratMappingService).getScoreResult(ctx);
        inOrder.verify(applicationService).saveApplicationRequest(ctx);
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void loanCheckProcess_whenAggregationFails_shouldStop() {
        when(applicationAggregator.enrich(ctx, IntegrityCheckService.SOURCES)).thenReturn(false);

        integrityCheckService.loanCheckProcess(ctx);

        verifyNoInteractions(ratMappingService, applicationService);
    }

    @Test
    void loanCheckProcess_whenLoanMissing_shouldRegisterLegacyError() {
        application.setLoan(null);
        when(applicationAggregator.enrich(ctx, IntegrityCheckService.SOURCES)).thenReturn(true);

        integrityCheckService.loanCheckProcess(ctx);

        verifyNoInteractions(ratMappingService, applicationService);
        assertThat(ctx.getErrors()).extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("400", IntegrityCheckService.APPLICATION_LOAN_EMPTY));
    }

    @Test
    void loanCheckProcess_whenNoCustomersAndNoCompanies_shouldRegisterLegacyError() {
        application.getLoan().setCustomers(new ArrayList<>());
        application.getLoan().setCompanies(null);
        when(applicationAggregator.enrich(ctx, IntegrityCheckService.SOURCES)).thenReturn(true);

        integrityCheckService.loanCheckProcess(ctx);

        verifyNoInteractions(ratMappingService, applicationService);
        assertThat(ctx.getErrors()).extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("400", IntegrityCheckService.NO_CUSTOMERS_OR_COMPANIES));
    }

    @Test
    void loanCheckProcess_whenOnlyCompanies_shouldProcess() {
        application.getLoan().setCustomers(null);
        allStepsSucceed();
        when(ratMappingService.processRatComplianceData(ctx)).thenReturn(true);
        when(ratMappingService.getScoreResult(ctx)).thenReturn(true);

        integrityCheckService.loanCheckProcess(ctx);

        verify(applicationService).saveApplicationRequest(ctx);
    }

    @Test
    void loanCheckProcess_whenSanctionFails_shouldStopBeforeCompliance() {
        when(applicationAggregator.enrich(ctx, IntegrityCheckService.SOURCES)).thenReturn(true);
        when(ratMappingService.processRatSanctionData(ctx)).thenReturn(false);

        integrityCheckService.loanCheckProcess(ctx);

        verify(ratMappingService, never()).processRatComplianceData(any());
        verify(ratMappingService, never()).getScoreResult(any());
        verifyNoInteractions(applicationService);
    }

    @Test
    void loanCheckProcess_whenComplianceFails_shouldNotScoreNorSave() {
        allStepsSucceed();
        when(ratMappingService.processRatComplianceData(ctx)).thenReturn(false);

        integrityCheckService.loanCheckProcess(ctx);

        verify(ratMappingService, never()).getScoreResult(any());
        verifyNoInteractions(applicationService);
    }

    @Test
    void loanCheckProcess_whenScoreFails_shouldNotSave() {
        allStepsSucceed();
        when(ratMappingService.processRatComplianceData(ctx)).thenReturn(true);
        when(ratMappingService.getScoreResult(ctx)).thenReturn(false);

        integrityCheckService.loanCheckProcess(ctx);

        verifyNoInteractions(applicationService);
    }

    @Test
    void loanCheckProcess_whenRatComplianceSkipped_shouldSkipComplianceAndScoreButSave() {
        application.setSkipCommand(List.of("rat.compliance"));
        allStepsSucceed();

        integrityCheckService.loanCheckProcess(ctx);

        verify(ratMappingService, never()).processRatComplianceData(any());
        verify(ratMappingService, never()).getScoreResult(any());
        verify(applicationService).saveApplicationRequest(ctx);
    }

    @Test
    void loanCheckProcess_whenSaveFails_shouldRegisterError() {
        allStepsSucceed();
        when(ratMappingService.processRatComplianceData(ctx)).thenReturn(true);
        when(ratMappingService.getScoreResult(ctx)).thenReturn(true);
        doThrow(new RuntimeException("db down")).when(applicationService).saveApplicationRequest(ctx);

        integrityCheckService.loanCheckProcess(ctx);

        assertThat(ctx.getErrors()).hasSize(1);
        assertThat(ctx.getErrors().get(0).getCode()).isEqualTo("500");
        assertThat(ctx.getErrors().get(0).getErrorMessage()).contains("db down");
    }

    @Test
    void loanCheckProcess_whenNoApplication_shouldDoNothing() {
        ctx.setApplication(null);

        integrityCheckService.loanCheckProcess(ctx);

        verifyNoInteractions(applicationAggregator, ratMappingService, applicationService);
        assertThat(ctx.getErrors()).isEmpty();
    }
}
