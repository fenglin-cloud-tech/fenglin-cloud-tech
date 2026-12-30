package com.fenglin.cloud.tenant.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.tenant.service.TenantAdminAccountService;
import com.fenglin.cloud.tenant.suite.SuiteDtos;

/**
 * 租户初始管理员账号：开通自动建号后返回激活链接；链接失效可重新签发（旧令牌立即作废）。
 */
@Tag(name = "租户 · TenantAdminAccount")
@RestController
@RequestMapping({"/api/v1/admin/tenants/{tenantId}/admin-account", "/api/admin/tenants/{tenantId}/admin-account"})
public class TenantAdminAccountController {

    private final TenantAdminAccountService service;

    public TenantAdminAccountController(TenantAdminAccountService service) {
        this.service = service;
    }

    /**
     * 处理视图，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 视图
     */
    @GetMapping
    @RequirePermission({"admin.tenant.read"})
    public ApiResponse<SuiteDtos.AdminAccountView> view(@PathVariable String tenantId) {
        return ApiResponse.ok(service.view(tenantId));
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    @PostMapping("/activation-link")
    @RequirePermission({"admin.tenant.write"})
    public ApiResponse<SuiteDtos.AdminAccountView> reissue(@PathVariable String tenantId) {
        return ApiResponse.ok(service.reissue(tenantId));
    }
}
