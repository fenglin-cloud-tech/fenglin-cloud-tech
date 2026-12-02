package com.fenglin.auth.service;

import java.util.List;
import java.util.Set;

/**
 * OPEN-06 二期：平台切换令牌在目标租户下的权限收敛策略。
 *
 * <p>治理域延续一期口径，只下发读类权限点；八个业务域为了覆盖以 manage/design 命名的
 * GET 查询接口，下发目标租户 TENANT_ADMIN 的业务域权限，但写操作仍由网关按 HTTP 方法拒绝。
 * 高敏 PII / 薪资金额权限默认不下发，让下游按脱敏口径返回。</p>
 */
public final class CrossTenantPermissionPolicy {

    private static final List<String> GOVERNANCE_PREFIXES = List.of(
            "platform:tenant:",
            "platform:audit:",
            "platform:billing:",
            "platform:subscription",
            "tenant:iam:",
            "hub:iam:",
            "hub:audit:"
    );

    private static final List<String> BUSINESS_PREFIXES = List.of(
            "crm:",
            "biz:collab:",
            "tenant:collab:",
            "talent:",
            "biz:talent:",
            "biz:finance:",
            "tenant:finance:",
            "biz:devops:",
            "tenant:devops:",
            "service:",
            "biz:service:",
            "biz:lowcode:",
            "tenant:lowcode:",
            "legal:",
            "tenant:legal:",
            "admin:legal:report:",
            "ai:",
            "tenant:ai:",
            "biz:report:",
            "tenant:report:"
    );

    private static final Set<String> READ_ACTIONS = Set.of("read", "view", "list", "query");

    /** 高敏权限：默认不下发，下游按脱敏逻辑返回；需要放开时由产品口径单独确认。 */
    private static final Set<String> SENSITIVE_CODES = Set.of(
            "talent:payroll:amount:view"
    );

    private static final String PII_SEGMENT = "pii";

    private CrossTenantPermissionPolicy() {
    }

    public static boolean isCrossTenantReadable(String code) {
        if (code == null || code.isBlank() || isSensitive(code)) {
            return false;
        }
        if (isGovernance(code)) {
            return isReadOnlyGovernance(code);
        }
        return isBusiness(code);
    }

    public static boolean isGovernance(String code) {
        return GOVERNANCE_PREFIXES.stream().anyMatch(code::startsWith);
    }

    public static boolean isBusiness(String code) {
        return BUSINESS_PREFIXES.stream().anyMatch(code::startsWith);
    }

    public static boolean isSensitive(String code) {
        if (SENSITIVE_CODES.contains(code)) {
            return true;
        }
        for (String segment : code.split(":")) {
            if (PII_SEGMENT.equals(segment)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 治理域内只下发读/查类后缀，加上组织树 GET 所需的 {@code tenant:iam:org:manage}。
     */
    static boolean isReadOnlyGovernance(String code) {
        if ("tenant:iam:org:manage".equals(code)) {
            return true;
        }
        int index = code.lastIndexOf(':');
        String action = index < 0 ? code : code.substring(index + 1);
        return READ_ACTIONS.contains(action);
    }
}
