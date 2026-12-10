package com.bnpp.pf.transformation.ckiproxy.controller;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.CORRELATION_HEADER;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.KO;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.OK;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.SCOPE_KEY;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ProxyContextValidator;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ProxyResultPublisher;
import com.bnp.pf.transformation.orchestrator.avro.ArvalOrchestrationMessage;
import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnpp.pf.transformation.ckiproxy.internalfetcher.CkiFetcher;
import com.bnpp.pf.transformation.ckiproxy.service.ArvalApplicationLoader;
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
 *  - consumeGranting (CUSTOMER_IDENTIFICATION_CKI): verificarea CKI, aceeasi pentru orice flow, ca in legacy.
 *    Difera doar de unde vine aplicatia: pe flow Arval NL (flowId incepe cu "arvl") Camunda trimite doar businessKey
 *    si flowId, deci aplicatia este cea salvata de consumeArval (ArvalApplicationLoader o pune pe mesaj); pe
 *    celelalte flow-uri vine pe mesaj. Daca flow-ul este Arval NL si verificarea a reusit, se publica in plus pe
 *    topicul Arval scope bkr_cki_data si "data" = lista de CheckCkiPersonDto ca JSON (asa citeste
 *    ArvalApplicationStatusListener din arvalnl).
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
    private static final String DATA_KEY = "data";

    private final ArvalApplicationLoader arvalApplicationLoader;
    private final ProxyContextValidator proxyContextValidator;
    private final IntegrityCheckService integrityCheckService;
    private final CkiFetcher ckiFetcher;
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

        // Flow Arval NL: aplicatia nu vine pe mesaj, se ia cea salvata de consumeArval. Nu arunca exceptii.
        arvalApplicationLoader.addSavedApplication(orchestrationMessage);

        ProxyContext ctx = ProxyContext.of(orchestrationMessage, correlation, proxyName);
        String arvalCkiData = null;
        try {
            if (proxyContextValidator.validate(ctx)) {
                integrityCheckService.loanCheckProcess(ctx);
                if (ctx.isArvalNlFlow() && !ctx.hasErrors()) {
                    // In try: daca datele pentru Arval nu pot fi construite, flow-ul iese KO, nu OK fara date la Arval.
                    arvalCkiData = ckiFetcher.getCkiDataJson(ctx.getBusinessKey(), ctx.getFlowId());
                }
                applicationService.updateApplicationStatus(ctx.getBusinessKey(), ctx.hasErrors() ? KO : OK);
            }
        } catch (RuntimeException e) {
            // Ca in legacy, nu exista retry: orice exceptie din procesare inseamna status KO plus error.
            log.error("Unexpected error - correlation {}, flow id {}", correlation, ctx.getFlowId(), e);
            ctx.addUnexpectedError(e);
        }
        // In afara try-ului: daca publicarea insasi esueaza, exceptia iese catre containerul Kafka.
        proxyResultPublisher.publish(ctx, grantingStatusTopic, errorTopic, version);
        publishArvalCkiData(ctx, arvalCkiData);
    }

    /**
     * Arval citeste doar scope si data (nu STATUS) si afla de esecuri prin Camunda, deci la KO nu se trimite nimic
     * aici: un mesaj bkr_cki_data fara data ar da eroare de deserializare la Arval.
     */
    private void publishArvalCkiData(ProxyContext ctx, String arvalCkiData) {
        if (ctx.isArvalNlFlow() && !ctx.hasErrors() && arvalCkiData != null) {
            proxyResultPublisher.publishArvalStatus(ctx, arvalStatusTopic, version,
                    Map.of(SCOPE_KEY, BKR_CKI_DATA_SCOPE, DATA_KEY, arvalCkiData));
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
        // scope pleaca doar pe status OK; la KO pleaca STATUS=KO fara scope (Arval il ignora, deci nu porneste flow-ul
        // Camunda) si erorile pe topicul de error, ca mesaje Arval (ca inainte).
        ctx.putResultProperty(SCOPE_KEY, APPLICATION_DATA_SCOPE);
        proxyResultPublisher.publishArval(ctx, arvalStatusTopic, errorTopic, version);
    }
}
