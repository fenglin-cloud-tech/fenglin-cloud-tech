package com.fenglin.cloud.iam;

import java.time.Instant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;

import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.iam.mfa.TotpService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 改密流程不得绕过 MFA（CE-03 与 CE-05 的组合要求）：
 * 口令到期/首次改密时，管理端必须先完成动态口令挑战，之后才签发受限改密令牌。
 */
@SpringBootTest(properties = {
        "fl.mfa.enabled=true",
        "fl.mfa.required-for-admin=true",
        "spring.datasource.url=jdbc:h2:mem:iam_pwd_mfa;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"
})
@AutoConfigureMockMvc
class PasswordChangeMfaOrderingTest {

    private static final String PASSWORD = "Local-Fixture@2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TotpService totpService;

    @MockBean
    private AuditClient auditClient;

    @Test
    void passwordChangeTicketIsOnlyIssuedAfterMfaVerification() throws Exception {
        jdbc.update("UPDATE app_user SET must_change_password = TRUE WHERE username = 'platformadmin'");

        // 1) 口令正确但账号需改密：先给 MFA 挑战，绝不给改密令牌
        JsonNode login = data(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(loginBody()));
        assertThat(login.path("passwordChangeRequired").asBoolean()).isFalse();
        assertThat(login.path("passwordChangeToken").asText(null)).isNull();
        assertThat(login.path("mfaRequired").asBoolean()
                || login.path("mfaEnrollmentRequired").asBoolean()).isTrue();
        String mfaToken = login.path("mfaToken").asText();
        assertThat(mfaToken).isNotBlank();

        // 2) 未绑定时先绑定，绑定后重新登录拿挑战
        String secret;
        if (login.path("mfaEnrollmentRequired").asBoolean()) {
            JsonNode enroll = data(post("/api/auth/mfa/enroll")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"mfaToken\":\"" + mfaToken + "\"}"));
            secret = enroll.path("secret").asText();
            mockMvc.perform(post("/api/auth/mfa/activate").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"mfaToken\":\"" + mfaToken + "\",\"code\":\""
                                    + code(secret) + "\"}"))
                    .andExpect(status().isOk());
            login = data(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content(loginBody()));
            mfaToken = login.path("mfaToken").asText();
            assertThat(login.path("mfaRequired").asBoolean()).isTrue();
        } else {
            throw new AssertionError("平台管理员应处于未绑定状态，需先绑定动态口令");
        }

        // 3) 完成动态口令校验后才拿到受限改密令牌（此前的响应里没有任何改密令牌）
        JsonNode verified = data(post("/api/auth/mfa/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mfaToken\":\"" + mfaToken + "\",\"code\":\"" + code(secret) + "\"}"));
        assertThat(verified.path("passwordChangeRequired").asBoolean()).isTrue();
        assertThat(verified.path("passwordChangeToken").asText()).isNotBlank();
        assertThat(verified.path("token").asText(null)).isNull();
    }

    private String loginBody() {
        return "{\"username\":\"platformadmin\",\"password\":\"" + PASSWORD
                + "\",\"clientId\":\"fl-admin\"}";
    }

    private String code(String secret) {
        return totpService.code(secret, Instant.now().getEpochSecond());
    }

    private JsonNode data(RequestBuilder request) throws Exception {
        MvcResult result = mockMvc.perform(request).andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }
}
