package com.fenglin.cloud.iam;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.common.audit.AuditClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private AuditClient auditClient;

    @Test
    void loginReturnsTenantsAndToken() throws Exception {
        String body = """
                {"username":"zhangsan","password":"Local-Fixture@2026","clientId":"fl-work"}
                """;
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.tenants[0].tenantId").value("tnt_demo"));
    }

    @Test
    void loginRejectsWrongPassword() throws Exception {
        String body = """
                {"username":"zhangsan","password":"bad","clientId":"fl-work"}
                """;
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("FL100401"));
    }

    @Test
    void switchTenantIssuesTenantScopedToken() throws Exception {
        String body = """
                {"username":"zhangsan","password":"Local-Fixture@2026","clientId":"fl-work"}
                """;
        String login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString();
        JsonNode token = objectMapper.readTree(login).path("data").path("token");
        assertThat(token.asText()).isNotBlank();

        mockMvc.perform(post("/api/auth/switch-tenant")
                        .header("X-FL-User", "u_zhangsan")
                        .header("X-FL-User-Name", "张三")
                        .header("X-FL-Client", "fl-work")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"tnt_demo\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.tenantId").value("tnt_demo"))
                .andExpect(jsonPath("$.data.permissions").isArray());
    }

    @Test
    void meRequiresIdentity() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminLoginRejectsNonPlatformUser() throws Exception {
        String body = """
                {"username":"zhangsan","password":"Local-Fixture@2026","clientId":"fl-admin"}
                """;
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
    }
}
