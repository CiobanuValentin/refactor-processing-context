package com.bnpp.pf.transformation.dnbproxy.service;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.DNB;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.DNB_EVENTINDICATOR;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.EVENTINDICATOR;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.EVENTINDICATOR_DNB;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.LOAN_EMPTY;

import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.error.ErrorHandler;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.Loan;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Inlocuieste DnbNullOrEmptyCheckService (cloud) si partea de business din ProxyListener legacy:
 * comanda din Camunda, loan, companii, ordinea pasilor DNB / Event Indicator si erorile care ajung pe topicul de error.
 *
 * Fata de legacy, aplicatia vine acum din mesaj (ProxyContextValidator) si se salveaza in DB inainte de verificari,
 * ca la celelalte proxy-uri; la dnb_eventindicator se publica si erorile DNB (legacy le pierdea); restul e 1:1 cu legacy.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IntegrityCheckService {
    static final String INVALID_COMMAND_SUFFIX =
            " is Not a valid command from CAMUNDA, valid commands are dnb, eventindicator, dnb_eventindicator, eventindicator_dnb";

    private static final Set<String> VALID_COMMANDS = Set.of(DNB, EVENTINDICATOR, DNB_EVENTINDICATOR, EVENTINDICATOR_DNB);
    private static final String BAD_REQUEST = "400";
    private static final String INTERNAL_ERROR = "500";

    private final ApplicationService applicationService;
    private final MappingService mappingService;

    /**
     * @param command comanda din semnal (dnb, eventindicator, dnb_eventindicator, eventindicator_dnb), fara diferenta
     *                intre litere mari si mici, ca in legacy (equalsIgnoreCase)
     */
    public void loanCheckProcess(ProxyContext ctx, String command) {
        Application application = ctx.getApplication();
        if (Objects.isNull(application)) {
            log.warn("No application in context for businessKey {}, skipping loan check", ctx.getBusinessKey());
            return;
        }

        // Legacy: o comanda invalida oprea tot, inainte de orice procesare.
        String validCommand = validCommand(ctx, command);
        if (Objects.isNull(validCommand)) {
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

        // Legacy verifica doar companiile: clientii nu conteaza pentru DNB. Fara companii: OK, ca sa nu blocheze scoring-ul.
        if (CollectionUtils.isEmpty(loan.getCompanies())) {
            log.warn("There are no companies in the application {}", ctx.getBusinessKey());
            return;
        }

        log.info("Processing Application {}", ctx.getBusinessKey());
        registerErrors(ctx, process(ctx, loan, validCommand));
    }

    /** Ordinea din ProxyListener legacy (processDnb, processEventIndicator, processDnbAndEventIndicator, processEventIndicatorAndDnb). */
    private List<ErrorHandler> process(ProxyContext ctx, Loan loan, String command) {
        return switch (command) {
            case DNB -> mappingService.checkCompany(ctx, loan);
            case EVENTINDICATOR -> mappingService.checkEventIndicator(ctx, loan);
            case DNB_EVENTINDICATOR -> {
                // Ambele ruleaza, ca in legacy. Legacy pastra doar erorile Event Indicator si le pierdea pe cele DNB;
                // acum se publica ambele (decis 04.12): intai DNB, apoi Event Indicator.
                List<ErrorHandler> errors = new ArrayList<>(mappingService.checkCompany(ctx, loan));
                errors.addAll(mappingService.checkEventIndicator(ctx, loan));
                yield errors;
            }
            case EVENTINDICATOR_DNB -> {
                // Ca in legacy: DNB ruleaza doar daca Event Indicator nu a avut erori pe nicio companie.
                List<ErrorHandler> eventIndicator = mappingService.checkEventIndicator(ctx, loan);
                yield eventIndicator.isEmpty() ? mappingService.checkCompany(ctx, loan) : eventIndicator;
            }
            default -> throw new IllegalStateException("Unexpected command " + command);
        };
    }

    /** Fiecare eroare de la DNB ajunge pe topicul de error cu mesajul ei, ca in legacy. */
    private void registerErrors(ProxyContext ctx, List<ErrorHandler> errorHandlerList) {
        for (ErrorHandler errors : errorHandlerList) {
            for (Error error : Objects.requireNonNullElse(errors.getErrors(), List.<Error>of())) {
                log.error("External API replied with error message for business Key " + ctx.getBusinessKey()
                        + " and flow ID " + ctx.getFlowId() + ": Code: " + error.getCode()
                        + " / message: " + error.getErrorMessage());
                ctx.addError(error.getCode(), error.getErrorMessage());
            }
        }
    }

    /** @return comanda cu litere mici, sau null daca nu e valida (eroarea e deja in context) */
    private String validCommand(ProxyContext ctx, String command) {
        String normalized = Objects.isNull(command) ? null : command.toLowerCase(Locale.ROOT);
        if (Objects.nonNull(normalized) && VALID_COMMANDS.contains(normalized)) {
            log.debug("{} is a Valid command from CAMUNDA", command);
            return normalized;
        }
        String message = command + INVALID_COMMAND_SUFFIX;
        log.error(message);
        ctx.addError(BAD_REQUEST, message);
        return null;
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
