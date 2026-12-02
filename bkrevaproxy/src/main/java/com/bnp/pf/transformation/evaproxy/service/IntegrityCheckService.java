package com.bnp.pf.transformation.evaproxy.service;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.LOAN_EMPTY;
import static com.bnp.pf.transformation.commons.api.model.ApplicantType.COMPANY_PERSON;

import java.util.Objects;

import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// TODO: importul pentru ApplicantType este presupus - pastreaza-l pe cel din clasa actuala.
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.Loan;

/** Aceleasi verificari, in aceeasi ordine, ca in cloud; erorile merg in ProxyContext. */
@Slf4j
@Component
@RequiredArgsConstructor
public class IntegrityCheckService {
    private static final String BAD_REQUEST = "400";
    private static final String INTERNAL_ERROR = "500";

    private final ApplicationService applicationService;
    private final MappingService mappingService;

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

        if (CollectionUtils.isEmpty(loan.getCustomers()) && CollectionUtils.isEmpty(loan.getCompanies())) {
            log.warn("No customers or companies found for businessKey {}", ctx.getBusinessKey());
            return;
        }

        if (hasCustomerWithoutBirthDate(loan)) {
            String message = "Unable to process EVA data. Birth date is missing for a customer in Application with businessKey: "
                    + ctx.getBusinessKey();
            log.error(message);
            ctx.addError(BAD_REQUEST, message);
            return;
        }

        mappingService.checkEva(ctx, loan);
    }

    private static boolean hasCustomerWithoutBirthDate(Loan loan) {
        return !CollectionUtils.isEmpty(loan.getCustomers()) && loan.getCustomers().stream()
                .filter(customer -> !COMPANY_PERSON.getApplicant().equals(customer.getApplicantType()))
                .anyMatch(customer -> customer.getBirthDate() == null);
    }

    private boolean saveApplication(ProxyContext ctx) {
        try {
            applicationService.saveApplicationRequest(ctx);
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
