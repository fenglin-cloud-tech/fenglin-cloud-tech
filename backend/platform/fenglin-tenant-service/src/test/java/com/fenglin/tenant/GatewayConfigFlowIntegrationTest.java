package com.fenglin.tenant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.common.audit.AuditSink;
import com.fenglin.common.test.EmbeddedPostgresSupport;
import com.fenglin.tenant.service.FinanceProvisioner;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 网关配置管理集成测试：路由草稿/发布/回滚、灰度与限流规则、内部快照与权限校验。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayConfigFlowIntegrationTest {

    private static final String READ_PERMISSION = "hub:gw:route:read";
    private static final String WRITE_PERMISSION = "hub:gw:route:write";
    private static final long USER_ID = 7001L;
    private static final String PATH = "/api/collab/v1/docs/images/b1-echo";
    private static final String URI_A = "http://localhost:19001";
    private static final String URI_B = "http://localhost:19002";
    private static final String JDBC_URL;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    static {
        EmbeddedPostgresSupport postgres = EmbeddedPostgresSupport.start();
        JDBC_URL = postgres.jdbcUrl();
        Flyway.configure()
                .dataSource(postgres.dataSource())
                .schemas("fenglin_hub")
                .defaultSchema("fenglin_hub")
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> JDBC_URL + (JDBC_URL.contains("?") ? "&" : "?") + "currentSchema=fenglin_hub");
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE fl_app");
    }

    @TestConfiguration
    static class TestDoublesConfig {

        @Bean
        @Primary
        FinanceProvisioner noopFinanceProvisioner() {
            return new FinanceProvisioner("http://localhost:1", "test") {
                @Override
                public void initialize(long tenantId, String tenantName) {
                }
            };
        }

        @Bean
        @Primary
        AuditSink noopAuditSink() {
            return event -> {
            };
        }
    }

    @LocalServerPort
    private int port;

    @org.springframework.beans.factory.annotation.Autowired
    private TestRestTemplate restTemplate;

    @BeforeEach
    void resetData() throws Exception {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            statement.execute("TRUNCATE fenglin_hub.hub_gw_gray_rule, fenglin_hub.hub_gw_route");
        }
    }

    @Test
    void draftIsInvisibleUntilPublishedAndRollbackRestoresPreviousVersion() {
        HttpResult created = createRoute(URI_A);
        assertThat(created.status()).isEqualTo(200);
        JsonNode route = created.body().get("data");
        long id = route.get("id").asLong();
        assertThat(route.get("status").asText()).isEqualTo("DRAFT");
        assertThat(route.get("dirty").asBoolean()).isTrue();
        assertThat(route.get("published_version").asInt()).isZero();

        JsonNode emptySnapshot = snapshot();
        assertThat(emptySnapshot.get("routes")).isEmpty();
        assertThat(emptySnapshot.get("gray_rules")).isEmpty();
        assertThat(emptySnapshot.get("rate_limit_rules")).isEmpty();

        HttpResult published = write(HttpMethod.POST, "/api/hub/v1/admin/gateway/routes/" + id + "/publish", null);
        assertThat(published.status()).isEqualTo(200);
        assertThat(published.body().get("data").get("status").asText()).isEqualTo("PUBLISHED");
        assertThat(published.body().get("data").get("published_version").asInt()).isEqualTo(1);
        assertThat(published.body().get("data").get("dirty").asBoolean()).isFalse();
        JsonNode firstSnapshot = snapshot();
        assertThat(firstSnapshot.get("routes")).hasSize(1);
        assertThat(firstSnapshot.get("routes").get(0).get("id").asText()).isEqualTo("b1-echo-route");
        assertThat(firstSnapshot.get("routes").get(0).get("uri").asText()).isEqualTo(URI_A);
        assertThat(firstSnapshot.get("routes").get(0).get("order").asInt()).isEqualTo(-10);
        String firstVersion = firstSnapshot.get("version").asText();
        assertThat(firstVersion).isNotBlank();

        // 草稿改到 B 但不发布，网关快照保持 A
        assertThat(updateRoute(id, URI_B).status()).isEqualTo(200);
        JsonNode unchanged = snapshot();
        assertThat(unchanged.get("version").asText()).isEqualTo(firstVersion);
        assertThat(unchanged.get("routes").get(0).get("uri").asText()).isEqualTo(URI_A);

        HttpResult republished = write(HttpMethod.POST, "/api/hub/v1/admin/gateway/routes/" + id + "/publish", null);
        assertThat(republished.status()).isEqualTo(200);
        assertThat(republished.body().get("data").get("published_version").asInt()).isEqualTo(2);
        assertThat(snapshot().get("routes").get(0).get("uri").asText()).isEqualTo(URI_B);

        HttpResult rolledBack = write(HttpMethod.POST, "/api/hub/v1/admin/gateway/routes/" + id + "/rollback", null);
        assertThat(rolledBack.status()).isEqualTo(200);
        assertThat(rolledBack.body().get("data").get("uri").asText()).isEqualTo(URI_A);
        assertThat(rolledBack.body().get("data").get("published_version").asInt()).isEqualTo(3);
        JsonNode rolled = snapshot();
        assertThat(rolled.get("routes").get(0).get("uri").asText()).isEqualTo(URI_A);
        assertThat(rolled.get("version").asText()).isEqualTo(firstVersion);

        // 已无更早版本可回滚
        assertThat(write(HttpMethod.POST, "/api/hub/v1/admin/gateway/routes/" + id + "/rollback", null).status())
                .isEqualTo(409);
    }

    @Test
    void grayAndRateLimitRulesEnterSnapshot() {
        long routeId = createRoute(URI_A).body().get("data").get("id").asLong();
        write(HttpMethod.POST, "/api/hub/v1/admin/gateway/routes/" + routeId + "/publish", null);

        Map<String, Object> gray = new HashMap<>();
        gray.put("rule_type", "GRAY");
        gray.put("route_id", "b1-echo-route");
        gray.put("match_header", "X-Gray-Tag");
        gray.put("match_value", "canary");
        gray.put("target_uri", URI_B);
        HttpResult grayCreated = post("/api/hub/v1/admin/gateway/rules", gray, writeHeaders());
        assertThat(grayCreated.status()).isEqualTo(200);

        Map<String, Object> rate = new HashMap<>();
        rate.put("rule_type", "RATE_LIMIT");
        rate.put("match_path", PATH);
        rate.put("method", "GET");
        rate.put("qps", 1);
        HttpResult rateCreated = post("/api/hub/v1/admin/gateway/rules", rate, writeHeaders());
        assertThat(rateCreated.status()).isEqualTo(200);

        JsonNode snap = snapshot();
        assertThat(snap.get("gray_rules")).hasSize(1);
        assertThat(snap.get("gray_rules").get(0).get("route_id").asText()).isEqualTo("b1-echo-route");
        assertThat(snap.get("gray_rules").get(0).get("target_uri").asText()).isEqualTo(URI_B);
        assertThat(snap.get("rate_limit_rules")).hasSize(1);
        assertThat(snap.get("rate_limit_rules").get(0).get("match_path").asText()).isEqualTo(PATH);
        assertThat(snap.get("rate_limit_rules").get(0).get("qps").asInt()).isEqualTo(1);
    }

    @Test
    void invalidInputsAreRejected() {
        Map<String, Object> badGray = new HashMap<>();
        badGray.put("rule_type", "GRAY");
        badGray.put("route_id", "b1-echo-route");
        badGray.put("match_value", "canary");
        assertThat(post("/api/hub/v1/admin/gateway/rules", badGray, writeHeaders()).status()).isEqualTo(400);

        Map<String, Object> badRate = new HashMap<>();
        badRate.put("rule_type", "RATE_LIMIT");
        badRate.put("match_path", PATH);
        badRate.put("qps", 0);
        assertThat(post("/api/hub/v1/admin/gateway/rules", badRate, writeHeaders()).status()).isEqualTo(400);

        Map<String, Object> badUri = new HashMap<>();
        badUri.put("route_id", "bad-route");
        badUri.put("uri", "not-a-uri");
        assertThat(post("/api/hub/v1/admin/gateway/routes", badUri, writeHeaders()).status()).isEqualTo(400);

        createRoute(URI_A);
        assertThat(createRoute(URI_B).status()).isEqualTo(409);
    }

    @Test
    void interfacesRequireGatewayPermissions() {
        assertThat(get("/api/hub/v1/admin/gateway/routes", Map.of()).status()).isEqualTo(403);
        assertThat(get("/api/hub/v1/admin/gateway/rules", Map.of()).status()).isEqualTo(403);
        assertThat(post("/api/hub/v1/admin/gateway/routes", createRouteBody(URI_A),
                Map.of("X-Permissions", READ_PERMISSION)).status()).isEqualTo(403);
        assertThat(get("/internal/v1/gateway/snapshot", Map.of()).status()).isEqualTo(200);
    }

    private HttpResult createRoute(String uri) {
        return post("/api/hub/v1/admin/gateway/routes", createRouteBody(uri), writeHeaders());
    }

    private Map<String, Object> createRouteBody(String uri) {
        Map<String, Object> body = new HashMap<>();
        body.put("route_id", "b1-echo-route");
        body.put("uri", uri);
        body.put("predicates", List.of(Map.of("name", "Path",
                "args", Map.of("pattern", PATH))));
        body.put("filters", List.of());
        body.put("sort_order", -10);
        body.put("enabled", true);
        return body;
    }

    private HttpResult updateRoute(long id, String uri) {
        Map<String, Object> body = createRouteBody(uri);
        body.remove("route_id");
        return exchange(HttpMethod.PUT, "/api/hub/v1/admin/gateway/routes/" + id, body, writeHeaders());
    }

    private JsonNode snapshot() {
        HttpResult result = get("/internal/v1/gateway/snapshot", Map.of());
        assertThat(result.status()).isEqualTo(200);
        return result.body().get("data");
    }

    private Map<String, String> writeHeaders() {
        return Map.of("X-Permissions", WRITE_PERMISSION);
    }

    private HttpResult post(String path, Object body, Map<String, String> headers) {
        return exchange(HttpMethod.POST, path, body, headers);
    }

    private HttpResult write(HttpMethod method, String path, Object body) {
        return exchange(method, path, body, writeHeaders());
    }

    private HttpResult get(String path, Map<String, String> headers) {
        return exchange(HttpMethod.GET, path, null, headers);
    }

    private HttpResult exchange(HttpMethod method, String path, Object body, Map<String, String> headers) {
        HttpHeaders httpHeaders = new HttpHeaders();
        httpHeaders.setContentType(MediaType.APPLICATION_JSON);
        httpHeaders.set("X-User-Id", String.valueOf(USER_ID));
        headers.forEach(httpHeaders::set);
        ResponseEntity<String> response = restTemplate.exchange("http://localhost:" + port + path, method,
                new HttpEntity<>(body, httpHeaders), String.class);
        return new HttpResult(response.getStatusCode().value(), response.getBody());
    }

    private Connection ownerConnection() throws Exception {
        return DriverManager.getConnection(JDBC_URL, "postgres", "");
    }

    private record HttpResult(int status, String raw) {

        JsonNode body() {
            try {
                return MAPPER.readTree(raw);
            } catch (Exception e) {
                throw new IllegalStateException("响应不是合法 JSON: " + raw, e);
            }
        }
    }
}
