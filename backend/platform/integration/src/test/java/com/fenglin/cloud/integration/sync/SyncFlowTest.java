package com.fenglin.cloud.integration.sync;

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
import com.fenglin.cloud.integration.mapping.MappingEngine;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingDocument;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingResult;
import com.fenglin.cloud.integration.mapping.MappingRepository;
import com.fenglin.cloud.integration.support.Hashing;
import com.fenglin.cloud.integration.support.Json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 双向同步核心验收（AC-02-04 / AC-02-06）：
 * 重复同步不重复写、认证失败降级、映射错误进死信、环回抑制、MANUAL 冲突可裁决。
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
class SyncFlowTest extends IntegrationApiTestSupport {

    @Autowired
    private MappingEngine mappingEngine;
    @Autowired
    private MappingRepository mappingRepository;
    @Autowired
    private LoopSuppressor loopSuppressor;
    @Autowired
    private Json json;

    private static Map<String, Object> order(String externalId, String amount, int version) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("externalId", externalId);
        record.put("order_no", externalId);
        record.put("created_at", "2026-12-20 08:00:00");
        record.put("amount", amount);
        record.put("status", "PAID");
        record.put("updatedAt", "2026-12-20T08:00:00Z");
        record.put("version", version);
        return record;
    }

    private static Map<String, Object> credential() {
        return Map.of("hmacSecret", "hmac-test-secret");
    }

    private List<Map<String, Object>> salesOrderMapping() {
        return List.of(mapping("sales_order", "INBOUND", List.of(
                rule("$.externalId", "externalId"),
                rule("$.order_no", "orderNo"),
                rule("$.created_at", "createdAt"),
                rule("$.amount", "amount", true,
                        List.of(fn("decimal", Map.of("scale", 2)))),
                rule("$.status", "status", true,
                        List.of(fn("codeMap", Map.of("map", Map.of("PAID", "CONFIRMED"),
                                "default", "UNKNOWN")))),
                rule("$.updatedAt", "updatedAt"),
                rule("$.version", "version")
        ), List.of("externalId")));
    }

    private String instance(String tenant, String endpoint) {
        return createInstance(tenant, "pos-rest", endpoint, "HMAC_SHA256", credential(),
                salesOrderMapping());
    }

    @Test
    void repeatedSyncDoesNotDuplicateBusinessData() {
        String tenant = tenant();
        String records = recordsJson(order("SO-1", "128.50", 1), order("SO-2", "20.00", 1));
        try (StubServer server = StubServer.start(200, records)) {
            String instanceId = instance(tenant, server.endpoint());
            String jobId = createSyncJob(tenant, instanceId, "sales_order", "INBOUND",
                    "SOURCE_WINS");

            JsonNode first = runJob(tenant, jobId);
            assertEquals("SUCCEEDED", first.path("status").asText());
            assertEquals(2, first.path("counters").path("read").asInt());
            assertEquals(2, first.path("counters").path("written").asInt());

            JsonNode second = runJob(tenant, jobId);
            assertEquals(0, second.path("counters").path("written").asInt());
            assertEquals(2, second.path("counters").path("skipped").asInt());

            JsonNode third = runJob(tenant, jobId);
            assertEquals(0, third.path("counters").path("written").asInt());

            assertEquals(2, count("""
                    SELECT COUNT(*) FROM sync_record
                     WHERE tenant_id = ? AND instance_id = ? AND object_code = 'sales_order'
                    """, tenant, instanceId));
            assertEquals(3, count("""
                    SELECT COUNT(*) FROM sync_run WHERE tenant_id = ? AND job_id = ?
                    """, tenant, jobId));
            assertNotNull(server.last());
            assertNotNull(server.last().headers().getFirst("X-FL-Signature"));
            assertTrue(server.last().path().contains("updated_since="));
        }
    }

    @Test
    void authFailureMarksInstanceDegraded() {
        String tenant = tenant();
        try (StubServer server = StubServer.start(401, "{\"error\":\"invalid signature\"}")) {
            String instanceId = instance(tenant, server.endpoint());
            String jobId = createSyncJob(tenant, instanceId, "sales_order", "INBOUND",
                    "SOURCE_WINS");
            JsonNode run = runJob(tenant, jobId);
            assertEquals("FAILED", run.path("status").asText());
            assertEquals("FL140104", run.path("errorCode").asText());
            String health = jdbc.queryForObject("""
                    SELECT health_status FROM connector_instance WHERE instance_id = ?
                    """, String.class, instanceId);
            assertEquals("DEGRADED", health);
        }
    }

    @Test
    void mappingErrorCreatesDeadLetterAndDoesNotWriteRecord() {
        String tenant = tenant();
        try (StubServer server = StubServer.start(200,
                recordsJson(order("SO-BAD", "not-a-number", 1)))) {
            String instanceId = instance(tenant, server.endpoint());
            String jobId = createSyncJob(tenant, instanceId, "sales_order", "INBOUND",
                    "SOURCE_WINS");
            JsonNode run = runJob(tenant, jobId);
            assertEquals("PARTIAL", run.path("status").asText());
            assertEquals(1, run.path("counters").path("failed").asInt());
            assertEquals(0, count("""
                    SELECT COUNT(*) FROM sync_record WHERE tenant_id = ? AND object_code = 'sales_order'
                    """, tenant));
            assertEquals(1, count("""
                    SELECT COUNT(*) FROM dead_letter
                     WHERE tenant_id = ? AND source = 'SYNC' AND status = 'OPEN'
                    """, tenant));

            String deadLetterId = jdbc.queryForObject("""
                    SELECT dead_letter_id FROM dead_letter
                     WHERE tenant_id = ? AND source = 'SYNC' AND status = 'OPEN'
                    """, String.class, tenant);
            JsonNode replayed = data(callKey(HttpMethod.POST,
                    "/api/admin/connectors/dead-letters/" + deadLetterId + "/replay",
                    null, tenant, "dl-sync-replay-1"), 202);
            assertEquals("REPLAYED", replayed.path("status").asText());
            assertEquals(1, count("""
                    SELECT COUNT(*) FROM sync_record WHERE tenant_id = ? AND object_code = 'sales_order'
                    """, tenant));
            ResponseEntity<String> replayAgain = callKey(HttpMethod.POST,
                    "/api/admin/connectors/dead-letters/" + deadLetterId + "/replay",
                    null, tenant, "dl-sync-replay-2");
            assertEquals(409, replayAgain.getStatusCode().value());
            assertEquals("FL140109", json(replayAgain).path("code").asText());
        }
    }

    @Test
    void loopSuppressionSkipsEchoedWrites() {
        String tenant = tenant();
        Map<String, Object> record = order("SO-LOOP", "10.00", 1);
        try (StubServer server = StubServer.start(200, recordsJson(record))) {
            String instanceId = instance(tenant, server.endpoint());
            MappingDocument document = mappingRepository
                    .findActive(tenant, instanceId, "sales_order", "INBOUND")
                    .orElseThrow().document();
            MappingResult mapped = mappingEngine.apply(document, record, tenant);
            loopSuppressor.register(tenant, instanceId, "sales_order", "SO-LOOP",
                    "evt-echo", Hashing.sha256(
                            json.canonical(mapped.target())), 10);

            String jobId = createSyncJob(tenant, instanceId, "sales_order", "INBOUND",
                    "SOURCE_WINS");
            JsonNode run = runJob(tenant, jobId);
            assertEquals(0, run.path("counters").path("written").asInt());
            assertEquals(1, run.path("counters").path("skipped").asInt());
            assertEquals(0, count("""
                    SELECT COUNT(*) FROM sync_record WHERE tenant_id = ? AND object_code = 'sales_order'
                    """, tenant));
        }
    }

    @Test
    void manualConflictIsRecordedAndCanBeResolved() {
        String tenant = tenant();
        try (StubServer server = StubServer.start(200,
                recordsJson(order("SO-C", "10.00", 1)))) {
            String instanceId = instance(tenant, server.endpoint());
            String jobId = createSyncJob(tenant, instanceId, "sales_order", "INBOUND", "MANUAL");
            assertEquals(1, runJob(tenant, jobId).path("counters").path("written").asInt());
            assertEquals(0, runJob(tenant, jobId).path("counters").path("written").asInt());

            server.respond(200, recordsJson(order("SO-C", "99.00", 1)));
            JsonNode conflictRun = runJob(tenant, jobId);
            assertEquals(1, conflictRun.path("counters").path("conflicts").asInt());
            assertEquals(0, conflictRun.path("counters").path("written").asInt());

            JsonNode conflicts = data(call(HttpMethod.GET,
                    "/api/internal/integration/conflicts", null, tenant), 200);
            String conflictId = conflicts.path("items").get(0).path("conflictId").asText();
            data(call(HttpMethod.POST,
                    "/api/internal/integration/conflicts/" + conflictId + "/resolve",
                    Map.of("resolution", "REMOTE"), tenant), 200);

            String payload = jdbc.queryForObject("""
                    SELECT payload_json FROM sync_record
                     WHERE tenant_id = ? AND object_code = 'sales_order' AND external_id = 'SO-C'
                    """, String.class, tenant);
            JsonNode stored = json.read(payload);
            assertEquals(99.0, stored.path("amount").asDouble());
        }
    }

    @Test
    void outboundSyncPushesRecordsAndRegistersLoopWindow() {
        String tenant = tenant();
        try (StubServer server = StubServer.start(200, "{}")) {
            Map<String, Object> mapping = mapping("custom_object", "OUTBOUND", List.of(
                    rule("externalId", "externalId"),
                    rule("name", "name"),
                    rule("amount", "amount", true,
                            List.of(fn("decimal", Map.of("scale", 2)))),
                    rule("updatedAt", "updatedAt")
            ), List.of("externalId"));
            String instanceId = createInstance(tenant, "generic-rest", server.endpoint(),
                    "BASIC", Map.of("username", "u", "password", "p"), List.of(mapping));
            String jobId = createSyncJob(tenant, instanceId, "custom_object", "OUTBOUND",
                    "SOURCE_WINS");

            Map<String, Object> record = new LinkedHashMap<>();
            record.put("externalId", "OBJ-OUT");
            record.put("name", "出站对象");
            record.put("amount", 12.5);
            record.put("updatedAt", "2026-12-20T08:00:00Z");
            data(call(HttpMethod.POST, "/api/internal/integration/outbound-records",
                    Map.of("instanceId", instanceId, "objectCode", "custom_object",
                            "externalId", "OBJ-OUT", "version", 1, "payload", record),
                    tenant), 200);

            JsonNode run = runJob(tenant, jobId);
            assertEquals("SUCCEEDED", run.path("status").asText());
            assertEquals(1, run.path("counters").path("written").asInt());
            assertEquals("SENT", jdbc.queryForObject("""
                    SELECT status FROM sync_outbound_record
                     WHERE tenant_id = ? AND external_id = 'OBJ-OUT'
                    """, String.class, tenant));
            Captured post = server.captured().stream()
                    .filter(item -> "POST".equals(item.method())).reduce((a, b) -> b).orElseThrow();
            assertTrue(post.body().contains("\"origin\":\"FL_INTERNAL\""));
            assertEquals(1, count("""
                    SELECT COUNT(*) FROM loop_suppression
                     WHERE tenant_id = ? AND external_id = 'OBJ-OUT'
                    """, tenant));
        }
    }

    private String recordsJson(Map<String, Object>... records) {
        try {
            return objectMapper.writeValueAsString(List.of(records));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
