package com.fenglin.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.common.audit.AuditEvent;
import com.fenglin.common.audit.AuditSink;
import com.fenglin.common.security.PasswordPolicy;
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
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * OPEN-06 二期 P2-2：内嵌真实 PostgreSQL 15 + 完整 Flyway + 随机端口真实 HTTP。
 * 覆盖预约任命 → 双人审批 → 生效前禁止切换 → 生效后可切换 → 罢免吊销 →
 * 最后一名运维保护 → 平台运维 MFA 重置审批 → 拒绝链路。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PlatformAppointmentIntegrationTest {

    private static final long TENANT = 1001L;
    private static final long TARGET_TENANT = 1002L;
    private static final long OPERATOR_A = 2001L;
    private static final long OPERATOR_B = 2002L;
    private static final long OPERATOR_C = 2003L;
    private static final long SECURITY = 2004L;
    private static final long APPOINTEE = 2005L;
    private static final String PASSWORD = "Fenglin@2026Dev";

    private static final String PERM_APPOINT = "platform:operator:appoint:request";
    private static final String PERM_APPROVE = "platform:operator:appoint:approve";
    private static final String PERM_SECURITY = "platform:operator:appoint:approve:security";
    private static final String PERM_REVOKE = "platform:operator:revoke";
    private static final String PERM_READ = "platform:operator:read";
    private static final String PERM_MFA_RESET = "platform:operator:mfa:reset";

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
        String hash = PasswordPolicy.encode(PASSWORD);
        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    TRUNCATE fenglin_hub.hub_platform_appointment_approval,
                             fenglin_hub.hub_platform_appointment,
                             fenglin_hub.hub_auth_mfa_challenge, fenglin_hub.hub_auth_mfa_recovery_code,
                             fenglin_hub.hub_auth_revocation, fenglin_hub.hub_auth_token,
                             fenglin_hub.hub_login_session, fenglin_hub.hub_user_role,
                             fenglin_hub.hub_role_permission, fenglin_hub.hub_user,
                             fenglin_hub.hub_account, fenglin_hub.hub_role,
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
                           (2003, 1001, 'FL0003', 'operator-c', '平台运维 C', 'ACTIVE', 0),
                           (2004, 1001, 'FL0004', 'security', '安全审批人', 'ACTIVE', 0),
                           (2005, 1001, 'FL0005', 'appointee', '待任命用户', 'ACTIVE', 0)
                    """);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_account (id, tenant_id, user_id, password_hash, deleted)
                    VALUES (3001, 1001, 2001, '%s', 0), (3002, 1001, 2002, '%s', 0),
                           (3003, 1001, 2003, '%s', 0), (3004, 1001, 2004, '%s', 0),
                           (3005, 1001, 2005, '%s', 0)
                    """.formatted(hash, hash, hash, hash, hash));
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_platform_operator
                        (id, user_id, home_tenant_id, status, effective_at, expire_at, granted_by, deleted, version)
                    VALUES (9101, 2001, 1001, 'ACTIVE', now(), now() + interval '179 days', 1, 0, 0),
                           (9102, 2002, 1001, 'ACTIVE', now(), now() + interval '179 days', 1, 0, 0),
                           (9103, 2003, 1001, 'ACTIVE', now(), now() + interval '179 days', 1, 0, 0)
                    """);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_role (id, tenant_id, code, name, role_type, data_scope, status, deleted)
                    VALUES (4001, 1001, 'TENANT_ADMIN', '租户管理员', 'SYS', 'ALL', 'ENABLED', 0),
                           (4002, 1001, 'SECURITY_APPROVER', '安全审批人', 'SYS', 'ALL', 'ENABLED', 0)
                    """);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_permission (id, code, name, type, domain, deleted)
                    VALUES (5103, 'platform:operator:appoint:approve:security', '平台运维任命安全审批', 'API', 'platform', 0)
                    """);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_role_permission (id, tenant_id, role_id, permission_code, deleted)
                    VALUES (6101, 1001, 4002, 'platform:operator:appoint:approve:security', 0)
                    """);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_user_role (id, tenant_id, user_id, role_id, deleted)
                    VALUES (7001, 1001, 2001, 4001, 0), (7004, 1001, 2004, 4002, 0)
                    """);
        }
    }

    @Test
    void appointmentApprovalEffectiveWindowAndRevoke() throws Exception {
        String effectiveAt = Instant.now().plus(1, ChronoUnit.DAYS).toString();
        String expireAt = Instant.now().plus(179, ChronoUnit.DAYS).toString();

        HttpResult created = createAppointment(OPERATOR_A, APPOINTEE, "APPOINT", effectiveAt, expireAt);
        assertThat(created.status()).isEqualTo(200);
        JsonNode appointment = created.body().get("data");
        long appointmentId = appointment.get("appointment_id").asLong();
        assertThat(appointment.get("status").asText()).isEqualTo("PENDING");
        assertThat(appointment.get("action").asText()).isEqualTo("APPOINT");

        // 申请人不能自批
        HttpResult selfApprove = approve(appointmentId, OPERATOR_A, PERM_APPROVE, "self");
        assertThat(selfApprove.status()).isEqualTo(409);

        // 第一步：现有平台运维
        HttpResult step1 = approve(appointmentId, OPERATOR_B, PERM_APPROVE, "operator ok");
        assertThat(step1.status()).isEqualTo(200);
        assertThat(step1.body().get("data").get("status").asText()).isEqualTo("PENDING");
        assertThat(step1.body().get("data").get("approvals")).hasSize(1);

        // 同一审批人不能跨步
        HttpResult sameApprover = approve(appointmentId, OPERATOR_B, PERM_SECURITY, "second");
        assertThat(sameApprover.status()).isEqualTo(409);

        // 第二步：安全审批人
        HttpResult step2 = approve(appointmentId, SECURITY, PERM_SECURITY, "security ok");
        assertThat(step2.status()).isEqualTo(200);
        assertThat(step2.body().get("data").get("status").asText()).isEqualTo("EFFECTIVE");

        // 预约未到：名单显示 active=false，租户切换被拒
        HttpResult listed = exchange(HttpMethod.GET,
                "/api/hub/v1/admin/platform-operators/" + APPOINTEE,
                null, headers(OPERATOR_A, PERM_READ));
        assertThat(listed.status()).isEqualTo(200);
        assertThat(listed.body().get("data").get("active").asBoolean()).isFalse();
        assertThat(platformProtected(APPOINTEE)).isTrue();

        String appointeeToken = login("appointee");
        HttpResult beforeEffective = switchTenant(appointeeToken);
        assertThat(beforeEffective.status()).isEqualTo(403);

        // 到达生效时间后 lazy 生效，无需定时任务
        executeSql("UPDATE fenglin_hub.hub_platform_operator SET effective_at = now() - interval '1 minute'"
                + " WHERE user_id = " + APPOINTEE);
        HttpResult afterEffective = switchTenant(appointeeToken);
        assertThat(afterEffective.status()).isEqualTo(200);

        // 罢免：另一名运维发起 + 安全审批，立即失效并吊销会话
        HttpResult revokeCreated = exchange(HttpMethod.POST,
                "/api/hub/v1/admin/platform-operators/" + APPOINTEE + ":revoke",
                Map.of("reason", "项目结束"), headers(OPERATOR_B, PERM_REVOKE));
        assertThat(revokeCreated.status()).isEqualTo(200);
        long revokeId = revokeCreated.body().get("data").get("appointment_id").asLong();
        assertThat(approve(revokeId, OPERATOR_A, PERM_APPROVE, "ok").status()).isEqualTo(200);
        HttpResult revoked = approve(revokeId, SECURITY, PERM_SECURITY, "ok");
        assertThat(revoked.status()).isEqualTo(200);
        assertThat(revoked.body().get("data").get("status").asText()).isEqualTo("EFFECTIVE");

        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            ResultSet operator = statement.executeQuery("""
                    SELECT status, revoked_at, revoked_by, revoke_reason
                      FROM fenglin_hub.hub_platform_operator WHERE user_id = 2005 AND deleted = 0
                    """);
            operator.next();
            assertThat(operator.getString(1)).isEqualTo("DISABLED");
            assertThat(operator.getTimestamp(2)).isNotNull();
            assertThat(operator.getLong(3)).isEqualTo(SECURITY);
            assertThat(operator.getString(4)).isEqualTo("项目结束");
            ResultSet user = statement.executeQuery("""
                    SELECT platform_protected, token_version FROM fenglin_hub.hub_user
                     WHERE tenant_id = 1001 AND id = 2005
                    """);
            user.next();
            assertThat(user.getInt(1)).isZero();
            assertThat(user.getLong(2)).isPositive();
        }
        assertThat(switchTenant(appointeeToken).status()).isEqualTo(403);
        assertThat(auditSink.events).anyMatch(e -> "PLATFORM_OPERATOR_APPOINTED".equals(e.eventType()));
        assertThat(auditSink.events).anyMatch(e -> "PLATFORM_OPERATOR_REVOKED".equals(e.eventType()));
        assertThat(auditSink.events.stream()
                .filter(e -> e.eventType().startsWith("PLATFORM_OPERATOR_")))
                .allMatch(e -> "HIGH".equals(e.riskLevel()));
    }

    @Test
    void rejectionStopsAppointmentWithoutTouchingWhitelist() throws Exception {
        HttpResult created = createAppointment(OPERATOR_A, APPOINTEE, "APPOINT",
                Instant.now().plus(1, ChronoUnit.DAYS).toString(),
                Instant.now().plus(30, ChronoUnit.DAYS).toString());
        long id = created.body().get("data").get("appointment_id").asLong();

        HttpResult rejected = exchange(HttpMethod.POST,
                "/api/hub/v1/admin/platform-operators/appointments/" + id + ":reject",
                Map.of("comment", "资料不全"), headers(OPERATOR_B, PERM_APPROVE));
        assertThat(rejected.status()).isEqualTo(200);
        assertThat(rejected.body().get("data").get("status").asText()).isEqualTo("REJECTED");
        assertThat(operatorCount(APPOINTEE)).isZero();
        assertThat(platformProtected(APPOINTEE)).isFalse();

        // 已拒绝的单据不能再审批
        assertThat(approve(id, OPERATOR_C, PERM_APPROVE, "late").status()).isEqualTo(409);
    }

    @Test
    void lastOperatorCannotBeRevoked() throws Exception {
        HttpResult created = exchange(HttpMethod.POST,
                "/api/hub/v1/admin/platform-operators/" + OPERATOR_A + ":revoke",
                Map.of("reason", "离职"), headers(OPERATOR_B, PERM_REVOKE));
        long id = created.body().get("data").get("appointment_id").asLong();
        assertThat(approve(id, OPERATOR_C, PERM_APPROVE, "ok").status()).isEqualTo(200);

        // 只剩 2001 一名启用中的平台运维
        executeSql("UPDATE fenglin_hub.hub_platform_operator SET status = 'DISABLED'"
                + " WHERE user_id IN (2002, 2003)");
        HttpResult blocked = approve(id, SECURITY, PERM_SECURITY, "ok");
        assertThat(blocked.status()).isEqualTo(409);

        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            ResultSet operator = statement.executeQuery("""
                    SELECT status, revoked_at FROM fenglin_hub.hub_platform_operator WHERE user_id = 2001
                    """);
            operator.next();
            assertThat(operator.getString(1)).isEqualTo("ACTIVE");
            assertThat(operator.getTimestamp(2)).isNull();
        }
    }

    @Test
    void platformOperatorMfaResetNeedsAnotherOperatorApproval() throws Exception {
        executeSql("UPDATE fenglin_hub.hub_user SET mfa_enabled = 1 WHERE id = 2002");
        executeSql("UPDATE fenglin_hub.hub_account SET mfa_secret_enc = 'dummy-enc',"
                + " mfa_confirmed_at = now() WHERE user_id = 2002");

        HttpResult created = exchange(HttpMethod.POST,
                "/api/hub/v1/admin/platform-operators/2002/mfa:reset",
                Map.of(), headers(OPERATOR_A, PERM_MFA_RESET));
        assertThat(created.status()).isEqualTo(200);
        long id = created.body().get("data").get("appointment_id").asLong();
        assertThat(created.body().get("data").get("approval_policy").asText()).isEqualTo("SINGLE");

        // 申请人不能自批
        assertThat(approve(id, OPERATOR_A, PERM_MFA_RESET, "self").status()).isEqualTo(409);

        HttpResult approved = approve(id, OPERATOR_C, PERM_MFA_RESET, "同意重置");
        assertThat(approved.status()).isEqualTo(200);
        assertThat(approved.body().get("data").get("status").asText()).isEqualTo("EFFECTIVE");

        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            ResultSet account = statement.executeQuery("""
                    SELECT mfa_secret_enc, mfa_confirmed_at FROM fenglin_hub.hub_account WHERE user_id = 2002
                    """);
            account.next();
            assertThat(account.getString(1)).isNull();
            assertThat(account.getTimestamp(2)).isNull();
            ResultSet user = statement.executeQuery("""
                    SELECT mfa_enabled, token_version FROM fenglin_hub.hub_user WHERE id = 2002
                    """);
            user.next();
            assertThat(user.getInt(1)).isZero();
            assertThat(user.getLong(2)).isPositive();
        }
        assertThat(auditSink.events).anyMatch(e -> "PLATFORM_OPERATOR_MFA_RESET".equals(e.eventType()));
    }

    private HttpResult createAppointment(long operatorId, long subjectUserId, String action,
                                         String effectiveAt, String expireAt) {
        Map<String, Object> body = new HashMap<>();
        body.put("action", action);
        body.put("subject_user_id", subjectUserId);
        body.put("home_tenant_id", TENANT);
        body.put("reason", "业务需要");
        body.put("effective_at", effectiveAt);
        body.put("expire_at", expireAt);
        return exchange(HttpMethod.POST, "/api/hub/v1/admin/platform-operators/appointments",
                body, headers(operatorId, PERM_APPOINT));
    }

    private HttpResult approve(long appointmentId, long operatorId, String permission, String comment) {
        return exchange(HttpMethod.POST,
                "/api/hub/v1/admin/platform-operators/appointments/" + appointmentId + ":approve",
                Map.of("comment", comment), headers(operatorId, permission));
    }

    private String login(String username) {
        Map<String, Object> body = new HashMap<>();
        body.put("tenant_code", "fenglin");
        body.put("username", username);
        body.put("password", PASSWORD);
        body.put("client_type", "ADMIN");
        HttpResult result = exchange(HttpMethod.POST, "/api/hub/v1/sso/login", body, Map.of());
        assertThat(result.status()).isEqualTo(200);
        return result.body().get("data").get("access_token").asText();
    }

    private HttpResult switchTenant(String accessToken) {
        HttpHeaders httpHeaders = new HttpHeaders();
        httpHeaders.setContentType(MediaType.APPLICATION_JSON);
        httpHeaders.set(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        httpHeaders.set("X-Tenant-Id", String.valueOf(TENANT));
        httpHeaders.set("X-Client-Type", "ADMIN");
        ResponseEntity<String> response = restTemplate.exchange(
                url("/api/hub/v1/sso/tenant:switch"), HttpMethod.POST,
                new HttpEntity<>(Map.of("target_tenant_id", TARGET_TENANT, "reason", "p2-2 验证"),
                        httpHeaders), String.class);
        return new HttpResult(response.getStatusCode().value(), read(response));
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

    private boolean platformProtected(long userId) throws Exception {
        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            ResultSet row = statement.executeQuery("""
                    SELECT platform_protected FROM fenglin_hub.hub_user WHERE id = %d
                    """.formatted(userId));
            row.next();
            return row.getInt(1) == 1;
        }
    }

    private long operatorCount(long userId) throws Exception {
        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            ResultSet row = statement.executeQuery("""
                    SELECT count(*) FROM fenglin_hub.hub_platform_operator
                     WHERE user_id = %d AND deleted = 0
                    """.formatted(userId));
            row.next();
            return row.getLong(1);
        }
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
