package com.bnpp.pf.transformation.sedproxy.service;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.LOAN_EMPTY;

import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.message.input.Loan;

/**
 * Pasii sed dupa validare: salvare, verificarea loan-ului, apelul catre DES.
 * Inlocuieste SedNullOrEmptyCheckService si ApplicationBuilderPG din sed. Nu are stare.
 *
 * Sed nu mai agrega (decizia echipei, 16.12): aplicatia din context este cea salvata de ratproxy (deja agregata)
 * sau, pe flow-urile Arval NL, cea salvata de bkrckiproxy - vezi SavedApplicationLoader.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SedProcessingService {

    private static final String BAD_REQUEST = "400";

    private final ApplicationService applicationService;
    private final SedProcessorService sedProcessorService;

    public void process(ProxyContext ctx) {
        applicationService.saveApplicationRequest(ctx);

        Loan loan = ctx.getApplication().getLoan();
        if (loan == null) {
            log.error(LOAN_EMPTY);
            ctx.addError(BAD_REQUEST, LOAN_EMPTY);
            return;
        }
        if (CollectionUtils.isEmpty(loan.getCustomers()) && CollectionUtils.isEmpty(loan.getCompanies())) {
            String message = "Unable to add SED data. There are no customers or companies in the application with businessKey: "
                    + ctx.getBusinessKey();
            log.error(message);
            ctx.addError(BAD_REQUEST, message);
            return;
        }
        sedProcessorService.process(ctx);
    }
}
