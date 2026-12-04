package com.bnp.pf.transformation.scalproxy.builder;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnp.pf.transformation.orchestrator.avro.Signal;
import com.bnpp.pf.pfeventstreamsplatform.Metadata;

import java.util.Map;

/** Nou: inlocuieste "new ProcessingContext()" + setteri din testele vechi. ProxyContext se construieste din mesaj. */
public final class ContextBuilder {
    public static final String CORRELATION = "corr-123";
    public static final String PROXY_NAME = "SCAL";
    public static final String FLOW_ID = "FLOW-1";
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

    /** Context dupa validare: aplicatia e deja pusa in context. */
    public static ProxyContext context(Application application) {
        ProxyContext ctx = ProxyContext.of(message(FLOW_ID, Map.of()), CORRELATION, PROXY_NAME);
        ctx.setApplication(application);
        return ctx;
    }
}
