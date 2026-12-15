package com.bnpp.pf.transformation.ratproxy.controller;

import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ProxyContextValidator;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ProxyResultPublisher;
import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnpp.pf.transformation.ratproxy.builder.ContextBuilder;
import com.bnpp.pf.transformation.ratproxy.service.ArvalApplicationLoader;
import com.bnpp.pf.transformation.ratproxy.service.IntegrityCheckService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.APPLICATION;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.CORRELATION_ID_NOT_PROVIDED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Fluxul nou, ca la celelalte proxy-uri: ProxyContext.of -> ProxyContextValidator -> IntegrityCheckService
 * -> status in DB -> publish. Validatorul e cel real (spy); ce se trimite pe status / error e testat in common-api.
 */
@ExtendWith(MockitoExtension.class)
class RATProxyListenerTest {
    private static final String STATUS_TOPIC = "status-topic";
    private static final String ERROR_TOPIC = "error-topic";
    private static final String VERSION = "1.0.0";
    private static final String PROXY_NAME = ContextBuilder.PROXY_NAME;
    private static final String CORRELATION = ContextBuilder.CORRELATION;
    private static final String BUSINESS_KEY = ContextBuilder.BUSINESS_KEY;
    private static final String FLOW_ID = ContextBuilder.FLOW_ID;
    private static final String OK = "OK";
    private static final String KO = "KO";

    @Mock
    private ArvalApplicationLoader arvalApplicationLoader;
    @Spy
    private ProxyContextValidator proxyContextValidator = new ProxyContextValidator();
    @Mock
    private IntegrityCheckService integrityCheckService;
    @Mock
    private ApplicationService applicationService;
    @Mock
    private ProxyResultPublisher proxyResultPublisher;

    @InjectMocks
    private RATProxyListener ratProxyListener;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(ratProxyListener, "statusTopic", STATUS_TOPIC);
        ReflectionTestUtils.setField(ratProxyListener, "errorTopic", ERROR_TOPIC);
        ReflectionTestUtils.setField(ratProxyListener, "version", VERSION);
        ReflectionTestUtils.setField(ratProxyListener, "proxyName", PROXY_NAME);
    }

    private static OrchestrationMessage message(String businessKey, String flowId) {
        String applicationJson = "{\"businessKey\":\"" + businessKey + "\"}";
        return ContextBuilder.message(flowId, ContextBuilder.COMMAND, Map.of(APPLICATION, applicationJson));
    }

    private ProxyContext published() {
        ArgumentCaptor<ProxyContext> ctx = ArgumentCaptor.forClass(ProxyContext.class);
        verify(proxyResultPublisher).publish(ctx.capture(), eq(STATUS_TOPIC), eq(ERROR_TOPIC), eq(VERSION));
        return ctx.getValue();
    }

    @Test
    void consume_whenNoErrors_shouldProcessSetStatusOkAndPublish() {
        OrchestrationMessage message = message(BUSINESS_KEY, FLOW_ID);
        ratProxyListener.consume(message, CORRELATION);

        ProxyContext ctx = published();
        InOrder inOrder = inOrder(arvalApplicationLoader, proxyContextValidator, integrityCheckService, applicationService, proxyResultPublisher);
        // aplicatia Arval se pune pe mesaj inainte de ProxyContext.of si de validare
        inOrder.verify(arvalApplicationLoader).addSavedApplication(message);
        inOrder.verify(proxyContextValidator).validate(ctx);
        inOrder.verify(integrityCheckService).loanCheckProcess(ctx);
        inOrder.verify(applicationService).updateApplicationStatus(BUSINESS_KEY, OK);
        inOrder.verify(proxyResultPublisher).publish(ctx, STATUS_TOPIC, ERROR_TOPIC, VERSION);

        assertThat(ctx.getErrors()).isEmpty();
        assertThat(ctx.getProxyName()).isEqualTo(PROXY_NAME);
        assertThat(ctx.getFlowId()).isEqualTo(FLOW_ID);
        assertThat(ctx.getBusinessKey()).isEqualTo(BUSINESS_KEY);
    }

    @Test
    void consume_whenIntegrityCheckRegistersErrors_shouldSetStatusKoAndPublish() {
        doAnswer(invocation -> {
            ProxyContext ctx = invocation.getArgument(0);
            ctx.addError("503", "RAT External API replied with error message");
            return null;
        }).when(integrityCheckService).loanCheckProcess(any());

        ratProxyListener.consume(message(BUSINESS_KEY, FLOW_ID), CORRELATION);

        ProxyContext ctx = published();
        verify(applicationService).updateApplicationStatus(BUSINESS_KEY, KO);
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("503", "RAT External API replied with error message"));
    }

    @Test
    void consume_whenCorrelationMissing_shouldPublishErrorWithoutProcessing() {
        ratProxyListener.consume(message(BUSINESS_KEY, FLOW_ID), null);

        ProxyContext ctx = published();
        verifyNoInteractions(integrityCheckService, applicationService);
        assertThat(ctx.getErrors()).extracting(Error::getErrorMessage).containsExactly(CORRELATION_ID_NOT_PROVIDED);
    }

    @Test
    void consume_whenBusinessKeyMissing_shouldPublishKoWithoutProcessing() {
        ratProxyListener.consume(message("", FLOW_ID), CORRELATION);

        ProxyContext ctx = published();
        verifyNoInteractions(integrityCheckService, applicationService);
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("400", ProxyContextValidator.BUSS_KEY_EMPTY));
    }

    @Test
    void consume_whenFlowIdMissing_shouldPublishKoWithoutProcessing() {
        ratProxyListener.consume(message(BUSINESS_KEY, null), CORRELATION);

        ProxyContext ctx = published();
        verifyNoInteractions(integrityCheckService, applicationService);
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("400", ProxyContextValidator.FLOW_ID_EMPTY));
    }

    @Test
    void consume_whenIntegrityCheckThrows_shouldPublishKoWithErrorInsteadOfThrowing() {
        doThrow(new RuntimeException("Error Occurred")).when(integrityCheckService).loanCheckProcess(any());

        ratProxyListener.consume(message(BUSINESS_KEY, FLOW_ID), CORRELATION);

        ProxyContext ctx = published();
        verifyNoInteractions(applicationService);
        assertThat(ctx.getErrors()).hasSize(1);
        assertThat(ctx.getErrors().get(0).getCode()).isEqualTo("500");
        assertThat(ctx.getErrors().get(0).getErrorMessage()).contains("Error Occurred", BUSINESS_KEY, FLOW_ID);
    }

    @Test
    void consume_whenPublishFails_shouldLetTheExceptionReachTheKafkaErrorHandler() {
        RuntimeException cause = new RuntimeException("Kafka down");
        doThrow(cause).when(proxyResultPublisher).publish(any(), any(), any(), any());

        assertThatThrownBy(() -> ratProxyListener.consume(message(BUSINESS_KEY, FLOW_ID), CORRELATION)).isSameAs(cause);
        verify(applicationService).updateApplicationStatus(BUSINESS_KEY, OK);
    }
}
