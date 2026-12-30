package com.fenglin.cloud.iam;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.cloud.common.audit.AuditClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 账号生命周期：PENDING 必须凭一次性激活令牌设置口令；令牌不可重用；
 * 停用后 token_version 自增，旧令牌在 token-status 校验中立即失效。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iam_lifecycle;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.mfa.enabled=false",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class AccountActivationLifecycleTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String NEW_PASSWORD = "Welcome@2026-Cloud";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private AuditClient auditClient;

    @Test
    void activationTokenIsOneTimeAndDisableRevokesTokens() throws Exception {
        String provisionBody = """
                {"tenantId":"tnt_demo","username":"lifecycle","displayName":"生命周期员工",
                 "employeeId":"emp_lifecycle_001","departmentId":"dept_demo_hr",
                 "positionId":"pos_demo_hrbp"}
                """;
        String response = mockMvc.perform(post("/api/internal/iam/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-FL-User", "fl-biz-hcm")
                        .header("X-FL-User-Name", "HCM服务")
                        .header("X-FL-Tenant", "tnt_demo")
                        .content(provisionBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.activationToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        JsonNode data = MAPPER.readTree(response).path("data");
        String userId = data.path("userId").asText();
        String activationToken = data.path("activationToken").asText();

        // 待激活账号直接登录被拒
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"lifecycle\",\"password\":\"" + NEW_PASSWORD
                                + "\",\"clientId\":\"fl-work\"}"))
                .andExpect(status().isUnauthorized());

        // 弱口令不能完成激活
        mockMvc.perform(post("/api/auth/activate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activationToken\":\"" + activationToken
                                + "\",\"newPassword\":\"short\"}"))
                .andExpect(status().isBadRequest());

        // 合规口令完成激活
        mockMvc.perform(post("/api/auth/activate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activationToken\":\"" + activationToken
                                + "\",\"newPassword\":\"" + NEW_PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
        assertEquals("ACTIVE", jdbc.queryForObject(
                "SELECT status FROM app_user WHERE id = ?", String.class, userId));

        // 激活令牌一次性：重复使用被拒
        mockMvc.perform(post("/api/auth/activate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activationToken\":\"" + activationToken
                                + "\",\"newPassword\":\"" + NEW_PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized());

        String loginBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"lifecycle\",\"password\":\"" + NEW_PASSWORD
                                + "\",\"clientId\":\"fl-work\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String token = MAPPER.readTree(loginBody).path("data").path("token").asText();

        int versionBefore = jdbc.queryForObject(
                "SELECT token_version FROM app_user WHERE id = ?", Integer.class, userId);
        long epochBefore = tokenEpoch();
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/internal/iam/token-status")
                        .param("userId", userId)
                        .param("tokenVersion", Integer.toString(versionBefore)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(true));

        // 停用：状态 DISABLED 且令牌版本自增，旧令牌立即失效
        mockMvc.perform(post("/api/internal/iam/accounts/" + userId + "/disable")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-FL-User", "fl-biz-hcm")
                        .header("X-FL-User-Name", "HCM服务")
                        .header("X-FL-Tenant", "tnt_demo")
                        .content("{\"reason\":\"离职\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISABLED"));

        int versionAfter = jdbc.queryForObject(
                "SELECT token_version FROM app_user WHERE id = ?", Integer.class, userId);
        assertNotEquals(versionBefore, versionAfter);
        // 停用会让吊销纪元单调增大：网关据此在 ≤1s 内主动清空令牌状态缓存
        assertEquals(versionAfter, versionBefore + 1);
        assertTrue(tokenEpoch() > epochBefore, "停用后吊销纪元必须增大（网关主动失效依据）");

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/internal/iam/token-status")
                        .param("userId", userId)
                        .param("tokenVersion", Integer.toString(versionBefore)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));

        // 停用后登录同样被拒（不再等待 TTL）
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"lifecycle\",\"password\":\"" + NEW_PASSWORD
                                + "\",\"clientId\":\"fl-work\"}"))
                .andExpect(status().isUnauthorized());
        org.junit.jupiter.api.Assertions.assertNotNull(token);
    }

    private long tokenEpoch() throws Exception {
        String body = mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .get("/api/internal/iam/token-status/epoch"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body).path("data").path("epoch").asLong();
    }
}
