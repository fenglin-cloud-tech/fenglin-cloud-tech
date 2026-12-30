package com.fenglin.cloud.tenant.suite;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.cloud.tenant.billing.BillingClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P6 冒烟（H2）：带套餐与套件的租户开通，走同一条 Saga
 * 「创建租户 → 计费订阅 → 权益快照 → 套件安装 → 激活」，并校验订阅号/套餐/席位与权益版本落地。
 *
 * <p>其余三个冒烟点由同仓库 H2 用例覆盖：席位超限 409 见 IAM SeatQuotaEnforcementTest；
 * 未订阅接口 403 见 WorkbenchUnitEntitlementTest 与网关 EntitlementFilterTest；
 * 账单生成见 BillingApiIntegrationTest。</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:p6_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.suite.catalog-dir=src/test/resources/industry-suites",
        "fl.suite.install.mode=SYNC"
})
@AutoConfigureMockMvc
class P6ProvisioningSmokeTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TENANT = "tnt_p6smoke";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private BillingClient billingClient;

    @MockBean
    private com.fenglin.cloud.tenant.TenantAdminAccountClient adminAccountClient;

    @BeforeEach
    void stubBilling() {
        BillingClient.SubscriptionSnapshot snapshot = new BillingClient.SubscriptionSnapshot(
                TENANT, "sub_p6_smoke_1", "PRO", 3, "ACTIVE", 120, "0.0000",
                List.of("P0-1", "P1-4"), Map.of("mom.mrp.enabled", "true"), Map.of(),
                "2026-12-01T00:00:00Z", "2027-01-01T00:00:00Z", null);
        when(billingClient.createSubscription(any())).thenReturn(snapshot);
        when(billingClient.snapshot(anyString())).thenReturn(snapshot);
        when(adminAccountClient.ensureAdmin(anyString(), anyString(), anyString(), anyString(), anyString(),
                any(), any())).thenReturn(new com.fenglin.cloud.tenant.TenantAdminAccountClient.Result(
                "usr_p6_admin", "admin", "tenant-admin", "PENDING", "activation-token",
                "2027-01-01T00:00:00Z", "TENANT_ADMIN"));
    }

    @Test
    void provisionWithPlanAndSuiteCompletesSaga() throws Exception {
        MvcResult created = mockMvc.perform(admin(post("/api/admin/tenants"))
                        .header("Idempotency-Key", "p6-smoke-provision-0001")
                        .contentType(MediaType.APPLICATION_JSON).content(requestBody()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.tenantId").value(TENANT))
                .andExpect(jsonPath("$.data.estimatedSteps").value(6))
                .andReturn();
        String provisioningId = MAPPER.readTree(created.getResponse().getContentAsString())
                .path("data").path("provisioningId").asText();

        mockMvc.perform(admin(get("/api/admin/tenants/" + TENANT + "/provisioning")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.provisioningId").value(provisioningId))
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.data.steps[*].stepCode").value(org.hamcrest.Matchers.contains(
                        "TENANT_RECORD", "BILLING_SUBSCRIBE", "ENTITLEMENT_SNAPSHOT", "SUITE_INSTALL",
                        "ADMIN_ACCOUNT", "ACTIVATE")))
                .andExpect(jsonPath("$.data.steps[*].status").value(org.hamcrest.Matchers.everyItem(
                        org.hamcrest.Matchers.is("DONE"))));

        // 租户行：激活 + 订阅号/套餐/席位以计费快照为准
        Map<String, Object> tenant = jdbc.queryForMap("""
                SELECT status, subscription_id, plan_code, seat_quota, entitlement_version
                  FROM tenant WHERE tenant_id = ?
                """, TENANT);
        assertThat(tenant.get("status")).isEqualTo("ACTIVE");
        assertThat(tenant.get("subscription_id")).isEqualTo("sub_p6_smoke_1");
        assertThat(tenant.get("plan_code")).isEqualTo("PRO");
        assertThat((Integer) tenant.get("seat_quota")).isEqualTo(120);
        assertThat((Integer) tenant.get("entitlement_version")).isGreaterThanOrEqualTo(2);

        // 套件安装落地
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_suite_install WHERE tenant_id = ? AND status = 'INSTALLED'
                """, Integer.class, TENANT)).isEqualTo(1);

        // 权益快照：网关读取的 units 已包含套件必选单元
        mockMvc.perform(admin(get("/api/internal/tenant/entitlements").param("tenantId", TENANT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.planCode").value("PRO"))
                .andExpect(jsonPath("$.data.seatQuota").value(120))
                .andExpect(jsonPath("$.data.units").value(
                        org.hamcrest.Matchers.hasItems("P0-1", "P1-4")));

        // 计费订阅只创建一次（重试语义由失败用例覆盖）
        verify(billingClient, times(1)).createSubscription(any());
    }

    private static String requestBody() {
        return """
                {"tenantCode":"p6smoke","tenantName":"P6 冒烟公司","industryCode":"TEST",
                 "planCode":"PRO","planVersion":3,"suiteCodes":["test-suite"],"seatQuota":120,
                 "trialDays":0,
                 "admin":{"username":"admin","displayName":"管理员",
                          "mobile":"13800000000","email":"admin@p6smoke.example"},
                 "sampleData":false,"confirmSampleData":false}
                """;
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder admin(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder) {
        return builder.header("X-FL-User", "u_admin")
                .header("X-FL-User-Name", "平台管理员")
                .header("X-FL-Roles", "PLATFORM_ADMIN");
    }
}
