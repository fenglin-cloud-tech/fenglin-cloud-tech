package com.fenglin.cloud.integration.webhook;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fenglin.cloud.integration.IntegrationApiTestSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Webhook 签名投递、失败转死信、死信重放与丢弃（AC-02-07 / AC-02-08）。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "fl.integration.sync.mode=SYNC",
        "fl.integration.sync.scheduler-enabled=false",
        "fl.integration.sync.max-attempts=1",
        "fl.integration.webhook.worker-enabled=false",
        "fl.integration.health.scheduler-enabled=false",
        "fl.integration.security.allow-insecure-localhost=true",
        "fl.security.crypto-salt=test-salt-0123456789"
})
class WebhookDeadLetterTest extends IntegrationApiTestSupport {

    @Autowired
    private WebhookDeliveryService deliveryService;

    private static Map<String, Object> object(String externalId, String amount, int version) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("externalId", externalId);
        record.put("name", "示例对象");
        record.put("amount", amount);
        record.put("status", "ACTIVE");
        record.put("updatedAt", "2026-12-20T08:00:00Z");
        record.put("version", version);
        return record;
    }

    private static Map<String, Object> credential() {
        return Map.of("username", "u", "password", "p");
    }

    private String instance(String tenant, String endpoint) {
        Map<String, Object> mapping = mapping("custom_object", "INBOUND", List.of(
                rule("$.externalId", "externalId"),
                rule("$.name", "name"),
                rule("$.amount", "amount", true, List.of(fn("decimal", Map.of("scale", 2)))),
                rule("$.status", "status"),
                rule("$.updatedAt", "updatedAt"),
                rule("$.version", "version")
        ), List.of("externalId"));
        return createInstance(tenant, "generic-rest", endpoint, "BASIC", credential(),
                List.of(mapping));
    }

    private String subscribe(String tenant, String instanceId, String url) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("objectCode", "custom_object");
        body.put("events", List.of("created", "updated"));
        body.put("url", url);
        body.put("headers", Map.of("X-Custom", "fl"));
        body.put("maxAttempts", 1);
        body.put("timeoutMs", 2000);
        body.put("ordering", "PER_OBJECT");
        return data(callKey(HttpMethod.POST,
                "/api/admin/connectors/instances/" + instanceId + "/webhooks",
                body, tenant, "wh-sub-create-1"), 201).path("secret").asText();
    }

    @Test
    void signsDeliveriesAndReplaysDeadLetters() throws Exception {
        String tenant = tenant();
        try (StubServer server = StubServer.start(200, records(object("OBJ-1", "10.00", 1)))) {
            String instanceId = instance(tenant, server.endpoint());
            String jobId = createSyncJob(tenant, instanceId, "custom_object", "INBOUND",
                    "SOURCE_WINS");
            runJob(tenant, jobId);

            String secret = subscribe(tenant, instanceId, server.endpoint() + "/hook");
            assertNotNull(secret);

            server.respond(200, records(object("OBJ-1", "20.00", 2)));
            runJob(tenant, jobId);
            Thread.sleep(30);
            assertEquals(1, deliveryService.deliverDue(10));

            Map<String, Object> delivery = jdbc.queryForMap("""
                    SELECT delivery_id, status, attempts FROM webhook_delivery
                     WHERE tenant_id = ? ORDER BY created_at DESC LIMIT 1
                    """, tenant);
            assertEquals("SUCCEEDED", delivery.get("status"));

            Captured post = server.captured().stream()
                    .filter(item -> "POST".equals(item.method())).reduce((a, b) -> b).orElseThrow();
            String signatureHeader = post.headers().getFirst("X-FL-Signature");
            long timestamp = Long.parseLong(signatureHeader.split(",")[0].substring(2));
            assertTrue(WebhookSigner.verify(secret, signatureHeader, timestamp, post.body(), 300));
            assertTrue(post.body().contains("fl.integration.custom_object.updated.v1"));

            ResponseEntity<String> replaySucceeded = callKey(HttpMethod.POST,
                    "/api/admin/connectors/webhook-deliveries/"
                            + delivery.get("delivery_id") + "/replay",
                    null, tenant, "wh-replay-1");
            assertEquals(409, replaySucceeded.getStatusCode().value());
            assertEquals("FL140109", json(replaySucceeded).path("code").asText());

            server.respond(200, records(object("OBJ-1", "30.00", 3)));
            server.respondPost(500, "{\"error\":\"upstream\"}");
            runJob(tenant, jobId);
            Thread.sleep(30);
            deliveryService.deliverDue(10);
            String deadDelivery = jdbc.queryForObject("""
                    SELECT delivery_id FROM webhook_delivery WHERE tenant_id = ?
                     ORDER BY created_at DESC LIMIT 1
                    """, String.class, tenant);
            assertEquals("DEAD", jdbc.queryForObject("""
                    SELECT status FROM webhook_delivery WHERE delivery_id = ?
                    """, String.class, deadDelivery));

            Map<String, Object> deadLetter = jdbc.queryForMap("""
                    SELECT dead_letter_id FROM dead_letter
                     WHERE tenant_id = ? AND source = 'WEBHOOK' AND status = 'OPEN'
                    """, tenant);
            ResponseEntity<String> replayed = callKey(HttpMethod.POST,
                    "/api/admin/connectors/dead-letters/" + deadLetter.get("dead_letter_id")
                            + "/replay", null, tenant, "dl-replay-1");
            assertEquals(202, replayed.getStatusCode().value());
            assertEquals("REPLAYED", json(replayed).path("data").path("status").asText());
            assertEquals("PENDING", jdbc.queryForObject("""
                    SELECT status FROM webhook_delivery WHERE delivery_id = ?
                    """, String.class, deadDelivery));

            server.respondPost(200, "{\"ok\":true}");
            Thread.sleep(30);
            deliveryService.deliverDue(10);
            assertEquals("SUCCEEDED", jdbc.queryForObject("""
                    SELECT status FROM webhook_delivery WHERE delivery_id = ?
                    """, String.class, deadDelivery));

            server.respond(200, records(object("OBJ-1", "40.00", 4)));
            server.respondPost(500, "{\"error\":\"upstream\"}");
            runJob(tenant, jobId);
            Thread.sleep(30);
            deliveryService.deliverDue(10);
            String secondDead = jdbc.queryForObject("""
                    SELECT dead_letter_id FROM dead_letter
                     WHERE tenant_id = ? AND source = 'WEBHOOK' AND status = 'OPEN'
                     ORDER BY created_at DESC LIMIT 1
                    """, String.class, tenant);

            ResponseEntity<String> blankReason = callKey(HttpMethod.POST,
                    "/api/admin/connectors/dead-letters/" + secondDead + "/discard",
                    Map.of("reason", " "), tenant, "dl-discard-blank");
            assertEquals(400, blankReason.getStatusCode().value());

            JsonNode discarded = data(callKey(HttpMethod.POST,
                    "/api/admin/connectors/dead-letters/" + secondDead + "/discard",
                    Map.of("reason", "对端已下线，确认丢弃"), tenant, "dl-discard-1"), 200);
            assertEquals("DISCARDED", discarded.path("status").asText());

            JsonNode list = data(call(HttpMethod.GET,
                    "/api/admin/connectors/dead-letters?source=WEBHOOK", null, tenant), 200);
            assertTrue(list.path("items").size() >= 2);
        }
    }

    private String records(Map<String, Object> record) {
        try {
            return objectMapper.writeValueAsString(List.of(record));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
