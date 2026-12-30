package com.fenglin.cloud.grc;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * C5/C6 GRC 内部合同接口：CRM 合同幂等创建、签署、生效事件与终止。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:grc_cross_domain;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class GrcInternalApiTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TENANT = "tnt_demo";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void contractLifecycleFromCrmPublishesEffectiveEvent() throws Exception {
        String body = """
                {"crmContractId":"crm_ctr_001","contractNo":"CRT-GRC-001",
                 "name":"GRC 内部接口合同","typeCode":"SALES","counterpartyName":"跨域测试客户",
                 "amount":226000,"currency":"CNY","startDate":"2026-12-20",
                 "endDate":"2027-12-31","taxRate":0.13,"paymentTerms":"MONTHLY",
                 "projectId":"pm_demo_001","ownerName":"测试销售"}
                """;
        String created = mockMvc.perform(post("/api/internal/grc/contracts")
                        .header("X-FL-User", "fl-biz-crm").header("X-FL-Tenant", TENANT)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicated").value(false))
                .andReturn().getResponse().getContentAsString();
        String contractId = MAPPER.readTree(created).path("data").path("id").asText();
        mockMvc.perform(post("/api/internal/grc/contracts")
                        .header("X-FL-User", "fl-biz-crm").header("X-FL-Tenant", TENANT)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicated").value(true))
                .andExpect(jsonPath("$.data.id").value(contractId));

        mockMvc.perform(post("/api/internal/grc/contracts/" + contractId + "/submit")
                        .header("X-FL-User", "fl-biz-crm").header("X-FL-Tenant", TENANT))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/internal/grc/contracts/" + contractId + "/sign")
                        .header("X-FL-User", "fl-biz-crm").header("X-FL-Tenant", TENANT)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/internal/grc/contracts/" + contractId + "/effective")
                        .header("X-FL-User", "fl-biz-crm").header("X-FL-Tenant", TENANT))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/internal/grc/contracts/" + contractId + "/effective")
                        .header("X-FL-User", "fl-biz-crm").header("X-FL-Tenant", TENANT))
                .andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE tenant_id = ?
                  AND topic = 'fl.grc.contract.effective.v1'
                """, Integer.class, TENANT));
        assertEquals("PERFORMING", jdbc.queryForObject("""
                SELECT status FROM grc_contract WHERE tenant_id = ? AND id = ?
                """, String.class, TENANT, contractId));

        mockMvc.perform(post("/api/internal/grc/contracts/" + contractId + "/terminate")
                        .header("X-FL-User", "fl-biz-crm").header("X-FL-Tenant", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"客户终止\"}"))
                .andExpect(status().isOk());
        assertEquals("TERMINATED", jdbc.queryForObject("""
                SELECT status FROM grc_contract WHERE tenant_id = ? AND id = ?
                """, String.class, TENANT, contractId));
    }
}
