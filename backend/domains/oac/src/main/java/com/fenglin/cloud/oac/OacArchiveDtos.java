package com.fenglin.cloud.oac;

import java.util.List;

import jakarta.validation.constraints.NotBlank;

/**
 * 档案管理接口出参/入参：与 ecosystem/contracts/openapi/oac.yaml 的 archive 部分一一对应。
 */
public final class OacArchiveDtos {

    private OacArchiveDtos() {
    }

    /**
     * 档案记录，作为协同办公域内部传递的数据载体。
     */
    public record ArchiveCategory(String id, String code, String name, int retentionYears,
                                  int sortOrder) {
    }

    /**
     * 档案请求体，字段与契约 schema 一一对应。
     */
    public record ArchiveCategoryRequest(@NotBlank String code, @NotBlank String name, Integer retentionYears,
                                         Integer sortOrder) {
    }

    /**
     * 档案记录，作为协同办公域内部传递的数据载体。
     */
    public record ArchiveRecordSummary(String id, String categoryId, String categoryName,
                                       String parentId, String archiveNo, String title,
                                       String archiveLevel, String archiveLevelLabel,
                                       String securityLevel, String securityLevelLabel,
                                       String custodianId, String custodianName, int retentionYears,
                                       String retentionUntil, String retentionState,
                                       String retentionStateLabel, String status,
                                       String statusLabel, int currentVersion, String archivedAt,
                                       String updatedAt) {
    }

    /**
     * 档案明细记录，作为协同办公域内部传递的数据载体。
     */
    public record ArchiveRecordDetail(String id, String categoryId, String categoryName,
                                      String parentId, String archiveNo, String title,
                                      String description, String archiveLevel,
                                      String archiveLevelLabel, String securityLevel,
                                      String securityLevelLabel, String departmentId,
                                      String custodianId, String custodianName,
                                      String storageLocation, int retentionYears,
                                      String retentionUntil, String retentionState,
                                      String retentionStateLabel, String status,
                                      String statusLabel, int currentVersion, String archivedAt,
                                      String createdAt, String updatedAt, long attachmentCount,
                                      Borrow activeBorrow, List<ArchiveVersion> versions) {
    }

    /**
     * 档案分页记录，作为协同办公域内部传递的数据载体。
     */
    public record ArchivePage(List<ArchiveRecordSummary> items, int total, int page, int size) {
    }

    /**
     * 档案请求体，字段与契约 schema 一一对应。
     */
    public record ArchiveRequest(String categoryId, String parentId, @NotBlank String archiveNo,
                                 @NotBlank String title, String description, String archiveLevel,
                                 String securityLevel, String departmentId, @NotBlank String custodianId,
                                 String custodianName, String storageLocation,
                                 Integer retentionYears, String changeNote) {
    }

    /**
     * 档案记录，作为协同办公域内部传递的数据载体。
     */
    public record ArchiveVersion(int versionNo, String title, String description,
                                 String changeNote, String createdBy, String createdByName,
                                 String createdAt) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record Borrow(String id, String recordId, String recordTitle, String archiveNo,
                         String borrowerId, String borrowerName, String departmentId,
                         String reason, String status, String statusLabel, String requestedAt,
                         String approverId, String approverName, String approvedAt,
                         String dueDate, String returnedAt, String rejectReason, boolean overdue) {
    }

    /**
     * 分页记录，作为协同办公域内部传递的数据载体。
     */
    public record BorrowPage(List<Borrow> items, int total, int page, int size) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record BorrowRequest(@NotBlank String recordId, String departmentId, @NotBlank String reason,
                                String dueDate) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record BorrowRejectRequest(String reason) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record RetentionRenewRequest(Integer additionalYears, String reason) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record RetentionReminder(String recordId, String archiveNo, String title,
                                    String categoryName, String retentionUntil,
                                    String retentionState, String retentionStateLabel,
                                    long daysRemaining) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record AccessLog(String id, String recordId, String userId, String userName,
                            String action, String actionLabel, String detail,
                            String occurredAt) {
    }

    /**
     * 档案元数据记录，作为协同办公域内部传递的数据载体。
     */
    public record ArchiveMetaOptions(List<Option> levels, List<Option> securityLevels,
                                     List<Option> statuses, List<Option> borrowStatuses) {
    }

    /**
     * 选项记录，作为协同办公域内部传递的数据载体。
     */
    public record Option(String code, String label) {
    }
}
