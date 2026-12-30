package com.fenglin.cloud.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.cloud.billing.service.SubscriptionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 订阅状态机：降级下期生效、席位上下限、单元加购、续费、停用/恢复/取消。
 */
@SpringBootTest(properties = {
        "fl.billing.scheduler-enabled=false",
        "fl.audit.base-url=",
        "fl.events.transport=logging"
})
@AutoConfigureMockMvc
class SubscriptionLifecycleTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SubscriptionService subscriptions;

    @Test
    void downgradeIsScheduledAndAppliedAtPeriodEnd() throws Exception {
        String tenantId = "tnt_life_downgrade";
        String subscriptionId = create(tenantId, "PRO", 500, null, "idem-down-1");
        activate(subscriptionId);

        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId + "/change"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetPlanCode":"BASIC","effectiveMode":"IMMEDIATE","seats":200,
                                 "reason":"降级到基础版"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.planCode").value("PRO"));

        assertEquals("PENDING", jdbc.queryForObject("""
                SELECT status FROM subscription_change WHERE subscription_id = ?
                """, String.class, subscriptionId));
        assertEquals("PRO", jdbc.queryForObject("""
                SELECT plan_code FROM subscription WHERE subscription_id = ?
                """, String.class, subscriptionId));

        // 到期任务推进到 2028 年后应用下期变更
        subscriptions.applyDueChanges(Instant.parse("2028-06-01T00:00:00Z"));
        assertEquals("BASIC", jdbc.queryForObject("""
                SELECT plan_code FROM subscription WHERE subscription_id = ?
                """, String.class, subscriptionId));
        assertEquals("APPLIED", jdbc.queryForObject("""
                SELECT status FROM subscription_change WHERE subscription_id = ?
                """, String.class, subscriptionId));
    }

    @Test
    void seatLimitsAndScheduledDowngrade() throws Exception {
        String tenantId = "tnt_life_seats";
        String subscriptionId = create(tenantId, "PRO", 500, null, "idem-seat-1");
        activate(subscriptionId);

        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId + "/seats"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seats\":600,\"effectiveMode\":\"IMMEDIATE\",\"reason\":\"扩席\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.seats").value(600));

        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId + "/seats"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seats\":2001,\"effectiveMode\":\"IMMEDIATE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL120601"));

        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId + "/seats"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seats\":300,\"effectiveMode\":\"IMMEDIATE\",\"reason\":\"缩席\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.seats").value(600));
        assertEquals(1, count("""
                SELECT COUNT(*) FROM subscription_change WHERE subscription_id = ? AND status = 'PENDING'
                """, subscriptionId));

        // 活跃席位高于目标席位时拒绝
        jdbc.update("""
                INSERT INTO usage_rollup (tenant_id, meter_code, period_start, quantity, included_qty,
                    overage_qty, status, updated_at)
                VALUES (?, 'seat_active', TIMESTAMP '2026-12-01 00:00:00', 700, 500, 200, 'OPEN', CURRENT_TIMESTAMP)
                """, tenantId);
        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId + "/seats"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seats\":650,\"effectiveMode\":\"IMMEDIATE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL120601"));
    }

    @Test
    void suiteRequiredUnitsMustBeCoveredOrAddon() throws Exception {
        String missing = """
                {"tenantId":"tnt_life_suite_missing","planCode":"BASIC","seats":50,
                 "requiredUnits":["P2-18"],"idempotencyKey":"idem-suite-missing"}
                """;
        mockMvc.perform(admin(post("/api/admin/billing/subscriptions"))
                        .header("Idempotency-Key", "idem-suite-missing")
                        .contentType(MediaType.APPLICATION_JSON).content(missing))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FL110601"));

        String addon = """
                {"tenantId":"tnt_life_suite_addon","planCode":"BASIC","seats":50,
                 "requiredUnits":["P1-9"],"idempotencyKey":"idem-suite-addon"}
                """;
        String response = mockMvc.perform(admin(post("/api/admin/billing/subscriptions"))
                        .header("Idempotency-Key", "idem-suite-addon")
                        .contentType(MediaType.APPLICATION_JSON).content(addon))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String subscriptionId = MAPPER.readTree(response).path("data").path("subscriptionId").asText();
        assertEquals(1, count("""
                SELECT COUNT(*) FROM subscription_item
                WHERE subscription_id = ? AND item_type = 'UNIT' AND item_code = 'P1-9'
                """, subscriptionId));
        JsonNode data = MAPPER.readTree(response).path("data");
        assertEquals(true, data.path("units").toString().contains("P1-9"));
    }

    @Test
    void suspendResumeCancelAndRenew() throws Exception {
        String tenantId = "tnt_life_state";
        String subscriptionId = create(tenantId, "BASIC", 50, 14, "idem-state-1");

        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId + "/suspend"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FL120101"));

        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId + "/suspend"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"试用违规\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUSPENDED"));

        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId + "/resume")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        activate(subscriptionId);
        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId + "/renew")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId + "/cancel"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"合同终止\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.cancelAtPeriodEnd").value(true));
    }

    private String create(String tenantId, String plan, int seats, Integer trialDays,
                          String idempotencyKey) throws Exception {
        String trial = trialDays == null ? "" : ",\"trialDays\":" + trialDays;
        String body = """
                {"tenantId":"%s","planCode":"%s","seats":%d%s,"idempotencyKey":"%s"}
                """.formatted(tenantId, plan, seats, trial, idempotencyKey);
        String response = mockMvc.perform(admin(post("/api/admin/billing/subscriptions"))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response).path("data").path("subscriptionId").asText();
    }

    private void activate(String subscriptionId) throws Exception {
        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId + "/activate"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"转正\"}"))
                .andExpect(status().isOk());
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
