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
 * 订单与会员营销权限点：读写分离，确认与发货使用独立权限；缺身份或租户上下文拒绝。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_order_member_permission;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmOrderMemberPermissionTest {

    private static final String TENANT = "tnt_demo";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void orderReadAndWriteAreSeparated() throws Exception {
        mockMvc.perform(as(get("/api/crm/orders"), TENANT, "u_perm_order", "VIEWER",
                        "crm:order:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(get("/api/crm/orders"), TENANT, "u_perm_order", "VIEWER",
                        "crm:order:read"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/crm/orders").contentType("application/json")
                                .content(CrmTestSupport.orderBody("越权订单", "acc_demo_001", 1, 100)),
                        TENANT, "u_perm_order", "VIEWER", "crm:order:read"))
                .andExpect(status().isForbidden());
    }

    @Test
    void confirmAndShipUseDedicatedPermissions() throws Exception {
        String orderId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/orders")
                                .contentType("application/json")
                                .content(CrmTestSupport.orderBody("权限校验订单", "acc_demo_001", 1,
                                        1000)),
                        TENANT, "u_perm_confirm", "SALES_REP", "crm:order:write"))
                .andExpect(status().isOk()).andReturn());

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/confirm"), TENANT,
                        "u_perm_confirm", "SALES_REP", "crm:order:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/confirm"), TENANT,
                        "u_perm_confirm", "SALES_REP", "crm:order:confirm"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/allocate")
                                .contentType("application/json")
                                .content(CrmTestSupport.allocateBody("wh_perm")),
                        TENANT, "u_perm_confirm", "SALES_REP", "crm:order:write"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/ship")
                                .contentType("application/json").content("{}"),
                        TENANT, "u_perm_confirm", "SALES_REP", "crm:order:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/ship")
                                .contentType("application/json").content("{}"),
                        TENANT, "u_perm_confirm", "SALES_REP", "crm:order:ship"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/receive")
                                .contentType("application/json").content("{}"),
                        TENANT, "u_perm_confirm", "SALES_REP", "crm:order:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/receive")
                                .contentType("application/json").content("{}"),
                        TENANT, "u_perm_confirm", "SALES_REP", "crm:order:ship"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/returns")
                                .contentType("application/json")
                                .content(CrmTestSupport.returnBody("unused", 1, "权限校验")),
                        TENANT, "u_perm_confirm", "SALES_REP", "crm:order:write"))
                .andExpect(status().isForbidden());
    }

    @Test
    void memberAndCampaignPermissionsAreEnforced() throws Exception {
        mockMvc.perform(as(get("/api/crm/members"), TENANT, "u_perm_member", "VIEWER",
                        "crm:member:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/crm/members"), TENANT, "u_perm_member", "VIEWER",
                        "crm:member:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/members").contentType("application/json")
                                .content(CrmTestSupport.memberBody("越权会员", "13800009999")),
                        TENANT, "u_perm_member", "VIEWER", "crm:member:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(get("/api/crm/campaigns"), TENANT, "u_perm_campaign", "VIEWER",
                        "crm:campaign:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/crm/campaigns"), TENANT, "u_perm_campaign", "VIEWER",
                        "crm:campaign:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/campaigns").contentType("application/json")
                                .content(CrmTestSupport.campaignBody("越权活动", null)),
                        TENANT, "u_perm_campaign", "VIEWER", "crm:campaign:read"))
                .andExpect(status().isForbidden());
    }

    @Test
    void missingIdentityOrTenantIsRejected() throws Exception {
        mockMvc.perform(get("/api/crm/orders"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/crm/members")
                        .header("X-FL-User", "u_no_tenant")
                        .header("X-FL-Perms", "crm:member:read"))
                .andExpect(status().isUnauthorized());
    }
}
