// Transcris din poze (04.12) - cloud scalproxy, doar referinta.
package com.bnp.pf.transformation.scalproxy.service;

import com.bnp.pf.transformation.commons.api.error.CollectError;
import com.bnp.pf.transformation.commons.api.generalproxyobs.builder.gson.GsonInstance;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProcessingContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.GeneralNullOrEmptyCheckService;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.Loan;
import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.google.gson.Gson;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Component;

import java.util.Objects;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.ERROR_MESSAGE;

@Slf4j
@Component
@RequiredArgsConstructor
public class IntegrityCheckService {
    private final GeneralNullOrEmptyCheckService generalNullOrEmptyCheckService;
    private final CollectError collectError;
    private final ApplicationService applicationService;
    private final MappingService mappingService;
    private final Gson gson = GsonInstance.createGson();

    public void loanCheckProcess(ProcessingContext processingContext, OrchestrationMessage orchestrationMessage) {
        Application application = processingContext.getApplication();
        if (Objects.isNull(application)) {
            log.warn("No application in context for businessKey {}, skipping loan check", processingContext.getBusinessKey());
            return;
        }

        if (!saveApplication(application, processingContext, orchestrationMessage)) {
            return;
        }

        Loan loan = application.getLoan();
        if (Objects.isNull(loan)) {
            generalNullOrEmptyCheckService.loanNotPresent(processingContext);
            return;
        }

        if (CollectionUtils.isEmpty(loan.getCustomers()) && CollectionUtils.isEmpty(loan.getCompanies())) {
            log.warn("There are no customers or companies in the application {}", processingContext.getBusinessKey());
            return;
        }

        mappingService.checkScalProcess(processingContext, loan);
    }

    private boolean saveApplication(Application application, ProcessingContext processingContext,
                                    OrchestrationMessage orchestrationMessage) {
        try {
            String applicationJson = gson.toJson(application);
            applicationService.saveApplicationRequest(application, orchestrationMessage, applicationJson, processingContext);
            return true;
        } catch (Exception e) {
            String message = "Error occurred when trying to save application to database. Business Key "
                    + processingContext.getBusinessKey() + ", flow ID " + processingContext.getFlowId()
                    + ": " + e.getMessage();
            log.error(message, e);
            collectError.addError(processingContext, e);
            processingContext.getErrorMap().put(ERROR_MESSAGE + processingContext.getIndex().getAndIncrement(), message);
            collectError.addErrorSignal(processingContext, processingContext.getErrorMessage());
            return false;
        }
    }
}
