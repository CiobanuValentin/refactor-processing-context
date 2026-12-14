package com.bnpp.pf.transformation.ckiproxy.service;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.APPLICATION;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.ARVAL_NL_FLOW_ID_PREFIX;

import com.bnp.pf.transformation.commons.api.generalproxyobs.entity.ApplicationRequestEntity;
import com.bnp.pf.transformation.commons.api.generalproxyobs.repo.ApplicationRequestRepository;
import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnp.pf.transformation.orchestrator.avro.Signal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Flow-ul Arval NL pe topicul granting: Camunda trimite doar businessKey si flowId, iar aplicatia este cea salvata
 * mai devreme de consumeArval (ARVAL_APPLICATION). Aici aplicatia salvata se pune pe mesaj, in proprietatea
 * "application", inainte de ProxyContext.of: restul fluxului (validator, IntegrityCheckService) ramane cel comun,
 * fara nicio schimbare in common-api.
 *
 * Pe celelalte flow-uri mesajul ramane neatins (aplicatia vine pe mesaj, ca pana acum).
 *
 * Nu arunca exceptii: daca aplicatia nu e gasita sau nu poate fi citita, mesajul ramane cum era, iar validatorul
 * raspunde KO cu "application not found" (sau merge mai departe cu aplicatia de pe mesaj, daca exista una).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ArvalApplicationLoader {
    private final ApplicationRequestRepository applicationRequestRepo;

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
            Optional<String> savedApplicationJson = findSavedApplicationJson(businessKey);
            if (savedApplicationJson.isEmpty()) {
                log.warn("No saved application for Arval business key {} and flow id {}", businessKey, signal.getFlowId());
                return;
            }

            // copie: harta de pe mesaj poate fi nemodificabila, iar cheia poate fi Utf8 sau String
            Map<CharSequence, CharSequence> properties = new HashMap<>();
            if (signal.getProperties() != null) {
                properties.putAll(signal.getProperties());
            }
            properties.keySet().removeIf(key -> key != null && APPLICATION.contentEquals(key));
            properties.put(APPLICATION, savedApplicationJson.get());
            signal.setProperties(properties);
            log.info("Using the saved application for Arval business key {} and flow id {}", businessKey, signal.getFlowId());
        } catch (RuntimeException e) {
            log.error("Saved application could not be loaded for Arval business key {} and flow id {}", businessKey, signal.getFlowId(), e);
        }
    }

    /**
     * JSON-ul aplicatiei salvate pentru business key (de consumeArval sau de fluxul granting). Folosit si de
     * GET /application, de unde sed ia aplicatia pe flow-urile Arval NL.
     *
     * @throws NumberFormatException daca business key-ul nu este numeric
     */
    public Optional<String> findSavedApplicationJson(String businessKey) {
        if (StringUtils.isBlank(businessKey)) {
            return Optional.empty();
        }
        return applicationRequestRepo.findByBusinessKey(Long.valueOf(businessKey.trim()))
                .map(ApplicationRequestEntity::getApplicationJson)
                .filter(StringUtils::isNotBlank);
    }

    private static boolean isArvalNlFlow(CharSequence flowId) {
        return flowId != null && flowId.toString().startsWith(ARVAL_NL_FLOW_ID_PREFIX);
    }
}
