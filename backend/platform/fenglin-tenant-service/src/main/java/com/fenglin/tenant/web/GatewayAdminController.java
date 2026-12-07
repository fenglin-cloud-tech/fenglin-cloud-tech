package com.fenglin.tenant.web;

import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.security.PermissionGuard;
import com.fenglin.tenant.service.GatewayConfigService;
import com.fenglin.tenant.web.dto.GatewayDtos.CreateRouteRequest;
import com.fenglin.tenant.web.dto.GatewayDtos.RouteView;
import com.fenglin.tenant.web.dto.GatewayDtos.RuleRequest;
import com.fenglin.tenant.web.dto.GatewayDtos.RuleView;
import com.fenglin.tenant.web.dto.GatewayDtos.UpdateRouteRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 网关管理：路由草稿/发布/回滚与灰度、限流规则。
 *
 * <p>平台级配置，读接口要求 hub:gw:route:read，写接口要求 hub:gw:route:write。
 * 管理请求经网关 JWT 鉴权后由 AuthGlobalFilter 注入 X-Permissions，本服务做二次校验。</p>
 */
@RestController
@RequestMapping("/api/hub/v1/admin/gateway")
public class GatewayAdminController {

    private static final String READ_PERMISSION = "hub:gw:route:read";
    private static final String WRITE_PERMISSION = "hub:gw:route:write";

    private final GatewayConfigService gatewayConfigService;

    public GatewayAdminController(GatewayConfigService gatewayConfigService) {
        this.gatewayConfigService = gatewayConfigService;
    }

    @GetMapping("/routes")
    public ApiResponse<List<RouteView>> routes(
            @RequestHeader(value = "X-Permissions", required = false) String permissions) {
        PermissionGuard.require(permissions, READ_PERMISSION);
        return ApiResponse.success(gatewayConfigService.listRoutes());
    }

    @PostMapping("/routes")
    public ApiResponse<RouteView> createRoute(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @Valid @RequestBody CreateRouteRequest request) {
        PermissionGuard.require(permissions, WRITE_PERMISSION);
        return ApiResponse.success(gatewayConfigService.createRoute(request));
    }

    @PutMapping("/routes/{id}")
    public ApiResponse<RouteView> updateRoute(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long id,
            @Valid @RequestBody UpdateRouteRequest request) {
        PermissionGuard.require(permissions, WRITE_PERMISSION);
        return ApiResponse.success(gatewayConfigService.updateRoute(id, request));
    }

    @DeleteMapping("/routes/{id}")
    public ApiResponse<RouteView> deleteRoute(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long id) {
        PermissionGuard.require(permissions, WRITE_PERMISSION);
        return ApiResponse.success(gatewayConfigService.deleteRoute(id));
    }

    @PostMapping("/routes/{id}/publish")
    public ApiResponse<RouteView> publishRoute(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long id) {
        PermissionGuard.require(permissions, WRITE_PERMISSION);
        return ApiResponse.success(gatewayConfigService.publishRoute(id));
    }

    @PostMapping("/routes/{id}/rollback")
    public ApiResponse<RouteView> rollbackRoute(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long id) {
        PermissionGuard.require(permissions, WRITE_PERMISSION);
        return ApiResponse.success(gatewayConfigService.rollbackRoute(id));
    }

    @GetMapping("/rules")
    public ApiResponse<List<RuleView>> rules(
            @RequestHeader(value = "X-Permissions", required = false) String permissions) {
        PermissionGuard.require(permissions, READ_PERMISSION);
        return ApiResponse.success(gatewayConfigService.listRules());
    }

    @PostMapping("/rules")
    public ApiResponse<RuleView> createRule(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @Valid @RequestBody RuleRequest request) {
        PermissionGuard.require(permissions, WRITE_PERMISSION);
        return ApiResponse.success(gatewayConfigService.createRule(request));
    }

    @PutMapping("/rules/{id}")
    public ApiResponse<RuleView> updateRule(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long id,
            @Valid @RequestBody RuleRequest request) {
        PermissionGuard.require(permissions, WRITE_PERMISSION);
        return ApiResponse.success(gatewayConfigService.updateRule(id, request));
    }

    @DeleteMapping("/rules/{id}")
    public ApiResponse<RuleView> deleteRule(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long id) {
        PermissionGuard.require(permissions, WRITE_PERMISSION);
        return ApiResponse.success(gatewayConfigService.deleteRule(id));
    }
}
