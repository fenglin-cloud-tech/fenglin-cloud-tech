package com.fenglin.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.common.audit.AuditEvent;
import com.fenglin.common.audit.AuditSink;
import com.fenglin.common.test.EmbeddedPostgresSupport;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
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
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * OPEN-06 二期 2.1：内嵌真实 PostgreSQL + 完整 Flyway + 真实 HTTP。
 * 覆盖写工单申请 → 双人审批 → 内部写授权 → 原子单次消费 → 未启用动作/未开写开关被拒。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PlatformWriteIntegrationTest {

    private static final long TENANT = 1001L;
    private static final long TARGET_TENANT = 1002L;
    private static final long OPERATOR_A = 2001L;
    private static final long OPERATOR_B = 2002L;
    private static final long SECURITY = 2004L;
    private static final long TARGET_USER = 2006L;

    private static final String PERM_REQUEST = "platform:tenant:write:request";
    private static final String PERM_APPROVE = "platform:tenant:write:approve";
    private static final String PERM_SECURITY = "platform:tenant:write:approve:security";

    private static final EmbeddedPostgresSupport POSTGRES;
    private static final String JDBC_URL;

    static {
        POSTGRES = EmbeddedPostgresSupport.start();
        JDBC_URL = POSTGRES.jdbcUrl();
        Flyway.configure()
                .dataSource(POSTGRES.dataSource())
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
        registry.add("fenglin.auth.issuer", () -> "https://hub.test");
    }

    @TestConfiguration
    static class AuditCaptureConfig {
        @Bean
        @Primary
        RecordingAuditSink recordingAuditSink() {
            return new RecordingAuditSink();
        }
    }

    static class RecordingAuditSink implements AuditSink {
        final List<AuditEvent> events = new CopyOnWriteArrayList<>();

        @Override
        public void publish(AuditEvent event) {
            events.add(event);
        }
    }

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RecordingAuditSink auditSink;

    @BeforeEach
    void resetData() throws Exception {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        auditSink.events.clear();
        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    TRUNCATE fenglin_hub.hub_platform_write_execution,
                             fenglin_hub.hub_platform_write_grant_approval,
                             fenglin_hub.hub_platform_write_grant,
                             fenglin_hub.hub_user_role, fenglin_hub.hub_role_permission,
                             fenglin_hub.hub_user, fenglin_hub.hub_role,
                             fenglin_hub.hub_permission, fenglin_hub.hub_platform_operator,
                             fenglin_hub.hub_tenant
                    """);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_tenant (id, code, name, status, hash_salt_enc, deleted)
                    VALUES (1001, 'fenglin', '丰麟云创', 'ACTIVE', 'v1:test-salt', 0),
                           (1002, 'acme', 'Acme 租户', 'ACTIVE', 'v1:test-salt-b', 0)
                    """);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_user (id, tenant_id, employee_no, username, real_name, status, deleted)
                    VALUES (2001, 1001, 'FL0001', 'admin', '平台运维 A', 'ACTIVE', 0),
                           (2002, 1001, 'FL0002', 'operator-b', '平台运维 B', 'ACTIVE', 0),
                           (2004, 1001, 'FL0004', 'security', '安全审批人', 'ACTIVE', 0),
                           (2006, 1002, 'AC0001', 'acme-target', '目标用户', 'ACTIVE', 0)
                    """);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_platform_operator
                        (id, user_id, home_tenant_id, status, write_enabled, effective_at, expire_at,
                         granted_by, deleted, version)
                    VALUES (9101, 2001, 1001, 'ACTIVE', 1, now(), now() + interval '179 days', 1, 0, 0),
                           (9102, 2002, 1001, 'ACTIVE', 1, now(), now() + interval '179 days', 1, 0, 0)
                    """);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_role (id, tenant_id, code, name, role_type, data_scope, status, deleted)
                    VALUES (4001, 1001, 'TENANT_ADMIN', '租户管理员', 'SYS', 'ALL', 'ENABLED', 0),
                           (4002, 1001, 'SECURITY_APPROVER', '安全审批人', 'SYS', 'ALL', 'ENABLED', 0)
                    """);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_permission (id, code, name, type, domain, deleted)
                    VALUES (5201, 'platform:tenant:write:request', '跨租户写工单申请', 'API', 'platform', 0),
                           (5202, 'platform:tenant:write:approve', '跨租户写工单审批', 'API', 'platform', 0),
                           (5203, 'platform:tenant:write:approve:security', '跨租户写工单安全审批', 'API', 'platform', 0),
                           (5204, 'platform:tenant:write:revoke', '跨租户写工单撤销', 'API', 'platform', 0),
                           (5205, 'platform:tenant:write:read', '跨租户写工单查看', 'API', 'platform', 0),
                           (5206, 'platform:tenant:write:write', '跨租户写执行', 'API', 'platform', 0),
                           (5207, 'platform:tenant:write:rollback', '跨租户写回滚', 'API', 'platform', 0)
                    """);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_role_permission (id, tenant_id, role_id, permission_code, deleted)
                    VALUES (6102, 1001, 4002, 'platform:tenant:write:approve:security', 0)
                    """);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_user_role (id, tenant_id, user_id, role_id, deleted)
                    VALUES (7001, 1001, 2001, 4001, 0), (7004, 1001, 2004, 4002, 0)
                    """);
        }
    }

    @Test
    void dualApprovalAuthorizeConsumesGrantOnce() throws Exception {
        HttpResult created = createGrant("iam.user.disable", "TCK-1");
        assertThat(created.status()).isEqualTo(200);
        JsonNode grant = created.body().get("data");
        long grantId = grant.get("grant_id").asLong();
        assertThat(grant.get("status").asText()).isEqualTo("PENDING");
        assertThat(grant.get("risk_class").asText()).isEqualTo("HIGH");
        assertThat(grant.get("approval_policy").asText()).isEqualTo("DUAL");

        assertThat(approve(grantId, OPERATOR_A, PERM_APPROVE, "self").status()).isEqualTo(409);

        HttpResult step1 = approve(grantId, OPERATOR_B, PERM_APPROVE, "operator ok");
        assertThat(step1.status()).isEqualTo(200);
        assertThat(step1.body().get("data").get("status").asText()).isEqualTo("PENDING");
        assertThat(step1.body().get("data").get("approvals")).hasSize(1);

        assertThat(approve(grantId, OPERATOR_B, PERM_SECURITY, "cross step").status()).isEqualTo(409);

        HttpResult step2 = approve(grantId, SECURITY, PERM_SECURITY, "security ok");
        assertThat(step2.status()).isEqualTo(200);
        assertThat(step2.body().get("data").get("status").asText()).isEqualTo("APPROVED");
        assertThat(step2.body().get("data").get("approvals")).hasSize(2);

        HttpResult authorized = authorize(grantId, "iam.user.disable", OPERATOR_A,
                "PUT", "/api/hub/v1/admin/users/" + TARGET_USER, "req-1");
        assertThat(authorized.status()).isEqualTo(200);
        JsonNode data = authorized.body().get("data");
        assertThat(data.get("authorized").asBoolean()).isTrue();
        assertThat(data.get("required_permission").asText()).isEqualTo("tenant:iam:user:update");
        assertThat(data.get("execution_id").asLong()).isPositive();

        HttpResult replay = authorize(grantId, "iam.user.disable", OPERATOR_A,
                "PUT", "/api/hub/v1/admin/users/" + TARGET_USER, "req-2");
        assertThat(replay.body().get("data").get("authorized").asBoolean()).isFalse();

        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            ResultSet grantRow = statement.executeQuery("""
                    SELECT status, used_count, max_uses FROM fenglin_hub.hub_platform_write_grant
                     WHERE id = %d
                    """.formatted(grantId));
            grantRow.next();
            assertThat(grantRow.getString(1)).isEqualTo("CONSUMED");
            assertThat(grantRow.getInt(2)).isEqualTo(1);
            assertThat(grantRow.getInt(3)).isEqualTo(1);

            ResultSet execution = statement.executeQuery("""
                    SELECT target_tenant_id, operator_id, action_code, result, reversible
                      FROM fenglin_hub.hub_platform_write_execution WHERE grant_id = %d
                    """.formatted(grantId));
            execution.next();
            assertThat(execution.getLong(1)).isEqualTo(TARGET_TENANT);
            assertThat(execution.getLong(2)).isEqualTo(OPERATOR_A);
            assertThat(execution.getString(3)).isEqualTo("iam.user.disable");
            assertThat(execution.getString(4)).isEqualTo("FAILED");
            assertThat(execution.getInt(5)).isEqualTo(1);
        }
        assertThat(auditSink.events).anyMatch(e -> "PLATFORM_WRITE_GRANT_REQUESTED".equals(e.eventType()));
        assertThat(auditSink.events).anyMatch(e -> "PLATFORM_CROSS_TENANT_WRITE_AUTHORIZED".equals(e.eventType()));
        assertThat(auditSink.events.stream()
                .filter(e -> e.eventType().startsWith("PLATFORM_WRITE_") || e.eventType().startsWith("PLATFORM_CROSS_TENANT_WRITE")))
                .allMatch(e -> "HIGH".equals(e.riskLevel()));
    }

    @Test
    void disabledActionAndWriteDisabledOperatorAreRejected() throws Exception {
        HttpResult disabledAction = createGrant("iam.session.revoke", "TCK-2");
        assertThat(disabledAction.status()).isEqualTo(409);

        HttpResult created = createGrant("iam.user.disable", "TCK-3");
        long grantId = created.body().get("data").get("grant_id").asLong();
        assertThat(approve(grantId, OPERATOR_B, PERM_APPROVE, "ok").status()).isEqualTo(200);
        assertThat(approve(grantId, SECURITY, PERM_SECURITY, "ok").status()).isEqualTo(200);

        // 关闭写开关后，内部授权必须被拒绝（不消费工单）
        executeSql("UPDATE fenglin_hub.hub_platform_operator SET write_enabled = 0 WHERE user_id = " + OPERATOR_A);
        HttpResult denied = authorize(grantId, "iam.user.disable", OPERATOR_A,
                "PUT", "/api/hub/v1/admin/users/" + TARGET_USER, "req-3");
        assertThat(denied.status()).isEqualTo(200);
        assertThat(denied.body().get("data").get("authorized").asBoolean()).isFalse();

        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            ResultSet grantRow = statement.executeQuery("""
                    SELECT status, used_count FROM fenglin_hub.hub_platform_write_grant WHERE id = %d
                    """.formatted(grantId));
            grantRow.next();
            assertThat(grantRow.getString(1)).isEqualTo("APPROVED");
            assertThat(grantRow.getInt(2)).isZero();
        }
        assertThat(auditSink.events).anyMatch(e -> "PLATFORM_CROSS_TENANT_WRITE_DENIED".equals(e.eventType()));
    }

    private HttpResult createGrant(String actionCode, String ticketNo) {
        Map<String, Object> body = new HashMap<>();
        body.put("target_tenant_id", TARGET_TENANT);
        body.put("action_code", actionCode);
        body.put("ticket_no", ticketNo);
        body.put("reason", "集成测试");
        return exchange(HttpMethod.POST, "/api/hub/v1/admin/platform-write-grants", body,
                headers(OPERATOR_A, PERM_REQUEST));
    }

    private HttpResult approve(long grantId, long operatorId, String permission, String comment) {
        return exchange(HttpMethod.POST,
                "/api/hub/v1/admin/platform-write-grants/" + grantId + ":approve",
                Map.of("comment", comment), headers(operatorId, permission));
    }

    private HttpResult authorize(long grantId, String actionCode, long operatorId,
                                 String method, String path, String requestId) {
        Map<String, Object> body = new HashMap<>();
        body.put("grant_id", grantId);
        body.put("action_code", actionCode);
        body.put("operator_id", operatorId);
        body.put("target_tenant_id", TARGET_TENANT);
        body.put("method", method);
        body.put("path", path);
        body.put("request_id", requestId);
        body.put("jti", "jti-" + requestId);
        body.put("switch_id", "switch-" + requestId);
        body.put("pov", "pov-" + requestId);
        return exchange(HttpMethod.POST, "/internal/v1/auth/platform-write/authorize", body, Map.of());
    }

    private HttpHeaders headers(long userId, String permission) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Tenant-Id", String.valueOf(TENANT));
        headers.set("X-User-Id", String.valueOf(userId));
        headers.set("X-Permissions", permission);
        return headers;
    }

    private HttpResult exchange(HttpMethod method, String path, Object body, Map<String, String> headerMap) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headerMap.forEach(headers::set);
        return exchange(method, path, body, headers);
    }

    private HttpResult exchange(HttpMethod method, String path, Object body, HttpHeaders headers) {
        ResponseEntity<String> response = restTemplate.exchange(url(path), method,
                new HttpEntity<>(body, headers), String.class);
        return new HttpResult(response.getStatusCode().value(), read(response));
    }

    private JsonNode read(ResponseEntity<String> response) {
        try {
            return objectMapper.readTree(response.getBody());
        } catch (Exception e) {
            throw new IllegalStateException("响应不是合法 JSON: " + response.getBody(), e);
        }
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private void executeSql(String sql) throws Exception {
        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private Connection ownerConnection() throws Exception {
        return DriverManager.getConnection(JDBC_URL, "postgres", "");
    }

    private record HttpResult(int status, JsonNode body) {
    }
}
