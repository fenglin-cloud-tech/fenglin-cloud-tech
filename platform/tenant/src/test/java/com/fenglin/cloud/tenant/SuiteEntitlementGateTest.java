package com.fenglin.cloud.tenant;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.cloud.tenant.billing.BillingClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 套件安装/升级与订阅权益衔接：必选单元未覆盖返回 FL110601，卸载停用单元。
 */
@SpringBootTest(properties = {
        "fl.audit.base-url=",
        "fl.events.transport=logging"
})
@AutoConfigureMockMvc
class SuiteEntitlementGateTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private BillingClient billingClient;

    @MockBean
    private IamSeatClient iamSeatClient;

    @Test
    void installRequiresSubscriptionUnitsAndDoesNotDoubleCharge() throws Exception {
        provisionTenant();
        String installBody = """
                {"suiteCode":"MFG_DISCRETE","mode":"PRODUCTION","billingMode":"INCLUDED"}
                """;
        when(billingClient.missingUnits(eq("tnt_gate"), anyList()))
                .thenReturn(List.of("P2-01"));
        mockMvc.perform(admin(post("/api/admin/tenants/tnt_gate/suite-installations"))
                        .header("Idempotency-Key", "suite-gate-1")
                        .contentType(MediaType.APPLICATION_JSON).content(installBody))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FL110601"));

        when(billingClient.missingUnits(eq("tnt_gate"), anyList())).thenReturn(List.of());
        String response = mockMvc.perform(admin(post("/api/admin/tenants/tnt_gate/suite-installations"))
                        .header("Idempotency-Key", "suite-gate-2")
                        .contentType(MediaType.APPLICATION_JSON).content(installBody))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("INSTALLED"))
                .andExpect(jsonPath("$.data.units", hasItem("P2-01")))
                .andReturn().getResponse().getContentAsString();
        String installId = MAPPER.readTree(response).path("data").path("installId").asText();

        assertEquals(5, count("""
                SELECT COUNT(*) FROM tenant_unit_subscription
                WHERE tenant_id = 'tnt_gate' AND suite_code = 'MFG_DISCRETE' AND status = 'SUBSCRIBED'
                """));

        mockMvc.perform(admin(get("/api/admin/tenants/tnt_gate/entitlements")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.units", hasItem("P2-01")));

        // 升级到不存在版本 → FL110501
        mockMvc.perform(admin(post("/api/admin/tenants/tnt_gate/suite-installations/"
                        + installId + "/upgrade"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":\"9.9.9\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FL110501"));

        mockMvc.perform(admin(delete("/api/admin/tenants/tnt_gate/suite-installations/" + installId)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("UNINSTALLED"));
        assertEquals("DISABLED", jdbc.queryForObject("""
                SELECT status FROM tenant_unit_subscription
                WHERE tenant_id = 'tnt_gate' AND unit_code = 'P2-01'
                """, String.class));
    }

    private void provisionTenant() throws Exception {
        when(billingClient.createSubscription(any())).thenReturn(snapshot("TRIAL"));
        when(billingClient.snapshot(anyString())).thenReturn(snapshot("TRIAL"));
        when(billingClient.missingUnits(anyString(), anyList())).thenReturn(List.of());
        String body = """
                {"tenantCode":"gate","tenantName":"套件门禁企业","industryCode":"MANUFACTURING_DISCRETE",
                 "planCode":"PRO","suiteCodes":["GENERAL_OFFICE"],"seatQuota":500,"trialDays":14,
                 "admin":{"username":"admin","displayName":"管理员"}}
                """;
        mockMvc.perform(admin(post("/api/admin/tenants"))
                        .header("Idempotency-Key", "idem-gate")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isAccepted());
    }

    private static BillingClient.SubscriptionSnapshot snapshot(String status) {
        return new BillingClient.SubscriptionSnapshot("tnt_gate", "sub_tnt_gate", "PRO", 1, status,
                500, "50.0000",
                List.of("P0-1", "P0-2", "P1-9", "P2-01", "P2-02"),
                Map.of("workbench.enabled", "true"), Map.of("seatQuota", "500"),
                "2026-12-20T00:00:00Z", "2027-01-03T00:00:00Z", "2027-01-03T00:00:00Z");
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
