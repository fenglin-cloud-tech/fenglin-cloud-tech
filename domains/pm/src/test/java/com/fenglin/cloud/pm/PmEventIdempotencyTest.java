package com.fenglin.cloud.pm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.pm.PmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 事件幂等：立项审批、工时审批、里程碑达成、收入确认重复操作均返回 409，
 * Outbox 中对应 topic 只保留一条记录，且事件信封携带租户信息。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pm_event;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class PmEventIdempotencyTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_pm_event";
    private static final String[] PERMS = PmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void repeatedActionsDoNotDuplicateEvents() throws Exception {
        String projectId = PmTestSupport.readId(mockMvc.perform(as(post("/api/pm/projects")
                                .contentType("application/json")
                                .content(PmTestSupport.projectBody("事件幂等项目", "600000", "400000",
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
        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.pm.project.approved.v1"));
        assertTrue(outboxPayloadContains("fl.pm.project.approved.v1", TENANT));

        String timesheetId = PmTestSupport.readId(mockMvc.perform(as(post("/api/pm/timesheets")
                                .contentType("application/json")
                                .content(PmTestSupport.timesheetBody(projectId, "2027-02-01", null,
                                        "8")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/pm/timesheets/" + timesheetId + "/submit"), TENANT, USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/pm/timesheets/" + timesheetId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/pm/timesheets/" + timesheetId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.pm.timesheet.approved.v1"));
        assertEquals(1, eventCount("fl.pm.cost.posted.v1"));

        String milestoneId = PmTestSupport.readId(mockMvc.perform(as(
                                post("/api/pm/projects/" + projectId + "/milestones")
                                        .contentType("application/json")
                                        .content(PmTestSupport.milestoneBody("幂等里程碑",
                                                "2027-03-15", "300000")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/milestones/"
                                + milestoneId + "/reach")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/milestones/"
                                + milestoneId + "/reach")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.pm.milestone.reached.v1"));
        assertEquals(1, eventCount("fl.pm.revenue.recognized.v1"));
        assertTrue(outboxPayloadContains("fl.pm.revenue.recognized.v1", TENANT));

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/revenues")
                                .contentType("application/json")
                                .content(PmTestSupport.milestoneRevenueBody(milestoneId,
                                        "300000.00")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.pm.revenue.recognized.v1"));
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }

    private boolean outboxPayloadContains(String topic, String tenantId) {
        Integer value = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?
                """, Integer.class, topic, "%" + tenantId + "%");
        return value != null && value > 0;
    }
}
