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
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 基础资料：科目树、末级科目维护、期初余额平衡校验与元数据选项。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_master_data;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinAccountTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void accountTreeAndMetaOptions() throws Exception {
        mockMvc.perform(as(get("/api/fin/accounts/tree"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountCount").value(39))
                .andExpect(jsonPath("$.data.maxLevel").value(2))
                .andExpect(jsonPath("$.data.items[0].code").value("1001"));

        mockMvc.perform(as(get("/api/fin/meta/options"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountTypes.length()").value(6))
                .andExpect(jsonPath("$.data.currencies.length()").value(3))
                .andExpect(jsonPath("$.data.periods.length()").value(12))
                .andExpect(jsonPath("$.data.expenseCategoryMappings.length()").value(5));
    }

    @Test
    void childAccountCanBeCreatedAndUsedInVoucher() throws Exception {
        String created = mockMvc.perform(as(post("/api/fin/accounts"), "tnt_demo", ACCOUNTANT,
                        ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"660208","name":"培训费","parentId":"tnt_demo_a_6602",
                                 "accountType":"EXPENSE","balanceDirection":"DEBIT"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.level").value(2))
                .andExpect(jsonPath("$.data.leaf").value(true))
                .andReturn().getResponse().getContentAsString();
        String accountId = MAPPER.readTree(created).path("data").path("id").asText();

        mockMvc.perform(as(post("/api/fin/vouchers"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"voucherDate":"2026-12-17","summary":"培训费",
                                 "lines":[
                                   {"accountCode":"660208","debitAmount":20,"creditAmount":0},
                                   {"accountCode":"224101","debitAmount":0,"creditAmount":20}
                                 ]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lines[0].accountId").value(accountId));

        mockMvc.perform(as(put("/api/fin/accounts"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"" + accountId
                                + "\",\"name\":\"员工培训费\",\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("员工培训费"));

        mockMvc.perform(as(put("/api/fin/accounts/" + accountId), "tnt_demo", ACCOUNTANT,
                        ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISABLED"));

        mockMvc.perform(as(post("/api/fin/vouchers"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"voucherDate":"2026-12-17","summary":"停用科目",
                                 "lines":[
                                   {"accountCode":"660208","debitAmount":20,"creditAmount":0},
                                   {"accountCode":"224101","debitAmount":0,"creditAmount":20}
                                 ]}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void openingBalancesMustStayBalanced() throws Exception {
        JsonNode page = MAPPER.readTree(mockMvc.perform(as(get(
                                "/api/fin/opening-balances?fiscalYear=2026"), "tnt_demo",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertTrue(page.path("data").path("balanced").asBoolean());
        assertEquals(10000000.00, page.path("data").path("totalDebit").asDouble(), 0.0001);
        assertEquals(10000000.00, page.path("data").path("totalCredit").asDouble(), 0.0001);

        mockMvc.perform(as(put("/api/fin/opening-balances"), "tnt_demo", ACCOUNTANT,
                        ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fiscalYear":2026,
                                 "items":[{"accountCode":"1002","debitAmount":6000000,
                                           "creditAmount":0}]}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FL100422"));

        mockMvc.perform(as(get("/api/fin/opening-balances?fiscalYear=2026"), "tnt_demo",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalDebit").value(10000000.0));
    }
}
