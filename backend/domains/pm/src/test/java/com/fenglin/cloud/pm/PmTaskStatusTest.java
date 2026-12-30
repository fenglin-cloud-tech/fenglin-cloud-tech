package com.fenglin.cloud.pm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static com.fenglin.cloud.pm.PmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 计划与执行：WBS 层级、任务状态与进度（已完成不可回退）、里程碑达成事件与依赖、
 * 计划基线快照与批准、里程碑达成自动确认收入。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pm_task;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class PmTaskStatusTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_pm_task";
    private static final String[] PERMS = PmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void taskStatusMilestoneDependencyAndBaseline() throws Exception {
        String projectId = approvedProject();

        String rootWbs = PmTestSupport.readId(mockMvc.perform(as(
                                post("/api/pm/projects/" + projectId + "/wbs")
                                        .contentType("application/json")
                                        .content(PmTestSupport.wbsBody("1", "项目启动", null)),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.level").value(1))
                .andReturn());
        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/wbs")
                                .contentType("application/json")
                                .content(PmTestSupport.wbsBody("1.1", "现状调研", rootWbs)),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.level").value(2))
                .andExpect(jsonPath("$.data.parentId").value(rootWbs));

        String taskId = PmTestSupport.readId(mockMvc.perform(as(
                                post("/api/pm/projects/" + projectId + "/tasks")
                                        .contentType("application/json")
                                        .content(PmTestSupport.taskBody("需求调研", rootWbs, "80")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("TODO"))
                .andExpect(jsonPath("$.data.progress").value(0))
                .andExpect(jsonPath("$.data.estimatedHours").value(80.0))
                .andReturn());

        mockMvc.perform(as(post("/api/pm/tasks/" + taskId + "/status")
                                .contentType("application/json")
                                .content("{\"status\":\"IN_PROGRESS\",\"progress\":30}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.data.progress").value(30));

        mockMvc.perform(as(post("/api/pm/tasks/" + taskId + "/status")
                                .contentType("application/json")
                                .content("{\"status\":\"BLOCKED\",\"progress\":30}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("BLOCKED"));

        mockMvc.perform(as(post("/api/pm/tasks/" + taskId + "/status")
                                .contentType("application/json").content("{\"status\":\"DONE\"}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DONE"))
                .andExpect(jsonPath("$.data.progress").value(100))
                .andExpect(jsonPath("$.data.actualEnd").isNotEmpty());

        mockMvc.perform(as(post("/api/pm/tasks/" + taskId + "/status")
                                .contentType("application/json").content("{\"status\":\"TODO\"}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());

        String milestoneId = PmTestSupport.readId(mockMvc.perform(as(
                                post("/api/pm/projects/" + projectId + "/milestones")
                                        .contentType("application/json")
                                        .content(PmTestSupport.milestoneBody("调研完成",
                                                "2027-02-15", "120000")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PLANNED"))
                .andReturn());

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/dependencies")
                                .contentType("application/json")
                                .content("""
                                        {"predecessorType":"TASK","predecessorId":"%s",
                                         "successorType":"MILESTONE","successorId":"%s",
                                         "dependencyType":"FS","lagDays":0}
                                        """.formatted(taskId, milestoneId)),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.predecessorName").value("需求调研"))
                .andExpect(jsonPath("$.data.successorName").value("调研完成"));

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/milestones/"
                                + milestoneId + "/reach")
                                .contentType("application/json")
                                .content("{\"actualDate\":\"2027-02-14\"}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REACHED"))
                .andExpect(jsonPath("$.data.actualDate").value("2027-02-14"));
        assertEquals(1, eventCount("fl.pm.milestone.reached.v1"));
        assertEquals(1, eventCount("fl.pm.revenue.recognized.v1"));

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/milestones/"
                                + milestoneId + "/reach")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.pm.milestone.reached.v1"));
        assertEquals(1, eventCount("fl.pm.revenue.recognized.v1"));

        MvcResult baseline = mockMvc.perform(as(
                                post("/api/pm/projects/" + projectId + "/baselines")
                                        .contentType("application/json")
                                        .content("""
                                                {"name":"V1 执行基线","baselineDate":"2027-01-02",
                                                 "description":"测试基线"}
                                                """),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.totalHours").value(80.0))
                .andExpect(jsonPath("$.data.totalCost").value(20800.0))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andReturn();
        String baselineId = PmTestSupport.readId(baseline);

        mockMvc.perform(as(post("/api/pm/baselines/" + baselineId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.statusLabel").value("已批准"));
    }

    private String approvedProject() throws Exception {
        String projectId = PmTestSupport.readId(mockMvc.perform(as(post("/api/pm/projects")
                                .contentType("application/json")
                                .content(PmTestSupport.projectBody("执行测试项目", "480000", "300000",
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
