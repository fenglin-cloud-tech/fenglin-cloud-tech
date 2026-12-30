package com.fenglin.cloud.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 权益快照、套件单元覆盖校验、用量上报幂等与套餐版本发布。
 */
@SpringBootTest(properties = {
        "fl.billing.scheduler-enabled=false",
        "fl.audit.base-url=",
        "fl.events.transport=logging"
})
@AutoConfigureMockMvc
class UsageEntitlementTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void snapshotAndUnitCoverage() throws Exception {
        mockMvc.perform(admin(post("/api/admin/billing/subscriptions"))
                        .header("Idempotency-Key", "idem-usage-snapshot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenantId":"tnt_usage_acme","planCode":"PRO","seats":500,
                                 "requiredUnits":["P2-01","P2-11"],"idempotencyKey":"idem-usage-snapshot"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(admin(get("/api/internal/billing/tenants/tnt_usage_acme/subscription")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.planCode").value("PRO"))
                .andExpect(jsonPath("$.data.seatPrice").value("50.0000"))
                .andExpect(jsonPath("$.data.quotas.seatQuota").value("500"))
                .andExpect(jsonPath("$.data.units").isArray());

        mockMvc.perform(admin(post("/api/internal/billing/entitlement-check"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenantId":"tnt_usage_acme","requiredUnits":["P2-01","P2-08"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.covered").value(false))
                .andExpect(jsonPath("$.data.missingUnits[0]").value("P2-08"));

        mockMvc.perform(admin(get("/api/internal/billing/tenants/tnt_usage_acme/seat-quota")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.seatQuota").value(500));
    }

    @Test
    void usageReportIsIdempotent() throws Exception {
        mockMvc.perform(admin(post("/api/admin/billing/subscriptions"))
                        .header("Idempotency-Key", "idem-usage-report")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenantId":"tnt_usage_meter","planCode":"PRO","seats":500,
                                 "idempotencyKey":"idem-usage-report"}
                                """))
                .andExpect(status().isOk());

        String body = """
                {"tenantId":"tnt_usage_meter","meterCode":"api_calls",
                 "windowStart":"2026-12-20T02:00:00Z",
                 "records":[{"dedupKey":"api:tnt_usage_meter:2026-12-20T02:00:00Z","quantity":"10"},
                            {"dedupKey":"api:tnt_usage_meter:2026-12-20T02:05:00Z","quantity":"20"}]}
                """;
        mockMvc.perform(admin(post("/api/internal/billing/usage"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accepted").value(2))
                .andExpect(jsonPath("$.data.duplicated").value(0));

        mockMvc.perform(admin(post("/api/internal/billing/usage"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accepted").value(0))
                .andExpect(jsonPath("$.data.duplicated").value(2));

        mockMvc.perform(admin(get("/api/admin/billing/tenants/tnt_usage_meter/usage")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].meterCode").value("api_calls"))
                .andExpect(jsonPath("$.data[0].quantity").value("30"));
    }

    @Test
    void planVersionPublishIsImmutable() throws Exception {
        mockMvc.perform(admin(post("/api/admin/billing/plans"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"planCode":"TEST_ONLY","planName":"测试套餐","edition":"BASIC"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(admin(post("/api/admin/billing/plans/TEST_ONLY/versions"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"billingCycle":"YEAR","currency":"CNY","basePrice":"1000.0000",
                                 "minSeats":10,"maxSeats":100,
                                 "quota":{"seat":10,"seatPrice":"10.0000","apiQps":120},
                                 "meters":[{"meterCode":"seat_active","includedQty":"10",
                                            "overagePrice":"10.0000","aggregation":"MAX",
                                            "resetPeriod":"PERIOD","enforcement":"HARD"}],
                                 "units":[{"unitCode":"P0-1","included":true,"addonPrice":"0"},
                                          {"unitCode":"P2-01","included":false,"addonPrice":"500.0000"}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version.status").value("DRAFT"));

        mockMvc.perform(admin(post("/api/admin/billing/plans/TEST_ONLY/versions/1/publish")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version.status").value("PUBLISHED"));

        mockMvc.perform(admin(post("/api/admin/billing/plans/TEST_ONLY/versions/1/publish")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL120201"));
    }

    @Test
    void tenantReadRequiresBillingPermission() throws Exception {
        mockMvc.perform(get("/api/billing/subscription")
                        .header("X-FL-User", "employee").header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Roles", "EMPLOYEE").header("X-FL-Perms", "workbench.access"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));
    }

    private MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder builder) {
        return builder.header("X-FL-User", "platformadmin")
                .header("X-FL-User-Name", "平台管理员")
                .header("X-FL-Tenant", "tnt_platform")
                .header("X-FL-Roles", "PLATFORM_ADMIN");
    }
}
