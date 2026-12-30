package com.fenglin.cloud.fin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.MANAGER;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 跨租户隔离：凭证、期间、科目与报表均按 tenant_id 隔离。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_isolation;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinTenantIsolationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void vouchersAndPeriodsAreIsolatedPerTenant() throws Exception {
        String body = mockMvc.perform(as(post("/api/fin/vouchers"), "tnt_demo", ACCOUNTANT,
                        ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"voucherDate":"2026-12-17","summary":"租户隔离验证",
                                 "lines":[
                                   {"accountCode":"660201","debitAmount":66,"creditAmount":0},
                                   {"accountCode":"224101","debitAmount":0,"creditAmount":66}
                                 ]}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String voucherId = MAPPER.readTree(body).path("data").path("id").asText();

        mockMvc.perform(as(get("/api/fin/vouchers"), "tnt_second", ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        mockMvc.perform(as(get("/api/fin/vouchers/" + voucherId), "tnt_second", ACCOUNTANT,
                        ALL_PERMISSIONS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(post("/api/fin/periods/tnt_demo_p_2026-06/close"), "tnt_demo", MANAGER,
                        ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());

        mockMvc.perform(as(get("/api/fin/periods?year=2026"), "tnt_demo", MANAGER,
                        ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[5].periodNo").value("2026-06"))
                .andExpect(jsonPath("$.data[5].status").value("CLOSED"));

        mockMvc.perform(as(get("/api/fin/periods?year=2026"), "tnt_second", MANAGER,
                        ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[5].periodNo").value("2026-06"))
                .andExpect(jsonPath("$.data[5].status").value("OPEN"));
    }

    @Test
    void accountCodesAreUniqueWithinTenantOnly() throws Exception {
        String account = """
                {"code":"660299","name":"其他费用","parentId":"tnt_demo_a_6602",
                 "accountType":"EXPENSE","balanceDirection":"DEBIT"}
                """;
        mockMvc.perform(as(post("/api/fin/accounts"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content(account))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("660299"));

        mockMvc.perform(as(post("/api/fin/accounts"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content(account))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/fin/accounts"), "tnt_second", ACCOUNTANT, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(account.replace("tnt_demo_a_6602", "tnt_second_a_6602")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("660299"));

        String secondAccounts = mockMvc.perform(as(get("/api/fin/accounts"), "tnt_second",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Assertions.assertTrue(secondAccounts.contains("\"code\":\"660299\""));
    }

    @Test
    void reportsUseCurrentTenantOnly() throws Exception {
        JsonNode demo = MAPPER.readTree(mockMvc.perform(as(get(
                                "/api/fin/reports/balance-sheet?period=2026-12"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode second = MAPPER.readTree(mockMvc.perform(as(get(
                                "/api/fin/reports/balance-sheet?period=2026-12"), "tnt_second",
                        MANAGER, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(demo.path("data").path("totalAssets").asDouble(),
                second.path("data").path("totalAssets").asDouble(), 0.0001);
        assertEquals(9400000.00, demo.path("data").path("totalAssets").asDouble(), 0.0001);
    }
}
