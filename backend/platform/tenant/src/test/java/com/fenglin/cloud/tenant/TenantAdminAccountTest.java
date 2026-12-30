package com.fenglin.cloud.tenant;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fenglin.cloud.tenant.billing.BillingClient;
import com.fenglin.cloud.tenant.service.TenantAdminAccountClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 开通自动创建管理员账号：IAM 内部契约取一次性激活令牌 → 落激活链接 → 管理端读取/重签。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:tenant_admin_account;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.suite.catalog-dir=src/test/resources/industry-suites",
        "fl.suite.install.mode=SYNC",
        "fl.tenant.portal-base-url=https://portal.fenglin.example"
})
@AutoConfigureMockMvc
class TenantAdminAccountTest {

    private static final String TENANT = "tnt_adminacct";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private BillingClient billingClient;

    @MockBean
    private TenantAdminAccountClient adminAccountClient;

    @BeforeEach
    void stubContracts() {
        BillingClient.SubscriptionSnapshot snapshot = new BillingClient.SubscriptionSnapshot(
                TENANT, "sub_adminacct_1", "PRO", 1, "ACTIVE", 120, "0.00", List.of(),
                Map.of(), Map.of(), null, null, null);
        when(billingClient.createSubscription(any())).thenReturn(snapshot);
        when(billingClient.snapshot(anyString())).thenReturn(snapshot);
        when(adminAccountClient.ensureAdmin(anyString(), anyString(), anyString(), anyString(), anyString(),
                any(), any())).thenReturn(new TenantAdminAccountClient.Result("usr_admin_1", "admin",
                "tenant-admin", "PENDING", "activation-token-1", "2026-12-21T08:00:00Z",
                "TENANT_ADMIN"));
        when(adminAccountClient.reissue(anyString(), anyString()))
                .thenReturn(new TenantAdminAccountClient.Result("usr_admin_1", null, null,
                        "PENDING", "activation-token-2", "2026-12-22T08:00:00Z", "TENANT_ADMIN"));
    }

    @Test
    void provisioningCreatesAdminAccountWithActivationLink() throws Exception {
        mockMvc.perform(admin(post("/api/admin/tenants"))
                        .header("Idempotency-Key", "admin-account-provision-0001")
                        .contentType(MediaType.APPLICATION_JSON).content(requestBody()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.tenantId").value(TENANT));

        mockMvc.perform(admin(get("/api/admin/tenants/" + TENANT + "/provisioning")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.data.steps[4].stepCode").value("ADMIN_ACCOUNT"))
                .andExpect(jsonPath("$.data.steps[4].status").value("DONE"));

        mockMvc.perform(admin(get("/api/admin/tenants/" + TENANT + "/admin-account")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value("usr_admin_1"))
                .andExpect(jsonPath("$.data.username").value("admin"))
                .andExpect(jsonPath("$.data.employeeId").value("tenant-admin"))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.activationLink").value(
                        "https://portal.fenglin.example/activate?token=activation-token-1"));

        // 账号与链接已落地，且未把令牌写进可审计的开通步骤载荷
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT user_id, username, employee_id, provisioning_id FROM tenant_admin_account
                 WHERE tenant_id = ?
                """, TENANT);
        assertThat(row.get("user_id")).isEqualTo("usr_admin_1");
        assertThat(row.get("employee_id")).isEqualTo("tenant-admin");
        String stepPayload = jdbc.queryForObject("""
                SELECT s.payload_json FROM tenant_provisioning_step s
                  JOIN tenant_provisioning p ON p.provisioning_id = s.provisioning_id
                 WHERE p.tenant_id = ? AND s.step_code = 'ADMIN_ACCOUNT'
                """, String.class, TENANT);
        assertThat(stepPayload).doesNotContain("activation-token-1");

        // 重签激活链接：旧令牌失效，新链接覆盖
        mockMvc.perform(admin(post("/api/admin/tenants/" + TENANT + "/admin-account/"
                        + "activation-link")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activationLink").value(
                        "https://portal.fenglin.example/activate?token=activation-token-2"))
                .andExpect(jsonPath("$.data.activationExpiresAt").value("2026-12-22T08:00:00Z"));
    }

    private static String requestBody() {
        return """
                {"tenantCode":"adminacct","tenantName":"管理员开通测试公司","industryCode":"TEST",
                 "planCode":"PRO","suiteCodes":["test-suite"],"seatQuota":120,"trialDays":0,
                 "admin":{"username":"admin","displayName":"管理员",
                          "mobile":"13800000000","email":"admin@adminacct.example"},
                 "sampleData":false,"confirmSampleData":false}
                """;
    }

    private static MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder builder) {
        return builder.header("X-FL-User", "u_admin")
                .header("X-FL-User-Name", "平台管理员")
                .header("X-FL-Roles", "PLATFORM_ADMIN");
    }
}
