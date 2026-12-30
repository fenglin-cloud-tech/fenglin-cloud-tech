package com.fenglin.cloud.hcm;

import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * 测试用身份头：模拟网关完成认证后注入的受信头。
 */
final class HcmTestSupport {

    static final String ALL_PERMISSIONS = "hcm:read,hcm:employee:write,hcm:org:write,"
            + "hcm:employee:offboard";

    private HcmTestSupport() {
    }

    static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, String tenantId,
                                            String role, String... permissions) {
        return builder
                .header("X-FL-User", "u_test")
                .header("X-FL-User-Name", "测试用户")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-Roles", role)
                .header("X-FL-Perms", String.join(",", permissions));
    }

    static MockHttpServletRequestBuilder asUser(MockHttpServletRequestBuilder builder,
                                                String tenantId, String userId, String role,
                                                String... permissions) {
        return builder
                .header("X-FL-User", userId)
                .header("X-FL-User-Name", "测试用户")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-Roles", role)
                .header("X-FL-Perms", String.join(",", permissions));
    }
}
