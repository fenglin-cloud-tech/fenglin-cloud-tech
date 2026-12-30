package com.fenglin.cloud.search.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 从网关受信头解析四层权限快照。搜索服务不自行实现权限体系：
 * 单元来自 {@code X-FL-Units}，数据范围来自 {@code X-FL-Data-Scope}（SELF/ORG/ORG_SUB/SPECIFIED/ALL），
 * 权限码来自令牌声明的 {@code TenantContext.permissions()}。
 */
@Component
public class SearchAclResolver {

    public static final String UNITS_HEADER = "X-FL-Units";
    public static final String DATA_SCOPE_HEADER = "X-FL-Data-Scope";
    public static final String ORG_ID_HEADER = "X-FL-Org-Id";
    public static final String ORG_PATH_HEADER = "X-FL-Org-Path";
    public static final String ORG_PATHS_HEADER = "X-FL-Org-Paths";
    public static final String DOC_GRANTS_HEADER = "X-FL-Doc-Grants";

    private static final int MAX_ORG_PATHS = 200;
    private static final int MAX_DOC_GRANTS = 100;

    /**
     * 解析相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    public SearchAcl resolve(HttpServletRequest request) {
        String tenantId = TenantContext.tenantId();
        String userId = TenantContext.userId();
        Set<String> units = csv(request.getHeader(UNITS_HEADER));
        List<String> orgPaths = new ArrayList<>(csv(request.getHeader(ORG_PATHS_HEADER)));
        if (orgPaths.size() > MAX_ORG_PATHS) {
            // 超过上限时保留前 200 条，防止超长 IN 列表拖垮查询；其余由后置校验兜底
            orgPaths = new ArrayList<>(orgPaths.subList(0, MAX_ORG_PATHS));
        }
        List<String> grants = new ArrayList<>(csv(request.getHeader(DOC_GRANTS_HEADER)));
        if (grants.size() > MAX_DOC_GRANTS) {
            grants = new ArrayList<>(grants.subList(0, MAX_DOC_GRANTS));
        }
        return new SearchAcl(tenantId, userId, units, TenantContext.permissions(),
                TenantContext.roles(), scope(request.getHeader(DATA_SCOPE_HEADER)),
                request.getHeader(ORG_ID_HEADER), request.getHeader(ORG_PATH_HEADER),
                orgPaths, new LinkedHashSet<>(grants), TenantContext.isPlatformAdmin());
    }

    /** 内部写入/事件入口没有用户数据范围，只需要租户上下文。 */
    public String requireTenant() {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.unauthorized("缺少租户上下文");
        }
        return tenantId;
    }

    private static SearchAcl.Scope scope(String header) {
        if (header == null || header.isBlank()) {
            return SearchAcl.Scope.NONE;
        }
        try {
            return SearchAcl.Scope.valueOf(header.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return SearchAcl.Scope.NONE;
        }
    }

    private static Set<String> csv(String header) {
        if (header == null || header.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(header.split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
