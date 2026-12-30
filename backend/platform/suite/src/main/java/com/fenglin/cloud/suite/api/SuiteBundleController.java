package com.fenglin.cloud.suite.api;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.suite.bundle.BundleExportService;
import com.fenglin.cloud.suite.bundle.BundleImportService;
import com.fenglin.cloud.suite.bundle.BundleLifecycleService;
import com.fenglin.cloud.suite.bundle.DryRunService;
import com.fenglin.cloud.suite.bundle.FlSuiteArchive;
import com.fenglin.cloud.suite.bundle.SuiteArtifactRepository;
import com.fenglin.cloud.suite.bundle.SuiteUploadService;
import com.fenglin.cloud.suite.config.SuiteFactoryProperties;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.BundlePage;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.BundleVersionView;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.DeprecateRequest;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.DryRunRequest;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.DryRunView;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ExportRequest;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ExportView;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ImportRequest;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ImportTaskView;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.PublishRequest;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.UploadRequest;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.UploadView;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ValidationReport;

/**
 * 套件制品 API（contracts/suite-factory.openapi.yaml · Bundle）。
 */
@Tag(name = "行业套件 · SuiteBundle")
@RestController
@RequestMapping({"/api/v1/admin/suite-bundles", "/api/admin/suite-bundles"})
public class SuiteBundleController {

    private final BundleLifecycleService lifecycle;
    private final BundleImportService importService;
    private final BundleExportService exportService;
    private final SuiteUploadService uploadService;
    private final DryRunService dryRunService;
    private final SuitePathGuard guard;
    private final AuditClient auditClient;
    private final SuiteFactoryProperties properties;

    public SuiteBundleController(BundleLifecycleService lifecycle,
                                 BundleImportService importService,
                                 BundleExportService exportService,
                                 SuiteUploadService uploadService,
                                 DryRunService dryRunService,
                                 SuitePathGuard guard,
                                 AuditClient auditClient,
                                 SuiteFactoryProperties properties) {
        this.lifecycle = lifecycle;
        this.importService = importService;
        this.exportService = exportService;
        this.uploadService = uploadService;
        this.dryRunService = dryRunService;
        this.guard = guard;
        this.auditClient = auditClient;
        this.properties = properties;
    }

    @GetMapping
    @RequirePermission({"admin.suite.read"})
    public ApiResponse<BundlePage> list(@RequestParam(required = false) String q,
                                       @RequestParam(required = false) String channel,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(required = false) String page,
                                       @RequestParam(required = false) String size) {
        int currentPage = Math.max(1, parseInt(page, 1));
        int pageSize = Math.min(100, Math.max(1, parseInt(size, 20)));
        return ApiResponse.ok(lifecycle.listBundles(q, channel, status, currentPage, pageSize));
    }

    @PostMapping("/uploads")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission({"admin.suite.write"})
    public ApiResponse<UploadView> createUpload(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody UploadRequest request) {
        guard.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(uploadService.create(request));
    }

    /** 本地/对象存储适配器的直传入口（生产替换为预签名 URL，语义一致）。 */
    @PutMapping(path = "/uploads/{uploadId}/content",
            consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    @RequirePermission({"admin.suite.write"})
    public ApiResponse<UploadView> uploadContent(@PathVariable String uploadId,
                                                 @Valid @RequestBody byte[] content) {
        uploadService.store(uploadId, content);
        return ApiResponse.ok(new UploadView(uploadId, null, null));
    }

    @PostMapping("/imports")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @RequirePermission({"admin.suite.write"})
    public ApiResponse<ImportTaskView> importBundle(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody ImportRequest request) {
        guard.idempotencyKey(idempotencyKey);
        ImportTaskView task = importService.start(request, idempotencyKey);
        auditClient.record(AuditEvent.of("SUITE_IMPORT", "suite_bundle",
                task.importId(), "SUCCESS", "导入任务已受理：status=" + task.status()));
        return ApiResponse.ok(task);
    }

    /**
     * 导入任务，入参依次为导入。
     *
     * @param importId 导入
     *
     * @return 任务
     */
    @GetMapping("/imports/{importId}")
    @RequirePermission({"admin.suite.read"})
    public ApiResponse<ImportTaskView> importTask(@PathVariable String importId) {
        return ApiResponse.ok(importService.get(importId));
    }

    @PostMapping("/{suiteCode}/versions/{version}/validate")
    @RequirePermission({"admin.suite.write"})
    public ApiResponse<ValidationReport> validate(@PathVariable String suiteCode,
                                                  @PathVariable String version) {
        guard.suiteCode(suiteCode);
        guard.version(version);
        return ApiResponse.ok(lifecycle.revalidate(suiteCode, version));
    }

    @PostMapping("/{suiteCode}/versions/{version}/dry-run")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @RequirePermission({"admin.suite.write"})
    public ApiResponse<DryRunView> dryRun(@PathVariable String suiteCode,
                                          @PathVariable String version,
                                          @RequestHeader("Idempotency-Key") String idempotencyKey,
                                          @Valid @RequestBody(required = false) DryRunRequest request) {
        guard.idempotencyKey(idempotencyKey);
        guard.suiteCode(suiteCode);
        guard.version(version);
        SuiteArtifactRepository.VersionRow row = lifecycle.requireVersion(suiteCode, version);
        FlSuiteArchive.Archive archive = lifecycle.readArchive(row);
        List<String> expected = request == null ? null : request.expectedUnitCodes();
        DryRunView view = dryRunService.run(archive, suiteCode, version, null, expected);
        dryRunService.requireSuccess(view);
        return ApiResponse.ok(view);
    }

    @PostMapping("/{suiteCode}/versions/{version}/publish")
    @RequirePermission({"admin.suite.publish"})
    public ApiResponse<BundleVersionView> publish(@PathVariable String suiteCode,
                                                  @PathVariable String version,
                                                  @RequestHeader("Idempotency-Key") String idempotencyKey,
                                                  @Valid @RequestBody PublishRequest request) {
        guard.idempotencyKey(idempotencyKey);
        guard.suiteCode(suiteCode);
        guard.version(version);
        BundleVersionView view = lifecycle.publish(suiteCode, version, request);
        auditClient.record(AuditEvent.of("SUITE_PUBLISH", "suite_bundle",
                suiteCode + "@" + version, "SUCCESS",
                "发布套件版本：reviewId=" + request.reviewId()));
        return ApiResponse.ok(view);
    }

    @PostMapping("/{suiteCode}/versions/{version}/deprecate")
    @RequirePermission({"admin.suite.publish"})
    public ApiResponse<BundleVersionView> deprecate(@PathVariable String suiteCode,
                                                    @PathVariable String version,
                                                    @RequestHeader("Idempotency-Key") String idempotencyKey,
                                                    @Valid @RequestBody DeprecateRequest request) {
        guard.idempotencyKey(idempotencyKey);
        guard.suiteCode(suiteCode);
        guard.version(version);
        BundleVersionView view = lifecycle.deprecate(suiteCode, version, request);
        auditClient.record(AuditEvent.of(Boolean.TRUE.equals(request.revoke())
                        ? "SUITE_REVOKE" : "SUITE_DEPRECATE", "suite_bundle",
                suiteCode + "@" + version, "SUCCESS", "原因：" + request.reason()));
        return ApiResponse.ok(view);
    }

    @PostMapping("/{suiteCode}/versions/{version}/export")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @RequirePermission({"admin.suite.write"})
    public ApiResponse<ExportView> export(@PathVariable String suiteCode,
                                          @PathVariable String version,
                                          @RequestHeader("Idempotency-Key") String idempotencyKey,
                                          @Valid @RequestBody(required = false) ExportRequest request) {
        guard.idempotencyKey(idempotencyKey);
        guard.suiteCode(suiteCode);
        guard.version(version);
        return ApiResponse.ok(exportService.export(suiteCode, version, request, idempotencyKey));
    }

    /**
     * 下载相关数据，入参依次为exportId 入参。
     *
     * @param exportId exportId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/exports/{exportId}/download")
    @RequirePermission({"admin.suite.read"})
    public ResponseEntity<byte[]> download(@PathVariable String exportId) {
        byte[] bytes = exportService.download(exportId);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + exportId + ".flsuite\"")
                .header("X-FL-Export-Expires-At",
                        Instant.now().plusSeconds(properties.getExportTtlSeconds()).toString())
                .body(bytes);
    }

    private static int parseInt(String value, int fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("分页参数必须是整数：" + value);
        }
    }
}
