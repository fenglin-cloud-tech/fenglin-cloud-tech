package com.fenglin.cloud.fin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.fin.event.FinTopics;

import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.MANAGER;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 薪酬工资审批事件（fl.pay.payroll.approved.v1）生成工资凭证：
 * 借职工薪酬费用，贷社保、公积金、个税与银行存款，同一批次幂等。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_pay_event;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinPayrollVoucherTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void payrollApprovedEventGeneratesBalancedVoucherIdempotently() throws Exception {
        String eventId = "evt_pay_approved_001";
        String body = envelope(eventId, "pbt_demo_202612", "PAY-202612-001", "2026-12");

        JsonNode first = performInternal(body);
        assertTrue(first.path("data").path("handled").asBoolean());
        String voucherId = first.path("data").path("voucherId").asText();

        JsonNode voucher = MAPPER.readTree(mockMvc.perform(
                        as(get("/api/fin/vouchers/" + voucherId), "tnt_demo", MANAGER,
                                ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data");
        assertEquals("PAYROLL", voucher.path("source").asText());
        assertEquals("pbt_demo_202612", voucher.path("sourceRef").asText());
        assertEquals("POSTED", voucher.path("status").asText());
        assertEquals("2026-12", voucher.path("periodNo").asText());
        assertEquals(383298.98, voucher.path("totalDebit").asDouble(), 0.0001);
        assertEquals(383298.98, voucher.path("totalCredit").asDouble(), 0.0001);

        JsonNode lines = voucher.path("lines");
        assertEquals(5, lines.size(), "借方 1 行 + 贷方 4 行");
        JsonNode debit = lines.get(0);
        assertEquals("660207", debit.path("accountCode").asText());
        assertEquals(383298.98, debit.path("debitAmount").asDouble(), 0.0001);
        assertEquals("2212", lines.get(1).path("accountCode").asText());
        assertEquals(95351.22, lines.get(1).path("creditAmount").asDouble(), 0.0001);
        assertEquals("2213", lines.get(2).path("accountCode").asText());
        assertEquals(35408.94, lines.get(2).path("creditAmount").asDouble(), 0.0001);
        assertEquals("2222", lines.get(3).path("accountCode").asText());
        assertEquals(6211.88, lines.get(3).path("creditAmount").asDouble(), 0.0001);
        assertEquals("1002", lines.get(4).path("accountCode").asText());
        assertEquals(246326.94, lines.get(4).path("creditAmount").asDouble(), 0.0001);

        JsonNode duplicate = performInternal(body);
        assertTrue(duplicate.path("data").path("duplicated").asBoolean());
        assertEquals(voucherId, duplicate.path("data").path("voucherId").asText());

        JsonNode replay = performInternal(envelope("evt_pay_approved_002", "pbt_demo_202612",
                "PAY-202612-001", "2026-12"));
        assertEquals(voucherId, replay.path("data").path("voucherId").asText());

        Integer vouchers = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_voucher WHERE tenant_id = ? AND source = 'PAYROLL'
                  AND source_ref = 'pbt_demo_202612'
                """, Integer.class, "tnt_demo");
        assertEquals(1, vouchers, "同一工资批次只生成一张凭证");
    }

    private JsonNode performInternal(String body) throws Exception {
        String response = mockMvc.perform(post("/internal/events")
                        .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                        .header("X-FL-User", "event-relay")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Event-Topic", FinTopics.PAYROLL_APPROVED)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response);
    }

    private static String envelope(String eventId, String batchId, String batchNo, String period) {
        return """
                {"eventId":"%s","eventType":"%s","schemaVersion":1,"source":"fl-biz-pay",
                 "tenantId":"tnt_demo","occurredAt":"2026-12-18T10:00:00Z",
                 "payload":{"batchId":"%s","batchNo":"%s","periodNo":"%s","tenantId":"tnt_demo",
                            "employeeCount":10,"grossTotal":296800.00,
                            "socialEmployeeTotal":26556.71,"socialEmployerTotal":68794.51,
                            "fundEmployeeTotal":17704.47,"fundEmployerTotal":17704.47,
                            "taxTotal":6211.88,"netTotal":246326.94,"currency":"CNY",
                            "approvedBy":"薪酬测试用户","approvedAt":"2026-12-18T09:30:00Z",
                            "occurredAt":"2026-12-18T09:30:00Z"}}
                """.formatted(eventId, FinTopics.PAYROLL_APPROVED, batchId, batchNo, period);
    }
}
