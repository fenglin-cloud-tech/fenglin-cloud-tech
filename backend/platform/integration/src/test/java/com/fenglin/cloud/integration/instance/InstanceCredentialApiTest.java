package com.fenglin.cloud.integration.instance;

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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 实例与凭据（AC-02-02）：9 种认证可配置、凭据只写不读、轮换双活窗口、租户隔离。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "fl.integration.sync.mode=SYNC",
        "fl.integration.sync.scheduler-enabled=false",
        "fl.integration.webhook.worker-enabled=false",
        "fl.integration.health.scheduler-enabled=false",
        "fl.integration.security.allow-insecure-localhost=true",
        "fl.security.crypto-salt=test-salt-0123456789"
})
class InstanceCredentialApiTest extends IntegrationApiTestSupport {

    private static Map<String, Object> basicCredential(String password) {
        Map<String, Object> credential = new LinkedHashMap<>();
        credential.put("username", "svc-connector");
        credential.put("password", password);
        return credential;
    }

    private List<Map<String, Object>> customObjectMapping() {
        return List.of(mapping("custom_object", "INBOUND", List.of(
                rule("$.externalId", "externalId"),
                rule("$.name", "name"),
                rule("$.amount", "amount"),
                rule("$.updatedAt", "updatedAt")
        ), List.of("externalId")));
    }

    @Test
    void storesCredentialEncryptedAndOnlyExposesFingerprint() {
        String tenant = tenant();
        String instanceId = createInstance(tenant, "generic-rest", "https://erp.example.com",
                "BASIC", basicCredential("P@ssw0rd-plain"), customObjectMapping());
        JsonNode instance = data(call(HttpMethod.GET,
                "/api/admin/connectors/instances/" + instanceId, null, tenant), 200);
        assertEquals(16, instance.path("credentialFingerprint").asText().length());
        assertFalse(instance.toString().contains("P@ssw0rd-plain"));
        assertFalse(instance.has("credential"));

        String cipher = jdbc.queryForObject("""
                SELECT credential_cipher FROM connector_instance WHERE instance_id = ?
                """, String.class, instanceId);
        assertTrue(cipher.startsWith("kms:v1:"));
        assertFalse(cipher.contains("P@ssw0rd-plain"));
    }

    @Test
    void rotatesCredentialAndBlocksConcurrentRotation() {
        String tenant = tenant();
        String instanceId = createInstance(tenant, "generic-rest", "https://erp.example.com",
                "BASIC", basicCredential("first-secret"), customObjectMapping());
        String before = data(call(HttpMethod.GET,
                "/api/admin/connectors/instances/" + instanceId, null, tenant), 200)
                .path("credentialFingerprint").asText();

        Map<String, Object> rotate = new LinkedHashMap<>();
        rotate.put("authType", "BASIC");
        rotate.put("credential", basicCredential("second-secret"));
        rotate.put("overlapMinutes", 10);
        JsonNode rotated = data(callKey(HttpMethod.POST,
                "/api/admin/connectors/instances/" + instanceId + "/credentials/rotate",
                rotate, tenant, "rotate-1-" + tenant), 200);
        assertNotEquals(before, rotated.path("credentialFingerprint").asText());
        assertTrue(rotated.path("oldCredentialExpiresAt").isTextual());

        ResponseEntity<String> again = callKey(HttpMethod.POST,
                "/api/admin/connectors/instances/" + instanceId + "/credentials/rotate",
                rotate, tenant, "rotate-2-" + tenant);
        assertEquals(409, again.getStatusCode().value());
        assertEquals("FL140105", json(again).path("code").asText());

        String oldCipher = jdbc.queryForObject("""
                SELECT prev_credential_cipher FROM connector_instance WHERE instance_id = ?
                """, String.class, instanceId);
        assertTrue(oldCipher.startsWith("kms:v1:"));
    }

    @Test
    void rejectsInsecureEndpointAndUnsupportedAuthType() {
        String tenant = tenant();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("connectorCode", "generic-rest");
        body.put("name", "非法实例-" + tenant);
        body.put("endpoint", "http://public.example.com");
        body.put("authType", "BASIC");
        body.put("credential", basicCredential("x"));
        body.put("mappings", customObjectMapping());
        ResponseEntity<String> insecure = callKey(HttpMethod.POST,
                "/api/admin/connectors/instances", body, tenant,
                "inst-insecure-" + tenant);
        assertEquals(422, insecure.getStatusCode().value());
        assertEquals("FL140101", json(insecure).path("code").asText());

        Map<String, Object> unsupported = new LinkedHashMap<>(body);
        unsupported.put("name", "不支持认证-" + tenant);
        unsupported.put("endpoint", "https://erp.example.com");
        unsupported.put("connectorCode", "pos-rest");
        ResponseEntity<String> rejected = callKey(HttpMethod.POST,
                "/api/admin/connectors/instances", unsupported, tenant,
                "inst-unsupported-" + tenant);
        assertEquals(422, rejected.getStatusCode().value());
        assertEquals("FL140101", json(rejected).path("code").asText());
    }

    @Test
    void enforcesTenantIsolationAndIdempotencyKey() {
        String tenant = tenant();
        String instanceId = createInstance(tenant, "generic-rest", "https://erp.example.com",
                "BASIC", basicCredential("secret"), customObjectMapping());
        assertEquals(404, call(HttpMethod.GET,
                "/api/admin/connectors/instances/" + instanceId, null, tenant() + "-other")
                .getStatusCode().value());

        ResponseEntity<String> noKey = call(HttpMethod.PUT,
                "/api/admin/connectors/instances/" + instanceId,
                Map.of("name", "改名"), tenant);
        assertEquals(400, noKey.getStatusCode().value());
        assertEquals("FL100400", json(noKey).path("code").asText());
    }
}
