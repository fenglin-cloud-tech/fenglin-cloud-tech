package com.fenglin.cloud.pm;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.pm.PmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 成本与收入：成本录入与入账事件、里程碑达成自动确认收入与重复确认防护、
 * 完工百分比累计不超过 100%、开票计划与项目损益（收入 − 人工 − 费用 − 采购 = 毛利）。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pm_finance;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PmFinanceTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_pm_finance";
    private static final String[] PERMS = PmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Order(1)
    void profitLossAggregatesSeedCostsAndRevenue() throws Exception {
        mockMvc.perform(as(get("/api/pm/projects/pm_demo_001/profit-loss"), TENANT, USER,
                        "PROJECT_MANAGER", "pm:project:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.projectNo").value("PRJ-2026-0001"))
                .andExpect(jsonPath("$.data.contractAmount").value(1200000.0))
                .andExpect(jsonPath("$.data.recognizedRevenue").value(180000.0))
                .andExpect(jsonPath("$.data.laborCost").value(10000.0))
                .andExpect(jsonPath("$.data.expenseCost").value(8000.0))
                .andExpect(jsonPath("$.data.purchaseCost").value(12000.0))
                .andExpect(jsonPath("$.data.otherCost").value(0.0))
                .andExpect(jsonPath("$.data.totalCost").value(30000.0))
                .andExpect(jsonPath("$.data.grossProfit").value(150000.0))
                .andExpect(jsonPath("$.data.grossMargin").value(0.8333))
                .andExpect(jsonPath("$.data.invoicedAmount").value(180000.0))
                .andExpect(jsonPath("$.data.budgetVariance").value(870000.0))
                .andExpect(jsonPath("$.data.budgets.length()").value(4));
    }

    @Test
    @Order(2)
    void manualCostPostsEventAndChangesProfit() throws Exception {
        mockMvc.perform(as(post("/api/pm/projects/pm_demo_001/costs")
                                .contentType("application/json")
                                .content(PmTestSupport.costBody("EXPENSE", "5000")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.costType").value("EXPENSE"))
                .andExpect(jsonPath("$.data.costTypeLabel").value("费用成本"))
                .andExpect(jsonPath("$.data.amount").value(5000.0))
                .andExpect(jsonPath("$.data.sourceType").value("MANUAL"));
        assertEquals(1, eventCount("fl.pm.cost.posted.v1"));

        mockMvc.perform(as(post("/api/pm/projects/pm_demo_001/costs")
                                .contentType("application/json")
                                .content(PmTestSupport.costBody("LABOR", "1000")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isBadRequest());

        mockMvc.perform(as(get("/api/pm/projects/pm_demo_001/profit-loss"), TENANT, USER,
                        "PROJECT_MANAGER", "pm:project:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCost").value(35000.0))
                .andExpect(jsonPath("$.data.grossProfit").value(145000.0));
    }

    @Test
    @Order(3)
    void milestoneReachAutoRecognizesRevenueOnlyOnce() throws Exception {
        mockMvc.perform(as(post("/api/pm/projects/" + "pm_demo_001" + "/milestones/"
                                + "ms_demo_002/reach")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REACHED"));
        assertEquals(1, eventCount("fl.pm.milestone.reached.v1"));
        assertEquals(1, eventCount("fl.pm.revenue.recognized.v1"));

        mockMvc.perform(as(post("/api/pm/projects/pm_demo_001/revenues")
                                .contentType("application/json")
                                .content(PmTestSupport.milestoneRevenueBody("ms_demo_002",
                                        "600000.00")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.pm.revenue.recognized.v1"));
    }

    @Test
    @Order(4)
    void percentageRevenueCannotExceedOneHundredPercent() throws Exception {
        mockMvc.perform(as(post("/api/pm/projects/pm_demo_002/revenues")
                                .contentType("application/json")
                                .content(PmTestSupport.percentageRevenueBody("0.30")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.method").value("PERCENTAGE"))
                .andExpect(jsonPath("$.data.percent").value(0.3))
                .andExpect(jsonPath("$.data.amount").value(150000.0));

        mockMvc.perform(as(post("/api/pm/projects/pm_demo_002/revenues")
                                .contentType("application/json")
                                .content(PmTestSupport.percentageRevenueBody("0.60")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/pm/projects/pm_demo_002/revenues")
                                .contentType("application/json")
                                .content(PmTestSupport.milestoneRevenueBody("ms_demo_004",
                                        "100000.00")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Order(5)
    void invoicePlanCanBeIssuedOnlyOnce() throws Exception {
        String planId = PmTestSupport.readId(mockMvc.perform(as(
                                post("/api/pm/projects/pm_demo_001/invoice-plans")
                                        .contentType("application/json")
                                        .content(PmTestSupport.invoicePlanBody("补充尾款", "1000")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PLANNED"))
                .andExpect(jsonPath("$.data.seqNo").value(4))
                .andReturn());

        mockMvc.perform(as(post("/api/pm/invoice-plans/" + planId + "/issue")
                                .contentType("application/json")
                                .content("{\"invoiceNo\":\"INV-2027-TEST\"}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("INVOICED"))
                .andExpect(jsonPath("$.data.invoiceNo").value("INV-2027-TEST"));

        mockMvc.perform(as(post("/api/pm/invoice-plans/" + planId + "/issue")
                                .contentType("application/json")
                                .content("{\"invoiceNo\":\"INV-2027-TEST\"}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());
    }

    @Test
    @Order(6)
    void costAndRevenueWriteRequireOwnPermission() throws Exception {
        mockMvc.perform(as(post("/api/pm/projects/pm_demo_001/costs")
                                .contentType("application/json")
                                .content(PmTestSupport.costBody("EXPENSE", "100")),
                        TENANT, "u_pm_readonly", "FINANCE_VIEWER", "pm:project:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/pm/projects/pm_demo_002/revenues")
                                .contentType("application/json")
                                .content(PmTestSupport.percentageRevenueBody("0.10")),
                        TENANT, "u_pm_readonly", "FINANCE_VIEWER", "pm:project:read"))
                .andExpect(status().isForbidden());
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
