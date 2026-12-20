package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 冒烟：线索 → 转客户 → 商机推进 → 报价 → 折扣审批 → 转销售合同 → 签署，
 * 并校验客户 360 聚合结果。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmSmokeTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_crm_smoke";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void leadToSignedContractAndAccount360() throws Exception {
        String leadId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/leads")
                                .contentType("application/json")
                                .content(CrmTestSupport.leadBody("冒烟新能源客户", "EXHIBITION",
                                        "160000")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/leads/" + leadId + "/qualify"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());

        MvcResult conversion = mockMvc.perform(as(post("/api/crm/leads/" + leadId + "/convert")
                                .contentType("application/json")
                                .content(CrmTestSupport.convertBody(null, "冒烟智能工厂项目",
                                        "160000")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.opportunity.stage").value("QUALIFICATION"))
                .andReturn();
        String accountId = CrmTestSupport.readPath(conversion, "account", "id");
        String opportunityId = CrmTestSupport.readPath(conversion, "opportunity", "id");

        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/advance")
                                .contentType("application/json").content("{\"stage\":\"SOLUTION\"}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/advance")
                                .contentType("application/json")
                                .content("{\"stage\":\"NEGOTIATION\"}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.forecastAmount").value(96000.0));

        String quoteId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/quotes")
                                .contentType("application/json")
                                .content(CrmTestSupport.quoteBody(accountId, opportunityId, "0.20",
                                        2, 100000, 100000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAmount").value(160000.0))
                .andReturn());
        mockMvc.perform(as(post("/api/crm/quotes/" + quoteId + "/submit"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
        mockMvc.perform(as(post("/api/crm/quotes/" + quoteId + "/approve")
                                .contentType("application/json")
                                .content("{\"comment\":\"冒烟审批通过\"}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        String contractId = CrmTestSupport.readId(mockMvc.perform(as(
                                post("/api/crm/quotes/" + quoteId + "/convert")
                                        .contentType("application/json")
                                        .content(CrmTestSupport.contractBodyWithTerms(accountId,
                                                "160000")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.amount").value(160000.0))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn());
        mockMvc.perform(as(post("/api/crm/contracts/" + contractId + "/submit"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/contracts/" + contractId + "/sign")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SIGNED"));

        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/win")
                                .contentType("application/json")
                                .content("{\"winReason\":\"方案与价格综合最优\"}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stage").value("WON"))
                .andExpect(jsonPath("$.data.forecastAmount").value(160000.0));

        mockMvc.perform(as(get("/api/crm/accounts/" + accountId + "/360"), TENANT,
                        USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stats.opportunityCount").value(1))
                .andExpect(jsonPath("$.data.stats.openOpportunityCount").value(0))
                .andExpect(jsonPath("$.data.stats.wonOpportunityAmount").value(160000.0))
                .andExpect(jsonPath("$.data.stats.quoteCount").value(1))
                .andExpect(jsonPath("$.data.stats.approvedQuoteAmount").value(160000.0))
                .andExpect(jsonPath("$.data.stats.contractCount").value(1))
                .andExpect(jsonPath("$.data.stats.signedContractAmount").value(160000.0))
                .andExpect(jsonPath("$.data.timeline.length()").value(0))
                .andExpect(jsonPath("$.data.contracts[0].grcContractId").doesNotExist());
    }
}
