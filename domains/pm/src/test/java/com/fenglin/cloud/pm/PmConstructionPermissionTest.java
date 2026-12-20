package com.fenglin.cloud.pm;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.pm.PmTestSupport.as;
import static com.fenglin.cloud.pm.PmTestSupport.readId;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 施工计量越权防护：进度填报、计量编制、计量审批、变更审批、分包结算权限相互独立，
 * 缺少身份或租户上下文拒绝，跨租户不可读取项目施工数据。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pm_construction_permission;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PmConstructionPermissionTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_pm_construction";
    private static final String[] PERMS = PmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    private static String projectId;
    private static String boqId;

    @Test
    @Order(1)
    void constructionOperationsRequireDedicatedPermissions() throws Exception {
        projectId = createApprovedProject();
        boqId = readId(mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/boq-items")
                                .contentType("application/json")
                                .content(PmTestSupport.boqBody("A-001", "主体工程", "m3", "100",
                                        "1000")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(as(get("/api/pm/projects/" + projectId + "/boq-items"), TENANT, USER,
                        "VIEWER", "pm:project:read"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/boq-items")
                                .contentType("application/json")
                                .content(PmTestSupport.boqBody("A-002", "越权清单", "m3", "1", "1")),
                        TENANT, USER, "VIEWER", "pm:project:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/pm/measurement/sheets")
                                .contentType("application/json")
                                .content(PmTestSupport.measurementSheetBody(projectId, "2026-12",
                                        "0.05", PmTestSupport.boqLine(boqId, "60"))),
                        TENANT, "u_pm_writer", "PROJECT_MANAGER", "pm:project:write"))
                .andExpect(status().isForbidden());

        String sheetId = readId(mockMvc.perform(as(post("/api/pm/measurement/sheets")
                                .contentType("application/json")
                                .content(PmTestSupport.measurementSheetBody(projectId, "2026-12",
                                        "0.05", PmTestSupport.boqLine(boqId, "60"))),
                        TENANT, "u_pm_revenue", "FINANCE", "pm:revenue:write"))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(as(post("/api/pm/measurement/sheets/" + sheetId + "/submit"), TENANT,
                        "u_pm_revenue", "FINANCE", "pm:revenue:write"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/pm/measurement/sheets/" + sheetId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, "u_pm_revenue", "FINANCE", "pm:revenue:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/pm/measurement/sheets/" + sheetId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, "u_pm_approver", "PROJECT_MANAGER", "pm:project:approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        String wbsId = readId(mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/wbs")
                                .contentType("application/json")
                                .content(PmTestSupport.wbsBody("1", "主体结构", null)),
                        TENANT, USER, "PROJECT_MANAGER", "pm:project:write"))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/wbs-progress")
                                .contentType("application/json")
                                .content(PmTestSupport.wbsProgressBody(wbsId, "2026-12", "0.30")),
                        TENANT, USER, "PROJECT_MANAGER", "pm:project:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/wbs-progress")
                                .contentType("application/json")
                                .content(PmTestSupport.wbsProgressBody(wbsId, "2026-12", "0.30")),
                        TENANT, USER, "PROJECT_MEMBER", "pm:task:write"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/change-orders")
                                .contentType("application/json")
                                .content(PmTestSupport.changeOrderBody("VISA", "越权签证", boqId,
                                        "1", "1000")),
                        TENANT, USER, "PROJECT_MEMBER", "pm:task:write"))
                .andExpect(status().isForbidden());

        String changeId = readId(mockMvc.perform(as(post("/api/pm/projects/" + projectId
                                + "/change-orders")
                                .contentType("application/json")
                                .content(PmTestSupport.changeOrderBody("VISA", "正常签证", boqId,
                                        "1", "1000")),
                        TENANT, USER, "PROJECT_MANAGER", "pm:project:write"))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(as(post("/api/pm/change-orders/" + changeId + "/submit"), TENANT, USER,
                        "PROJECT_MANAGER", "pm:project:write"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/pm/change-orders/" + changeId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", "pm:project:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/subcontracts")
                                .contentType("application/json")
                                .content(PmTestSupport.subcontractBody("SUB-PERM-001", "劳务公司",
                                        "劳务分包", "100000", "0.05")),
                        TENANT, USER, "PROJECT_MANAGER", "pm:project:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/subcontracts")
                                .contentType("application/json")
                                .content(PmTestSupport.subcontractBody("SUB-PERM-001", "劳务公司",
                                        "劳务分包", "100000", "0.05")),
                        TENANT, USER, "COST_MANAGER", "pm:cost:write"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/pm/settlements/sset_nonexistent/confirm"), TENANT, USER,
                        "COST_MANAGER", "pm:cost:write"))
                .andExpect(status().isForbidden());
    }

    @Test
    @Order(2)
    void crossTenantCannotReadConstructionData() throws Exception {
        mockMvc.perform(as(get("/api/pm/projects/" + projectId + "/boq-items"), "tnt_second",
                        "u_second_reader", "VIEWER", "pm:project:read"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/pm/projects/" + projectId + "/boq-items"))
                .andExpect(status().isUnauthorized());
    }

    private String createApprovedProject() throws Exception {
        String id = readId(mockMvc.perform(as(post("/api/pm/projects")
                                .contentType("application/json")
                                .content(PmTestSupport.projectBody("施工越权测试项目", "1000000",
                                        "800000", "MILESTONE")),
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
}
