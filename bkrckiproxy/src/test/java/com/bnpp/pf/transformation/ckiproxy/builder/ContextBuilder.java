package com.bnpp.pf.transformation.ckiproxy.builder;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.orchestrator.avro.ArvalOrchestrationMessage;
import com.bnp.pf.transformation.orchestrator.avro.ArvalSignal;
import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnp.pf.transformation.orchestrator.avro.Signal;
import com.bnpp.pf.pfeventstreamsplatform.Metadata;

import java.util.Map;

/** Nou: inlocuieste "new ProcessingContext()" + setteri din testele vechi. ProxyContext se construieste din mesaj. */
public final class ContextBuilder {
    public static final String CORRELATION = "corr-123";
    public static final String PROXY_NAME = "BKRCKI";
    public static final String FLOW_ID = "FLOW-1";
    /** Flow Arval NL: flowId incepe cu "arvl". */
    public static final String ARVAL_FLOW_ID = "arvl-FLOW-1";
    public static final String PRODUCER = "producer";

    private ContextBuilder() {
    }

    public static OrchestrationMessage message(String flowId, Map<CharSequence, CharSequence> properties) {
        Signal signal = new Signal();
        signal.setFlowId(flowId);
        signal.setProperties(properties);
        Metadata metadata = new Metadata();
        metadata.setProducer(PRODUCER);
        return OrchestrationMessage.newBuilder()
                .setData(signal)
                .setMetadata(metadata)
                .build();
    }

    /** Mesajul de pe ARVAL_APPLICATION; fara metadata (ora evenimentului devine ora curenta). */
    public static ArvalOrchestrationMessage arvalMessage(String flowId, Map<CharSequence, CharSequence> properties) {
        ArvalSignal signal = new ArvalSignal();
        signal.setFlowId(flowId);
        signal.setProperties(properties);
        ArvalOrchestrationMessage message = new ArvalOrchestrationMessage();
        message.setData(signal);
        return message;
    }

    /** Context dupa validare: aplicatia e deja pusa in context. */
    public static ProxyContext context(Application application) {
        return context(FLOW_ID, application);
    }

    public static ProxyContext context(String flowId, Application application) {
        ProxyContext ctx = ProxyContext.of(message(flowId, Map.of()), CORRELATION, PROXY_NAME);
        ctx.setApplication(application);
        return ctx;
    }
}
