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
import static com.fenglin.cloud.pm.PmTestSupport.readId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 施工进度：WBS 进度填报按 WBS+计量期唯一、累计进度不超过 100%、审批幂等；
 * 形象进度按节点+计量期唯一且只能确认一次，项目产值汇总联动 WBS 与形象进度。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pm_construction_progress;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PmConstructionProgressTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_pm_progress";
    private static final String[] PERMS = PmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private static String projectId;
    private static String wbsId;

    @Test
    @Order(1)
    void wbsProgressIsUniquePerPeriodAndApprovedOnlyOnce() throws Exception {
        projectId = createApprovedProject("建筑施工进度项目", "1000000", "800000");
        wbsId = readId(mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/wbs")
                                .contentType("application/json")
                                .content(PmTestSupport.wbsBody("1", "主体结构", null)),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn());

        String reportId = readId(mockMvc.perform(as(post("/api/pm/projects/" + projectId
                                + "/wbs-progress")
                                .contentType("application/json")
                                .content(PmTestSupport.wbsProgressBody(wbsId, "2026-12", "0.40")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.reportedPercent").value(0.4))
                .andExpect(jsonPath("$.data.cumulativePercent").value(0.4))
                .andReturn());

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/wbs-progress")
                                .contentType("application/json")
                                .content(PmTestSupport.wbsProgressBody(wbsId, "2026-12", "0.10")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/pm/wbs-progress/" + reportId + "/submit"), TENANT, USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"));

        mockMvc.perform(as(post("/api/pm/wbs-progress/" + reportId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.cumulativePercent").value(0.4));
        assertEquals(1, eventCount("fl.pm.wbs_progress.approved.v1"));

        mockMvc.perform(as(post("/api/pm/wbs-progress/" + reportId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.pm.wbs_progress.approved.v1"));
    }

    @Test
    @Order(2)
    void cumulativeProgressCannotExceedOneHundredPercent() throws Exception {
        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/wbs-progress")
                                .contentType("application/json")
                                .content(PmTestSupport.wbsProgressBody(wbsId, "2027-01", "0.70")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isBadRequest());

        String reportId = readId(mockMvc.perform(as(post("/api/pm/projects/" + projectId
                                + "/wbs-progress")
                                .contentType("application/json")
                                .content(PmTestSupport.wbsProgressBody(wbsId, "2027-01", "0.60")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cumulativePercent").value(1.0))
                .andReturn());

        mockMvc.perform(as(post("/api/pm/wbs-progress/" + reportId + "/submit"), TENANT, USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/pm/wbs-progress/" + reportId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(as(get("/api/pm/projects/" + projectId + "/output-value"), TENANT, USER,
                        "PROJECT_MANAGER", "pm:project:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.wbsProgress").value(1.0));
    }

    @Test
    @Order(3)
    void visualProgressIsUniquePerNodeAndConfirmedOnce() throws Exception {
        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/visual-progress")
                                .contentType("application/json")
                                .content(PmTestSupport.visualProgressBody("2026-12", "主体结构",
                                        "0.80", "0.75")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.actualPercent").value(0.75));

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/visual-progress")
                                .contentType("application/json")
                                .content(PmTestSupport.visualProgressBody("2026-12", "主体结构",
                                        "0.80", "0.78")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());

        String progressId = readId(mockMvc.perform(as(post("/api/pm/projects/" + projectId
                                + "/visual-progress")
                                .contentType("application/json")
                                .content(PmTestSupport.visualProgressBody("2027-01", "二次结构",
                                        "0.90", "0.70")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(as(post("/api/pm/visual-progress/" + progressId + "/confirm"), TENANT,
                        USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        mockMvc.perform(as(post("/api/pm/visual-progress/" + progressId + "/confirm"), TENANT,
                        USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(get("/api/pm/projects/" + projectId + "/output-value"), TENANT, USER,
                        "PROJECT_MANAGER", "pm:project:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.visualProgress").value(0.7));
    }

    @Test
    @Order(4)
    void rejectedProgressDoesNotCountTowardsCumulative() throws Exception {
        // 累计已达 100%，新增填报在创建阶段即被拒绝；驳回路径使用另一个 WBS 验证。
        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/wbs-progress")
                                .contentType("application/json")
                                .content(PmTestSupport.wbsProgressBody(wbsId, "2027-02", "0.10")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isBadRequest());

        String secondWbs = readId(mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/wbs")
                                .contentType("application/json")
                                .content(PmTestSupport.wbsBody("2", "机电安装", null)),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn());
        String rejectedId = readId(mockMvc.perform(as(post("/api/pm/projects/" + projectId
                                + "/wbs-progress")
                                .contentType("application/json")
                                .content(PmTestSupport.wbsProgressBody(secondWbs, "2027-02", "0.30")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(as(post("/api/pm/wbs-progress/" + rejectedId + "/submit"), TENANT, USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/pm/wbs-progress/" + rejectedId + "/reject")
                                .contentType("application/json")
                                .content(PmTestSupport.actionBody("")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isBadRequest());
        mockMvc.perform(as(post("/api/pm/wbs-progress/" + rejectedId + "/reject")
                                .contentType("application/json")
                                .content(PmTestSupport.actionBody("形象进度佐证不足")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));

        mockMvc.perform(as(get("/api/pm/projects/" + projectId + "/wbs-progress"), TENANT, USER,
                        "PROJECT_MANAGER", "pm:project:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/wbs-progress")
                                .contentType("application/json")
                                .content(PmTestSupport.wbsProgressBody(secondWbs, "2027-02", "0.20")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(rejectedId))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.cumulativePercent").value(0.2));
    }

    private String createApprovedProject(String name, String contract, String budget)
            throws Exception {
        String id = readId(mockMvc.perform(as(post("/api/pm/projects")
                                .contentType("application/json")
                                .content(PmTestSupport.projectBody(name, contract, budget,
                                        "MILESTONE")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(as(post("/api/pm/projects/" + id + "/submit"), TENANT, USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/pm/projects/" + id + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        return id;
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
