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

    public record Option(String code, String label) {
    }

    // ---------------------------------------------------------------- 元数据

    public record MetaOptions(List<Option> announcementCategories, List<Option> visibilities,
                              List<Option> announcementStatuses, List<Option> taskStatuses,
                              List<Option> taskTypes, List<Option> priorities,
                              List<Option> meetingStatuses, List<Option> attendanceStatuses,
                              List<Option> attachmentBizTypes) {
    }

    // ---------------------------------------------------------------- 附件元数据

    public record Attachment(String id, String bizType, String bizId, String fileName,
                             String fileUrl, long fileSize, String contentType, String uploadedBy,
                             String uploadedAt) {
    }

    public record AttachmentRequest(String bizType, @NotBlank String bizId, @NotBlank String fileName,
                                    @NotBlank String fileUrl, Long fileSize, String contentType) {
    }

    // ---------------------------------------------------------------- 公告

    public record AnnouncementCategory(String id, String code, String name, int sortOrder) {
    }

    public record AnnouncementSummary(String id, String categoryId, String categoryName,
                                      String title, String summary, String status,
                                      String statusLabel, boolean pinned, String publisherName,
                                      String publishedAt, int viewCount, int readCount,
                                      boolean readByCurrentUser) {
    }

    public record AnnouncementDetail(String id, String categoryId, String categoryName,
                                     String title, String summary, String content, String status,
                                     String statusLabel, boolean pinned, String publisherId,
                                     String publisherName, String publishedAt, String withdrawnAt,
                                     int viewCount, int readCount, boolean readByCurrentUser,
                                     String createdAt, String updatedAt,
                                     List<Attachment> attachments) {
    }

    public record AnnouncementPage(List<AnnouncementSummary> items, int total, int page, int size,
                                   Map<String, Integer> statusCounts) {
    }

    public record AnnouncementRequest(String categoryId, @NotBlank String title, String summary,
                                      @NotBlank String content, Boolean pinned) {
    }

    public record PinRequest(Boolean pinned) {
    }

    public record WithdrawRequest(String reason) {
    }

    public record ReadReceipt(String announcementId, String userId, String userName, String readAt,
                              boolean alreadyRead, int readCount) {
    }

    public record ReadReceiptRecord(String userId, String userName, String readAt) {
    }

    // ---------------------------------------------------------------- 文档与知识库

    public record Folder(String id, String parentId, String name, String path, int sortOrder,
                         int documentCount, String createdAt) {
    }

    public record FolderRequest(String parentId, @NotBlank String name, Integer sortOrder) {
    }

    public record DocumentSummary(String id, String folderId, String folderName, String title,
                                  String summary, String visibility, String visibilityLabel,
                                  String ownerId, String ownerName, int currentVersion,
                                  String status, String updatedAt) {
    }

    public record DocumentDetail(String id, String folderId, String folderName, String title,
                                 String summary, String visibility, String visibilityLabel,
                                 String departmentId, String ownerId, String ownerName,
                                 int currentVersion, String status, String content,
                                 String changeNote, String createdAt, String updatedAt,
                                 List<Attachment> attachments) {
    }

    public record DocumentPage(List<DocumentSummary> items, int total, int page, int size) {
    }

    public record DocumentRequest(String folderId, @NotBlank String title, String summary, String visibility,
                                  String departmentId, @NotBlank String content, String changeNote) {
    }

    public record DocumentVersion(int versionNo, String content, String changeNote,
                                  String createdBy, String createdByName, String createdAt) {
    }

    // ---------------------------------------------------------------- 会议

    public record MeetingRoom(String id, String code, String name, String location, int capacity,
                              String equipment, String status) {
    }

    public record MeetingRoomRequest(@NotBlank String code, @NotBlank String name, String location, Integer capacity,
                                     String equipment, String status) {
    }

    public record Participant(String userId, String userName, String role,
                              String attendanceStatus) {
    }

    public record ParticipantRequest(String userId, String userName) {
    }

    public record Meeting(String id, String title, String roomId, String roomName,
                          String organizerId, String organizerName, String startTime,
                          String endTime, String status, String statusLabel, String agenda,
                          int reminderMinutes, boolean hasMinutes, List<Participant> participants,
                          String createdAt, String updatedAt) {
    }

    public record MeetingPage(List<Meeting> items, int total, int page, int size) {
    }

    public record MeetingRequest(@NotBlank String title, String roomId, String startTime, String endTime,
                                 String agenda, Integer reminderMinutes,
                                 List<ParticipantRequest> participants) {
    }

    public record Minutes(String id, String meetingId, String content, String recorderId,
                          String recorderName, String createdAt, String updatedAt) {
    }

    public record MinutesRequest(@NotBlank String content) {
    }

    // ---------------------------------------------------------------- 日程

    public record Schedule(String id, String title, String scheduleType, String ownerId,
                           String ownerName, String departmentId, String startTime, String endTime,
                           String location, String description, String createdAt,
                           String updatedAt) {
    }

    public record ScheduleRequest(@NotBlank String title, String scheduleType, String ownerId,
                                  String ownerName, String departmentId, String startTime,
                                  String endTime, String location, String description) {
    }

    // ---------------------------------------------------------------- 任务

    public record TaskSummary(String id, String title, String taskType, String creatorId,
                              String creatorName, String assigneeId, String assigneeName,
                              String priority, String status, String statusLabel, String dueDate,
                              String completedAt, int commentCount, String createdAt,
                              String updatedAt) {
    }

    public record TaskDetail(String id, String title, String description, String taskType,
                             String creatorId, String creatorName, String assigneeId,
                             String assigneeName, String departmentId, String priority,
                             String status, String statusLabel, String dueDate,
                             String completedAt, String createdAt, String updatedAt,
                             List<TaskComment> comments) {
    }

    public record TaskPage(List<TaskSummary> items, int total, int page, int size,
                           Map<String, Integer> statusCounts) {
    }

    public record TaskRequest(@NotBlank String title, String description, String taskType,
                              String assigneeId, String assigneeName, String departmentId,
                              String priority, String dueDate, String status) {
    }

    public record TaskComment(String id, String taskId, String authorId, String authorName,
                              String content, String createdAt) {
    }

    public record CommentRequest(@NotBlank String content) {
    }
}
