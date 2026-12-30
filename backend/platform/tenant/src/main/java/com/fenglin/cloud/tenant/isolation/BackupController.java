package com.fenglin.cloud.tenant.isolation;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.BackupRequest;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.BackupView;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.RestoreRequest;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.BackupRow;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.RouteRow;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.TenantRow;

/**
 * 租户备份与恢复（设计 04 §6；契约外的运维接口，权限与隔离变更一致）。
 */
@Tag(name = "租户 · Backup")
@RestController
@RequestMapping({"/api/v1/admin", "/api/admin"})
public class BackupController {

    private final BackupService backupService;
    private final IsolationRepository repository;

    public BackupController(BackupService backupService, IsolationRepository repository) {
        this.backupService = backupService;
        this.repository = repository;
    }

    @PostMapping("/tenants/{tenantId}/backups")
    @RequirePermission({"admin.tenant.write"})
    public ResponseEntity<ApiResponse<BackupView>> create(@PathVariable String tenantId,
                                                          @Valid @RequestBody(required = false)
                                                          BackupRequest request) {
        TenantRow tenant = repository.findTenant(tenantId)
                .orElseThrow(() -> IsolationErrors.routeNotFound("租户不存在：" + tenantId));
        RouteRow route = repository.findActiveRoutes(tenantId).stream().findFirst()
                .orElseThrow(() -> IsolationErrors.routeNotFound("租户无有效路由：" + tenantId));
        BackupRow backup = backupService.createBackup(tenant, route, "MANUAL");
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.ok(view(backup)));
    }

    /**
     * 查询列表相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    @GetMapping("/tenants/{tenantId}/backups")
    @RequirePermission({"admin.tenant.read"})
    public ApiResponse<List<BackupView>> list(@PathVariable String tenantId) {
        return ApiResponse.ok(backupService.list(tenantId).stream().map(this::view).toList());
    }

    @PostMapping("/isolation/backups/{backupId}/restore")
    @RequirePermission({"admin.tenant.write"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> restore(
            @PathVariable String backupId,
            @Valid @RequestBody(required = false) RestoreRequest request) {
        BackupRow backup = repository.findBackup(backupId)
                .orElseThrow(() -> IsolationErrors.backupNotFound("备份不存在：" + backupId));
        TenantRow tenant = repository.findTenant(backup.tenantId())
                .orElseThrow(() -> IsolationErrors.routeNotFound("租户不存在：" + backup.tenantId()));
        boolean activate = request != null && Boolean.TRUE.equals(request.activate());
        BackupService.RestoreResult result = backupService.restore(tenant, backupId, activate);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.ok(Map.of(
                "backupId", backupId,
                "targetSchema", result.targetSchema(),
                "passed", result.verification().passed(),
                "routeVersion", result.routeVersion() == null ? 0 : result.routeVersion())));
    }

    private BackupView view(BackupRow row) {
        return new BackupView(row.backupId(), row.tenantId(),
                IsolationCapacityService.levelName(row.level()), row.kind(), row.sourceSchema(),
                row.backupSchema(), row.status(), row.tableCount(), row.rowCount(), row.checksum(),
                row.sizeBytes(), row.verifiedAt() == null ? null : row.verifiedAt().toString(),
                row.createdAt().toString(),
                row.finishedAt() == null ? null : row.finishedAt().toString());
    }
}
