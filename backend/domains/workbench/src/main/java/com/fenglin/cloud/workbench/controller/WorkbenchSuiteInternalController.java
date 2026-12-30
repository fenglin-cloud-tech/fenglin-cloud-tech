package com.fenglin.cloud.workbench.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.workbench.service.WorkbenchSuiteInternalService;
import com.fenglin.cloud.workbench.service.WorkbenchSuiteInternalService.DisableRequest;
import com.fenglin.cloud.workbench.service.WorkbenchSuiteInternalService.MaterializeRequest;

/**
 * 套件安装内部接口：按套件清单物化/停用工作台应用（设计 04 §2.3.1）。
 *
 * <p>只由租户中台通过服务令牌调用；{@code X-FL-Tenant} 与请求体 tenantId 必须一致。
 * 物化按 {@code (tenant_id, app_id)} upsert，重复调用返回 created/updated/skipped 统计。</p>
 */
@Tag(name = "统一工作台 · WorkbenchSuiteInternal")
@RestController
@InternalEndpoint
@RequestMapping({"/api/v1/internal/workbench/apps", "/api/internal/workbench/apps"})
public class WorkbenchSuiteInternalController {

    private final WorkbenchSuiteInternalService suiteInternalService;

    public WorkbenchSuiteInternalController(WorkbenchSuiteInternalService suiteInternalService) {
        this.suiteInternalService = suiteInternalService;
    }

    /**
     * 物化套件应用清单，入参依次为请求体。
     *
     * @param request 套件物化请求体，含租户、套件编码与待物化的应用列表
     *
     * @return 物化的 created/updated/skipped 统计与套件编码
     */
    @PostMapping("/materialize")
    public ApiResponse<Map<String, Object>> materialize(@Valid @RequestBody MaterializeRequest request) {
        String tenantId = requireTenant(request.tenantId());
        return ApiResponse.ok(suiteInternalService.materialize(tenantId, request));
    }

    /**
     * 停用套件应用入口，入参依次为请求体。
     *
     * @param request 套件停用请求体，含租户、套件编码与待停用的应用列表
     *
     * @return 实际被停用的订阅数量
     */
    @PostMapping("/disable")
    public ApiResponse<Map<String, Object>> disable(@Valid @RequestBody DisableRequest request) {
        String tenantId = requireTenant(request.tenantId());
        return ApiResponse.ok(suiteInternalService.disable(tenantId, request));
    }

    private static String requireTenant(String bodyTenantId) {
        String contextTenant = TenantContext.tenantId();
        if (bodyTenantId == null || bodyTenantId.isBlank()) {
            throw ApiException.badRequest("tenantId 不能为空");
        }
        if (contextTenant != null && !contextTenant.isBlank()
                && !contextTenant.equals(bodyTenantId)) {
            throw ApiException.forbidden("X-FL-Tenant 与请求体 tenantId 不一致");
        }
        return bodyTenantId;
    }
}
