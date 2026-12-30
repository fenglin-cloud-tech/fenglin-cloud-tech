package com.fenglin.cloud.fin;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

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

import com.fenglin.cloud.fin.event.FinTopics;

import static com.fenglin.cloud.fin.FinBudgetTaxTestSupport.paymentBody;
import static com.fenglin.cloud.fin.FinBudgetTaxTestSupport.summaryBody;
import static com.fenglin.cloud.fin.FinBudgetTaxTestSupport.taxInvoiceBody;
import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.MANAGER;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 税务与发票：税率税码、发票登记与查验、增值税汇总与申报、缴款凭证与税务台账。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_tax_flow;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinTaxFlowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void taxRateAndInvoiceVerificationAreRegistered() throws Exception {
        json(as(post("/api/fin/tax/rates"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"code":"VAT-TEST","name":"测试税率 13%","taxType":"VAT","rate":0.13,
                         "scope":"BOTH","status":"ACTIVE","effectiveFrom":"2026-01-01"}
                        """), 200);
        mockMvc.perform(as(post("/api/fin/tax/rates"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"VAT-TEST","name":"重复税率","taxType":"VAT","rate":0.13}
                                """))
                .andExpect(status().isConflict());

        JsonNode invoice = json(as(post("/api/fin/tax/invoices"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(taxInvoiceBody("OUTPUT", "SX-TEST-202610-0001", "2026-10-08",
                        "集成测试客户", "VAT13", 10000)), 200);
        String invoiceId = invoice.path("data").path("id").asText();
        assertEquals(1300.0, invoice.path("data").path("taxAmount").asDouble(), 0.0001);
        assertEquals("PENDING", invoice.path("data").path("verificationStatus").asText());
        assertEquals("2026-10", invoice.path("data").path("periodNo").asText());

        JsonNode verified = json(as(post("/api/fin/tax/invoices/" + invoiceId + "/verify"),
                "tnt_demo", MANAGER, ALL_PERMISSIONS), 200);
        assertEquals("PASS", verified.path("data").path("result").asText());
        mockMvc.perform(as(post("/api/fin/tax/invoices/" + invoiceId + "/verify"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS))
                .andExpect(status().isConflict());

        JsonNode page = json(as(get("/api/fin/tax/invoices?direction=OUTPUT&period=2026-10"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals(1, page.path("data").path("total").asInt());
        assertEquals(1300.0, page.path("data").path("outputTax").asDouble(), 0.0001);
        assertEquals("VERIFIED",
                page.path("data").path("items").get(0).path("verificationStatus").asText());
    }

    @Test
    void summaryFilingAndPaymentsGenerateVouchersAndLedger() throws Exception {
        json(as(post("/api/fin/tax/invoices"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(taxInvoiceBody("OUTPUT", "SX-TEST-202609-0001", "2026-09-08",
                        "集成测试客户", "VAT13", 10000)), 200);
        json(as(post("/api/fin/tax/invoices"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(taxInvoiceBody("INPUT", "JX-TEST-202609-0001", "2026-09-12",
                        "集成测试供应商", "VAT13", 4000)), 200);

        JsonNode generated = json(as(post("/api/fin/tax/summaries"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(summaryBody("2026-09", 10000)), 200);
        String summaryId = generated.path("data").path("id").asText();
        assertEquals(1300.0, generated.path("data").path("outputTax").asDouble(), 0.0001);
        assertEquals(520.0, generated.path("data").path("inputTax").asDouble(), 0.0001);
        assertEquals(780.0, generated.path("data").path("vatPayable").asDouble(), 0.0001);
        assertEquals(93.6, generated.path("data").path("surtaxAmount").asDouble(), 0.0001);
        assertEquals(2500.0, generated.path("data").path("citAmount").asDouble(), 0.0001);
        assertEquals(3373.6, generated.path("data").path("totalPayable").asDouble(), 0.0001);
        assertEquals("CALCULATED", generated.path("data").path("status").asText());

        JsonNode filed = json(as(post("/api/fin/tax/summaries/" + summaryId + "/file"),
                "tnt_demo", MANAGER, ALL_PERMISSIONS), 200);
        String accrualVoucher = filed.path("data").path("voucherNo").asText();
        assertEquals("FILED", filed.path("data").path("status").asText());
        assertTrue(accrualVoucher.startsWith("记-202609-"));
        assertEquals(2593.6, voucherTotal(accrualVoucher), 0.0001);
        assertEquals(1, count("SELECT COUNT(*) FROM fin_voucher_line"
                + " WHERE tenant_id = 'tnt_demo' AND account_code = '6403' AND debit_amount = 93.6"));
        mockMvc.perform(as(post("/api/fin/tax/summaries/" + summaryId + "/file"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS))
                .andExpect(status().isConflict());
        assertEquals(1, count("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                FinTopics.TAX_FILED));

        JsonNode vatPayment = json(as(post("/api/fin/tax/payments"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(paymentBody(summaryId, "VAT", 780, "2026-10-10")), 200);
        String vatPaymentId = vatPayment.path("data").path("id").asText();
        JsonNode vatConfirmed = json(as(post("/api/fin/tax/payments/" + vatPaymentId + "/confirm"),
                "tnt_demo", MANAGER, ALL_PERMISSIONS), 200);
        assertEquals(780.0, voucherTotal(vatConfirmed.path("data").path("voucherNo").asText()),
                0.0001);
        JsonNode partial = json(as(get("/api/fin/tax/summaries/" + summaryId), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals("PARTIALLY_PAID", partial.path("data").path("status").asText());
        assertEquals(780.0, partial.path("data").path("paidAmount").asDouble(), 0.0001);

        for (String[] payment : new String[][]{{"SURTAX", "93.6"}, {"CIT", "2500"}}) {
            JsonNode created = json(as(post("/api/fin/tax/payments"), "tnt_demo", ACCOUNTANT,
                    ALL_PERMISSIONS)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(paymentBody(summaryId, payment[0],
                            Double.parseDouble(payment[1]), "2026-10-12")), 200);
            json(as(post("/api/fin/tax/payments/" + created.path("data").path("id").asText()
                            + "/confirm"), "tnt_demo", MANAGER, ALL_PERMISSIONS), 200);
        }
        JsonNode paid = json(as(get("/api/fin/tax/summaries/" + summaryId), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals("PAID", paid.path("data").path("status").asText());
        assertEquals(3373.6, paid.path("data").path("paidAmount").asDouble(), 0.0001);

        JsonNode ledger = json(as(get("/api/fin/tax/ledger?period=2026-09"), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals(6, ledger.path("data").path("itemCount").asInt());
        assertEquals(0.0, ledger.path("data").path("balances").path("VAT").asDouble(), 0.0001);
        assertEquals(0.0, ledger.path("data").path("balances").path("SURTAX").asDouble(), 0.0001);
        assertEquals(0.0, ledger.path("data").path("balances").path("CIT").asDouble(), 0.0001);
    }

    private double voucherTotal(String voucherNo) {
        BigDecimal total = jdbc.queryForObject("""
                SELECT total_debit FROM fin_voucher WHERE tenant_id = 'tnt_demo' AND voucher_no = ?
                """, BigDecimal.class, voucherNo);
        return total == null ? 0 : total.doubleValue();
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private JsonNode json(MockHttpServletRequestBuilder builder, int expectedStatus)
            throws Exception {
        String body = mockMvc.perform(builder)
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(body);
    }
}
