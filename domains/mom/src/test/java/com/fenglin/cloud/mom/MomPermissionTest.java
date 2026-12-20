package com.fenglin.cloud.mom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 权限点校验：工艺与 BOM 的读/写/发布、计划的读/写/运行分别独立控制；缺少租户上下文返回 401。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mom_permission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class MomPermissionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void bomReadWriteReleaseAreSeparated() throws Exception {
        mockMvc.perform(MomTestSupport.as(get("/api/mom/boms"), "tnt_demo", "u_perm_read",
                        "VIEWER", "mom:bom:read"))
                .andExpect(status().isOk());

        mockMvc.perform(MomTestSupport.as(post("/api/mom/boms").contentType("application/json")
                                .content(MomTestSupport.bomBody("mat_demo_sf", "2026-01-01",
                                        MomTestSupport.bomLine("mat_demo_chip", 1, 0, null, 0))),
                        "tnt_demo", "u_perm_read", "VIEWER", "mom:bom:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(MomTestSupport.as(post("/api/mom/boms/bom_demo_fg_v2/release"),
                        "tnt_demo", "u_perm_write", "PRODUCTION_PLANNER",
                        "mom:bom:read", "mom:bom:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(MomTestSupport.as(get("/api/mom/materials"), "tnt_demo", "u_perm_plan",
                        "PRODUCTION_PLANNER", "mom:plan:read"))
                .andExpect(status().isForbidden());
    }

    @Test
    void mrpRunRequiresRunPermission() throws Exception {
        mockMvc.perform(MomTestSupport.as(post("/api/mom/mrp/runs").contentType("application/json")
                                .content(MomTestSupport.mrpBody("mps_demo_001")),
                        "tnt_demo", "u_perm_plan_write", "PRODUCTION_PLANNER",
                        "mom:plan:read", "mom:plan:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(MomTestSupport.as(post("/api/mom/production-orders")
                                .contentType("application/json")
                                .content(MomTestSupport.manualWorkOrder("mat_demo_fg",
                                        "plant_demo_001", 5, "2026-12-21", "2026-12-22")),
                        "tnt_demo", "u_perm_no_plan_write", "VIEWER", "mom:plan:read"))
                .andExpect(status().isForbidden());
    }

    @Test
    void missingTenantIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/mom/boms").header("X-FL-User", "u_no_tenant")
                        .header("X-FL-Perms", "mom:bom:read"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void executionQualityEquipmentPermissionsAreSeparated() throws Exception {
        mockMvc.perform(MomTestSupport.as(get("/api/mom/dispatches"), "tnt_demo", "u_exec_read",
                        "WORKSHOP_SUPERVISOR", "mom:execution:read"))
                .andExpect(status().isOk());
        mockMvc.perform(MomTestSupport.as(post("/api/mom/dispatches").contentType("application/json")
                                .content("{}"), "tnt_demo", "u_exec_read", "WORKSHOP_SUPERVISOR",
                        "mom:execution:read"))
                .andExpect(status().isForbidden());
        mockMvc.perform(MomTestSupport.as(post("/api/mom/production-reports")
                                .contentType("application/json").content("{}"), "tnt_demo",
                        "u_exec_write", "WORKSHOP_SUPERVISOR", "mom:execution:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(MomTestSupport.as(get("/api/mom/inspections"), "tnt_demo", "u_qc_read",
                        "QUALITY_INSPECTOR", "mom:quality:read"))
                .andExpect(status().isOk());
        mockMvc.perform(MomTestSupport.as(post("/api/mom/inspections")
                                .contentType("application/json").content("{}"), "tnt_demo",
                        "u_qc_write", "QUALITY_MANAGER", "mom:quality:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(MomTestSupport.as(get("/api/mom/equipment"), "tnt_demo", "u_eq_read",
                        "EQUIPMENT_ENGINEER", "mom:equipment:read"))
                .andExpect(status().isOk());
        mockMvc.perform(MomTestSupport.as(post("/api/mom/equipment-check-tasks")
                                .contentType("application/json").content("{}"), "tnt_demo",
                        "u_eq_write", "EQUIPMENT_ENGINEER", "mom:equipment:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(MomTestSupport.as(get("/api/mom/equipment"), "tnt_demo", "u_qc_eq",
                        "QUALITY_INSPECTOR", "mom:quality:read"))
                .andExpect(status().isForbidden());
    }
}
