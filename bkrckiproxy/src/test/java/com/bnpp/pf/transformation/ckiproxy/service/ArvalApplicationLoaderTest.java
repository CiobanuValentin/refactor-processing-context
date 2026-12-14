package com.bnpp.pf.transformation.ckiproxy.service;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.APPLICATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.entity.ApplicationRequestEntity;
import com.bnp.pf.transformation.commons.api.generalproxyobs.repo.ApplicationRequestRepository;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ProxyContextValidator;
import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnpp.pf.transformation.ckiproxy.builder.ContextBuilder;
import org.apache.avro.util.Utf8;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Pe flow Arval NL, aplicatia salvata de consumeArval se pune pe mesajul granting inainte de ProxyContext.of;
 * pe celelalte flow-uri mesajul ramane neatins.
 */
@ExtendWith(MockitoExtension.class)
class ArvalApplicationLoaderTest {
    private static final String BUSINESS_KEY = "123456";
    private static final String SAVED_APPLICATION = "{\"businessKey\":\"123456\"}";
    private static final String MESSAGE_APPLICATION = "{\"businessKey\":\"999\"}";

    @Mock
    private ApplicationRequestRepository applicationRequestRepo;

    @InjectMocks
    private ArvalApplicationLoader arvalApplicationLoader;

    // =====================================================================================
    // Helpers
    // =====================================================================================
    private static OrchestrationMessage message(String flowId, String businessKey, Map<CharSequence, CharSequence> properties) {
        OrchestrationMessage message = ContextBuilder.message(flowId, properties);
        message.getData().setBusinessKey(businessKey);
        return message;
    }

    private static OrchestrationMessage arvalMessage(Map<CharSequence, CharSequence> properties) {
        return message(ContextBuilder.ARVAL_FLOW_ID, BUSINESS_KEY, properties);
    }

    private void givenSavedApplication(String applicationJson) {
        ApplicationRequestEntity entity = mock(ApplicationRequestEntity.class);
        when(entity.getApplicationJson()).thenReturn(applicationJson);
        when(applicationRequestRepo.findByBusinessKey(Long.valueOf(BUSINESS_KEY))).thenReturn(Optional.of(entity));
    }

    private static String applicationOn(OrchestrationMessage message) {
        return ProxyContext.of(message, ContextBuilder.CORRELATION, ContextBuilder.PROXY_NAME).property(APPLICATION);
    }

    // =====================================================================================
    // Flow Arval NL
    // =====================================================================================
    @Test
    void addSavedApplication_whenArvalFlow_shouldPutTheSavedApplicationOnTheMessage() {
        givenSavedApplication(SAVED_APPLICATION);
        OrchestrationMessage message = arvalMessage(Map.of());

        arvalApplicationLoader.addSavedApplication(message);

        assertThat(applicationOn(message)).isEqualTo(SAVED_APPLICATION);
    }

    /** Dupa incarcare, fluxul comun merge neschimbat: validatorul gaseste aplicatia si business key-ul. */
    @Test
    void addSavedApplication_whenArvalFlow_shouldLetTheCommonValidatorAcceptTheMessage() {
        givenSavedApplication(SAVED_APPLICATION);
        OrchestrationMessage message = arvalMessage(Map.of());

        arvalApplicationLoader.addSavedApplication(message);

        ProxyContext ctx = ProxyContext.of(message, ContextBuilder.CORRELATION, ContextBuilder.PROXY_NAME);
        assertThat(new ProxyContextValidator().validate(ctx)).isTrue();
        assertThat(ctx.getBusinessKey()).isEqualTo(BUSINESS_KEY);
        assertThat(ctx.isArvalNlFlow()).isTrue();
    }

    @Test
    void addSavedApplication_whenArvalFlow_shouldKeepTheOtherProperties() {
        givenSavedApplication(SAVED_APPLICATION);
        OrchestrationMessage message = arvalMessage(Map.of("other", "value"));

        arvalApplicationLoader.addSavedApplication(message);

        assertThat(message.getData().getProperties()).hasSize(2);
        assertThat(ProxyContext.of(message, ContextBuilder.CORRELATION, ContextBuilder.PROXY_NAME).property("other")).isEqualTo("value");
    }

    /** Daca mesajul are si el o aplicatie (cheie String sau Utf8), pe flow Arval castiga cea salvata. */
    @Test
    void addSavedApplication_whenArvalMessageAlsoHasAnApplication_shouldReplaceItWithTheSavedOne() {
        givenSavedApplication(SAVED_APPLICATION);
        Map<CharSequence, CharSequence> properties = new HashMap<>();
        properties.put(new Utf8(APPLICATION), new Utf8(MESSAGE_APPLICATION));
        OrchestrationMessage message = arvalMessage(properties);

        arvalApplicationLoader.addSavedApplication(message);

        assertThat(message.getData().getProperties()).hasSize(1);
        assertThat(applicationOn(message)).isEqualTo(SAVED_APPLICATION);
    }

    @Test
    void addSavedApplication_whenPropertiesAreNull_shouldStillPutTheSavedApplication() {
        givenSavedApplication(SAVED_APPLICATION);
        OrchestrationMessage message = arvalMessage(null);

        arvalApplicationLoader.addSavedApplication(message);

        assertThat(applicationOn(message)).isEqualTo(SAVED_APPLICATION);
    }

    @Test
    void addSavedApplication_whenNothingSaved_shouldLeaveTheMessageUnchanged() {
        when(applicationRequestRepo.findByBusinessKey(Long.valueOf(BUSINESS_KEY))).thenReturn(Optional.empty());
        OrchestrationMessage message = arvalMessage(Map.of(APPLICATION, MESSAGE_APPLICATION));

        arvalApplicationLoader.addSavedApplication(message);

        assertThat(applicationOn(message)).isEqualTo(MESSAGE_APPLICATION);
    }

    @Test
    void addSavedApplication_whenSavedApplicationIsEmpty_shouldLeaveTheMessageUnchanged() {
        givenSavedApplication(" ");
        OrchestrationMessage message = arvalMessage(Map.of());

        arvalApplicationLoader.addSavedApplication(message);

        assertThat(applicationOn(message)).isNull();
    }

    @Test
    void addSavedApplication_whenBusinessKeyIsMissing_shouldNotReadTheDatabase() {
        OrchestrationMessage withoutBusinessKey = message(ContextBuilder.ARVAL_FLOW_ID, null, Map.of());
        OrchestrationMessage blankBusinessKey = message(ContextBuilder.ARVAL_FLOW_ID, " ", Map.of());

        arvalApplicationLoader.addSavedApplication(withoutBusinessKey);
        arvalApplicationLoader.addSavedApplication(blankBusinessKey);

        verifyNoInteractions(applicationRequestRepo);
        assertThat(applicationOn(withoutBusinessKey)).isNull();
    }

    /** Nu arunca: exceptia ar iesi din consumer inainte de try si ar ajunge la containerul Kafka. */
    @Test
    void addSavedApplication_whenDatabaseFails_shouldLeaveTheMessageUnchangedWithoutThrowing() {
        when(applicationRequestRepo.findByBusinessKey(Long.valueOf(BUSINESS_KEY))).thenThrow(new RuntimeException("db down"));
        OrchestrationMessage message = arvalMessage(Map.of());

        arvalApplicationLoader.addSavedApplication(message);

        assertThat(applicationOn(message)).isNull();
    }

    @Test
    void addSavedApplication_whenBusinessKeyIsNotNumeric_shouldLeaveTheMessageUnchangedWithoutThrowing() {
        OrchestrationMessage message = message(ContextBuilder.ARVAL_FLOW_ID, "BK-001", Map.of());

        arvalApplicationLoader.addSavedApplication(message);

        verifyNoInteractions(applicationRequestRepo);
        assertThat(applicationOn(message)).isNull();
    }

    // =====================================================================================
    // Celelalte flow-uri
    // =====================================================================================
    @Test
    void addSavedApplication_whenFlowIsNotArval_shouldNotTouchTheMessage() {
        Map<CharSequence, CharSequence> properties = Map.of(APPLICATION, MESSAGE_APPLICATION);
        OrchestrationMessage message = message(ContextBuilder.FLOW_ID, BUSINESS_KEY, properties);
        OrchestrationMessage withoutFlowId = message(null, BUSINESS_KEY, properties);

        arvalApplicationLoader.addSavedApplication(message);
        arvalApplicationLoader.addSavedApplication(withoutFlowId);

        verifyNoInteractions(applicationRequestRepo);
        assertThat(message.getData().getProperties()).isSameAs(properties);
    }

    @Test
    void addSavedApplication_whenMessageOrSignalIsMissing_shouldDoNothing() {
        arvalApplicationLoader.addSavedApplication(null);
        arvalApplicationLoader.addSavedApplication(new OrchestrationMessage());

        verifyNoInteractions(applicationRequestRepo);
    }

    // =====================================================================================
    // findSavedApplicationJson - folosit si de GET /application
    // =====================================================================================
    @Test
    void findSavedApplicationJson_shouldReturnTheSavedJson() {
        givenSavedApplication(SAVED_APPLICATION);

        assertThat(arvalApplicationLoader.findSavedApplicationJson(" " + BUSINESS_KEY + " ")).contains(SAVED_APPLICATION);
    }

    @Test
    void findSavedApplicationJson_whenNothingSavedOrBusinessKeyMissing_shouldReturnEmpty() {
        when(applicationRequestRepo.findByBusinessKey(Long.valueOf(BUSINESS_KEY))).thenReturn(Optional.empty());

        assertThat(arvalApplicationLoader.findSavedApplicationJson(BUSINESS_KEY)).isEmpty();
        assertThat(arvalApplicationLoader.findSavedApplicationJson(null)).isEmpty();
        assertThat(arvalApplicationLoader.findSavedApplicationJson(" ")).isEmpty();
    }

    @Test
    void findSavedApplicationJson_whenBusinessKeyIsNotNumeric_shouldThrow() {
        assertThatThrownBy(() -> arvalApplicationLoader.findSavedApplicationJson("BK-001")).isInstanceOf(NumberFormatException.class);
        verifyNoInteractions(applicationRequestRepo);
    }
}
