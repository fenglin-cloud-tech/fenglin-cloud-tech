package com.fenglin.cloud.eventbus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import com.fenglin.cloud.eventbus.event.RoutingOutboxDispatcher;
import com.fenglin.cloud.eventbus.service.AuditEventDispatcher;
import com.fenglin.cloud.eventbus.service.EventTransport;
import com.fenglin.cloud.eventbus.service.OutboxMessage;
import com.fenglin.cloud.eventbus.service.impl.KafkaEventTransport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoutingOutboxDispatcherTest {

    @Test
    void auditTopicGoesToAuditChannelAndDomainTopicGoesToTransport() throws Exception {
        List<OutboxMessage> transported = new ArrayList<>();
        EventTransport transport = transported::add;
        RoutingOutboxDispatcher dispatcher = new RoutingOutboxDispatcher(
                new AuditEventDispatcher("", new ObjectMapper()), transport);

        dispatcher.dispatch(message("evt_audit", "fl.audit.event"));
        assertEquals(0, transported.size());

        dispatcher.dispatch(message("evt_domain", "fl.expense.report.submitted"));
        assertEquals(1, transported.size());
        assertEquals("evt_domain", transported.get(0).id());
    }

    @Test
    void auditPayloadExtractsInnerAuditEventFromEnvelope() throws Exception {
        AuditEventDispatcher dispatcher =
                new AuditEventDispatcher("", new ObjectMapper());
        String envelope = """
                {"eventId":"evt_1","eventType":"fl.audit.event","payload":{"id":"evt_1","action":"AUTH_LOGIN"}}
                """;

        String body = dispatcher.auditPayload(envelope);

        assertTrue(body.contains("\"action\":\"AUTH_LOGIN\""));
        assertEquals(false, body.contains("eventType"));
    }

    @Test
    void kafkaProducerUsesIdempotentConfiguration() {
        Map<String, Object> config = KafkaEventTransport.producerConfig("kafka:9092", "fl-test");

        assertEquals("kafka:9092", config.get("bootstrap.servers"));
        assertEquals("all", config.get("acks"));
        assertEquals(true, config.get("enable.idempotence"));
        assertTrue(config.containsKey("delivery.timeout.ms"));
    }

    private static OutboxMessage message(String id, String topic) {
        return new OutboxMessage(id, topic, topic, "tnt_demo", "{\"eventId\":\"" + id + "\"}",
                0, Instant.now());
    }
}
