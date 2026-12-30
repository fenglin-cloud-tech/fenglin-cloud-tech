package com.fenglin.cloud.integration.mapping;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fenglin.cloud.integration.IntegrationApiTestSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 映射 API（AC-02-03）：版本化保存、校验发布、非法函数/字段拒绝、预览不落库。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "fl.integration.sync.mode=SYNC",
        "fl.integration.sync.scheduler-enabled=false",
        "fl.integration.webhook.worker-enabled=false",
        "fl.integration.health.scheduler-enabled=false",
        "fl.integration.security.allow-insecure-localhost=true",
        "fl.security.crypto-salt=test-salt-0123456789"
})
class MappingApiTest extends IntegrationApiTestSupport {

    private String instance(String tenant) {
        return createInstance(tenant, "generic-rest", "https://erp.example.com", "BASIC",
                Map.of("username", "u", "password", "p"),
                List.of(mapping("custom_object", "INBOUND", List.of(
                        rule("$.externalId", "externalId"),
                        rule("$.amount", "amount")
                ), List.of("externalId"))));
    }

    private Map<String, Object> validMapping() {
        return mapping("custom_object", "INBOUND", List.of(
                rule("$.externalId", "externalId"),
                rule("$.name", "name", true, List.of(fn("trim", Map.of()))),
                rule("$.amount", "amount", true,
                        List.of(fn("decimal", Map.of("scale", 2))))
        ), List.of("externalId"));
    }

    @Test
    void savesValidatesAndActivatesMappingVersion() {
        String tenant = tenant();
        String instanceId = instance(tenant);
        ResponseEntity<String> saved = callKey(HttpMethod.PUT,
                "/api/admin/connectors/instances/" + instanceId
                        + "/mappings/custom_object", validMapping(), tenant, "map-save-0001");
        JsonNode savedData = data(saved, 200);
        assertEquals(2, savedData.path("version").asInt());
        assertEquals("INBOUND", savedData.path("direction").asText());

        JsonNode validation = data(call(HttpMethod.POST,
                "/api/admin/connectors/instances/" + instanceId
                        + "/mappings/custom_object/validate?direction=INBOUND", null, tenant), 200);
        assertTrue(validation.path("passed").asBoolean());
        assertEquals(0, validation.path("errors").size());

        JsonNode active = data(call(HttpMethod.GET,
                "/api/admin/connectors/instances/" + instanceId
                        + "/mappings/custom_object?direction=INBOUND", null, tenant), 200);
        assertEquals(2, active.path("version").asInt());
    }

    @Test
    void rejectsUnknownFunctionAndUnknownField() {
        String tenant = tenant();
        String instanceId = instance(tenant);
        Map<String, Object> badFunction = mapping("custom_object", "INBOUND", List.of(
                rule("$.externalId", "externalId", true,
                        List.of(fn("evalScript", Map.of("code", "1+1"))))
        ), List.of("externalId"));
        ResponseEntity<String> rejected = callKey(HttpMethod.PUT,
                "/api/admin/connectors/instances/" + instanceId
                        + "/mappings/custom_object", badFunction, tenant, "map-save-bad1");
        assertEquals(422, rejected.getStatusCode().value());
        assertEquals("FL140102", json(rejected).path("code").asText());

        Map<String, Object> badField = mapping("custom_object", "INBOUND", List.of(
                rule("$.notDeclaredField", "externalId")
        ), List.of("externalId"));
        ResponseEntity<String> fieldRejected = callKey(HttpMethod.PUT,
                "/api/admin/connectors/instances/" + instanceId
                        + "/mappings/custom_object", badField, tenant, "map-save-bad2");
        assertEquals(422, fieldRejected.getStatusCode().value());
        assertEquals("FL140102", json(fieldRejected).path("code").asText());
    }

    @Test
    void previewUsesSamplesWithoutPersistingRecords() {
        String tenant = tenant();
        String instanceId = instance(tenant);
        callKey(HttpMethod.PUT, "/api/admin/connectors/instances/" + instanceId
                + "/mappings/custom_object", validMapping(), tenant, "map-save-prev");

        Map<String, Object> sample = new LinkedHashMap<>();
        sample.put("externalId", "OBJ-1");
        sample.put("name", "  示例  ");
        sample.put("amount", "12.345");
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("limit", 20);
        request.put("direction", "INBOUND");
        request.put("sample", List.of(sample, Map.of("externalId", "OBJ-2", "amount", "bad")));
        JsonNode preview = data(call(HttpMethod.POST,
                "/api/admin/connectors/instances/" + instanceId
                        + "/mappings/custom_object/preview", request, tenant), 200);
        assertEquals(2, preview.path("sampled").asInt());
        assertEquals(1, preview.path("mapped").asInt());
        assertEquals(1, preview.path("failed").asInt());
        assertEquals("示例", preview.path("rows").get(0).path("target").path("name").asText());
        assertEquals(0, count("SELECT COUNT(*) FROM sync_record WHERE tenant_id = ?", tenant));
    }
}
