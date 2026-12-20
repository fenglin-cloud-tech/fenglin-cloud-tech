package com.fenglin.cloud.tenant;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.common.tenant.TenantContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 权益快照读侧：用户端/管理端展示 + 网关/IAM/工作台内部读取。
 */
@RestController
public class TenantEntitlementController {

    private final TenantEntitlementService entitlements;

    public TenantEntitlementController(TenantEntitlementService entitlements) {
        this.entitlements = entitlements;
    }

    @GetMapping("/api/tenants/current/entitlements")
    @RequirePermission({"workbench.access"})
    public ApiResponse<TenantDtos.EntitlementView> current() {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.unauthorized("缺少租户上下文");
        }
        return ApiResponse.ok(entitlements.view(tenantId));
    }

    @GetMapping("/api/internal/tenant/entitlements")
    public ApiResponse<TenantDtos.EntitlementView> snapshot(@RequestParam String tenantId) {
        return ApiResponse.ok(entitlements.view(tenantId));
    }

    @GetMapping("/api/internal/tenant/entitlement-version")
    public ApiResponse<Map<String, Object>> version(@RequestParam String tenantId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", tenantId);
        data.put("version", entitlements.version(tenantId));
        return ApiResponse.ok(data);
    }

    @PostMapping("/api/internal/tenant/entitlements/recompute")
    public ApiResponse<TenantDtos.EntitlementView> recompute(@RequestParam String tenantId) {
        return ApiResponse.ok(entitlements.recompute(tenantId));
    }
}
