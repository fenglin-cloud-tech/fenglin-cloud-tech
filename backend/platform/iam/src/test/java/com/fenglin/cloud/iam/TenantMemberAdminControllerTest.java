package com.fenglin.cloud.iam;

import java.sql.Timestamp;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fenglin.cloud.common.audit.AuditClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 管理端租户成员角色授权契约：列表、授权、越权与平台角色拦截、令牌版本自增。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iam_members;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.mfa.enabled=false",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class TenantMemberAdminControllerTest {

    private static final String TENANT = "tnt_fixture";
    private static final String MEMBER = "u_fixture_member";
    private static final String BASE = "/api/admin/console/tenants/" + TENANT + "/members";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private AuditClient auditClient;

    @BeforeEach
    void seed() {
        jdbc.update("DELETE FROM iam_tenant_role_binding WHERE tenant_id = ?", TENANT);
        jdbc.update("DELETE FROM iam_tenant_role_permission WHERE tenant_id = ?", TENANT);
        jdbc.update("DELETE FROM iam_tenant_role WHERE tenant_id = ?", TENANT);
        jdbc.update("DELETE FROM tenant_membership WHERE user_id = ?", MEMBER);
        jdbc.update("DELETE FROM app_user WHERE id = ?", MEMBER);
        jdbc.update("""
                INSERT INTO app_user (id, username, password_hash, display_name, status)
                VALUES (?, 'fixturemember', 'x', '夹具成员', 'ACTIVE')
                """, MEMBER);
        jdbc.update("""
                INSERT INTO tenant_membership (user_id, tenant_id, tenant_name, roles)
                VALUES (?, ?, '夹具租户', 'EMPLOYEE')
                """, MEMBER, TENANT);
        jdbc.update("DELETE FROM role_permission WHERE role = 'QA_TENANT_EMP'");
        jdbc.update("INSERT INTO role_permission (role, permission) VALUES ('QA_TENANT_EMP', 'expense:report:read')");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO iam_tenant_role (tenant_id, role_code, role_name, source, suite_code,
                    status, data_scope_json, created_at, updated_at)
                VALUES (?, 'QA_EXPENSE_MANAGER', '费用主管', 'SUITE', 'professional-services',
                    'ACTIVE', NULL, ?, ?)
                """, TENANT, now, now);
        jdbc.update("""
                INSERT INTO iam_tenant_role_permission (tenant_id, role_code, permission)
                VALUES (?, 'QA_EXPENSE_MANAGER', 'expense:report:approve')
                """, TENANT);
    }

    @Test
    void listsMembersAndTenantRoles() throws Exception {
        mockMvc.perform(asAdmin(get(BASE), "admin.tenant.read,admin.tenant.write"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantId").value(TENANT))
                .andExpect(jsonPath("$.data.members[0].username").value("fixturemember"))
                .andExpect(jsonPath("$.data.members[0].roles[0]").value("EMPLOYEE"))
                .andExpect(jsonPath("$.data.tenantRoles[0].roleCode").value("QA_EXPENSE_MANAGER"));
    }

    @Test
    void listRequiresTenantReadPermission() throws Exception {
        mockMvc.perform(asAdmin(get(BASE), "billing:read"))
                .andExpect(status().isForbidden());
    }

    @Test
    void assignsRolesAndBumpsTokenVersion() throws Exception {
        Integer before = jdbc.queryForObject("SELECT token_version FROM app_user WHERE id = ?",
                Integer.class, MEMBER);
        mockMvc.perform(asAdmin(post(BASE + "/" + MEMBER + "/roles"), "admin.tenant.read,admin.tenant.write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"EMPLOYEE\",\"QA_EXPENSE_MANAGER\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles[0]").value("EMPLOYEE"))
                .andExpect(jsonPath("$.data.roles[1]").value("QA_EXPENSE_MANAGER"));
        String roles = jdbc.queryForObject("""
                SELECT roles FROM tenant_membership WHERE tenant_id = ? AND user_id = ?
                """, String.class, TENANT, MEMBER);
        assertEquals("EMPLOYEE,QA_EXPENSE_MANAGER", roles);
        Integer after = jdbc.queryForObject("SELECT token_version FROM app_user WHERE id = ?",
                Integer.class, MEMBER);
        assertEquals(before + 1, after);
        Integer bindings = jdbc.queryForObject("""
                SELECT COUNT(*) FROM iam_tenant_role_binding
                 WHERE tenant_id = ? AND user_id = ? AND role_code = 'QA_EXPENSE_MANAGER'
                """, Integer.class, TENANT, MEMBER);
        assertEquals(1, bindings);
    }

    @Test
    void rejectsPlatformConsoleRole() throws Exception {
        mockMvc.perform(asAdmin(post(BASE + "/" + MEMBER + "/roles"), "admin.tenant.read,admin.tenant.write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"SYSTEM_ADMIN\"]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsUnknownRoleAndEmptyRoles() throws Exception {
        mockMvc.perform(asAdmin(post(BASE + "/" + MEMBER + "/roles"), "admin.tenant.read,admin.tenant.write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"NO_SUCH_ROLE\"]}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(asAdmin(post(BASE + "/" + MEMBER + "/roles"), "admin.tenant.read,admin.tenant.write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsNonMember() throws Exception {
        mockMvc.perform(asAdmin(post(BASE + "/u_not_member/roles"), "admin.tenant.read,admin.tenant.write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"EMPLOYEE\"]}"))
                .andExpect(status().isNotFound());
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder builder,
                                                  String permissions) {
        return builder
                .header("X-FL-User", "u_fixture_admin")
                .header("X-FL-Roles", "TENANT_ADMIN")
                .header("X-FL-Perms", permissions)
                .header("X-FL-Client", "fl-admin");
    }
}
