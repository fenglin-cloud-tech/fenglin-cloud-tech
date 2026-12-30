package com.fenglin.cloud.eventbus.event;

import com.fenglin.cloud.eventbus.service.AuditEventDispatcher;
import com.fenglin.cloud.eventbus.service.EventTransport;
import com.fenglin.cloud.eventbus.service.OutboxMessage;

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
    public void dispatch(OutboxMessage message) {
        if (message.topic().startsWith(AUDIT_TOPIC_PREFIX)) {
            auditDispatcher.deliver(message);
            return;
        }
        transport.send(message);
    }
}
