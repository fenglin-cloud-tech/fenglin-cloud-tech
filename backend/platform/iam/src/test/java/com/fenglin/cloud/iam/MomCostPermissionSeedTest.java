package com.fenglin.cloud.iam;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 制造成本核算权限落库（V127）：mom:cost:read / mom:cost:run 两个权限点，
 * 绑定平台/租户管理员、财务岗位与生产管理角色，且运行权限不得脱离只读权限单独授予。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iam_mom_cost_perms;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.jwt.secret=fl-test-jwt-signing-key-7f4c2b9e1a6d8c3f5b0e",
        "fl.security.crypto-salt=fl-test-crypto-salt-9a3f7c1e5b2d8a46",
        "fl.kms.key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
})
class MomCostPermissionSeedTest {

    private static final String MOM_COST_SCOPE = "permission LIKE 'mom:cost:%'";

    /** 生产管理侧只读成本的角色：只能查成本，不能发起卷积与结算。 */
    private static final List<String> READ_ONLY_ROLES = List.of(
            "FINANCE_AUDITOR", "FINANCE_VIEWER", "PRODUCTION_PLANNER", "WORKSHOP_SUPERVISOR");

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void registersBothMomCostPermissionCodes() {
        List<String> codes = jdbc.queryForList(
                "SELECT DISTINCT permission FROM role_permission WHERE " + MOM_COST_SCOPE
                        + " ORDER BY permission", String.class);
        assertThat(codes).containsExactly("mom:cost:read", "mom:cost:run");
    }

    @Test
    void bindsAdminsAndFinanceRolesToReadAndRun() {
        assertThat(permissionsOf("PLATFORM_ADMIN"))
                .contains("mom:cost:read", "mom:cost:run");
        assertThat(permissionsOf("TENANT_ADMIN"))
                .contains("mom:cost:read", "mom:cost:run");
        assertThat(permissionsOf("FINANCE_MANAGER"))
                .contains("mom:cost:read", "mom:cost:run");
        assertThat(permissionsOf("FINANCE_ACCOUNTANT"))
                .contains("mom:cost:read", "mom:cost:run");
    }

    @Test
    void productionRolesReadCostWithoutRunningIt() {
        for (String role : READ_ONLY_ROLES) {
            List<String> permissions = permissionsOf(role);
            assertThat(permissions).as("缺少成本只读权限：" + role).contains("mom:cost:read");
            assertThat(permissions).as("成本运行权限越权授予：" + role)
                    .doesNotContain("mom:cost:run");
        }
    }

    @Test
    void runPermissionNeverGrantedWithoutRead() {
        Integer runOnly = jdbc.queryForObject("""
                SELECT COUNT(*) FROM role_permission r
                WHERE r.permission = 'mom:cost:run'
                  AND NOT EXISTS (SELECT 1 FROM role_permission p
                                  WHERE p.role = r.role AND p.permission = 'mom:cost:read')
                """, Integer.class);
        assertThat(runOnly).isZero();
    }

    @Test
    void everyGrantedRoleExistsInPlatformRoleCatalog() throws Exception {
        Path catalog = Path.of("../../../backend/platform/suite/src/main/resources/suite/role-catalog.txt");
        assertThat(Files.exists(catalog)).as("缺少角色目录快照").isTrue();
        List<String> catalogRoles = Files.readAllLines(catalog, StandardCharsets.UTF_8).stream()
                .map(String::trim)
                .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                .toList();

        List<String> roles = jdbc.queryForList(
                "SELECT DISTINCT role FROM role_permission WHERE " + MOM_COST_SCOPE, String.class);
        assertThat(roles).isNotEmpty();
        for (String role : roles) {
            assertThat(catalogRoles).as("角色码不在平台角色目录中：" + role).contains(role);
        }
    }

    private List<String> permissionsOf(String role) {
        return jdbc.queryForList(
                "SELECT permission FROM role_permission WHERE role = ?", String.class, role);
    }
}
