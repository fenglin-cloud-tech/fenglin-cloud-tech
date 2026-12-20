package com.fenglin.cloud.crm;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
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
 * 销售合同：条款与分期校验、签署事件幂等、履约状态机、由已审批报价转合同。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_contract;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CrmContractSignTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_crm_contract";
    private static final String[] PERMS = {"crm:contract:read", "crm:contract:write",
            "crm:quote:read", "crm:quote:write", "crm:account:read"};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Order(1)
    void installmentTotalMustEqualContractAmount() throws Exception {
        mockMvc.perform(as(post("/api/crm/contracts").contentType("application/json")
                                .content(CrmTestSupport.contractBody("金额不一致合同",
                                        "acc_demo_001", "300000", 100000, 100000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Order(2)
    void contractSignsPerformsAndCompletesWithSingleEvent() throws Exception {
        MvcResult created = mockMvc.perform(as(post("/api/crm/contracts")
                                .contentType("application/json")
                                .content(CrmTestSupport.contractBody("集成测试销售合同",
                                        "acc_demo_001", "300000", 100000, 200000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.amount").value(300000.0))
                .andExpect(jsonPath("$.data.terms.length()").value(2))
                .andExpect(jsonPath("$.data.installments.length()").value(2))
                .andExpect(jsonPath("$.data.installments[0].status").value("PENDING"))
                .andReturn();
        String contractId = CrmTestSupport.readId(created);

        mockMvc.perform(as(post("/api/crm/contracts/" + contractId + "/sign")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/crm/contracts/" + contractId + "/submit"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        mockMvc.perform(as(post("/api/crm/contracts/" + contractId + "/sign")
                                .contentType("application/json")
                                .content("{\"comment\":\"双方完成用印\"}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SIGNED"))
                .andExpect(jsonPath("$.data.signedBy").value(USER))
                .andExpect(jsonPath("$.data.signedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.signDate").isNotEmpty());
        assertEquals(1, eventCount("fl.crm.contract.signed.v1"));

        mockMvc.perform(as(post("/api/crm/contracts/" + contractId + "/sign")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.contract.signed.v1"));

        mockMvc.perform(as(post("/api/crm/contracts/" + contractId + "/perform"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PERFORMING"));

        mockMvc.perform(as(post("/api/crm/contracts/" + contractId + "/complete"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        mockMvc.perform(as(post("/api/crm/contracts/" + contractId + "/terminate")
                                .contentType("application/json")
                                .content(CrmTestSupport.actionBody("已结束不允许终止")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
    }

    @Test
    @Order(3)
    void approvedQuoteConvertsToContractOnce() throws Exception {
        MvcResult quote = mockMvc.perform(as(post("/api/crm/quotes")
                                .contentType("application/json")
                                .content(CrmTestSupport.quoteBody("acc_demo_002", "opp_demo_002",
                                        "0.00", 1, 100000, 100000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String quoteId = CrmTestSupport.readId(quote);

        mockMvc.perform(as(post("/api/crm/quotes/" + quoteId + "/submit"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        MvcResult contract = mockMvc.perform(as(post("/api/crm/quotes/" + quoteId + "/convert")
                                .contentType("application/json")
                                .content(CrmTestSupport.contractBodyWithTerms("acc_demo_002",
                                        "100000")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.amount").value(100000.0))
                .andExpect(jsonPath("$.data.accountId").value("acc_demo_002"))
                .andExpect(jsonPath("$.data.quoteId").value(quoteId))
                .andExpect(jsonPath("$.data.installments.length()").value(1))
                .andReturn();
        String contractId = CrmTestSupport.readId(contract);

        mockMvc.perform(as(get("/api/crm/quotes/" + quoteId), TENANT, USER, "SALES_MANAGER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.convertedContractId").value(contractId));

        mockMvc.perform(as(post("/api/crm/quotes/" + quoteId + "/convert")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
