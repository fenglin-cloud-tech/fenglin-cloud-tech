package com.fenglin.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.auth.service.TotpService;
import com.fenglin.common.audit.AuditEvent;
import com.fenglin.common.audit.AuditSink;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.security.PasswordPolicy;
import com.fenglin.common.test.EmbeddedPostgresSupport;
import com.nimbusds.jwt.SignedJWT;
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
 * OPEN-06 P2-1：内嵌真实 PostgreSQL 15 + 完整 Flyway + 随机端口真实 HTTP。
 * 覆盖平台运维强制绑定 -> TOTP 确认 -> 登录二步 -> amr/mfa_at -> 恢复码单次使用 -> 管理员重置。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MfaIntegrationTest {

    private static final String TENANT_CODE = "fenglin";
    private static final String USERNAME = "admin";
    private static final String PASSWORD = "Fenglin@2026Dev";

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
        volatile boolean failHigh;

        @Override
        public void publish(AuditEvent event) {
            if (failHigh && "HIGH".equalsIgnoreCase(event.riskLevel())) {
                throw new BizException(CommonErrorCode.AUDIT_UNAVAILABLE, "模拟审计服务不可用");
            }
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
    private TotpService totpService;

    @Autowired
    private RecordingAuditSink auditSink;

    @BeforeEach
    void resetData() throws Exception {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        auditSink.events.clear();
        auditSink.failHigh = false;
        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    TRUNCATE fenglin_hub.hub_auth_mfa_challenge, fenglin_hub.hub_auth_mfa_recovery_code,
                             fenglin_hub.hub_auth_revocation, fenglin_hub.hub_auth_token,
                             fenglin_hub.hub_login_session, fenglin_hub.hub_user_role,
                             fenglin_hub.hub_role_permission, fenglin_hub.hub_user,
                             fenglin_hub.hub_account, fenglin_hub.hub_role,
                             fenglin_hub.hub_permission, fenglin_hub.hub_platform_operator,
                             fenglin_hub.hub_tenant
                    """);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_tenant (id, code, name, status, hash_salt_enc, deleted)
                    VALUES (1001, 'fenglin', '丰麟云创', 'ACTIVE', 'v1:test-salt', 0)
                    """);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_user (id, tenant_id, employee_no, username, real_name, status, deleted)
                    VALUES (2001, 1001, 'FL0001', 'admin', '系统管理员', 'ACTIVE', 0),
                           (2003, 1001, 'FL0003', 'operator-target', '待重置用户', 'ACTIVE', 0)
                    """);
            String hash = PasswordPolicy.encode(PASSWORD);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_account (id, tenant_id, user_id, password_hash, deleted)
                    VALUES (3001, 1001, 2001, '%s', 0), (3003, 1001, 2003, '%s', 0)
                    """.formatted(hash, hash));
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_platform_operator
                        (id, user_id, home_tenant_id, status, effective_at, expire_at, granted_by, deleted, version)
                    VALUES (9101, 2001, 1001, 'ACTIVE', now(), now() + interval '179 days', 1, 0, 0)
                    """);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_role (id, tenant_id, code, name, role_type, data_scope, status, deleted)
                    VALUES (4001, 1001, 'TENANT_ADMIN', '租户管理员', 'SYS', 'ALL', 'ENABLED', 0)
                    """);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_user_role (id, tenant_id, user_id, role_id, deleted)
                    VALUES (7001, 1001, 2001, 4001, 0)
                    """);
        }
    }

    @Test
    void platformOperatorMustEnrollThenLoginWithTotpAndAmrClaims() throws Exception {
        // 1. 平台运维未绑定：口令正确也返回 401 + 绑定令牌
        HttpResult first = login(USERNAME);
        assertThat(first.status()).isEqualTo(401);
        assertThat(first.body().get("code").asText()).isEqualTo("0001005");
        JsonNode enrollment = first.body().get("data");
        assertThat(enrollment.get("enrollment_required").asBoolean()).isTrue();
        String enrollToken = enrollment.get("mfa_token").asText();
        assertThat(enrollToken).isNotBlank();

        // 2. 生成密钥
        HttpResult enrolled = postWithHeaders("/api/hub/v1/sso/mfa/totp:enroll", Map.of(),
                Map.of(HttpHeaders.AUTHORIZATION, "Bearer " + enrollToken));
        assertThat(enrolled.status()).isEqualTo(200);
        String secret = enrolled.body().get("data").get("secret").asText();
        assertThat(enrolled.body().get("data").get("otpauth_uri").asText()).startsWith("otpauth://totp/");

        // 3. 确认绑定并拿到 10 个恢复码
        String code = totpService.codeAt(secret, totpService.currentStep());
        HttpResult confirmed = postWithHeaders("/api/hub/v1/sso/mfa/totp:confirm", Map.of("code", code),
                Map.of(HttpHeaders.AUTHORIZATION, "Bearer " + enrollToken));
        assertThat(confirmed.status()).isEqualTo(200);
        JsonNode recoveryCodes = confirmed.body().get("data").get("recovery_codes");
        assertThat(recoveryCodes).hasSize(10);
        assertThat(recoveryCodes.get(0).asText()).matches("[A-Z2-9]{4}-[A-Z2-9]{4}");

        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            ResultSet user = statement.executeQuery(
                    "SELECT mfa_enabled FROM fenglin_hub.hub_user WHERE tenant_id = 1001 AND id = 2001");
            user.next();
            assertThat(user.getInt(1)).isEqualTo(1);
            ResultSet account = statement.executeQuery("""
                    SELECT mfa_secret_enc, mfa_confirmed_at, mfa_recovery_generated_at
                      FROM fenglin_hub.hub_account WHERE tenant_id = 1001 AND user_id = 2001
                    """);
            account.next();
            assertThat(account.getString(1)).isNotBlank().doesNotContain(secret);
            assertThat(account.getTimestamp(2)).isNotNull();
            assertThat(account.getTimestamp(3)).isNotNull();
            ResultSet codes = statement.executeQuery("""
                    SELECT count(*) FROM fenglin_hub.hub_auth_mfa_recovery_code
                     WHERE tenant_id = 1001 AND user_id = 2001 AND deleted = 0 AND used_at IS NULL
                    """);
            codes.next();
            assertThat(codes.getInt(1)).isEqualTo(10);
        }
        assertThat(auditSink.events).anyMatch(e -> "MFA_ENABLED".equals(e.action()) && "HIGH".equals(e.riskLevel()));

        // 4. 再次登录进入二步挑战，而不是直接发令牌
        HttpResult second = login(USERNAME);
        assertThat(second.status()).isEqualTo(401);
        assertThat(second.body().get("code").asText()).isEqualTo("0001003");
        String mfaToken = second.body().get("data").get("mfa_token").asText();
        assertThat(mfaToken).isNotBlank();

        // 5. TOTP 完成登录，access/refresh/id 均带 amr 与 mfa_at
        String loginCode = totpService.codeAt(secret, totpService.currentStep());
        HttpResult verified = post("/api/hub/v1/sso/mfa:verify",
                Map.of("mfa_token", mfaToken, "code", loginCode, "method", "TOTP"));
        assertThat(verified.status()).isEqualTo(200);
        JsonNode tokens = verified.body().get("data");
        var accessClaims = SignedJWT.parse(tokens.get("access_token").asText()).getJWTClaimsSet();
        assertThat(accessClaims.getStringListClaim("amr")).containsExactly("pwd", "totp");
        assertThat(accessClaims.getLongClaim("mfa_at")).isPositive();
        var refreshClaims = SignedJWT.parse(tokens.get("refresh_token").asText()).getJWTClaimsSet();
        assertThat(refreshClaims.getStringListClaim("amr")).containsExactly("pwd", "totp");
        var idClaims = SignedJWT.parse(tokens.get("id_token").asText()).getJWTClaimsSet();
        assertThat(idClaims.getStringClaim("acr")).isEqualTo("mfa");
        assertThat(idClaims.getStringListClaim("amr")).containsExactly("pwd", "totp");

        // 6. 同一挑战只能用一次
        HttpResult replay = post("/api/hub/v1/sso/mfa:verify",
                Map.of("mfa_token", mfaToken, "code", loginCode, "method", "TOTP"));
        assertThat(replay.status()).isEqualTo(401);
        assertThat(replay.body().get("code").asText()).isEqualTo("0001003");
        assertThat(auditSink.events).anyMatch(e -> "MFA_VERIFIED".equals(e.action()));
    }

    @Test
    void highRiskAuditFailureRollsBackMfaEnablement() throws Exception {
        String enrollToken = login(USERNAME).body().get("data").get("mfa_token").asText();
        HttpResult enrolled = postWithHeaders("/api/hub/v1/sso/mfa/totp:enroll", Map.of(),
                Map.of(HttpHeaders.AUTHORIZATION, "Bearer " + enrollToken));
        String secret = enrolled.body().get("data").get("secret").asText();

        auditSink.failHigh = true;
        HttpResult confirmed = postWithHeaders("/api/hub/v1/sso/mfa/totp:confirm",
                Map.of("code", totpService.codeAt(secret, totpService.currentStep())),
                Map.of(HttpHeaders.AUTHORIZATION, "Bearer " + enrollToken));
        assertThat(confirmed.status()).isIn(500, 503);

        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            ResultSet user = statement.executeQuery(
                    "SELECT mfa_enabled FROM fenglin_hub.hub_user WHERE tenant_id = 1001 AND id = 2001");
            user.next();
            assertThat(user.getInt(1)).isZero();
            ResultSet account = statement.executeQuery(
                    "SELECT mfa_confirmed_at FROM fenglin_hub.hub_account WHERE tenant_id = 1001 AND user_id = 2001");
            account.next();
            assertThat(account.getTimestamp(1)).isNull();
        }
    }

    @Test
    void fiveWrongCodesLockLoginForFifteenMinutes() throws Exception {
        enrollAndConfirm(USERNAME);
        String mfaToken = login(USERNAME).body().get("data").get("mfa_token").asText();
        for (int i = 0; i < 4; i++) {
            HttpResult wrong = post("/api/hub/v1/sso/mfa:verify",
                    Map.of("mfa_token", mfaToken, "code", "000000", "method", "TOTP"));
            assertThat(wrong.status()).isEqualTo(401);
        }
        HttpResult locked = post("/api/hub/v1/sso/mfa:verify",
                Map.of("mfa_token", mfaToken, "code", "000000", "method", "TOTP"));
        assertThat(locked.status()).isEqualTo(423);
        assertThat(locked.body().get("code").asText()).isEqualTo("0001007");

        // 账号级锁定：重新登录也直接拒绝
        HttpResult relogin = login(USERNAME);
        assertThat(relogin.status()).isEqualTo(423);

        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            ResultSet account = statement.executeQuery("""
                    SELECT mfa_fail_count, mfa_locked_until FROM fenglin_hub.hub_account
                     WHERE tenant_id = 1001 AND user_id = 2001
                    """);
            account.next();
            assertThat(account.getInt(1)).isGreaterThanOrEqualTo(5);
            assertThat(account.getTimestamp(2)).isNotNull();
        }
    }

    @Test
    void recoveryCodeIsSingleUseAndAdminCanResetMfa() throws Exception {
        String secret = enrollAndConfirm(USERNAME);

        // 恢复码登录：使用第一次下发列表中的第一个
        String recoveryCode = recoveryCodes.get(0);
        HttpResult second = login(USERNAME);
        String mfaToken = second.body().get("data").get("mfa_token").asText();
        HttpResult verified = post("/api/hub/v1/sso/mfa:verify",
                Map.of("mfa_token", mfaToken, "code", recoveryCode, "method", "RECOVERY_CODE"));
        assertThat(verified.status()).withFailMessage("响应: %s", verified.body()).isEqualTo(200);
        var claims = SignedJWT.parse(verified.body().get("data").get("access_token").asText()).getJWTClaimsSet();
        assertThat(claims.getStringListClaim("amr")).containsExactly("pwd", "recovery");
        assertThat(auditSink.events).anyMatch(e ->
                "MFA_RECOVERY_USED".equals(e.action()) && "HIGH".equals(e.riskLevel()));

        // 同一个恢复码不能再次使用
        String mfaToken2 = login(USERNAME).body().get("data").get("mfa_token").asText();
        HttpResult reuse = post("/api/hub/v1/sso/mfa:verify",
                Map.of("mfa_token", mfaToken2, "code", recoveryCode, "method", "RECOVERY_CODE"));
        assertThat(reuse.status()).isEqualTo(401);
        assertThat(reuse.body().get("code").asText()).isEqualTo("0001006");

        // 管理员重置（IAM 通过内部接口调用）：清密钥、作废恢复码、吊销会话
        HttpResult reset = postWithHeaders("/internal/v1/auth/users/2001/mfa:reset", Map.of(),
                Map.of("X-Tenant-Id", "1001", "X-Operator-Id", "2003"));
        assertThat(reset.status()).isEqualTo(200);
        assertThat(reset.body().get("data").get("reset").asBoolean()).isTrue();

        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            ResultSet user = statement.executeQuery(
                    "SELECT mfa_enabled, token_version FROM fenglin_hub.hub_user WHERE tenant_id = 1001 AND id = 2001");
            user.next();
            assertThat(user.getInt(1)).isZero();
            assertThat(user.getLong(2)).isPositive();
            ResultSet account = statement.executeQuery(
                    "SELECT mfa_secret_enc, mfa_confirmed_at FROM fenglin_hub.hub_account WHERE tenant_id = 1001 AND user_id = 2001");
            account.next();
            assertThat(account.getString(1)).isNull();
            assertThat(account.getTimestamp(2)).isNull();
            ResultSet codes = statement.executeQuery("""
                    SELECT count(*) FROM fenglin_hub.hub_auth_mfa_recovery_code
                     WHERE tenant_id = 1001 AND user_id = 2001 AND deleted = 0
                    """);
            codes.next();
            assertThat(codes.getInt(1)).isZero();
        }
        assertThat(auditSink.events).anyMatch(e ->
                "MFA_ADMIN_RESET".equals(e.action()) && "HIGH".equals(e.riskLevel()));

        // 平台运维仍在强制名单内：重置后不会被放行，必须重新绑定
        HttpResult afterReset = login(USERNAME);
        assertThat(afterReset.status()).isEqualTo(401);
        assertThat(afterReset.body().get("code").asText()).isEqualTo("0001005");
    }

    private List<String> recoveryCodes;

    private String enrollAndConfirm(String username) throws Exception {
        String enrollToken = login(username).body().get("data").get("mfa_token").asText();
        HttpResult enrolled = postWithHeaders("/api/hub/v1/sso/mfa/totp:enroll", Map.of(),
                Map.of(HttpHeaders.AUTHORIZATION, "Bearer " + enrollToken));
        String secret = enrolled.body().get("data").get("secret").asText();
        HttpResult confirmed = postWithHeaders("/api/hub/v1/sso/mfa/totp:confirm",
                Map.of("code", totpService.codeAt(secret, totpService.currentStep())),
                Map.of(HttpHeaders.AUTHORIZATION, "Bearer " + enrollToken));
        assertThat(confirmed.status()).isEqualTo(200);
        recoveryCodes = objectMapper.convertValue(
                confirmed.body().get("data").get("recovery_codes"), List.class);
        return secret;
    }

    private HttpResult login(String username) {
        Map<String, Object> body = new HashMap<>();
        body.put("tenant_code", TENANT_CODE);
        body.put("username", username);
        body.put("password", PASSWORD);
        body.put("client_type", "ADMIN");
        return post("/api/hub/v1/sso/login", body);
    }

    private HttpResult post(String path, Object body) {
        return exchange(HttpMethod.POST, path, body, Map.of());
    }

    private HttpResult postWithHeaders(String path, Object body, Map<String, String> headers) {
        return exchange(HttpMethod.POST, path, body, headers);
    }

    private HttpResult exchange(HttpMethod method, String path, Object body, Map<String, String> headers) {
        HttpHeaders httpHeaders = new HttpHeaders();
        httpHeaders.setContentType(MediaType.APPLICATION_JSON);
        headers.forEach(httpHeaders::set);
        ResponseEntity<String> response = restTemplate.exchange(url(path), method,
                new HttpEntity<>(body, httpHeaders), String.class);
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

    private Connection ownerConnection() throws Exception {
        return DriverManager.getConnection(JDBC_URL, "postgres", "");
    }

    private record HttpResult(int status, JsonNode body) {
    }
}
