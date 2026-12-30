package com.fenglin.cloud.oac;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.oac.OacTestSupport.as;
import static com.fenglin.cloud.oac.OacTestSupport.read;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 行政服务权限点：查询、提交办理与审批三权分离；缺身份或租户上下文拒绝。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_admin_permission;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class OacAdminPermissionTest {

    private static final String TENANT = "tnt_demo";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void readWriteAndApproveAreSeparated() throws Exception {
        mockMvc.perform(as(get("/api/oac/admin/vehicle-requests"), TENANT, "u_admin_perm",
                        "OA_ADMIN", "oac:admin:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/oac/admin/vehicle-requests"), TENANT, "u_admin_perm",
                        "OA_ADMIN", "oac:admin:read"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/oac/admin/vehicle-requests")
                                .contentType("application/json")
                                .content("""
                                        {"purpose":"越权申请","destination":"客户现场",
                                         "passengerCount":2,"startTime":"2026-12-25T09:00:00",
                                         "endTime":"2026-12-25T10:00:00"}
                                        """),
                        TENANT, "u_admin_perm", "OA_ADMIN", "oac:admin:read"))
                .andExpect(status().isForbidden());

        JsonNode created = read(mockMvc, post("/api/oac/admin/vehicle-requests"), """
                {"purpose":"权限校验用车","destination":"客户现场","passengerCount":2,
                 "startTime":"2026-12-25T09:00:00","endTime":"2026-12-25T10:00:00"}
                """);
        String requestId = created.path("id").asText();

        mockMvc.perform(as(post("/api/oac/admin/vehicle-requests/" + requestId + "/approve"),
                        TENANT, "u_admin_perm", "OA_ADMIN", "oac:admin:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/oac/admin/vehicle-requests/" + requestId + "/approve"),
                        TENANT, "u_admin_perm", "OA_ADMIN", "oac:admin:approve"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/oac/admin/supply-requests/sreq_demo_001/issue"),
                        TENANT, "u_admin_perm", "OA_ADMIN", "oac:admin:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/oac/admin/tickets/tk_demo_001/complete")
                                .contentType("application/json")
                                .content("{\"solution\":\"越权完成\"}"),
                        TENANT, "u_admin_perm", "OA_ADMIN", "oac:admin:approve"))
                .andExpect(status().isForbidden());
    }

    @Test
    void missingIdentityOrTenantIsRejected() throws Exception {
        mockMvc.perform(get("/api/oac/admin/vehicles")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/oac/admin/visitors")
                        .header("X-FL-User", "u_no_tenant")
                        .header("X-FL-Perms", "oac:admin:read"))
                .andExpect(status().isUnauthorized());
    }
}
