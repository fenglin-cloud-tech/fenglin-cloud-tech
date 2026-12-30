package com.fenglin.cloud.eam;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.eam.EamTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 权限点校验：eam:read / eam:asset:write / eam:asset:dispose / eam:depreciation:run /
 * eam:inventory:write 缺一不可，平台管理员由公共拦截器放行。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:eam_permission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class EamPermissionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void readRequiresEamRead() throws Exception {
        mockMvc.perform(as(get("/api/eam/assets"), "tnt_demo", "u_none", "EMPLOYEE"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(as(get("/api/eam/assets"), "tnt_demo", "u_reader", "FINANCE_ACCOUNTANT",
                        "eam:read"))
                .andExpect(status().isOk());
    }

    @Test
    void assetWriteRequiresPermission() throws Exception {
        mockMvc.perform(as(post("/api/eam/assets"), "tnt_demo", "u_reader", "FINANCE_ACCOUNTANT",
                        "eam:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"无权限资产\",\"categoryId\":\"cat_demo_it\","
                                + "\"purchaseDate\":\"2026-01-01\",\"originalCost\":100}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/eam/assets"), "tnt_demo", "u_writer", "FINANCE_ACCOUNTANT",
                        "eam:read", "eam:asset:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"有权限资产\",\"categoryId\":\"cat_demo_it\","
                                + "\"purchaseDate\":\"2026-01-01\",\"originalCost\":100}"))
                .andExpect(status().isOk());
    }

    @Test
    void disposeRequiresDedicatedPermission() throws Exception {
        mockMvc.perform(as(post("/api/eam/assets/ast_demo_010/dispose"), "tnt_demo", "u_writer",
                        "FINANCE_ACCOUNTANT", "eam:read", "eam:asset:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"disposeType\":\"SCRAP\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/eam/assets/ast_demo_010/dispose"), "tnt_demo", "u_manager",
                        "FINANCE_MANAGER", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"disposeType\":\"SCRAP\",\"reason\":\"超期报废\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISPOSED"));
    }

    @Test
    void depreciationRunRequiresPermission() throws Exception {
        mockMvc.perform(as(post("/api/eam/depreciation/runs"), "tnt_demo", "u_reader",
                        "FINANCE_ACCOUNTANT", "eam:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"2026-12\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/eam/depreciation/runs"), "tnt_demo", "u_accountant",
                        "FINANCE_ACCOUNTANT", "eam:read", "eam:depreciation:run")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"2026-12\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("POSTED"));
    }

    @Test
    void inventoryWriteRequiresPermission() throws Exception {
        mockMvc.perform(as(post("/api/eam/inventory/plans"), "tnt_demo", "u_reader",
                        "FINANCE_ACCOUNTANT", "eam:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"无权限盘点\",\"startDate\":\"2026-12-01\","
                                + "\"endDate\":\"2026-12-10\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/eam/inventory/plans"), "tnt_demo", "u_asset",
                        "FINANCE_MANAGER", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"有权限盘点\",\"startDate\":\"2026-12-01\","
                                + "\"endDate\":\"2026-12-10\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.plan.status").value("DRAFT"));
    }
}
