package com.fenglin.cloud.pm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static com.fenglin.cloud.pm.PmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 工时审批：填报草稿 → 提交 → 审批通过后按费率归集人工成本、回写任务实际工时，
 * 并投递工时审批与成本入账事件；重复审批返回 409 且事件不重复。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pm_timesheet;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class PmTimesheetApprovalTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_pm_timesheet";
    private static final String[] PERMS = PmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void timesheetApprovalCollectsLaborCostAndWritesBackActualHours() throws Exception {
        String projectId = approvedProject();
        String taskId = PmTestSupport.readId(mockMvc.perform(as(
                                post("/api/pm/projects/" + projectId + "/tasks")
                                        .contentType("application/json")
                                        .content(PmTestSupport.taskBody("工时测试任务", null, "40")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());

        String timesheetId = PmTestSupport.readId(mockMvc.perform(as(post("/api/pm/timesheets")
                                .contentType("application/json")
                                .content(PmTestSupport.timesheetBody(projectId, "2027-02-01",
                                        taskId, "8")),
                        TENANT, "u_pm_member", "PROJECT_MEMBER", "pm:timesheet:write",
                        "pm:project:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.totalHours").value(8.0))
                .andExpect(jsonPath("$.data.laborCost").value(2080.0))
                .andExpect(jsonPath("$.data.entries.length()").value(1))
                .andExpect(jsonPath("$.data.entries[0].hourlyRate").value(260.0))
                .andReturn());

        mockMvc.perform(as(post("/api/pm/timesheets/" + timesheetId + "/submit"), TENANT, USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"));

        mockMvc.perform(as(post("/api/pm/timesheets/" + timesheetId + "/approve")
                                .contentType("application/json").content("{\"comment\":\"工时核验通过\"}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.statusLabel").value("已审批"))
                .andExpect(jsonPath("$.data.approver").value(USER));

        assertEquals(1, eventCount("fl.pm.timesheet.approved.v1"));
        assertEquals(1, eventCount("fl.pm.cost.posted.v1"));

        Integer costRows = jdbc.queryForObject("""
                SELECT COUNT(*) FROM pm_cost_entry
                WHERE tenant_id = ? AND source_type = 'TIMESHEET' AND source_id = ?
                  AND cost_type = 'LABOR'
                """, Integer.class, TENANT, timesheetId);
        assertEquals(1, costRows);
        BigDecimal costAmount = jdbc.queryForObject("""
                SELECT amount FROM pm_cost_entry
                WHERE tenant_id = ? AND source_type = 'TIMESHEET' AND source_id = ?
                """, BigDecimal.class, TENANT, timesheetId);
        assertEquals(0, new BigDecimal("2080.00").compareTo(costAmount));

        BigDecimal actualHours = jdbc.queryForObject(
                "SELECT actual_hours FROM pm_task WHERE tenant_id = ? AND id = ?",
                BigDecimal.class, TENANT, taskId);
        assertEquals(0, new BigDecimal("8.00").compareTo(actualHours));

        mockMvc.perform(as(post("/api/pm/timesheets/" + timesheetId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.pm.timesheet.approved.v1"));
        assertEquals(1, eventCount("fl.pm.cost.posted.v1"));
    }

    @Test
    void rejectionRequiresReasonAndCannotBeApproved() throws Exception {
        String projectId = approvedProject();
        String timesheetId = PmTestSupport.readId(mockMvc.perform(as(post("/api/pm/timesheets")
                                .contentType("application/json")
                                .content(PmTestSupport.timesheetBody(projectId, "2027-03-01", null,
                                        "6")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/pm/timesheets/" + timesheetId + "/submit"), TENANT, USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/pm/timesheets/" + timesheetId + "/reject")
                                .contentType("application/json")
                                .content(PmTestSupport.actionBody("工时内容描述不完整")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.rejectReason").value("工时内容描述不完整"));

        mockMvc.perform(as(post("/api/pm/timesheets/" + timesheetId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/pm/timesheets/" + timesheetId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, "u_pm_member", "PROJECT_MEMBER", "pm:timesheet:write"))
                .andExpect(status().isForbidden());
    }

    private String approvedProject() throws Exception {
        String projectId = PmTestSupport.readId(mockMvc.perform(as(post("/api/pm/projects")
                                .contentType("application/json")
                                .content(PmTestSupport.projectBody("工时测试项目", "480000", "300000",
                                        "MILESTONE")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/submit"), TENANT, USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        return projectId;
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
