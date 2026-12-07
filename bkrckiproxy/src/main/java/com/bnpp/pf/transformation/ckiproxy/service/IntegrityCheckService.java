package com.bnpp.pf.transformation.ckiproxy.service;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.LOAN_EMPTY;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.Loan;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Inlocuieste CkiNullOrEmptyCheckService. Diferente fata de cloud:
 *  - aplicatia NU se mai construieste cu ApplicationBuilderPG (cki nu este agregator): se foloseste aplicatia din
 *    mesaj, ca in celelalte proxy-uri sursa;
 *  - nu mai exista campul "application" pe bean (stare partajata intre mesaje si intre cele doua fluxuri): aplicatia
 *    se citeste din context;
 *  - erorile merg in ProxyContext.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IntegrityCheckService {
    private static final String BAD_REQUEST = "400";
    private static final String INTERNAL_ERROR = "500";

    private final ApplicationService applicationService;
    private final MappingService mappingService;

    /** Fluxul granting: salveaza aplicatia, verifica loan-ul, apoi verificarea CKI. */
    public void loanCheckProcess(ProxyContext ctx) {
        Application application = ctx.getApplication();
        if (Objects.isNull(application)) {
            log.warn("No application in context for businessKey {}, skipping loan check", ctx.getBusinessKey());
            return;
        }

        if (!saveApplication(ctx)) {
            return;
        }

        Loan loan = application.getLoan();
        if (Objects.isNull(loan)) {
            log.error(LOAN_EMPTY);
            ctx.addError(BAD_REQUEST, LOAN_EMPTY);
            return;
        }

        //When the customers list AND the companies list is empty, the proxy will just skip by returning an OK in order to not block the scoring process
        if (CollectionUtils.isEmpty(loan.getCustomers()) && CollectionUtils.isEmpty(loan.getCompanies())) {
            log.warn("No Customers or companies found for business key {}", ctx.getBusinessKey());
            return;
        }

        mappingService.checkCki(ctx, application, loan);
    }

    /** Fluxul Arval (ARVAL_APPLICATION): doar salveaza aplicatia primita in mesaj. */
    public void saveArvalApplication(ProxyContext ctx) {
        if (Objects.isNull(ctx.getApplication())) {
            log.warn("No application in context for businessKey {}, nothing to save", ctx.getBusinessKey());
            return;
        }
        saveApplication(ctx);
    }

    private boolean saveApplication(ProxyContext ctx) {
        try {
            applicationService.saveApplicationRequest(ctx);
            log.info("Saved Application object in postgres db for business key {} and flowId {}", ctx.getBusinessKey(), ctx.getFlowId());
            return true;
        } catch (Exception e) {
            String message = "Error occurred when trying to save application to database. Business Key "
                    + ctx.getBusinessKey() + ", flow ID " + ctx.getFlowId() + ": " + e.getMessage();
            log.error(message, e);
            ctx.addError(INTERNAL_ERROR, message);
            return false;
        }
    }
}
