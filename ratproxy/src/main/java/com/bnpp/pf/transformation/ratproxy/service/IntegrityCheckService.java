package com.bnpp.pf.transformation.ratproxy.service;

import com.bnp.pf.transformation.commons.api.generalproxyobs.aggregation.ApplicationAggregator;
import com.bnp.pf.transformation.commons.api.generalproxyobs.aggregation.ProxySource;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.Loan;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

/**
 * Inlocuieste RatNullOrEmptyCheckService si ApplicationBuilderPG (cloud) si partea de business din RATProxyListener
 * legacy. Fara stare: aplicatia sta in context, nu intr-un camp al bean-ului (cloud: camp "application" pe singleton).
 *
 * Pasi: agregare -> loan -> clienti/companii -> sanction -> compliance -> score -> salvarea aplicatiei.
 * Un pas esuat opreste pasii urmatori; eroarea e deja in context, iar raspunsul va fi KO plus error, ca in legacy.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IntegrityCheckService {

    static final String APPLICATION_LOAN_EMPTY = "Application Loan is empty";
    static final String NO_CUSTOMERS_OR_COMPANIES = "There are no customers or companies in the application";

    private static final String BAD_REQUEST = "400";
    private static final String INTERNAL_ERROR = "500";

    /** Ordinea din legacy (ApplicationBuilder, common-api-1.23.jar); cloud avea alta ordine (ApplicationBuilderPG). */
    static final List<ProxySource> SOURCES = List.of(
            ProxySource.SCAL_PERSON, ProxySource.SCAL_PERSON_INITIAL, ProxySource.SCAL_ENTITY,
            ProxySource.DNB, ProxySource.RVDR, ProxySource.VIS,
            ProxySource.EVA_PERSON, ProxySource.EVA_COMPANY, ProxySource.CKI, ProxySource.EVENT_INDICATOR);

    private final ApplicationAggregator applicationAggregator;
    private final RatMappingService ratMappingService;
    private final ApplicationService applicationService;

    public void loanCheckProcess(ProxyContext ctx) {
        Application application = ctx.getApplication();
        if (Objects.isNull(application)) {
            log.warn("No application in context for businessKey {}, skipping loan check", ctx.getBusinessKey());
            return;
        }

        // TODO (Arval NL): ca la sed, de confirmat daca rat ruleaza pe flow-urile Arval si de unde vine atunci aplicatia.
        if (!applicationAggregator.enrich(ctx, SOURCES)) {
            return;
        }
        log.info("Application build for businesskey {}", ctx.getBusinessKey());

        Loan loan = application.getLoan();
        if (Objects.isNull(loan)) {
            log.error("Application with Business key {} is empty", ctx.getBusinessKey());
            ctx.addError(BAD_REQUEST, APPLICATION_LOAN_EMPTY);
            return;
        }
        if (CollectionUtils.isEmpty(loan.getCustomers()) && CollectionUtils.isEmpty(loan.getCompanies())) {
            log.error("There are no customers or companies int the application with the business key {}", ctx.getBusinessKey());
            ctx.addError(BAD_REQUEST, NO_CUSTOMERS_OR_COMPANIES);
            return;
        }

        log.info("Processing Application {}", ctx.getBusinessKey());
        if (!ratMappingService.processRatSanctionData(ctx)) {
            return;
        }

        // TODO: de confirmat cu echipa. In legacy pasii erau doar sanction si score: compliance nu era apelat, iar
        // skipCommand nu exista. Compliance si conditia de skip au aparut in cloud si sunt pastrate.
        if (!isComplianceSkipped(application)
                && !(ratMappingService.processRatComplianceData(ctx) && ratMappingService.getScoreResult(ctx))) {
            return;
        }

        // FIX fata de cloud: aplicatia se salveaza si cand rat.compliance e sarit (in cloud nu se salva deloc).
        saveApplication(ctx);
    }

    private static boolean isComplianceSkipped(Application application) {
        List<String> skipCommands = application.getSkipCommand();
        return CollectionUtils.isNotEmpty(skipCommands) && skipCommands.contains(RatMappingService.RAT_COMPLIANCE);
    }

    private void saveApplication(ProxyContext ctx) {
        try {
            applicationService.saveApplicationRequest(ctx);
        } catch (RuntimeException e) {
            String message = "Error occurred when trying to save application to database. Business Key "
                    + ctx.getBusinessKey() + ", flow ID " + ctx.getFlowId() + ": " + e.getMessage();
            log.error(message, e);
            ctx.addError(INTERNAL_ERROR, message);
        }
    }
}
