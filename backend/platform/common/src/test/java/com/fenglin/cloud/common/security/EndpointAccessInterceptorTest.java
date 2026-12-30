package com.fenglin.cloud.common.security;

import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import com.fenglin.cloud.common.tenant.TenantContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 端点访问策略守卫：默认拒绝，显式声明才放行。
 */
class EndpointAccessInterceptorTest {

    private final EndpointAccessInterceptor interceptor = new EndpointAccessInterceptor();

    /** 已声明权限点的业务端点。 */
    static class PermissionEndpoints {
        @RequirePermission({"demo:read"})
        public void read() {
        }
    }

    /** 内部端点。 */
    @InternalEndpoint
    static class InternalEndpoints {
        public void sync() {
        }
    }

    /** 公开端点。 */
    static class PublicEndpoints {
        @PublicEndpoint
        public void login() {
        }
    }

    /** 已认证端点。 */
    static class AuthEndpoints {
        @AuthenticatedEndpoint
        public void me() {
        }
    }

    /** 未声明策略的端点。 */
    static class UndeclaredEndpoints {
        public void legacy() {
        }
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    void undeclaredEndpointIsRejectedByDefault() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean allowed = interceptor.preHandle(new MockHttpServletRequest(), response,
                handler(UndeclaredEndpoints.class, "legacy"));
        assertFalse(allowed);
        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("FL100403"));
    }

    @Test
    void declaredStrategyIsAllowed() throws Exception {
        assertTrue(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(),
                handler(PermissionEndpoints.class, "read")));
        assertTrue(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(),
                handler(PublicEndpoints.class, "login")));
    }

    @Test
    void internalEndpointRequiresServiceCallerOrPlatformOperator() throws Exception {
        MockHttpServletResponse denied = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(new MockHttpServletRequest(), denied,
                handler(InternalEndpoints.class, "sync")));
        assertEquals(403, denied.getStatus());

        MockHttpServletRequest withCaller = new MockHttpServletRequest();
        withCaller.setAttribute(EndpointAccessInterceptor.SERVICE_CALLER_ATTRIBUTE, "fl-fin");
        assertTrue(interceptor.preHandle(withCaller, new MockHttpServletResponse(),
                handler(InternalEndpoints.class, "sync")));
    }

    @Test
    void authenticatedEndpointRequiresUserContext() throws Exception {
        MockHttpServletResponse denied = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(new MockHttpServletRequest(), denied,
                handler(AuthEndpoints.class, "me")));
        assertEquals(403, denied.getStatus());

        TenantContext.set("req-test", "tnt_demo", "u_demo", "演示用户",
                Set.of("EMPLOYEE"), Set.of("demo:read"), "fl-user");
        assertTrue(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(),
                handler(AuthEndpoints.class, "me")));
    }

    private static HandlerMethod handler(Class<?> type, String method) throws ReflectiveOperationException {
        return new HandlerMethod(type.getDeclaredConstructor().newInstance(),
                type.getDeclaredMethod(method));
    }
}
