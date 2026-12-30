package com.fenglin.cloud.pm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static com.fenglin.cloud.pm.PmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 冒烟：立项 → 章程 → WBS/任务 → 里程碑/依赖 → 基线 → 工时审批 → 成本录入 →
 * 里程碑达成自动确认收入 → 开票 → 项目损益，校验收入、成本与毛利率闭环。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pm_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class PmSmokeTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_pm_smoke";
    private static final String[] PERMS = PmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void projectInitiationToProfitLoss() throws Exception {
        String projectId = PmTestSupport.readId(mockMvc.perform(as(post("/api/pm/projects")
                                .contentType("application/json")
                                .content(PmTestSupport.projectBody("冒烟交付项目", "1000000",
                                        "700000", "MILESTONE")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn());

        mockMvc.perform(as(put("/api/pm/projects/" + projectId + "/charter")
                                .contentType("application/json")
                                .content(PmTestSupport.charterBody("CONFIRMED")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/submit"), TENANT, USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/approve")
                                .contentType("application/json")
                                .content("{\"comment\":\"冒烟立项通过\"}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        String wbsId = PmTestSupport.readId(mockMvc.perform(as(
                                post("/api/pm/projects/" + projectId + "/wbs")
                                        .contentType("application/json")
                                        .content(PmTestSupport.wbsBody("1", "实施阶段", null)),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        String taskId = PmTestSupport.readId(mockMvc.perform(as(
                                post("/api/pm/projects/" + projectId + "/tasks")
                                        .contentType("application/json")
                                        .content(PmTestSupport.taskBody("实施任务", wbsId, "100")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        String milestoneId = PmTestSupport.readId(mockMvc.perform(as(
                                post("/api/pm/projects/" + projectId + "/milestones")
                                        .contentType("application/json")
                                        .content(PmTestSupport.milestoneBody("上线里程碑",
                                                "2027-04-30", "250000")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/dependencies")
                                .contentType("application/json")
                                .content("""
                                        {"predecessorType":"TASK","predecessorId":"%s",
                                         "successorType":"MILESTONE","successorId":"%s",
                                         "dependencyType":"FS"}
                                        """.formatted(taskId, milestoneId)),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());

        String baselineId = PmTestSupport.readId(mockMvc.perform(as(
                                post("/api/pm/projects/" + projectId + "/baselines")
                                        .contentType("application/json")
                                        .content("{\"name\":\"冒烟基线\"}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalHours").value(100.0))
                .andExpect(jsonPath("$.data.totalCost").value(26000.0))
                .andReturn());
        mockMvc.perform(as(post("/api/pm/baselines/" + baselineId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        String timesheetId = PmTestSupport.readId(mockMvc.perform(as(post("/api/pm/timesheets")
                                .contentType("application/json")
                                .content(PmTestSupport.timesheetBody(projectId, "2027-04-05",
                                        taskId, "10")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.laborCost").value(2600.0))
                .andReturn());
        mockMvc.perform(as(post("/api/pm/timesheets/" + timesheetId + "/submit"), TENANT, USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/pm/timesheets/" + timesheetId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/costs")
                                .contentType("application/json")
                                .content(PmTestSupport.costBody("PURCHASE", "5000")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.amount").value(5000.0));

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/milestones/"
                                + milestoneId + "/reach")
                                .contentType("application/json")
                                .content("{\"actualDate\":\"2027-04-28\"}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REACHED"));

        String planId = PmTestSupport.readId(mockMvc.perform(as(
                                post("/api/pm/projects/" + projectId + "/invoice-plans")
                                        .contentType("application/json")
                                        .content(PmTestSupport.invoicePlanBody("上线款", "250000")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/pm/invoice-plans/" + planId + "/issue")
                                .contentType("application/json")
                                .content("{\"invoiceNo\":\"INV-2027-SMOKE\"}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("INVOICED"));

        mockMvc.perform(as(MockMvcRequestBuilders
                                .get("/api/pm/projects/" + projectId + "/profit-loss"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recognizedRevenue").value(250000.0))
                .andExpect(jsonPath("$.data.laborCost").value(2600.0))
                .andExpect(jsonPath("$.data.purchaseCost").value(5000.0))
                .andExpect(jsonPath("$.data.totalCost").value(7600.0))
                .andExpect(jsonPath("$.data.grossProfit").value(242400.0))
                .andExpect(jsonPath("$.data.grossMargin").value(0.9696))
                .andExpect(jsonPath("$.data.invoicedAmount").value(250000.0))
                .andExpect(jsonPath("$.data.budgetVariance").value(692400.0));

        assertEquals(1, eventCount("fl.pm.project.approved.v1"));
        assertEquals(1, eventCount("fl.pm.milestone.reached.v1"));
        assertEquals(1, eventCount("fl.pm.timesheet.approved.v1"));
        assertEquals(2, eventCount("fl.pm.cost.posted.v1"));
        assertEquals(1, eventCount("fl.pm.revenue.recognized.v1"));
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
