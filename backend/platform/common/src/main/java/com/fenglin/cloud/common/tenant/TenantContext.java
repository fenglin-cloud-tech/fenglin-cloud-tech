package com.fenglin.cloud.common.tenant;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.Callable;

/**
 * 全链路租户上下文。由 TenantContextFilter 写入，业务代码只读。
 *
 * <p>异步透传：请求线程之外的执行必须经 {@link #wrap(Runnable)} 或
 * {@link #wrap(Callable)} 包裹；Spring 线程池由 {@link TenantContextTaskDecorator}
 * 自动完成该动作，禁止在异步线程里直接读取 ThreadLocal。</p>
 */
public final class TenantContext {

    private static final ThreadLocal<Holder> HOLDER = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(String requestId, String tenantId, String userId, String userName,
                           Set<String> roles, Set<String> permissions, String clientId) {
        HOLDER.set(new Holder(requestId, tenantId, userId, userName,
                roles == null ? Set.of() : roles,
                permissions == null ? Set.of() : permissions,
                clientId));
    }

    /**
     * 处理相关数据。
     */
    public static void clear() {
        HOLDER.remove();
    }

    /**
     * 登录等开放入口在通过口令校验后补写操作人，供 PostgreSQL RLS 的 app.user_id 会话变量使用。
     * 不改变已存在的租户信息。
     */
    public static void setActor(String userId, String userName, String clientId) {
        Holder h = HOLDER.get();
        if (h == null) {
            set("", null, userId, userName, Set.of(), Set.of(), clientId);
            return;
        }
        HOLDER.set(new Holder(h.requestId, h.tenantId, userId, userName,
                h.roles, h.permissions, clientId == null ? h.clientId : clientId));
    }

    /**
     * 处理请求体。
     *
     * @return 请求体
     */
    public static String requestId() {
        Holder h = HOLDER.get();
        return h == null ? "" : h.requestId;
    }

    /**
     * 捕获当前线程的租户上下文，返回可在其它线程执行的 {@link Runnable}。
     * 执行结束（含异常）后自动清理目标线程上下文，避免线程池串租户。
     *
     * @param task 原任务，不能为空
     * @return 透传租户上下文的任务
     */
    public static Runnable wrap(Runnable task) {
        Holder captured = HOLDER.get();
        return () -> {
            Holder previous = HOLDER.get();
            HOLDER.set(captured);
            try {
                task.run();
            } finally {
                restore(previous);
            }
        };
    }

    /**
     * 捕获当前线程的租户上下文，返回可在其它线程执行的 {@link Callable}。
     *
     * @param task 原任务，不能为空
     * @param <T>  返回值类型
     * @return 透传租户上下文的调用任务
     */
    public static <T> Callable<T> wrap(Callable<T> task) {
        Holder captured = HOLDER.get();
        return () -> {
            Holder previous = HOLDER.get();
            HOLDER.set(captured);
            try {
                return task.call();
            } finally {
                restore(previous);
            }
        };
    }

    private static void restore(Holder previous) {
        if (previous == null) {
            HOLDER.remove();
        } else {
            HOLDER.set(previous);
        }
    }

    /**
     * 处理租户。
     *
     * @return 租户
     */
    public static String tenantId() {
        Holder h = HOLDER.get();
        return h == null ? null : h.tenantId;
    }

    /**
     * 处理租户。
     *
     * @return 租户
     */
    public static String requireTenantId() {
        String tid = tenantId();
        if (tid == null || tid.isBlank()) {
            throw new IllegalStateException("tenant context missing");
        }
        return tid;
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public static String userId() {
        Holder h = HOLDER.get();
        return h == null ? null : h.userId;
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public static String userName() {
        Holder h = HOLDER.get();
        return h == null ? null : h.userName;
    }

    /**
     * 处理客户端。
     *
     * @return 客户端
     */
    public static String clientId() {
        Holder h = HOLDER.get();
        return h == null ? null : h.clientId;
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public static Set<String> roles() {
        Holder h = HOLDER.get();
        return h == null ? Set.of() : Collections.unmodifiableSet(h.roles);
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public static Set<String> permissions() {
        Holder h = HOLDER.get();
        return h == null ? Set.of() : Collections.unmodifiableSet(h.permissions);
    }

    /**
     * 判断权限，入参依次为权限点。
     *
     * @param permission 权限点
     *
     * @return 权限
     */
    public static boolean hasPermission(String permission) {
        return permissions().contains(permission);
    }

    /**
     * 仅历史 PLATFORM_ADMIN 拥有权限点层面的超级放行；三员角色必须逐项受权限点约束，
     * 否则"审计只读"等边界会被绕过。
     */
    public static boolean isPlatformAdmin() {
        return roles().contains("PLATFORM_ADMIN");
    }

    /**
     * 平台级操作者（含三员）：用于跨租户数据范围与 RLS 的 app.platform_admin 会话变量，
     * 不代表绕过权限点校验。
     */
    public static boolean isPlatformOperator() {
        return roles().contains("PLATFORM_ADMIN")
                || roles().contains("SYSTEM_ADMIN")
                || roles().contains("SECURITY_ADMIN")
                || roles().contains("SECURITY_AUDITOR");
    }

    private record Holder(String requestId, String tenantId, String userId, String userName,
                          Set<String> roles, Set<String> permissions, String clientId) {
        private Holder {
            roles = new LinkedHashSet<>(roles);
            permissions = new LinkedHashSet<>(permissions);
        }
    }
}
