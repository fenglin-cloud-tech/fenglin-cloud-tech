package com.fenglin.cloud.tenant.suite;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fenglin.cloud.tenant.billing.BillingClient;
import com.fenglin.cloud.tenant.service.TenantAdminAccountClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 租户开通衔接：创建租户时安装套件，幂等、状态查询与重复编码。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:suite_provisioning;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.suite.catalog-dir=src/test/resources/industry-suites",
        "fl.suite.install.mode=SYNC"
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class TenantProvisioningTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TENANT = "tnt_suiteco";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    /** 统一 Saga 的「计费订阅」步骤：计费服务在单测里以契约桩替代。 */
    @MockBean
    private BillingClient billingClient;

    /** 统一 Saga 的「管理员账号」步骤：IAM 内部契约在单测里以桩替代。 */
    @MockBean
    private TenantAdminAccountClient adminAccountClient;

    @BeforeEach
    void stubBilling() {
        BillingClient.SubscriptionSnapshot snapshot =
                new BillingClient.SubscriptionSnapshot(TENANT,
                        "sub_suiteco_1", "PRO", 1, "ACTIVE", 100, "0.00", List.of(),
                        Map.of(), Map.of(), null, null, null);
        Mockito.when(billingClient.createSubscription(
                ArgumentMatchers.any())).thenReturn(snapshot);
        Mockito.when(billingClient.snapshot(
                ArgumentMatchers.anyString())).thenReturn(snapshot);
        Mockito.when(adminAccountClient.ensureAdmin(
                        ArgumentMatchers.anyString(),
                        ArgumentMatchers.anyString(),
                        ArgumentMatchers.anyString(),
                        ArgumentMatchers.anyString(),
                        ArgumentMatchers.anyString(),
                        ArgumentMatchers.any(),
                        ArgumentMatchers.any()))
                .thenReturn(new TenantAdminAccountClient.Result(
                        "usr_suite_admin", "admin", "tenant-admin", "PENDING", "activation-token",
                        "2027-01-01T00:00:00Z", "TENANT_ADMIN"));
    }

    @Test
    @Order(1)
    void createTenantWithSuiteCompletesProvisioning() throws Exception {
        MvcResult result = mockMvc.perform(admin(post("/api/admin/tenants"))
                        .header("Idempotency-Key", "provision-key-0001")
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.tenantId").value(TENANT))
                .andExpect(jsonPath("$.data.status").value("PROVISIONING"))
                .andReturn();
        String provisioningId = MAPPER.readTree(result.getResponse().getContentAsString())
                .path("data").path("provisioningId").asText();
        assertThat(provisioningId).startsWith("prv_");

        mockMvc.perform(admin(get("/api/admin/tenants/" + TENANT + "/provisioning")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.provisioningId").value(provisioningId))
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.data.steps[?(@.stepCode == 'SUITE_INSTALL')].status")
                        .value(Matchers.contains("DONE")))
                .andExpect(jsonPath("$.data.steps[?(@.stepCode == 'ACTIVATE')].status")
                        .value(Matchers.contains("DONE")));

        assertThat(jdbc.queryForObject("SELECT status FROM tenant WHERE tenant_id = ?",
                String.class, TENANT)).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_suite_install WHERE tenant_id = ? AND status = 'INSTALLED'
                """, Integer.class, TENANT)).isEqualTo(1);

        mockMvc.perform(admin(get("/api/internal/tenant/entitlements")
                        .param("tenantId", TENANT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.units").value(
                        Matchers.contains("P0-1", "P1-4")));
    }

    @Test
    @Order(2)
    void repeatedRequestReturnsSameProvisioning() throws Exception {
        MvcResult first = mockMvc.perform(admin(post("/api/admin/tenants"))
                        .header("Idempotency-Key", "provision-key-0001")
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isAccepted())
                .andReturn();
        MvcResult second = mockMvc.perform(admin(post("/api/admin/tenants"))
                        .header("Idempotency-Key", "provision-key-0001")
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isAccepted())
                .andReturn();
        assertThat(MAPPER.readTree(first.getResponse().getContentAsString())
                .path("data").path("provisioningId").asText())
                .isEqualTo(MAPPER.readTree(second.getResponse().getContentAsString())
                        .path("data").path("provisioningId").asText());

        mockMvc.perform(admin(post("/api/admin/tenants"))
                        .header("Idempotency-Key", "provision-key-0002")
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL110207"));

        mockMvc.perform(admin(post("/api/admin/tenants/" + TENANT + "/provisioning/retry")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL110203"));
    }

    private static String body() {
        return """
                {"tenantCode":"suiteco","tenantName":"套件测试公司","industryCode":"TEST",
                 "planCode":"PRO","suiteCodes":["test-suite"],"seatQuota":100,"trialDays":0,
                 "admin":{"username":"admin","displayName":"管理员",
                          "mobile":"13800000000","email":"admin@suiteco.example"},
                 "sampleData":false,"confirmSampleData":false,
                 "options":{"timezone":"Asia/Shanghai","currency":"CNY","locale":"zh-CN"}}
                """;
    }

    private static org.springframework.test.web.servlet.request
            .MockHttpServletRequestBuilder admin(
            MockHttpServletRequestBuilder builder) {
        return builder.header("X-FL-User", "u_admin")
                .header("X-FL-User-Name", "平台管理员")
                .header("X-FL-Roles", "PLATFORM_ADMIN");
    }
}
