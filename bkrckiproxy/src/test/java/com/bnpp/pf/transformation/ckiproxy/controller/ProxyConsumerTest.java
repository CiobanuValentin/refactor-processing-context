package com.bnpp.pf.transformation.ckiproxy.controller;

import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ProxyContextValidator;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ProxyResultPublisher;
import com.bnp.pf.transformation.orchestrator.avro.ArvalOrchestrationMessage;
import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnpp.pf.transformation.ckiproxy.builder.ContextBuilder;
import com.bnpp.pf.transformation.ckiproxy.internalfetcher.CkiFetcher;
import com.bnpp.pf.transformation.ckiproxy.service.ArvalApplicationLoader;
import com.bnpp.pf.transformation.ckiproxy.service.IntegrityCheckService;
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
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.APPLICATION_WITH_BUSINESS_KEY_NOT_FOUND;
import static com.bnp.pf.transformation.commons.api.generalproxyobs.util.ProxyObsConstant.CORRELATION_ID_NOT_PROVIDED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Rescris pentru fluxul nou: ProxyContext.of -> ProxyContextValidator -> IntegrityCheckService -> status in DB -> publish.
 * Validatorul e cel real (spy); ce se trimite pe status / error e testat in common-api (ProxyResultPublisherTest),
 * aici se verifica doar ce cere consumer-ul sa fie publicat.
 *
 * Doua fluxuri:
 *  - consumeGranting: verificarea CKI pentru orice flow; pe flow Arval NL fara erori, in plus scope bkr_cki_data + data;
 *  - consumeArval: salvarea aplicatiei de pe ARVAL_APPLICATION, raspuns cu scope application_data.
 */
@ExtendWith(MockitoExtension.class)
class ProxyConsumerTest {
    private static final String GRANTING_STATUS_TOPIC = "granting-status-topic";
    private static final String ARVAL_STATUS_TOPIC = "arval-status-topic";
    private static final String ERROR_TOPIC = "error-topic";
    private static final String VERSION = "1.0.0";
    private static final String PROXY_NAME = ContextBuilder.PROXY_NAME;
    private static final String CORRELATION = ContextBuilder.CORRELATION;
    private static final String BUSINESS_KEY = "BK-001";
    private static final String FLOW_ID = ContextBuilder.FLOW_ID;
    private static final String ARVAL_FLOW_ID = ContextBuilder.ARVAL_FLOW_ID;
    private static final String CKI_DATA_JSON = "[{\"businessKey\":\"BK-001\"}]";
    private static final String OK = "OK";
    private static final String KO = "KO";

    @Spy
    private ProxyContextValidator proxyContextValidator = new ProxyContextValidator();
    @Mock
    private ArvalApplicationLoader arvalApplicationLoader;
    @Mock
    private IntegrityCheckService integrityCheckService;
    @Mock
    private CkiFetcher ckiFetcher;
    @Mock
    private ApplicationService applicationService;
    @Mock
    private ProxyResultPublisher proxyResultPublisher;

    @InjectMocks
    private ProxyConsumer proxyConsumer;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(proxyConsumer, "grantingStatusTopic", GRANTING_STATUS_TOPIC);
        ReflectionTestUtils.setField(proxyConsumer, "arvalStatusTopic", ARVAL_STATUS_TOPIC);
        ReflectionTestUtils.setField(proxyConsumer, "errorTopic", ERROR_TOPIC);
        ReflectionTestUtils.setField(proxyConsumer, "version", VERSION);
        ReflectionTestUtils.setField(proxyConsumer, "proxyName", PROXY_NAME);
    }

    // =====================================================================================
    // Helpers
    // =====================================================================================
    private static Map<CharSequence, CharSequence> applicationProperties(String businessKey) {
        return Map.of(APPLICATION, "{\"businessKey\":\"" + businessKey + "\"}");
    }

    private static OrchestrationMessage message(String businessKey, String flowId) {
        return ContextBuilder.message(flowId, applicationProperties(businessKey));
    }

    private static ArvalOrchestrationMessage arvalMessage(String businessKey, String flowId) {
        return ContextBuilder.arvalMessage(flowId, applicationProperties(businessKey));
    }

    private void integrityCheckRegisters(String code, String message) {
        doAnswer(invocation -> {
            ProxyContext ctx = invocation.getArgument(0);
            ctx.addError(code, message);
            return null;
        }).when(integrityCheckService).loanCheckProcess(any());
    }

    /** Contextul trimis la publicare pe fluxul granting; verifica si ca publish e cerut o singura data. */
    private ProxyContext published() {
        ArgumentCaptor<ProxyContext> ctx = ArgumentCaptor.forClass(ProxyContext.class);
        verify(proxyResultPublisher).publish(ctx.capture(), eq(GRANTING_STATUS_TOPIC), eq(ERROR_TOPIC), eq(VERSION));
        return ctx.getValue();
    }

    /** Contextul trimis la publicare pe fluxul ARVAL_APPLICATION. */
    private ProxyContext publishedArval() {
        ArgumentCaptor<ProxyContext> ctx = ArgumentCaptor.forClass(ProxyContext.class);
        verify(proxyResultPublisher).publishArval(ctx.capture(), eq(ARVAL_STATUS_TOPIC), eq(ERROR_TOPIC), eq(VERSION));
        return ctx.getValue();
    }

    private void verifyNoCkiDataSentToArval() {
        verify(proxyResultPublisher, never()).publishArvalStatus(any(), any(), any(), any());
    }

    // =====================================================================================
    // consumeGranting - orice flow
    // =====================================================================================
    @Test
    void consumeGranting_whenNoErrors_shouldSetStatusOkAndPublish() {
        proxyConsumer.consumeGranting(message(BUSINESS_KEY, FLOW_ID), CORRELATION);

        ProxyContext ctx = published();
        InOrder inOrder = inOrder(proxyContextValidator, integrityCheckService, applicationService, proxyResultPublisher);
        inOrder.verify(proxyContextValidator).validate(ctx);
        inOrder.verify(integrityCheckService).loanCheckProcess(ctx);
        inOrder.verify(applicationService).updateApplicationStatus(BUSINESS_KEY, OK);
        inOrder.verify(proxyResultPublisher).publish(ctx, GRANTING_STATUS_TOPIC, ERROR_TOPIC, VERSION);

        assertThat(ctx.getErrors()).isEmpty();
        assertThat(ctx.getCorrelation()).isEqualTo(CORRELATION);
        assertThat(ctx.getProxyName()).isEqualTo(PROXY_NAME);
        assertThat(ctx.getFlowId()).isEqualTo(FLOW_ID);
        assertThat(ctx.getBusinessKey()).isEqualTo(BUSINESS_KEY);
    }

    /** Aplicatia salvata (flow Arval) trebuie pusa pe mesaj inainte ca validatorul sa caute aplicatia. */
    @Test
    void consumeGranting_shouldLoadTheSavedArvalApplicationBeforeValidating() {
        OrchestrationMessage message = message(BUSINESS_KEY, ARVAL_FLOW_ID);
        when(ckiFetcher.getCkiDataJson(BUSINESS_KEY, ARVAL_FLOW_ID)).thenReturn(CKI_DATA_JSON);

        proxyConsumer.consumeGranting(message, CORRELATION);

        InOrder inOrder = inOrder(arvalApplicationLoader, proxyContextValidator);
        inOrder.verify(arvalApplicationLoader).addSavedApplication(message);
        inOrder.verify(proxyContextValidator).validate(any());
    }

    /** Camunda nu trimite aplicatia pe flow Arval; daca nici in baza nu exista, raspunsul e KO, fara procesare. */
    @Test
    void consumeGranting_whenArvalFlowAndNoApplicationAvailable_shouldPublishKoWithoutCallingCki() {
        proxyConsumer.consumeGranting(ContextBuilder.message(ARVAL_FLOW_ID, Map.of()), CORRELATION);

        ProxyContext ctx = published();
        verifyNoInteractions(integrityCheckService, applicationService, ckiFetcher);
        verifyNoCkiDataSentToArval();
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("400", APPLICATION_WITH_BUSINESS_KEY_NOT_FOUND));
    }

    @Test
    void consumeGranting_whenFlowIsNotArval_shouldNotSendCkiDataToArval() {
        proxyConsumer.consumeGranting(message(BUSINESS_KEY, FLOW_ID), CORRELATION);

        published();
        verifyNoInteractions(ckiFetcher);
        verifyNoCkiDataSentToArval();
    }

    @Test
    void consumeGranting_whenIntegrityCheckRegistersErrors_shouldSetStatusKoAndPublish() {
        integrityCheckRegisters("502", "CKI Returned error 502:Invalid person");

        proxyConsumer.consumeGranting(message(BUSINESS_KEY, FLOW_ID), CORRELATION);

        ProxyContext ctx = published();
        verify(applicationService).updateApplicationStatus(BUSINESS_KEY, KO);
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("502", "CKI Returned error 502:Invalid person"));
    }

    @Test
    void consumeGranting_whenCorrelationMissing_shouldPublishErrorWithoutProcessing() {
        proxyConsumer.consumeGranting(message(BUSINESS_KEY, FLOW_ID), null);

        ProxyContext ctx = published();
        verifyNoInteractions(integrityCheckService, applicationService, ckiFetcher);
        assertThat(ctx.getErrors())
                .extracting(Error::getErrorMessage)
                .containsExactly(CORRELATION_ID_NOT_PROVIDED);
    }

    @Test
    void consumeGranting_whenBusinessKeyMissing_shouldPublishKoWithoutCallingCki() {
        proxyConsumer.consumeGranting(message("", FLOW_ID), CORRELATION);

        ProxyContext ctx = published();
        verifyNoInteractions(integrityCheckService, applicationService, ckiFetcher);
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("400", ProxyContextValidator.BUSS_KEY_EMPTY));
    }

    @Test
    void consumeGranting_whenFlowIdMissing_shouldPublishKoWithoutCallingCki() {
        proxyConsumer.consumeGranting(message(BUSINESS_KEY, null), CORRELATION);

        ProxyContext ctx = published();
        verifyNoInteractions(integrityCheckService, applicationService, ckiFetcher);
        verifyNoCkiDataSentToArval();
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("400", ProxyContextValidator.FLOW_ID_EMPTY));
    }

    @Test
    void consumeGranting_whenIntegrityCheckThrows_shouldPublishKoWithErrorInsteadOfThrowing() {
        doThrow(new RuntimeException("Error Occurred")).when(integrityCheckService).loanCheckProcess(any());

        proxyConsumer.consumeGranting(message(BUSINESS_KEY, FLOW_ID), CORRELATION);

        ProxyContext ctx = published();
        verifyNoInteractions(applicationService);
        assertThat(ctx.getErrors()).hasSize(1);
        assertThat(ctx.getErrors().get(0).getCode()).isEqualTo("500");
        assertThat(ctx.getErrors().get(0).getErrorMessage()).contains("Error Occurred", BUSINESS_KEY, FLOW_ID);
    }

    @Test
    void consumeGranting_whenStatusUpdateFails_shouldPublishKoWithError() {
        doThrow(new RuntimeException("db down")).when(applicationService).updateApplicationStatus(BUSINESS_KEY, OK);

        proxyConsumer.consumeGranting(message(BUSINESS_KEY, FLOW_ID), CORRELATION);

        ProxyContext ctx = published();
        assertThat(ctx.getErrors()).hasSize(1);
        assertThat(ctx.getErrors().get(0).getCode()).isEqualTo("500");
        assertThat(ctx.getErrors().get(0).getErrorMessage()).contains("db down");
    }

    @Test
    void consumeGranting_whenPublishFails_shouldLetTheExceptionReachTheKafkaContainer() {
        RuntimeException cause = new RuntimeException("Kafka down");
        doThrow(cause).when(proxyResultPublisher).publish(any(), any(), any(), any());

        assertThatThrownBy(() -> proxyConsumer.consumeGranting(message(BUSINESS_KEY, FLOW_ID), CORRELATION)).isSameAs(cause);
        verify(applicationService).updateApplicationStatus(BUSINESS_KEY, OK);
    }

    // =====================================================================================
    // consumeGranting - flow Arval NL (flowId incepe cu "arvl")
    // =====================================================================================
    @Test
    void consumeGranting_whenArvalFlowAndNoErrors_shouldAlsoSendCkiDataToArval() {
        when(ckiFetcher.getCkiDataJson(BUSINESS_KEY, ARVAL_FLOW_ID)).thenReturn(CKI_DATA_JSON);

        proxyConsumer.consumeGranting(message(BUSINESS_KEY, ARVAL_FLOW_ID), CORRELATION);

        ProxyContext ctx = published();
        InOrder inOrder = inOrder(integrityCheckService, ckiFetcher, applicationService, proxyResultPublisher);
        inOrder.verify(integrityCheckService).loanCheckProcess(ctx);
        inOrder.verify(ckiFetcher).getCkiDataJson(BUSINESS_KEY, ARVAL_FLOW_ID);
        inOrder.verify(applicationService).updateApplicationStatus(BUSINESS_KEY, OK);
        inOrder.verify(proxyResultPublisher).publish(ctx, GRANTING_STATUS_TOPIC, ERROR_TOPIC, VERSION);
        inOrder.verify(proxyResultPublisher).publishArvalStatus(ctx, ARVAL_STATUS_TOPIC, VERSION,
                Map.of("scope", "bkr_cki_data", "data", CKI_DATA_JSON));

        assertThat(ctx.getErrors()).isEmpty();
    }

    @Test
    void consumeGranting_whenArvalFlowAndCkiFailed_shouldSendNothingToArval() {
        integrityCheckRegisters("502", "CKI Returned error 502:Invalid person");

        proxyConsumer.consumeGranting(message(BUSINESS_KEY, ARVAL_FLOW_ID), CORRELATION);

        ProxyContext ctx = published();
        verify(applicationService).updateApplicationStatus(BUSINESS_KEY, KO);
        verifyNoInteractions(ckiFetcher);
        verifyNoCkiDataSentToArval();
        assertThat(ctx.getErrors()).hasSize(1);
    }

    /** Daca datele pentru Arval nu pot fi construite, flow-ul iese KO; nu se trimite OK la Camunda fara date la Arval. */
    @Test
    void consumeGranting_whenArvalFlowAndCkiDataCannotBeBuilt_shouldPublishKoAndSendNothingToArval() {
        when(ckiFetcher.getCkiDataJson(BUSINESS_KEY, ARVAL_FLOW_ID)).thenThrow(new IllegalStateException("Unable to serialize CKI data for Arval"));

        proxyConsumer.consumeGranting(message(BUSINESS_KEY, ARVAL_FLOW_ID), CORRELATION);

        ProxyContext ctx = published();
        verifyNoInteractions(applicationService);
        verifyNoCkiDataSentToArval();
        assertThat(ctx.getErrors()).hasSize(1);
        assertThat(ctx.getErrors().get(0).getCode()).isEqualTo("500");
        assertThat(ctx.getErrors().get(0).getErrorMessage()).contains("Unable to serialize CKI data for Arval");
    }

    @Test
    void consumeGranting_whenArvalFlowAndStatusUpdateFails_shouldPublishKoAndSendNothingToArval() {
        when(ckiFetcher.getCkiDataJson(BUSINESS_KEY, ARVAL_FLOW_ID)).thenReturn(CKI_DATA_JSON);
        doThrow(new RuntimeException("db down")).when(applicationService).updateApplicationStatus(BUSINESS_KEY, OK);

        proxyConsumer.consumeGranting(message(BUSINESS_KEY, ARVAL_FLOW_ID), CORRELATION);

        ProxyContext ctx = published();
        verifyNoCkiDataSentToArval();
        assertThat(ctx.getErrors()).hasSize(1);
    }

    @Test
    void consumeGranting_whenArvalFlowAndPublishFails_shouldSendNothingToArval() {
        when(ckiFetcher.getCkiDataJson(BUSINESS_KEY, ARVAL_FLOW_ID)).thenReturn(CKI_DATA_JSON);
        RuntimeException cause = new RuntimeException("Kafka down");
        doThrow(cause).when(proxyResultPublisher).publish(any(), any(), any(), any());

        assertThatThrownBy(() -> proxyConsumer.consumeGranting(message(BUSINESS_KEY, ARVAL_FLOW_ID), CORRELATION)).isSameAs(cause);
        verifyNoCkiDataSentToArval();
    }

    // =====================================================================================
    // consumeArval - ARVAL_APPLICATION
    // =====================================================================================
    @Test
    void consumeArval_whenNoErrors_shouldSaveApplicationAndPublishApplicationDataScope() {
        proxyConsumer.consumeArval(arvalMessage(BUSINESS_KEY, ARVAL_FLOW_ID), CORRELATION);

        ProxyContext ctx = publishedArval();
        InOrder inOrder = inOrder(proxyContextValidator, integrityCheckService, applicationService, proxyResultPublisher);
        inOrder.verify(proxyContextValidator).validate(ctx);
        inOrder.verify(integrityCheckService).saveArvalApplication(ctx);
        inOrder.verify(applicationService).updateApplicationStatus(BUSINESS_KEY, OK);
        inOrder.verify(proxyResultPublisher).publishArval(ctx, ARVAL_STATUS_TOPIC, ERROR_TOPIC, VERSION);

        assertThat(ctx.getErrors()).isEmpty();
        assertThat(ctx.getBusinessKey()).isEqualTo(BUSINESS_KEY);
        assertThat(ctx.getFlowId()).isEqualTo(ARVAL_FLOW_ID);
        assertThat(ctx.getResultProperties()).containsEntry("scope", "application_data");
    }

    /** Pe acest flux nu se face verificarea CKI si nu se publica nimic pe topicul de status granting. */
    @Test
    void consumeArval_shouldNotRunTheCkiCheckOrPublishOnGrantingTopic() {
        proxyConsumer.consumeArval(arvalMessage(BUSINESS_KEY, ARVAL_FLOW_ID), CORRELATION);

        publishedArval();
        verifyNoInteractions(arvalApplicationLoader);
        verify(integrityCheckService, never()).loanCheckProcess(any());
        verify(proxyResultPublisher, never()).publish(any(), any(), any(), any());
        verifyNoInteractions(ckiFetcher);
        verifyNoCkiDataSentToArval();
    }

    @Test
    void consumeArval_whenSaveRegistersError_shouldSetStatusKoAndPublish() {
        doAnswer(invocation -> {
            ProxyContext ctx = invocation.getArgument(0);
            ctx.addError("500", "Error occurred when trying to save application to database.");
            return null;
        }).when(integrityCheckService).saveArvalApplication(any());

        proxyConsumer.consumeArval(arvalMessage(BUSINESS_KEY, ARVAL_FLOW_ID), CORRELATION);

        ProxyContext ctx = publishedArval();
        verify(applicationService).updateApplicationStatus(BUSINESS_KEY, KO);
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("500", "Error occurred when trying to save application to database."));
    }

    @Test
    void consumeArval_whenBusinessKeyMissing_shouldPublishKoWithoutSaving() {
        proxyConsumer.consumeArval(arvalMessage("", ARVAL_FLOW_ID), CORRELATION);

        ProxyContext ctx = publishedArval();
        verifyNoInteractions(integrityCheckService, applicationService);
        assertThat(ctx.getErrors())
                .extracting(Error::getCode, Error::getErrorMessage)
                .containsExactly(tuple("400", ProxyContextValidator.BUSS_KEY_EMPTY));
    }

    @Test
    void consumeArval_whenCorrelationMissing_shouldPublishErrorWithoutSaving() {
        proxyConsumer.consumeArval(arvalMessage(BUSINESS_KEY, ARVAL_FLOW_ID), null);

        ProxyContext ctx = publishedArval();
        verifyNoInteractions(integrityCheckService, applicationService);
        assertThat(ctx.getErrors())
                .extracting(Error::getErrorMessage)
                .containsExactly(CORRELATION_ID_NOT_PROVIDED);
    }

    @Test
    void consumeArval_whenSaveThrows_shouldPublishKoWithErrorInsteadOfThrowing() {
        doThrow(new RuntimeException("Error Occurred")).when(integrityCheckService).saveArvalApplication(any());

        proxyConsumer.consumeArval(arvalMessage(BUSINESS_KEY, ARVAL_FLOW_ID), CORRELATION);

        ProxyContext ctx = publishedArval();
        verifyNoInteractions(applicationService);
        assertThat(ctx.getErrors()).hasSize(1);
        assertThat(ctx.getErrors().get(0).getCode()).isEqualTo("500");
        assertThat(ctx.getErrors().get(0).getErrorMessage()).contains("Error Occurred", BUSINESS_KEY, ARVAL_FLOW_ID);
    }

    @Test
    void consumeArval_whenStatusUpdateFails_shouldPublishKoWithError() {
        doThrow(new RuntimeException("db down")).when(applicationService).updateApplicationStatus(BUSINESS_KEY, OK);

        proxyConsumer.consumeArval(arvalMessage(BUSINESS_KEY, ARVAL_FLOW_ID), CORRELATION);

        ProxyContext ctx = publishedArval();
        assertThat(ctx.getErrors()).hasSize(1);
        assertThat(ctx.getErrors().get(0).getErrorMessage()).contains("db down");
    }

    @Test
    void consumeArval_whenPublishFails_shouldLetTheExceptionReachTheKafkaContainer() {
        RuntimeException cause = new RuntimeException("Kafka down");
        doThrow(cause).when(proxyResultPublisher).publishArval(any(), any(), any(), any());

        assertThatThrownBy(() -> proxyConsumer.consumeArval(arvalMessage(BUSINESS_KEY, ARVAL_FLOW_ID), CORRELATION)).isSameAs(cause);
        verify(applicationService).updateApplicationStatus(BUSINESS_KEY, OK);
    }
}
