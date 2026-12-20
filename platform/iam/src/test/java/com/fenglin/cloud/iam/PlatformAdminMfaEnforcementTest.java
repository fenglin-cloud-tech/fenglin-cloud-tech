package com.fenglin.cloud.iam;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.iam.mfa.TotpService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 平台三员强制 MFA：即使 required-for-admin=false，三员角色也必须在管理端完成绑定与二次认证。
 * 覆盖绑定 → 激活 → 挑战 → 动态码换正式令牌的完整闭环。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iam_platform_mfa;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.mfa.enabled=true",
        "fl.mfa.required-for-admin=false",
        "fl.mfa.required-for-platform-roles=true",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class PlatformAdminMfaEnforcementTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PASSWORD = "Init@Passw0rd-2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TotpService totpService;

    @MockBean
    private AuditClient auditClient;

    @BeforeEach
    void seed() {
        jdbc.update("DELETE FROM mfa_credential WHERE user_id = 'u_p4_mfa_sec'");
        jdbc.update("DELETE FROM tenant_membership WHERE user_id = 'u_p4_mfa_sec'");
        jdbc.update("DELETE FROM app_user WHERE id = 'u_p4_mfa_sec'");
        jdbc.update("""
                INSERT INTO app_user (id, username, password_hash, display_name, status,
                                      password_changed_at)
                VALUES ('u_p4_mfa_sec', 'p4mfaadmin', ?, '安全管理员', 'ACTIVE',
                        CURRENT_TIMESTAMP)
                """, passwordEncoder.encode(PASSWORD));
        jdbc.update("""
                INSERT INTO tenant_membership (user_id, tenant_id, tenant_name, roles)
                VALUES ('u_p4_mfa_sec', 'tnt_platform', '丰麟云枢平台', 'SECURITY_ADMIN')
                """);
    }

    @Test
    void platformAdminMustEnrollAndCompleteMfa() throws Exception {
        JsonNode first = login();
        org.junit.jupiter.api.Assertions.assertTrue(first.path("mfaEnrollmentRequired").asBoolean());
        org.junit.jupiter.api.Assertions.assertTrue(first.path("mfaRequired").asBoolean());
        org.junit.jupiter.api.Assertions.assertTrue(first.path("token").isNull());
        String enrollToken = first.path("mfaToken").asText();

        JsonNode enroll = MAPPER.readTree(mockMvc.perform(post("/api/auth/mfa/enroll")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mfaToken\":\"" + enrollToken + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data");
        String secret = enroll.path("secret").asText();

        mockMvc.perform(post("/api/auth/mfa/activate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mfaToken\":\"" + enrollToken + "\",\"code\":\""
                                + currentCode(secret) + "\"}"))
                .andExpect(status().isOk());

        JsonNode challenge = login();
        org.junit.jupiter.api.Assertions.assertTrue(challenge.path("mfaRequired").asBoolean());
        org.junit.jupiter.api.Assertions.assertTrue(challenge.path("token").isNull());

        mockMvc.perform(post("/api/auth/mfa/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mfaToken\":\"" + challenge.path("mfaToken").asText()
                                + "\",\"code\":\"000000\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/mfa/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mfaToken\":\"" + challenge.path("mfaToken").asText()
                                + "\",\"code\":\"" + currentCode(secret) + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.mfaRequired").value(false));
    }

    private JsonNode login() throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"p4mfaadmin\",\"password\":\"" + PASSWORD
                                + "\",\"clientId\":\"fl-admin\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body).path("data");
    }

    private String currentCode(String secret) {
        return totpService.code(secret, Instant.now().getEpochSecond());
    }
}
