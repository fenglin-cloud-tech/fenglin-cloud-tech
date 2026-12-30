package com.fenglin.cloud.iam;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.common.audit.AuditClient;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * required-for-admin=true 时，未绑定 MFA 的平台管理员只能拿到绑定令牌，不能直接进入管理端。
 */
@SpringBootTest(properties = {
        "fl.mfa.enabled=true",
        "fl.mfa.required-for-admin=true",
        "spring.datasource.url=jdbc:h2:mem:iam_mfa_required;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"
})
@AutoConfigureMockMvc
class MfaRequiredIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private AuditClient auditClient;

    @Test
    void adminWithoutCredentialOnlyGetsEnrollmentChallenge() throws Exception {
        String body = """
                {"username":"platformadmin","password":"Local-Fixture@2026","clientId":"fl-admin"}
                """;
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mfaEnrollmentRequired").value(true))
                .andExpect(jsonPath("$.data.mfaRequired").value(true))
                .andExpect(jsonPath("$.data.mfaToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        Assertions.assertThat(
                objectMapper.readTree(response).path("data").path("token").isNull()).isTrue();

        mockMvc.perform(post("/api/auth/mfa/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mfaToken\":\""
                                + objectMapper.readTree(response).path("data").path("mfaToken").asText()
                                + "\",\"code\":\"123456\"}"))
                .andExpect(status().isUnauthorized());
    }
}
