package com.fenglin.cloud.eam;

import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * 固定资产测试用身份头：模拟网关完成认证后注入的受信头。
 */
final class EamTestSupport {

    static final String ALL_PERMISSIONS = "eam:read,eam:asset:write,eam:asset:dispose,"
            + "eam:depreciation:run,eam:inventory:write,eam:facility:read,eam:facility:write,"
            + "eam:facility:book,eam:visitor:read,eam:visitor:write";

    private EamTestSupport() {
    }

    static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, String tenantId,
                                            String userId, String role, String... permissions) {
        return builder
                .header("X-FL-User", userId)
                .header("X-FL-User-Name", "资产测试用户")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-Roles", role)
                .header("X-FL-Perms", String.join(",", permissions));
    }
}
