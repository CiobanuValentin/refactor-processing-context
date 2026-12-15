package com.bnpp.pf.transformation.ratproxy.controller;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ProxyContextValidator;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ProxyResultPublisher;
import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnpp.pf.transformation.ratproxy.service.ArvalApplicationLoader;
import com.bnpp.pf.transformation.ratproxy.service.IntegrityCheckService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.CORRELATION_HEADER;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.KO;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.OK;

/**
 * Rescris pe noul flux din common, ca la celelalte proxy-uri. Dispar ProcessingContext, CollectError,
 * GeneralNullOrEmptyCheckService, RatNullOrEmptyCheckService, ProcessingFailedException si kafka/KafkaPublisher.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RATProxyListener {

    private final ArvalApplicationLoader arvalApplicationLoader;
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

    // Headerul de correlation nu mai e obligatoriu: lipsa lui e raportata de validator, nu de Spring.
    @KafkaListener(topics = "${kafka.consumers[0].topic}",
            containerFactory = "#{kafkaListenerContainerFactory['${kafka.consumers[0].topic}']}")
    public void consume(@Payload OrchestrationMessage orchestrationMessage,
                        @Header(name = CORRELATION_HEADER, required = false) String correlation) {
        // Flow Arval NL: aplicatia nu vine pe mesaj, se ia cea salvata in bkrckiproxy (ca la sed). Nu arunca exceptii.
        arvalApplicationLoader.addSavedApplication(orchestrationMessage);

        ProxyContext ctx = ProxyContext.of(orchestrationMessage, correlation, proxyName);
        log.info("Received signal from Camunda - correlation {}, flow id {}", correlation, ctx.getFlowId());
        try {
            if (proxyContextValidator.validate(ctx)) {
                integrityCheckService.loanCheckProcess(ctx);
                applicationService.updateApplicationStatus(ctx.getBusinessKey(), ctx.hasErrors() ? KO : OK);
            }
        } catch (RuntimeException e) {
            // Ca in legacy, nu exista retry: orice exceptie din procesare inseamna status KO plus error.
            log.error("Unexpected error - correlation {}, flow id {}", correlation, ctx.getFlowId(), e);
            ctx.addUnexpectedError(e);
        }
        // In afara try-ului: daca publicarea insasi esueaza, exceptia iese catre containerul Kafka.
        proxyResultPublisher.publish(ctx, statusTopic, errorTopic, version);
    }
}
