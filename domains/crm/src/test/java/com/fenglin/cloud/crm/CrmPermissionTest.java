package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 权限点：读写分离、报价审批独立权限、合同写权限；缺少身份或租户上下文均拒绝。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_permission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmPermissionTest {

    private static final String TENANT = "tnt_demo";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void accountReadWriteAreSeparated() throws Exception {
        mockMvc.perform(as(get("/api/crm/accounts"), TENANT, "u_perm_read", "VIEWER",
                        "crm:account:read"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/crm/accounts").contentType("application/json")
                                .content(CrmTestSupport.accountBody("ACC-PERM-0001", "越权客户",
                                        "B", null)),
                        TENANT, "u_perm_read", "VIEWER", "crm:account:read"))
                .andExpect(status().isForbidden());
    }

    @Test
    void leadAndOpportunityRequireOwnReadPermission() throws Exception {
        mockMvc.perform(as(get("/api/crm/leads"), TENANT, "u_perm_lead", "VIEWER",
                        "crm:lead:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(get("/api/crm/opportunities"), TENANT, "u_perm_opp", "VIEWER",
                        "crm:lead:read"))
                .andExpect(status().isForbidden());
    }

    @Test
    void quoteApprovalRequiresApprovePermission() throws Exception {
        String quoteId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/quotes")
                                .contentType("application/json")
                                .content(CrmTestSupport.quoteBody("acc_demo_001", null, "0.30",
                                        1, 1000, 1000)),
                        TENANT, "u_perm_quote", "SALES_REP", "crm:quote:write", "crm:account:read"))
                .andExpect(status().isOk()).andReturn());

        mockMvc.perform(as(post("/api/crm/quotes/" + quoteId + "/submit"), TENANT, "u_perm_quote",
                        "SALES_REP", "crm:quote:write"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/crm/quotes/" + quoteId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, "u_perm_quote", "SALES_REP", "crm:quote:read", "crm:quote:write"))
                .andExpect(status().isForbidden());
    }

    @Test
    void contractWriteIsRequiredForSigning() throws Exception {
        mockMvc.perform(as(post("/api/crm/contracts/ctr_demo_002/sign")
                                .contentType("application/json").content("{}"),
                        TENANT, "u_perm_contract", "VIEWER", "crm:contract:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(get("/api/crm/contracts/ctr_demo_002"), TENANT, "u_perm_contract",
                        "VIEWER", "crm:contract:read"))
                .andExpect(status().isOk());
    }

    @Test
    void missingIdentityOrTenantIsRejected() throws Exception {
        mockMvc.perform(get("/api/crm/accounts"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/crm/accounts")
                        .header("X-FL-User", "u_no_tenant")
                        .header("X-FL-Perms", "crm:account:read"))
                .andExpect(status().isUnauthorized());
    }
}
