package com.fenglin.cloud.iam;

import java.util.List;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.iam.dao.IamRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 套件角色下发：全局角色校验、租户角色创建与权限合并、卸载停用。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iam_suite_roles;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.jwt.secret=fl-test-jwt-signing-key-7f4c2b9e1a6d8c3f5b0e",
        "fl.security.crypto-salt=fl-test-crypto-salt-9a3f7c1e5b2d8a46",
        "fl.kms.key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class IamTenantRoleTest {

    private static final String BODY = """
            {"suiteCode":"test-suite","version":"1.0.0","roles":[
              {"roleCode":"TENANT_ADMIN","roleName":"租户管理员","roleType":"GLOBAL",
               "permissions":["tenant:member:read"]},
              {"roleCode":"SUITE_AR_CLERK","roleName":"应收专员","roleType":"TENANT",
               "permissions":["fin:ar:read","fin:ar:write"],
               "dataScope":{"type":"TENANT"}}
            ]}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private IamRepository repository;

    @Test
    @Order(1)
    void createsTenantRoleAndMergesPermissions() throws Exception {
        mockMvc.perform(post("/api/internal/iam/tenants/tnt_demo/roles")
                        .header("X-FL-User", "suite-installer")
                        .header("X-FL-Tenant", "tnt_demo")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(1))
                .andExpect(jsonPath("$.data.tenantRoles[0]").value("SUITE_AR_CLERK"));

        assertThat(jdbc.queryForObject("""
                SELECT status FROM iam_tenant_role
                 WHERE tenant_id = 'tnt_demo' AND role_code = 'SUITE_AR_CLERK'
                """, String.class)).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("""
                SELECT data_scope_json FROM iam_tenant_role
                 WHERE tenant_id = 'tnt_demo' AND role_code = 'SUITE_AR_CLERK'
                """, String.class)).contains("TENANT");
        assertThat(repository.permissions("tnt_demo", List.of("EMPLOYEE", "SUITE_AR_CLERK")))
                .contains("fin:ar:read", "fin:ar:write");
    }

    @Test
    @Order(2)
    void repeatedApplyUpdatesInPlace() throws Exception {
        mockMvc.perform(post("/api/internal/iam/tenants/tnt_demo/roles")
                        .header("X-FL-User", "suite-installer")
                        .header("X-FL-Tenant", "tnt_demo")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(0))
                .andExpect(jsonPath("$.data.updated").value(1));
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM iam_tenant_role
                 WHERE tenant_id = 'tnt_demo' AND role_code = 'SUITE_AR_CLERK'
                """, Integer.class)).isEqualTo(1);
    }

    @Test
    @Order(3)
    void rejectsTenantRoleWithPlatformPermission() throws Exception {
        String body = """
                {"suiteCode":"test-suite","version":"1.0.0","roles":[
                  {"roleCode":"BAD_CLERK","roleName":"越权角色","roleType":"TENANT",
                   "permissions":["admin.suite.install"]}
                ]}
                """;
        mockMvc.perform(post("/api/internal/iam/tenants/tnt_demo/roles")
                        .header("X-FL-User", "suite-installer")
                        .header("X-FL-Tenant", "tnt_demo")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Order(4)
    void disableMarksSuiteRolesDisabled() throws Exception {
        mockMvc.perform(post("/api/internal/iam/tenants/tnt_demo/roles/disable")
                        .header("X-FL-User", "suite-installer")
                        .header("X-FL-Tenant", "tnt_demo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"suiteCode\":\"test-suite\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.disabled").value(1));
        assertThat(jdbc.queryForObject("""
                SELECT status FROM iam_tenant_role
                 WHERE tenant_id = 'tnt_demo' AND role_code = 'SUITE_AR_CLERK'
                """, String.class)).isEqualTo("DISABLED");
    }
}
