package com.fenglin.cloud.search.service;

import java.util.List;
import java.util.Set;

/**
 * 搜索调用者的四层权限快照（全部来自网关受信头 + 令牌，客户端不可关闭）：
 * 租户 → 已订阅单元 → 数据范围 → 权限码。
 *
 * <p>任一层缺失即 fail-closed：SQL 注入 {@code 1=0}，返回空结果且不提示“无权限”，避免越权探测。</p>
 */
public record SearchAcl(String tenantId, String userId, Set<String> units, Set<String> permissions,
                        Set<String> roles, Scope dataScope, String orgId, String orgPath,
                        List<String> orgPaths, Set<String> docGrants, boolean platformAdmin) {

    /**
     * 统一搜索枚举，限定字段取值集合。
     */
    public enum Scope {
        NONE, SELF, ORG, ORG_SUB, SPECIFIED, ALL
    }

    public SearchAcl {
        units = units == null ? Set.of() : Set.copyOf(units);
        permissions = permissions == null ? Set.of() : Set.copyOf(permissions);
        roles = roles == null ? Set.of() : Set.copyOf(roles);
        orgPaths = orgPaths == null ? List.of() : List.copyOf(orgPaths);
        docGrants = docGrants == null ? Set.of() : Set.copyOf(docGrants);
    }

    /**
     * 处理相关数据，入参依次为租户标识、用户标识。
     *
     * @param tenantId 租户标识
     *
     * @param userId 用户标识
     *
     * @return 相关数据
     */
    public static SearchAcl empty(String tenantId, String userId) {
        return new SearchAcl(tenantId, userId, Set.of(), Set.of(), Set.of(), Scope.NONE,
                null, null, List.of(), Set.of(), false);
    }

    /** 四层是否齐备；不齐备时查询必须返回 0 行。 */
    public boolean usable() {
        if (tenantId == null || tenantId.isBlank()) {
            return false;
        }
        if (units.isEmpty()) {
            return false;
        }
        if (!platformAdmin && permissions.isEmpty()) {
            return false;
        }
        return switch (dataScope == null ? Scope.NONE : dataScope) {
            case NONE -> false;
            case SELF, ALL -> true;
            case ORG, ORG_SUB -> orgPath != null && !orgPath.isBlank();
            case SPECIFIED -> !orgPaths.isEmpty();
        };
    }
}
