package com.fenglin.cloud.scm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 权限点校验：读、写、审批、盘调整分别受独立权限控制，越权返回 403；
 * 缺少租户上下文返回 401。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_permission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ScmPermissionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void supplierReadWriteApproveAreSeparated() throws Exception {
        mockMvc.perform(ScmTestSupport.as(get("/api/scm/suppliers"), "tnt_demo", "u_perm_read",
                        "VIEWER", "scm:supplier:read"))
                .andExpect(status().isOk());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers").contentType("application/json")
                                .content(ScmTestSupport.supplierBody("SUP-PERM-0001", "越权供应商",
                                        null, "GENERAL")),
                        "tnt_demo", "u_perm_read", "VIEWER", "scm:supplier:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/sup_demo_004/approve")
                                .contentType("application/json").content("{}"),
                        "tnt_demo", "u_perm_write", "PROCUREMENT_MANAGER",
                        "scm:supplier:read", "scm:supplier:write"))
                .andExpect(status().isForbidden());
    }

    @Test
    void purchaseAndInventoryPermissionsAreScoped() throws Exception {
        mockMvc.perform(ScmTestSupport.as(get("/api/scm/stocks"), "tnt_demo", "u_perm_purchase",
                        "PROCUREMENT_MANAGER", "scm:purchase:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocks/issue")
                                .contentType("application/json")
                                .content(ScmTestSupport.issueBody("mat_demo_004", "wh_demo_002",
                                        null, 1)),
                        "tnt_demo", "u_perm_no_write", "VIEWER", "scm:inventory:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocktakes/st_demo_001/adjust"),
                        "tnt_demo", "u_perm_keeper", "WAREHOUSE_KEEPER",
                        "scm:inventory:read", "scm:inventory:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/requisitions")
                                .contentType("application/json")
                                .content(ScmTestSupport.requisitionBody("越权请购", "mat_demo_001",
                                        "SKU-RAW-001", "冷轧钢板", "张", 1, 10)),
                        "tnt_demo", "u_perm_purchase_read", "VIEWER", "scm:purchase:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/scm/suppliers").contentType("application/json")
                        .content(ScmTestSupport.supplierBody("SUP-NO-TENANT", "无租户", null,
                                "GENERAL")))
                .andExpect(status().isUnauthorized());
    }
}
