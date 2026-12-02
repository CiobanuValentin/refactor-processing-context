// REFERINTA - cod existent (cloud, bkrevaproxy, branch feature/proxy-refactorization-2.0), transcris din pozele din 02.12.
// Nu se compileaza si poate contine erori de transcriere. Importurile nu erau vizibile.
package com.bnp.pf.transformation.evaproxy.service;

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
            log.warn("No application in context for businessKey {}, skipping loan check",
                    processingContext.getBusinessKey());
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
            log.warn("No customers or companies found for businessKey {}", processingContext.getBusinessKey());
            return;
        }

        if (hasCustomerWithoutBirthDate(loan)) {
            registerValidationError(processingContext,
                    "Unable to process EVA data. Birth date is missing for a customer in Application with businessKey: "
                            + processingContext.getBusinessKey());
            return;
        }

        mappingService.checkEva(processingContext, loan);
    }

    private static boolean hasCustomerWithoutBirthDate(Loan loan) {
        return !CollectionUtils.isEmpty(loan.getCustomers()) && loan.getCustomers().stream()
                .filter(customer -> !COMPANY_PERSON.getApplicant().equals(customer.getApplicantType()))
                .anyMatch(customer -> customer.getBirthDate() == null);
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
            registerErrorSignal(processingContext, message);
            return false;
        }
    }

    private void registerValidationError(ProcessingContext processingContext, String message) {
        log.error(message);
        collectError.addError(processingContext, String.valueOf(HttpStatus.BAD_REQUEST.value()), message);
        registerErrorSignal(processingContext, message);
    }

    private void registerErrorSignal(ProcessingContext processingContext, String message) {
        processingContext.getErrorMap().put(ERROR_MESSAGE + processingContext.getIndex().getAndIncrement(), message);
        collectError.addErrorSignal(processingContext, processingContext.getErrorMessage());
    }
}
