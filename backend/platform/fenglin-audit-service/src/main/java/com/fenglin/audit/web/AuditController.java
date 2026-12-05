package com.fenglin.audit.web;

import com.fenglin.audit.service.AuditAlertRuleService;
import com.fenglin.audit.service.AuditArchiveQueryService;
import com.fenglin.audit.service.AuditArchiveService;
import com.fenglin.audit.service.AuditExportService;
import com.fenglin.audit.service.AuditLegalHoldService;
import com.fenglin.audit.service.AuditRetentionPolicyService;
import com.fenglin.audit.service.AuditRetirementService;
import com.fenglin.audit.service.AuditService;
import com.fenglin.audit.web.dto.AlertRuleUpdateRequest;
import com.fenglin.audit.web.dto.AlertRuleView;
import com.fenglin.audit.web.dto.ArchiveView;
import com.fenglin.audit.web.dto.ArchivedMonthView;
import com.fenglin.audit.web.dto.AuditExportTaskView;
import com.fenglin.audit.web.dto.AuditLogPageResult;
import com.fenglin.audit.web.dto.AuditLogView;
import com.fenglin.audit.web.dto.ChainVerifyResult;
import com.fenglin.audit.web.dto.ExportAuditRequest;
import com.fenglin.audit.web.dto.LegalHoldRequest;
import com.fenglin.audit.web.dto.LegalHoldView;
import com.fenglin.audit.web.dto.RecordAuditRequest;
import com.fenglin.audit.web.dto.RestoreDrillResult;
import com.fenglin.audit.web.dto.RetentionPolicyRequest;
import com.fenglin.audit.web.dto.RetentionPolicyView;
import com.fenglin.audit.web.dto.RetirementView;
import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.core.PageResult;
import com.fenglin.common.security.PermissionGuard;
import com.fenglin.common.tenant.TenantContext;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 审计：内部写入 /internal/v1/audit/logs，管理端查询 /api/hub/v1/admin/audits（HUB-API-601/602 口径）。
 */
@RestController
public class AuditController {

    private static final String READ_PERMISSION = "hub:audit:read";
    private static final String EXPORT_PERMISSION = "platform:audit:export";
    private static final String ALERT_PERMISSION = "platform:audit:alert:manage";
    private static final String RETENTION_READ = "platform:audit:retention:read";
    private static final String RETENTION_MANAGE = "platform:audit:retention:manage";
    private static final String LEGAL_HOLD_MANAGE = "platform:audit:legal-hold:manage";
    private static final String ARCHIVE_READ = "platform:audit:archive:read";
    private static final String ARCHIVE_RUN = "platform:audit:archive:run";
    private static final String ARCHIVE_RESTORE = "platform:audit:archive:restore";

    private final AuditService auditService;
    private final AuditExportService auditExportService;
    private final AuditAlertRuleService auditAlertRuleService;
    private final AuditRetentionPolicyService retentionPolicyService;
    private final AuditLegalHoldService legalHoldService;
    private final AuditArchiveService archiveService;
    private final AuditArchiveQueryService archiveQueryService;
    private final AuditRetirementService retirementService;

    public AuditController(AuditService auditService, AuditExportService auditExportService,
                           AuditAlertRuleService auditAlertRuleService,
                           AuditRetentionPolicyService retentionPolicyService,
                           AuditLegalHoldService legalHoldService,
                           AuditArchiveService archiveService,
                           AuditArchiveQueryService archiveQueryService,
                           AuditRetirementService retirementService) {
        this.auditService = auditService;
        this.auditExportService = auditExportService;
        this.auditAlertRuleService = auditAlertRuleService;
        this.retentionPolicyService = retentionPolicyService;
        this.legalHoldService = legalHoldService;
        this.archiveService = archiveService;
        this.archiveQueryService = archiveQueryService;
        this.retirementService = retirementService;
    }

    @PostMapping("/internal/v1/audit/logs")
    public ApiResponse<Map<String, Object>> record(
            @RequestHeader(value = "X-Audit-Scope", required = false) String auditScope,
            @Valid @RequestBody RecordAuditRequest request) {
        boolean platformScope = "PLATFORM".equalsIgnoreCase(auditScope);
        return ApiResponse.success(auditService.record(request, platformScope));
    }

    @GetMapping("/api/hub/v1/admin/audits")
    public ApiResponse<AuditLogPageResult> list(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) Long operatorId,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String targetId,
            @RequestParam(required = false) String requestId,
            @RequestParam(required = false) String result,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        PermissionGuard.require(permissions, READ_PERMISSION);
        long tenantId = TenantContext.requireTenantId();
        List<AuditLogView> records = auditService.list(eventType, operatorId, targetType, targetId,
                requestId, result, from, to, page, size);
        long total = auditService.count(eventType, operatorId, targetType, targetId, requestId, result, from, to);
        List<ArchivedMonthView> archived = archiveQueryService.findArchivedMonths(from, to, tenantId, false);
        return ApiResponse.success(new AuditLogPageResult(records, total,
                Math.max(page, 1), Math.min(Math.max(size, 1), 200), archived));
    }

    @GetMapping("/api/hub/v1/admin/audits/{id}")
    public ApiResponse<AuditLogView> get(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long id) {
        PermissionGuard.require(permissions, READ_PERMISSION);
        return ApiResponse.success(auditService.get(id));
    }

    /**
     * 平台级审计（tenant_id = -1）只读查询：仅平台运维白名单成员可访问。
     * 查询期间把租户上下文切到保留租户 -1，RLS 只放行 tenant_id = -1 的行。
     */
    @GetMapping("/api/hub/v1/admin/audits:platform")
    public ApiResponse<AuditLogPageResult> listPlatform(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) Long operatorId,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String targetId,
            @RequestParam(required = false) String requestId,
            @RequestParam(required = false) String result,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        PermissionGuard.require(permissions, EXPORT_PERMISSION);
        auditService.requirePlatformOperator(userId);
        TenantContext.Snapshot previous = TenantContext.get();
        TenantContext.setPlatform(previous == null ? null : previous.requestId());
        try {
            List<AuditLogView> records = auditService.list(eventType, operatorId, targetType, targetId,
                    requestId, result, from, to, page, size);
            long total = auditService.count(eventType, operatorId, targetType, targetId,
                    requestId, result, from, to);
            List<ArchivedMonthView> archived = archiveQueryService.findArchivedMonths(from, to, null, true);
            return ApiResponse.success(new AuditLogPageResult(records, total,
                    Math.max(page, 1), Math.min(Math.max(size, 1), 200), archived));
        } finally {
            TenantContext.restore(previous);
        }
    }

    /**
     * 平台级审计链校验：同样仅平台运维白名单成员可访问。
     */
    @GetMapping("/api/hub/v1/admin/audits:platform/chain/verify")
    public ApiResponse<ChainVerifyResult> verifyPlatformChain(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        PermissionGuard.require(permissions, EXPORT_PERMISSION);
        auditService.requirePlatformOperator(userId);
        TenantContext.Snapshot previous = TenantContext.get();
        TenantContext.setPlatform(previous == null ? null : previous.requestId());
        try {
            return ApiResponse.success(auditService.verifyChain(
                    TenantContext.PLATFORM_TENANT_ID, from, to, true));
        } finally {
            TenantContext.restore(previous);
        }
    }

    /**
     * 哈希链校验：租户缺省取上下文租户，跨租户查询由 RLS 拦截（结果为 checked=0）。
     */
    @GetMapping("/api/hub/v1/admin/audits/chain/verify")
    public ApiResponse<ChainVerifyResult> verifyChain(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(required = false) Long tenantId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        PermissionGuard.require(permissions, READ_PERMISSION);
        Long contextTenantId = TenantContext.getTenantId();
        if (tenantId != null && tenantId <= 0) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "tenantId 必须为正整数");
        }
        long resolvedTenantId;
        if (tenantId != null) {
            resolvedTenantId = tenantId;
        } else if (contextTenantId != null) {
            resolvedTenantId = contextTenantId;
        } else {
            throw new BizException(CommonErrorCode.TENANT_REQUIRED, "缺少有效租户上下文");
        }
        return ApiResponse.success(auditService.verifyChain(resolvedTenantId, from, to));
    }

    /**
     * HUB-API-802 审计日志导出：异步任务，返回 taskId/status。
     */
    @PostMapping("/api/hub/v1/admin/audit/logs:export")
    public ApiResponse<AuditExportTaskView> export(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestBody(required = false) ExportAuditRequest request) {
        PermissionGuard.require(permissions, EXPORT_PERMISSION);
        ExportAuditRequest normalized = request == null
                ? new ExportAuditRequest(null, null, null, null) : request;
        Long operatorId = userId != null ? userId
                : (TenantContext.get() == null ? null : TenantContext.get().userId());
        return ApiResponse.success(auditExportService.create(normalized, operatorId));
    }

    /**
     * 导出任务查询（契约缺口：802 仅定义创建，补充查询用于获取任务状态）。
     */
    @GetMapping("/api/hub/v1/admin/audit/export-tasks/{taskId}")
    public ApiResponse<AuditExportTaskView> exportTask(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long taskId) {
        PermissionGuard.require(permissions, EXPORT_PERMISSION);
        return ApiResponse.success(auditExportService.get(taskId));
    }

    /**
     * 导出文件下载（契约缺口：802 未定义下载入口，补充 export-tasks 下载端点）。
     */
    @GetMapping("/api/hub/v1/admin/audit/export-tasks/{taskId}/download")
    public ResponseEntity<byte[]> downloadExport(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long taskId) {
        PermissionGuard.require(permissions, EXPORT_PERMISSION);
        AuditExportService.ExportFile file = auditExportService.download(taskId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                .body(file.content());
    }

    /**
     * HUB-API-805 我的操作记录：仅返回当前登录用户 operator_id 匹配的记录（租户由 RLS 约束）。
     */
    @GetMapping("/api/hub/v1/audit/my-records")
    public ApiResponse<PageResult<AuditLogView>> myRecords(
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Long resolvedUserId = userId != null ? userId
                : (TenantContext.get() == null ? null : TenantContext.get().userId());
        if (resolvedUserId == null) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED, "缺少当前用户身份");
        }
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 200);
        List<AuditLogView> records = auditService.list(null, resolvedUserId, null, null, null, null,
                from, to, normalizedPage, normalizedSize);
        return ApiResponse.success(PageResult.of(records,
                auditService.count(null, resolvedUserId, null, null, null, null, from, to),
                normalizedPage, normalizedSize));
    }

    /**
     * HUB-API-804 审计告警配置：items 全量替换，强制幂等。
     */
    @PutMapping("/api/hub/v1/admin/audit/alert-rules")
    public ApiResponse<List<AlertRuleView>> updateAlertRules(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @Valid @RequestBody AlertRuleUpdateRequest request) {
        PermissionGuard.require(permissions, ALERT_PERMISSION);
        Long operatorId = userId != null ? userId
                : (TenantContext.get() == null ? null : TenantContext.get().userId());
        return ApiResponse.success(auditAlertRuleService.replace(request, operatorId));
    }

    /**
     * 告警规则查询（契约缺口：804 仅定义 PUT，补充 GET 便于回显）。
     */
    @GetMapping("/api/hub/v1/admin/audit/alert-rules")
    public ApiResponse<List<AlertRuleView>> listAlertRules(
            @RequestHeader(value = "X-Permissions", required = false) String permissions) {
        PermissionGuard.require(permissions, ALERT_PERMISSION);
        return ApiResponse.success(auditAlertRuleService.list());
    }

    // ------------------------------------------------------------------ 保留策略

    @GetMapping("/api/hub/v1/admin/audit/retention-policies")
    public ApiResponse<List<RetentionPolicyView>> listRetentionPolicies(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long userId) {
        PermissionGuard.require(permissions, RETENTION_READ);
        auditService.requirePlatformOperator(userId);
        return ApiResponse.success(retentionPolicyService.list());
    }

    @PostMapping("/api/hub/v1/admin/audit/retention-policies")
    public ApiResponse<RetentionPolicyView> upsertRetentionPolicy(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestBody RetentionPolicyRequest request) {
        PermissionGuard.require(permissions, RETENTION_MANAGE);
        auditService.requirePlatformOperator(userId);
        return ApiResponse.success(retentionPolicyService.upsert(request, userId));
    }

    @PutMapping("/api/hub/v1/admin/audit/retention-policies/{id}")
    public ApiResponse<RetentionPolicyView> updateRetentionPolicy(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @PathVariable long id,
            @RequestBody RetentionPolicyRequest request) {
        PermissionGuard.require(permissions, RETENTION_MANAGE);
        auditService.requirePlatformOperator(userId);
        return ApiResponse.success(retentionPolicyService.update(id, request));
    }

    // ------------------------------------------------------------------ legal hold

    @GetMapping("/api/hub/v1/admin/audit/legal-holds")
    public ApiResponse<List<LegalHoldView>> listLegalHolds(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestParam(required = false) String status) {
        PermissionGuard.require(permissions, LEGAL_HOLD_MANAGE);
        auditService.requirePlatformOperator(userId);
        return ApiResponse.success(legalHoldService.list(status));
    }

    @PostMapping("/api/hub/v1/admin/audit/legal-holds")
    public ApiResponse<LegalHoldView> createLegalHold(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestBody LegalHoldRequest request) {
        PermissionGuard.require(permissions, LEGAL_HOLD_MANAGE);
        auditService.requirePlatformOperator(userId);
        return ApiResponse.success(legalHoldService.create(request, userId));
    }

    @PutMapping("/api/hub/v1/admin/audit/legal-holds/{id}:release")
    public ApiResponse<LegalHoldView> releaseLegalHold(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @PathVariable long id,
            @RequestParam(required = false) String reason) {
        PermissionGuard.require(permissions, LEGAL_HOLD_MANAGE);
        auditService.requirePlatformOperator(userId);
        return ApiResponse.success(legalHoldService.release(id, userId, reason));
    }

    // ------------------------------------------------------------------ 归档/退役

    @GetMapping("/api/hub/v1/admin/audit/archives")
    public ApiResponse<List<ArchiveView>> listArchives(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestParam(required = false) String partitionKey,
            @RequestParam(required = false) Long tenantId,
            @RequestParam(required = false) String status) {
        PermissionGuard.require(permissions, ARCHIVE_READ);
        auditService.requirePlatformOperator(userId);
        return ApiResponse.success(archiveService.list(partitionKey, tenantId, status));
    }

    @GetMapping("/api/hub/v1/admin/audit/partition-retirements")
    public ApiResponse<List<RetirementView>> listRetirements(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestParam(required = false) String status) {
        PermissionGuard.require(permissions, ARCHIVE_READ);
        auditService.requirePlatformOperator(userId);
        return ApiResponse.success(retirementService.list(status));
    }

    /**
     * 手动执行一轮退役；partitionKey 为空时处理全部到期月份。
     */
    @PostMapping("/api/hub/v1/admin/audit/archives:run")
    public ApiResponse<Map<String, Object>> runArchive(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestParam(required = false) String partitionKey) {
        PermissionGuard.require(permissions, ARCHIVE_RUN);
        auditService.requirePlatformOperator(userId);
        if (partitionKey != null && !partitionKey.isBlank()) {
            RetirementView view = retirementService.runMonth(partitionKey.trim(), userId);
            return ApiResponse.success(Map.of("partition_key", view.partitionKey(), "status", view.status()));
        }
        AuditRetirementService.RunSummary summary = retirementService.runOnce(java.time.Instant.now());
        return ApiResponse.success(Map.of("processed", summary.processed(), "purged", summary.purged()));
    }

    /**
     * 7 天后悔窗口内恢复已退役月份。
     */
    @PostMapping("/api/hub/v1/admin/audit/partitions/{partitionKey}:restore")
    public ApiResponse<RetirementView> restorePartition(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @PathVariable String partitionKey) {
        PermissionGuard.require(permissions, ARCHIVE_RESTORE);
        auditService.requirePlatformOperator(userId);
        return ApiResponse.success(retirementService.restore(partitionKey, userId));
    }

    @PostMapping("/api/hub/v1/admin/audit/archives/{id}:restore-drill")
    public ApiResponse<RestoreDrillResult> restoreDrill(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @PathVariable long id) {
        PermissionGuard.require(permissions, ARCHIVE_RESTORE);
        auditService.requirePlatformOperator(userId);
        return ApiResponse.success(archiveService.restoreDrill(id, userId));
    }
}
