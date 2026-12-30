package com.fenglin.cloud.integration.open;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import com.fenglin.cloud.integration.IntegrationApiTestSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 开放入站端点（设计 02 §11.2）：HMAC 签名、时间窗、nonce 防重放、版本回退拒绝。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "fl.integration.sync.mode=SYNC",
        "fl.integration.sync.scheduler-enabled=false",
        "fl.integration.webhook.worker-enabled=false",
        "fl.integration.health.scheduler-enabled=false",
        "fl.integration.security.allow-insecure-localhost=true",
        "fl.security.crypto-salt=test-salt-0123456789"
})
class OpenIngestTest extends IntegrationApiTestSupport {

    private static final String SECRET = "ingest-hmac-secret";

    private String instance(String tenant) {
        Map<String, Object> mapping = mapping("custom_object", "INBOUND", List.of(
                rule("$.externalId", "externalId"),
                rule("$.name", "name"),
                rule("$.amount", "amount", true, List.of(fn("decimal", Map.of("scale", 2)))),
                rule("$.updatedAt", "updatedAt")
        ), List.of("externalId"));
        return createInstance(tenant, "generic-rest", "https://ingest.example.com",
                "HMAC_SHA256", Map.of("hmacSecret", SECRET), List.of(mapping));
    }

    private String payload(String externalId, String amount, int version) throws Exception {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("externalId", externalId);
        data.put("name", "入站对象");
        data.put("amount", amount);
        data.put("updatedAt", "2026-12-20T08:00:00Z");
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("objectCode", "custom_object");
        envelope.put("externalId", externalId);
        envelope.put("version", version);
        envelope.put("updatedAt", "2026-12-20T08:00:00Z");
        envelope.put("data", data);
        return objectMapper.writeValueAsString(envelope);
    }

    private Map<String, String> signedHeaders(String nonce, String body, String signatureOverride) {
        long timestamp = Instant.now().getEpochSecond();
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json;charset=UTF-8");
        headers.put("X-FL-Timestamp", String.valueOf(timestamp));
        headers.put("X-FL-Nonce", nonce);
        headers.put("X-FL-Signature", signatureOverride == null
                ? hmac(timestamp + "." + nonce + "." + body) : signatureOverride);
        return headers;
    }

    /** 使用 JDK HttpClient，避免 HttpURLConnection 在 401 流式请求下的重试限制。 */
    private HttpResponse<String> post(String path, String body, Map<String, String> headers)
            throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(
                        URI.create(rest.getRootUri() + path))
                .timeout(Duration.ofSeconds(5));
        headers.forEach(builder::header);
        builder.POST(HttpRequest.BodyPublishers.ofString(body));
        return HttpClient.newHttpClient().send(builder.build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode parse(HttpResponse<String> response) throws Exception {
        return objectMapper.readTree(response.body());
    }

    private String hmac(String canonical) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (InvalidKeyException | NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Test
    void acceptsSignedIngestAndRejectsReplayAndRollback() throws Exception {
        String tenant = tenant();
        String instanceId = instance(tenant);
        String path = "/api/open/connectors/" + instanceId + "/ingest";
        String body = payload("OBJ-I1", "5.00", 2);

        String nonce = UUID.randomUUID().toString();
        HttpResponse<String> accepted = post(path, body, signedHeaders(nonce, body, null));
        assertEquals(200, accepted.statusCode(), accepted.body());
        JsonNode acceptedData = parse(accepted).path("data");
        assertEquals(1, acceptedData.path("accepted").asInt());
        assertEquals(2, jdbc.queryForObject("""
                SELECT version FROM sync_record
                 WHERE tenant_id = ? AND object_code = 'custom_object' AND external_id = 'OBJ-I1'
                """, Integer.class, tenant));

        HttpResponse<String> replay = post(path, body, signedHeaders(nonce, body, null));
        assertEquals(409, replay.statusCode());
        assertEquals("FL100409", parse(replay).path("code").asText());

        HttpResponse<String> tampered = post(path, body,
                signedHeaders(UUID.randomUUID().toString(), body, "deadbeef"));
        assertEquals(401, tampered.statusCode());
        assertEquals("FL100401", parse(tampered).path("code").asText());

        String staleBody = payload("OBJ-I1", "6.00", 1);
        HttpResponse<String> stale = post(path, staleBody,
                signedHeaders(UUID.randomUUID().toString(), staleBody, null));
        assertEquals(409, stale.statusCode());
        assertEquals("FL140106", parse(stale).path("code").asText());
    }
}
