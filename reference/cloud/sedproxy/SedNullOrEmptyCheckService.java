// REFERINTA - cloud sedproxy (branch arval-process-context), transcris din poza din 14.12 (liniile 32-72, complet).
// Nu se compileaza. Liniile taiate in poza: /* ...taiat */. Importurile si adnotarile nu erau vizibile.
package com.bnpp.pf.transformation.sedproxy.service;

public class SedNullOrEmptyCheckService {

    private final SedMappingService mappingService;
    private final ModelMapper modelMapper;
    private final CollectError collectError;
    private final ApplicationBuilderPG applicationBuilderPG;
    private final SedProcessorService sedProcessorService;
    private final GeneralNullOrEmptyCheckService generalNullOrEmptyCheckService;
    private final ApplicationService applicationService;

    private Gson gson = GsonInstance.createGson();

    public void businessKeyFlowIdEmptyCheck(OrchestrationMessage orchestrationMessage, ProcessingContext processingContext, String proxyName) {

        // ATENTIE: agregarea se face doar cand flow-ul NU este Arval NL (legacy: doar pe Arval NL).
        if (!generalNullOrEmptyCheckService.businessKeyFlowIdEmptyCheck(processingContext, proxyName) && !processingContext.getFlowId().startsWith(ARVAL_NL_FLOW_ID_PREFIX)) {
            processingContext.setApplication( applicationBuilderPG.buildApplication(processingContext.getBusinessKey(), processingContext.getFlowId(), processingContext.getApplication(), processingConte/* ...taiat */));
            log.info("Updated Application object in postgres db for business key {} and flowId {}", processingContext.getBusinessKey(), processingContext.getFlowId());
        }
        applicationService.saveApplicationRequest(processingContext.getApplication(), orchestrationMessage, processingContext.getApplicationJson(), processingContext);
    }

    public void loanCheckProcessor(ProcessingContext processingContext) {
        Loan loan = processingContext.getApplication().getLoan();
        Optional.ofNullable(loan)
                .ifPresentOrElse(loanPresent -> {
                            //If both customers and companies lists are empty, we can't process
                            if (CollectionUtils.isEmpty(loanPresent.getCustomers()) && CollectionUtils.isEmpty(loanPresent.getCompanies())) {
                                String message = "Unable to add SED data. There are no customers or companies in the application with businessKey: " + processingContext.getBusinessKey();
                                log.error(message);
                                collectError.addError(processingContext, String.valueOf(HttpStatus.BAD_REQUEST.value()), message);
                                processingContext.getErrorMap().put(ERROR_MESSAGE + processingContext.getIndex().getAndIncrement(), message);
                                collectError.addErrorSignal(processingContext, processingContext.getErrorMessage());
                            } else {
                                sedProcessorService.processor(processingContext.getApplication(), processingContext.getFlowId(), processingContext.getIndex(), processingContext.getErrorMessage(), proces/* ...taiat */);
                            }
                        },
                        () -> generalNullOrEmptyCheckService.loanNotPresent(processingContext)
                );
    }
}
