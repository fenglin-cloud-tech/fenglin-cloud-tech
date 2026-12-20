package com.fenglin.cloud.tenant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.tenant.billing.BillingClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 租户开通 Saga：订阅绑定、权益快照、套件安装、幂等与失败重试。
 */
@SpringBootTest(properties = {
        "fl.audit.base-url=",
        "fl.events.transport=logging"
})
@AutoConfigureMockMvc
class TenantProvisioningTest {

    private static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private BillingClient billingClient;

    @MockBean
    private IamSeatClient iamSeatClient;

    @Test
    void provisionTenantBindsSubscriptionAndEntitlements() throws Exception {
        stubBilling();
        String body = request("acme", "PRO", 14);

        String response = mockMvc.perform(admin(post("/api/admin/tenants"))
                        .header("Idempotency-Key", "idem-acme")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.tenantId").value("tnt_acme"))
                .andExpect(jsonPath("$.data.status").value("PROVISIONED"))
                .andReturn().getResponse().getContentAsString();
        String provisioningId = MAPPER.readTree(response).path("data").path("provisioningId").asText();
        assertNotNull(provisioningId);

        assertEquals("ACTIVE", jdbc.queryForObject(
                "SELECT status FROM tenant WHERE tenant_id = 'tnt_acme'", String.class));
        assertEquals("sub_tnt_acme", jdbc.queryForObject(
                "SELECT subscription_id FROM tenant WHERE tenant_id = 'tnt_acme'", String.class));
        Integer version = jdbc.queryForObject(
                "SELECT entitlement_version FROM tenant WHERE tenant_id = 'tnt_acme'", Integer.class);
        assertEquals(true, version != null && version > 0);
        assertEquals(1, count("""
                SELECT COUNT(*) FROM tenant_entitlement
                WHERE tenant_id = 'tnt_acme' AND entitlement_key = 'unit.P2-01'
                """));
        assertEquals("INSTALLED", jdbc.queryForObject("""
                SELECT status FROM tenant_suite_install WHERE tenant_id = 'tnt_acme'
                """, String.class));
        assertEquals(5, count("""
                SELECT COUNT(*) FROM tenant_provisioning_step
                WHERE provisioning_id = ? AND status = 'DONE'
                """, provisioningId));

        // 同键同请求：回放原响应，不重复创建
        mockMvc.perform(admin(post("/api/admin/tenants"))
                        .header("Idempotency-Key", "idem-acme")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.provisioningId").value(provisioningId));
        assertEquals(1, count("SELECT COUNT(*) FROM tenant WHERE tenant_code = 'acme'"));
        assertEquals(1, count("SELECT COUNT(*) FROM tenant_provisioning WHERE tenant_id = 'tnt_acme'"));

        // 同键不同请求 → FL110206
        mockMvc.perform(admin(post("/api/admin/tenants"))
                        .header("Idempotency-Key", "idem-acme")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("acme", "BASIC", 14)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL110206"));

        mockMvc.perform(admin(get("/api/admin/tenants/tnt_acme/provisioning")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PROVISIONED"))
                .andExpect(jsonPath("$.data.steps.length()").value(5));

        mockMvc.perform(admin(get("/api/admin/tenants/tnt_acme/entitlements")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.planCode").value("PRO"))
                .andExpect(jsonPath("$.data.subscriptionStatus").value("TRIAL"))
                .andExpect(jsonPath("$.data.seatQuota").value(500));
    }

    @Test
    void failureKeepsStateAndRetryCompletes() throws Exception {
        when(billingClient.createSubscription(any())).thenThrow(
                new ApiException("FL120701", "计费服务不可用", HttpStatus.SERVICE_UNAVAILABLE));
        String body = request("failcase", "PRO", 14);

        mockMvc.perform(admin(post("/api/admin/tenants"))
                        .header("Idempotency-Key", "idem-failcase")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("PROVISION_FAILED"));
        assertEquals("PROVISION_FAILED", jdbc.queryForObject(
                "SELECT status FROM tenant WHERE tenant_id = 'tnt_failcase'", String.class));

        stubBilling();
        mockMvc.perform(admin(post("/api/admin/tenants/tnt_failcase/provisioning/retry")))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("PROVISIONED"));
        assertEquals("ACTIVE", jdbc.queryForObject(
                "SELECT status FROM tenant WHERE tenant_id = 'tnt_failcase'", String.class));
    }

    @Test
    void subscriptionEventsDriveTenantSuspendResume() throws Exception {
        stubBilling();
        mockMvc.perform(admin(post("/api/admin/tenants"))
                        .header("Idempotency-Key", "idem-eventcase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("eventcase", "PRO", 14)))
                .andExpect(status().isAccepted());
        mockMvc.perform(event("evt_suspend_1", "SUSPENDED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(true));
        assertEquals("SUSPENDED", jdbc.queryForObject(
                "SELECT status FROM tenant WHERE tenant_id = 'tnt_eventcase'", String.class));
        Integer versionAfterFirst = jdbc.queryForObject("""
                SELECT entitlement_version FROM tenant WHERE tenant_id = 'tnt_eventcase'
                """, Integer.class);

        // 重复投递：幂等跳过，权益版本不再变化
        mockMvc.perform(event("evt_suspend_1", "SUSPENDED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(false));
        Integer versionAfterDuplicate = jdbc.queryForObject("""
                SELECT entitlement_version FROM tenant WHERE tenant_id = 'tnt_eventcase'
                """, Integer.class);
        assertEquals(versionAfterFirst, versionAfterDuplicate);

        mockMvc.perform(event("evt_resume_1", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(true));
        assertEquals("ACTIVE", jdbc.queryForObject(
                "SELECT status FROM tenant WHERE tenant_id = 'tnt_eventcase'", String.class));
    }

    private MockHttpServletRequestBuilder event(String eventId, String status) throws Exception {
        Map<String, Object> payload = Map.of("tenantId", "tnt_eventcase",
                "subscriptionId", "sub_tnt_eventcase", "planCode", "PRO", "planVersion", 1,
                "status", status, "seats", 500, "changeType", "TEST",
                "currentPeriodStart", "2026-12-20T00:00:00Z",
                "currentPeriodEnd", "2027-01-03T00:00:00Z");
        com.fenglin.cloud.event.EventEnvelope envelope = new com.fenglin.cloud.event.EventEnvelope(
                eventId, "fl.billing.subscription.changed.v1", 1, "fl-mid-billing",
                "tnt_eventcase", "system", "计费服务", "fl-billing", "req-1",
                java.time.Instant.parse("2026-12-20T00:00:00Z"), payload);
        return post("/internal/events")
                .header("X-FL-User", "fl-billing")
                .header("X-FL-Tenant", "tnt_eventcase")
                .header("X-FL-Event-Topic", "fl.billing.subscription.changed")
                .contentType(MediaType.APPLICATION_JSON)
                .content(MAPPER.writeValueAsString(envelope));
    }

    private void stubBilling() {
        org.mockito.Mockito.reset(billingClient);
        when(billingClient.createSubscription(any())).thenAnswer(invocation -> {
            BillingClient.CreateSubscriptionRequest request = invocation.getArgument(0);
            return snapshot(request.tenantId(), request.trialDays() != null && request.trialDays() > 0
                    ? "TRIAL" : "ACTIVE");
        });
        when(billingClient.snapshot(anyString())).thenAnswer(invocation ->
                snapshot(invocation.getArgument(0), "TRIAL"));
        when(billingClient.missingUnits(anyString(), anyList())).thenReturn(List.of());
    }

    private static BillingClient.SubscriptionSnapshot snapshot(String tenantId, String status) {
        return new BillingClient.SubscriptionSnapshot(tenantId, "sub_" + tenantId, "PRO", 1,
                status, 500, "50.0000",
                List.of("P0-1", "P0-2", "P1-9", "P2-01", "P2-02"),
                Map.of("workbench.enabled", "true"),
                Map.of("seatQuota", "500"),
                "2026-12-20T00:00:00Z", "2027-01-03T00:00:00Z", "2027-01-03T00:00:00Z");
    }

    private static String request(String code, String plan, int trialDays) {
        return """
                {"tenantCode":"%s","tenantName":"测试企业","industryCode":"MANUFACTURING_DISCRETE",
                 "planCode":"%s","suiteCodes":["MFG_DISCRETE"],"seatQuota":500,"trialDays":%d,
                 "admin":{"username":"admin","displayName":"管理员"}}
                """.formatted(code, plan, trialDays);
    }

    private MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder builder) {
        return builder.header("X-FL-User", "platformadmin")
                .header("X-FL-User-Name", "平台管理员")
                .header("X-FL-Tenant", "tnt_platform")
                .header("X-FL-Roles", "PLATFORM_ADMIN");
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}
