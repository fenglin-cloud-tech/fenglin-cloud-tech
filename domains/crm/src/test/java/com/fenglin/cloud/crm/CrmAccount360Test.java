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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 客户主数据与 360 视图：客户建档、联系人、活动时间线，
 * 以及聚合本域商机/报价/合同与只读应收发票、订单快照。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_account;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmAccount360Test {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_crm_account";
    private static final String[] PERMS = {"crm:account:read", "crm:account:write",
            "crm:opportunity:read", "crm:quote:read", "crm:contract:read"};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void seededAccount360AggregatesOwnDomainAndReadOnlySnapshots() throws Exception {
        mockMvc.perform(as(get("/api/crm/accounts/acc_demo_001/360"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.account.code").value("ACC-2026-0001"))
                .andExpect(jsonPath("$.data.account.levelLabel").value("战略客户"))
                .andExpect(jsonPath("$.data.account.scaleLabel").value("大型企业"))
                .andExpect(jsonPath("$.data.account.tags.length()").value(3))
                .andExpect(jsonPath("$.data.contacts.length()").value(2))
                .andExpect(jsonPath("$.data.contacts[0].primary").value(true))
                .andExpect(jsonPath("$.data.timeline.length()").value(2))
                .andExpect(jsonPath("$.data.opportunities.length()").value(1))
                .andExpect(jsonPath("$.data.opportunities[0].id").value("opp_demo_001"))
                .andExpect(jsonPath("$.data.quotes.length()").value(1))
                .andExpect(jsonPath("$.data.quotes[0].id").value("quote_demo_003"))
                .andExpect(jsonPath("$.data.contracts.length()").value(1))
                .andExpect(jsonPath("$.data.contracts[0].id").value("ctr_demo_002"))
                .andExpect(jsonPath("$.data.stats.opportunityCount").value(1))
                .andExpect(jsonPath("$.data.stats.openOpportunityCount").value(1))
                .andExpect(jsonPath("$.data.stats.openOpportunityAmount").value(1200000.0))
                .andExpect(jsonPath("$.data.stats.quoteCount").value(1))
                .andExpect(jsonPath("$.data.stats.approvedQuoteAmount").value(0.0))
                .andExpect(jsonPath("$.data.stats.contractCount").value(1))
                .andExpect(jsonPath("$.data.stats.signedContractAmount").value(0.0))
                .andExpect(jsonPath("$.data.invoices.length()").value(2))
                .andExpect(jsonPath("$.data.invoices[0].sourceSystem").value("FIN"))
                .andExpect(jsonPath("$.data.orders.length()").value(2))
                .andExpect(jsonPath("$.data.orders[0].sourceSystem").value("SCM"));
    }

    @Test
    void accountCreationKeepsParentGroupAndPublishesEvent() throws Exception {
        MvcResult created = mockMvc.perform(as(post("/api/crm/accounts")
                                .contentType("application/json")
                                .content(CrmTestSupport.accountBody("ACC-TEST-0001",
                                        "集成测试集团客户", "A", "acc_demo_001")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.parentAccountName").value("华东智造集团有限公司"))
                .andExpect(jsonPath("$.data.tags[0]").value("集成测试"))
                .andReturn();
        String accountId = CrmTestSupport.readId(created);

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, "fl.crm.account.created.v1"));

        mockMvc.perform(as(get("/api/crm/accounts?keyword=ACC-TEST-0001"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(accountId));
    }
}
