package com.fenglin.cloud.hcm;

import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * 考勤测试用身份头：模拟网关完成认证后注入的受信头。
 */
final class AttTestSupport {

    static final String ALL_PERMISSIONS = "att:read,att:clock,att:schedule:write,"
            + "att:leave:approve,att:summary:close";

    private AttTestSupport() {
    }

    static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, String tenantId,
                                            String userId, String role, String... permissions) {
        return builder
                .header("X-FL-User", userId)
                .header("X-FL-User-Name", "考勤测试用户")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-Roles", role)
                .header("X-FL-Perms", String.join(",", permissions));
    }
}
