package com.fenglin.cloud.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 金税开票适配（沙箱税控）：申请 → 税控开具/票号回填 → 红冲 → 红字票抵消蓝票。
 */
@SpringBootTest(properties = {
        "fl.billing.scheduler-enabled=false",
        "fl.billing.tax.provider=SANDBOX",
        "fl.audit.base-url=",
        "fl.events.transport=logging"
})
@AutoConfigureMockMvc
class TaxInvoiceIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void submitBackfillsInvoiceNoAndRedFlushCreatesNegativeInvoice() throws Exception {
        String tenantId = "tnt_tax_sandbox";
        String billId = createIssuedBill(tenantId, "idem-tax-bill");

        JsonNode applied = postJson("/api/admin/billing/bills/" + billId + "/invoices", """
                {"invoiceType":"VAT_NORMAL","title":"示范科技有限公司",
                 "taxNo":"91310000MA1K000000","amount":"100.0000","taxAmount":"6.0000",
                 "remark":"订阅费"}
                """);
        String invoiceId = applied.path("data").path("invoiceId").asText();
        assertTrue("APPLIED".equals(applied.path("data").path("status").asText()));

        JsonNode issued = postJson("/api/admin/billing/invoices/" + invoiceId + "/submit",
                "{\"remark\":\"税控开具\"}");
        String invoiceNo = issued.path("data").path("invoiceNo").asText();
        assertTrue(invoiceNo.startsWith("SBX"));
        assertNotNull(issued.path("data").path("invoiceCode").asText(null));
        assertTrue("SANDBOX".equals(issued.path("data").path("source").asText()));
        assertTrue("ISSUED".equals(issued.path("data").path("status").asText()));

        // 重复提交已开具发票 → 回放同一结果，不重复出票
        JsonNode replay = postJson("/api/admin/billing/invoices/" + invoiceId + "/submit", "{}");
        assertTrue(invoiceNo.equals(replay.path("data").path("invoiceNo").asText()));

        JsonNode red = postJson("/api/admin/billing/invoices/" + invoiceId + "/red-flush",
                "{\"reason\":\"客户退订\"}");
        assertTrue(red.path("data").path("invoiceNo").asText().startsWith("HC"));
        assertTrue("-106.0000".equals(red.path("data").path("totalAmount").asText()));
        assertTrue(invoiceId.equals(red.path("data").path("redFlushOf").asText()));

        mockMvc.perform(admin(get("/api/admin/billing/bills/" + billId + "/invoices")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].invoiceId").value(invoiceId))
                .andExpect(jsonPath("$.data[0].status").value("RED_FLUSHED"))
                .andExpect(jsonPath("$.data[1].redFlushOf").value(invoiceId))
                .andExpect(jsonPath("$.data.length()").value(2));

        // 已红冲发票不可再次开具或红冲
        mockMvc.perform(admin(post("/api/admin/billing/invoices/" + invoiceId + "/submit"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FL120203"));
        mockMvc.perform(admin(post("/api/admin/billing/invoices/" + invoiceId + "/red-flush"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FL120203"));

        // 红冲后释放额度，可重新开票
        postJson("/api/admin/billing/bills/" + billId + "/invoices", """
                {"invoiceType":"VAT_NORMAL","title":"示范科技有限公司",
                 "amount":"100.0000","taxAmount":"6.0000"}
                """);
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
                .andExpect(status().isOk());
        return billId;
    }

    private JsonNode getJson(String path) throws Exception {
        String response = mockMvc.perform(admin(get(path)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response);
    }

    private JsonNode postJson(String path, String body) throws Exception {
        String response = mockMvc.perform(admin(post(path))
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
