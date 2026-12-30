package com.fenglin.cloud.iam;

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

import com.fenglin.cloud.common.audit.AuditClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 内部账号接口：开通并绑定 employee_id、重复开通冲突、停用与组织同步。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iam_account_link;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.mfa.enabled=false"
})
@AutoConfigureMockMvc
class IamAccountProvisioningTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private AuditClient auditClient;

    @Test
    void provisionDisableAndUpdateOrg() throws Exception {
        String body = """
                {"tenantId":"tnt_demo","username":"newhire","displayName":"新员工",
                 "employeeId":"emp_test_001","departmentId":"dept_demo_hr",
                 "positionId":"pos_demo_hrbp"}
                """;
        String response = mockMvc.perform(post("/api/internal/iam/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-FL-User", "fl-biz-hcm")
                        .header("X-FL-User-Name", "HCM服务")
                        .header("X-FL-Tenant", "tnt_demo")
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.username").value("newhire"))
                .andExpect(jsonPath("$.data.employeeId").value("emp_test_001"))
                .andReturn().getResponse().getContentAsString();
        JsonNode data = MAPPER.readTree(response).path("data");
        String userId = data.path("userId").asText();
        assertNotNull(userId);

        Integer bindings = jdbc.queryForObject("""
                SELECT COUNT(*) FROM iam_employee_account
                WHERE tenant_id = 'tnt_demo' AND employee_id = 'emp_test_001' AND user_id = ?
                """, Integer.class, userId);
        assertEquals(1, bindings);
        assertEquals("PENDING", jdbc.queryForObject(
                "SELECT status FROM app_user WHERE id = ?", String.class, userId));
        Integer memberships = jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_membership WHERE user_id = ? AND tenant_id = 'tnt_demo'
                """, Integer.class, userId);
        assertEquals(1, memberships);

        mockMvc.perform(post("/api/internal/iam/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-FL-User", "fl-biz-hcm")
                        .header("X-FL-User-Name", "HCM服务")
                        .header("X-FL-Tenant", "tnt_demo")
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL100409"));

        mockMvc.perform(post("/api/internal/iam/accounts/" + userId + "/disable")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-FL-User", "fl-biz-hcm")
                        .header("X-FL-User-Name", "HCM服务")
                        .header("X-FL-Tenant", "tnt_demo")
                        .content("{\"reason\":\"离职\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISABLED"));
        assertEquals("DISABLED", jdbc.queryForObject(
                "SELECT status FROM app_user WHERE id = ?", String.class, userId));
        assertEquals("DISABLED", jdbc.queryForObject("""
                SELECT status FROM iam_employee_account WHERE user_id = ?
                """, String.class, userId));

        mockMvc.perform(put("/api/internal/iam/accounts/" + userId + "/org")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-FL-User", "fl-biz-hcm")
                        .header("X-FL-User-Name", "HCM服务")
                        .header("X-FL-Tenant", "tnt_demo")
                        .content("{\"departmentId\":\"dept_demo_fin\","
                                + "\"positionId\":\"pos_demo_finance\"}"))
                .andExpect(status().isOk());
        assertEquals("dept_demo_fin", jdbc.queryForObject("""
                SELECT department_id FROM iam_employee_account WHERE user_id = ?
                """, String.class, userId));
        assertEquals("pos_demo_finance", jdbc.queryForObject("""
                SELECT position_id FROM iam_employee_account WHERE user_id = ?
                """, String.class, userId));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"newhire\",\"password\":\"whatever\","
                                + "\"clientId\":\"fl-work\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tenantAdminProvisioningUsesRoleAndReissuesActivationByEmployee() throws Exception {
        String body = """
                {"tenantId":"tnt_demo","username":"tenantadmin","displayName":"租户管理员",
                 "employeeId":"emp_admin_001","roleCode":"TENANT_ADMIN"}
                """;
        String response = mockMvc.perform(post("/api/internal/iam/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-FL-User", "provisioner")
                        .header("X-FL-User-Name", "租户开通")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Roles", "PLATFORM_ADMIN")
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roleCode").value("TENANT_ADMIN"))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        String userId = MAPPER.readTree(response).path("data").path("userId").asText();
        assertEquals("TENANT_ADMIN", jdbc.queryForObject("""
                SELECT roles FROM tenant_membership WHERE user_id = ? AND tenant_id = 'tnt_demo'
                """, String.class, userId));

        // Saga 重试：按 employeeId 补发激活令牌（不重复建号）
        mockMvc.perform(post("/api/internal/iam/accounts/by-employee/emp_admin_001"
                        + "/activation-token")
                        .header("X-FL-User", "provisioner")
                        .header("X-FL-User-Name", "租户开通")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Roles", "PLATFORM_ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(userId))
                .andExpect(jsonPath("$.data.activationToken").isNotEmpty());

        // 非法角色拒绝
        mockMvc.perform(post("/api/internal/iam/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-FL-User", "provisioner")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Roles", "PLATFORM_ADMIN")
                        .content("""
                                {"tenantId":"tnt_demo","username":"superuser",
                                 "displayName":"越权","employeeId":"emp_super_001",
                                 "roleCode":"PLATFORM_ADMIN"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FL100400"));
    }
}
