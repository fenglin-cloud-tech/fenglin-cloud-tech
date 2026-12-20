package com.fenglin.cloud.tenant.isolation;

import java.util.List;

/**
 * 隔离、路由、迁移与备份 DTO（字段与 isolation-license 契约对齐）。
 */
public final class IsolationDtos {

    private IsolationDtos() {
    }

    public record IsolationProfileView(String tenantId, String tenantCode, String level,
                                       String status, String cellId, String dataRegion,
                                       String dbRouteId, String schemaName,
                                       String dedicatedInstance, String kmsKeyId,
                                       Quotas quotas, BackupInfo backup, String updatedAt) {
    }

    public record Quotas(Integer maxConnections, Integer maxStorageGb, Integer maxQps) {
    }

    public record BackupInfo(String policy, Integer retentionDays, String lastVerifiedAt) {
    }

    public record DbRouteView(String routeId, String tenantId, String level, String clusterCode,
                              String databaseName, String schemaName, int shardKey,
                              String dsnSecretRef, int maxPoolSize, String status, int version,
                              String updatedAt) {
    }

    public record PageInfo(int page, int size, long total) {
    }

    public record PagedRoutes(List<DbRouteView> items, PageInfo page) {
    }

    public record IsolationChangeRequest(String targetLevel, String reason, SwitchWindow window,
                                         String targetRegion, List<String> approverIds) {
    }

    public record SwitchWindow(String startAt, Integer maxDurationMinutes) {
    }

    public record CreateMigrationRequest(String tenantId, String targetLevel, String strategy,
                                         String verifyMode, SwitchWindow switchWindow) {
    }

    public record CutoverRequest(String confirmToken, Boolean dryRun) {
    }

    public record RollbackRequest(String reason, String restoreFrom) {
    }

    public record MigrationView(String migrationId, String tenantId, String fromLevel,
                                String targetLevel, String strategy, String status,
                                String currentStep, double progressPercent,
                                Integer estimatedRemainingMinutes, String createdAt,
                                String cutoverDeadline) {
    }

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

    public record StepView(String stepCode, String status, String startedAt, String finishedAt,
                           String message) {
    }

    public record VerificationView(int tablesChecked, long rowCountDiff, int checksumMismatch,
                                   double sampleRate, boolean passed) {
    }

    public record MigrationList(List<MigrationView> items, PageInfo page) {
    }

    public record BackupRequest(String kind) {
    }

    public record RestoreRequest(Boolean activate, String reason) {
    }

    public record BackupView(String backupId, String tenantId, String level, String kind,
                             String sourceSchema, String backupSchema, String status,
                             int tableCount, long rowCount, String checksum, Long sizeBytes,
                             String verifiedAt, String createdAt, String finishedAt) {
    }
}
