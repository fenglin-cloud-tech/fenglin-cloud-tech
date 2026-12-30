package com.fenglin.cloud.tenant.isolation;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.CreateMigrationRequest;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.CutoverRequest;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.MigrationDetailView;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.MigrationList;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.MigrationView;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.RollbackRequest;

/**
 * 隔离迁移编排（契约 Migration 标签）。
 */
@Tag(name = "租户 · Migration")
@RestController
public class MigrationController {

    private final IsolationMigrationService migrationService;

    public MigrationController(IsolationMigrationService migrationService) {
        this.migrationService = migrationService;
    }

    @PostMapping({"/api/v1/admin/isolation/migrations", "/api/admin/isolation/migrations"})
    @RequirePermission({"admin.tenant.write"})
    public ResponseEntity<ApiResponse<MigrationView>> create(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateMigrationRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok(migrationService.create(request, idempotencyKey)));
    }

    @GetMapping({"/api/v1/admin/isolation/migrations", "/api/admin/isolation/migrations"})
    @RequirePermission({"admin.tenant.read"})
    public ApiResponse<MigrationList> list(
            @RequestParam(value = "tenantId", required = false) String tenantId,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        return ApiResponse.ok(migrationService.list(tenantId, status, page, size));
    }

    /**
     * 处理明细，入参依次为migrationId 入参。
     *
     * @param migrationId migrationId 入参
     *
     * @return 明细
     */
    @GetMapping({"/api/v1/admin/isolation/migrations/{migrationId}", "/api/admin/isolation/migrations/{migrationId}"})
    @RequirePermission({"admin.tenant.read"})
    public ApiResponse<MigrationDetailView> detail(@PathVariable String migrationId) {
        return ApiResponse.ok(migrationService.detail(migrationId));
    }

    @PostMapping({
            "/api/v1/admin/isolation/migrations/{migrationId}/cutover",
            "/api/admin/isolation/migrations/{migrationId}/cutover"})
    @RequirePermission({"admin.tenant.write"})
    public ResponseEntity<ApiResponse<MigrationView>> cutover(
            @PathVariable String migrationId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CutoverRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok(migrationService.cutover(migrationId, request,
                        idempotencyKey)));
    }

    @PostMapping({
            "/api/v1/admin/isolation/migrations/{migrationId}/rollback",
            "/api/admin/isolation/migrations/{migrationId}/rollback"})
    @RequirePermission({"admin.tenant.write"})
    public ResponseEntity<ApiResponse<MigrationView>> rollback(
            @PathVariable String migrationId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody RollbackRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok(migrationService.rollback(migrationId, request,
                        idempotencyKey)));
    }
}
