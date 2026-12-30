package com.fenglin.cloud.tenant.isolation;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.PublicEndpoint;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.DbRouteView;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.PagedRoutes;

/**
 * 数据源路由：管理端清单与数据面内部解析（契约 Route 标签）。
 */
@Tag(name = "租户 · Route")
@RestController
public class RouteController {

    private final IsolationProfileService profileService;

    public RouteController(IsolationProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping({"/api/v1/admin/isolation/routes", "/api/admin/isolation/routes"})
    @RequirePermission({"admin.tenant.read"})
    public ApiResponse<PagedRoutes> list(
            @RequestParam(value = "level", required = false) String level,
            @RequestParam(value = "clusterCode", required = false) String clusterCode,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        return ApiResponse.ok(profileService.listRoutes(level, clusterCode, page, size));
    }

    @PublicEndpoint
    @GetMapping({"/api/v1/internal/tenant/route", "/api/internal/tenant/route"})
    public ApiResponse<DbRouteView> resolve(
            @RequestHeader(value = "X-FL-Tenant", required = false) String tenantId,
            @RequestParam(value = "database", required = false) String database) {
        return ApiResponse.ok(profileService.resolveRoute(tenantId, database));
    }
}
