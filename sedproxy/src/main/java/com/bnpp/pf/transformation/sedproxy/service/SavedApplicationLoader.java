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
 * Sed nu mai agrega rezultatele celorlalte proxy-uri: lucreaza cu aplicatia salvata de proxy-ul dinaintea lui
 * (decizia echipei, 16.12). Ca in legacy, aplicatia nu se ia de pe mesaj, ci dupa businessKey-ul din Signal:
 *  - flow obisnuit: aplicatia salvata de ratproxy, deja agregata din cele 6 proxy-uri si cu rezultatele rat
 *    (GET rat.root-url + /application?businessKey=);
 *  - flow Arval NL (flowId incepe cu "arvl"): aplicatia salvata de bkrckiproxy, primita pe ARVAL_APPLICATION
 *    (GET bkrcki.root-url + /application?businessKey=).
 *
 * Aplicatia gasita se pune pe mesaj, in proprietatea "application", inainte de ProxyContext.of: validatorul si restul
 * fluxului raman cele comune, fara nicio schimbare in common-api.
 *
 * Nu arunca exceptii. Daca aplicatia nu poate fi luata (404, proxy indisponibil, businessKey lipsa), proprietatea
 * "application" se scoate de pe mesaj, iar validatorul raspunde KO cu "application not found", ca in legacy
 * (APP_NOT_FOUND): sed nu trimite la DES o aplicatie fara rezultatele celorlalte proxy-uri.
 */
@Slf4j
@Component
public class SavedApplicationLoader {

    private final RestClient restClient;

    // TODO: rat.root-url nu exista inca in application*.yml din sed - de adaugat in toate profilele (URL-ul ratproxy).
    @Value("${rat.root-url}")
    private String ratRootUrl;

    /** Optional in yml; implicit calea endpointului din RatController. */
    @Value("${rat.application-endpoint:/application}")
    private String ratApplicationEndpoint;

    @Value("${bkrcki.root-url}")
    private String ckiRootUrl;

    /** Optional in yml; implicit calea endpointului din BkrCkiController. */
    @Value("${bkrcki.application-endpoint:/application}")
    private String ckiApplicationEndpoint;

    /** Clientul simplu (fara OAuth2), pentru apelurile intre proxy-uri. */
    public SavedApplicationLoader(@Qualifier("createRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    public void addSavedApplication(OrchestrationMessage message) {
        Signal signal = message == null ? null : message.getData();
        if (signal == null) {
            return;
        }
        boolean arval = isArvalNlFlow(signal.getFlowId());
        String source = arval ? "bkrckiproxy" : "ratproxy";
        String businessKey = signal.getBusinessKey() == null ? null : signal.getBusinessKey().toString().trim();

        setApplication(signal, fetch(arval, source, businessKey, signal.getFlowId()));
    }

    /** @return JSON-ul aplicatiei salvate sau null daca nu poate fi luat */
    private String fetch(boolean arval, String source, String businessKey, CharSequence flowId) {
        if (StringUtils.isBlank(businessKey)) {
            log.error("No business key on the message for flow id {}, the application saved in {} cannot be loaded", flowId, source);
            return null;
        }
        try {
            String savedApplicationJson = restClient.get()
                    .uri(applicationUri(arval, businessKey))
                    .retrieve()
                    .body(String.class);
            if (StringUtils.isBlank(savedApplicationJson)) {
                log.error("{} returned no application for business key {} and flow id {}", source, businessKey, flowId);
                return null;
            }
            log.info("Using the application saved in {} for business key {} and flow id {}", source, businessKey, flowId);
            return savedApplicationJson;
        } catch (RuntimeException e) {
            // 404 (nimic salvat), 400 sau proxy indisponibil: retrieve() arunca RestClientException
            log.error("Saved application could not be loaded from {} for business key {} and flow id {}: {}",
                    source, businessKey, flowId, e.getMessage());
            return null;
        }
    }

    private static void setApplication(Signal signal, String applicationJson) {
        // copie: harta de pe mesaj poate fi nemodificabila, iar cheia poate fi Utf8 sau String
        Map<CharSequence, CharSequence> properties = new HashMap<>();
        if (signal.getProperties() != null) {
            properties.putAll(signal.getProperties());
        }
        properties.keySet().removeIf(key -> key != null && APPLICATION.contentEquals(key));
        if (applicationJson != null) {
            properties.put(APPLICATION, applicationJson);
        }
        signal.setProperties(properties);
    }

    URI applicationUri(boolean arval, String businessKey) {
        String base = arval ? ckiRootUrl + ckiApplicationEndpoint : ratRootUrl + ratApplicationEndpoint;
        return URI.create(base + "?businessKey=" + URLEncoder.encode(businessKey, StandardCharsets.UTF_8));
    }

    private static boolean isArvalNlFlow(CharSequence flowId) {
        return flowId != null && flowId.toString().startsWith(ARVAL_NL_FLOW_ID_PREFIX);
    }
}
