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
 * 商机状态机：资格 → 方案 → 谈判逐级推进；赢单只能从谈判进入且必须记录原因；
 * 输单可从任一进行中阶段进入；赢单事件只投递一次。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_opportunity;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmOpportunityStageTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_crm_opportunity";
    private static final String[] PERMS = {"crm:opportunity:read", "crm:opportunity:write",
            "crm:account:read"};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void stageAdvancesStepByStepAndWinPublishesOnce() throws Exception {
        String opportunityId = CrmTestSupport.readId(mockMvc.perform(as(
                                post("/api/crm/opportunities").contentType("application/json")
                                        .content(CrmTestSupport.opportunityBody("集成测试商机",
                                                "acc_demo_001", "500000")),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stage").value("QUALIFICATION"))
                .andExpect(jsonPath("$.data.stageLabel").value("资格确认"))
                .andExpect(jsonPath("$.data.probability").value(20))
                .andExpect(jsonPath("$.data.forecastAmount").value(100000.0))
                .andReturn());

        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/advance")
                                .contentType("application/json").content("{\"stage\":\"NEGOTIATION\"}"),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/advance")
                                .contentType("application/json").content("{\"stage\":\"SOLUTION\"}"),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stage").value("SOLUTION"))
                .andExpect(jsonPath("$.data.probability").value(40))
                .andExpect(jsonPath("$.data.forecastAmount").value(200000.0));

        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/advance")
                                .contentType("application/json")
                                .content("{\"stage\":\"NEGOTIATION\"}"),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stage").value("NEGOTIATION"))
                .andExpect(jsonPath("$.data.probability").value(60))
                .andExpect(jsonPath("$.data.forecastAmount").value(300000.0));

        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/win")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isBadRequest());

        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/win")
                                .contentType("application/json")
                                .content("{\"winReason\":\"方案与交付能力匹配\"}"),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stage").value("WON"))
                .andExpect(jsonPath("$.data.probability").value(100))
                .andExpect(jsonPath("$.data.forecastAmount").value(500000.0))
                .andExpect(jsonPath("$.data.winReason").value("方案与交付能力匹配"));

        assertEquals(1, eventCount("fl.crm.opportunity.won.v1"));

        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/win")
                                .contentType("application/json")
                                .content("{\"winReason\":\"重复赢单\"}"),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.opportunity.won.v1"));

        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/advance")
                                .contentType("application/json").content("{\"stage\":\"SOLUTION\"}"),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isConflict());
    }

    @Test
    void cannotWinBeforeNegotiationAndLoseRequiresReason() throws Exception {
        String opportunityId = CrmTestSupport.readId(mockMvc.perform(as(
                                post("/api/crm/opportunities").contentType("application/json")
                                        .content(CrmTestSupport.opportunityBody("输单测试商机",
                                                "acc_demo_003", "200000")),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isOk()).andReturn());

        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/win")
                                .contentType("application/json")
                                .content("{\"winReason\":\"跳阶段赢单\"}"),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/lose")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isBadRequest());

        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/lose")
                                .contentType("application/json")
                                .content("{\"lossReason\":\"预算削减\",\"competitor\":\"自研\"}"),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stage").value("LOST"))
                .andExpect(jsonPath("$.data.probability").value(0))
                .andExpect(jsonPath("$.data.forecastAmount").value(0.0))
                .andExpect(jsonPath("$.data.lossReason").value("预算削减"))
                .andExpect(jsonPath("$.data.closedAt").isNotEmpty());

        mockMvc.perform(as(post("/api/crm/opportunities/" + opportunityId + "/advance")
                                .contentType("application/json").content("{\"stage\":\"SOLUTION\"}"),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(get("/api/crm/opportunities/pipeline?ownerId=u_test_sales"), TENANT,
                        USER, "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stages.length()").value(5))
                .andExpect(jsonPath("$.data.openCount").isNumber());
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
