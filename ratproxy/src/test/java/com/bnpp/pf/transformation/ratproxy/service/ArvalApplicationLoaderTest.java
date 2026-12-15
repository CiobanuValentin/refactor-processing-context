package com.bnpp.pf.transformation.ratproxy.service;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.APPLICATION;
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

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ProxyContextValidator;
import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnp.pf.transformation.orchestrator.avro.Signal;

/**
 * Pe flow Arval NL, aplicatia salvata in bkrckiproxy se cere prin GET /application si se pune pe mesaj inainte de
 * ProxyContext.of; pe celelalte flow-uri mesajul ramane neatins si cki nu e apelat.
 */
@ExtendWith(MockitoExtension.class)
class ArvalApplicationLoaderTest {
    private static final String CKI_ROOT_URL = "http://localhost:14006";
    private static final String BUSINESS_KEY = "123456";
    private static final String ARVAL_FLOW_ID = "arvl-FLOW-1";
    private static final String CORRELATION = "corr-123";
    private static final String PROXY_NAME = "RAT";
    private static final URI APPLICATION_URI = URI.create(CKI_ROOT_URL + "/application?businessKey=" + BUSINESS_KEY);
    private static final String SAVED_APPLICATION = "{\"businessKey\":\"123456\"}";
    private static final String MESSAGE_APPLICATION = "{\"businessKey\":\"999\"}";

    @Mock(answer = RETURNS_DEEP_STUBS)
    private RestClient restClient;

    private ArvalApplicationLoader arvalApplicationLoader;

    @BeforeEach
    void setUp() {
        arvalApplicationLoader = new ArvalApplicationLoader(restClient);
        ReflectionTestUtils.setField(arvalApplicationLoader, "ckiRootUrl", CKI_ROOT_URL);
        ReflectionTestUtils.setField(arvalApplicationLoader, "applicationEndpoint", "/application");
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

    private static OrchestrationMessage arvalMessage(Map<CharSequence, CharSequence> properties) {
        return message(ARVAL_FLOW_ID, BUSINESS_KEY, properties);
    }

    private void givenCkiReturns(String body) {
        when(restClient.get().uri(APPLICATION_URI).retrieve().body(String.class)).thenReturn(body);
    }

    private void givenCkiFails(RuntimeException exception) {
        when(restClient.get().uri(APPLICATION_URI).retrieve().body(String.class)).thenThrow(exception);
    }

    private static String applicationOn(OrchestrationMessage message) {
        return ProxyContext.of(message, CORRELATION, PROXY_NAME).property(APPLICATION);
    }

    // =====================================================================================
    // Flow Arval NL
    // =====================================================================================
    @Test
    void addSavedApplication_whenArvalFlow_shouldPutTheApplicationFromCkiOnTheMessage() {
        givenCkiReturns(SAVED_APPLICATION);
        OrchestrationMessage message = arvalMessage(Map.of());

        arvalApplicationLoader.addSavedApplication(message);

        assertThat(applicationOn(message)).isEqualTo(SAVED_APPLICATION);
    }

    /** Dupa incarcare, fluxul comun merge neschimbat: validatorul gaseste aplicatia si business key-ul. */
    @Test
    void addSavedApplication_whenArvalFlow_shouldLetTheCommonValidatorAcceptTheMessage() {
        givenCkiReturns(SAVED_APPLICATION);
        OrchestrationMessage message = arvalMessage(Map.of());

        arvalApplicationLoader.addSavedApplication(message);

        ProxyContext ctx = ProxyContext.of(message, CORRELATION, PROXY_NAME);
        assertThat(new ProxyContextValidator().validate(ctx)).isTrue();
        assertThat(ctx.getBusinessKey()).isEqualTo(BUSINESS_KEY);
        assertThat(ctx.isArvalNlFlow()).isTrue();
    }

    @Test
    void addSavedApplication_whenArvalMessageAlsoHasAnApplication_shouldReplaceItAndKeepTheOtherProperties() {
        givenCkiReturns(SAVED_APPLICATION);
        Map<CharSequence, CharSequence> properties = new HashMap<>();
        properties.put(new Utf8(APPLICATION), new Utf8(MESSAGE_APPLICATION));
        properties.put("other", "value");
        OrchestrationMessage message = arvalMessage(properties);

        arvalApplicationLoader.addSavedApplication(message);

        assertThat(message.getData().getProperties()).hasSize(2);
        assertThat(applicationOn(message)).isEqualTo(SAVED_APPLICATION);
        assertThat(ProxyContext.of(message, CORRELATION, PROXY_NAME).property("other")).isEqualTo("value");
    }

    @Test
    void addSavedApplication_whenPropertiesAreNull_shouldStillPutTheApplication() {
        givenCkiReturns(SAVED_APPLICATION);
        OrchestrationMessage message = arvalMessage(null);

        arvalApplicationLoader.addSavedApplication(message);

        assertThat(applicationOn(message)).isEqualTo(SAVED_APPLICATION);
    }

    @Test
    void addSavedApplication_whenCkiHasNoApplication_shouldLeaveTheMessageUnchanged() {
        givenCkiFails(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));
        OrchestrationMessage message = arvalMessage(Map.of(APPLICATION, MESSAGE_APPLICATION));

        arvalApplicationLoader.addSavedApplication(message);

        assertThat(applicationOn(message)).isEqualTo(MESSAGE_APPLICATION);
    }

    @Test
    void addSavedApplication_whenCkiReturnsEmptyBody_shouldLeaveTheMessageUnchanged() {
        givenCkiReturns(" ");
        OrchestrationMessage message = arvalMessage(Map.of());

        arvalApplicationLoader.addSavedApplication(message);

        assertThat(applicationOn(message)).isNull();
    }

    /** Nu arunca: exceptia ar iesi din listener inainte de try si ar ajunge la containerul Kafka. */
    @Test
    void addSavedApplication_whenCkiIsDown_shouldLeaveTheMessageUnchangedWithoutThrowing() {
        givenCkiFails(new ResourceAccessException("Connection refused"));
        OrchestrationMessage message = arvalMessage(Map.of());

        arvalApplicationLoader.addSavedApplication(message);

        assertThat(applicationOn(message)).isNull();
    }

    @Test
    void addSavedApplication_whenBusinessKeyIsMissing_shouldNotCallCki() {
        OrchestrationMessage withoutBusinessKey = message(ARVAL_FLOW_ID, null, Map.of());
        OrchestrationMessage blankBusinessKey = message(ARVAL_FLOW_ID, " ", Map.of());

        arvalApplicationLoader.addSavedApplication(withoutBusinessKey);
        arvalApplicationLoader.addSavedApplication(blankBusinessKey);

        verifyNoInteractions(restClient);
        assertThat(applicationOn(withoutBusinessKey)).isNull();
    }

    @Test
    void applicationUri_shouldUseTheCkiRootUrlAndEncodeTheBusinessKey() {
        assertThat(arvalApplicationLoader.applicationUri(BUSINESS_KEY)).isEqualTo(APPLICATION_URI);
        assertThat(arvalApplicationLoader.applicationUri("12 34").toString())
                .isEqualTo(CKI_ROOT_URL + "/application?businessKey=12+34");
    }

    // =====================================================================================
    // Celelalte flow-uri
    // =====================================================================================
    @Test
    void addSavedApplication_whenFlowIsNotArval_shouldNotTouchTheMessageOrCallCki() {
        Map<CharSequence, CharSequence> properties = Map.of(APPLICATION, MESSAGE_APPLICATION);
        OrchestrationMessage message = message("FLOW-1", BUSINESS_KEY, properties);
        OrchestrationMessage withoutFlowId = message(null, BUSINESS_KEY, properties);

        arvalApplicationLoader.addSavedApplication(message);
        arvalApplicationLoader.addSavedApplication(withoutFlowId);

        verifyNoInteractions(restClient);
        assertThat(message.getData().getProperties()).isSameAs(properties);
    }

    @Test
    void addSavedApplication_whenMessageOrSignalIsMissing_shouldDoNothing() {
        arvalApplicationLoader.addSavedApplication(null);
        arvalApplicationLoader.addSavedApplication(new OrchestrationMessage());

        verifyNoInteractions(restClient);
    }
}
