package com.fenglin.cloud.tenant;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端租户开通与权益接口（8090 管理网关）。
 */
@RestController
@RequestMapping("/api/admin/tenants")
public class TenantProvisioningController {

    private final TenantProvisioningService provisioning;
    private final TenantEntitlementService entitlements;

    public TenantProvisioningController(TenantProvisioningService provisioning,
                                        TenantEntitlementService entitlements) {
        this.provisioning = provisioning;
        this.entitlements = entitlements;
    }

    @PostMapping
    @RequirePermission({"admin.tenant.write"})
    public ResponseEntity<ApiResponse<TenantDtos.ProvisioningResponse>> create(
            @RequestBody TenantDtos.CreateTenantRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok(provisioning.create(request, idempotencyKey)));
    }

    @GetMapping("/{tenantId}/provisioning")
    @RequirePermission({"admin.tenant.read"})
    public ApiResponse<TenantDtos.ProvisioningView> provisioning(@PathVariable String tenantId) {
        return ApiResponse.ok(provisioning.view(tenantId));
    }

    @PostMapping("/{tenantId}/provisioning/retry")
    @RequirePermission({"admin.tenant.write"})
    public ResponseEntity<ApiResponse<TenantDtos.ProvisioningView>> retry(
            @PathVariable String tenantId) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok(provisioning.retry(tenantId)));
    }

    @GetMapping("/{tenantId}/entitlements")
    @RequirePermission({"admin.tenant.read"})
    public ApiResponse<TenantDtos.EntitlementView> entitlements(@PathVariable String tenantId) {
        return ApiResponse.ok(entitlements.view(tenantId));
    }

    @PutMapping("/{tenantId}/feature-flags/{flagKey}")
    @RequirePermission({"admin.tenant.write"})
    public ApiResponse<TenantDtos.EntitlementView> featureFlag(
            @PathVariable String tenantId, @PathVariable String flagKey,
            @RequestBody TenantDtos.FeatureFlagRequest request) {
        boolean enabled = request != null && Boolean.TRUE.equals(request.enabled());
        return ApiResponse.ok(entitlements.setFeatureFlag(tenantId, flagKey, enabled,
                request == null ? null : request.reason()));
    }
}
