package com.fenglin.cloud.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 比例折算 → 调整账单 → 收款结算；取消订阅 → 退款单状态机；幂等键回放。
 */
@SpringBootTest(properties = {
        "fl.billing.scheduler-enabled=false",
        "fl.audit.base-url=",
        "fl.events.transport=logging"
})
@AutoConfigureMockMvc
class ProrationRefundIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void prorationCreatesAdjustmentBillAndSettlesAfterPayment() throws Exception {
        String tenantId = "tnt_proration_upgrade";
        String subscriptionId = createSubscription(tenantId, "idem-proration-up", "BASIC", 50);

        // 即时升级：按剩余天数折算，生成正数调整账单
        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId + "/change"))
                        .header("Idempotency-Key", "idem-proration-change")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetPlanCode":"PRO","targetPlanVersion":1,"seats":500,
                                 "effectiveMode":"IMMEDIATE","reason":"业务扩张"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.planCode").value("PRO"));

        JsonNode adjustments = getJson("/api/admin/billing/tenants/" + tenantId + "/adjustments");
        assertEquals(1, adjustments.path("data").path("total").asInt());
        JsonNode adjustment = adjustments.path("data").path("items").get(0);
        String adjustmentId = adjustment.path("adjustmentId").asText();
        String billId = adjustment.path("billId").asText();
        assertEquals("PLAN_CHANGE", adjustment.path("adjustmentType").asText());
        assertEquals("DRAFT", adjustment.path("status").asText());
        assertTrue(new BigDecimal(adjustment.path("netAmount").asText()).signum() > 0);
        assertTrue(new BigDecimal(adjustment.path("creditAmount").asText()).signum() > 0);
        assertEquals(2, adjustment.path("lines").size());

        // 出具调整单 → 调整账单进入 ISSUED
        mockMvc.perform(admin(post("/api/admin/billing/adjustments/" + adjustmentId + "/issue"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ISSUED"));
        mockMvc.perform(admin(get("/api/admin/billing/bills/" + billId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ISSUED"));

        // 全额收款 → 调整单自动结算
        String netAmount = adjustment.path("netAmount").asText();
        mockMvc.perform(admin(post("/api/admin/billing/bills/" + billId + "/payments"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":"%s","method":"BANK_TRANSFER",
                                 "referenceNo":"BANK-%s","paidAt":"2026-12-20T08:00:00Z"}
                                """.formatted(netAmount, tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        mockMvc.perform(admin(get("/api/admin/billing/adjustments/" + adjustmentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SETTLED"));
    }

    @Test
    void manualAdjustmentIsIdempotentByKey() throws Exception {
        String tenantId = "tnt_proration_idem";
        String subscriptionId = createSubscription(tenantId, "idem-proration-idem", "BASIC", 50);
        String request = """
                {"adjustmentType":"PLAN_CHANGE","targetPlanCode":"PRO","targetPlanVersion":1,
                 "seats":120,"reason":"补充协议"}
                """;

        JsonNode first = postJson("/api/admin/billing/subscriptions/" + subscriptionId
                + "/adjustments", "adj-idem-0001", request);
        JsonNode second = postJson("/api/admin/billing/subscriptions/" + subscriptionId
                + "/adjustments", "adj-idem-0001", request);
        assertEquals(first.path("data").path("adjustmentId").asText(),
                second.path("data").path("adjustmentId").asText());
        assertEquals(1, count("SELECT COUNT(*) FROM billing_adjustment WHERE subscription_id = ?",
                subscriptionId));

        // 缺少幂等键 → FL120801
        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId
                        + "/adjustments"))
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL120801"));
    }

    @Test
    void cancellationCreatesRefundAndRunsStateMachine() throws Exception {
        String tenantId = "tnt_refund_cancel";
        String subscriptionId = createSubscription(tenantId, "idem-refund-cancel", "PRO", 500);

        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId + "/cancel"))
                        .header("Idempotency-Key", "idem-refund-cancel-op")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"项目终止\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        JsonNode adjustments = getJson("/api/admin/billing/tenants/" + tenantId + "/adjustments");
        JsonNode adjustment = adjustments.path("data").path("items").get(0);
        String adjustmentId = adjustment.path("adjustmentId").asText();
        assertEquals("CANCELLATION", adjustment.path("adjustmentType").asText());
        assertTrue(new BigDecimal(adjustment.path("netAmount").asText()).signum() < 0);

        JsonNode refunds = getJson("/api/admin/billing/tenants/" + tenantId + "/refunds");
        JsonNode refund = refunds.path("data").path("items").get(0);
        String refundId = refund.path("refundId").asText();
        assertEquals("REQUESTED", refund.path("status").asText());
        assertEquals(adjustmentId, refund.path("adjustmentId").asText());
        assertEquals(0, new BigDecimal(adjustment.path("netAmount").asText()).abs()
                .compareTo(new BigDecimal(refund.path("amount").asText())));

        mockMvc.perform(admin(post("/api/admin/billing/refunds/" + refundId + "/approve")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        // 退款付款必须登记流水号
        mockMvc.perform(admin(post("/api/admin/billing/refunds/" + refundId + "/pay"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FL120101"));

        mockMvc.perform(admin(post("/api/admin/billing/refunds/" + refundId + "/pay"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"referenceNo\":\"REFUND-2026-0001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.referenceNo").value("REFUND-2026-0001"));

        mockMvc.perform(admin(get("/api/admin/billing/adjustments/" + adjustmentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SETTLED"));

        // 已支付退款不允许驳回
        mockMvc.perform(admin(post("/api/admin/billing/refunds/" + refundId + "/reject"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"重复\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL120201"));
    }

    @Test
    void manualRefundCannotExceedPaidAmount() throws Exception {
        String tenantId = "tnt_refund_manual";
        String subscriptionId = createSubscription(tenantId, "idem-refund-manual", "BASIC", 50);
        String billId = jdbc.queryForObject(
                "SELECT bill_id FROM bill WHERE subscription_id = ? AND status = 'DRAFT'",
                String.class, subscriptionId);
        mockMvc.perform(admin(post("/api/admin/billing/bills/" + billId + "/issue")))
                .andExpect(status().isOk());
        String total = jdbc.queryForObject("SELECT total_amount FROM bill WHERE bill_id = ?",
                String.class, billId);

        mockMvc.perform(admin(post("/api/admin/billing/refunds"))
                        .param("subscriptionId", subscriptionId)
                        .param("billId", billId)
                        .header("Idempotency-Key", "refund-over-paid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":"%s","channel":"BANK_TRANSFER","reason":"超额退款"}
                                """.formatted(total)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FL120203"));
    }

    private String createSubscription(String tenantId, String idempotencyKey, String plan,
                                      int seats) throws Exception {
        String response = mockMvc.perform(admin(post("/api/admin/billing/subscriptions"))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenantId":"%s","planCode":"%s","trialDays":1,"seats":%d,
                                 "idempotencyKey":"%s"}
                                """.formatted(tenantId, plan, seats, idempotencyKey)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("TRIAL"))
                .andReturn().getResponse().getContentAsString();
        String subscriptionId = MAPPER.readTree(response).path("data").path("subscriptionId")
                .asText();
        // 试用转正：生成首期账单，比例折算从转正账期起算
        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId
                        + "/activate"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"试用转正\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
        return subscriptionId;
    }

    private JsonNode getJson(String path) throws Exception {
        String response = mockMvc.perform(admin(get(path)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response);
    }

    private JsonNode postJson(String path, String idempotencyKey, String body) throws Exception {
        String response = mockMvc.perform(admin(post(path))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response);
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
