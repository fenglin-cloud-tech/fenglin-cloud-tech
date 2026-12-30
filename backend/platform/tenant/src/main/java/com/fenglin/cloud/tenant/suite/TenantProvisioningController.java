package com.fenglin.cloud.tenant.suite;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.tenant.suite.SuiteDtos.CreateTenantRequest;
import com.fenglin.cloud.tenant.suite.SuiteDtos.ProvisioningAccepted;
import com.fenglin.cloud.tenant.suite.SuiteDtos.ProvisioningView;

/**
 * 租户开通 API（设计 04 §2.1.1）：创建租户时可选套件并完成初始化。
 */
@Tag(name = "租户 · TenantProvisioning")
@RestController
@RequestMapping({"/api/v1/admin/tenants", "/api/admin/tenants"})
public class TenantProvisioningController {

    private final TenantProvisioningService service;
    private final TenantProvisioningWorker worker;

    public TenantProvisioningController(TenantProvisioningService service,
                                        TenantProvisioningWorker worker) {
        this.service = service;
        this.worker = worker;
    }

    @PostMapping
    @RequirePermission({"admin.tenant.write"})
    public ResponseEntity<ApiResponse<ProvisioningAccepted>> create(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateTenantRequest request) {
        ProvisioningAccepted accepted = service.create(request, idempotencyKey, actor());
        worker.submit(accepted.provisioningId());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.ok(accepted));
    }

    /**
     * 处理开通，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 开通
     */
    @GetMapping("/{tenantId}/provisioning")
    @RequirePermission({"admin.tenant.read"})
    public ApiResponse<ProvisioningView> provisioning(@PathVariable String tenantId) {
        return ApiResponse.ok(service.view(tenantId));
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    @PostMapping("/{tenantId}/provisioning/retry")
    @RequirePermission({"admin.tenant.write"})
    public ResponseEntity<ApiResponse<ProvisioningView>> retry(@PathVariable String tenantId) {
        ProvisioningView view = service.retry(tenantId);
        worker.submit(view.provisioningId());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.ok(view));
    }

    private static String actor() {
        String userId = TenantContext.userId();
        return userId == null || userId.isBlank() ? "provisioner" : userId;
    }
}
