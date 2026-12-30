package com.fenglin.cloud.iam.service;

import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 登录/切租户订阅状态拦截（拦截点 1）：
 * - SUSPENDED/SUSPENDED 订阅：仅管理员可进入；
 * - EXPIRED/FROZEN/TERMINATED：拒绝进入，返回 FL110204。
 * 控制面不可用时放行（旧快照语义），避免身份面被计费面拖垮。
 */
@Component
public class TenantSubscriptionGuard {

    private static final Set<String> ADMIN_ROLES = Set.of("PLATFORM_ADMIN", "SYSTEM_ADMIN",
            "SECURITY_ADMIN", "SECURITY_AUDITOR", "TENANT_ADMIN");

    private final TenantEntitlementClient entitlementClient;

    public TenantSubscriptionGuard(TenantEntitlementClient entitlementClient) {
        this.entitlementClient = entitlementClient;
    }

    /**
     * 校验租户订阅状态对当前操作者的准入结果。
     *
     * @return true 表示允许但仅只读（SUSPENDED 且管理员）
     */
    public boolean checkEntry(String tenantId, Set<String> roles) {
        if (tenantId == null || tenantId.isBlank()) {
            return false;
        }
        TenantEntitlementClient.Snapshot snapshot = entitlementClient.snapshot(tenantId).orElse(null);
        if (snapshot == null) {
            return false;
        }
        String tenantStatus = snapshot.tenantStatus();
        String subscriptionStatus = snapshot.subscriptionStatus();
        if ("FROZEN".equals(tenantStatus) || "TERMINATED".equals(tenantStatus)
                || "EXPIRED".equals(subscriptionStatus)) {
            throw new ApiException("FL110204", "租户订阅已过期或冻结，禁止登录", HttpStatus.FORBIDDEN);
        }
        boolean suspended = "SUSPENDED".equals(tenantStatus) || "SUSPENDED".equals(subscriptionStatus);
        if (suspended && roles.stream().noneMatch(ADMIN_ROLES::contains)) {
            throw new ApiException("FL110204", "租户已停用，仅管理员可登录", HttpStatus.FORBIDDEN);
        }
        return suspended;
    }

    /** 只读权限：read/list/access/export/download 结尾，写权限一律剔除。 */
    public static boolean isReadPermission(String permission) {
        if (permission == null) {
            return false;
        }
        String value = permission.toLowerCase();
        return value.endsWith(":read") || value.endsWith(".read")
                || value.endsWith(":list") || value.endsWith(".list")
                || value.endsWith(".access") || value.endsWith(":access")
                || value.endsWith(":export") || value.endsWith(".export")
                || value.endsWith(":download") || value.endsWith(".download");
    }
}
