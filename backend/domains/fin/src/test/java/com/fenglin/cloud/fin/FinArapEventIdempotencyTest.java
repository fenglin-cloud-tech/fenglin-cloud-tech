package com.fenglin.cloud.fin;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.fin.dto.FinDtos.Voucher;
import com.fenglin.cloud.fin.event.FinTopics;
import com.fenglin.cloud.fin.service.FinVoucherService;
import com.fenglin.cloud.fin.service.FinVoucherService.SubledgerLine;

import static com.fenglin.cloud.fin.FinArapTestSupport.arInvoiceBody;
import static com.fenglin.cloud.fin.FinArapTestSupport.paymentBody;
import static com.fenglin.cloud.fin.FinArapTestSupport.receiptBody;
import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 事件与凭证幂等：重复状态动作与重复自动凭证调用都不会产生第二条事件/凭证。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_arap_idempotent;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinArapEventIdempotencyTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private FinVoucherService voucherService;

    @AfterEach
    void clearContext() {
        TenantContext.clear();
    }

    @Test
    void repeatedIssueAndReceiptConfirmPublishSingleEvent() throws Exception {
        JsonNode invoice = json(as(post("/api/fin/ar/invoices"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(arInvoiceBody("tnt_demo_bp_CUST-001", "2026-12-10", "2027-01-09",
                        1000, 0.13)), 200);
        String invoiceId = invoice.path("data").path("id").asText();
        String invoiceNo = invoice.path("data").path("invoiceNo").asText();
        json(as(post("/api/fin/ar/invoices/" + invoiceId + "/issue"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS), 200);
        mockMvc.perform(as(post("/api/fin/ar/invoices/" + invoiceId + "/issue"), "tnt_demo",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isConflict());
        assertEquals(1, outboxCount(FinTopics.AR_INVOICE_ISSUED));
        assertEquals(1, count("SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?",
                FinTopics.AR_INVOICE_ISSUED, "%" + invoiceNo + "%"));

        JsonNode receipt = json(as(post("/api/fin/ar/receipts"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(receiptBody("tnt_demo_bp_CUST-001", "2026-12-15", 500)), 200);
        String receiptId = receipt.path("data").path("id").asText();
        json(as(post("/api/fin/ar/receipts/" + receiptId + "/confirm"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS), 200);
        mockMvc.perform(as(post("/api/fin/ar/receipts/" + receiptId + "/confirm"), "tnt_demo",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isConflict());
        assertEquals(1, outboxCount(FinTopics.AR_RECEIPT_REGISTERED));
        assertEquals(1, count("SELECT COUNT(*) FROM fin_voucher WHERE source = 'AR_RECEIPT'"
                + " AND tenant_id = 'tnt_demo'"));
    }

    @Test
    void repeatedPaymentConfirmPublishesSingleEvent() throws Exception {
        JsonNode payment = json(as(post("/api/fin/ap/payments"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(paymentBody("tnt_demo_bp_SUP-001", "2026-12-15", 800, "NORMAL")), 200);
        String paymentId = payment.path("data").path("id").asText();
        json(as(post("/api/fin/ap/payments/" + paymentId + "/confirm"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS), 200);
        mockMvc.perform(as(post("/api/fin/ap/payments/" + paymentId + "/confirm"), "tnt_demo",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isConflict());
        assertEquals(1, outboxCount(FinTopics.AP_PAYMENT_COMPLETED));
    }

    @Test
    void subledgerVoucherIsIdempotentBySourceReference() {
        TenantContext.set("req-arap-idempotent", "tnt_demo", "u_test", "幂等测试",
                Set.of("FINANCE"), Set.of(ALL_PERMISSIONS.split(",")), "test");
        List<SubledgerLine> lines = List.of(
                new SubledgerLine("1122", "幂等测试", new BigDecimal("100.0000"),
                        BigDecimal.ZERO, "le_demo"),
                new SubledgerLine("6001", "幂等测试", BigDecimal.ZERO,
                        new BigDecimal("100.0000"), null));
        Voucher first = voucherService.createSubledgerVoucher("tnt_demo", "AR_INVOICE",
                "ari_idempotent_001", "幂等测试凭证", "测试", "CNY", LocalDate.of(2026, 12, 10),
                lines);
        Voucher second = voucherService.createSubledgerVoucher("tnt_demo", "AR_INVOICE",
                "ari_idempotent_001", "幂等测试凭证", "测试", "CNY", LocalDate.of(2026, 12, 10),
                lines);
        assertEquals(first.id(), second.id());
        assertEquals(1, count("SELECT COUNT(*) FROM fin_voucher WHERE tenant_id = 'tnt_demo'"
                + " AND source = 'AR_INVOICE' AND source_ref = 'ari_idempotent_001'"));
        assertEquals(1, count("SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?",
                FinTopics.VOUCHER_POSTED, "%ari_idempotent_001%"));
    }

    private int outboxCount(String topic) {
        return count("SELECT COUNT(*) FROM outbox_event WHERE topic = ?", topic);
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
