package com.fenglin.cloud.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 计费主链路：试用开通 → 转正出账 → 出具 → 分次收款 → 开票 → 幂等回放。
 */
@SpringBootTest(properties = {
        "fl.billing.scheduler-enabled=false",
        "fl.audit.base-url=",
        "fl.events.transport=logging"
})
@AutoConfigureMockMvc
class BillingApiIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void trialToPaidWithInvoice() throws Exception {
        String tenantId = "tnt_bill_acme";
        String create = """
                {"tenantId":"%s","planCode":"BASIC","trialDays":14,"seats":50,
                 "suites":["MFG_DISCRETE"],"requiredUnits":["P0-1","P0-2"],
                 "idempotencyKey":"idem-create-acme"}
                """.formatted(tenantId);

        String response = mockMvc.perform(admin(post("/api/admin/billing/subscriptions"))
                        .header("Idempotency-Key", "idem-create-acme")
                        .contentType(MediaType.APPLICATION_JSON).content(create))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("TRIAL"))
                .andExpect(jsonPath("$.data.planCode").value("BASIC"))
                .andExpect(jsonPath("$.data.units").isArray())
                .andReturn().getResponse().getContentAsString();
        String subscriptionId = MAPPER.readTree(response).path("data").path("subscriptionId").asText();
        assertNotNull(subscriptionId);
        assertEquals(0, count("SELECT COUNT(*) FROM bill WHERE tenant_id = ?", tenantId));

        // 同键同请求回放，不重复创建
        mockMvc.perform(admin(post("/api/admin/billing/subscriptions"))
                        .header("Idempotency-Key", "idem-create-acme")
                        .contentType(MediaType.APPLICATION_JSON).content(create))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.subscriptionId").value(subscriptionId));
        assertEquals(1, count("SELECT COUNT(*) FROM subscription WHERE tenant_id = ?", tenantId));

        // 同键不同请求 → FL120801
        String changed = create.replace("\"seats\":50", "\"seats\":60");
        mockMvc.perform(admin(post("/api/admin/billing/subscriptions"))
                        .header("Idempotency-Key", "idem-create-acme")
                        .contentType(MediaType.APPLICATION_JSON).content(changed))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL120801"));

        // 试用期不生成账单；转正生成首期草稿账单
        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId + "/activate"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"试用转正\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
        assertEquals(1, count("SELECT COUNT(*) FROM bill WHERE tenant_id = ?", tenantId));

        String billId = jdbc.queryForObject(
                "SELECT bill_id FROM bill WHERE tenant_id = ?", String.class, tenantId);
        // BASIC 19800 + 6% 税 = 20988.0000
        mockMvc.perform(admin(get("/api/admin/billing/bills/" + billId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.totalAmount").value("20988.0000"));

        mockMvc.perform(admin(post("/api/admin/billing/bills/" + billId + "/issue")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ISSUED"));

        // 重复出具 → FL120202
        mockMvc.perform(admin(post("/api/admin/billing/bills/" + billId + "/issue")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL120202"));

        mockMvc.perform(admin(post("/api/admin/billing/bills/" + billId + "/payments"))
                        .header("Idempotency-Key", "pay-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":"10494.0000","method":"BANK_TRANSFER",
                                 "referenceNo":"BANK-2026-0001","paidAt":"2026-12-21T02:00:00Z"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        mockMvc.perform(admin(get("/api/admin/billing/bills/" + billId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PARTIALLY_PAID"));

        mockMvc.perform(admin(post("/api/admin/billing/bills/" + billId + "/payments"))
                        .header("Idempotency-Key", "pay-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":"10494.0000","method":"BANK_TRANSFER",
                                 "referenceNo":"BANK-2026-0002","paidAt":"2026-12-22T02:00:00Z"}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(admin(get("/api/admin/billing/bills/" + billId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.paidAmount").value("20988.0000"));

        // 重复流水号 → FL120801
        mockMvc.perform(admin(post("/api/admin/billing/bills/" + billId + "/payments"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":"1.0000","method":"BANK_TRANSFER",
                                 "referenceNo":"BANK-2026-0001","paidAt":"2026-12-22T02:00:00Z"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL120801"));

        mockMvc.perform(admin(post("/api/admin/billing/bills/" + billId + "/invoices"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"invoiceType":"VAT_SPECIAL","title":"示范科技有限公司",
                                 "taxNo":"91310000TEST0001","amount":"20988.0000","taxAmount":"0.0000"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPLIED"));
        String invoiceId = jdbc.queryForObject(
                "SELECT invoice_id FROM billing_invoice WHERE bill_id = ?", String.class, billId);

        // 开票金额超过未开票金额 → FL120203
        mockMvc.perform(admin(post("/api/admin/billing/bills/" + billId + "/invoices"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"invoiceType":"VAT_NORMAL","title":"示范科技有限公司",
                                 "amount":"1.0000","taxAmount":"0.0000"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FL120203"));

        mockMvc.perform(admin(post("/api/admin/billing/invoices/" + invoiceId + "/issue"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"invoiceNo":"INV-2026-000001","issuedAt":"2026-12-23T02:00:00Z",
                                 "fileRef":"oss://billing/invoice/INV-2026-000001.pdf"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ISSUED"))
                .andExpect(jsonPath("$.data.invoiceNo").value("INV-2026-000001"));

        // 租户侧只读
        mockMvc.perform(get("/api/billing/subscription")
                        .header("X-FL-User", "tenantadmin").header("X-FL-Tenant", tenantId)
                        .header("X-FL-Roles", "TENANT_ADMIN").header("X-FL-Perms", "billing:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.planCode").value("BASIC"));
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
