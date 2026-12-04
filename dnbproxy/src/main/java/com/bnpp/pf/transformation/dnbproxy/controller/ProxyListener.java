package com.bnpp.pf.transformation.dnbproxy.controller;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.CORRELATION_HEADER;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.KO;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.OK;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ProxyContextValidator;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ProxyResultPublisher;
import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnpp.pf.transformation.dnbproxy.service.IntegrityCheckService;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Acelasi flux ca la scal / vis / rvdr / eva: ProxyContext.of -> ProxyContextValidator -> IntegrityCheckService
 * -> status in DB -> ProxyResultPublisher. In plus, comanda din semnal (dnb, eventindicator, ...) merge mai departe
 * la IntegrityCheckService, care o valideaza, ca in legacy.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProxyListener {
    private final ProxyContextValidator proxyContextValidator;
    private final IntegrityCheckService integrityCheckService;
    private final ApplicationService applicationService;
    private final ProxyResultPublisher proxyResultPublisher;

    @Value("${kafka.producers[0].topic}")
    private String statusTopic;

    @Value("${kafka.producers[1].topic}")
    private String errorTopic;

    @Value("${app.version:unknown}")
    private String version;

    @Value("${proxy-name}")
    private String proxyName;

    @KafkaListener(topics = "${kafka.consumers[0].topic}",
            containerFactory = "#{kafkaListenerContainerFactory['${kafka.consumers[0].topic}']}")
    public void consume(@Payload @NonNull OrchestrationMessage orchestrationMessage,
                        @Header(name = CORRELATION_HEADER, required = false) String correlation,
                        @Header(KafkaHeaders.RECEIVED_TOPIC) String receivedTopic,
                        @Header(KafkaHeaders.RECEIVED_PARTITION) int receivedPartition,
                        @Header(KafkaHeaders.OFFSET) long receivedOffset) {
        log.info("CONSUME topic = {}, partition = {}, offset = {}, correlation = {}",
                receivedTopic, receivedPartition, receivedOffset, correlation);
        // Mesajul intreg contine JSON-ul aplicatiei, deci se logheaza doar la debug (ca in legacy).
        log.debug("Received signal from Camunda {}", orchestrationMessage);

        ProxyContext ctx = ProxyContext.of(orchestrationMessage, correlation, proxyName);
        try {
            if (proxyContextValidator.validate(ctx)) {
                integrityCheckService.loanCheckProcess(ctx, command(orchestrationMessage));
                applicationService.updateApplicationStatus(ctx.getBusinessKey(), ctx.hasErrors() ? KO : OK);
            }
        } catch (RuntimeException e) {
            // Orice exceptie din procesare inseamna status KO plus error; nu se mai arunca ProcessingFailedException.
            log.error("Unexpected error - correlation {}, flow id {}", correlation, ctx.getFlowId(), e);
            ctx.addUnexpectedError(e);
        }
        // In afara try-ului: daca publicarea insasi esueaza, exceptia iese catre errorHandler-ul din KafkaConfig.
        proxyResultPublisher.publish(ctx, statusTopic, errorTopic, version);
    }

    /** Dupa validare, mesajul si semnalul exista. */
    private static String command(OrchestrationMessage orchestrationMessage) {
        CharSequence command = orchestrationMessage.getData().getCommand();
        return Objects.isNull(command) ? null : command.toString();
    }
}
