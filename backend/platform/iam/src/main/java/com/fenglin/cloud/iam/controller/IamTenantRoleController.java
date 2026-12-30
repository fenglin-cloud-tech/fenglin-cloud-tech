package com.fenglin.cloud.iam.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.iam.service.IamTenantRoleService;
import com.fenglin.cloud.iam.service.IamTenantRoleService.ApplyRolesRequest;
import com.fenglin.cloud.iam.service.IamTenantRoleService.DisableRolesRequest;

/**
 * 套件角色下发内部接口（设计 04 §2.3.1、01 §2.2）。
 *
 * <p>GLOBAL 角色模板只做存在性与绑定校验；TENANT 角色写入 {@code iam_tenant_role} 三表，
 * 并在登录/切租户时与全局角色权限合并。租户角色禁止持有 {@code admin.*} 平台权限。</p>
 */
@Tag(name = "身份与权限 · IamTenantRole")
@RestController
@InternalEndpoint
@RequestMapping({"/api/v1/internal/iam/tenants/{tenantId}/roles", "/api/internal/iam/tenants/{tenantId}/roles"})
public class IamTenantRoleController {

    private final IamTenantRoleService tenantRoleService;

    public IamTenantRoleController(IamTenantRoleService tenantRoleService) {
        this.tenantRoleService = tenantRoleService;
    }

    /**
     * 下发套件角色，入参依次为租户标识、请求体。
     *
     * @param tenantId 路径上的租户标识，需与调用头 {@code X-FL-Tenant} 一致
     * @param request  套件角色下发请求体，含套件编码与角色清单
     *
     * @return 下发后的角色新建/更新统计与租户角色编码
     */
    @PostMapping
    public ApiResponse<Map<String, Object>> apply(@PathVariable String tenantId,
                                                  @Valid @RequestBody ApplyRolesRequest request) {
        requireTenant(tenantId);
        return ApiResponse.ok(tenantRoleService.apply(tenantId, request));
    }

    /**
     * 停用套件角色，入参依次为租户标识、请求体。
     *
     * @param tenantId 路径上的租户标识，需与调用头 {@code X-FL-Tenant} 一致
     * @param request  套件角色停用请求体，含待停用的套件编码
     *
     * @return 停用结果，含停用数量与是否仍有绑定
     */
    @PostMapping("/disable")
    public ApiResponse<Map<String, Object>> disable(@PathVariable String tenantId,
                                                    @Valid @RequestBody DisableRolesRequest request) {
        requireTenant(tenantId);
        return ApiResponse.ok(tenantRoleService.disable(tenantId, request));
    }

    private static void requireTenant(String tenantId) {
        String contextTenant = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.badRequest("tenantId 不能为空");
        }
        if (contextTenant != null && !contextTenant.isBlank()
                && !contextTenant.equals(tenantId)) {
            throw ApiException.forbidden("X-FL-Tenant 与路径 tenantId 不一致");
        }
    }
}
