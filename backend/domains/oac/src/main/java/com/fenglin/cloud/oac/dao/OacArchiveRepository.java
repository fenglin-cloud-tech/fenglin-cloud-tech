package com.fenglin.cloud.oac.dao;

import java.sql.Date;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;

import com.fenglin.cloud.oac.service.OacSupport;

/**
 * 档案管理持久化行模型与结果集映射：字段与 V4__archive_knowledge.sql 一一对应。
 */
public final class OacArchiveRepository {

    private OacArchiveRepository() {
    }

    /**
     * ArchiveCategoryRow 行模型。
     */
    public record ArchiveCategoryRow(String id, String code, String name, int retentionYears,
                                     int sortOrder) {
    }

    /**
     * ArchiveRecordRow 行模型。
     */
    public record ArchiveRecordRow(String id, String categoryId, String categoryName, String parentId,
                                   String archiveNo, String title, String description,
                                   String archiveLevel, String securityLevel, String departmentId,
                                   String custodianId, String custodianName, String storageLocation,
                                   int retentionYears, LocalDate retentionUntil, String status,
                                   int currentVersion, String archivedAt, String createdAt,
                                   String updatedAt) {
    }

    /**
     * ArchiveVersionRow 行模型。
     */
    public record ArchiveVersionRow(int versionNo, String title, String description, String changeNote,
                                    String createdBy, String createdByName, String createdAt) {
    }

    /**
     * BorrowRow 行模型。
     */
    public record BorrowRow(String id, String recordId, String recordTitle, String archiveNo,
                            String borrowerId, String borrowerName, String departmentId, String reason,
                            String status, String requestedAt, String approverId, String approverName,
                            String approvedAt, LocalDate dueDate, String returnedAt,
                            String rejectReason) {
    }

    /**
     * AccessLogRow 行模型。
     */
    public record AccessLogRow(String id, String recordId, String userId, String userName, String action,
                               String detail, String occurredAt) {
    }

    public static final RowMapper<ArchiveCategoryRow> CATEGORY_MAPPER = (rs, index) ->
            new ArchiveCategoryRow(rs.getString("id"), rs.getString("code"),
                    rs.getString("name"), rs.getInt("retention_years"),
                    rs.getInt("sort_order"));

    public static final RowMapper<ArchiveRecordRow> RECORD_MAPPER = (rs, index) ->
            new ArchiveRecordRow(rs.getString("id"), rs.getString("category_id"),
                    rs.getString("category_name"), rs.getString("parent_id"),
                    rs.getString("archive_no"), rs.getString("title"),
                    rs.getString("description"), rs.getString("archive_level"),
                    rs.getString("security_level"), rs.getString("department_id"),
                    rs.getString("custodian_id"), rs.getString("custodian_name"),
                    rs.getString("storage_location"), rs.getInt("retention_years"),
                    localDate(rs.getDate("retention_until")), rs.getString("status"),
                    rs.getInt("current_version"),
                    OacSupport.iso(rs.getTimestamp("archived_at")),
                    OacSupport.iso(rs.getTimestamp("created_at")),
                    OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<ArchiveVersionRow> VERSION_MAPPER = (rs, index) ->
            new ArchiveVersionRow(rs.getInt("version_no"), rs.getString("title"),
                    rs.getString("description"), rs.getString("change_note"),
                    rs.getString("created_by"), rs.getString("created_by_name"),
                    OacSupport.iso(rs.getTimestamp("created_at")));

    public static final RowMapper<BorrowRow> BORROW_MAPPER = (rs, index) -> new BorrowRow(
            rs.getString("id"), rs.getString("record_id"), rs.getString("record_title"),
            rs.getString("archive_no"), rs.getString("borrower_id"),
            rs.getString("borrower_name"), rs.getString("department_id"),
            rs.getString("reason"), rs.getString("status"),
            OacSupport.iso(rs.getTimestamp("requested_at")), rs.getString("approver_id"),
            rs.getString("approver_name"), OacSupport.iso(rs.getTimestamp("approved_at")),
            localDate(rs.getDate("due_date")), OacSupport.iso(rs.getTimestamp("returned_at")),
            rs.getString("reject_reason"));

    public static final RowMapper<AccessLogRow> ACCESS_LOG_MAPPER = (rs, index) -> new AccessLogRow(
            rs.getString("id"), rs.getString("record_id"), rs.getString("user_id"),
            rs.getString("user_name"), rs.getString("action"), rs.getString("detail"),
            OacSupport.iso(rs.getTimestamp("occurred_at")));

    private static LocalDate localDate(Date date) {
        return date == null ? null : date.toLocalDate();
    }
}
