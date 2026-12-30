package com.fenglin.cloud.oac;

import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 协同办公接口出参/入参：与 ecosystem/contracts/openapi/oac.yaml 的 schema 一一对应。
 */
public final class OacDtos {

    private OacDtos() {
    }

    /**
     * 选项记录，作为协同办公域内部传递的数据载体。
     */
    public record Option(String code, String label) {
    }

    // ---------------------------------------------------------------- 元数据

    /**
     * 元数据记录，作为协同办公域内部传递的数据载体。
     */
    public record MetaOptions(List<Option> announcementCategories, List<Option> visibilities,
                              List<Option> announcementStatuses, List<Option> taskStatuses,
                              List<Option> taskTypes, List<Option> priorities,
                              List<Option> meetingStatuses, List<Option> attendanceStatuses,
                              List<Option> attachmentBizTypes) {
    }

    // ---------------------------------------------------------------- 附件元数据

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record Attachment(String id, String bizType, String bizId, String fileName,
                             String fileUrl, long fileSize, String contentType, String uploadedBy,
                             String uploadedAt) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record AttachmentRequest(String bizType, @NotBlank String bizId, @NotBlank String fileName,
                                    @NotBlank String fileUrl, Long fileSize, String contentType) {
    }

    // ---------------------------------------------------------------- 公告

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record AnnouncementCategory(String id, String code, String name, int sortOrder) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record AnnouncementSummary(String id, String categoryId, String categoryName,
                                      String title, String summary, String status,
                                      String statusLabel, boolean pinned, String publisherName,
                                      String publishedAt, int viewCount, int readCount,
                                      boolean readByCurrentUser) {
    }

    /**
     * 明细记录，作为协同办公域内部传递的数据载体。
     */
    public record AnnouncementDetail(String id, String categoryId, String categoryName,
                                     String title, String summary, String content, String status,
                                     String statusLabel, boolean pinned, String publisherId,
                                     String publisherName, String publishedAt, String withdrawnAt,
                                     int viewCount, int readCount, boolean readByCurrentUser,
                                     String createdAt, String updatedAt,
                                     List<Attachment> attachments) {
    }

    /**
     * 分页记录，作为协同办公域内部传递的数据载体。
     */
    public record AnnouncementPage(List<AnnouncementSummary> items, int total, int page, int size,
                                   Map<String, Integer> statusCounts) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record AnnouncementRequest(String categoryId, @NotBlank String title, String summary,
                                      @NotBlank String content, Boolean pinned) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record PinRequest(Boolean pinned) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record WithdrawRequest(String reason) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record ReadReceipt(String announcementId, String userId, String userName, String readAt,
                              boolean alreadyRead, int readCount) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record ReadReceiptRecord(String userId, String userName, String readAt) {
    }

    // ---------------------------------------------------------------- 文档与知识库

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record Folder(String id, String parentId, String name, String path, int sortOrder,
                         int documentCount, String createdAt) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record FolderRequest(String parentId, @NotBlank String name, Integer sortOrder) {
    }

    /**
     * 文档记录，作为协同办公域内部传递的数据载体。
     */
    public record DocumentSummary(String id, String folderId, String folderName, String title,
                                  String summary, String visibility, String visibilityLabel,
                                  String ownerId, String ownerName, int currentVersion,
                                  String status, String updatedAt) {
    }

    /**
     * 文档明细记录，作为协同办公域内部传递的数据载体。
     */
    public record DocumentDetail(String id, String folderId, String folderName, String title,
                                 String summary, String visibility, String visibilityLabel,
                                 String departmentId, String ownerId, String ownerName,
                                 int currentVersion, String status, String content,
                                 String changeNote, String createdAt, String updatedAt,
                                 List<Attachment> attachments) {
    }

    /**
     * 文档分页记录，作为协同办公域内部传递的数据载体。
     */
    public record DocumentPage(List<DocumentSummary> items, int total, int page, int size) {
    }

    /**
     * 文档请求体，字段与契约 schema 一一对应。
     */
    public record DocumentRequest(String folderId, @NotBlank String title, String summary, String visibility,
                                  String departmentId, @NotBlank String content, String changeNote) {
    }

    /**
     * 文档记录，作为协同办公域内部传递的数据载体。
     */
    public record DocumentVersion(int versionNo, String content, String changeNote,
                                  String createdBy, String createdByName, String createdAt) {
    }

    // ---------------------------------------------------------------- 会议

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record MeetingRoom(String id, String code, String name, String location, int capacity,
                              String equipment, String status) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record MeetingRoomRequest(@NotBlank String code, @NotBlank String name, String location, Integer capacity,
                                     String equipment, String status) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record Participant(String userId, String userName, String role,
                              String attendanceStatus) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record ParticipantRequest(String userId, String userName) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record Meeting(String id, String title, String roomId, String roomName,
                          String organizerId, String organizerName, String startTime,
                          String endTime, String status, String statusLabel, String agenda,
                          int reminderMinutes, boolean hasMinutes, List<Participant> participants,
                          String createdAt, String updatedAt) {
    }

    /**
     * 分页记录，作为协同办公域内部传递的数据载体。
     */
    public record MeetingPage(List<Meeting> items, int total, int page, int size) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record MeetingRequest(@NotBlank String title, String roomId, String startTime, String endTime,
                                 String agenda, Integer reminderMinutes,
                                 List<ParticipantRequest> participants) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record Minutes(String id, String meetingId, String content, String recorderId,
                          String recorderName, String createdAt, String updatedAt) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record MinutesRequest(@NotBlank String content) {
    }

    // ---------------------------------------------------------------- 日程

    /**
     * 排班记录，作为协同办公域内部传递的数据载体。
     */
    public record Schedule(String id, String title, String scheduleType, String ownerId,
                           String ownerName, String departmentId, String startTime, String endTime,
                           String location, String description, String createdAt,
                           String updatedAt) {
    }

    /**
     * 排班请求体，字段与契约 schema 一一对应。
     */
    public record ScheduleRequest(@NotBlank String title, String scheduleType, String ownerId,
                                  String ownerName, String departmentId, String startTime,
                                  String endTime, String location, String description) {
    }

    // ---------------------------------------------------------------- 任务

    /**
     * 任务记录，作为协同办公域内部传递的数据载体。
     */
    public record TaskSummary(String id, String title, String taskType, String creatorId,
                              String creatorName, String assigneeId, String assigneeName,
                              String priority, String status, String statusLabel, String dueDate,
                              String completedAt, int commentCount, String createdAt,
                              String updatedAt) {
    }

    /**
     * 任务明细记录，作为协同办公域内部传递的数据载体。
     */
    public record TaskDetail(String id, String title, String description, String taskType,
                             String creatorId, String creatorName, String assigneeId,
                             String assigneeName, String departmentId, String priority,
                             String status, String statusLabel, String dueDate,
                             String completedAt, String createdAt, String updatedAt,
                             List<TaskComment> comments) {
    }

    /**
     * 任务分页记录，作为协同办公域内部传递的数据载体。
     */
    public record TaskPage(List<TaskSummary> items, int total, int page, int size,
                           Map<String, Integer> statusCounts) {
    }

    /**
     * 任务请求体，字段与契约 schema 一一对应。
     */
    public record TaskRequest(@NotBlank String title, String description, String taskType,
                              String assigneeId, String assigneeName, String departmentId,
                              String priority, String dueDate, String status) {
    }

    /**
     * 任务记录，作为协同办公域内部传递的数据载体。
     */
    public record TaskComment(String id, String taskId, String authorId, String authorName,
                              String content, String createdAt) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record CommentRequest(@NotBlank String content) {
    }
}
