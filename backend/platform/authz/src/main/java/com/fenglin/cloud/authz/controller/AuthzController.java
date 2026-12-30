package com.fenglin.cloud.authz.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.AuthenticatedEndpoint;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 权限决策服务（P0 依据令牌中的权限快照做判定；P1 接入策略中心与数据权限）。
 */
@Tag(name = "授权 · Authz")
@RestController
@AuthenticatedEndpoint
public class AuthzController {

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    @GetMapping({"/api/v1/authz/permissions", "/api/authz/permissions"})
    public ApiResponse<PermissionView> permissions() {
        return ApiResponse.ok(new PermissionView(
                TenantContext.tenantId(),
                TenantContext.userId(),
                List.copyOf(TenantContext.roles()),
                List.copyOf(TenantContext.permissions())));
    }

    /**
     * 校验相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping({"/api/v1/authz/check", "/api/authz/check"})
    public ApiResponse<CheckResult> check(@Valid @RequestBody CheckRequest request) {
        boolean allowed = TenantContext.isPlatformAdmin()
                || TenantContext.hasPermission(request.permission());
        return ApiResponse.ok(new CheckResult(request.permission(), allowed,
                TenantContext.tenantId(), allowed ? "GRANTED" : "DENIED"));
    }

    /**
     * 权限视图对象，仅承载对外展示字段。
     */
    public record PermissionView(String tenantId, String userId,
                                 List<String> roles, List<String> permissions) {
    }

    /**
     * 授权请求体，字段与契约 schema 一一对应。
     */
    public record CheckRequest(String permission) {
    }

    /**
     * 授权记录，作为授权域内部传递的数据载体。
     */
    public record CheckResult(String permission, boolean allowed, String tenantId, String reason) {
    }
}
