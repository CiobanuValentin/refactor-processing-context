// REFERINTA - cod existent (cloud, bkrckiproxy, branch arval), transcris din pozele din 07.12.
// Nu se compileaza si poate contine erori de transcriere. Importurile nu erau vizibile; liniile taiate: /* ...taiat */.
// ATENTIE: "application" este camp al unui bean singleton, scris de fluxul granting si citit de fluxul Arval.
package com.bnpp.pf.transformation.ckiproxy.service;

/* ...adnotari (liniile 22-24 nevazute) */
@Getter
@Setter
public class CkiNullOrEmptyCheckService {

    private final GeneralNullOrEmptyCheckService generalNullOrEmptyCheckService;
    private final ApplicationBuilderPG applicationBuilderPG;
    private final ApplicationService applicationService;

    private Application application;

    public void businessKeyFlowIdEmptyCheck(ProcessingContext processingContext, OrchestrationMessage orchestrationMessage, String proxyName) {
        application = processingContext.getApplication();

        if (!generalNullOrEmptyCheckService.businessKeyFlowIdEmptyCheck(processingContext, proxyName)) {
            application = applicationBuilderPG.buildApplication(processingContext, processingContext.getBusinessKey(), processingContext.getFlowId(), application, pr/* ...taiat */);
            applicationService.saveApplicationRequest(application, orchestrationMessage, processingContext.getApplicationJson(), processingContext);
            log.info("Saved Application object in postgres db for business key {} and flowId {}", processingContext.getBusinessKey(), processingContext.getFlowId());
        }
    }

    public void arvalSaveApplication(ArvalOrchestrationMessage arvalOrchestrationMessage, ArvalProcessingContext arvalProcessingContext) {
        applicationService.arvalSaveApplicationRequest(application, arvalOrchestrationMessage, arvalProcessingContext.getApplicationJson(), arvalProcessingContext);
        log.info("Saved Application object that comes from arvalOrchestrationMessage in postgres db for business key {} and flowId {}", arvalProcessingContext.getBus/* ...taiat */);
    }

    public Loan loanCheck(ProcessingContext processingContext) {

        Loan loan = application.getLoan();
        Optional.ofNullable(loan)
                .ifPresentOrElse(loanPresent -> {
                            //If both customers and companies lists are empty, we can't process
                            if (CollectionUtils.isEmpty(loanPresent.getCustomers()) && CollectionUtils.isEmpty(loanPresent.getCompanies())) {
                                //When the customers list AND the companies list is empty, the proxy will just skip by returning an OK in order to not block the scor/* ...taiat */
                                log.warn("No Customers or companies found for business key {}", processingContext.getBusinessKey());
                            }
                        },
                        () -> generalNullOrEmptyCheckService.loanNotPresent(processingContext));

        return loan;
    }
}
