package com.fenglin.cloud.pm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.pm.PmTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 权限点：立项读/写/审批、任务写、工时读/写/审批、成本写、收入写相互独立；
 * 缺少身份或租户上下文均拒绝；平台管理员按既有规则穿透。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pm_permission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class PmPermissionTest {

    private static final String TENANT = "tnt_demo";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void projectReadAndWriteAreSeparated() throws Exception {
        mockMvc.perform(as(get("/api/pm/projects"), TENANT, "u_pm_perm", "VIEWER",
                        "pm:project:read"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/pm/projects").contentType("application/json")
                                .content(PmTestSupport.projectBody("越权项目", "100000", "80000",
                                        "MILESTONE")),
                        TENANT, "u_pm_perm", "VIEWER", "pm:project:read"))
                .andExpect(status().isForbidden());
    }

    @Test
    void taskWriteIsIndependentFromProjectWrite() throws Exception {
        mockMvc.perform(as(post("/api/pm/projects/pm_demo_001/tasks")
                                .contentType("application/json")
                                .content(PmTestSupport.taskBody("越权任务", null, "8")),
                        TENANT, "u_pm_perm", "PROJECT_MANAGER", "pm:project:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/pm/projects/pm_demo_001/tasks")
                                .contentType("application/json")
                                .content(PmTestSupport.taskBody("授权任务", null, "8")),
                        TENANT, "u_pm_perm", "PROJECT_MEMBER", "pm:task:write"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("TODO"));
    }

    @Test
    void timesheetRequiresOwnReadPermission() throws Exception {
        mockMvc.perform(as(get("/api/pm/timesheets"), TENANT, "u_pm_perm", "VIEWER",
                        "pm:project:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(get("/api/pm/timesheets"), TENANT, "u_pm_perm", "VIEWER",
                        "pm:timesheet:read"))
                .andExpect(status().isOk());
    }

    @Test
    void projectApprovalRequiresApprovePermission() throws Exception {
        mockMvc.perform(as(post("/api/pm/projects/pm_demo_003/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, "u_pm_perm", "PROJECT_MANAGER", "pm:project:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/pm/projects/pm_demo_003/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, "u_pm_perm", "PROJECT_MANAGER", "pm:project:approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
    }

    @Test
    void platformAdminBypassesDomainPermissionChecks() throws Exception {
        mockMvc.perform(as(get("/api/pm/projects"), TENANT, "u_pm_admin", "PLATFORM_ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4));
    }

    @Test
    void missingIdentityOrTenantIsRejected() throws Exception {
        mockMvc.perform(get("/api/pm/projects"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/pm/projects")
                        .header("X-FL-User", "u_no_tenant")
                        .header("X-FL-Perms", "pm:project:read"))
                .andExpect(status().isUnauthorized());
    }
}
