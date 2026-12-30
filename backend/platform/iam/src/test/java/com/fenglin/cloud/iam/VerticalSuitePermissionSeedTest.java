package com.fenglin.cloud.iam;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 行业垂直单元权限落库（V125 + V129）：107 个垂直权限码与 20 个行业租户角色模板。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iam_vertical_perms;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.jwt.secret=fl-test-jwt-signing-key-7f4c2b9e1a6d8c3f5b0e",
        "fl.security.crypto-salt=fl-test-crypto-salt-9a3f7c1e5b2d8a46",
        "fl.kms.key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
})
class VerticalSuitePermissionSeedTest {

    /** 医疗 9 + 教育 5 + 物流 6 = 20 个行业角色（role-catalog.txt 垂直段）。 */
    private static final List<String> INDUSTRY_ROLES = List.of(
            "CLN_CASHIER", "CLN_CASHIER_SUPERVISOR", "CLN_DATA_STEWARD", "CLN_DOCTOR",
            "CLN_INSURANCE_OFFICER", "CLN_MEDICAL_DIRECTOR", "CLN_NURSE", "CLN_PHARMACIST",
            "CLN_REGISTRATION_CLERK", "EDU_ACADEMIC_AFFAIRS", "EDU_ADMISSION_OFFICER",
            "EDU_CLASS_ADVISOR", "EDU_REGISTRAR", "EDU_TEACHER", "CRM_ACCOUNT_MANAGER",
            "DRIVER", "FLEET_MANAGER", "FREIGHT_AUDITOR", "TMS_DISPATCHER", "FINANCE_AUDITOR");

    private static final String VERTICAL_SCOPE = """
            permission LIKE 'cln:%' OR permission LIKE 'edu:%'
            OR permission LIKE 'fin:medical:%' OR permission LIKE 'fin:education:%'
            OR permission LIKE 'scm:tms:%' OR permission LIKE 'scm:freight:%'
            """;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void registersAllVerticalPermissionCodes() {
        // 14 个垂直单元在权限目录中登记 108 个权限码（医疗 63、教育 17、物流 28）；
        // 教育 +1 来自 V136__rbac_endpoint_permissions.sql 补齐的 edu.tuition.read
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT permission) FROM role_permission WHERE " + VERTICAL_SCOPE,
                Integer.class);
        assertThat(total).isEqualTo(108);

        // 平台兜底角色持有全部垂直权限，供套件导入期 FL110107 校验对标平台目录
        Integer platform = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT permission) FROM role_permission"
                        + " WHERE role = 'PLATFORM_ADMIN' AND (" + VERTICAL_SCOPE + ")",
                Integer.class);
        assertThat(platform).isEqualTo(107);
    }

    @Test
    void bindsIndustryTenantRoleTemplates() {
        for (String role : INDUSTRY_ROLES) {
            Integer granted = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM role_permission WHERE role = ?", Integer.class, role);
            assertThat(granted).as("行业角色模板未落库：" + role).isPositive();
        }

        assertThat(permissionsOf("CLN_DOCTOR"))
                .contains("cln:emr:sign", "cln:order:execute", "cln:prescription:issue",
                        "cln:visit:start");
        assertThat(permissionsOf("CLN_NURSE"))
                .contains("cln:queue:call", "cln:visit:triage");
        assertThat(permissionsOf("CLN_REGISTRATION_CLERK"))
                .contains("cln:registration:write", "cln:registration:cancel");
        assertThat(permissionsOf("CLN_CASHIER")).contains("fin:medical:charge");
        assertThat(permissionsOf("CLN_CASHIER_SUPERVISOR")).contains("fin:medical:refund:approve");
        assertThat(permissionsOf("CLN_INSURANCE_OFFICER"))
                .contains("fin:medical:claim", "fin:medical:settle");
        assertThat(permissionsOf("EDU_REGISTRAR")).contains("edu:student:status");
        assertThat(permissionsOf("EDU_ADMISSION_OFFICER")).contains("edu:admission:offer");
        // V129：退费审批独立权限点，财务经理与会计均持有（审批与资金操作分离）
        assertThat(permissionsOf("FINANCE_MANAGER")).contains("edu:tuition:refund:approve");
        assertThat(permissionsOf("FINANCE_ACCOUNTANT")).contains("edu:tuition:refund:approve");
        assertThat(permissionsOf("TMS_DISPATCHER"))
                .contains("scm:tms:dispatch:write", "scm:tms:order:write",
                        // V131：建单派车闭环所需的读权限（订单池/派车单/车辆/班次）
                        "scm:tms:order:read", "scm:tms:dispatch:read",
                        "scm:tms:vehicle:read", "scm:tms:shift:read",
                        // V133：控制塔运费/对账 KPI 卡片所需只读权限
                        "scm:freight:calc:read", "scm:freight:recon:read",
                        // V135：调度员需自助建司机班次（POST /api/scm/tms/driver-shifts）
                        "scm:tms:shift:write");
        assertThat(permissionsOf("FLEET_MANAGER")).contains("scm:tms:geofence:write");
        assertThat(permissionsOf("FREIGHT_AUDITOR")).contains("scm:freight:calc");

        // V134：租户管理员持有全部 cln:* 权限，财务经理可读教育收费
        assertThat(permissionsOf("TENANT_ADMIN"))
                .contains("cln:patient:read", "cln:registration:create", "cln:emr:sign",
                        "cln:queue:call");
        Integer clnTotal = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT permission) FROM role_permission WHERE permission LIKE 'cln:%'",
                Integer.class);
        Integer clnGranted = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT permission) FROM role_permission"
                        + " WHERE role = 'TENANT_ADMIN' AND permission LIKE 'cln:%'",
                Integer.class);
        assertThat(clnGranted).as("TENANT_ADMIN 应持有全部 cln:* 权限").isEqualTo(clnTotal);
        assertThat(permissionsOf("FINANCE_MANAGER"))
                .contains("fin:education:read")
                // 只读：财务经理不应通过本迁移获得教育收费写/退款权限
                .doesNotContain("fin:education:write", "fin:education:refund");

        // 行业角色模板不得混入平台管理权限，避免租户越权
        String placeholders = String.join(",", Collections.nCopies(
                INDUSTRY_ROLES.size(), "?"));
        Integer adminGrants = jdbc.queryForObject(
                "SELECT COUNT(*) FROM role_permission WHERE role IN (" + placeholders
                        + ") AND permission LIKE 'admin.%'",
                Integer.class, INDUSTRY_ROLES.toArray());
        assertThat(adminGrants).isZero();
    }

    private List<String> permissionsOf(String role) {
        return jdbc.queryForList(
                "SELECT permission FROM role_permission WHERE role = ?", String.class, role);
    }
}
