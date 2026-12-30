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
import org.springframework.test.web.servlet.MvcResult;

import static com.fenglin.cloud.pm.PmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 立项审批：草稿 → 待审批 → 已立项；重复审批返回 409 且立项事件只投递一次；
 * 驳回需填写原因；章程保存自动升版并记录确认痕迹。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pm_approval;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PmProjectApprovalTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_pm_approval";
    private static final String[] PERMS = PmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Order(1)
    void projectInitiationApprovalPublishesEventOnce() throws Exception {
        MvcResult created = mockMvc.perform(as(post("/api/pm/projects")
                                .contentType("application/json")
                                .content(PmTestSupport.projectBody("集成测试交付项目", "480000",
                                        "300000", "MILESTONE")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.statusLabel").value("草稿"))
                .andExpect(jsonPath("$.data.revenueMethod").value("MILESTONE"))
                .andExpect(jsonPath("$.data.contractAmount").value(480000.0))
                .andReturn();
        String projectId = PmTestSupport.readId(created);
        String projectNo = PmTestSupport.readField(created, "projectNo");
        assertTrue(projectNo.startsWith("PRJ-"));

        mockMvc.perform(as(put("/api/pm/projects/" + projectId + "/charter")
                                .contentType("application/json")
                                .content(PmTestSupport.charterBody("DRAFT")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.status").value("DRAFT"));

        mockMvc.perform(as(put("/api/pm/projects/" + projectId + "/charter")
                                .contentType("application/json")
                                .content(PmTestSupport.charterBody("CONFIRMED")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(2))
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.statusLabel").value("已确认"))
                .andExpect(jsonPath("$.data.confirmedBy").value(USER));

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/submit"), TENANT, USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/approve")
                                .contentType("application/json").content("{\"comment\":\"立项评审通过\"}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.approvalNote").value("立项评审通过"))
                .andExpect(jsonPath("$.data.approvedBy").value(USER));
        assertEquals(1, eventCount("fl.pm.project.approved.v1"));

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.pm.project.approved.v1"));

        mockMvc.perform(as(get("/api/pm/projects/" + projectId), TENANT, USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.projectNo").value(projectNo));
    }

    @Test
    @Order(2)
    void rejectionRequiresReasonAndKeepsEventCount() throws Exception {
        String projectId = PmTestSupport.readId(mockMvc.perform(as(post("/api/pm/projects")
                                .contentType("application/json")
                                .content(PmTestSupport.projectBody("待驳回项目", "120000", "90000",
                                        "PERCENTAGE")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/submit"), TENANT, USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/reject")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isBadRequest());

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/reject")
                                .contentType("application/json")
                                .content(PmTestSupport.actionBody("预算依据不足")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.rejectReason").value("预算依据不足"));
        assertEquals(1, eventCount("fl.pm.project.approved.v1"));
    }

    @Test
    @Order(3)
    void approvalRequiresApprovePermission() throws Exception {
        String projectId = PmTestSupport.readId(mockMvc.perform(as(post("/api/pm/projects")
                                .contentType("application/json")
                                .content(PmTestSupport.projectBody("越权审批项目", "100000", "80000",
                                        "MILESTONE")),
                        TENANT, "u_pm_no_approve", "PROJECT_MEMBER", "pm:project:write"))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/submit"), TENANT,
                        "u_pm_no_approve", "PROJECT_MEMBER", "pm:project:write"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, "u_pm_no_approve", "PROJECT_MEMBER", "pm:project:read",
                        "pm:project:write"))
                .andExpect(status().isForbidden());
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
