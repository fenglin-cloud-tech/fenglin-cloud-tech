package com.fenglin.cloud.tenant.isolation;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.IsolationChangeRequest;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.IsolationProfileView;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.MigrationView;

/**
 * 租户隔离档案与等级变更（契约 Isolation 标签）。
 */
@Tag(name = "租户 · Isolation")
@RestController
public class IsolationController {

    private final IsolationProfileService profileService;
    private final IsolationMigrationService migrationService;

    public IsolationController(IsolationProfileService profileService,
                               IsolationMigrationService migrationService) {
        this.profileService = profileService;
        this.migrationService = migrationService;
    }

    /**
     * 获取相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    @GetMapping({"/api/v1/admin/tenants/{tenantId}/isolation", "/api/admin/tenants/{tenantId}/isolation"})
    @RequirePermission({"admin.tenant.read"})
    public ApiResponse<IsolationProfileView> get(@PathVariable String tenantId) {
        return ApiResponse.ok(profileService.profile(tenantId));
    }

    @PutMapping({"/api/v1/admin/tenants/{tenantId}/isolation", "/api/admin/tenants/{tenantId}/isolation"})
    @RequirePermission({"admin.tenant.write"})
    public ResponseEntity<ApiResponse<MigrationView>> change(
            @PathVariable String tenantId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody IsolationChangeRequest request) {
        MigrationView view = migrationService.requestChange(tenantId, request, idempotencyKey);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.ok(view));
    }
}
