package com.fenglin.cloud.iam;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.security.JwtClaims;
import com.fenglin.cloud.common.security.JwtService;
import com.fenglin.cloud.iam.mfa.TotpService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "fl.mfa.enabled=true",
        "fl.mfa.required-for-admin=false",
        "spring.datasource.url=jdbc:h2:mem:iam_mfa;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"
})
@AutoConfigureMockMvc
class MfaFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TotpService totpService;

    @Autowired
    private JwtService jwtService;

    @MockBean
    private AuditClient auditClient;

    @Test
    void adminCanEnrollChallengeAndUseRecoveryCode() throws Exception {
        JsonNode firstLogin = login();
        assertThat(firstLogin.path("token").asText()).isNotBlank();
        assertThat(firstLogin.path("mfaToken").asText()).isNotBlank();
        assertThat(firstLogin.path("mfaRequired").asBoolean()).isFalse();

        MvcResult enrollResult = mockMvc.perform(post("/api/auth/mfa/enroll")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mfaToken\":\"" + firstLogin.path("mfaToken").asText() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.secret").isNotEmpty())
                .andExpect(jsonPath("$.data.otpauthUri").isNotEmpty())
                .andExpect(jsonPath("$.data.recoveryCodes.length()").value(8))
                .andReturn();
        JsonNode enroll = objectMapper.readTree(enrollResult.getResponse().getContentAsString())
                .path("data");
        String secret = enroll.path("secret").asText();
        String recoveryCode = enroll.path("recoveryCodes").get(0).asText();

        // 未激活前挑战失败，错误动态码不能完成绑定
        mockMvc.perform(post("/api/auth/mfa/activate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mfaToken\":\"" + firstLogin.path("mfaToken").asText()
                                + "\",\"code\":\"000000\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/mfa/activate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mfaToken\":\"" + firstLogin.path("mfaToken").asText()
                                + "\",\"code\":\"" + currentCode(secret) + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        // 绑定后登录必须二次认证
        JsonNode challenge = login();
        assertThat(challenge.path("mfaRequired").asBoolean()).isTrue();
        assertThat(challenge.path("mfaToken").asText()).isNotBlank();
        assertThat(challenge.path("token").isNull()).isTrue();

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

        // 恢复码一次性使用
        JsonNode recoveryChallenge = login();
        mockMvc.perform(post("/api/auth/mfa/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mfaToken\":\"" + recoveryChallenge.path("mfaToken").asText()
                                + "\",\"code\":\"" + recoveryCode + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty());

        JsonNode reuseChallenge = login();
        mockMvc.perform(post("/api/auth/mfa/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mfaToken\":\"" + reuseChallenge.path("mfaToken").asText()
                                + "\",\"code\":\"" + recoveryCode + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void accessTokenCannotBeUsedAsMfaChallengeToken() throws Exception {
        String accessToken = jwtService.issue(new JwtClaims("u_platform", "平台管理员", null,
                "fl-admin", List.of("PLATFORM_ADMIN"), List.of("admin.audit.read")));

        mockMvc.perform(post("/api/auth/mfa/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mfaToken\":\"" + accessToken + "\",\"code\":\"123456\"}"))
                .andExpect(status().isUnauthorized());
    }

    private JsonNode login() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"platformadmin","password":"Local-Fixture@2026","clientId":"fl-admin"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private String currentCode(String secret) {
        return totpService.code(secret, Instant.now().getEpochSecond());
    }
}
