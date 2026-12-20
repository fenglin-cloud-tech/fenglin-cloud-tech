package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 事件幂等：客户建档、线索转化、商机赢单、报价审批、合同签署重复操作
 * 均返回 409 且不重复写入 Outbox。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_event;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmEventIdempotencyTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_crm_event";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void repeatedActionsDoNotDuplicateEvents() throws Exception {
        String accountId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/accounts")
                                .contentType("application/json")
                                .content(CrmTestSupport.accountBody("ACC-EVENT-0001", "事件幂等客户",
                                        "B", null)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        assertEquals(1, eventCount("fl.crm.account.created.v1"));

        String leadId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/leads")
                                .contentType("application/json")
                                .content(CrmTestSupport.leadBody("事件幂等线索", "WEBSITE", "120000")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/leads/" + leadId + "/convert")
                                .contentType("application/json")
                                .content(CrmTestSupport.convertBody(accountId, "事件幂等商机",
                                        "120000")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/leads/" + leadId + "/convert")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.lead.converted.v1"));
        assertEquals(1, eventCount("fl.crm.account.created.v1"));

        String opportunityId = CrmTestSupport.readId(mockMvc.perform(as(
                                post("/api/crm/opportunities").contentType("application/json")
                                        .content(CrmTestSupport.opportunityBody("事件幂等商机",
                                                accountId, "120000")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/advance")
                                .contentType("application/json").content("{\"stage\":\"SOLUTION\"}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/advance")
                                .contentType("application/json")
                                .content("{\"stage\":\"NEGOTIATION\"}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/win")
                                .contentType("application/json")
                                .content("{\"winReason\":\"价格与交付综合最优\"}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/win")
                                .contentType("application/json")
                                .content("{\"winReason\":\"重复赢单\"}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.opportunity.won.v1"));

        String quoteId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/quotes")
                                .contentType("application/json")
                                .content(CrmTestSupport.quoteBody(accountId, opportunityId, "0.25",
                                        1, 100000, 100000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/quotes/" + quoteId + "/submit"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/quotes/" + quoteId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/quotes/" + quoteId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.quote.approved.v1"));

        String autoQuoteId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/quotes")
                                .contentType("application/json")
                                .content(CrmTestSupport.quoteBody(accountId, opportunityId, "0.00",
                                        1, 50000, 50000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/quotes/" + autoQuoteId + "/submit"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/quotes/" + autoQuoteId + "/submit"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(2, eventCount("fl.crm.quote.approved.v1"));

        MvcResult contract = mockMvc.perform(as(post("/api/crm/contracts")
                                .contentType("application/json")
                                .content(CrmTestSupport.contractBody("事件幂等销售合同", accountId,
                                        "120000", 60000, 60000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String contractId = CrmTestSupport.readId(contract);
        mockMvc.perform(as(post("/api/crm/contracts/" + contractId + "/submit"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/contracts/" + contractId + "/sign"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/contracts/" + contractId + "/sign"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.contract.signed.v1"));
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
