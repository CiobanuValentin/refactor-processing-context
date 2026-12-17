package com.bnpp.pf.transformation.sedproxy.service;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.LOAN_EMPTY;

import java.util.List;

import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import com.bnp.pf.transformation.commons.api.generalproxyobs.aggregation.ApplicationAggregator;
import com.bnp.pf.transformation.commons.api.generalproxyobs.aggregation.ProxySource;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.message.input.Loan;

/**
 * Pasii sed dupa validare: (doar Arval NL) rezultatele CKI, salvare, verificarea loan-ului, apelul catre DES.
 * Inlocuieste SedNullOrEmptyCheckService si ApplicationBuilderPG din sed. Nu are stare.
 *
 * De unde vine aplicatia (SavedApplicationLoader):
 *  - flow obisnuit: din ratproxy, deja agregata din cele 6 proxy-uri si cu rezultatele rat - aici nu se mai agrega;
 *  - flow Arval NL: din bkrckiproxy, asa cum a venit pe ARVAL_APPLICATION. Rezultatele verificarii CKI nu sunt pe ea
 *    (cki le tine in randurile lui, CHECK_CKI_REQUEST_AND_RESPONSE), deci se aduc aici cu GET /checkCki si se mapeaza
 *    pe aplicatie (risk assessment "bkr" pe clienti, citit de SedMappingService.addBKRData). Legacy facea la fel pe
 *    Arval: applicationBuilder.buildApplication. Pe Arval participa doar cki, deci se cere doar sursa CKI.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SedProcessingService {

    private static final String BAD_REQUEST = "400";

    /** Pe flow Arval NL ruleaza doar cki inaintea sed. */
    static final List<ProxySource> ARVAL_SOURCES = List.of(ProxySource.CKI);

    private final ApplicationAggregator applicationAggregator;
    private final ApplicationService applicationService;
    private final SedProcessorService sedProcessorService;

    public void process(ProxyContext ctx) {
        // Daca rezultatele CKI nu pot fi luate, enrich inregistreaza eroarea si procesarea se opreste (KO).
        if (ctx.isArvalNlFlow() && !applicationAggregator.enrich(ctx, ARVAL_SOURCES)) {
            return;
        }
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
