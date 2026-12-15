package com.bnpp.pf.transformation.ratproxy.service;

import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.generalproxyobs.builder.gson.GsonInstance;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.message.ApplicationStatus;
import com.bnp.pf.transformation.commons.api.message.RiskAssessment;
import com.bnp.pf.transformation.commons.api.message.RiskLevel;
import com.bnp.pf.transformation.commons.api.message.input.ApplicantType;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.Customer;
import com.bnpp.pf.transformation.ratproxy.builder.ContextBuilder;
import com.bnpp.pf.transformation.ratproxy.config.MappingConfig;
import com.bnpp.pf.transformation.ratproxy.config.ObjectMapperConfig;
import com.bnpp.pf.transformation.ratproxy.datasource.BNPParibasCloverLeafAPI;
import com.bnpp.pf.transformation.ratproxy.datasource.model.ApplicantScore;
import com.bnpp.pf.transformation.ratproxy.datasource.model.LegalEntityScore;
import com.bnpp.pf.transformation.ratproxy.datasource.model.Loan;
import com.bnpp.pf.transformation.ratproxy.datasource.model.Risk;
import com.bnpp.pf.transformation.ratproxy.entity.CheckLoanComplianceEntity;
import com.bnpp.pf.transformation.ratproxy.entity.CheckLoanSanctionEntity;
import com.bnpp.pf.transformation.ratproxy.repository.CheckLoanComplianceRepository;
import com.bnpp.pf.transformation.ratproxy.repository.CheckLoanSanctionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Clientul CloverLeaf si repository-urile sunt mock; ModelMapper, ObjectMapper si Gson sunt cele reale.
 */
@ExtendWith(MockitoExtension.class)
class RatMappingServiceTest {

    private static final String BUSINESS_KEY = ContextBuilder.BUSINESS_KEY;
    private static final String CUSTOMER_KEY = ContextBuilder.CUSTOMER_KEY;
    private static final String COMPANY_KEY = ContextBuilder.COMPANY_KEY;

    @Mock
    private BNPParibasCloverLeafAPI cloverLeafApi;
    @Mock
    private CheckLoanComplianceRepository loanComplianceRepository;
    @Mock
    private CheckLoanSanctionRepository checkLoanSanctionRepo;

    private RatMappingService ratMappingService;
    private Application application;
    private ProxyContext ctx;

    @BeforeEach
    void setUp() {
        ratMappingService = new RatMappingService(cloverLeafApi, loanComplianceRepository, checkLoanSanctionRepo,
                new ObjectMapperConfig().objectMapper(), new MappingConfig().modelMapper(), GsonInstance.createGson());
        application = ContextBuilder.application("BV");
        ctx = ContextBuilder.context(application);
    }

    private CheckLoanSanctionEntity savedSanction() {
        ArgumentCaptor<CheckLoanSanctionEntity> entity = ArgumentCaptor.forClass(CheckLoanSanctionEntity.class);
        verify(checkLoanSanctionRepo).save(entity.capture());
        return entity.getValue();
    }

    private static ApplicantScore applicantScore(String applicantId, String risk, boolean hasAlerts) {
        return ApplicantScore.builder().applicantId(applicantId).risk(risk).score(10).reason("reason").hasAlerts(hasAlerts).build();
    }

    // =====================================================================================
    // Sanction
    // =====================================================================================
    @Test
    void processRatSanctionData_whenApiAnswers_shouldSaveRowWithResponse() {
        when(cloverLeafApi.putSanctionWithHttpMessages(eq(BUSINESS_KEY), any(Loan.class))).thenReturn(true);

        assertThat(ratMappingService.processRatSanctionData(ctx)).isTrue();

        CheckLoanSanctionEntity saved = savedSanction();
        assertThat(saved.getBusinessKey()).isEqualTo(BUSINESS_KEY);
        assertThat(saved.getFlowId()).isEqualTo(ContextBuilder.FLOW_ID);
        assertThat(saved.getRatResponse()).isTrue();
        assertThat(saved.getRequestLoanJson()).contains("EUR");
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void processRatSanctionData_mapsDirectlyOnTheApplicationInContext() {
        when(cloverLeafApi.putSanctionWithHttpMessages(eq(BUSINESS_KEY), any(Loan.class))).thenReturn(true);

        ratMappingService.processRatSanctionData(ctx);

        // Fara deepClone (decizia echipei): UNKNOWN pus de maparea pe clienti (holder BV) ramane pe aplicatie.
        Customer customer = application.getLoan().getCustomers().get(0);
        assertThat(customer.getApplicantType()).isEqualTo(ApplicantType.UNKNOWN.getApplicant());
    }

    @Test
    void processRatSanctionData_whenApiFails_shouldRegisterErrorAndSaveRowWithResponseFalse() {
        when(cloverLeafApi.putSanctionWithHttpMessages(eq(BUSINESS_KEY), any(Loan.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "CloverLeaf down"));

        assertThat(ratMappingService.processRatSanctionData(ctx)).isFalse();

        assertThat(ctx.getErrors()).hasSize(1);
        assertThat(ctx.getErrors().get(0).getCode()).isEqualTo("503");
        assertThat(ctx.getErrors().get(0).getErrorMessage())
                .contains("RAT External API replied with error message", BUSINESS_KEY, ContextBuilder.FLOW_ID, "CloverLeaf down");
        CheckLoanSanctionEntity saved = savedSanction();
        assertThat(saved.getRatResponse()).isFalse();
        assertThat(saved.getErrorHandlerJson()).contains("CloverLeaf down");
    }

    @Test
    void processRatSanctionData_whenApiFailsWithoutStatus_shouldUseCode500() {
        when(cloverLeafApi.putSanctionWithHttpMessages(eq(BUSINESS_KEY), any(Loan.class)))
                .thenThrow(new IllegalStateException("boom"));

        assertThat(ratMappingService.processRatSanctionData(ctx)).isFalse();

        assertThat(ctx.getErrors()).extracting(Error::getCode).containsExactly("500");
    }

    @Test
    void processRatSanctionData_whenMappingFails_shouldRegisterErrorWithoutCallingTheApi() {
        application.getLoan().setBroker(null);

        assertThat(ratMappingService.processRatSanctionData(ctx)).isFalse();

        verifyNoInteractions(cloverLeafApi, checkLoanSanctionRepo);
        assertThat(ctx.getErrors()).hasSize(1);
        assertThat(ctx.getErrors().get(0).getCode()).isEqualTo("400");
        assertThat(ctx.getErrors().get(0).getErrorMessage()).startsWith("Exception occurred while Loan Mapping");
    }

    // =====================================================================================
    // Compliance
    // =====================================================================================
    @Test
    void processRatComplianceData_whenNotPrivateUse_shouldCallComplianceAndSaveRow() {
        when(cloverLeafApi.putComplianceWithHttpMessages(eq(BUSINESS_KEY), any(Loan.class))).thenReturn(true);

        assertThat(ratMappingService.processRatComplianceData(ctx)).isTrue();

        verify(cloverLeafApi, never()).putComplianceCompanyWithHttpMessages(any(), any());
        ArgumentCaptor<CheckLoanComplianceEntity> entity = ArgumentCaptor.forClass(CheckLoanComplianceEntity.class);
        verify(loanComplianceRepository).save(entity.capture());
        assertThat(entity.getValue().getRatResponse()).isTrue();
    }

    @Test
    void processRatComplianceData_whenPrivateUse_shouldCallCompanyCompliance() {
        application.setCollateralIsPrivateUse(true);
        when(cloverLeafApi.putComplianceCompanyWithHttpMessages(eq(BUSINESS_KEY), any(Loan.class))).thenReturn(true);

        assertThat(ratMappingService.processRatComplianceData(ctx)).isTrue();

        verify(cloverLeafApi, never()).putComplianceWithHttpMessages(any(), any());
    }

    @Test
    void processRatComplianceData_whenApiFails_shouldRegisterErrorAndSaveRowWithResponseFalse() {
        when(cloverLeafApi.putComplianceWithHttpMessages(eq(BUSINESS_KEY), any(Loan.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "bad loan"));

        assertThat(ratMappingService.processRatComplianceData(ctx)).isFalse();

        assertThat(ctx.getErrors()).extracting(Error::getCode).containsExactly("400");
        ArgumentCaptor<CheckLoanComplianceEntity> entity = ArgumentCaptor.forClass(CheckLoanComplianceEntity.class);
        verify(loanComplianceRepository).save(entity.capture());
        assertThat(entity.getValue().getRatResponse()).isFalse();
        verifyNoInteractions(checkLoanSanctionRepo);
    }

    // =====================================================================================
    // Score
    // =====================================================================================
    @Test
    void getScoreResult_whenApplicantFound_shouldAddRiskAssessmentOnCustomerAndScoringResult() {
        Customer customer = application.getLoan().getCustomers().get(0);
        customer.setSupplierData(Map.of("PartyType", "P"));
        when(cloverLeafApi.getScoreWithHttpMessages(BUSINESS_KEY)).thenReturn(Risk.builder()
                .applicationId(BUSINESS_KEY).loanStatus("Accepted")
                .applicants(List.of(applicantScore(CUSTOMER_KEY, "low", false)))
                .build());

        assertThat(ratMappingService.getScoreResult(ctx)).isTrue();

        assertThat(application.getScoringResult().getApplicationStatus()).isEqualTo(ApplicationStatus.ACCEPTED);
        assertThat(application.getScoringResult().getRiskAssessments()).hasSize(1);
        RiskAssessment riskAssessment = application.getScoringResult().getRiskAssessments().get(0);
        assertThat(riskAssessment.getClassificationInstrumentCode()).isEqualTo("rat.compliance");
        assertThat(riskAssessment.getClassificationInstrumentName()).isEqualTo("RAT compliance");
        assertThat(riskAssessment.getCustomerBusinessKey()).isEqualTo(CUSTOMER_KEY);
        assertThat(riskAssessment.getRiskLevel()).isEqualTo(RiskLevel.LOW);
        assertThat(riskAssessment.getClassificationResults())
                .containsEntry("HasAlerts", "false")
                .containsEntry("Score", "10")
                .containsEntry("MediumRiskOrAlerts", "false")
                .containsEntry("MediumRiskOrAlertsOrOnHold", "false")
                .containsEntry("OrgPartyType", "P");
        assertThat(customer.getRiskAssessments()).containsExactly(riskAssessment);
        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void getScoreResult_whenApplicantNotInApplication_shouldIgnoreIt() {
        when(cloverLeafApi.getScoreWithHttpMessages(BUSINESS_KEY)).thenReturn(Risk.builder()
                .applicationId(BUSINESS_KEY).loanStatus("Accepted")
                .applicants(List.of(applicantScore("UNKNOWN-KEY", "high", true)))
                .build());

        assertThat(ratMappingService.getScoreResult(ctx)).isTrue();

        // Ca in legacy: nu se adauga si nu schimba statusul (cloud il adauga pe un Customer gol).
        assertThat(application.getScoringResult().getRiskAssessments()).isNullOrEmpty();
        assertThat(application.getScoringResult().getApplicationStatus()).isEqualTo(ApplicationStatus.ACCEPTED);
    }

    @Test
    void getScoreResult_whenMediumRiskOrAlerts_shouldPutTheApplicationOnHold() {
        when(cloverLeafApi.getScoreWithHttpMessages(BUSINESS_KEY)).thenReturn(Risk.builder()
                .applicationId(BUSINESS_KEY).loanStatus("OnHold")
                .applicants(List.of(applicantScore(CUSTOMER_KEY, "Medium", false)))
                .legalEntities(List.of(LegalEntityScore.builder().applicantId(COMPANY_KEY).risk("low").hasAlerts(true).build()))
                .build());

        assertThat(ratMappingService.getScoreResult(ctx)).isTrue();

        assertThat(application.getScoringResult().getApplicationStatus()).isEqualTo(ApplicationStatus.ON_HOLD);
        assertThat(application.getScoringResult().getRiskAssessments())
                .extracting(RiskAssessment::getCustomerBusinessKey, RiskAssessment::getRiskLevel)
                .containsExactly(tuple(CUSTOMER_KEY, RiskLevel.MEDIUM), tuple(COMPANY_KEY, RiskLevel.LOW));
        assertThat(application.getLoan().getCompanies().get(0).getRiskAssessments()).hasSize(1);
        assertThat(application.getScoringResult().getRiskAssessments().get(1).getClassificationResults())
                .containsEntry("MediumRiskOrAlerts", "true")
                .containsEntry("MediumRiskOrAlertsOrOnHold", "true")
                .doesNotContainKey("Score");
    }

    @Test
    void getScoreResult_whenCustomerHasImmutableRiskAssessments_shouldStillAdd() {
        Customer customer = application.getLoan().getCustomers().get(0);
        RiskAssessment scal = new RiskAssessment();
        customer.setRiskAssessments(List.of(scal));
        when(cloverLeafApi.getScoreWithHttpMessages(BUSINESS_KEY)).thenReturn(Risk.builder()
                .applicationId(BUSINESS_KEY).loanStatus("Accepted")
                .applicants(List.of(applicantScore(CUSTOMER_KEY, "low", false)))
                .build());

        assertThat(ratMappingService.getScoreResult(ctx)).isTrue();

        assertThat(customer.getRiskAssessments()).hasSize(2).first().isSameAs(scal);
    }

    @Test
    void getScoreResult_whenNoRisk_shouldLeaveTheApplicationUnchanged() {
        when(cloverLeafApi.getScoreWithHttpMessages(BUSINESS_KEY)).thenReturn(null);

        assertThat(ratMappingService.getScoreResult(ctx)).isTrue();

        assertThat(application.getScoringResult()).isNull();
    }

    @Test
    void getScoreResult_whenApiFails_shouldRegisterError() {
        when(cloverLeafApi.getScoreWithHttpMessages(BUSINESS_KEY))
                .thenThrow(new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "score down"));

        assertThat(ratMappingService.getScoreResult(ctx)).isFalse();

        assertThat(ctx.getErrors()).extracting(Error::getCode).containsExactly("500");
        assertThat(application.getScoringResult()).isNull();
    }

    // =====================================================================================
    // Risk level
    // =====================================================================================
    @Test
    void getRiskLevel_shouldIgnoreCaseAndDefaultToHigh() {
        assertThat(ratMappingService.getRiskLevel("medium")).isEqualTo(RiskLevel.MEDIUM);
        assertThat(ratMappingService.getRiskLevel("LOW")).isEqualTo(RiskLevel.LOW);
        assertThat(ratMappingService.getRiskLevel("High")).isEqualTo(RiskLevel.HIGH);
        assertThat(ratMappingService.getRiskLevel("")).isEqualTo(RiskLevel.HIGH);
        assertThat(ratMappingService.getRiskLevel(null)).isEqualTo(RiskLevel.HIGH);
    }
}
