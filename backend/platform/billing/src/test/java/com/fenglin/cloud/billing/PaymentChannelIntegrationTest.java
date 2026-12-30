package com.fenglin.cloud.billing;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fenglin.cloud.billing.service.payment.AlipayChannel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 支付渠道：沙箱下单 → 回调验签 → 收款登记 → 重复回调幂等 → 对账；
 * 未配置渠道降级线下登记；验签失败与金额不一致被拒绝。
 */
@SpringBootTest(properties = {
        "fl.billing.scheduler-enabled=false",
        "fl.billing.payment.channels.alipay.enabled=true",
        "fl.billing.payment.channels.alipay.sign-key=test-alipay-secret",
        "fl.audit.base-url=",
        "fl.events.transport=logging"
})
@AutoConfigureMockMvc
class PaymentChannelIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AlipayChannel alipayChannel;

    @Test
    void sandboxCallbackRegistersPaymentAndReconciles() throws Exception {
        String tenantId = "tnt_pay_sandbox";
        String billId = createIssuedBill(tenantId, "idem-pay-bill");

        JsonNode order = postJson("/api/admin/billing/bills/" + billId + "/payment-orders",
                "pay-order-0001", """
                        {"channel":"ALIPAY","subject":"订阅账单"}
                        """);
        assertEquals("SANDBOX", order.path("data").path("mode").asText());
        assertEquals("CREATED", order.path("data").path("status").asText());
        String orderId = order.path("data").path("orderId").asText();
        String amount = order.path("data").path("amount").asText();

        String timestamp = Long.toString(Instant.now().getEpochSecond());
        String body = callbackBody(orderId, amount, "sbx-" + orderId);
        mockMvc.perform(post("/api/billing/payments/callback/ALIPAY")
                        .header("X-FL-Timestamp", timestamp)
                        .header("X-FL-Signature", alipayChannel.sign(timestamp, body))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PROCESSED"));

        mockMvc.perform(admin(get("/api/admin/billing/payment-orders/" + orderId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"));
        mockMvc.perform(admin(get("/api/admin/billing/bills/" + billId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"));

        // 重复回调（同渠道回调号）幂等忽略
        String replayTimestamp = Long.toString(Instant.now().getEpochSecond());
        String replayBody = callbackBody(orderId, amount, "sbx-" + orderId);
        mockMvc.perform(post("/api/billing/payments/callback/ALIPAY")
                        .header("X-FL-Timestamp", replayTimestamp)
                        .header("X-FL-Signature", alipayChannel.sign(replayTimestamp, replayBody))
                        .contentType(MediaType.APPLICATION_JSON).content(replayBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DUPLICATE"));

        // 对账：沙箱渠道流水与本地收款一致
        mockMvc.perform(admin(post("/api/admin/billing/payments/reconcile"))
                        .param("channel", "ALIPAY")
                        .param("date", LocalDate.now().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("BALANCED"))
                .andExpect(jsonPath("$.data.matchedCount").value(
                        Matchers.greaterThanOrEqualTo(1)));
    }

    @Test
    void invalidSignatureAndAmountMismatchAreRejected() throws Exception {
        String tenantId = "tnt_pay_reject";
        String billId = createIssuedBill(tenantId, "idem-pay-reject");
        String orderId = postJson("/api/admin/billing/bills/" + billId + "/payment-orders",
                "pay-order-bad-sign", """
                        {"channel":"ALIPAY"}
                        """).path("data").path("orderId").asText();

        String timestamp = Long.toString(Instant.now().getEpochSecond());
        String body = callbackBody(orderId, "1.0000", "sbx-bad-sign");
        mockMvc.perform(post("/api/billing/payments/callback/ALIPAY")
                        .header("X-FL-Timestamp", timestamp)
                        .header("X-FL-Signature", "deadbeef")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL120301"));

        // 合法签名但金额与支付单不一致 → 拒绝且不登记收款
        String mismatch = callbackBody(orderId, "1.0000", "sbx-amount-mismatch");
        mockMvc.perform(post("/api/billing/payments/callback/ALIPAY")
                        .header("X-FL-Timestamp", timestamp)
                        .header("X-FL-Signature", alipayChannel.sign(timestamp, mismatch))
                        .contentType(MediaType.APPLICATION_JSON).content(mismatch))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FL120101"));
        mockMvc.perform(admin(get("/api/admin/billing/payment-orders/" + orderId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CREATED"));
    }

    @Test
    void unconfiguredChannelDegradesToOfflineRegistration() throws Exception {
        String tenantId = "tnt_pay_offline";
        String billId = createIssuedBill(tenantId, "idem-pay-offline");
        JsonNode order = postJson("/api/admin/billing/bills/" + billId + "/payment-orders",
                "pay-order-offline", """
                        {"channel":"WECHAT"}
                        """);
        assertEquals("OFFLINE", order.path("data").path("mode").asText());
        assertEquals("OFFLINE_PENDING", order.path("data").path("status").asText());
        assertNotNull(order.path("data").path("instruction").asText());
        assertEquals(0, order.path("data").path("payUrl").asText("").length());

        // 线下支付单不能被沙箱模拟为已支付
        mockMvc.perform(admin(post("/api/admin/billing/payment-orders/"
                        + order.path("data").path("orderId").asText() + "/sandbox-pay")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL120703"));
    }

    @Test
    void sandboxPayShortcutMarksBillPaid() throws Exception {
        String tenantId = "tnt_pay_shortcut";
        String billId = createIssuedBill(tenantId, "idem-pay-shortcut");
        String orderId = postJson("/api/admin/billing/bills/" + billId + "/payment-orders",
                "pay-order-shortcut", """
                        {"channel":"ALIPAY","amount":"100.0000"}
                        """).path("data").path("orderId").asText();
        mockMvc.perform(admin(post("/api/admin/billing/payment-orders/" + orderId
                        + "/sandbox-pay")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PROCESSED"));
        mockMvc.perform(admin(get("/api/admin/billing/bills/" + billId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PARTIALLY_PAID"));
    }

    private String callbackBody(String orderId, String amount, String callbackId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("callbackId", callbackId);
        payload.put("orderId", orderId);
        payload.put("transactionId", "SBX" + orderId);
        payload.put("amount", amount);
        payload.put("status", "SUCCESS");
        payload.put("paidAt", Instant.now().toString());
        try {
            return MAPPER.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private String createIssuedBill(String tenantId, String idempotencyKey) throws Exception {
        String response = mockMvc.perform(admin(post("/api/admin/billing/subscriptions"))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenantId":"%s","planCode":"BASIC","trialDays":1,"seats":50,
                                 "idempotencyKey":"%s"}
                                """.formatted(tenantId, idempotencyKey)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String subscriptionId = MAPPER.readTree(response).path("data").path("subscriptionId")
                .asText();
        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId
                        + "/activate"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"试用转正\"}"))
                .andExpect(status().isOk());
        JsonNode bills = getJson("/api/admin/billing/tenants/" + tenantId + "/bills");
        String billId = bills.path("data").path("items").get(0).path("billId").asText();
        mockMvc.perform(admin(post("/api/admin/billing/bills/" + billId + "/issue")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ISSUED"));
        return billId;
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
}
