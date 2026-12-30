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

import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.MANAGER;
import static com.fenglin.cloud.fin.FinTestSupport.POSTER;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 期末处理：未记账凭证阻断关账、结转损益、关账后禁止录入与记账、关账事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_period_close;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinPeriodCloseTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void closeCarriesForwardProfitAndBlocksFurtherPosting() throws Exception {
        String first = createAndPost(100);
        String second = createVoucher(30);

        mockMvc.perform(as(post("/api/fin/periods/tnt_demo_p_2026-12/close"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"月末关账\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL100409"));

        mockMvc.perform(as(post("/api/fin/vouchers/" + second + "/submit"), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS)).andExpect(status().isOk());
        mockMvc.perform(as(post("/api/fin/vouchers/" + second + "/review"), "tnt_demo",
                MANAGER, ALL_PERMISSIONS)).andExpect(status().isOk());
        mockMvc.perform(as(post("/api/fin/vouchers/" + second + "/post"), "tnt_demo",
                POSTER, ALL_PERMISSIONS)).andExpect(status().isOk());

        String closeBody = mockMvc.perform(as(post("/api/fin/periods/tnt_demo_p_2026-12/close"),
                        "tnt_demo", MANAGER, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"月末关账\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.period.status").value("CLOSED"))
                .andExpect(jsonPath("$.data.closingGenerated").value(true))
                .andExpect(jsonPath("$.data.periodProfit").value(-130.0))
                .andExpect(jsonPath("$.data.closingVoucher.status").value("POSTED"))
                .andExpect(jsonPath("$.data.closingVoucher.source").value("PERIOD_CLOSE"))
                .andReturn().getResponse().getContentAsString();
        JsonNode closed = MAPPER.readTree(closeBody).path("data");
        assertEquals(130.0, closed.path("totalDebit").asDouble(), 0.0001);
        assertEquals(130.0, closed.path("totalCredit").asDouble(), 0.0001);

        assertEquals(1, outboxCount(FinTopics.PERIOD_CLOSED));
        assertEquals(3, outboxCount(FinTopics.VOUCHER_POSTED));

        mockMvc.perform(as(post("/api/fin/vouchers"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(voucherBody("关账后录入", 50)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FL100422"));

        mockMvc.perform(as(post("/api/fin/periods/tnt_demo_p_2026-12/close"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());

        mockMvc.perform(as(get("/api/fin/vouchers/" + first), "tnt_demo", ACCOUNTANT,
                        ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("POSTED"));

        // 关账凭证不参与利润表本期发生额，利润表仍反映本期经营结果。
        mockMvc.perform(as(get("/api/fin/reports/profit-loss?period=2026-12"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.yearExpense").value(130.0))
                .andExpect(jsonPath("$.data.yearProfit").value(-130.0));

        mockMvc.perform(as(get("/api/fin/reports/balance-sheet?period=2026-12"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.balanced").value(true));

        // 反关账：撤销结转凭证并恢复开放，之后可继续录入；重复反关账返回 409。
        mockMvc.perform(as(post("/api/fin/periods/tnt_demo_p_2026-12/reopen"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"反关账复核\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN"));

        mockMvc.perform(as(get("/api/fin/vouchers?source=PERIOD_CLOSE"), "tnt_demo", MANAGER,
                        ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].status").value("REVERSED"));

        String extraId = MAPPER.readTree(mockMvc.perform(
                        as(post("/api/fin/vouchers"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(voucherBody("反关账后补录", 20)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(as(post("/api/fin/periods/tnt_demo_p_2026-12/reopen"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());

        // 反关账后可再次关账：结转凭证来源标识按次生成，不会命中唯一索引。
        mockMvc.perform(as(post("/api/fin/vouchers/" + extraId + "/submit"), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS)).andExpect(status().isOk());
        mockMvc.perform(as(post("/api/fin/vouchers/" + extraId + "/review"), "tnt_demo",
                MANAGER, ALL_PERMISSIONS)).andExpect(status().isOk());
        mockMvc.perform(as(post("/api/fin/vouchers/" + extraId + "/post"), "tnt_demo",
                POSTER, ALL_PERMISSIONS)).andExpect(status().isOk());
        mockMvc.perform(as(post("/api/fin/periods/tnt_demo_p_2026-12/close"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"二次关账\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.period.status").value("CLOSED"))
                .andExpect(jsonPath("$.data.closingGenerated").value(true));
    }

    private String createAndPost(double amount) throws Exception {
        String voucherId = createVoucher(amount);
        mockMvc.perform(as(post("/api/fin/vouchers/" + voucherId + "/submit"), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS)).andExpect(status().isOk());
        mockMvc.perform(as(post("/api/fin/vouchers/" + voucherId + "/review"), "tnt_demo",
                MANAGER, ALL_PERMISSIONS)).andExpect(status().isOk());
        mockMvc.perform(as(post("/api/fin/vouchers/" + voucherId + "/post"), "tnt_demo",
                POSTER, ALL_PERMISSIONS)).andExpect(status().isOk());
        return voucherId;
    }

    private String createVoucher(double amount) throws Exception {
        String response = mockMvc.perform(as(post("/api/fin/vouchers"), "tnt_demo", ACCOUNTANT,
                        ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(voucherBody("费用凭证", amount)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response).path("data").path("id").asText();
    }

    private int outboxCount(String topic) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE topic = ?", Integer.class, topic);
        return count == null ? 0 : count;
    }

    private static String voucherBody(String summary, double amount) {
        return """
                {"voucherDate":"2026-12-17","summary":"%s",
                 "lines":[
                   {"accountCode":"660201","debitAmount":%s,"creditAmount":0},
                   {"accountCode":"224101","debitAmount":0,"creditAmount":%s}
                 ]}
                """.formatted(summary, amount, amount);
    }
}
