package com.bnpp.pf.transformation.sedproxy.service;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.APPLICATION;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.ARVAL_NL_FLOW_ID_PREFIX;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import lombok.extern.slf4j.Slf4j;

import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnp.pf.transformation.orchestrator.avro.Signal;

/**
 * Flow-ul Arval NL: Camunda trimite doar businessKey si flowId, iar aplicatia este cea salvata de bkrckiproxy
 * (primita pe ARVAL_APPLICATION). Aici aplicatia se cere de la cki (GET /application?businessKey=) si se pune pe mesaj,
 * in proprietatea "application", inainte de ProxyContext.of: validatorul si restul fluxului raman cele comune, fara
 * nicio schimbare in common-api.
 *
 * Pe celelalte flow-uri mesajul ramane neatins (aplicatia vine pe mesaj, ca pana acum).
 *
 * Nu arunca exceptii: daca aplicatia nu e gasita (404) sau cki nu raspunde, mesajul ramane cum era, iar validatorul
 * raspunde KO cu "application not found" (sau merge mai departe cu aplicatia de pe mesaj, daca exista una).
 */
@Slf4j
@Component
public class ArvalApplicationLoader {

    private final RestClient restClient;

    @Value("${bkrcki.root-url}")
    private String ckiRootUrl;

    /** Optional in yml; implicit calea endpointului din BkrCkiController. */
    @Value("${bkrcki.application-endpoint:/application}")
    private String applicationEndpoint;

    /** Clientul simplu (fara OAuth2), acelasi folosit pentru apelurile catre celelalte proxy-uri. */
    public ArvalApplicationLoader(@Qualifier("createRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    public void addSavedApplication(OrchestrationMessage message) {
        Signal signal = message == null ? null : message.getData();
        if (signal == null || !isArvalNlFlow(signal.getFlowId())) {
            return;
        }

        String businessKey = signal.getBusinessKey() == null ? null : signal.getBusinessKey().toString().trim();
        if (StringUtils.isBlank(businessKey)) {
            log.warn("Arval flow {} without business key on the message, the saved application cannot be loaded", signal.getFlowId());
            return;
        }

        try {
            String savedApplicationJson = restClient.get()
                    .uri(applicationUri(businessKey))
                    .retrieve()
                    .body(String.class);
            if (StringUtils.isBlank(savedApplicationJson)) {
                log.warn("bkrckiproxy returned no application for Arval business key {} and flow id {}", businessKey, signal.getFlowId());
                return;
            }

            // copie: harta de pe mesaj poate fi nemodificabila, iar cheia poate fi Utf8 sau String
            Map<CharSequence, CharSequence> properties = new HashMap<>();
            if (signal.getProperties() != null) {
                properties.putAll(signal.getProperties());
            }
            properties.keySet().removeIf(key -> key != null && APPLICATION.contentEquals(key));
            properties.put(APPLICATION, savedApplicationJson);
            signal.setProperties(properties);
            log.info("Using the application saved in bkrckiproxy for Arval business key {} and flow id {}", businessKey, signal.getFlowId());
        } catch (RuntimeException e) {
            // 404 (nimic salvat), 400 sau cki indisponibil: retrieve() arunca RestClientException
            log.error("Saved application could not be loaded from bkrckiproxy for Arval business key {} and flow id {}: {}",
                    businessKey, signal.getFlowId(), e.getMessage());
        }
    }

    URI applicationUri(String businessKey) {
        return URI.create(ckiRootUrl + applicationEndpoint + "?businessKey=" + URLEncoder.encode(businessKey, StandardCharsets.UTF_8));
    }

    private static boolean isArvalNlFlow(CharSequence flowId) {
        return flowId != null && flowId.toString().startsWith(ARVAL_NL_FLOW_ID_PREFIX);
    }
}
