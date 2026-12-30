package com.fenglin.cloud.integration;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 连接器平台 API 测试基座：统一身份头（租户 + PLATFORM_ADMIN）、JSON 读写、本地桩服务。
 */
public abstract class IntegrationApiTestSupport {

    private static final AtomicInteger TENANT_SEQ = new AtomicInteger();

    @Autowired
    protected TestRestTemplate rest;
    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected ObjectMapper objectMapper;

    /**
     * 关闭输出流式发送：JDK HttpURLConnection 在 401 + 流式请求体时会抛
     * "cannot retry due to server authentication"，这里改为缓冲模式以校验错误响应体。
     */
    @BeforeEach
    void bufferRequestBody() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setOutputStreaming(false);
        rest.getRestTemplate().setRequestFactory(factory);
    }

    protected String tenant() {
        return "t" + TENANT_SEQ.incrementAndGet() + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    protected HttpHeaders auth(String tenantId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.add("X-FL-Tenant", tenantId);
        headers.add("X-FL-User", "u-integration-test");
        headers.add("X-FL-Roles", "PLATFORM_ADMIN");
        headers.add("X-FL-Perms", "admin.connector.read,admin.connector.write");
        return headers;
    }

    protected ResponseEntity<String> call(HttpMethod method, String path, Object body,
                                          String tenantId) {
        HttpHeaders headers = auth(tenantId);
        HttpEntity<Object> entity = new HttpEntity<>(body, headers);
        return rest.exchange(path, method, entity, String.class);
    }

    protected ResponseEntity<String> call(HttpMethod method, String path, Object body,
                                          HttpHeaders headers) {
        return rest.exchange(path, method, new HttpEntity<>(body, headers), String.class);
    }

    /** 带 Idempotency-Key 的写请求。 */
    protected ResponseEntity<String> callKey(HttpMethod method, String path, Object body,
                                             String tenantId, String key) {
        HttpHeaders headers = auth(tenantId);
        headers.add("Idempotency-Key", key);
        return rest.exchange(path, method, new HttpEntity<>(body, headers), String.class);
    }

    protected JsonNode json(ResponseEntity<String> response) {
        try {
            return objectMapper.readTree(response.getBody() == null ? "{}" : response.getBody());
        } catch (IOException ex) {
            throw new IllegalStateException("响应不是合法 JSON：" + response.getBody(), ex);
        }
    }

    protected JsonNode ok(ResponseEntity<String> response, int expectedStatus) {
        assertEquals(expectedStatus, response.getStatusCode().value(),
                "响应状态不符，body=" + response.getBody());
        return json(response);
    }

    protected JsonNode data(ResponseEntity<String> response, int expectedStatus) {
        return ok(response, expectedStatus).path("data");
    }

    protected String createInstance(String tenantId, String connectorCode, String endpoint,
                                    String authType, Map<String, Object> credential,
                                    List<Map<String, Object>> mappings) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("connectorCode", connectorCode);
        body.put("name", "实例-" + UUID.randomUUID().toString().substring(0, 8));
        body.put("endpoint", endpoint);
        body.put("authType", authType);
        body.put("credential", credential);
        body.put("networkProfile", "PUBLIC");
        body.put("rateLimit", Map.of("maxRequestsPerSecond", 200, "maxConcurrency", 4));
        body.put("timezone", "Asia/Shanghai");
        body.put("mappings", mappings);
        body.put("tags", List.of("test"));
        ResponseEntity<String> response = callKey(HttpMethod.POST,
                "/api/admin/connectors/instances", body, tenantId, "inst-" + UUID.randomUUID());
        JsonNode data = data(response, 201);
        String instanceId = data.path("instanceId").asText();
        assertNotNull(instanceId);
        return instanceId;
    }

    protected Map<String, Object> mapping(String objectCode, String direction,
                                          List<Map<String, Object>> rules,
                                          List<String> idempotencyFields) {
        Map<String, Object> mapping = new LinkedHashMap<>();
        mapping.put("objectCode", objectCode);
        mapping.put("direction", direction);
        mapping.put("version", 1);
        mapping.put("mode", "UPSERT");
        mapping.put("idempotencyKey", Map.of("fields", idempotencyFields));
        mapping.put("rules", rules);
        mapping.put("defaults", Map.of());
        mapping.put("postConditions", List.of());
        return mapping;
    }

    protected Map<String, Object> rule(String source, String target, boolean required,
                                       List<Map<String, Object>> transforms) {
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("source", source);
        rule.put("target", target);
        rule.put("transforms", transforms);
        rule.put("required", required);
        rule.put("pii", false);
        rule.put("onError", "FAIL");
        return rule;
    }

    protected Map<String, Object> rule(String source, String target) {
        return rule(source, target, true, List.of());
    }

    protected Map<String, Object> fn(String name, Map<String, Object> args) {
        Map<String, Object> transform = new LinkedHashMap<>();
        transform.put("fn", name);
        transform.put("args", args);
        return transform;
    }

    protected String createSyncJob(String tenantId, String instanceId, String objectCode,
                                   String direction, String conflictPolicy) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("objectCode", objectCode);
        body.put("direction", direction);
        body.put("schedule", Map.of("type", "MANUAL"));
        body.put("window", Map.of("lookbackMinutes", 30, "pageSize", 100));
        body.put("conflictPolicy", conflictPolicy);
        body.put("deletePolicy", "SOFT_DELETE");
        body.put("loopPrevention", Map.of("enabled", true, "windowMinutes", 10));
        ResponseEntity<String> response = callKey(HttpMethod.POST,
                "/api/admin/connectors/instances/" + instanceId + "/sync-jobs", body, tenantId,
                "job-" + UUID.randomUUID());
        return data(response, 201).path("jobId").asText();
    }

    protected JsonNode runJob(String tenantId, String jobId) {
        ResponseEntity<String> response = callKey(HttpMethod.POST,
                "/api/admin/connectors/sync-jobs/" + jobId + "/runs",
                Map.of("mode", "DELTA"), tenantId, "run-" + UUID.randomUUID());
        return data(response, 202);
    }

    protected long count(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }

    /** 本地 HTTP 桩：记录请求并按可变状态返回 JSON，用于验证认证、分页、Webhook 签名。 */
    public static final class StubServer implements AutoCloseable {

        private final HttpServer server;
        private final List<Captured> captured = Collections.synchronizedList(
                new ArrayList<>());
        private volatile int status;
        private volatile String body;
        private volatile int postStatus = -1;
        private volatile String postBody = "";

        private StubServer(HttpServer server, int status, String body) {
            this.server = server;
            this.status = status;
            this.body = body;
        }

        public static StubServer start(int status, String body) {
            try {
                HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
                StubServer stub = new StubServer(server, status, body);
                server.createContext("/", exchange -> {
                    String requestBody = new String(exchange.getRequestBody().readAllBytes(),
                            StandardCharsets.UTF_8);
                    stub.captured.add(new Captured(exchange.getRequestMethod(),
                            exchange.getRequestURI().toString(),
                            exchange.getRequestHeaders(), requestBody));
                    int responseStatus = "POST".equalsIgnoreCase(exchange.getRequestMethod())
                            && stub.postStatus > 0 ? stub.postStatus : stub.status;
                    String responseBody = "POST".equalsIgnoreCase(exchange.getRequestMethod())
                            && stub.postStatus > 0 ? stub.postBody : stub.body;
                    byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    exchange.sendResponseHeaders(responseStatus, bytes.length);
                    exchange.getResponseBody().write(bytes);
                    exchange.close();
                });
                server.start();
                return stub;
            } catch (IOException ex) {
                throw new IllegalStateException("启动桩服务失败", ex);
            }
        }

        public String endpoint() {
            return "http://localhost:" + server.getAddress().getPort();
        }

        public void respond(int status, String body) {
            this.status = status;
            this.body = body;
        }

        /** 仅覆盖 POST（Webhook 投递），GET（同步拉取）仍使用默认响应。 */
        public void respondPost(int status, String body) {
            this.postStatus = status;
            this.postBody = body;
        }

        public List<Captured> captured() {
            return captured;
        }

        public Captured last() {
            return captured.isEmpty() ? null : captured.get(captured.size() - 1);
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }

    public record Captured(String method, String path, Headers headers,
                           String body) {
    }
}
