package com.fenglin.cloud.fin;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.hamcrest.Matchers;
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
import static com.fenglin.cloud.fin.FinArapTestSupport.arContractInvoiceBody;
import static com.fenglin.cloud.fin.FinArapTestSupport.arInvoiceBody;
import static com.fenglin.cloud.fin.FinArapTestSupport.partnerBody;
import static com.fenglin.cloud.fin.FinArapTestSupport.receiptBody;
import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 应收与收入：销售发票 → 收款 → 核销 → 凭证，含信用额度、收入确认、账龄与催收。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_arap_ar;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinArapReceivableFlowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void salesInvoiceToReceiptToVoucherFlow() throws Exception {
        JsonNode created = json(as(post("/api/fin/ar/invoices"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(arInvoiceBody("tnt_demo_bp_CUST-001", "2026-12-10", "2027-01-09",
                        10000, 0.13)), 200);
        String invoiceId = created.path("data").path("id").asText();
        String invoiceNo = created.path("data").path("invoiceNo").asText();
        assertEquals("DRAFT", created.path("data").path("status").asText());
        assertEquals(11300.0, created.path("data").path("totalAmount").asDouble(), 0.0001);
        assertEquals("UNRECOGNIZED", created.path("data").path("revenueStatus").asText());

        JsonNode issued = json(as(post("/api/fin/ar/invoices/" + invoiceId + "/issue"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals("ISSUED", issued.path("data").path("status").asText());
        assertEquals("RECOGNIZED", issued.path("data").path("revenueStatus").asText());
        String revenueVoucherId = issued.path("data").path("voucherId").asText();
        assertFalse(revenueVoucherId.isBlank());
        assertVoucherBalanced(revenueVoucherId, 11300.0);
        List<String> revenueAccounts = voucherAccounts(revenueVoucherId);
        assertTrue(revenueAccounts.containsAll(List.of("1122", "6001", "2221")), revenueAccounts.toString());
        assertEquals(1, eventCount(FinTopics.AR_INVOICE_ISSUED, invoiceNo));

        JsonNode receipt = json(as(post("/api/fin/ar/receipts"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(receiptBody("tnt_demo_bp_CUST-001", "2026-12-15", 11300)), 200);
        String receiptId = receipt.path("data").path("id").asText();
        String receiptNo = receipt.path("data").path("receiptNo").asText();
        assertEquals("DRAFT", receipt.path("data").path("status").asText());

        JsonNode confirmed = json(as(post("/api/fin/ar/receipts/" + receiptId + "/confirm"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals("CONFIRMED", confirmed.path("data").path("status").asText());
        String receiptVoucherId = confirmed.path("data").path("voucherId").asText();
        assertVoucherBalanced(receiptVoucherId, 11300.0);
        assertEquals(List.of("1002", "1122"), voucherAccounts(receiptVoucherId));
        assertEquals(1, eventCount(FinTopics.AR_RECEIPT_REGISTERED, receiptNo));

        JsonNode allocated = json(as(post("/api/fin/ar/receipts/" + receiptId + "/allocations"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(allocationBody(invoiceId, 11300)), 200);
        assertEquals("ALLOCATED", allocated.path("data").path("status").asText());
        assertEquals(1, allocated.path("data").path("allocations").size());

        JsonNode invoice = json(as(get("/api/fin/ar/invoices/" + invoiceId), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals("SETTLED", invoice.path("data").path("status").asText());
        assertEquals(0.0, invoice.path("data").path("outstandingAmount").asDouble(), 0.0001);
        assertEquals(11300.0, invoice.path("data").path("receivedAmount").asDouble(), 0.0001);
    }

    @Test
    void creditLimitIsEnforcedAndOverrideRecorded() throws Exception {
        JsonNode customer = json(as(post("/api/fin/partners"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(partnerBody("CUSTOMER", "CUST-AR-CREDIT", "信用额度测试客户",
                        "100.0000", 30)), 200);
        String customerId = customer.path("data").path("id").asText();

        JsonNode invoice = json(as(post("/api/fin/ar/invoices"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(arInvoiceBody(customerId, "2026-12-10", "2027-01-09", 200, 0)), 200);
        String invoiceId = invoice.path("data").path("id").asText();

        mockMvc.perform(as(post("/api/fin/ar/invoices/" + invoiceId + "/issue"), "tnt_demo",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(Matchers.containsString("信用额度")));

        JsonNode overridden = json(as(post("/api/fin/ar/invoices/" + invoiceId + "/issue"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"overrideCreditLimit\":true,\"comment\":\"战略客户放行\"}"), 200);
        assertEquals("ISSUED", overridden.path("data").path("status").asText());
        assertTrue(overridden.path("data").path("creditOverridden").asBoolean());
    }

    @Test
    void revenueIsRecognizedOnceAndDraftInvoiceCanBeCancelled() throws Exception {
        JsonNode contract = json(as(post("/api/fin/ar/invoices"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(arContractInvoiceBody("tnt_demo_bp_CUST-002", "2026-12-10",
                        "2027-01-09", 20000, 0.13, "CTR-2026-099")), 200);
        String invoiceId = contract.path("data").path("id").asText();
        assertEquals("CONTRACT", contract.path("data").path("source").asText());

        JsonNode recognized = json(as(post("/api/fin/ar/invoices/" + invoiceId + "/recognize"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"revenueDate\":\"2026-12-10\",\"comment\":\"合同收入确认\"}"), 200);
        assertEquals("RECOGNIZED", recognized.path("data").path("revenueStatus").asText());
        assertEquals("DRAFT", recognized.path("data").path("status").asText());

        mockMvc.perform(as(post("/api/fin/ar/invoices/" + invoiceId + "/recognize"), "tnt_demo",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isConflict());
        mockMvc.perform(as(post("/api/fin/ar/invoices/" + invoiceId + "/cancel"), "tnt_demo",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isConflict());

        JsonNode second = json(as(post("/api/fin/ar/invoices"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(arInvoiceBody("tnt_demo_bp_CUST-003", "2026-12-11", "2027-01-10",
                        1000, 0)), 200);
        String secondId = second.path("data").path("id").asText();
        JsonNode cancelled = json(as(post("/api/fin/ar/invoices/" + secondId + "/cancel"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"comment\":\"客户撤单\"}"), 200);
        assertEquals("CANCELLED", cancelled.path("data").path("status").asText());
        mockMvc.perform(as(post("/api/fin/ar/invoices/" + secondId + "/issue"), "tnt_demo",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isConflict());
    }

    @Test
    void partialReceiptDrivesAgingAndDunning() throws Exception {
        JsonNode customer = json(as(post("/api/fin/partners"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(partnerBody("CUSTOMER", "CUST-AR-AGING", "账龄测试客户",
                        "1000000.0000", 30)), 200);
        String customerId = customer.path("data").path("id").asText();

        JsonNode invoice = json(as(post("/api/fin/ar/invoices"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(arInvoiceBody(customerId, "2026-08-01", "2026-09-01", 1000, 0)), 200);
        String invoiceId = invoice.path("data").path("id").asText();
        String invoiceNo = invoice.path("data").path("invoiceNo").asText();
        json(as(post("/api/fin/ar/invoices/" + invoiceId + "/issue"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS), 200);

        JsonNode receipt = json(as(post("/api/fin/ar/receipts"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(receiptBody(customerId, "2026-12-15", 400)), 200);
        String receiptId = receipt.path("data").path("id").asText();
        json(as(post("/api/fin/ar/receipts/" + receiptId + "/confirm"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS), 200);
        json(as(post("/api/fin/ar/receipts/" + receiptId + "/allocations"), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(allocationBody(invoiceId, 400)), 200);

        JsonNode detail = json(as(get("/api/fin/ar/invoices/" + invoiceId), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals("PARTIALLY_RECEIVED", detail.path("data").path("status").asText());
        assertEquals(600.0, detail.path("data").path("outstandingAmount").asDouble(), 0.0001);

        JsonNode aging = json(as(get("/api/fin/ar/aging?customerId=" + customerId
                + "&asOf=2026-12-31"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals(600.0, aging.path("data").path("totalOutstanding").asDouble(), 0.0001);
        assertEquals(5, aging.path("data").path("buckets").size());
        assertEquals(600.0, aging.path("data").path("buckets").get(4).path("amount").asDouble(),
                0.0001);
        assertEquals("D90_PLUS", aging.path("data").path("buckets").get(4).path("code").asText());

        JsonNode dunning = json(as(get("/api/fin/ar/dunning?asOf=2026-12-31&level=LEVEL_4"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertTrue(dunning.path("data").path("count").asInt() >= 1);
        JsonNode item = null;
        for (JsonNode candidate : dunning.path("data").path("items")) {
            if (invoiceNo.equals(candidate.path("invoiceNo").asText())) {
                item = candidate;
                break;
            }
        }
        assertTrue(item != null, "催收列表应包含新开超期发票 " + invoiceNo);
        assertEquals("LEVEL_4", item.path("level").asText());

        JsonNode record = json(as(post("/api/fin/ar/invoices/" + invoiceId + "/dunning"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"channel\":\"EMAIL\",\"note\":\"发送催收函\"}"), 200);
        assertEquals("LEVEL_4", record.path("data").path("level").asText());
        assertEquals("EMAIL", record.path("data").path("channel").asText());
    }

    private void assertVoucherBalanced(String voucherId, double expected) {
        var totals = jdbc.queryForMap("""
                SELECT total_debit, total_credit FROM fin_voucher WHERE id = ?
                """, voucherId);
        assertEquals(expected, ((BigDecimal) totals.get("total_debit")).doubleValue(),
                0.0001);
        assertEquals(expected, ((BigDecimal) totals.get("total_credit")).doubleValue(),
                0.0001);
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
