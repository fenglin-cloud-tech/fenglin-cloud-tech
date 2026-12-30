package com.fenglin.cloud.tenant.isolation;

import java.util.List;

/**
 * 隔离、路由、迁移与备份 DTO（字段与 isolation-license 契约对齐）。
 */
public final class IsolationDtos {

    private IsolationDtos() {
    }

    /**
     * 隔离档案视图对象，仅承载对外展示字段。
     */
    public record IsolationProfileView(String tenantId, String tenantCode, String level,
                                       String status, String cellId, String dataRegion,
                                       String dbRouteId, String schemaName,
                                       String dedicatedInstance, String kmsKeyId,
                                       Quotas quotas, BackupInfo backup, String updatedAt) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record Quotas(Integer maxConnections, Integer maxStorageGb, Integer maxQps) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record BackupInfo(String policy, Integer retentionDays, String lastVerifiedAt) {
    }

    /**
     * 路由视图对象，仅承载对外展示字段。
     */
    public record DbRouteView(String routeId, String tenantId, String level, String clusterCode,
                              String databaseName, String schemaName, int shardKey,
                              String dsnSecretRef, int maxPoolSize, String status, int version,
                              String updatedAt) {
    }

    /**
     * 分页记录，作为租户平台域内部传递的数据载体。
     */
    public record PageInfo(int page, int size, long total) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record PagedRoutes(List<DbRouteView> items, PageInfo page) {
    }

    /**
     * 隔离请求体，字段与契约 schema 一一对应。
     */
    public record IsolationChangeRequest(String targetLevel, String reason, SwitchWindow window,
                                         String targetRegion, List<String> approverIds) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record SwitchWindow(String startAt, Integer maxDurationMinutes) {
    }

    /**
     * 租户平台请求体，字段与契约 schema 一一对应。
     */
    public record CreateMigrationRequest(String tenantId, String targetLevel, String strategy,
                                         String verifyMode, SwitchWindow switchWindow) {
    }

    /**
     * 租户平台请求体，字段与契约 schema 一一对应。
     */
    public record CutoverRequest(String confirmToken, Boolean dryRun) {
    }

    /**
     * 租户平台请求体，字段与契约 schema 一一对应。
     */
    public record RollbackRequest(String reason, String restoreFrom) {
    }

    /**
     * 租户平台视图对象，仅承载对外展示字段。
     */
    public record MigrationView(String migrationId, String tenantId, String fromLevel,
                                String targetLevel, String strategy, String status,
                                String currentStep, double progressPercent,
                                Integer estimatedRemainingMinutes, String createdAt,
                                String cutoverDeadline) {
    }

    /**
     * 明细视图对象，仅承载对外展示字段。
     */
    public record MigrationDetailView(String migrationId, String tenantId, String fromLevel,
                                      String targetLevel, String strategy, String status,
                                      String currentStep, double progressPercent,
                                      Integer estimatedRemainingMinutes, String createdAt,
                                      String cutoverDeadline, List<StepView> steps,
                                      VerificationView verification, String confirmToken,
                                      String rollbackDeadline, String lastError,
                                      String sourceRouteId, String targetRouteId,
                                      String backupId) {
    }

    /**
     * 租户平台视图对象，仅承载对外展示字段。
     */
    public record StepView(String stepCode, String status, String startedAt, String finishedAt,
                           String message) {
    }

    /**
     * 租户平台视图对象，仅承载对外展示字段。
     */
    public record VerificationView(int tablesChecked, long rowCountDiff, int checksumMismatch,
                                   double sampleRate, boolean passed) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record MigrationList(List<MigrationView> items, PageInfo page) {
    }

    /**
     * 租户平台请求体，字段与契约 schema 一一对应。
     */
    public record BackupRequest(String kind) {
    }

    /**
     * 租户平台请求体，字段与契约 schema 一一对应。
     */
    public record RestoreRequest(Boolean activate, String reason) {
    }

    /**
     * 租户平台视图对象，仅承载对外展示字段。
     */
    public record BackupView(String backupId, String tenantId, String level, String kind,
                             String sourceSchema, String backupSchema, String status,
                             int tableCount, long rowCount, String checksum, Long sizeBytes,
                             String verifiedAt, String createdAt, String finishedAt) {
    }
}
