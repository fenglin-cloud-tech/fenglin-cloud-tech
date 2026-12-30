package com.fenglin.cloud.oac.dao;

import java.sql.Date;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;

import com.fenglin.cloud.oac.service.OacSupport;

/**
 * 协同办公持久化行模型与结果集映射：字段与 V1__init.sql 一一对应。
 */
public final class OacRepository {

    private OacRepository() {
    }

    /**
     * CategoryRow 行模型。
     */
    public record CategoryRow(String id, String code, String name, int sortOrder) {
    }

    /**
     * AnnouncementRow 行模型。
     */
    public record AnnouncementRow(String id, String categoryId, String categoryName, String title,
                                  String summary, String content, String status, boolean pinned,
                                  String publisherId, String publisherName, String publishedAt,
                                  String withdrawnAt, int viewCount, int readCount,
                                  boolean readByCurrentUser, String createdAt, String updatedAt) {
    }

    /**
     * ReadRow 行模型。
     */
    public record ReadRow(String userId, String userName, String readAt) {
    }

    /**
     * AttachmentRow 行模型。
     */
    public record AttachmentRow(String id, String bizType, String bizId, String fileName, String fileUrl,
                                long fileSize, String contentType, String uploadedBy, String uploadedAt) {
    }

    /**
     * FolderRow 行模型。
     */
    public record FolderRow(String id, String parentId, String name, String path, int sortOrder,
                            int documentCount, String createdAt) {
    }

    /**
     * DocumentRow 行模型。
     */
    public record DocumentRow(String id, String folderId, String folderName, String title, String summary,
                              String visibility, String departmentId, String ownerId, String ownerName,
                              int currentVersion, String status, String createdAt, String updatedAt) {
    }

    /**
     * DocumentVersionRow 行模型。
     */
    public record DocumentVersionRow(int versionNo, String content, String changeNote, String createdBy,
                                     String createdByName, String createdAt) {
    }

    /**
     * RoomRow 行模型。
     */
    public record RoomRow(String id, String code, String name, String location, int capacity,
                          String equipment, String status) {
    }

    /**
     * MeetingRow 行模型。
     */
    public record MeetingRow(String id, String title, String roomId, String roomName, String organizerId,
                             String organizerName, String startTime, String endTime, String status,
                             String agenda, int reminderMinutes, boolean hasMinutes, String createdAt,
                             String updatedAt) {
    }

    /**
     * ParticipantRow 行模型。
     */
    public record ParticipantRow(String userId, String userName, String role, String attendanceStatus) {
    }

    /**
     * MinutesRow 行模型。
     */
    public record MinutesRow(String id, String meetingId, String content, String recorderId,
                             String recorderName, String createdAt, String updatedAt) {
    }

    /**
     * ScheduleRow 行模型。
     */
    public record ScheduleRow(String id, String title, String scheduleType, String ownerId,
                              String ownerName, String departmentId, String startTime, String endTime,
                              String location, String description, String createdAt, String updatedAt) {
    }

    /**
     * TaskRow 行模型。
     */
    public record TaskRow(String id, String title, String description, String taskType, String creatorId,
                          String creatorName, String assigneeId, String assigneeName, String departmentId,
                          String priority, String status, LocalDate dueDate, String completedAt,
                          int commentCount, String createdAt, String updatedAt) {
    }

    /**
     * CommentRow 行模型。
     */
    public record CommentRow(String id, String taskId, String authorId, String authorName, String content,
                             String createdAt) {
    }

    public static final RowMapper<CategoryRow> CATEGORY_MAPPER = (rs, index) -> new CategoryRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getInt("sort_order"));

    public static final RowMapper<ReadRow> READ_MAPPER = (rs, index) -> new ReadRow(
            rs.getString("user_id"), rs.getString("user_name"),
            OacSupport.iso(rs.getTimestamp("read_at")));

    public static final RowMapper<AttachmentRow> ATTACHMENT_MAPPER = (rs, index) -> new AttachmentRow(
            rs.getString("id"), rs.getString("biz_type"), rs.getString("biz_id"),
            rs.getString("file_name"), rs.getString("file_url"), rs.getLong("file_size"),
            rs.getString("content_type"), rs.getString("uploaded_by"),
            OacSupport.iso(rs.getTimestamp("uploaded_at")));

    public static final RowMapper<FolderRow> FOLDER_MAPPER = (rs, index) -> new FolderRow(
            rs.getString("id"), rs.getString("parent_id"), rs.getString("name"),
            rs.getString("path"), rs.getInt("sort_order"), rs.getInt("document_count"),
            OacSupport.iso(rs.getTimestamp("created_at")));

    static final RowMapper<DocumentRow> DOCUMENT_MAPPER = (rs, index) -> new DocumentRow(
            rs.getString("id"), rs.getString("folder_id"), rs.getString("folder_name"),
            rs.getString("title"), rs.getString("summary"), rs.getString("visibility"),
            rs.getString("department_id"), rs.getString("owner_id"), rs.getString("owner_name"),
            rs.getInt("current_version"), rs.getString("status"),
            OacSupport.iso(rs.getTimestamp("created_at")),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<DocumentVersionRow> DOCUMENT_VERSION_MAPPER = (rs, index) ->
            new DocumentVersionRow(rs.getInt("version_no"), rs.getString("content"),
                    rs.getString("change_note"), rs.getString("created_by"),
                    rs.getString("created_by_name"),
                    OacSupport.iso(rs.getTimestamp("created_at")));

    public static final RowMapper<RoomRow> ROOM_MAPPER = (rs, index) -> new RoomRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("location"), rs.getInt("capacity"), rs.getString("equipment"),
            rs.getString("status"));

    static final RowMapper<MeetingRow> MEETING_MAPPER = (rs, index) -> new MeetingRow(
            rs.getString("id"), rs.getString("title"), rs.getString("room_id"),
            rs.getString("room_name"), rs.getString("organizer_id"),
            rs.getString("organizer_name"), OacSupport.iso(rs.getTimestamp("start_time")),
            OacSupport.iso(rs.getTimestamp("end_time")), rs.getString("status"),
            rs.getString("agenda"), rs.getInt("reminder_minutes"),
            rs.getBoolean("has_minutes"), OacSupport.iso(rs.getTimestamp("created_at")),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<ParticipantRow> PARTICIPANT_MAPPER = (rs, index) -> new ParticipantRow(
            rs.getString("user_id"), rs.getString("user_name"), rs.getString("role"),
            rs.getString("attendance_status"));

    public static final RowMapper<MinutesRow> MINUTES_MAPPER = (rs, index) -> new MinutesRow(
            rs.getString("id"), rs.getString("meeting_id"), rs.getString("content"),
            rs.getString("recorder_id"), rs.getString("recorder_name"),
            OacSupport.iso(rs.getTimestamp("created_at")),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<ScheduleRow> SCHEDULE_MAPPER = (rs, index) -> new ScheduleRow(
            rs.getString("id"), rs.getString("title"), rs.getString("schedule_type"),
            rs.getString("owner_id"), rs.getString("owner_name"),
            rs.getString("department_id"), OacSupport.iso(rs.getTimestamp("start_time")),
            OacSupport.iso(rs.getTimestamp("end_time")), rs.getString("location"),
            rs.getString("description"), OacSupport.iso(rs.getTimestamp("created_at")),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    static final RowMapper<TaskRow> TASK_MAPPER = (rs, index) -> new TaskRow(
            rs.getString("id"), rs.getString("title"), rs.getString("description"),
            rs.getString("task_type"), rs.getString("creator_id"), rs.getString("creator_name"),
            rs.getString("assignee_id"), rs.getString("assignee_name"),
            rs.getString("department_id"), rs.getString("priority"), rs.getString("status"),
            localDate(rs.getDate("due_date")), OacSupport.iso(rs.getTimestamp("completed_at")),
            rs.getInt("comment_count"), OacSupport.iso(rs.getTimestamp("created_at")),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<CommentRow> COMMENT_MAPPER = (rs, index) -> new CommentRow(
            rs.getString("id"), rs.getString("task_id"), rs.getString("author_id"),
            rs.getString("author_name"), rs.getString("content"),
            OacSupport.iso(rs.getTimestamp("created_at")));

    private static LocalDate localDate(Date date) {
        return date == null ? null : date.toLocalDate();
    }
}
