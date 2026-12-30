package com.fenglin.cloud.fin;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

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

import static com.fenglin.cloud.fin.FinArapTestSupport.allocationBody;
import static com.fenglin.cloud.fin.FinArapTestSupport.apInvoiceBody;
import static com.fenglin.cloud.fin.FinArapTestSupport.paymentBody;
import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 应付与结算：采购发票 → 付款 → 核销 → 凭证，含预付款结转与账龄。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_arap_ap;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinArapPayableFlowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void purchaseInvoiceToPaymentToVoucherFlow() throws Exception {
        JsonNode created = json(as(post("/api/fin/ap/invoices"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(apInvoiceBody("tnt_demo_bp_SUP-001", "2026-12-10", "2027-01-09",
                        5000, 0.13, "MANUAL", null, "660204")), 200);
        String invoiceId = created.path("data").path("id").asText();
        String invoiceNo = created.path("data").path("invoiceNo").asText();
        assertEquals("DRAFT", created.path("data").path("status").asText());
        assertEquals(5650.0, created.path("data").path("totalAmount").asDouble(), 0.0001);

        JsonNode registered = json(as(post("/api/fin/ap/invoices/" + invoiceId + "/register"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals("REGISTERED", registered.path("data").path("status").asText());
        String invoiceVoucherId = registered.path("data").path("voucherId").asText();
        assertVoucherBalanced(invoiceVoucherId, 5650.0);
        assertEquals(List.of("660204", "2221", "2202"), voucherAccounts(invoiceVoucherId));
        assertEquals(1, eventCount(FinTopics.AP_INVOICE_REGISTERED, invoiceNo));

        JsonNode payment = json(as(post("/api/fin/ap/payments"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(paymentBody("tnt_demo_bp_SUP-001", "2026-12-15", 5650, "NORMAL")), 200);
        String paymentId = payment.path("data").path("id").asText();
        String paymentNo = payment.path("data").path("paymentNo").asText();
        assertEquals("DRAFT", payment.path("data").path("status").asText());

        JsonNode confirmed = json(as(post("/api/fin/ap/payments/" + paymentId + "/confirm"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals("CONFIRMED", confirmed.path("data").path("status").asText());
        String paymentVoucherId = confirmed.path("data").path("voucherId").asText();
        assertVoucherBalanced(paymentVoucherId, 5650.0);
        assertEquals(List.of("2202", "1002"), voucherAccounts(paymentVoucherId));
        assertEquals(1, eventCount(FinTopics.AP_PAYMENT_COMPLETED, paymentNo));

        JsonNode allocated = json(as(post("/api/fin/ap/payments/" + paymentId + "/allocations"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(allocationBody(invoiceId, 5650)), 200);
        assertEquals("ALLOCATED", allocated.path("data").path("status").asText());

        JsonNode invoice = json(as(get("/api/fin/ap/invoices/" + invoiceId), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals("SETTLED", invoice.path("data").path("status").asText());
        assertEquals(0.0, invoice.path("data").path("outstandingAmount").asDouble(), 0.0001);
    }

    @Test
    void prepaymentAllocationCreatesOffsetVoucher() throws Exception {
        JsonNode invoice = json(as(post("/api/fin/ap/invoices"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(apInvoiceBody("tnt_demo_bp_SUP-002", "2026-12-09", "2027-01-08",
                        1000, 0, "MANUAL", null, "660204")), 200);
        String invoiceId = invoice.path("data").path("id").asText();
        json(as(post("/api/fin/ap/invoices/" + invoiceId + "/register"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS), 200);

        JsonNode payment = json(as(post("/api/fin/ap/payments"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(paymentBody("tnt_demo_bp_SUP-002", "2026-12-12", 1000, "PREPAYMENT")),
                200);
        String paymentId = payment.path("data").path("id").asText();
        JsonNode confirmed = json(as(post("/api/fin/ap/payments/" + paymentId + "/confirm"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        String prepayVoucherId = confirmed.path("data").path("voucherId").asText();
        assertVoucherBalanced(prepayVoucherId, 1000.0);
        assertEquals(List.of("1123", "1002"), voucherAccounts(prepayVoucherId));

        JsonNode allocated = json(as(post("/api/fin/ap/payments/" + paymentId + "/allocations"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(allocationBody(invoiceId, 1000)), 200);
        JsonNode allocation = allocated.path("data").path("allocations").get(0);
        String offsetVoucherId = allocation.path("offsetVoucherId").asText();
        assertFalse(offsetVoucherId.isBlank());
        assertVoucherBalanced(offsetVoucherId, 1000.0);
        assertEquals(List.of("2202", "1123"), voucherAccounts(offsetVoucherId));

        JsonNode invoiceDetail = json(as(get("/api/fin/ap/invoices/" + invoiceId), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals("SETTLED", invoiceDetail.path("data").path("status").asText());
    }

    @Test
    void purchaseInvoiceStatusMachineAndPaymentSingleConfirm() throws Exception {
        JsonNode invoice = json(as(post("/api/fin/ap/invoices"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(apInvoiceBody("tnt_demo_bp_SUP-003", "2026-12-09", "2027-01-08",
                        500, 0, "CONTRACT", "CTR-2026-077", "1403")), 200);
        String invoiceId = invoice.path("data").path("id").asText();
        json(as(post("/api/fin/ap/invoices/" + invoiceId + "/register"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS), 200);
        mockMvc.perform(as(post("/api/fin/ap/invoices/" + invoiceId + "/register"), "tnt_demo",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isConflict());
        mockMvc.perform(as(post("/api/fin/ap/invoices/" + invoiceId + "/cancel"), "tnt_demo",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isConflict());

        JsonNode payment = json(as(post("/api/fin/ap/payments"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(paymentBody("tnt_demo_bp_SUP-003", "2026-12-12", 500, "NORMAL")), 200);
        String paymentId = payment.path("data").path("id").asText();
        json(as(post("/api/fin/ap/payments/" + paymentId + "/confirm"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS), 200);
        mockMvc.perform(as(post("/api/fin/ap/payments/" + paymentId + "/confirm"), "tnt_demo",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isConflict());
    }

    @Test
    void payableAgingCoversAllBucketsAndBalances() throws Exception {
        JsonNode aging = json(as(get("/api/fin/ap/aging?asOf=2026-12-31"), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals("AP", aging.path("data").path("direction").asText());
        assertEquals(5, aging.path("data").path("buckets").size());
        BigDecimal total = BigDecimal.ZERO;
        for (JsonNode bucket : aging.path("data").path("buckets")) {
            total = total.add(bucket.path("amount").decimalValue());
        }
        assertEquals(aging.path("data").path("totalOutstanding").decimalValue(), total);
        assertTrue(aging.path("data").path("totalOutstanding").decimalValue()
                .compareTo(BigDecimal.ZERO) > 0);
        assertTrue(aging.path("data").path("partners").size() >= 3);
    }

    private void assertVoucherBalanced(String voucherId, double expected) {
        var totals = jdbc.queryForMap("""
                SELECT total_debit, total_credit FROM fin_voucher WHERE id = ?
                """, voucherId);
        assertEquals(expected, ((BigDecimal) totals.get("total_debit")).doubleValue(), 0.0001);
        assertEquals(expected, ((BigDecimal) totals.get("total_credit")).doubleValue(), 0.0001);
        var line = jdbc.queryForMap("""
                SELECT COALESCE(SUM(debit_amount), 0) debit, COALESCE(SUM(credit_amount), 0) credit
                FROM fin_voucher_line WHERE voucher_id = ?
                """, voucherId);
        assertEquals(((BigDecimal) line.get("debit")).doubleValue(),
                ((BigDecimal) line.get("credit")).doubleValue(), 0.0001);
    }

    private List<String> voucherAccounts(String voucherId) {
        return jdbc.queryForList("""
                SELECT account_code FROM fin_voucher_line WHERE voucher_id = ? ORDER BY line_no
                """, String.class, voucherId);
    }

    private int eventCount(String topic, String keyword) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?
                """, Integer.class, topic, "%" + keyword + "%");
        return count == null ? 0 : count;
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
