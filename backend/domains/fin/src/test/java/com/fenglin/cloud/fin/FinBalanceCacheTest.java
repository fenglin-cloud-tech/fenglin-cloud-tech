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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 门禁 4：资产负债表「期初 + 发生额」聚合缓存的数据版本失效。
 *
 * <p>缓存以 {@code MAX(fin_voucher.updated_at)} 为版本键：同一期间连续读取命中缓存，
 * 一旦有新凭证记账，版本变化 → 下一次读取必须立刻反映新数据（不允许出现缓存脏读）。</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_balance_cache;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinBalanceCacheTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void balanceSheetReflectsNewVoucherEvenWhenCacheIsWarm() throws Exception {
        assertEquals(0.0, balanceSheet().path("unclosedProfit").asDouble(),
                "初始未结转损益应为 0");

        // 第二次读取走缓存（TTL 内），结果一致
        assertEquals(0.0, balanceSheet().path("unclosedProfit").asDouble());

        String voucherId = createVoucher(500.00);
        submitReviewPost(voucherId);

        JsonNode afterPost = balanceSheet();
        assertEquals(-500.00, afterPost.path("unclosedProfit").asDouble(),
                "凭证记账后缓存必须按数据版本失效，报表立即反映新发生额");
    }

    private JsonNode balanceSheet() throws Exception {
        String body = mockMvc.perform(as(get("/api/fin/reports/balance-sheet?period=2026-12"),
                        "tnt_demo", MANAGER, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body).path("data");
    }

    private String createVoucher(double amount) throws Exception {
        String body = mockMvc.perform(as(post("/api/fin/vouchers"), "tnt_demo", ACCOUNTANT,
                        ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"voucherDate":"2026-12-18","summary":"缓存失效验证",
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
