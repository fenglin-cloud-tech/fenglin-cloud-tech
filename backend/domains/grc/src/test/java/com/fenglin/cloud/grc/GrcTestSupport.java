package com.fenglin.cloud.grc;

import java.time.LocalDate;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * 合同测试用身份头：模拟网关完成认证后注入的受信头。
 */
final class GrcTestSupport {

    static final String ALL_PERMISSIONS = "grc:read,grc:contract:write,grc:contract:approve,"
            + "grc:contract:sign,grc:contract:archive,"
            + "grc:legal:read,grc:legal:write,grc:legal:close,"
            + "grc:audit:read,grc:audit:write,grc:audit:execute";

    static final String LEGAL_AUDIT_PERMISSIONS = "grc:legal:read,grc:legal:write,grc:legal:close,"
            + "grc:audit:read,grc:audit:write,grc:audit:execute";


    private GrcTestSupport() {
    }

    static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, String tenantId,
                                            String userId, String role, String... permissions) {
        return builder
                .header("X-FL-User", userId)
                .header("X-FL-User-Name", "合同测试用户")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-Roles", role)
                .header("X-FL-Perms", String.join(",", permissions));
    }

    /**
     * 按系统当天对齐示范合同的到期日与里程碑日期：保留「3 份合同在 30 天扫描窗口内、
     * 其中 ctr_demo_006 与 ctr_demo_007 各有一条待办里程碑」的种子语义，
     * 使到期提醒相关用例不依赖固定日历日期。
     *
     * @param jdbc 测试库连接
     */
    static void alignExpiringContractDates(JdbcTemplate jdbc) {
        LocalDate today = LocalDate.now();
        alignContract(jdbc, "ctr_demo_005", today.plusDays(10));
        alignContract(jdbc, "ctr_demo_006", today.plusDays(20));
        alignContract(jdbc, "ctr_demo_007", today.plusDays(5));
        jdbc.update("UPDATE grc_contract_milestone SET due_date = ? WHERE tenant_id = ? AND id = ?",
                today.plusDays(20), "tnt_demo", "mil_demo_006_03");
        jdbc.update("UPDATE grc_contract_milestone SET due_date = ? WHERE tenant_id = ? AND id = ?",
                today.plusDays(5), "tnt_demo", "mil_demo_007_03");
    }

    private static void alignContract(JdbcTemplate jdbc, String contractId, LocalDate endDate) {
        jdbc.update("UPDATE grc_contract SET end_date = ? WHERE tenant_id = ? AND id = ?",
                endDate, "tnt_demo", contractId);
    }
}
