package com.fenglin.cloud.suite.dto;

import java.util.List;
import java.util.Map;

/**
 * 套件工厂 API 契约对象（对齐 contracts/suite-factory.openapi.yaml）。
 */
public final class SuiteFactoryDtos {

    private SuiteFactoryDtos() {
    }

    /**
     * 分页记录，作为套件域内部传递的数据载体。
     */
    public record PageInfo(int page, int size, long total) {
    }

    // ---------------------------------------------------------------- 制品

    /**
     * 套件请求体，字段与契约 schema 一一对应。
     */
    public record UploadRequest(String fileName, Long sizeBytes, String sha256) {
    }

    /**
     * 套件视图对象，仅承载对外展示字段。
     */
    public record UploadView(String uploadId, String uploadUrl, String expiresAt) {
    }

    /**
     * 导入请求体，字段与契约 schema 一一对应。
     */
    public record ImportRequest(String uploadId, String channel, Boolean submitForReview,
                                String dryRunTenantId) {
    }

    /**
     * 套件视图对象，仅承载对外展示字段。
     */
    public record StageView(String stage, String status, String message, Long durationMs) {
    }

    /**
     * 错误记录，作为套件域内部传递的数据载体。
     */
    public record ValidationError(String code, String path, String message, String severity) {
    }

    /**
     * 套件记录，作为套件域内部传递的数据载体。
     */
    public record UnitDiff(List<String> added, List<String> removed, List<String> changed) {
    }

    /**
     * 套件记录，作为套件域内部传递的数据载体。
     */
    public record ValidationReport(boolean passed, List<ValidationError> errors,
                                   List<Object> warnings, UnitDiff unitDiff) {
        /**
         * 处理相关数据，入参依次为diff 入参。
         *
         * @param diff diff 入参
         *
         * @return 相关数据
         */
        public static ValidationReport ok(UnitDiff diff) {
            return new ValidationReport(true, List.of(), List.of(), diff);
        }

        /**
         * 处理相关数据，入参依次为错误定义。
         *
         * @param errors 错误定义
         *
         * @return 相关数据
         */
        public static ValidationReport failed(List<ValidationError> errors) {
            return new ValidationReport(false, List.copyOf(errors), List.of(), null);
        }
    }

    /**
     * 导入任务视图对象，仅承载对外展示字段。
     */
    public record ImportTaskView(String importId, String suiteCode, String version, String status,
                                 List<StageView> stages, ValidationReport report,
                                 String startedAt, String finishedAt) {
    }

    /**
     * 套件包项目记录，作为套件域内部传递的数据载体。
     */
    public record BundleListItem(String suiteCode, String suiteName, String industryCode,
                                 String latestVersion, String channel, String status,
                                 int installedTenantCount) {
    }

    /**
     * 套件包分页记录，作为套件域内部传递的数据载体。
     */
    public record BundlePage(List<BundleListItem> items, PageInfo page) {
    }

    /**
     * 套件包视图对象，仅承载对外展示字段。
     */
    public record BundleVersionView(String suiteCode, String version, String channel,
                                    String status, String checksum, String signatureKeyId,
                                    String minPlatformVersion, int unitCount, int menuCount,
                                    String publishedAt, String createdAt) {
    }

    /**
     * 套件请求体，字段与契约 schema 一一对应。
     */
    public record DryRunRequest(Boolean sampleData, List<String> expectedUnitCodes) {
    }

    /**
     * 套件记录，作为套件域内部传递的数据载体。
     */
    public record DryRunStep(String stepCode, String status, Long durationMs, String message) {
    }

    /**
     * 套件视图对象，仅承载对外展示字段。
     */
    public record DryRunView(String dryRunId, String status, String sandboxTenantId,
                             List<DryRunStep> steps, List<Map<String, Object>> menuPreview) {
    }

    /**
     * 套件请求体，字段与契约 schema 一一对应。
     */
    public record PublishRequest(String reviewId, String releaseNotes, String effectiveFrom) {
    }

    /**
     * 套件请求体，字段与契约 schema 一一对应。
     */
    public record DeprecateRequest(String reason, String replacement, Boolean revoke) {
    }

    /**
     * 套件请求体，字段与契约 schema 一一对应。
     */
    public record ExportRequest(String tenantId, Boolean includeMasterData, Boolean includeSamples,
                                Boolean sign) {
    }

    /**
     * 套件视图对象，仅承载对外展示字段。
     */
    public record ExportView(String exportId, String status, String downloadUrl, String sha256,
                             String expiresAt) {
    }

    // ---------------------------------------------------------------- 市场与评审

    /**
     * 套件视图对象，仅承载对外展示字段。
     */
    public record MarketEntryView(String entryId, String suiteCode, String version, String title,
                                  String industryCode, String pricing, boolean certified,
                                  int installCount, Double rating, String reviewStatus,
                                  String listedAt) {
    }

    /**
     * 分页记录，作为套件域内部传递的数据载体。
     */
    public record MarketEntryPage(List<MarketEntryView> items, PageInfo page) {
    }

    /**
     * 审阅请求体，字段与契约 schema 一一对应。
     */
    public record ReviewRequest(String stage, String decision, String comment,
                                Map<String, Boolean> checklist) {
    }

    /**
     * 审阅任务视图对象，仅承载对外展示字段。
     */
    public record ReviewTaskView(String reviewId, String entryId, String stage, String status,
                                 String reviewer, String comment, String updatedAt) {
    }

    // ---------------------------------------------------------------- 租户自定义

    /**
     * 租户定制记录，作为套件域内部传递的数据载体。
     */
    public record CustomizationDraft(String objectType, String suiteCode, String targetUnitCode,
                                     Map<String, Object> payload, String description) {
    }

    /**
     * 租户定制视图对象，仅承载对外展示字段。
     */
    public record CustomizationView(String customizationId, String tenantId, String objectType,
                                    String suiteCode, String status, int version,
                                    String effectiveAt, Map<String, Object> payload,
                                    ValidationView validation, String createdBy,
                                    String createdAt) {
    }

    /**
     * 套件视图对象，仅承载对外展示字段。
     */
    public record ValidationView(boolean passed, List<String> errors) {
    }

    /**
     * 租户定制记录，作为套件域内部传递的数据载体。
     */
    public record CustomizationList(List<CustomizationView> items) {
    }

    /**
     * 套件请求体，字段与契约 schema 一一对应。
     */
    public record RollbackRequest(Integer targetVersion, String reason) {
    }

    /**
     * 套件记录，作为套件域内部传递的数据载体。
     */
    public record AppliedOverride(String customizationId, String objectType, int version) {
    }

    /**
     * 套件记录，作为套件域内部传递的数据载体。
     */
    public record EffectiveConfig(String tenantId, String suiteCode, String version,
                                  String configHash, Map<String, Object> config,
                                  List<AppliedOverride> appliedOverrides) {
    }
}
