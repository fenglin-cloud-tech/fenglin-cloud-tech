package com.fenglin.cloud.iam.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 平台三员角色与职责分离策略。
 *
 * <p>与既有 {@code PLATFORM_ADMIN} 解耦：PLATFORM_ADMIN 继续承担历史平台运营能力，
 * 三员角色只授予各自的最小权限点。互斥规则在两层强制：</p>
 * <ol>
 *   <li>授权变更：{@link #separationViolation(Set)} 阻止把冲突权限授予同一账号；</li>
 *   <li>登录与接口：同一账号若同时具备"授权/策略变更"与"审计读取/清改"两组权限，
 *       管理端登录直接 403 并写审计，接口层再由权限点分别拦截。</li>
 * </ol>
 */
public final class PlatformRoles {

    public static final String SYSTEM_ADMIN = "SYSTEM_ADMIN";
    public static final String SECURITY_ADMIN = "SECURITY_ADMIN";
    public static final String SECURITY_AUDITOR = "SECURITY_AUDITOR";
    public static final String PLATFORM_ADMIN = "PLATFORM_ADMIN";

    /** 三员角色集合（不含 PLATFORM_ADMIN）。 */
    public static final Set<String> THREE_ADMIN_ROLES = Set.of(
            SYSTEM_ADMIN, SECURITY_ADMIN, SECURITY_AUDITOR);

    /** 管理端可登录角色：三员 + 历史平台管理员。 */
    public static final Set<String> ADMIN_CONSOLE_ROLES = Set.of(
            SYSTEM_ADMIN, SECURITY_ADMIN, SECURITY_AUDITOR, PLATFORM_ADMIN);

    /** 授权/策略变更类权限（A 组）。 */
    public static final Set<String> CHANGE_PERMISSIONS = Set.of(
            "admin.user.write", "admin.role.grant", "admin.policy.write", "admin.kms.rotate");

    /** 审计读取/清改类权限（B 组）。 */
    public static final Set<String> AUDIT_PERMISSIONS = Set.of(
            "audit.read", "audit.export", "admin.audit.read", "audit.anchor.read",
            "audit.retention.purge");

    private PlatformRoles() {
    }

    /**
     * 处理平台，入参依次为roles 入参。
     *
     * @param roles roles 入参
     *
     * @return 平台
     */
    public static Set<String> platformRoles(Collection<String> roles) {
        if (roles == null || roles.isEmpty()) {
            return Set.of();
        }
        Set<String> result = new LinkedHashSet<>();
        for (String role : roles) {
            if (THREE_ADMIN_ROLES.contains(role)) {
                result.add(role);
            }
        }
        return result;
    }

    /**
     * 判断平台，入参依次为roles 入参。
     *
     * @param roles roles 入参
     *
     * @return 平台
     */
    public static boolean hasPlatformRole(Collection<String> roles) {
        return !platformRoles(roles).isEmpty();
    }

    /** 管理端控制台入口：按权限点返回，前端据此渲染独立入口。 */
    public static List<String> consoleEntries(Set<String> permissions) {
        List<String> entries = new ArrayList<>(3);
        if (permissions.contains("admin.console.users")) {
            entries.add("users");
        }
        if (permissions.contains("admin.console.security")) {
            entries.add("security");
        }
        if (permissions.contains("admin.console.audit")) {
            entries.add("audit");
        }
        return entries;
    }

    /**
     * 职责分离校验。
     *
     * @param permissions 同一账号合并后的全部权限点
     * @return null 表示合规；否则返回可读的冲突说明
     */
    public static String separationViolation(Set<String> permissions) {
        if (permissions == null || permissions.isEmpty()) {
            return null;
        }
        Set<String> change = permissions.stream().filter(CHANGE_PERMISSIONS::contains)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> audit = permissions.stream().filter(AUDIT_PERMISSIONS::contains)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (change.isEmpty() || audit.isEmpty()) {
            return null;
        }
        return "职责分离冲突：同一账号同时具备授权/策略变更权限 " + change
                + " 与审计读取/清改权限 " + audit
                + "。请拆分为系统管理员/安全管理员与审计管理员两个独立账号。";
    }

    /** 授权前的目标账号校验：合并后的权限不得跨越 A/B 两组。 */
    public static void requireAssignable(Set<String> resultingPermissions) {
        String violation = separationViolation(resultingPermissions);
        if (violation != null) {
            throw new ApiException("FL100409", violation,
                    HttpStatus.CONFLICT);
        }
    }
}
