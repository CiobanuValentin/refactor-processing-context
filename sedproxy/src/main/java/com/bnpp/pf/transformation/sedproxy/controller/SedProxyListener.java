package com.bnpp.pf.transformation.sedproxy.controller;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.CORRELATION_HEADER;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.KO;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.OK;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.SCOPE_KEY;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.SED_DATA_SCOPE;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ProxyContextValidator;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ProxyResultPublisher;
import com.bnpp.pf.transformation.sedproxy.service.ArvalApplicationLoader;
import com.bnpp.pf.transformation.sedproxy.service.SedProcessingService;

@Slf4j
@Component
@RequiredArgsConstructor
public class SedProxyListener {

    private final ArvalApplicationLoader arvalApplicationLoader;
    private final ProxyContextValidator proxyContextValidator;
    private final SedProcessingService sedProcessingService;
    private final ApplicationService applicationService;
    private final ProxyResultPublisher proxyResultPublisher;

    @Value("${kafka.producers[0].topic}")
    private String statusTopic;

    @Value("${kafka.producers[1].topic}")
    private String errorTopic;

    @Value("${kafka.producers[2].topic}")
    private String arvalStatusTopic;

    @Value("${app.version:unknown}")
    private String version;

    @Value("${proxy-name}")
    private String proxyName;

    @KafkaListener(topics = "${kafka.consumers[0].topic}",
            containerFactory = "#{kafkaListenerContainerFactory['${kafka.consumers[0].topic}']}")
    public void consume(@Payload OrchestrationMessage orchestrationMessage,
                        @Header(name = CORRELATION_HEADER, required = false) String correlation) {
        // Flow Arval NL: aplicatia nu vine pe mesaj, se ia cea salvata in bkrckiproxy. Nu arunca exceptii.
        arvalApplicationLoader.addSavedApplication(orchestrationMessage);

        ProxyContext ctx = ProxyContext.of(orchestrationMessage, correlation, proxyName);
        log.info("Received orchestration message - correlation {}, flow id {}", correlation, ctx.getFlowId());
        try {
            if (proxyContextValidator.validate(ctx)) {
                sedProcessingService.process(ctx);
                applicationService.updateApplicationStatus(ctx.getBusinessKey(), ctx.hasErrors() ? KO : OK);
            }
        } catch (RuntimeException e) {
            // Ca in legacy, nu exista retry: orice exceptie din procesare inseamna status KO plus error.
            log.error("Unexpected error - correlation {}, flow id {}", correlation, ctx.getFlowId(), e);
            ctx.addUnexpectedError(e);
        }
        // In afara try-ului: daca publicarea insasi esueaza, exceptia iese catre containerul Kafka.
        proxyResultPublisher.publish(ctx, statusTopic, errorTopic, version);
        publishArvalStatus(ctx);
    }

    /**
     * Arval citeste doar scope si data (nu STATUS) si afla de esecuri prin Camunda, deci la KO nu se trimite nimic.
     * TODO: Arval asteapta si proprietatea "data" = JSON cu lista de CheckSedExpertiseDto (ca la cki, bkr_cki_data);
     * de adaugat dupa ce se vad CheckSedExpertiseDto si ProxyDtoBuilder.buildCheckSedExpertiseDto.
     */
    private void publishArvalStatus(ProxyContext ctx) {
        if (ctx.isArvalNlFlow() && !ctx.hasErrors()) {
            proxyResultPublisher.publishArvalStatus(ctx, arvalStatusTopic, version, Map.of(SCOPE_KEY, SED_DATA_SCOPE));
        }
    }
}
