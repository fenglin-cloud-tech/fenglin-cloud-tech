package com.fenglin.file.web;

import com.fenglin.common.audit.AuditEvent;
import com.fenglin.common.audit.AuditSink;
import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.core.PageResult;
import com.fenglin.common.core.RequestContext;
import com.fenglin.common.security.PermissionGuard;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.file.service.FilePolicyService;
import com.fenglin.file.service.FileRegistry;
import com.fenglin.file.web.dto.FilePolicyRequest;
import com.fenglin.file.web.dto.FilePolicyView;
import com.fenglin.file.web.dto.FileQuotaView;
import com.fenglin.file.web.dto.FileScanStatusRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
public class FileAdminController {

    private static final String POLICY_PERMISSION = "tenant:file:policy:manage";
    private static final String QUOTA_PERMISSION = "tenant:file:quota:manage";
    private static final Set<String> SCAN_STATUSES = Set.of("UNSCANNED", "CLEAN", "INFECTED", "SKIPPED");

    private final FilePolicyService policyService;
    private final FileRegistry registry;
    private final AuditSink auditSink;

    public FileAdminController(FilePolicyService policyService, FileRegistry registry, AuditSink auditSink) {
        this.policyService = policyService;
        this.registry = registry;
        this.auditSink = auditSink;
    }

    @GetMapping("/api/hub/v1/admin/file/policies")
    public ApiResponse<FilePolicyView> get(
            @RequestHeader(value = "X-Permissions", required = false) String permissions) {
        PermissionGuard.require(permissions, POLICY_PERMISSION);
        return ApiResponse.success(policyService.view(TenantContext.requireTenantId()));
    }

    @GetMapping("/api/hub/v1/admin/file/quota")
    public ApiResponse<FileQuotaView> quota(
            @RequestHeader(value = "X-Permissions", required = false) String permissions) {
        PermissionGuard.require(permissions, QUOTA_PERMISSION);
        long tenantId = TenantContext.requireTenantId();
        return ApiResponse.success(policyService.quota(tenantId, registry.usedBytes(tenantId)));
    }

    @PutMapping("/api/hub/v1/admin/file/policies")
    public ApiResponse<FilePolicyView> update(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestBody FilePolicyRequest request) {
        PermissionGuard.require(permissions, POLICY_PERMISSION);
        return ApiResponse.success(policyService.save(TenantContext.requireTenantId(), request));
    }

    /**
     * B5 文件治理列表：按名称/编号、扩展名、业务类型、状态、扫描状态、上传人、上传时间筛选。
     * 租户维度由 RLS 固定为当前租户。
     */
    @GetMapping("/api/hub/v1/admin/file/records")
    public ApiResponse<PageResult<Map<String, Object>>> records(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String ext,
            @RequestParam(value = "biz_type", required = false) String bizType,
            @RequestParam(required = false) String status,
            @RequestParam(value = "virus_scan_status", required = false) String scanStatus,
            @RequestParam(value = "uploader_id", required = false) Long uploaderId,
            @RequestParam(value = "created_from", required = false) String createdFrom,
            @RequestParam(value = "created_to", required = false) String createdTo) {
        PermissionGuard.require(permissions, POLICY_PERMISSION);
        long tenantId = TenantContext.requireTenantId();
        int pageNo = page == null || page < 1 ? 1 : page;
        int pageSize = size == null ? 20 : Math.max(1, Math.min(size, 200));
        String normalizedExt = lowerOrNull(ext);
        String normalizedStatus = upperOrNull(status);
        String normalizedScan = upperOrNull(scanStatus);
        if (normalizedScan != null && !SCAN_STATUSES.contains(normalizedScan)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "virus_scan_status 取值非法: " + scanStatus);
        }
        OffsetDateTime from = parseTime(createdFrom, false);
        OffsetDateTime to = parseTime(createdTo, true);
        List<Map<String, Object>> rows = registry.listRecords(tenantId, blankToNull(keyword), normalizedExt,
                blankToNull(bizType), normalizedStatus, normalizedScan, uploaderId, from, to,
                pageSize, (pageNo - 1) * pageSize);
        long total = registry.countRecords(tenantId, blankToNull(keyword), normalizedExt,
                blankToNull(bizType), normalizedStatus, normalizedScan, uploaderId, from, to);
        return ApiResponse.success(PageResult.of(rows, total, pageNo, pageSize));
    }

    /**
     * B5 人工标记扫描状态；CLEAN/INFECTED/SKIPPED 均视为已人工处理，UNSCANNED 为重置。
     */
    @PutMapping("/api/hub/v1/admin/file/records/{id}/scan-status")
    public ApiResponse<Map<String, Object>> markScanStatus(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long id,
            @RequestBody FileScanStatusRequest request) {
        PermissionGuard.require(permissions, POLICY_PERMISSION);
        long tenantId = TenantContext.requireTenantId();
        String scanStatus = request == null ? null : upperOrNull(request.status());
        if (scanStatus == null || !SCAN_STATUSES.contains(scanStatus)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "status 取值必须为 UNSCANNED/CLEAN/INFECTED/SKIPPED");
        }
        Map<String, Object> existing = registry.findFile(tenantId, id);
        if (existing == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "文件不存在: " + id);
        }
        TenantContext.Snapshot snapshot = TenantContext.get();
        Long operatorId = snapshot == null ? null : snapshot.userId();
        registry.markScanStatus(tenantId, id, scanStatus, operatorId);
        audit(tenantId, operatorId, snapshot == null ? null : snapshot.clientType(),
                (String) existing.get("file_no"), scanStatus);
        return ApiResponse.success(registry.findFile(tenantId, id));
    }

    private void audit(long tenantId, Long operatorId, String clientType, String fileNo, String scanStatus) {
        String risk = "INFECTED".equals(scanStatus) ? "HIGH" : "MEDIUM";
        auditSink.publish(new AuditEvent(
                UUID.randomUUID().toString(),
                "FILE_SCAN_STATUS_CHANGED",
                "file",
                "FILE_SCAN_STATUS_CHANGED",
                risk,
                tenantId,
                operatorId,
                clientType,
                RequestContext.requestId(),
                "FILE",
                fileNo,
                Instant.now()));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String lowerOrNull(String value) {
        String normalized = blankToNull(value);
        return normalized == null ? null : normalized.toLowerCase(java.util.Locale.ROOT);
    }

    private static String upperOrNull(String value) {
        String normalized = blankToNull(value);
        return normalized == null ? null : normalized.toUpperCase(java.util.Locale.ROOT);
    }

    private static OffsetDateTime parseTime(String value, boolean endOfDay) {
        String normalized = blankToNull(value);
        if (normalized == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(normalized);
        } catch (java.time.format.DateTimeParseException ignored) {
            // 允许只传日期，按 UTC 当天边界处理
            try {
                LocalDate date = LocalDate.parse(normalized);
                return endOfDay
                        ? date.atTime(23, 59, 59, 999_000_000).atOffset(ZoneOffset.UTC)
                        : date.atStartOfDay().atOffset(ZoneOffset.UTC);
            } catch (java.time.format.DateTimeParseException ex) {
                throw new BizException(CommonErrorCode.BAD_REQUEST,
                        "时间格式非法，需为 ISO-8601 或 yyyy-MM-dd: " + normalized);
            }
        }
    }
}
