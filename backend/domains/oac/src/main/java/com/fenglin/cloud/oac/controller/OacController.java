package com.fenglin.cloud.oac.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.oac.dto.OacDtos.AnnouncementCategory;
import com.fenglin.cloud.oac.dto.OacDtos.AnnouncementDetail;
import com.fenglin.cloud.oac.dto.OacDtos.AnnouncementPage;
import com.fenglin.cloud.oac.dto.OacDtos.AnnouncementRequest;
import com.fenglin.cloud.oac.dto.OacDtos.Attachment;
import com.fenglin.cloud.oac.dto.OacDtos.AttachmentRequest;
import com.fenglin.cloud.oac.dto.OacDtos.CommentRequest;
import com.fenglin.cloud.oac.dto.OacDtos.DocumentDetail;
import com.fenglin.cloud.oac.dto.OacDtos.DocumentPage;
import com.fenglin.cloud.oac.dto.OacDtos.DocumentRequest;
import com.fenglin.cloud.oac.dto.OacDtos.DocumentVersion;
import com.fenglin.cloud.oac.dto.OacDtos.Folder;
import com.fenglin.cloud.oac.dto.OacDtos.FolderRequest;
import com.fenglin.cloud.oac.dto.OacDtos.Meeting;
import com.fenglin.cloud.oac.dto.OacDtos.MeetingPage;
import com.fenglin.cloud.oac.dto.OacDtos.MeetingRequest;
import com.fenglin.cloud.oac.dto.OacDtos.MeetingRoom;
import com.fenglin.cloud.oac.dto.OacDtos.MeetingRoomRequest;
import com.fenglin.cloud.oac.dto.OacDtos.MetaOptions;
import com.fenglin.cloud.oac.dto.OacDtos.Minutes;
import com.fenglin.cloud.oac.dto.OacDtos.MinutesRequest;
import com.fenglin.cloud.oac.dto.OacDtos.PinRequest;
import com.fenglin.cloud.oac.dto.OacDtos.ReadReceipt;
import com.fenglin.cloud.oac.dto.OacDtos.ReadReceiptRecord;
import com.fenglin.cloud.oac.dto.OacDtos.Schedule;
import com.fenglin.cloud.oac.dto.OacDtos.ScheduleRequest;
import com.fenglin.cloud.oac.dto.OacDtos.TaskComment;
import com.fenglin.cloud.oac.dto.OacDtos.TaskDetail;
import com.fenglin.cloud.oac.dto.OacDtos.TaskPage;
import com.fenglin.cloud.oac.dto.OacDtos.TaskRequest;
import com.fenglin.cloud.oac.dto.OacDtos.WithdrawRequest;
import com.fenglin.cloud.oac.service.OacAnnouncementService;
import com.fenglin.cloud.oac.service.OacAttachmentService;
import com.fenglin.cloud.oac.service.OacDocumentService;
import com.fenglin.cloud.oac.service.OacMeetingService;
import com.fenglin.cloud.oac.service.OacScheduleService;
import com.fenglin.cloud.oac.service.OacTaskService;

/**
 * 丰麟云协同·协同办公对外接口，契约见 ecosystem/contracts/openapi/oac.yaml。
 * 权限点：oac:read / oac:announcement:write / oac:document:write / oac:meeting:write /
 * oac:task:write。
 */
@Tag(name = "协同办公 · Oac")
@RestController
@RequestMapping({"/api/v1/oac", "/api/oac"})
public class OacController {

    private final OacAnnouncementService announcementService;
    private final OacDocumentService documentService;
    private final OacMeetingService meetingService;
    private final OacScheduleService scheduleService;
    private final OacTaskService taskService;
    private final OacAttachmentService attachmentService;

    public OacController(OacAnnouncementService announcementService,
                         OacDocumentService documentService, OacMeetingService meetingService,
                         OacScheduleService scheduleService, OacTaskService taskService,
                         OacAttachmentService attachmentService) {
        this.announcementService = announcementService;
        this.documentService = documentService;
        this.meetingService = meetingService;
        this.scheduleService = scheduleService;
        this.taskService = taskService;
        this.attachmentService = attachmentService;
    }

    // ---------------------------------------------------------------- 元数据

    @GetMapping("/meta/options")
    @RequirePermission({"oac:read"})
    public ApiResponse<MetaOptions> metaOptions() {
        return ApiResponse.ok(announcementService.metaOptions());
    }

    // ---------------------------------------------------------------- 公告

    @GetMapping("/announcement-categories")
    @RequirePermission({"oac:read"})
    public ApiResponse<List<AnnouncementCategory>> announcementCategories() {
        return ApiResponse.ok(announcementService.categories());
    }

    @GetMapping("/announcements")
    @RequirePermission({"oac:read"})
    public ApiResponse<AnnouncementPage> announcements(
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false, defaultValue = "true") boolean pinnedFirst,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(announcementService.list(categoryId, status, keyword, pinnedFirst,
                page, size));
    }

    /**
     * 处理相关数据，入参依次为announcementId 入参。
     *
     * @param announcementId announcementId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/announcements/{announcementId}")
    @RequirePermission({"oac:read"})
    public ApiResponse<AnnouncementDetail> announcement(@PathVariable String announcementId) {
        return ApiResponse.ok(announcementService.detail(announcementId));
    }

    @PostMapping("/announcements")
    @RequirePermission({"oac:announcement:write"})
    public ApiResponse<AnnouncementDetail> createAnnouncement(
            @Valid @RequestBody AnnouncementRequest request) {
        return ApiResponse.ok(announcementService.create(request));
    }

    @PutMapping("/announcements/{announcementId}")
    @RequirePermission({"oac:announcement:write"})
    public ApiResponse<AnnouncementDetail> updateAnnouncement(
            @PathVariable String announcementId, @Valid @RequestBody AnnouncementRequest request) {
        return ApiResponse.ok(announcementService.update(announcementId, request));
    }

    @PostMapping("/announcements/{announcementId}/publish")
    @RequirePermission({"oac:announcement:write"})
    public ApiResponse<AnnouncementDetail> publishAnnouncement(
            @PathVariable String announcementId) {
        return ApiResponse.ok(announcementService.publish(announcementId));
    }

    @PostMapping("/announcements/{announcementId}/withdraw")
    @RequirePermission({"oac:announcement:write"})
    public ApiResponse<AnnouncementDetail> withdrawAnnouncement(
            @PathVariable String announcementId,
            @Valid @RequestBody(required = false) WithdrawRequest request) {
        return ApiResponse.ok(announcementService.withdraw(announcementId,
                request == null ? null : request.reason()));
    }

    @PostMapping("/announcements/{announcementId}/pin")
    @RequirePermission({"oac:announcement:write"})
    public ApiResponse<AnnouncementDetail> pinAnnouncement(
            @PathVariable String announcementId,
            @Valid @RequestBody(required = false) PinRequest request) {
        return ApiResponse.ok(announcementService.pin(announcementId,
                request == null ? Boolean.TRUE : request.pinned()));
    }

    /**
     * 处理相关数据，入参依次为announcementId 入参。
     *
     * @param announcementId announcementId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/announcements/{announcementId}/read")
    @RequirePermission({"oac:read"})
    public ApiResponse<ReadReceipt> readAnnouncement(@PathVariable String announcementId) {
        return ApiResponse.ok(announcementService.markRead(announcementId));
    }

    @GetMapping("/announcements/{announcementId}/receipts")
    @RequirePermission({"oac:announcement:write"})
    public ApiResponse<List<ReadReceiptRecord>> announcementReceipts(
            @PathVariable String announcementId) {
        return ApiResponse.ok(announcementService.receipts(announcementId));
    }

    // ---------------------------------------------------------------- 文档与知识库

    @GetMapping("/document-folders")
    @RequirePermission({"oac:read"})
    public ApiResponse<List<Folder>> folders() {
        return ApiResponse.ok(documentService.folders());
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/document-folders")
    @RequirePermission({"oac:document:write"})
    public ApiResponse<Folder> createFolder(@Valid @RequestBody FolderRequest request) {
        return ApiResponse.ok(documentService.createFolder(request));
    }

    @GetMapping("/documents")
    @RequirePermission({"oac:read"})
    public ApiResponse<DocumentPage> documents(
            @RequestParam(required = false) String folderId,
            @RequestParam(required = false) String visibility,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(documentService.list(folderId, visibility, keyword, page, size));
    }

    @GetMapping("/documents/search")
    @RequirePermission({"oac:read"})
    public ApiResponse<DocumentPage> searchDocuments(@RequestParam(required = false) String q,
                                                     @RequestParam(required = false) String page,
                                                     @RequestParam(required = false) String size) {
        return ApiResponse.ok(documentService.search(q, page, size));
    }

    /**
     * 处理文档，入参依次为文档。
     *
     * @param documentId 文档
     *
     * @return 文档
     */
    @GetMapping("/documents/{documentId}")
    @RequirePermission({"oac:read"})
    public ApiResponse<DocumentDetail> document(@PathVariable String documentId) {
        return ApiResponse.ok(documentService.detail(documentId));
    }

    /**
     * 创建文档，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 文档
     */
    @PostMapping("/documents")
    @RequirePermission({"oac:document:write"})
    public ApiResponse<DocumentDetail> createDocument(@Valid @RequestBody DocumentRequest request) {
        return ApiResponse.ok(documentService.create(request));
    }

    @PutMapping("/documents/{documentId}")
    @RequirePermission({"oac:document:write"})
    public ApiResponse<DocumentDetail> updateDocument(@PathVariable String documentId,
                                                      @Valid @RequestBody DocumentRequest request) {
        return ApiResponse.ok(documentService.update(documentId, request));
    }

    /**
     * 处理相关数据，入参依次为文档。
     *
     * @param documentId 文档
     *
     * @return 相关数据
     */
    @GetMapping("/documents/{documentId}/versions")
    @RequirePermission({"oac:read"})
    public ApiResponse<List<DocumentVersion>> versions(@PathVariable String documentId) {
        return ApiResponse.ok(documentService.versions(documentId));
    }

    @GetMapping("/documents/{documentId}/versions/{versionNo}")
    @RequirePermission({"oac:read"})
    public ApiResponse<DocumentVersion> version(@PathVariable String documentId,
                                                @PathVariable int versionNo) {
        return ApiResponse.ok(documentService.version(documentId, versionNo));
    }

    // ---------------------------------------------------------------- 会议

    @GetMapping("/meeting-rooms")
    @RequirePermission({"oac:read"})
    public ApiResponse<List<MeetingRoom>> meetingRooms() {
        return ApiResponse.ok(meetingService.rooms());
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/meeting-rooms")
    @RequirePermission({"oac:meeting:write"})
    public ApiResponse<MeetingRoom> createMeetingRoom(@Valid @RequestBody MeetingRoomRequest request) {
        return ApiResponse.ok(meetingService.createRoom(request));
    }

    @GetMapping("/meetings")
    @RequirePermission({"oac:read"})
    public ApiResponse<MeetingPage> meetings(
            @RequestParam(required = false) String roomId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String dateFrom,
            @RequestParam(required = false) String dateTo,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(meetingService.list(roomId, status, dateFrom, dateTo, page, size));
    }

    @GetMapping("/meetings/reminders")
    @RequirePermission({"oac:read"})
    public ApiResponse<List<Meeting>> meetingReminders(
            @RequestParam(required = false, defaultValue = "1440") int withinMinutes) {
        return ApiResponse.ok(meetingService.reminders(withinMinutes));
    }

    /**
     * 处理相关数据，入参依次为meetingId 入参。
     *
     * @param meetingId meetingId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/meetings/{meetingId}")
    @RequirePermission({"oac:read"})
    public ApiResponse<Meeting> meeting(@PathVariable String meetingId) {
        return ApiResponse.ok(meetingService.detail(meetingId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/meetings")
    @RequirePermission({"oac:meeting:write"})
    public ApiResponse<Meeting> createMeeting(@Valid @RequestBody MeetingRequest request) {
        return ApiResponse.ok(meetingService.create(request));
    }

    @PutMapping("/meetings/{meetingId}")
    @RequirePermission({"oac:meeting:write"})
    public ApiResponse<Meeting> updateMeeting(@PathVariable String meetingId,
                                              @Valid @RequestBody MeetingRequest request) {
        return ApiResponse.ok(meetingService.update(meetingId, request));
    }

    /**
     * 取消相关数据，入参依次为meetingId 入参。
     *
     * @param meetingId meetingId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/meetings/{meetingId}/cancel")
    @RequirePermission({"oac:meeting:write"})
    public ApiResponse<Meeting> cancelMeeting(@PathVariable String meetingId) {
        return ApiResponse.ok(meetingService.cancel(meetingId));
    }

    /**
     * 处理相关数据，入参依次为meetingId 入参。
     *
     * @param meetingId meetingId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/meetings/{meetingId}/minutes")
    @RequirePermission({"oac:read"})
    public ApiResponse<Minutes> meetingMinutes(@PathVariable String meetingId) {
        return ApiResponse.ok(meetingService.minutes(meetingId));
    }

    @PutMapping("/meetings/{meetingId}/minutes")
    @RequirePermission({"oac:meeting:write"})
    public ApiResponse<Minutes> saveMeetingMinutes(@PathVariable String meetingId,
                                                   @Valid @RequestBody MinutesRequest request) {
        return ApiResponse.ok(meetingService.saveMinutes(meetingId, request));
    }

    // ---------------------------------------------------------------- 日程

    @GetMapping("/schedules")
    @RequirePermission({"oac:read"})
    public ApiResponse<List<Schedule>> schedules(@RequestParam(required = false) String scope,
                                                 @RequestParam(required = false) String dateFrom,
                                                 @RequestParam(required = false) String dateTo) {
        return ApiResponse.ok(scheduleService.list(scope, dateFrom, dateTo));
    }

    /**
     * 创建排班，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 排班
     */
    @PostMapping("/schedules")
    @RequirePermission({"oac:read"})
    public ApiResponse<Schedule> createSchedule(@Valid @RequestBody ScheduleRequest request) {
        return ApiResponse.ok(scheduleService.create(request));
    }

    @PutMapping("/schedules/{scheduleId}")
    @RequirePermission({"oac:read"})
    public ApiResponse<Schedule> updateSchedule(@PathVariable String scheduleId,
                                                @Valid @RequestBody ScheduleRequest request) {
        return ApiResponse.ok(scheduleService.update(scheduleId, request));
    }

    // ---------------------------------------------------------------- 任务

    @GetMapping("/tasks")
    @RequirePermission({"oac:read"})
    public ApiResponse<TaskPage> tasks(@RequestParam(required = false) String status,
                                       @RequestParam(required = false) String assigneeId,
                                       @RequestParam(required = false) String taskType,
                                       @RequestParam(required = false) String keyword,
                                       @RequestParam(required = false) String page,
                                       @RequestParam(required = false) String size) {
        return ApiResponse.ok(taskService.list(status, assigneeId, taskType, keyword, page, size));
    }

    /**
     * 处理任务，入参依次为任务。
     *
     * @param taskId 任务
     *
     * @return 任务
     */
    @GetMapping("/tasks/{taskId}")
    @RequirePermission({"oac:read"})
    public ApiResponse<TaskDetail> task(@PathVariable String taskId) {
        return ApiResponse.ok(taskService.detail(taskId));
    }

    /**
     * 创建任务，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 任务
     */
    @PostMapping("/tasks")
    @RequirePermission({"oac:task:write"})
    public ApiResponse<TaskDetail> createTask(@Valid @RequestBody TaskRequest request) {
        return ApiResponse.ok(taskService.create(request));
    }

    @PutMapping("/tasks/{taskId}")
    @RequirePermission({"oac:task:write"})
    public ApiResponse<TaskDetail> updateTask(@PathVariable String taskId,
                                              @Valid @RequestBody TaskRequest request) {
        return ApiResponse.ok(taskService.update(taskId, request));
    }

    /**
     * 处理任务，入参依次为任务。
     *
     * @param taskId 任务
     *
     * @return 任务
     */
    @GetMapping("/tasks/{taskId}/comments")
    @RequirePermission({"oac:read"})
    public ApiResponse<List<TaskComment>> taskComments(@PathVariable String taskId) {
        return ApiResponse.ok(taskService.comments(taskId));
    }

    @PostMapping("/tasks/{taskId}/comments")
    @RequirePermission({"oac:task:write"})
    public ApiResponse<TaskComment> commentTask(@PathVariable String taskId,
                                                @Valid @RequestBody CommentRequest request) {
        return ApiResponse.ok(taskService.comment(taskId, request));
    }

    // ---------------------------------------------------------------- 附件元数据

    @GetMapping("/attachments")
    @RequirePermission({"oac:read"})
    public ApiResponse<List<Attachment>> attachments(@RequestParam String bizType,
                                                     @RequestParam String bizId) {
        return ApiResponse.ok(attachmentService.list(bizType, bizId));
    }

    @PostMapping("/attachments")
    @RequirePermission({"oac:announcement:write", "oac:document:write", "oac:meeting:write",
            "oac:task:write"})
    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    public ApiResponse<Attachment> createAttachment(@Valid @RequestBody AttachmentRequest request) {
        return ApiResponse.ok(attachmentService.create(request));
    }
}
