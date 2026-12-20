package com.fenglin.cloud.tenant.suite;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 开通失败补偿：下游不可用时置 PROVISION_FAILED，回滚套件实例，不留下半安装权益；
 * 重试接口可重复调用（仍失败但状态一致，无重复实例）。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:suite_provisioning_fail;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.suite.catalog-dir=src/test/resources/industry-suites",
        "fl.suite.install.mode=SYNC",
        "fl.suite.integration.workbench-base-url=http://127.0.0.1:1",
        "fl.suite.integration.iam-base-url=http://127.0.0.1:1",
        "fl.suite.integration.timeout-ms=300"
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class TenantProvisioningFailureTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TENANT = "tnt_suitefail";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    /** 订阅步骤成功、套件安装失败的组合：用于验证补偿回滚。 */
    @org.springframework.boot.test.mock.mockito.MockBean
    private com.fenglin.cloud.tenant.billing.BillingClient billingClient;

    @org.junit.jupiter.api.BeforeEach
    void stubBilling() {
        com.fenglin.cloud.tenant.billing.BillingClient.SubscriptionSnapshot snapshot =
                new com.fenglin.cloud.tenant.billing.BillingClient.SubscriptionSnapshot(TENANT,
                        "sub_suitefail_1", "PRO", 1, "ACTIVE", 50, "0.00", java.util.List.of(),
                        java.util.Map.of(), java.util.Map.of(), null, null, null);
        org.mockito.Mockito.when(billingClient.createSubscription(
                org.mockito.ArgumentMatchers.any())).thenReturn(snapshot);
        org.mockito.Mockito.when(billingClient.snapshot(
                org.mockito.ArgumentMatchers.anyString())).thenReturn(snapshot);
    }

    @Test
    @Order(1)
    void downstreamFailureRollsBackWithoutHalfInstall() throws Exception {
        mockMvc.perform(admin(post("/api/admin/tenants"))
                        .header("Idempotency-Key", "provision-fail-0001")
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isAccepted());

        mockMvc.perform(admin(get("/api/admin/tenants/" + TENANT + "/provisioning")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FAILED"))
                .andExpect(jsonPath("$.data.steps[?(@.stepCode == 'SUITE_INSTALL')].status")
                        .value(org.hamcrest.Matchers.contains("FAILED")));

        assertThat(jdbc.queryForObject("SELECT status FROM tenant WHERE tenant_id = ?",
                String.class, TENANT)).isEqualTo("PROVISION_FAILED");
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_suite_install WHERE tenant_id = ? AND status = 'UNINSTALLED'
                """, Integer.class, TENANT)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_unit_subscription
                 WHERE tenant_id = ? AND status = 'SUBSCRIBED'
                """, Integer.class, TENANT)).isZero();

        mockMvc.perform(admin(get("/api/internal/tenant/entitlements")
                        .param("tenantId", TENANT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.units.length()").value(0))
                .andExpect(jsonPath("$.data.subscriptionStatus").value("NONE"));
    }

    @Test
    @Order(2)
    void retryIsIdempotentAndCreatesNoSecondInstance() throws Exception {
        mockMvc.perform(admin(post("/api/admin/tenants/" + TENANT + "/provisioning/retry")))
                .andExpect(status().isAccepted());
        mockMvc.perform(admin(get("/api/admin/tenants/" + TENANT + "/provisioning")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FAILED"));
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_suite_install WHERE tenant_id = ?
                """, Integer.class, TENANT)).isEqualTo(2);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_suite_install WHERE tenant_id = ? AND status = 'INSTALLED'
                """, Integer.class, TENANT)).isZero();
    }

    private static String body() {
        return """
                {"tenantCode":"suitefail","tenantName":"失败回滚测试公司","industryCode":"TEST",
                 "planCode":"PRO","suiteCodes":["test-suite"],"seatQuota":50,"trialDays":0,
                 "admin":{"username":"admin","displayName":"管理员"},
                 "sampleData":false,"confirmSampleData":false}
                """;
    }

    private static org.springframework.test.web.servlet.request
            .MockHttpServletRequestBuilder admin(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder) {
        return builder.header("X-FL-User", "u_admin")
                .header("X-FL-User-Name", "平台管理员")
                .header("X-FL-Roles", "PLATFORM_ADMIN");
    }
}
