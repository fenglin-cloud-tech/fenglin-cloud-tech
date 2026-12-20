package com.fenglin.cloud.suite.dto;

import java.util.List;
import java.util.Map;

/**
 * 套件工厂 API 契约对象（对齐 contracts/suite-factory.openapi.yaml）。
 */
public final class SuiteFactoryDtos {

    private SuiteFactoryDtos() {
    }

    public record PageInfo(int page, int size, long total) {
    }

    // ---------------------------------------------------------------- 制品

    public record UploadRequest(String fileName, Long sizeBytes, String sha256) {
    }

    public record UploadView(String uploadId, String uploadUrl, String expiresAt) {
    }

    public record ImportRequest(String uploadId, String channel, Boolean submitForReview,
                                String dryRunTenantId) {
    }

    public record StageView(String stage, String status, String message, Long durationMs) {
    }

    public record ValidationError(String code, String path, String message, String severity) {
    }

    public record UnitDiff(List<String> added, List<String> removed, List<String> changed) {
    }

    public record ValidationReport(boolean passed, List<ValidationError> errors,
                                   List<Object> warnings, UnitDiff unitDiff) {
        public static ValidationReport ok(UnitDiff diff) {
            return new ValidationReport(true, List.of(), List.of(), diff);
        }

        public static ValidationReport failed(List<ValidationError> errors) {
            return new ValidationReport(false, List.copyOf(errors), List.of(), null);
        }
    }

    public record ImportTaskView(String importId, String suiteCode, String version, String status,
                                 List<StageView> stages, ValidationReport report,
                                 String startedAt, String finishedAt) {
    }

    public record BundleListItem(String suiteCode, String suiteName, String industryCode,
                                 String latestVersion, String channel, String status,
                                 int installedTenantCount) {
    }

    public record BundlePage(List<BundleListItem> items, PageInfo page) {
    }

    public record BundleVersionView(String suiteCode, String version, String channel,
                                    String status, String checksum, String signatureKeyId,
                                    String minPlatformVersion, int unitCount, int menuCount,
                                    String publishedAt, String createdAt) {
    }

    public record DryRunRequest(Boolean sampleData, List<String> expectedUnitCodes) {
    }

    public record DryRunStep(String stepCode, String status, Long durationMs, String message) {
    }

    public record DryRunView(String dryRunId, String status, String sandboxTenantId,
                             List<DryRunStep> steps, List<Map<String, Object>> menuPreview) {
    }

    public record PublishRequest(String reviewId, String releaseNotes, String effectiveFrom) {
    }

    public record DeprecateRequest(String reason, String replacement, Boolean revoke) {
    }

    public record ExportRequest(String tenantId, Boolean includeMasterData, Boolean includeSamples,
                                Boolean sign) {
    }

    public record ExportView(String exportId, String status, String downloadUrl, String sha256,
                             String expiresAt) {
    }

    // ---------------------------------------------------------------- 市场与评审

    public record MarketEntryView(String entryId, String suiteCode, String version, String title,
                                  String industryCode, String pricing, boolean certified,
                                  int installCount, Double rating, String reviewStatus,
                                  String listedAt) {
    }

    public record MarketEntryPage(List<MarketEntryView> items, PageInfo page) {
    }

    public record ReviewRequest(String stage, String decision, String comment,
                                Map<String, Boolean> checklist) {
    }

    public record ReviewTaskView(String reviewId, String entryId, String stage, String status,
                                 String reviewer, String comment, String updatedAt) {
    }

    // ---------------------------------------------------------------- 租户自定义

    public record CustomizationDraft(String objectType, String suiteCode, String targetUnitCode,
                                     Map<String, Object> payload, String description) {
    }

    public record CustomizationView(String customizationId, String tenantId, String objectType,
                                    String suiteCode, String status, int version,
                                    String effectiveAt, Map<String, Object> payload,
                                    ValidationView validation, String createdBy,
                                    String createdAt) {
    }

    public record ValidationView(boolean passed, List<String> errors) {
    }

    public record CustomizationList(List<CustomizationView> items) {
    }

    public record RollbackRequest(Integer targetVersion, String reason) {
    }

    public record AppliedOverride(String customizationId, String objectType, int version) {
    }

    public record EffectiveConfig(String tenantId, String suiteCode, String version,
                                  String configHash, Map<String, Object> config,
                                  List<AppliedOverride> appliedOverrides) {
    }
}
