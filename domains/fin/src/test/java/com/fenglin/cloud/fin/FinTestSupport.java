package com.fenglin.cloud.fin;

import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * 测试用身份头：模拟网关完成认证后注入的受信头。
 */
final class FinTestSupport {

    static final String ALL_PERMISSIONS = "fin:read,fin:voucher:write,fin:voucher:review,"
            + "fin:voucher:post,fin:period:close,fin:report:read,fin:account:write,"
            + "fin:ar:read,fin:ar:write,fin:ar:issue,fin:ar:receipt,"
            + "fin:ap:read,fin:ap:write,fin:ap:register,fin:ap:payment,"
            + "fin:budget:read,fin:budget:write,fin:budget:approve,"
            + "fin:tax:read,fin:tax:write,fin:tax:file,"
            + "fin:travel:read,fin:travel:write,fin:travel:approve,"
            + "fin:treasury:read,fin:treasury:write,fin:treasury:execute,"
            + "fin:consolidation:read,fin:consolidation:write,fin:consolidation:run";

    static final String ACCOUNTANT = "u_caiwu";
    static final String MANAGER = "u_caiwuzhuguan";
    static final String POSTER = "u_poster";

    private FinTestSupport() {
    }

    static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, String tenantId,
                                            String userId, String... permissions) {
        return builder
                .header("X-FL-User", userId)
                .header("X-FL-User-Name", "测试用户")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-Roles", "FINANCE")
                .header("X-FL-Perms", String.join(",", permissions));
    }
}
