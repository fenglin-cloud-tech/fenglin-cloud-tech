package com.fenglin.cloud.eventbus;

/**
 * 按 topic 路由：fl.audit.* 投递审计中心，其余走事件总线传输适配器。
 */
public class RoutingOutboxDispatcher implements OutboxDispatcher {

    static final String AUDIT_TOPIC_PREFIX = "fl.audit.";

    private final AuditEventDispatcher auditDispatcher;
    private final EventTransport transport;

    public RoutingOutboxDispatcher(AuditEventDispatcher auditDispatcher, EventTransport transport) {
        this.auditDispatcher = auditDispatcher;
        this.transport = transport;
    }

    @Override
    public void dispatch(OutboxMessage message) throws Exception {
        if (message.topic().startsWith(AUDIT_TOPIC_PREFIX)) {
            auditDispatcher.deliver(message);
            return;
        }
        transport.send(message);
    }
}
