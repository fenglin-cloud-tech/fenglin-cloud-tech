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

import static com.fenglin.cloud.fin.FinArapTestSupport.allocationBody;
import static com.fenglin.cloud.fin.FinArapTestSupport.apInvoiceBody;
import static com.fenglin.cloud.fin.FinArapTestSupport.arInvoiceBody;
import static com.fenglin.cloud.fin.FinArapTestSupport.paymentBody;
import static com.fenglin.cloud.fin.FinArapTestSupport.receiptBody;
import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 端到端冒烟：销售发票 → 收款 → 凭证；采购发票 → 付款 → 凭证。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_arap_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinArapSmokeTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void salesInvoiceToReceiptAndVoucher() throws Exception {
        JsonNode invoice = json(as(post("/api/fin/ar/invoices"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(arInvoiceBody("tnt_demo_bp_CUST-002", "2026-12-12", "2027-01-11",
                        30000, 0.13)), 200);
        String invoiceId = invoice.path("data").path("id").asText();
        JsonNode issued = json(as(post("/api/fin/ar/invoices/" + invoiceId + "/issue"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        String revenueVoucher = issued.path("data").path("voucherNo").asText();

        JsonNode receipt = json(as(post("/api/fin/ar/receipts"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(receiptBody("tnt_demo_bp_CUST-002", "2026-12-16", 33900)), 200);
        String receiptId = receipt.path("data").path("id").asText();
        JsonNode confirmed = json(as(post("/api/fin/ar/receipts/" + receiptId + "/confirm"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        String receiptVoucher = confirmed.path("data").path("voucherNo").asText();
        json(as(post("/api/fin/ar/receipts/" + receiptId + "/allocations"), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(allocationBody(invoiceId, 33900)), 200);

        assertTrue(revenueVoucher.startsWith("记-202612-"));
        assertTrue(receiptVoucher.startsWith("记-202612-"));
        assertEquals(0, balance("SELECT COUNT(*) FROM fin_voucher v WHERE v.source IN"
                + " ('AR_INVOICE', 'AR_RECEIPT') AND v.tenant_id = 'tnt_demo'"
                + " AND v.total_debit <> v.total_credit"));
        assertEquals(33900.0, voucherTotal(revenueVoucher), 0.0001);
        assertEquals(33900.0, voucherTotal(receiptVoucher), 0.0001);
    }

    @Test
    void purchaseInvoiceToPaymentAndVoucher() throws Exception {
        JsonNode invoice = json(as(post("/api/fin/ap/invoices"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(apInvoiceBody("tnt_demo_bp_SUP-002", "2026-12-12", "2027-01-11",
                        12000, 0.13, "EXPENSE", "EXP202612120001", "660204")), 200);
        String invoiceId = invoice.path("data").path("id").asText();
        JsonNode registered = json(as(post("/api/fin/ap/invoices/" + invoiceId + "/register"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        String invoiceVoucher = registered.path("data").path("voucherNo").asText();

        JsonNode payment = json(as(post("/api/fin/ap/payments"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(paymentBody("tnt_demo_bp_SUP-002", "2026-12-16", 13560, "NORMAL")), 200);
        String paymentId = payment.path("data").path("id").asText();
        JsonNode confirmed = json(as(post("/api/fin/ap/payments/" + paymentId + "/confirm"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        String paymentVoucher = confirmed.path("data").path("voucherNo").asText();
        json(as(post("/api/fin/ap/payments/" + paymentId + "/allocations"), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(allocationBody(invoiceId, 13560)), 200);

        assertTrue(invoiceVoucher.startsWith("记-202612-"));
        assertTrue(paymentVoucher.startsWith("记-202612-"));
        assertEquals(0, balance("SELECT COUNT(*) FROM fin_voucher v WHERE v.source IN"
                + " ('AP_INVOICE', 'AP_PAYMENT') AND v.tenant_id = 'tnt_demo'"
                + " AND v.total_debit <> v.total_credit"));
        assertEquals(13560.0, voucherTotal(invoiceVoucher), 0.0001);
        assertEquals(13560.0, voucherTotal(paymentVoucher), 0.0001);
    }

    private int balance(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }

    private double voucherTotal(String voucherNo) {
        BigDecimal total = jdbc.queryForObject("""
                SELECT total_debit FROM fin_voucher WHERE tenant_id = 'tnt_demo' AND voucher_no = ?
                """, BigDecimal.class, voucherNo);
        return total == null ? 0 : total.doubleValue();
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
