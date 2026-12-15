package com.bnpp.pf.transformation.ratproxy.service;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.message.ApplicationStatus;
import com.bnp.pf.transformation.commons.api.message.RiskAssessment;
import com.bnp.pf.transformation.commons.api.message.RiskLevel;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.Customer;
import com.bnp.pf.transformation.commons.api.message.input.Organisation;
import com.bnp.pf.transformation.commons.api.message.output.ScoringResult;
import com.bnpp.pf.transformation.ratproxy.datasource.BNPParibasCloverLeafAPI;
import com.bnpp.pf.transformation.ratproxy.datasource.model.ApplicantScore;
import com.bnpp.pf.transformation.ratproxy.datasource.model.LegalEntityScore;
import com.bnpp.pf.transformation.ratproxy.datasource.model.Loan;
import com.bnpp.pf.transformation.ratproxy.datasource.model.Risk;
import com.bnpp.pf.transformation.ratproxy.entity.CheckLoanComplianceEntity;
import com.bnpp.pf.transformation.ratproxy.entity.CheckLoanSanctionEntity;
import com.bnpp.pf.transformation.ratproxy.repository.CheckLoanComplianceRepository;
import com.bnpp.pf.transformation.ratproxy.repository.CheckLoanSanctionRepository;
import com.bnpp.pf.transformation.ratproxy.utils.mapper.LoanMapping;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.MapUtils;
import org.apache.commons.lang3.StringUtils;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.MEDIUM_RISK_OR_ALERTS_OR_ON_HOLD;

/**
 * Cei trei pasi catre CloverLeaf: sanction, compliance si score. Fiecare intoarce false daca a esuat, dupa ce a pus
 * eroarea in context; niciunul nu arunca pentru o eroare de mapare sau a API-ului.
 *
 * Logica e cea din legacy (RatMappingService + RATProxyListener). Fata de cloud:
 *  - un rezultat de scor se adauga doar pentru clientii gasiti in aplicatie, ca in legacy (cloud: si pentru cei
 *    negasiti, pe un Customer gol);
 *  - fara deepClone-ul din legacy (decizia echipei, 11.12): maparea Loan lucreaza direct pe aplicatia din context,
 *    ca in cloud, deci applicantType si isDirector setate de setRelatedPersons raman si pe aplicatia salvata;
 *  - randul din check_loan_sanction se salveaza o singura data, cu response=false la eroare (legacy: response=false;
 *    cloud: a doua oara, din catch, si la erori din compliance sau score);
 *  - o eroare la serializarea Risk doar se logheaza, ca in legacy (cloud: eroare in context).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RatMappingService {

    static final String RAT_COMPLIANCE = "rat.compliance";
    private static final String BAD_REQUEST = "400";
    private static final String INTERNAL_ERROR = "500";

    private final BNPParibasCloverLeafAPI cloverLeafApi;
    private final CheckLoanComplianceRepository loanComplianceRepository;
    private final CheckLoanSanctionRepository checkLoanSanctionRepo;
    private final ObjectMapper objectMapper;
    private final ModelMapper modelMapper;
    private final Gson gson;

    /**
     * Takes a quotation and stores it in the CloverLeaf REST API
     */
    public boolean processRatSanctionData(ProxyContext ctx) {
        final String businessKey = ctx.getBusinessKey();
        log.info("Process RAT sanction data for businessKey {}", businessKey);

        Loan loan = applicationToRestLoan(ctx, true);
        if (Objects.isNull(loan)) {
            return false;
        }

        boolean succeeded = true;
        Boolean response;
        try {
            response = cloverLeafApi.putSanctionWithHttpMessages(businessKey, loan);
        } catch (RuntimeException e) {
            apiFailed(ctx, e);
            response = false;
            succeeded = false;
        }
        saveCheckLoanSanction(ctx, loan, response);

        log.info("RAT sanction data processed for businessKey {}", businessKey);
        return succeeded;
    }

    /**
     * Takes a quotation and stores it in the CloverLeaf REST API
     */
    public boolean processRatComplianceData(ProxyContext ctx) {
        final String businessKey = ctx.getBusinessKey();
        log.info("Process RAT compliance data for businessKey {}", businessKey);

        Loan loan = applicationToRestLoan(ctx, false);
        if (Objects.isNull(loan)) {
            return false;
        }

        boolean succeeded = true;
        Boolean response;
        try {
            // TODO: de confirmat - "private use" merge pe endpointul de company (identic in legacy si cloud).
            response = ctx.getApplication().isCollateralIsPrivateUse()
                    ? cloverLeafApi.putComplianceCompanyWithHttpMessages(businessKey, loan)
                    : cloverLeafApi.putComplianceWithHttpMessages(businessKey, loan);
        } catch (RuntimeException e) {
            apiFailed(ctx, e);
            response = false;
            succeeded = false;
        }
        saveCheckLoanCompliance(ctx, loan, response);

        log.info("RAT compliance data processed for businessKey {}", businessKey);
        return succeeded;
    }

    /**
     * Create ScoringResult from Quotation
     */
    public boolean getScoreResult(ProxyContext ctx) {
        Application application = ctx.getApplication();
        log.info("Get RAT scores for businessKey: {}", application.getBusinessKey());

        Risk risk;
        try {
            risk = cloverLeafApi.getScoreWithHttpMessages(application.getBusinessKey());
        } catch (RuntimeException e) {
            apiFailed(ctx, e);
            return false;
        }

        log.info("RAT score results received for businessKey: {}", application.getBusinessKey());
        if (Objects.nonNull(risk)) {
            final ScoringResult scoringResult = restRiskToBnpScoringResult(risk, application);
            addRiskAssessment(scoringResult, application);
            application.setScoringResult(scoringResult);
        }
        return true;
    }

    /**
     * Pune fiecare rezultat pe clientul sau compania cu acelasi business key, ca sa ajunga la DES prin sed.
     * Ca in legacy, un rezultat fara client sau companie potrivita nu se pune nicaieri.
     */
    private void addRiskAssessment(ScoringResult scoringResult, Application application) {
        final List<Customer> customers = application.getLoan().getCustomers();
        final List<Organisation> companies = application.getLoan().getCompanies();
        if (Objects.isNull(scoringResult.getRiskAssessments())) {
            return;
        }

        scoringResult.getRiskAssessments().forEach(riskAssessment -> {

            riskAssessment.setClassificationInstrumentCode(RAT_COMPLIANCE);

            //Add results to input customer, to feed to DES
            if (Objects.nonNull(customers)) {
                customers.stream()
                        .filter(customer -> Objects.nonNull(customer) && Objects.equals(customer.getBusinessKey(), riskAssessment.getCustomerBusinessKey()))
                        .findFirst()
                        .ifPresent(customer -> customer.setRiskAssessments(withRiskAssessment(customer.getRiskAssessments(), riskAssessment)));
            }
            if (Objects.nonNull(companies)) {
                companies.stream()
                        .filter(company -> Objects.nonNull(company) && Objects.equals(company.getBusinessKey(), riskAssessment.getCustomerBusinessKey()))
                        .findFirst()
                        .ifPresent(company -> company.setRiskAssessments(withRiskAssessment(company.getRiskAssessments(), riskAssessment)));
            }
            // Legacy adauga rezultatul si pe application.getScoringResult(), dar acesta e inlocuit imediat
            // de setScoringResult in getScoreResult, deci pasul nu avea efect si nu a fost pastrat.
        });
    }

    /** FIX: lucreaza pe o copie, fiindca lista pusa de SCALMapper este imutabila (List.of); null devine lista noua. */
    private static List<RiskAssessment> withRiskAssessment(List<RiskAssessment> current, RiskAssessment riskAssessment) {
        List<RiskAssessment> updated = Objects.isNull(current) ? new ArrayList<>() : new ArrayList<>(current);
        updated.add(riskAssessment);
        return updated;
    }

    /**
     * @return null daca maparea a esuat; eroarea e deja in context
     */
    private Loan applicationToRestLoan(ProxyContext ctx, boolean isSanction) {
        Application application = ctx.getApplication();
        final var loan = application.getLoan();
        if (CollectionUtils.isEmpty(loan.getCustomers()) && CollectionUtils.isEmpty(loan.getCompanies())) {
            String message = "Unable to add RAT data. No valid Customers or Companies found in Application.";
            log.error(message);
            ctx.addError(BAD_REQUEST, message);
            return null;
        }
        try {
            // Fara deepClone (decizia echipei): maparea schimba applicantType si isDirector direct pe aplicatie.
            return LoanMapping.map(application, isSanction);
        } catch (RuntimeException e) {
            String message = "Exception occurred while Loan Mapping " + e.getMessage();
            log.error(message, e);
            ctx.addError(BAD_REQUEST, message);
            return null;
        }
    }

    /**
     * Convert REST API Risk object and it's applicants to BNP ScoringResult
     */
    ScoringResult restRiskToBnpScoringResult(Risk risk, Application inputMessage) {
        log.info("RAT risk assessment processing for applicants {} and Legal Entities {} ", risk.getApplicants(), risk.getLegalEntities());
        var result = new ScoringResult();
        result.setLoanBusinessKey(risk.getApplicationId());
        result.setApplicationStatus(ApplicationStatus.ACCEPTED);//Overall worst case risk for applicants. initiate to accepted.

        String rawResult;
        try {
            rawResult = objectMapper.writeValueAsString(risk);
        } catch (JsonProcessingException e) {
            log.error("Error during the serialization of Risk Object", e);
            rawResult = e.getMessage();
        }

        checkRiskApplicants(risk, inputMessage, rawResult, result);
        checkRiskLegalEntities(risk, rawResult, result);
        return result;
    }

    private void checkRiskApplicants(Risk risk, Application inputMessage, String rawResult, ScoringResult result) {
        //Add REST API applicants to BNP RiskAssessments list
        final List<Customer> customers = inputMessage.getLoan().getCustomers();
        if (CollectionUtils.isEmpty(risk.getApplicants()) || Objects.isNull(customers)) {
            return;
        }
        for (ApplicantScore applicant : risk.getApplicants()) {
            var applicantRisk = getRiskLevel(applicant.getRisk());
            var customer = customers.stream()
                    .filter(customer1 -> Objects.nonNull(customer1) && Objects.equals(customer1.getBusinessKey(), applicant.getApplicantId()))
                    .findFirst()
                    .orElse(null);
            if (Objects.isNull(customer)) {
                continue;
            }
            RiskAssessment riskAssessment = getRiskAssessment(risk, rawResult, applicantRisk, applicant.getApplicantId());
            var classificationResults = new HashMap<String, Object>();
            classificationResults.put("Reason", applicant.getReason());
            classificationResults.put("HasAlerts", applicant.getHasAlerts().toString());
            classificationResults.put("Risk", applicantRisk.getRiskValue());
            final var score = applicant.getScore();
            if (Objects.nonNull(score)) {
                classificationResults.put("Score", score.toString());
            }
            boolean mediumRiskOrAlerts = applicantRisk != RiskLevel.LOW || applicant.getHasAlerts();
            classificationResults.put("MediumRiskOrAlerts", String.valueOf(mediumRiskOrAlerts));
            // TODO: aici "on hold" se compara cu ApplicationStatus.ON_HOLD.getValue(), la legal entities cu "OnHold" (identic in legacy).
            classificationResults.put(MEDIUM_RISK_OR_ALERTS_OR_ON_HOLD, mediumRiskOrAlerts || ApplicationStatus.ON_HOLD.getValue().equals(risk.getLoanStatus()) ? "true" : "false");

            final var supplierData = customer.getSupplierData();
            if (MapUtils.isNotEmpty(supplierData)) {
                classificationResults.put("OrgPartyType", supplierData.get("PartyType"));
            }
            riskAssessment.setClassificationResults(classificationResults);
            result.addRiskAssessment(riskAssessment);
            var scoreReason = getScoreReason(result, applicant.getHasAlerts(), applicant.getReason(), applicantRisk);

            log.info("Individual BusinessKey: {}. RAT score with risk score {} ({}). Alerts found: {}. Loan status {}. TEST : {}",
                    applicant.getApplicantId(), applicantRisk.getRiskValue(), score, scoreReason, risk.getLoanStatus(),
                    riskAssessment.getClassificationResults().get(MEDIUM_RISK_OR_ALERTS_OR_ON_HOLD));
        }
    }

    private void checkRiskLegalEntities(Risk risk, String rawResult, ScoringResult result) {
        // Add legal entities to scoring result if the legal entity is the holder
        if (CollectionUtils.isEmpty(risk.getLegalEntities())) {
            return;
        }
        for (LegalEntityScore legalEntity : risk.getLegalEntities()) {
            var legalEntityRisk = getRiskLevel(legalEntity.getRisk());
            RiskAssessment riskAssessmentLegalEntity = getRiskAssessment(risk, rawResult, legalEntityRisk, legalEntity.getApplicantId());
            var classificationLegalEntityResults = new HashMap<String, Object>();
            classificationLegalEntityResults.put("Reason", legalEntity.getReason());
            classificationLegalEntityResults.put("HasAlerts", legalEntity.getHasAlerts().toString());
            classificationLegalEntityResults.put("Risk", legalEntityRisk.getRiskValue());
            final Integer score = legalEntity.getScore();
            if (Objects.nonNull(score)) {
                classificationLegalEntityResults.put("Score", score.toString());
            }
            boolean mediumRiskOrAlertsLegalEntity = legalEntityRisk != RiskLevel.LOW || legalEntity.getHasAlerts();
            classificationLegalEntityResults.put("MediumRiskOrAlerts", Boolean.toString(mediumRiskOrAlertsLegalEntity));
            boolean mediumRiskOrAlertsOrOnHoldLegalEntity = legalEntityRisk != RiskLevel.LOW || legalEntity.getHasAlerts() || "OnHold".equals(risk.getLoanStatus());
            classificationLegalEntityResults.put(MEDIUM_RISK_OR_ALERTS_OR_ON_HOLD, Boolean.toString(mediumRiskOrAlertsOrOnHoldLegalEntity));
            riskAssessmentLegalEntity.setClassificationResults(classificationLegalEntityResults);
            result.addRiskAssessment(riskAssessmentLegalEntity);

            var scoreReason = getScoreReason(result, legalEntity.getHasAlerts(), legalEntity.getReason(), legalEntityRisk);
            log.info("Legal entity BusinessKey: {}. RAT score with risk score {} ({}). Alerts found: {}. Loan status {}. ",
                    legalEntity.getApplicantId(), legalEntity.getRisk(), score, scoreReason, risk.getLoanStatus());
        }
    }

    // we are receiving the response from rat with below combination, so we are capitalising the first character
    // medium, low, high, Low, Medium, High.
    public RiskLevel getRiskLevel(String risk) {
        if (!StringUtils.isEmpty(risk)) {
            String riskLevel = StringUtils.capitalize(risk.toLowerCase());
            return RiskLevel.getRiskLevel(riskLevel);
        }
        return RiskLevel.HIGH;
    }

    private RiskAssessment getRiskAssessment(Risk risk, String rawResult, RiskLevel applicantRisk, String applicantId) {
        var riskAssessment = new RiskAssessment();

        riskAssessment.setLoanBusinessKey(risk.getApplicationId());
        riskAssessment.setCustomerBusinessKey(applicantId);
        riskAssessment.setRiskLevel(applicantRisk);
        riskAssessment.setClassificationInstrumentName("RAT compliance");
        riskAssessment.setRawResult(rawResult);
        return riskAssessment;
    }

    private String getScoreReason(ScoringResult result, boolean alerts, String reason, RiskLevel applicantRisk) {
        //Current applicant risk is not set to low so set overall worst case risk to OnHold
        if (applicantRisk != RiskLevel.LOW || alerts) {
            result.setApplicationStatus(ApplicationStatus.ON_HOLD);
            return StringUtils.defaultIfEmpty(reason, null);
        }
        return StringUtils.EMPTY;
    }

    private void saveCheckLoanSanction(ProxyContext ctx, Loan loan, Boolean response) {
        CheckLoanSanctionEntity checkLoanSanctionEntity = modelMapper.map(checkLoanDto(ctx, loan, response), CheckLoanSanctionEntity.class);
        checkLoanSanctionRepo.save(checkLoanSanctionEntity);
        log.info("Saving CheckLoanSanctionEntity in table check_loan_sanction for businessKey {}", ctx.getBusinessKey());
    }

    private void saveCheckLoanCompliance(ProxyContext ctx, Loan loan, Boolean response) {
        CheckLoanComplianceEntity checkLoanComplianceEntity = modelMapper.map(checkLoanDto(ctx, loan, response), CheckLoanComplianceEntity.class);
        loanComplianceRepository.save(checkLoanComplianceEntity);
        log.info("Saving CheckLoanComplianceEntity in table check_loan_compliance for businessKey {}", ctx.getBusinessKey());
    }

    private GeneralProxyObsDto checkLoanDto(ProxyContext ctx, Loan loan, Boolean response) {
        GeneralProxyObsDto generalProxyObsDto = new GeneralProxyObsDto();
        generalProxyObsDto.setRequestLoanJson(gson.toJson(loan));
        generalProxyObsDto.setBusinessKey(ctx.getBusinessKey());
        generalProxyObsDto.setFlowId(ctx.getFlowId());
        generalProxyObsDto.setErrorHandlerJson(gson.toJson(ctx.getErrorHandler()));
        generalProxyObsDto.setRatResponse(response);
        return generalProxyObsDto;
    }

    /** Ca in legacy: mesajul cu business key si flow ID; codul e statusul primit de la CloverLeaf, altfel 500. */
    private static void apiFailed(ProxyContext ctx, RuntimeException e) {
        String message = "RAT External API replied with error message for Business Key " + ctx.getBusinessKey()
                + " and flow ID " + ctx.getFlowId() + ": message: " + StringUtils.defaultIfBlank(e.getMessage(), e.toString());
        log.error(message, e);
        String code = e instanceof ResponseStatusException statusException
                ? String.valueOf(statusException.getStatusCode().value())
                : INTERNAL_ERROR;
        ctx.addError(code, message);
    }
}
