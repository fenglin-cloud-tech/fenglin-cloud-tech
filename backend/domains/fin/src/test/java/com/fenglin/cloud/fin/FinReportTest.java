package com.fenglin.cloud.fin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.MANAGER;
import static com.fenglin.cloud.fin.FinTestSupport.POSTER;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 账、证、表一致性：试算平衡、资产负债平衡、利润表合计与现金流量表现金勾稽。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_reports;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinReportTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void reportsReconcileWithPostedVoucher() throws Exception {
        String voucherId = createVoucher(1280.50);
        submitReviewPost(voucherId);

        JsonNode ledger = getReport("/api/fin/reports/ledger?period=2026-12");
        assertTrue(ledger.path("data").path("balanced").asBoolean());
        assertEquals(1280.50, ledger.path("data").path("totalPeriodDebit").asDouble(), 0.0001);
        assertEquals(1280.50, ledger.path("data").path("totalPeriodCredit").asDouble(), 0.0001);
        JsonNode expenseRow = findRow(ledger.path("data").path("accounts"), "660201");
        assertEquals(1280.50, expenseRow.path("periodDebit").asDouble(), 0.0001);
        assertEquals(1280.50, expenseRow.path("closingDebit").asDouble(), 0.0001);

        JsonNode detail = getReport("/api/fin/reports/ledger?period=2026-12&accountId=tnt_demo_a_660201");
        assertEquals(1, detail.path("data").path("entriesTotal").asInt());
        assertEquals(1280.50, detail.path("data").path("entries").get(0)
                .path("runningBalance").asDouble(), 0.0001);

        JsonNode balanceSheet = getReport("/api/fin/reports/balance-sheet?period=2026-12");
        assertTrue(balanceSheet.path("data").path("balanced").asBoolean());
        assertEquals(9400000.00, balanceSheet.path("data").path("totalAssets").asDouble(), 0.0001);
        assertEquals(1801280.50, balanceSheet.path("data").path("totalLiabilities").asDouble(),
                0.0001);
        assertEquals(7598719.50, balanceSheet.path("data").path("totalEquity").asDouble(), 0.0001);
        assertEquals(-1280.50, balanceSheet.path("data").path("unclosedProfit").asDouble(), 0.0001);
        assertEquals(9400000.00,
                balanceSheet.path("data").path("totalLiabilitiesAndEquity").asDouble(), 0.0001);

        JsonNode profitLoss = getReport("/api/fin/reports/profit-loss?period=2026-12");
        assertEquals(1280.50, profitLoss.path("data").path("yearExpense").asDouble(), 0.0001);
        assertEquals(0.00, profitLoss.path("data").path("yearRevenue").asDouble(), 0.0001);
        assertEquals(-1280.50, profitLoss.path("data").path("yearProfit").asDouble(), 0.0001);

        JsonNode cashFlow = getReport("/api/fin/reports/cash-flow?period=2026-12");
        assertTrue(cashFlow.path("data").path("reconciled").asBoolean());
        assertEquals(0.00, cashFlow.path("data").path("netIncrease").asDouble(), 0.0001);
        assertEquals(5000000.00, cashFlow.path("data").path("openingCash").asDouble(), 0.0001);
        assertEquals(5000000.00, cashFlow.path("data").path("closingCash").asDouble(), 0.0001);
    }

    private JsonNode findRow(JsonNode rows, String code) {
        for (JsonNode row : rows) {
            if (code.equals(row.path("accountCode").asText())) {
                return row;
            }
        }
        throw new AssertionError("未找到科目 " + code);
    }

    private JsonNode getReport(String url) throws Exception {
        String body = mockMvc.perform(as(get(url), "tnt_demo", MANAGER, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body);
    }

    private String createVoucher(double amount) throws Exception {
        String body = mockMvc.perform(as(post("/api/fin/vouchers"), "tnt_demo", ACCOUNTANT,
                        ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"voucherDate":"2026-12-17","summary":"费用报销",
                                 "lines":[
                                   {"accountCode":"660201","debitAmount":%s,"creditAmount":0},
                                   {"accountCode":"224101","debitAmount":0,"creditAmount":%s}
                                 ]}
                                """.formatted(amount, amount)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body).path("data").path("id").asText();
    }

    private void submitReviewPost(String voucherId) throws Exception {
        mockMvc.perform(as(post("/api/fin/vouchers/" + voucherId + "/submit"), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS)).andExpect(status().isOk());
        mockMvc.perform(as(post("/api/fin/vouchers/" + voucherId + "/review"), "tnt_demo",
                MANAGER, ALL_PERMISSIONS)).andExpect(status().isOk());
        mockMvc.perform(as(post("/api/fin/vouchers/" + voucherId + "/post"), "tnt_demo",
                POSTER, ALL_PERMISSIONS)).andExpect(status().isOk());
    }
}
