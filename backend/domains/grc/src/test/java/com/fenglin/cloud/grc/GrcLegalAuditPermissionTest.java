package com.fenglin.cloud.grc;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.grc.GrcTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 权限点校验：法务读/写/结案、审计读/写/执行分别独立控制；法务与审计权限互不越界；
 * 缺少租户上下文返回 401。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:grc_legal_audit_permission;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class GrcLegalAuditPermissionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void legalReadWriteCloseAreSeparated() throws Exception {
        mockMvc.perform(as(get("/api/grc/legal/cases"), "tnt_demo", "u_legal_read",
                        "LEGAL_COUNSEL", "grc:legal:read"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/grc/legal/cases").contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"权限测试\",\"caseType\":\"LITIGATION\"}"),
                        "tnt_demo", "u_legal_read", "LEGAL_COUNSEL", "grc:legal:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/grc/legal/cases/lc_004/close")
                                .contentType(MediaType.APPLICATION_JSON).content("{\"result\":\"WIN\"}"),
                        "tnt_demo", "u_legal_write", "LEGAL_COUNSEL",
                        "grc:legal:read", "grc:legal:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/grc/legal/cases").contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"权限测试立案\",\"caseType\":\"LITIGATION\"}"),
                        "tnt_demo", "u_legal_write", "LEGAL_COUNSEL",
                        "grc:legal:read", "grc:legal:write"))
                .andExpect(status().isOk());
    }

    @Test
    void auditReadWriteExecuteAreSeparated() throws Exception {
        mockMvc.perform(as(get("/api/grc/audit/risk-matrix"), "tnt_demo", "u_audit_read",
                        "AUDITOR", "grc:audit:read"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/grc/audit/risk-matrix")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"权限测试风险\",\"likelihood\":2,\"impact\":2}"),
                        "tnt_demo", "u_audit_read", "AUDITOR", "grc:audit:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/grc/audit/findings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"projectId\":\"apr_001\",\"title\":\"权限测试问题\","
                                        + "\"severity\":\"LOW\",\"dueDate\":\"2027-01-31\"}"),
                        "tnt_demo", "u_audit_write", "AUDIT_MANAGER",
                        "grc:audit:read", "grc:audit:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/grc/audit/plans/apl_sp_2026/approve"),
                        "tnt_demo", "u_audit_write", "AUDIT_MANAGER",
                        "grc:audit:read", "grc:audit:write"))
                .andExpect(status().isForbidden());
    }

    @Test
    void legalAndAuditPermissionsDoNotCross() throws Exception {
        mockMvc.perform(as(get("/api/grc/audit/overview"), "tnt_demo", "u_legal_only",
                        "LEGAL_COUNSEL", "grc:legal:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(get("/api/grc/legal/overview"), "tnt_demo", "u_audit_only",
                        "AUDITOR", "grc:audit:read"))
                .andExpect(status().isForbidden());
    }

    @Test
    void missingTenantIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/grc/legal/cases")
                        .header("X-FL-User", "u_no_tenant")
                        .header("X-FL-Perms", "grc:legal:read"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/grc/audit/overview")
                        .header("X-FL-User", "u_no_tenant")
                        .header("X-FL-Perms", "grc:audit:read"))
                .andExpect(status().isUnauthorized());
    }
}
