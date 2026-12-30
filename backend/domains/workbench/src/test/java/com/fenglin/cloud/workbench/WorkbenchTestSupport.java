package com.fenglin.cloud.workbench;

import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * 测试用身份头：模拟网关完成认证后注入的受信头。
 */
final class WorkbenchTestSupport {

    static final String ALL_PERMISSIONS = "workbench:read,workbench:todo:approve,"
            + "workbench:message:write,workbench:app:subscribe";

    private WorkbenchTestSupport() {
    }

    static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, String tenantId,
                                            String... permissions) {
        return builder
                .header("X-FL-User", "u_test")
                .header("X-FL-User-Name", "测试用户")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-Roles", "EMPLOYEE")
                .header("X-FL-Perms", String.join(",", permissions));
    }

    static MockHttpServletRequestBuilder internalEvent(MockHttpServletRequestBuilder builder,
                                                       String tenantId, String topic) {
        return builder
                .header("X-FL-User", "event-relay")
                .header("X-FL-User-Name", "事件中继")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-Event-Topic", topic);
    }
}
