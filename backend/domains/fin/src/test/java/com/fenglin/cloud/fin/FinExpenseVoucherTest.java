package com.fenglin.cloud.fin;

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

import com.fenglin.cloud.fin.event.FinEventConsumer;
import com.fenglin.cloud.fin.event.FinTopics;

import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.MANAGER;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 费用审批通过事件自动凭证：借贷生成、事件幂等与跨期期间规则。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_expense_event;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinExpenseVoucherTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void approvedEventGeneratesSingleVoucherIdempotently() throws Exception {
        String eventId = "evt_fin_test_001";
        String body = envelope(eventId, "exp_fin_001", "1280.50", "2026-12-17T02:03:04Z");

        JsonNode first = performInternal(body, 200);
        assertTrue(first.path("data").path("handled").asBoolean());
        String voucherId = first.path("data").path("voucherId").asText();

        JsonNode voucher = MAPPER.readTree(mockMvc.perform(
                        as(get("/api/fin/vouchers/" + voucherId), "tnt_demo", MANAGER,
                                ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals("EXPENSE", voucher.path("data").path("source").asText());
        assertEquals("DRAFT", voucher.path("data").path("status").asText());
        assertEquals("2026-12", voucher.path("data").path("periodNo").asText());
        assertEquals(1280.50, voucher.path("data").path("totalDebit").asDouble(), 0.0001);
        assertEquals("660201", voucher.path("data").path("lines").get(0)
                .path("accountCode").asText());
        assertEquals("224101", voucher.path("data").path("lines").get(1)
                .path("accountCode").asText());

        JsonNode duplicate = performInternal(body, 200);
        assertTrue(duplicate.path("data").path("duplicated").asBoolean());
        assertEquals(voucherId, duplicate.path("data").path("voucherId").asText());

        String otherEvent = "evt_fin_test_002";
        JsonNode replay = performInternal(envelope(otherEvent, "exp_fin_001", "1280.50",
                "2026-12-17T02:03:04Z"), 200);
        assertEquals(voucherId, replay.path("data").path("voucherId").asText());

        Integer vouchers = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_voucher WHERE tenant_id = ? AND source = 'EXPENSE'
                  AND source_ref = 'exp_fin_001'
                """, Integer.class, "tnt_demo");
        assertEquals(1, vouchers);
        assertEquals(1, consumedCount(eventId));
    }

    @Test
    void closedPeriodRoutesExpenseToNextOpenPeriod() throws Exception {
        mockMvc.perform(as(post("/api/fin/periods/tnt_demo_p_2026-01/close"), "tnt_demo", MANAGER,
                        ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"一月关账\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.period.status").value("CLOSED"));

        String eventId = "evt_fin_cross_001";
        JsonNode result = performInternal(envelope(eventId, "exp_fin_cross_001", "88.00",
                "2026-01-15T02:00:00Z"), 200);
        String voucherId = result.path("data").path("voucherId").asText();

        mockMvc.perform(as(get("/api/fin/vouchers/" + voucherId), "tnt_demo", MANAGER,
                        ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.periodNo").value("2026-02"))
                .andExpect(jsonPath("$.data.crossPeriod").value(true))
                .andExpect(jsonPath("$.data.memo").value(Matchers.containsString("跨期")));
    }

    private JsonNode performInternal(String body, int expectedStatus)
            throws Exception {
        String response = mockMvc.perform(post("/internal/events")
                        .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                        .header("X-FL-User", "event-relay")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Event-Topic", FinTopics.EXPENSE_REPORT_APPROVED)
                        .content(body))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response);
    }

    private int consumedCount(String eventId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM consumed_event WHERE consumer = ? AND event_id = ?
                """, Integer.class, FinEventConsumer.CONSUMER, eventId);
        return count == null ? 0 : count;
    }

    private static String envelope(String eventId, String reportId, String amount,
                                   String resolvedAt) {
        return """
                {"eventId":"%s","eventType":"%s","schemaVersion":1,"source":"fl-biz-expense",
                 "tenantId":"tnt_demo","actorId":"u_tadmin","actorName":"租户管理员",
                 "clientId":"fl-work","occurredAt":"%s",
                 "payload":{"reportId":"%s","reportNo":"EXP-%s","tenantId":"tnt_demo",
                            "applicant":"张三","amount":%s,"currency":"CNY",
                            "category":"TRAVEL","status":"APPROVED","operator":"租户管理员",
                            "resolvedAt":"%s"}}
                """.formatted(eventId, FinTopics.EXPENSE_REPORT_APPROVED, resolvedAt, reportId,
                reportId, amount, resolvedAt);
    }
}
