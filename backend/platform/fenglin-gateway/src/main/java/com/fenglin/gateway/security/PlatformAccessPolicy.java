package com.fenglin.gateway.security;

import org.springframework.http.HttpMethod;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * OPEN-06 跨租户只读边界：平台切换令牌只能读取平台治理域与八个业务域。
 *
 * <p>采用<b>正向白名单</b>：只有列出的路径可跨租户访问，且方法必须是安全方法
 * （GET/HEAD/OPTIONS）。写、删、审批等变更操作在网关直接拒绝，不会进入下游服务。</p>
 *
 * <p>二期把八个业务域纳入只读范围，但仍保持两条硬边界：
 * 业务域内的 {@code /internal/} 内部接口不开放；非安全方法一律拒绝。</p>
 */
public final class PlatformAccessPolicy {

    public static final String READ_ONLY_MESSAGE =
            "平台切换令牌为只读：仅允许跨租户查询平台治理域与八个业务域（云销/云协/云才/云财/云研/云服/云法/云智）";
    public static final String OUT_OF_SCOPE_MESSAGE =
            "跨租户只读范围仅限平台治理域与八个业务域的查询接口";

    private static final Set<String> SAFE_METHODS = Set.of(
            HttpMethod.GET.name(), HttpMethod.HEAD.name(), HttpMethod.OPTIONS.name());

    /** 正向前缀白名单：命中即允许（仍需方法为安全方法）。 */
    private static final List<String> GOVERNANCE_PATHS = List.of(
            "/api/hub/v1/admin/tenants",
            "/api/hub/v1/admin/orgs",
            "/api/hub/v1/admin/users",
            "/api/hub/v1/admin/roles",
            "/api/hub/v1/admin/permissions",
            "/api/hub/v1/admin/menus",
            "/api/hub/v1/admin/dicts",
            "/api/hub/v1/admin/params",
            "/api/hub/v1/admin/audits",
            "/api/hub/v1/admin/audit",
            "/api/hub/v1/admin/subscriptions",
            "/api/hub/v1/sso/userinfo"
    );

    /** 业务域前缀 → 审计域标识。顺序与网关路由保持一致，便于审计直接读取域名。 */
    private static final Map<String, String> BUSINESS_PREFIXES = new LinkedHashMap<>();

    static {
        BUSINESS_PREFIXES.put("/api/crm/", "crm");
        BUSINESS_PREFIXES.put("/api/collab/", "collab");
        BUSINESS_PREFIXES.put("/api/talent/", "talent");
        BUSINESS_PREFIXES.put("/api/finance/", "finance");
        BUSINESS_PREFIXES.put("/api/rnd/", "rnd");
        BUSINESS_PREFIXES.put("/api/service/", "service");
        BUSINESS_PREFIXES.put("/api/legal/", "legal");
        BUSINESS_PREFIXES.put("/api/intelligence/", "intelligence");
    }

    private static final String INTERNAL_SEGMENT = "/internal/";

    private PlatformAccessPolicy() {
    }

    public static boolean isSafeMethod(String method) {
        return method != null && SAFE_METHODS.contains(method.toUpperCase());
    }

    public static boolean isGovernancePath(String path) {
        if (path == null) {
            return false;
        }
        return GOVERNANCE_PATHS.stream()
                .anyMatch(prefix -> path.equals(prefix) || path.startsWith(prefix + "/"));
    }

    public static boolean isBusinessDomainPath(String path) {
        return domainOf(path) != null;
    }

    /**
     * 跨租户只读可访问路径：平台治理域或八个业务域，且不能是业务域内部接口。
     * 这里只判断路径，方法由 {@link #isSafeMethod(String)} 单独判断。
     */
    public static boolean isCrossTenantReadablePath(String path) {
        if (path == null) {
            return false;
        }
        if (isGovernancePath(path)) {
            return true;
        }
        return isBusinessDomainPath(path) && !path.contains(INTERNAL_SEGMENT);
    }

    /** 审计用：把请求路径映射成域名；治理域返回 platform。 */
    public static String domainOf(String path) {
        if (path == null) {
            return null;
        }
        for (Map.Entry<String, String> entry : BUSINESS_PREFIXES.entrySet()) {
            if (path.startsWith(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }
}
