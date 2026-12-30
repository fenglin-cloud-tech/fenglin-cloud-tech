package com.fenglin.cloud.iam;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.iam.service.PlatformRoles;

import static org.mockito.ArgumentMatchers.argThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 三员分设硬性用例：
 * 1) 审计管理员不能调用用户/授权接口，系统管理员不能调用安全策略接口；
 * 2) 同一账号同时具备授权变更与审计权限时，管理端登录被拒绝并写审计；
 * 3) 授权变更不能把冲突角色授予同一账号。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iam_sod;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.mfa.enabled=false",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class PlatformAdminSeparationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PASSWORD = "Init@Passw0rd-2026";
    private static final String SYSTEM_PERMS = "admin.user.read,admin.user.write,admin.role.grant";
    private static final String SECURITY_PERMS =
            "admin.policy.read,admin.policy.write,admin.kms.read,admin.kms.rotate";
    private static final String AUDIT_PERMS =
            "admin.console.audit,audit.read,admin.audit.read,audit.export,audit.anchor.read";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockBean
    private AuditClient auditClient;

    @BeforeEach
    void seedAdmins() {
        seed("u_p4_sys", "p4sysadmin", "系统管理员", PlatformRoles.SYSTEM_ADMIN);
        seed("u_p4_sec", "p4secadmin", "安全管理员", PlatformRoles.SECURITY_ADMIN);
        seed("u_p4_aud", "p4auditor", "审计管理员", PlatformRoles.SECURITY_AUDITOR);
        seed("u_p4_conflict", "p4conflict", "冲突管理员",
                PlatformRoles.SECURITY_ADMIN + "," + PlatformRoles.SECURITY_AUDITOR);
    }

    @Test
    void eachAdminOnlyReachesOwnConsole() throws Exception {
        // 审计管理员：用户列表 403，授权变更 403
        mockMvc.perform(asAdmin(get("/api/admin/console/users"), "u_p4_aud",
                        PlatformRoles.SECURITY_AUDITOR, AUDIT_PERMS))
                .andExpect(status().isForbidden());
        mockMvc.perform(asAdmin(post("/api/admin/console/users/u_p4_sys/roles"), "u_p4_aud",
                        PlatformRoles.SECURITY_AUDITOR, AUDIT_PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"SYSTEM_ADMIN\"]}"))
                .andExpect(status().isForbidden());

        // 系统管理员：用户列表 200，安全策略 403
        mockMvc.perform(asAdmin(get("/api/admin/console/users"), "u_p4_sys",
                        PlatformRoles.SYSTEM_ADMIN, SYSTEM_PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
        mockMvc.perform(asAdmin(get("/api/admin/console/security/policies"), "u_p4_sys",
                        PlatformRoles.SYSTEM_ADMIN, SYSTEM_PERMS))
                .andExpect(status().isForbidden());

        // 安全管理员：策略 200，用户列表 403
        mockMvc.perform(asAdmin(get("/api/admin/console/security/policies"), "u_p4_sec",
                        PlatformRoles.SECURITY_ADMIN, SECURITY_PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].key").isNotEmpty());
        mockMvc.perform(asAdmin(get("/api/admin/console/users"), "u_p4_sec",
                        PlatformRoles.SECURITY_ADMIN, SECURITY_PERMS))
                .andExpect(status().isForbidden());

        // 密钥清单与轮换只允许安全管理员
        mockMvc.perform(asAdmin(get("/api/admin/console/security/keys"), "u_p4_sys",
                        PlatformRoles.SYSTEM_ADMIN, SYSTEM_PERMS))
                .andExpect(status().isForbidden());
        mockMvc.perform(asAdmin(get("/api/admin/console/security/keys"), "u_p4_sec",
                        PlatformRoles.SECURITY_ADMIN, SECURITY_PERMS))
                .andExpect(status().isOk());
    }

    @Test
    void singleAccountCannotHoldAuthorizationAndAuditRoles() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"p4conflict\",\"password\":\"" + PASSWORD
                                + "\",\"clientId\":\"fl-admin\"}"))
                .andExpect(status().isForbidden());

        Mockito.verify(auditClient).record(argThat((AuditEvent event) -> event != null
                && "ADMIN_SOD_VIOLATION".equals(event.action())
                && "FAILURE".equals(event.result())));
    }

    @Test
    void roleGrantRejectsConflictCombination() throws Exception {
        mockMvc.perform(asAdmin(post("/api/admin/console/users/u_p4_aud/roles"), "u_p4_sys",
                        PlatformRoles.SYSTEM_ADMIN, SYSTEM_PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"SECURITY_AUDITOR\",\"SECURITY_ADMIN\"]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL100409"));

        // 非冲突组合可正常授予
        mockMvc.perform(asAdmin(post("/api/admin/console/users/u_p4_sys/roles"), "u_p4_sys",
                        PlatformRoles.SYSTEM_ADMIN, SYSTEM_PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"SYSTEM_ADMIN\",\"SECURITY_ADMIN\"]}"))
                .andExpect(status().isOk());
    }

    @Test
    void entryListsOnlyPermittedConsole() throws Exception {
        mockMvc.perform(asAdmin(get("/api/admin/console/entry"), "u_p4_aud",
                        PlatformRoles.SECURITY_AUDITOR, AUDIT_PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.entries[0]").value("audit"))
                .andExpect(jsonPath("$.data.separationOfDutiesOk").value(true));
        mockMvc.perform(asAdmin(get("/api/admin/console/entry"), "u_p4_sys",
                        PlatformRoles.SYSTEM_ADMIN, "admin.console.users," + SYSTEM_PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.entries[0]").value("users"));
    }

    private void seed(String userId, String username, String displayName, String roles) {
        jdbc.update("DELETE FROM tenant_membership WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM app_user WHERE id = ?", userId);
        jdbc.update("""
                INSERT INTO app_user (id, username, password_hash, display_name, status)
                VALUES (?, ?, ?, ?, 'ACTIVE')
                """, userId, username, passwordEncoder.encode(PASSWORD), displayName);
        jdbc.update("""
                INSERT INTO tenant_membership (user_id, tenant_id, tenant_name, roles)
                VALUES (?, 'tnt_platform', '丰麟云枢平台', ?)
                """, userId, roles);
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder builder,
                                                  String userId, String roles, String permissions) {
        return builder
                .header("X-FL-User", userId)
                .header("X-FL-Roles", roles)
                .header("X-FL-Perms", permissions)
                .header("X-FL-Client", "fl-admin");
    }
}
