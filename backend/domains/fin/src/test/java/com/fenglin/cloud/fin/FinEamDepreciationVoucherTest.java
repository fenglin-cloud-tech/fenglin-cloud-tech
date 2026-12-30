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
 * 固定资产折旧事件（fl.eam.depreciation.run.v1）生成折旧凭证：借贷科目、批次幂等与跨期规则。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_eam_event;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinEamDepreciationVoucherTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void depreciationEventGeneratesPostedVoucherIdempotently() throws Exception {
        String eventId = "evt_eam_dep_001";
        String body = envelope(eventId, "dep_run_001", "2026-12", "2026-12-31T10:00:00Z");

        JsonNode first = performInternal(body);
        assertTrue(first.path("data").path("handled").asBoolean());
        String voucherId = first.path("data").path("voucherId").asText();

        JsonNode voucher = MAPPER.readTree(mockMvc.perform(
                        as(get("/api/fin/vouchers/" + voucherId), "tnt_demo", MANAGER,
                                ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data");
        assertEquals("EAM_DEPRECIATION", voucher.path("source").asText());
        assertEquals("dep_run_001", voucher.path("sourceRef").asText());
        assertEquals("POSTED", voucher.path("status").asText());
        assertEquals("2026-12", voucher.path("periodNo").asText());
        assertEquals(1500.00, voucher.path("totalDebit").asDouble(), 0.0001);
        assertEquals(1500.00, voucher.path("totalCredit").asDouble(), 0.0001);

        JsonNode debit = voucher.path("lines").get(0);
        assertEquals("660206", debit.path("accountCode").asText(), "按费用科目汇总借方");
        assertEquals(1500.00, debit.path("debitAmount").asDouble(), 0.0001);
        JsonNode credit = voucher.path("lines").get(1);
        assertEquals("1602", credit.path("accountCode").asText(), "贷方为累计折旧");
        assertEquals(1500.00, credit.path("creditAmount").asDouble(), 0.0001);

        JsonNode duplicate = performInternal(body);
        assertTrue(duplicate.path("data").path("duplicated").asBoolean());
        assertEquals(voucherId, duplicate.path("data").path("voucherId").asText());

        JsonNode replay = performInternal(envelope("evt_eam_dep_002", "dep_run_001", "2026-12",
                "2026-12-31T10:00:00Z"));
        assertEquals(voucherId, replay.path("data").path("voucherId").asText());

        Integer vouchers = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_voucher WHERE tenant_id = ? AND source = 'EAM_DEPRECIATION'
                  AND source_ref = 'dep_run_001'
                """, Integer.class, "tnt_demo");
        assertEquals(1, vouchers, "同一折旧批次只生成一张凭证");
    }

    @Test
    void closedPeriodDepreciationPostsToNextOpenPeriod() throws Exception {
        mockMvc.perform(as(post("/api/fin/periods/tnt_demo_p_2026-02/close"), "tnt_demo", MANAGER,
                        ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"二月关账\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.period.status").value("CLOSED"));

        JsonNode result = performInternal(envelope("evt_eam_dep_cross", "dep_run_cross", "2026-02",
                "2026-02-28T10:00:00Z"));
        String voucherId = result.path("data").path("voucherId").asText();

        mockMvc.perform(as(get("/api/fin/vouchers/" + voucherId), "tnt_demo", MANAGER,
                        ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.periodNo").value("2026-03"))
                .andExpect(jsonPath("$.data.crossPeriod").value(true))
                .andExpect(jsonPath("$.data.memo").value(
                        Matchers.containsString("跨期")));
    }

    private JsonNode performInternal(String body) throws Exception {
        String response = mockMvc.perform(post("/internal/events")
                        .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                        .header("X-FL-User", "event-relay")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Event-Topic", FinTopics.EAM_DEPRECIATION_RUN)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response);
    }

    private static String envelope(String eventId, String runId, String period, String runAt) {
        return """
                {"eventId":"%s","eventType":"%s","schemaVersion":1,"source":"fl-biz-eam",
                 "tenantId":"tnt_demo","occurredAt":"%s",
                 "payload":{"runId":"%s","period":"%s","tenantId":"tnt_demo","currency":"CNY",
                            "entryCount":2,"totalAmount":1500.00,"runAt":"%s","operator":"租户管理员",
                            "lines":[
                              {"assetId":"ast_1","assetNo":"FL-2026-0001","assetName":"笔记本",
                               "categoryCode":"AST-IT","method":"STRAIGHT_LINE",
                               "expenseAccountCode":"660206","accumulatedAccountCode":"1602",
                               "amount":1000.00},
                              {"assetId":"ast_2","assetNo":"FL-2026-0002","assetName":"服务器",
                               "categoryCode":"AST-IT","method":"STRAIGHT_LINE",
                               "expenseAccountCode":"660206","accumulatedAccountCode":"1602",
                               "amount":500.00}]}}
                """.formatted(eventId, FinTopics.EAM_DEPRECIATION_RUN, runAt, runId, period, runAt);
    }
}
