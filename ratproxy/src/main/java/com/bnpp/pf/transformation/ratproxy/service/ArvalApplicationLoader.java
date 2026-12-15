package com.bnpp.pf.transformation.ratproxy.service;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.APPLICATION;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.ARVAL_NL_FLOW_ID_PREFIX;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import lombok.extern.slf4j.Slf4j;

import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnp.pf.transformation.orchestrator.avro.Signal;

@Slf4j
@Component
public class ArvalApplicationLoader {

    private final RestClient restClient;

    @Value("${bkrcki.root-url}")
    private String ckiRootUrl;

    @Value("${bkrcki.application-endpoint:/application}")
    private String applicationEndpoint;

    public ArvalApplicationLoader(@Qualifier("createRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    public void addSavedApplication(OrchestrationMessage message) {
        Signal signal = Objects.isNull(message) ? null : message.getData();
        if (Objects.isNull(signal) || !isArvalNlFlow(signal.getFlowId())) {
            return;
        }

        String businessKey = Objects.isNull(signal.getBusinessKey()) ? null : signal.getBusinessKey().toString().trim();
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

            Map<CharSequence, CharSequence> properties = new HashMap<>();
            if (Objects.nonNull(signal.getProperties())) {
                properties.putAll(signal.getProperties());
            }
            properties.keySet().removeIf(key -> Objects.nonNull(key) && APPLICATION.contentEquals(key));
            properties.put(APPLICATION, savedApplicationJson);
            signal.setProperties(properties);
            log.info("Using the application saved in bkrckiproxy for Arval business key {} and flow id {}", businessKey, signal.getFlowId());
        } catch (RuntimeException e) {
            log.error("Saved application could not be loaded from bkrckiproxy for Arval business key {} and flow id {}: {}",
                    businessKey, signal.getFlowId(), e.getMessage());
        }
    }

    URI applicationUri(String businessKey) {
        return URI.create(ckiRootUrl + applicationEndpoint + "?businessKey=" + URLEncoder.encode(businessKey, StandardCharsets.UTF_8));
    }

    private static boolean isArvalNlFlow(CharSequence flowId) {
        return Objects.nonNull(flowId) && flowId.toString().startsWith(ARVAL_NL_FLOW_ID_PREFIX);
    }
}
