package com.bnpp.pf.transformation.sedproxy.service;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.APPLICATION;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.APPLICATION_WITH_BUSINESS_KEY_NOT_FOUND;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;

import org.apache.avro.util.Utf8;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ProxyContextValidator;
import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnp.pf.transformation.orchestrator.avro.Signal;

/**
 * Sed lucreaza cu aplicatia salvata de proxy-ul dinaintea lui: ratproxy pe flow-urile obisnuite, bkrckiproxy pe
 * flow-urile Arval NL. Daca aplicatia nu poate fi luata, mesajul ramane fara aplicatie si validatorul raspunde KO.
 */
@ExtendWith(MockitoExtension.class)
class SavedApplicationLoaderTest {
    private static final String RAT_ROOT_URL = "http://localhost:14003";
    private static final String CKI_ROOT_URL = "http://localhost:14006";
    private static final String BUSINESS_KEY = "123456";
    private static final String FLOW_ID = "FLOW-1";
    private static final String ARVAL_FLOW_ID = "arvl-FLOW-1";
    private static final String CORRELATION = "corr-123";
    private static final String PROXY_NAME = "SED";
    private static final URI RAT_URI = URI.create(RAT_ROOT_URL + "/application?businessKey=" + BUSINESS_KEY);
    private static final URI CKI_URI = URI.create(CKI_ROOT_URL + "/application?businessKey=" + BUSINESS_KEY);
    private static final String SAVED_APPLICATION = "{\"businessKey\":\"123456\"}";
    private static final String MESSAGE_APPLICATION = "{\"businessKey\":\"999\"}";

    @Mock(answer = RETURNS_DEEP_STUBS)
    private RestClient restClient;

    private SavedApplicationLoader savedApplicationLoader;

    @BeforeEach
    void setUp() {
        savedApplicationLoader = new SavedApplicationLoader(restClient);
        ReflectionTestUtils.setField(savedApplicationLoader, "ratRootUrl", RAT_ROOT_URL);
        ReflectionTestUtils.setField(savedApplicationLoader, "ratApplicationEndpoint", "/application");
        ReflectionTestUtils.setField(savedApplicationLoader, "ckiRootUrl", CKI_ROOT_URL);
        ReflectionTestUtils.setField(savedApplicationLoader, "ckiApplicationEndpoint", "/application");
    }

    // =====================================================================================
    // Helpers
    // =====================================================================================
    private static OrchestrationMessage message(String flowId, String businessKey, Map<CharSequence, CharSequence> properties) {
        Signal signal = new Signal();
        signal.setFlowId(flowId);
        signal.setBusinessKey(businessKey);
        signal.setProperties(properties);
        OrchestrationMessage message = new OrchestrationMessage();
        message.setData(signal);
        return message;
    }

    private void givenProxyReturns(URI uri, String body) {
        when(restClient.get().uri(uri).retrieve().body(String.class)).thenReturn(body);
    }

    private void givenProxyFails(URI uri, RuntimeException exception) {
        when(restClient.get().uri(uri).retrieve().body(String.class)).thenThrow(exception);
    }

    private static ProxyContext context(OrchestrationMessage message) {
        return ProxyContext.of(message, CORRELATION, PROXY_NAME);
    }

    private static String applicationOn(OrchestrationMessage message) {
        return context(message).property(APPLICATION);
    }

    private static void assertValidatorRejectsWithApplicationNotFound(OrchestrationMessage message) {
        ProxyContext ctx = context(message);
        assertThat(new ProxyContextValidator().validate(ctx)).isFalse();
        assertThat(ctx.getErrors()).extracting(Error::getErrorMessage).containsExactly(APPLICATION_WITH_BUSINESS_KEY_NOT_FOUND);
    }

    // =====================================================================================
    // Flow obisnuit: aplicatia din ratproxy
    // =====================================================================================
    @Test
    void addSavedApplication_whenRegularFlow_shouldPutTheApplicationFromRatOnTheMessage() {
        givenProxyReturns(RAT_URI, SAVED_APPLICATION);
        OrchestrationMessage message = message(FLOW_ID, BUSINESS_KEY, Map.of());

        savedApplicationLoader.addSavedApplication(message);

        assertThat(applicationOn(message)).isEqualTo(SAVED_APPLICATION);
        ProxyContext ctx = context(message);
        assertThat(new ProxyContextValidator().validate(ctx)).isTrue();
        assertThat(ctx.getBusinessKey()).isEqualTo(BUSINESS_KEY);
    }

    /** Aplicatia de pe mesaj nu are rezultatele celorlalte proxy-uri: se inlocuieste cu cea din rat. */
    @Test
    void addSavedApplication_whenMessageAlsoHasAnApplication_shouldReplaceItAndKeepTheOtherProperties() {
        givenProxyReturns(RAT_URI, SAVED_APPLICATION);
        Map<CharSequence, CharSequence> properties = new HashMap<>();
        properties.put(new Utf8(APPLICATION), new Utf8(MESSAGE_APPLICATION));
        properties.put("other", "value");
        OrchestrationMessage message = message(FLOW_ID, BUSINESS_KEY, properties);

        savedApplicationLoader.addSavedApplication(message);

        assertThat(message.getData().getProperties()).hasSize(2);
        assertThat(applicationOn(message)).isEqualTo(SAVED_APPLICATION);
        assertThat(context(message).property("other")).isEqualTo("value");
    }

    @Test
    void addSavedApplication_whenFlowIdIsMissing_shouldAskRat() {
        givenProxyReturns(RAT_URI, SAVED_APPLICATION);
        OrchestrationMessage message = message(null, BUSINESS_KEY, null);

        savedApplicationLoader.addSavedApplication(message);

        assertThat(applicationOn(message)).isEqualTo(SAVED_APPLICATION);
    }

    // =====================================================================================
    // Flow Arval NL: aplicatia din bkrckiproxy
    // =====================================================================================
    @Test
    void addSavedApplication_whenArvalFlow_shouldPutTheApplicationFromCkiOnTheMessage() {
        givenProxyReturns(CKI_URI, SAVED_APPLICATION);
        OrchestrationMessage message = message(ARVAL_FLOW_ID, BUSINESS_KEY, Map.of());

        savedApplicationLoader.addSavedApplication(message);

        assertThat(applicationOn(message)).isEqualTo(SAVED_APPLICATION);
        assertThat(context(message).isArvalNlFlow()).isTrue();
    }

    // =====================================================================================
    // Aplicatia nu poate fi luata: KO "application not found", ca in legacy
    // =====================================================================================
    @Test
    void addSavedApplication_whenProxyHasNoApplication_shouldLeaveTheMessageWithoutApplication() {
        givenProxyFails(RAT_URI, HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));
        OrchestrationMessage message = message(FLOW_ID, BUSINESS_KEY, new HashMap<>(Map.of(APPLICATION, MESSAGE_APPLICATION, "other", "value")));

        savedApplicationLoader.addSavedApplication(message);

        assertThat(applicationOn(message)).isNull();
        assertThat(context(message).property("other")).isEqualTo("value");
        assertValidatorRejectsWithApplicationNotFound(message);
    }

    @Test
    void addSavedApplication_whenProxyReturnsEmptyBody_shouldLeaveTheMessageWithoutApplication() {
        givenProxyReturns(CKI_URI, " ");
        OrchestrationMessage message = message(ARVAL_FLOW_ID, BUSINESS_KEY, Map.of(APPLICATION, MESSAGE_APPLICATION));

        savedApplicationLoader.addSavedApplication(message);

        assertThat(applicationOn(message)).isNull();
    }

    /** Nu arunca: exceptia ar iesi din listener inainte de try si ar ajunge la containerul Kafka. */
    @Test
    void addSavedApplication_whenProxyIsDown_shouldNotThrow() {
        givenProxyFails(RAT_URI, new ResourceAccessException("Connection refused"));
        OrchestrationMessage message = message(FLOW_ID, BUSINESS_KEY, Map.of());

        savedApplicationLoader.addSavedApplication(message);

        assertValidatorRejectsWithApplicationNotFound(message);
    }

    @Test
    void addSavedApplication_whenBusinessKeyIsMissing_shouldNotCallAnyProxy() {
        OrchestrationMessage withoutBusinessKey = message(FLOW_ID, null, Map.of(APPLICATION, MESSAGE_APPLICATION));
        OrchestrationMessage blankBusinessKey = message(ARVAL_FLOW_ID, " ", Map.of());

        savedApplicationLoader.addSavedApplication(withoutBusinessKey);
        savedApplicationLoader.addSavedApplication(blankBusinessKey);

        verifyNoInteractions(restClient);
        assertThat(applicationOn(withoutBusinessKey)).isNull();
    }

    @Test
    void addSavedApplication_whenMessageOrSignalIsMissing_shouldDoNothing() {
        savedApplicationLoader.addSavedApplication(null);
        savedApplicationLoader.addSavedApplication(new OrchestrationMessage());

        verifyNoInteractions(restClient);
    }

    @Test
    void applicationUri_shouldPickTheProxyByFlowAndEncodeTheBusinessKey() {
        assertThat(savedApplicationLoader.applicationUri(false, BUSINESS_KEY)).isEqualTo(RAT_URI);
        assertThat(savedApplicationLoader.applicationUri(true, BUSINESS_KEY)).isEqualTo(CKI_URI);
        assertThat(savedApplicationLoader.applicationUri(false, "12 34").toString())
                .isEqualTo(RAT_ROOT_URL + "/application?businessKey=12+34");
    }
}
