package com.fenglin.cloud.integration.runtime;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fenglin.cloud.integration.IntegrationApiTestSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 连通性探测（AC-02-01）：逐项检查结果、认证失败 424 + 详情、健康状态降级。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "fl.integration.sync.mode=SYNC",
        "fl.integration.sync.scheduler-enabled=false",
        "fl.integration.webhook.worker-enabled=false",
        "fl.integration.health.scheduler-enabled=false",
        "fl.integration.security.allow-insecure-localhost=true",
        "fl.security.crypto-salt=test-salt-0123456789"
})
class ConnectionTestApiTest extends IntegrationApiTestSupport {

    private String instance(String tenant, String endpoint) {
        Map<String, Object> mapping = mapping("sales_order", "INBOUND", List.of(
                rule("$.externalId", "externalId"),
                rule("$.amount", "amount")
        ), List.of("externalId"));
        return createInstance(tenant, "pos-rest", endpoint, "HMAC_SHA256",
                Map.of("hmacSecret", "probe-secret"), List.of(mapping));
    }

    private static String records() {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("externalId", "SO-PROBE");
        record.put("amount", "1.00");
        record.put("updatedAt", "2026-12-20T08:00:00Z");
        record.put("version", 1);
        try {
            return new ObjectMapper()
                    .writeValueAsString(List.of(record));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Test
    void returnsPerCheckResultWhenHealthy() {
        String tenant = tenant();
        try (StubServer server = StubServer.start(200, records())) {
            String instanceId = instance(tenant, server.endpoint());
            JsonNode result = data(call(HttpMethod.POST,
                    "/api/admin/connectors/instances/" + instanceId + "/test-connection",
                    Map.of("objectCode", "sales_order", "dryRunLimit", 1), tenant), 200);
            assertTrue(result.path("ok").asBoolean());
            assertEquals(1, result.path("sampleCount").asInt());
            List<String> checkNames = result.path("checks").findValuesAsText("name");
            assertTrue(checkNames.contains("ENDPOINT"));
            assertTrue(checkNames.contains("CREDENTIAL"));
            assertTrue(checkNames.contains("AUTH"));
            assertTrue(checkNames.contains("OBJECT"));
            assertTrue(checkNames.contains("RATE_LIMIT"));
            assertEquals("HEALTHY", jdbc.queryForObject("""
                    SELECT health_status FROM connector_instance WHERE instance_id = ?
                    """, String.class, instanceId));
        }
    }

    @Test
    void returns424WithDetailsOnAuthFailure() {
        String tenant = tenant();
        try (StubServer server = StubServer.start(401, "{\"error\":\"bad signature\"}")) {
            String instanceId = instance(tenant, server.endpoint());
            ResponseEntity<String> response = call(HttpMethod.POST,
                    "/api/admin/connectors/instances/" + instanceId + "/test-connection",
                    Map.of("objectCode", "sales_order"), tenant);
            assertEquals(424, response.getStatusCode().value());
            JsonNode body = json(response);
            assertEquals("FL140104", body.path("code").asText());
            assertFalse(body.path("data").path("details").isEmpty());
            assertEquals("DEGRADED", jdbc.queryForObject("""
                    SELECT health_status FROM connector_instance WHERE instance_id = ?
                    """, String.class, instanceId));
        }
    }
}
