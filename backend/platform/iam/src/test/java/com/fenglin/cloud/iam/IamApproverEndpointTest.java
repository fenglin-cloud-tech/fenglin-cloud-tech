package com.fenglin.cloud.iam;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 内部审批人接口：租户管理员优先，其次 HR 管理员；支持排除申请人；按租户隔离。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iam_approvers;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class IamApproverEndpointTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void tenantAdminAndHrAdminAreFallbackCandidates() throws Exception {
        mockMvc.perform(get("/api/internal/iam/approvers")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-User", "fl-biz-expense"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].userId").value("u_tadmin"))
                .andExpect(jsonPath("$.data[0].role").value("TENANT_ADMIN"))
                .andExpect(jsonPath("$.data[1].userId").value("u_hradmin"))
                .andExpect(jsonPath("$.data[1].role").value("HR_ADMIN"));
    }

    @Test
    void excludeUserIdAvoidsSelfApproval() throws Exception {
        mockMvc.perform(get("/api/internal/iam/approvers?excludeUserId=u_tadmin")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-User", "fl-biz-expense"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].userId").value("u_hradmin"));
    }

    @Test
    void approversAreScopedByTenant() throws Exception {
        mockMvc.perform(get("/api/internal/iam/approvers")
                        .header("X-FL-Tenant", "tnt_second")
                        .header("X-FL-User", "fl-biz-expense"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].userId").value("u_tadmin2"))
                .andExpect(jsonPath("$.data[0].role").value("TENANT_ADMIN"));
    }

    @Test
    void missingTenantIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/internal/iam/approvers"))
                .andExpect(status().isUnauthorized());
    }
}
