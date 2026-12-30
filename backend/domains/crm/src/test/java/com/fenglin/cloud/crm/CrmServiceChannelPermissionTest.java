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
 * 售后服务与渠道经销权限点：读写分离，派单与返利结算使用独立权限；缺身份或租户上下文拒绝。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_service_channel_permission;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmServiceChannelPermissionTest {

    private static final String TENANT = "tnt_demo";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void serviceReadWriteAndDispatchAreSeparated() throws Exception {
        mockMvc.perform(as(get("/api/crm/service-requests"), TENANT, "u_perm_service", "VIEWER",
                        "crm:service:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/crm/service-requests"), TENANT, "u_perm_service", "VIEWER",
                        "crm:service:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/service-requests").contentType("application/json")
                                .content(CrmTestSupport.serviceRequestBody("越权报修",
                                        "acc_demo_001", "sc_demo_001", "NORMAL", null)),
                        TENANT, "u_perm_service", "VIEWER", "crm:service:read"))
                .andExpect(status().isForbidden());

        String requestId = CrmTestSupport.readId(mockMvc.perform(as(
                                post("/api/crm/service-requests").contentType("application/json")
                                        .content(CrmTestSupport.serviceRequestBody("权限校验工单",
                                                "acc_demo_001", null, "NORMAL", null)),
                                TENANT, "u_perm_service", "SALES_REP", "crm:service:write"))
                .andExpect(status().isOk()).andReturn());

        mockMvc.perform(as(post("/api/crm/service-requests/" + requestId + "/dispatch")
                                .contentType("application/json")
                                .content(CrmTestSupport.dispatchBody("eng_demo_001")),
                        TENANT, "u_perm_service", "SALES_REP", "crm:service:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/crm/service-requests/" + requestId + "/dispatch")
                                .contentType("application/json")
                                .content(CrmTestSupport.dispatchBody("eng_demo_001")),
                        TENANT, "u_perm_service", "SALES_REP", "crm:service:dispatch"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/crm/service-requests/" + requestId + "/escalate"),
                        TENANT, "u_perm_service", "SALES_REP", "crm:service:write"))
                .andExpect(status().isForbidden());
    }

    @Test
    void channelReadWriteAndSettleAreSeparated() throws Exception {
        mockMvc.perform(as(get("/api/crm/channel/dealers"), TENANT, "u_perm_channel", "VIEWER",
                        "crm:channel:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/crm/channel/dealers"), TENANT, "u_perm_channel", "VIEWER",
                        "crm:channel:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/channel/dealers").contentType("application/json")
                                .content(CrmTestSupport.dealerBody("越权经销商", "C")),
                        TENANT, "u_perm_channel", "VIEWER", "crm:channel:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/crm/channel/rebate-settlements")
                                .contentType("application/json")
                                .content(CrmTestSupport.settlementBody("dl_demo_001",
                                        "rr_demo_001")),
                        TENANT, "u_perm_channel", "SALES_MANAGER", "crm:channel:write"))
                .andExpect(status().isForbidden());
        String settlementId = CrmTestSupport.readId(mockMvc.perform(as(
                                post("/api/crm/channel/rebate-settlements")
                                        .contentType("application/json")
                                        .content(CrmTestSupport.settlementBody("dl_demo_001",
                                                "rr_demo_001")),
                                TENANT, "u_perm_channel", "SALES_MANAGER",
                                "crm:channel:settle"))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/channel/rebate-settlements/" + settlementId
                                + "/settle"), TENANT, "u_perm_channel", "SALES_MANAGER",
                        "crm:channel:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/crm/channel/rebate-settlements/" + settlementId
                                + "/settle"), TENANT, "u_perm_channel", "SALES_MANAGER",
                        "crm:channel:settle"))
                .andExpect(status().isOk());
    }

    @Test
    void missingIdentityOrTenantIsRejected() throws Exception {
        mockMvc.perform(get("/api/crm/service-requests"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/crm/channel/dealers")
                        .header("X-FL-User", "u_no_tenant")
                        .header("X-FL-Perms", "crm:channel:read"))
                .andExpect(status().isUnauthorized());
    }
}
