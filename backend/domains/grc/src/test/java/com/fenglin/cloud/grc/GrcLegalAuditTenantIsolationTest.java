package com.fenglin.cloud.grc;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.grc.GrcTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 跨租户隔离：法务与审计列表只返回当前租户数据，跨租户按 ID 读取返回 404。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:grc_legal_audit_tenant;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class GrcLegalAuditTenantIsolationTest {

    private static final String[] PERMS = GrcTestSupport.LEGAL_AUDIT_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void legalListsAreTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/grc/legal/cases"), "tnt_demo", "u_tenant", "TENANT_ADMIN",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5))
                .andExpect(jsonPath("$.data.stageCounts.CLOSED").value(1));

        mockMvc.perform(as(get("/api/grc/legal/cases"), "tnt_second", "u_tenant", "TENANT_ADMIN",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        mockMvc.perform(as(get("/api/grc/legal/law-firms"), "tnt_second", "u_tenant",
                        "TENANT_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        mockMvc.perform(as(get("/api/grc/legal/ip-assets"), "tnt_demo", "u_tenant",
                        "TENANT_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4));
    }

    @Test
    void auditListsAreTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/grc/audit/plans"), "tnt_demo", "u_tenant", "TENANT_ADMIN",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        mockMvc.perform(as(get("/api/grc/audit/plans"), "tnt_second", "u_tenant", "TENANT_ADMIN",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        mockMvc.perform(as(get("/api/grc/audit/findings"), "tnt_demo", "u_tenant", "TENANT_ADMIN",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));

        mockMvc.perform(as(get("/api/grc/audit/reports"), "tnt_second", "u_tenant",
                        "TENANT_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void crossTenantReadByIdIsNotFound() throws Exception {
        mockMvc.perform(as(get("/api/grc/legal/cases/lc_001"), "tnt_second", "u_tenant",
                        "TENANT_ADMIN", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/grc/audit/projects/apr_001/workpapers"), "tnt_second",
                        "u_tenant", "TENANT_ADMIN", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/grc/audit/findings/af_001/rectifications"), "tnt_second",
                        "u_tenant", "TENANT_ADMIN", PERMS))
                .andExpect(status().isNotFound());
    }
}
