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
 * 制造域成本结算事件（fl.mom.cost.settled.v1）生成完工结转凭证：
 * 借生产成本，贷原材料 / 应付职工薪酬 / 其他应付款，按结算批次幂等。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_mom_cost_event;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinMomCostVoucherTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void momCostSettledEventGeneratesPostedVoucherIdempotently() throws Exception {
        String body = envelope("evt_mom_cost_001", "crun_001", "CR-2026-0001");

        JsonNode first = performInternal(body);
        assertTrue(first.path("data").path("handled").asBoolean());
        String voucherId = first.path("data").path("voucherId").asText();

        JsonNode voucher = MAPPER.readTree(mockMvc.perform(
                        as(get("/api/fin/vouchers/" + voucherId), "tnt_demo", MANAGER,
                                ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data");
        assertEquals("MOM_COST", voucher.path("source").asText());
        assertEquals("crun_001", voucher.path("sourceRef").asText());
        assertEquals("POSTED", voucher.path("status").asText());
        assertEquals("2026-12", voucher.path("periodNo").asText());
        assertEquals(1500.00, voucher.path("totalDebit").asDouble(), 0.0001);
        assertEquals(1500.00, voucher.path("totalCredit").asDouble(), 0.0001);

        JsonNode lines = voucher.path("lines");
        assertEquals(4, lines.size());
        assertEquals("5001", lines.get(0).path("accountCode").asText());
        assertEquals(1500.00, lines.get(0).path("debitAmount").asDouble(), 0.0001);
        assertEquals("1403", lines.get(1).path("accountCode").asText());
        assertEquals(1000.00, lines.get(1).path("creditAmount").asDouble(), 0.0001);
        assertEquals("2211", lines.get(2).path("accountCode").asText());
        assertEquals(300.00, lines.get(2).path("creditAmount").asDouble(), 0.0001);
        assertEquals("224101", lines.get(3).path("accountCode").asText());
        assertEquals(200.00, lines.get(3).path("creditAmount").asDouble(), 0.0001);

        JsonNode duplicate = performInternal(body);
        assertTrue(duplicate.path("data").path("duplicated").asBoolean());
        assertEquals(voucherId, duplicate.path("data").path("voucherId").asText());

        JsonNode replay = performInternal(envelope("evt_mom_cost_002", "crun_001",
                "CR-2026-0001"));
        assertEquals(voucherId, replay.path("data").path("voucherId").asText());

        Integer vouchers = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_voucher WHERE tenant_id = ? AND source = 'MOM_COST'
                  AND source_ref = 'crun_001'
                """, Integer.class, "tnt_demo");
        assertEquals(1, vouchers, "同一成本结算批次只生成一张凭证");
    }

    private JsonNode performInternal(String body) throws Exception {
        String response = mockMvc.perform(post("/internal/events")
                        .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                        .header("X-FL-User", "event-relay")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Event-Topic", FinTopics.MOM_COST_SETTLED)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response);
    }

    private static String envelope(String eventId, String runId, String runNo) {
        return """
                {"eventId":"%s","eventType":"%s","schemaVersion":1,"source":"fl-biz-mom",
                 "tenantId":"tnt_demo","occurredAt":"2026-12-31T10:00:00Z",
                 "payload":{"runId":"%s","runNo":"%s","tenantId":"tnt_demo","period":"2026-12",
                            "currency":"CNY","orderCount":1,"totalActual":62550,
                            "totalStandard":65000,"totalVariance":-2450,
                            "totalTransferred":1500,"transferredMaterialTotal":1000,
                            "transferredLaborTotal":300,"transferredOverheadTotal":200}}
                """.formatted(eventId, FinTopics.MOM_COST_SETTLED, runId, runNo);
    }
}
