package com.bnpp.pf.transformation.dnbproxy.builder;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnp.pf.transformation.orchestrator.avro.Signal;
import com.bnpp.pf.pfeventstreamsplatform.Metadata;

import java.util.Map;

/** Construieste ProxyContext din mesaj, ca in listener (ca la scal). */
public final class ContextBuilder {
    public static final String CORRELATION = "corr-123";
    public static final String PROXY_NAME = "DNB";
    public static final String FLOW_ID = "FLOW-1";
    public static final String PRODUCER = "producer";
    public static final String COMMAND = "dnb";

    private ContextBuilder() {
    }

    public static OrchestrationMessage message(String flowId, String command, Map<CharSequence, CharSequence> properties) {
        Signal signal = new Signal();
        signal.setFlowId(flowId);
        signal.setCommand(command);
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
        ProxyContext ctx = ProxyContext.of(message(FLOW_ID, COMMAND, Map.of()), CORRELATION, PROXY_NAME);
        ctx.setApplication(application);
        return ctx;
    }
}
