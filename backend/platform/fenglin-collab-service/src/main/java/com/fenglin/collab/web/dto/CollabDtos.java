package com.fenglin.collab.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * 云协主链 DTO 集合。JSON 字段由全局 SNAKE_CASE 策略转换。
 */
public final class CollabDtos {

    private CollabDtos() {
    }

    // ---------- IM ----------

    public record ConversationCreateRequest(String convType, String title, List<Long> memberIds,
                                            String announcement) {
    }

    public record ConversationView(String conversationId, String convType, String title, int memberCount,
                                   String status, Long ownerId, String lastMessageSummary, Instant lastMessageAt,
                                   long unreadCount, boolean pinned, boolean mute, Instant createdAt) {
    }

    public record ConversationDetailView(ConversationView conversation, List<MemberView> members) {
    }

    public record MemberView(long memberId, String role, boolean mute, boolean pinned, String memberStatus,
                             Instant joinAt) {
    }

    public record MemberAddRequest(List<Long> memberIds) {
    }

    public record MessageSendRequest(String clientMsgId, String msgType, String content, Long replyToId,
                                     List<Long> mentionIds, String fileId) {
    }

    public record MessageView(long messageId, String conversationId, long senderId, String msgType, String summary,
                              String fileId, Long replyToId, long seq, boolean revoked, Instant sentAt) {
    }

    public record MessagePage(List<MessageView> records, Long nextCursor) {
    }

    public record MessageAttachmentView(String fileId, String fileName, long size, String mime,
                                        String dlpStatus, String downloadUrl) {
    }

    public record RevokeRequest(String reason) {
    }

    public record ReactionRequest(String emoji) {
    }

    public record ReadResult(String conversationId, long unreadCount) {
    }

    // ---------- 文档 ----------

    public record DocCreateRequest(String title, String docType, String folderId, String secretLevel) {
    }

    public record DocView(String docId, String title, String docType, String contentFormat, String secretLevel,
                          int currentVersion, String status, long ownerId, String myPermission, String content,
                          boolean watermarkEnabled, String shareScope, String folderId, Instant updatedAt,
                          Map<String, String> imageTokens) {
    }

    /** 图片上传结果：fileId 为文件服务主键（字符串避免前端 bigint 精度丢失），url 为 5 分钟临时地址。 */
    public record DocImageUploadView(String fileId, String docId, String mime, long size, int width, int height,
                                     String sha256, String url) {
    }

    /**
     * 正文格式缺省（content_format 为空）时保持文档原格式；显式传 PLAIN 才会从富文本降级为纯文本。
     */
    public record DocUpdateRequest(String title, String content, Integer version, String contentFormat) {
    }

    public record DocVersionView(int versionNo, String versionType, Long editorId, Instant createdAt) {
    }

    public record DocVersionCreateRequest(String versionType, String comment) {
    }

    public record DocVersionResult(int versionNo, String snapshotFileId, Long editorId) {
    }

    public record DocRollbackResult(int currentVersion, int rolledBackFrom) {
    }

    public record CollaboratorRequest(String subjectType, Long subjectId, String permission) {
    }

    public record CollaboratorView(long id, String subjectType, long subjectId, String permission,
                                   Long grantedBy) {
    }

    public record ShareLinkRequest(Integer expireDays, String accessCode) {
    }

    public record ShareLinkView(String linkToken, String url, Instant expireAt) {
    }

    public record FolderRequest(String name, String parentId) {
    }

    public record FolderView(String folderId, String parentId, String name, Integer sortNo, Long docCount) {
    }

    public record FolderResult(String folderId, String name, String parentId) {
    }

    public record FolderMoveResult(String folderId, String docId) {
    }

    /** 文档房间 WebSocket 握手票据请求：端别必须与登录身份一致。 */
    public record WsTicketRequest(String clientType) {
    }

    public record WsTicketResult(String ticket, long expiresIn) {
    }

    /** COL-07 二期：实时协同票据，role=EDITOR/VIEWER，5 分钟内可复用。 */
    public record RtTicketResult(String ticket, long expiresIn, String role, boolean readonly,
                                 int editorCount, int limit, String reason) {
    }

    /** collab-rt 加载文档：正文为解密后明文，content_format 决定 PLAIN / RICH_JSON 的物化方式。 */
    public record RtDocView(String docId, String title, String content, String contentFormat,
                            int currentVersion) {
    }

    /** collab-rt 防抖写回：正文按文档原格式整体覆盖，标题可选；由 collab-service 重新加密并按 checkpoint 策略生成版本。 */
    public record RtSaveRequest(String content, String contentFormat, String title) {
    }

    public record RtSaveResult(int currentVersion, int bytes) {
    }

    /** collab-rt 活跃会话续期：房间内存在 EDITOR 时定期调用，ttlSeconds 省略时服务端默认 90 秒。 */
    public record RtSessionRequest(Long userId, Integer ttlSeconds) {
    }

    /** collab-rt 加载 Yjs 状态：state 为完整状态 Base64；updates 为 last_seq 之后按 seq 排序的增量。 */
    public record RtStateView(String state, long lastSeq, List<RtStateUpdateView> updates) {
    }

    public record RtStateUpdateView(long seq, String update) {
    }

    /** collab-rt 写回 Yjs 状态：state 必填；update 为本次自上次写回以来的增量，首次可为空。 */
    public record RtStateSaveRequest(String state, String update) {
    }

    public record RtStateSaveResult(long seq, int stateBytes) {
    }

    public record CommentCreateRequest(String content, Long parentId, Map<String, Object> anchor,
                                       List<Long> mentionIds) {
    }

    public record CommentView(long commentId, Long parentId, long authorId, String content, boolean resolved,
                              Instant createdAt) {
    }

    // ---------- 日历 ----------

    public record CalendarCreateRequest(String name, String calType, String color, String visibleScope,
                                        Long deptId) {
    }

    public record CalendarView(String calendarId, String name, String calType, Long ownerId, String color,
                               String visibleScope, String permission, boolean subscribed) {
    }

    public record CalendarShareRequest(Long userId, String permission) {
    }

    public record CalendarShareView(long shareId, String calendarId, long userId, String permission,
                                    boolean subscribed) {
    }

    public record EventCreateRequest(String calendarId, String title, String description, String location,
                                     OffsetDateTime startAt, OffsetDateTime endAt, Boolean allDay, String rrule,
                                     List<Integer> reminderMinutes, List<Long> attendeeIds, Long roomId) {
    }

    public record EventView(String eventId, String calendarId, String title, Instant startAt, Instant endAt,
                            boolean allDay, String status, String meetingId, List<AttendeeView> attendees,
                            String myResponse, boolean organizer, List<Integer> reminderMinutes) {
    }

    public record EventRespondRequest(String response) {
    }

    public record AttendeeView(long attendeeId, String response, boolean organizer) {
    }

    public record EventUpdateRequest(String title, String description, String location, OffsetDateTime startAt,
                                     OffsetDateTime endAt, Boolean allDay) {
    }

    public record FreeBusyRequest(List<Long> userIds, OffsetDateTime startTime, OffsetDateTime endTime) {
    }

    public record BusySlot(Instant start, Instant end, String status) {
    }

    public record FreeBusyView(Map<Long, List<BusySlot>> busy) {
    }

    public record SuggestSlotsRequest(List<Long> userIds, Integer durationMinutes, Integer searchDays) {
    }

    public record SlotView(Instant start, Instant end, int availableCount, int score) {
    }

    public record SlotSuggestion(List<SlotView> slots) {
    }

    // ---------- 会议 ----------

    public record MeetingCreateRequest(String title, OffsetDateTime startAt, OffsetDateTime endAt,
                                       String meetingMode, Long roomId, Boolean externalAllowed, String agenda,
                                       Long deptId, Integer plannedAttendeeCount) {
    }

    public record MeetingEndRequest(OffsetDateTime actualEndAt) {
    }

    public record MeetingStatusHistoryView(long id, String fromStatus, String toStatus, String reason,
                                           long operatorId, OffsetDateTime changedAt) {
    }

    public record MeetingView(String meetingId, String title, long organizerId, Long roomId, Instant startAt,
                              Instant endAt, String meetingMode, String joinCode, String status) {
    }

    public record MeetingDetailView(MeetingView meeting, CheckinStats checkins, MinutesView minutes,
                                    List<ActionView> actions) {
    }

    public record CheckinStats(int checkedIn, List<Long> userIds) {
    }

    public record CheckinRequest(String method, String code) {
    }

    public record CheckinResult(boolean checkedIn, Instant checkinAt) {
    }

    public record MinutesCreateRequest(Long templateId, List<String> topics, List<String> conclusions,
                                       String content, Boolean publish) {
    }

    public record MinutesView(String minutesId, String status, Instant publishedAt, String summary, String content,
                              Instant createdAt) {
    }

    public record InviteView(String meetingId, String title, long organizerId, Instant startAt, Instant endAt,
                             String meetingMode, String status, String response) {
    }

    public record InviteRespondRequest(String response) {
    }

    public record MinutesResult(String minutesId, String status) {
    }

    public record ActionItemRequest(String content, Long assigneeId, OffsetDateTime dueAt) {
    }

    public record ActionCreateRequest(String minutesId, List<ActionItemRequest> actions) {
    }

    public record ActionResult(List<Long> todoIds) {
    }

    public record ActionView(long actionId, String content, Long assigneeId, Instant dueAt, Long todoId,
                             String status) {
    }

    public record RoomCreateRequest(String name, String location, Integer capacity, List<String> equipments,
                                    Long deptId, Boolean bookable) {
    }

    public record RoomView(long roomId, String name, String location, int capacity, List<String> equipments,
                           boolean bookable, String status) {
    }

    public record ReserveRequest(OffsetDateTime startAt, OffsetDateTime endAt, String meetingId) {
    }

    public record ReserveResult(String reservationId, String status) {
    }

    // ---------- OKR ----------

    public record PeriodUpsertRequest(String name, LocalDate startDate, LocalDate endDate, String scorePolicy,
                                      String status) {
    }

    public record PeriodView(String periodId, String name, LocalDate startDate, LocalDate endDate, String status) {
    }

    public record ObjectiveCreateRequest(String periodId, String objType, Long deptId, String title,
                                         String description, String visibility) {
    }

    public record ObjectiveView(String objectiveId, String periodId, long ownerId, String objType, String title,
                                String visibility, String status, List<KrView> keyResults) {
    }

    public record KrCreateRequest(String title, String metricType, BigDecimal targetValue, BigDecimal currentValue,
                                  String confidence) {
    }

    public record KrView(String krId, String title, String metricType, BigDecimal targetValue,
                         BigDecimal currentValue, BigDecimal progress, String confidence) {
    }

    public record AlignRequest(String parentObjectiveId, String alignType, BigDecimal weight) {
    }

    public record AlignResult(long alignmentId) {
    }

    public record ProgressRequest(BigDecimal progress, String confidence, String note) {
    }

    public record ProgressResult(BigDecimal progress, String confidence, Instant reportedAt) {
    }

    public record GraphNode(String id, String title, String objType, Long ownerId) {
    }

    public record GraphEdge(String childId, String parentId, String alignType) {
    }

    public record AlignmentGraph(List<GraphNode> nodes, List<GraphEdge> edges) {
    }

    // ---------- 审批 ----------

    public record TemplateCreateRequest(String code, String name, String category, Map<String, Object> formSchema,
                                        String processKey, Boolean enabled, List<Long> deptScope) {
    }

    public record TemplateView(String templateId, String code, String name, String category, String processKey,
                               boolean enabled, Map<String, Object> formSchema) {
    }

    /** COL-01b：模板编辑。code 不可修改；未传的字段沿用原值。 */
    public record TemplateUpdateRequest(String name, String category, Map<String, Object> formSchema,
                                        String processKey, Boolean enabled, List<Long> deptScope) {
    }

    /** COL-01c：ccUserIds 为抄送人，发起时写入 collab_approval_cc。 */
    public record InstanceCreateRequest(String templateId, Map<String, Object> formData, Long approverId,
                                        String idempotencyKey, List<Long> ccUserIds) {
    }

    public record InstanceView(String instanceId, String instanceNo, String templateId, long initiatorId,
                               Map<String, Object> formData, String status, String currentNode, Instant createdAt,
                               List<TaskView> tasks) {
    }

    public record TaskView(long taskId, String instanceId, String nodeKey, String nodeName, Long assigneeId,
                           String status, String action, Instant handledAt) {
    }

    public record TaskActionRequest(String comment) {
    }

    public record RejectRequest(String comment, String returnTo) {
    }

    public record TransferRequest(Long assigneeId, String reason) {
    }

    public record AddSignRequest(Long assigneeId, String position) {
    }

    public record TaskResult(String taskStatus, String instanceStatus) {
    }

    /** COL-01c：抄送记录（列表按抄送人本人收敛）。 */
    public record CcView(long ccId, String instanceId, String instanceNo, String instanceStatus,
                         long initiatorId, String templateName, Map<String, Object> formData, Instant readAt,
                         Instant createdAt) {
    }

    // ---------- 工作台 ----------

    public record WidgetPlacement(String code, Map<String, Object> position, Map<String, Object> config) {
    }

    public record LayoutSaveRequest(List<WidgetPlacement> widgets) {
    }

    public record LayoutView(String layoutType, List<WidgetPlacement> widgets) {
    }

    public record WidgetCreateRequest(String code, String name, String widgetType, String defaultSize,
                                      Boolean enabled) {
    }

    public record TodoView(long todoId, String sourceType, String sourceId, String title, Instant dueAt,
                           String priority, String status) {
    }

    public record NotificationView(long notificationId, String category, String title, String content,
                                   boolean read, Instant createdAt, String bizType, String bizId) {
    }

    public record NotificationReadResult(long notificationId, boolean read) {
    }

    /** 目标编辑：周期不可改（跨周期调整等于重建），其余字段可改。 */
    public record ObjectiveUpdateRequest(String objType, Long deptId, String title, String description,
                                         String visibility) {
    }

    /** KR 编辑：指标类型与目标/当前值可改，进度仍走进度上报接口。 */
    public record KrUpdateRequest(String title, String metricType, BigDecimal targetValue, BigDecimal currentValue,
                                  String confidence) {
    }

    // ---------- 管理端 ----------

    public record SensitiveWordPolicyRequest(List<String> words, String action, String scope, Boolean enabled) {
    }

    public record SensitiveWordPolicyView(long policyId, int wordCount, String action, String scope,
                                          boolean enabled, List<String> words) {
    }

    public record ConversationAuditView(String convId, String title, String convType, int memberCount,
                                        long msgCount, String status, Instant createdAt, boolean banned) {
    }

    public record ConversationAuditPage(List<ConversationAuditView> records, long total, int page, int size) {
    }

    public record ConversationGovernanceRequest(String reason) {
    }

    public record ConversationGovernanceView(String convId, boolean banned, String reason, Long bannedAt,
                                             Long bannedBy) {
    }

    public record ConversationMemberExport(long memberId, String role, String memberStatus, boolean muted,
                                           Long joinAt) {
    }

    public record ConversationMessageStats(long total, long text, long file, long system, long revoked,
                                           Long firstSentAt, Long lastSentAt) {
    }

    /**
     * 管理端单会话导出：仅元数据与统计，不包含任何消息正文/摘要/密文。
     */
    public record ConversationExportView(String convId, String title, String convType, String status,
                                         boolean banned, String banReason, int memberCount, Long ownerId,
                                         Long createdAt, Long lastMessageAt,
                                         List<ConversationMemberExport> members,
                                         ConversationMessageStats messageStats) {
    }

    public record DocPolicyRequest(Boolean confidentialNoLink, Boolean confidentialNoDownload,
                                   String watermarkTemplate, Integer maxConcurrentEditors) {
    }

    public record DocPolicyView(boolean confidentialNoLink, boolean confidentialNoDownload,
                                String watermarkTemplate, int maxConcurrentEditors) {
    }

    // ---------- ONA ----------

    public record OnaNodeView(long id, String type, String name, Long deptId) {
    }

    public record OnaEdgeView(String source, String target, BigDecimal weight, boolean crossDept) {
    }

    public record OnaSummary(int nodeCount, int edgeCount, BigDecimal density) {
    }

    public record OnaGraphView(List<OnaNodeView> nodes, List<OnaEdgeView> edges, OnaSummary summary) {
    }

    public record OnaMetricView(long nodeId, String nodeType, BigDecimal degreeCentrality, BigDecimal betweenness,
                                BigDecimal closeness, BigDecimal clusteringCoef, BigDecimal structuralHole,
                                boolean keyConnector, BigDecimal crossDeptRatio) {
    }

    public record OnaKeyConnectorView(long nodeId, String nodeType, BigDecimal degreeCentrality,
                                      BigDecimal crossDeptRatio, long connections) {
    }

    public record OnaSnapshotView(String snapshotId, String periodType, String periodKey,
                                  BigDecimal networkDensity, BigDecimal avgDegree, BigDecimal crossDeptRatio,
                                  int keyConnectorCount, int siloCount, Instant generatedAt) {
    }

    public record MeetingEfficiencyView(BigDecimal efficiencyScore, BigDecimal decisionRate,
                                        BigDecimal onTimeRate, BigDecimal actionCompletionRate,
                                        BigDecimal overStaffRate, BigDecimal overTimeRate,
                                        BigDecimal costEstimate, List<String> warnings) {
    }

    public record DeptNetworkNodeView(String deptId, long nodeCount, long internalEdges) {
    }

    public record DeptNetworkLinkView(String sourceDeptId, String targetDeptId, long edgeCount,
                                      BigDecimal weight) {
    }

    public record DeptNetworkView(int deptCount, boolean sampleSufficient, List<DeptNetworkNodeView> departments,
                                  List<DeptNetworkLinkView> links) {
    }

    public record SelfTrendPoint(String periodKey, int degree) {
    }

    public record OnaCollaboratorView(long userId, Long deptId, BigDecimal weight) {
    }

    public record SelfProfileView(int myDegree, BigDecimal myCrossDeptRatio,
                                  List<OnaCollaboratorView> topCollaborators, List<SelfTrendPoint> trend) {
    }

    public record OnaConfigRequest(BigDecimal weightIm, BigDecimal weightDoc, BigDecimal weightMeeting,
                                   BigDecimal weightApproval, BigDecimal weightOkr, Integer anonymityThreshold,
                                   BigDecimal keyConnectorTopRatio, String profileVisibleScope,
                                   BigDecimal costPerPersonHour) {
    }

    public record OnaConfigView(BigDecimal weightIm, BigDecimal weightDoc, BigDecimal weightMeeting,
                                BigDecimal weightApproval, BigDecimal weightOkr, int anonymityThreshold,
                                BigDecimal keyConnectorTopRatio, String profileVisibleScope,
                                BigDecimal costPerPersonHour) {
    }

    // ---------- COL-19 文档图片孤儿识别 ----------

    /** 孤儿图片条目：仅用于报表与人工确认，不触发物理删除。 */
    public record DocImageOrphanView(long imageId, long fileId, String docId, String docTitle, String mime,
                                     long sizeBytes, String status, String createdAt, long ageDays) {
    }

    /** 孤儿识别汇总：宽限期、候选/已扫描文档数、孤儿数量与占用字节数。 */
    public record DocImageOrphanSummaryView(int graceDays, long candidateImages, long scannedDocs,
                                            long orphanImages, long orphanBytes, List<DocImageOrphanView> orphans,
                                            String generatedAt) {
    }

    /** 孤儿标记请求：仅允许 ORPHAN_CONFIRMED（人工确认）与 AVAILABLE（恢复）。 */
    public record DocImageStatusRequest(String status) {
    }
}
