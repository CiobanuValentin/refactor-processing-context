package com.bnpp.pf.transformation.ckiproxy.controller;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.CORRELATION_HEADER;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.KO;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.OK;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.SCOPE_KEY;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ProxyContextValidator;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ProxyResultPublisher;
// TODO: pachetul lui ArvalOrchestrationMessage este presupus - pastreaza importul din clasa actuala.
import com.bnp.pf.transformation.orchestrator.avro.ArvalOrchestrationMessage;
import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnpp.pf.transformation.ckiproxy.service.IntegrityCheckService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Doua fluxuri, ca in cloud:
 *  - consumeGranting (CUSTOMER_IDENTIFICATION_CKI): verificarea CKI, aceeasi pentru orice flow, ca in legacy. Daca
 *    flow-ul este Arval NL (flowId incepe cu "arvl"), se publica in plus statusul pe topicul Arval, cu scope
 *    bkr_cki_data.
 *  - consumeArval (ARVAL_APPLICATION): doar salveaza aplicatia primita si raspunde pe topicul Arval, cu scope
 *    application_data.
 * Statusul si semnalele de error se construiesc la publicare (ProxyResultPublisher).
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class ProxyConsumer {
    private static final String BKR_CKI_DATA_SCOPE = "bkr_cki_data";
    private static final String APPLICATION_DATA_SCOPE = "application_data";

    private final ProxyContextValidator proxyContextValidator;
    private final IntegrityCheckService integrityCheckService;
    private final ApplicationService applicationService;
    private final ProxyResultPublisher proxyResultPublisher;

    @Value("${kafka.producers[0].topic}")
    private String grantingStatusTopic;

    @Value("${kafka.producers[2].topic}")
    private String arvalStatusTopic;

    @Value("${kafka.producers[1].topic}")
    private String errorTopic;

    @Value("${app.version:unknown}")
    private String version;

    @Value("${proxy-name}")
    private String proxyName;

    @KafkaListener(topics = "${kafka.consumers[0].topic}", containerFactory = "#{kafkaListenerContainerFactory['${kafka.consumers[0].topic}']}")
    public void consumeGranting(@Payload OrchestrationMessage orchestrationMessage,
                                @Header(name = CORRELATION_HEADER, required = false) String correlation) {
        log.debug("Received orchestration message {} ", orchestrationMessage);

        ProxyContext ctx = ProxyContext.of(orchestrationMessage, correlation, proxyName);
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
        proxyResultPublisher.publish(ctx, grantingStatusTopic, errorTopic, version);
        publishArvalStatus(ctx);
    }

    /**
     * Ca in codul actual, Arval primeste status doar cand verificarea a reusit; mesajul contine STATUS=OK si scope,
     * nu aplicatia (asa era si inainte).
     * TODO: de confirmat cu echipa Arval daca trebuie sa primeasca si status KO; acum nu afla de esec.
     */
    private void publishArvalStatus(ProxyContext ctx) {
        if (ctx.isArvalNlFlow() && !ctx.hasErrors()) {
            proxyResultPublisher.publishArvalStatus(ctx, arvalStatusTopic, version, Map.of(SCOPE_KEY, BKR_CKI_DATA_SCOPE));
        }
    }

    @KafkaListener(topics = "${kafka.consumers[1].topic}", containerFactory = "#{kafkaListenerContainerFactory['${kafka.consumers[1].topic}']}")
    public void consumeArval(@Payload ArvalOrchestrationMessage arvalOrchestrationMessage,
                             @Header(name = CORRELATION_HEADER, required = false) String correlation) {
        log.debug("Received arval message {} ", arvalOrchestrationMessage);

        ProxyContext ctx = ProxyContext.of(arvalOrchestrationMessage, correlation, proxyName);
        try {
            if (proxyContextValidator.validate(ctx)) {
                integrityCheckService.saveArvalApplication(ctx);
                applicationService.updateApplicationStatus(ctx.getBusinessKey(), ctx.hasErrors() ? KO : OK);
            }
        } catch (RuntimeException e) {
            log.error("Unexpected error - correlation {}, flow id {}", correlation, ctx.getFlowId(), e);
            ctx.addUnexpectedError(e);
        }
        // Proprietatile de rezultat pleaca doar pe status OK; la KO pleaca STATUS=KO pe topicul Arval si erorile pe
        // topicul de error, ca mesaje Arval (ca inainte).
        ctx.putResultProperty(SCOPE_KEY, APPLICATION_DATA_SCOPE);
        proxyResultPublisher.publishArval(ctx, arvalStatusTopic, errorTopic, version);
    }
}
