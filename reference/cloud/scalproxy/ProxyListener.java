// Transcris din poze (04.12) - cloud scalproxy, doar referinta.
package com.bnp.pf.transformation.scalproxy.controller;

import com.bnp.pf.transformation.commons.api.error.CollectError;
import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.error.ErrorHandler;
import com.bnp.pf.transformation.commons.api.exception.ProcessingFailedException;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProcessingContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.GeneralNullOrEmptyCheckService;
import com.bnp.pf.transformation.commons.api.generalproxyobs.util.LocalDateTimeUtils;
import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnp.pf.transformation.orchestrator.avro.Signal;
import com.bnp.pf.transformation.scalproxy.kafka.KafkaPublisher;
import com.bnp.pf.transformation.scalproxy.service.IntegrityCheckService;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.*;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProxyListener {
    private static final String STATUS = "STATUS";

    private final KafkaPublisher kafkaPublisher;
    private final IntegrityCheckService integrityCheckService;
    private final GeneralNullOrEmptyCheckService generalNullOrEmptyCheckService;
    private final ApplicationService applicationService;
    private final CollectError collectError;

    @Value("${kafka.producers[0].topic}")
    private String statusTopic;

    @Value("${kafka.producers[1].topic}")
    private String errorTopic;

    @Value("${app.version:unknown}")
    private String version;

    @Value("${proxy-name}")
    private String proxyName;

    @KafkaListener(topics = "${kafka.consumers[0].topic}", containerFactory = "#{kafkaListenerContainerFactory['${kafka.consumers[0].topic}']}")
    public void consume(@Payload @NonNull OrchestrationMessage orchestrationMessage,
                        @Header(name = CORRELATION_HEADER, required = false) String correlation,
                        @Header(KafkaHeaders.RECEIVED_TOPIC) String receivedTopic,
                        @Header(KafkaHeaders.RECEIVED_PARTITION) int receivedPartition,
                        @Header(KafkaHeaders.OFFSET) long receivedOffset) {
        log.info("CONSUME topic = {}, partition = {}, offset = {}, correlation = {}",
                receivedTopic, receivedPartition, receivedOffset, correlation);
        log.info("Received orchestration message from GrantingAPI {}", orchestrationMessage);

        ProcessingContext processingContext = new ProcessingContext();
        processingContext.getIndex().set(1);

        try {
            if (!passesMessageChecks(processingContext, orchestrationMessage, correlation)) {
                rejectBeforeProcessing(processingContext, correlation, eventTime(orchestrationMessage));
                return;
            }

            integrityCheckService.loanCheckProcess(processingContext, orchestrationMessage);

            LocalDateTime eventTime = eventTime(orchestrationMessage);
            if (hasErrors(processingContext)) {
                updateApplicationStatus(processingContext, KO);
                publishStatus(processingContext, correlation, KO, eventTime);
                publishErrors(processingContext, correlation, eventTime);
            } else {
                updateApplicationStatus(processingContext, OK);
                publishStatus(processingContext, correlation, OK, eventTime);
            }
        } catch (RuntimeException e) {
            throw new ProcessingFailedException(processingContext, e.getMessage(), e);
        }
    }

    private boolean passesMessageChecks(ProcessingContext processingContext, OrchestrationMessage orchestrationMessage,
                                        String correlation) {
        generalNullOrEmptyCheckService.correlationEmptyCheck(processingContext, correlation, proxyName, orchestrationMessage);
        if (!hasErrors(processingContext)) {
            generalNullOrEmptyCheckService.applicationEmptyCheck(processingContext);
        }
        if (!hasErrors(processingContext)) {
            generalNullOrEmptyCheckService.businessKeyFlowIdEmptyCheck(processingContext, proxyName);
        }
        return !hasErrors(processingContext);
    }

    private void rejectBeforeProcessing(ProcessingContext processingContext, String correlation, LocalDateTime eventTime) {
        if (Objects.nonNull(correlation)) {
            publishStatus(processingContext, correlation, KO, eventTime);
        }
        publishErrors(processingContext, correlation, eventTime);
    }

    private void updateApplicationStatus(ProcessingContext processingContext, String status) {
        try {
            applicationService.updateApplicationStatus(processingContext.getBusinessKey(), status);
        } catch (RuntimeException e) {
            log.error("Could not set status {} for application {}: {}", status, processingContext.getBusinessKey(), e.getMessage(), e);
        }
    }

    private void publishStatus(ProcessingContext processingContext, String correlation, String status,
                               LocalDateTime eventTime) {
        Map<CharSequence, CharSequence> properties = new HashMap<>();
        properties.put(STATUS, status);

        Signal statusMessage = statusSignalOf(processingContext);
        statusMessage.setProperties(properties);
        kafkaPublisher.publishToKafka(statusTopic, correlation, statusMessage, eventTime, version);
    }

    private void publishErrors(ProcessingContext processingContext, String correlation, LocalDateTime eventTime) {
        if (CollectionUtils.isEmpty(processingContext.getErrorSignalMap())) {
            List<Error> errors = errorsOf(processingContext);
            log.info("No error signal built for businessKey {}, building it from errors {}", processingContext.getBusinessKey(), errors);
            errors.forEach(error -> processingContext.getErrorMap().put(
                    ERROR_MESSAGE + processingContext.getIndex().getAndIncrement(),
                    Objects.requireNonNullElse(error.getErrorMessage(), String.valueOf(error.getCode()))));
            collectError.addErrorSignal(processingContext, errorSignalOf(processingContext));
        }

        processingContext.getErrorSignalMap().values().forEach(errorSignal ->
                kafkaPublisher.publishToKafka(errorTopic, correlation, errorSignal, eventTime, version));
    }

    private static Signal statusSignalOf(ProcessingContext processingContext) {
        return Objects.requireNonNullElseGet(processingContext.getStatusMessage(), () -> signalWithKeys(processingContext));
    }

    private static Signal errorSignalOf(ProcessingContext processingContext) {
        return Objects.requireNonNullElseGet(processingContext.getErrorMessage(), () -> signalWithKeys(processingContext));
    }

    private static Signal signalWithKeys(ProcessingContext processingContext) {
        Signal signal = new Signal();
        signal.setBusinessKey(processingContext.getBusinessKey());
        signal.setFlowId(processingContext.getFlowId());
        return signal;
    }

    private static boolean hasErrors(ProcessingContext processingContext) {
        return !errorsOf(processingContext).isEmpty()
                || !CollectionUtils.isEmpty(processingContext.getErrorSignalMap());
    }

    private static List<Error> errorsOf(ProcessingContext processingContext) {
        ErrorHandler errorHandler = processingContext.getErrorHandler();
        return Objects.isNull(errorHandler) || Objects.isNull(errorHandler.getErrors())
                ? List.of()
                : errorHandler.getErrors();
    }

    private static LocalDateTime eventTime(OrchestrationMessage orchestrationMessage) {
        return Objects.nonNull(orchestrationMessage.getMetadata())
                ? LocalDateTimeUtils.convertToNewLocalDateTime(orchestrationMessage)
                : LocalDateTime.now();
    }
}
