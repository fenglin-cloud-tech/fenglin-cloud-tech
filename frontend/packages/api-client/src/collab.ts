import type { PageResult } from '@fenglin/shared'
import { del, get, post, postForm, put, request } from './http'

/** 云协（Collab）接口。字段全部为后端 SNAKE_CASE 原样返回，雪花 ID 以字符串透传。 */
export type CollabId = string | number

export interface CollabMember {
  member_id: CollabId
  role: string
  mute: boolean
  pinned: boolean
  member_status: string
  join_at?: string
}

export interface CollabConversation {
  conversation_id: CollabId
  conv_type: string
  title: string
  member_count: number
  status: string
  owner_id?: CollabId
  last_message_summary?: string
  last_message_at?: string
  unread_count: number
  pinned: boolean
  mute: boolean
  created_at?: string
}

export interface CollabConversationDetail {
  conversation: CollabConversation
  members: CollabMember[]
}

export interface CollabMessage {
  message_id: CollabId
  conversation_id: CollabId
  sender_id: CollabId
  msg_type: string
  summary?: string
  file_id?: string
  reply_to_id?: CollabId
  seq: number
  revoked: boolean
  sent_at?: string
}

export interface CollabMessagePage {
  records: CollabMessage[]
  next_cursor?: number
}

export type CollabDocContentFormat = 'PLAIN' | 'RICH_JSON'

export interface CollabDoc {
  doc_id: CollabId
  title: string
  doc_type: string
  content_format?: CollabDocContentFormat
  secret_level: string
  current_version: number
  status: string
  owner_id: CollabId
  my_permission: string
  content?: string
  watermark_enabled: boolean
  share_scope: string
  folder_id?: string | null
  folder_name?: string
  updated_at?: string
  /** 正文图片的短期访问令牌：fileId → asset_token（5 分钟）。 */
  image_tokens?: Record<string, string>
}

/** 文档图片上传结果：url 已带 5 分钟 asset_token，可直接用于编辑区预览。 */
export interface CollabDocImage {
  file_id: string
  doc_id: string
  mime: string
  size: number
  width: number
  height: number
  sha256: string
  url: string
}

export interface CollabDocVersion {
  version_no: number
  version_type: string
  editor_id?: CollabId
  created_at?: string
}

export interface CollabCollaborator {
  id: CollabId
  subject_type: string
  subject_id: CollabId
  permission: string
  granted_by?: number
}

export interface CollabComment {
  comment_id: CollabId
  parent_id?: CollabId
  author_id: CollabId
  content: string
  resolved: boolean
  created_at?: string
}

export interface CollabShareLink {
  link_token: string
  url: string
  expire_at?: string
}

export interface CollabCalendar {
  calendar_id: CollabId
  name: string
  cal_type: string
  owner_id?: CollabId
  color?: string
  visible_scope?: string
  permission?: string
  subscribed?: boolean
}

export interface CollabCalendarShare {
  share_id: CollabId
  calendar_id: CollabId
  user_id: CollabId
  permission: string
  subscribed: boolean
}

export interface CollabAttendee {
  attendee_id: CollabId
  response: string
  organizer: boolean
}

export interface CollabEvent {
  event_id: CollabId
  calendar_id: CollabId
  title: string
  start_at: string
  end_at: string
  all_day: boolean
  status: string
  meeting_id?: CollabId
  attendees: CollabAttendee[]
  /** 当前登录用户在该日程上的参会响应（ACCEPTED/DECLINED/TENTATIVE/PENDING）。 */
  my_response?: string
  organizer?: boolean
  reminder_minutes?: number[]
}

export interface CollabBusySlot {
  start: string
  end: string
  status: string
}

export interface CollabFreeBusy {
  busy: Record<string, CollabBusySlot[]>
}

export interface CollabSlotView {
  start: string
  end: string
  available_count: number
  score: number
}

export interface CollabSlotSuggestion {
  slots: CollabSlotView[]
}

export interface CollabMeeting {
  meeting_id: CollabId
  title: string
  organizer_id: CollabId
  room_id?: CollabId
  start_at: string
  end_at: string
  meeting_mode: string
  join_code?: string
  status: string
}

export interface CollabCheckinStats {
  checked_in: number
  user_ids: CollabId[]
}

export interface CollabMinutes {
  minutes_id: CollabId
  status: string
  published_at?: string
  summary?: string
  content?: string
  created_at?: string
}

export interface CollabInvite {
  meeting_id: CollabId
  title: string
  organizer_id: CollabId
  start_at: string
  end_at: string
  meeting_mode: string
  status: string
  response: string
}

export interface CollabActionItem {
  action_id: CollabId
  content: string
  assignee_id?: CollabId
  due_at?: string
  todo_id?: CollabId
  status: string
}

export interface CollabMeetingStatusHistory {
  id: CollabId
  from_status?: string | null
  to_status: string
  reason?: string
  operator_id: CollabId
  changed_at?: string
}

export interface CollabMeetingDetail {
  meeting: CollabMeeting
  checkins?: CollabCheckinStats
  minutes?: CollabMinutes
  actions: CollabActionItem[]
}

export interface CollabRoom {
  room_id: string
  name: string
  location?: string
  capacity: number
  equipments: string[]
  bookable: boolean
  status: string
}

export interface CollabPeriod {
  period_id: CollabId
  name: string
  start_date?: string
  end_date?: string
  status: string
}

export interface CollabKr {
  kr_id: CollabId
  title: string
  metric_type: string
  target_value?: number
  current_value?: number
  progress?: number
  confidence?: string
}

export interface CollabObjective {
  objective_id: CollabId
  period_id: CollabId
  owner_id: CollabId
  obj_type: string
  title: string
  visibility: string
  status: string
  key_results: CollabKr[]
}

export interface CollabApprovalTemplate {
  template_id: CollabId
  code: string
  name: string
  category: string
  process_key?: string
  enabled: boolean
  form_schema?: Record<string, unknown>
}

export interface CollabApprovalTask {
  task_id: CollabId
  instance_id: CollabId
  node_key: string
  node_name: string
  assignee_id?: CollabId
  status: string
  action?: string
  handled_at?: string
}

export interface CollabApprovalInstance {
  instance_id: CollabId
  instance_no: string
  template_id: CollabId
  initiator_id: CollabId
  form_data?: Record<string, unknown>
  status: string
  current_node?: string
  created_at?: string
  tasks: CollabApprovalTask[]
}

/** 管理端会话审计页（后端自定义分页结构）。 */
export interface CollabConversationAudit {
  conv_id: CollabId
  title: string
  conv_type: string
  member_count: number
  msg_count: number
  status: string
  created_at?: string
  banned?: boolean
}

export interface CollabConversationAuditPage {
  records: CollabConversationAudit[]
  total: number
  page: number
  size: number
}

export interface CollabConversationGovernance {
  conv_id: CollabId
  banned: boolean
  reason?: string
  banned_at?: number
  banned_by?: CollabId
}

export interface CollabConversationExport {
  conv_id: CollabId
  title: string
  conv_type: string
  status: string
  banned: boolean
  ban_reason?: string
  member_count: number
  owner_id?: CollabId
  created_at?: number
  last_message_at?: number
  members: { member_id: CollabId; role: string; member_status: string; muted: boolean; join_at?: number }[]
  message_stats: {
    total: number
    text: number
    file: number
    system: number
    revoked: number
    first_sent_at?: number
    last_sent_at?: number
  }
}

export interface CollabSensitiveWordPolicy {
  policy_id: CollabId
  word_count: number
  action: string
  scope: string
  enabled: boolean
  words: string[]
}

export interface CollabDocPolicy {
  confidential_no_link: boolean
  confidential_no_download: boolean
  watermark_template: string
  max_concurrent_editors: number
}

export interface CollabDocFolder {
  folder_id: string
  parent_id?: string | null
  name: string
  sort_no?: number
  doc_count?: number
}

/** 文档房间 WebSocket 不能带 Authorization，先领一次性票据再握手。 */
export interface CollabWsTicket {
  ticket: string
  expires_in: number
}

/** COL-07 二期实时协同票据：5 分钟可复用，role 决定 collab-rt 是否允许写入。 */
export interface CollabRtTicket {
  ticket: string
  expires_in: number
  role: 'EDITOR' | 'VIEWER'
  readonly: boolean
  editor_count: number
  limit: number
  reason?: string
}

/** 文档房间在线成员：同一用户多端/多标签合并为一条。 */
export interface CollabPresenceMember {
  user_id: string
  connections: number
  /** COL-21：后端解析的姓名/昵称，缺失时前端按“用户 ID”回退 */
  display_name?: string
  /** COL-21：头像地址，缺失时前端用首字母回退 */
  avatar_url?: string
}

export interface CollabPresenceFrame {
  type: 'presence_snapshot' | 'presence_update' | 'pong' | 'error'
  doc_id?: string
  members?: CollabPresenceMember[]
  online_count?: number
  self_user_id?: string
  code?: string
  message?: string
  server_time?: string
}

export interface CollabNotification {  notification_id: string
  category: string
  title: string
  content: string
  read: boolean
  created_at?: string
  biz_type?: string
  biz_id?: string
}

export interface CollabTodo {
  todo_id: string
  source_type: string
  source_id?: string
  title: string
  due_at?: string
  priority: string
  status: string
}

/** 「我的审批」列表后端返回 Map，字段以运行时为准。 */
export type CollabApprovalRow = Record<string, unknown>

export const collabApi = {
  im: {
    conversations(params: { keyword?: string; page?: number; size?: number }) {
      return get<PageResult<CollabConversation>>('/api/collab/v1/im/conversations', params)
    },
    myConversations(params: { keyword?: string; page?: number; size?: number } = {}) {
      return get<PageResult<CollabConversation>>('/api/collab/v1/im/conversations/my', params)
    },
    unreadSummary() {
      return get<{
        unread_total?: number
        unread_conversations?: number
        unreadTotal?: number
        unreadConversations?: number
      }>('/api/collab/v1/im/conversations/my/unread-summary')
    },
    createConversation(body: { conv_type: string; title: string; member_ids: CollabId[]; announcement?: string }) {
      return post<CollabConversationDetail>('/api/collab/v1/im/conversations', body)
    },
    conversation(convId: CollabId) {
      return get<CollabConversationDetail>(`/api/collab/v1/im/conversations/${convId}`)
    },
    myConversation(convId: CollabId) {
      return get<CollabConversationDetail>(`/api/collab/v1/im/conversations/${convId}/self`)
    },
    addMembers(convId: CollabId, memberIds: CollabId[]) {
      return post<CollabMember[]>(`/api/collab/v1/im/conversations/${convId}/members`, { member_ids: memberIds })
    },
    removeMember(convId: CollabId, memberId: CollabId) {
      return request<void>(`/api/collab/v1/im/conversations/${convId}/members/${memberId}`, { method: 'DELETE' })
    },
    leave(convId: CollabId) {
      return post<void>(`/api/collab/v1/im/conversations/${convId}/leave`)
    },
    dissolve(convId: CollabId) {
      return post<void>(`/api/collab/v1/im/conversations/${convId}/dissolve`)
    },
    messages(convId: CollabId, params: { cursor?: number; size?: number } = {}) {
      return get<CollabMessagePage>(`/api/collab/v1/im/conversations/${convId}/messages`, params)
    },
    myMessages(convId: CollabId, params: { cursor?: number; size?: number } = {}) {
      return get<CollabMessagePage>(`/api/collab/v1/im/conversations/${convId}/messages/self`, params)
    },
    send(convId: CollabId, body: {
      client_msg_id?: string
      msg_type?: string
      content?: string
      reply_to_id?: CollabId
      mention_ids?: CollabId[]
      file_id?: string
    }) {
      return post<CollabMessage>(`/api/collab/v1/im/conversations/${convId}/messages`, body)
    },
    sendSelf(convId: CollabId, body: {
      client_msg_id?: string
      msg_type?: string
      content?: string
      reply_to_id?: CollabId
      mention_ids?: CollabId[]
      file_id?: string
    }) {
      return post<CollabMessage>(`/api/collab/v1/im/conversations/${convId}/messages/self`, body)
    },
    revoke(messageId: CollabId, reason?: string) {
      return post<void>(`/api/collab/v1/im/messages/${messageId}/revoke`, { reason })
    },
    revokeSelf(messageId: CollabId, reason?: string) {
      return post<void>(`/api/collab/v1/im/messages/${messageId}/revoke/self`, { reason })
    },
    read(messageId: CollabId, conversationId: CollabId) {
      return post<{ conversation_id: CollabId; unread_count: number }>(
        `/api/collab/v1/im/messages/${messageId}/read?conversationId=${encodeURIComponent(String(conversationId))}`,
      )
    },
    readSelf(messageId: CollabId, conversationId: CollabId) {
      return post<{ conversation_id: CollabId; unread_count: number }>(
        `/api/collab/v1/im/messages/${messageId}/read/self?conversationId=${encodeURIComponent(String(conversationId))}`,
      )
    },
    react(messageId: CollabId, emoji: string) {
      return post<void>(`/api/collab/v1/im/messages/${messageId}/reactions`, { emoji })
    },
    search(params: {
      conversationId?: CollabId
      senderId?: CollabId
      msgType?: string
      keyword?: string
      startMs?: number
      endMs?: number
      page?: number
      size?: number
    }) {
      return get<PageResult<CollabMessage>>('/api/collab/v1/im/messages/search', params)
    },
  },

  docs: {
    list(params: { keyword?: string; page?: number; size?: number }) {
      return get<PageResult<CollabDoc>>('/api/collab/v1/docs', params)
    },
    my(params: { keyword?: string; page?: number; size?: number } = {}) {
      return get<PageResult<CollabDoc>>('/api/collab/v1/docs/my', params)
    },
    shared(params: { keyword?: string; page?: number; size?: number } = {}) {
      return get<PageResult<CollabDoc>>('/api/collab/v1/docs/shared', params)
    },
    create(body: { title: string; doc_type?: string; folder_id?: string; secret_level?: string }) {
      return post<CollabDoc>('/api/collab/v1/docs', body)
    },
    detail(docId: CollabId) {
      return get<CollabDoc>(`/api/collab/v1/docs/${docId}`)
    },
    remove(docId: CollabId) {
      return del<void>(`/api/collab/v1/docs/${docId}`)
    },
    restore(docId: CollabId) {
      return post<void>(`/api/collab/v1/docs/${docId}/restore`)
    },
    recycle(params: { keyword?: string; page?: number; size?: number } = {}) {
      return get<PageResult<CollabDoc>>('/api/collab/v1/docs/recycle', params)
    },
    wsTicket(docId: CollabId, clientType: 'ADMIN' | 'PORTAL' = 'PORTAL') {
      return post<CollabWsTicket>(`/api/collab/v1/docs/${docId}/ws-ticket`, { client_type: clientType })
    },
    rtTicket(docId: CollabId, clientType: 'ADMIN' | 'PORTAL' = 'PORTAL') {
      return post<CollabRtTicket>(`/api/collab/v1/docs/${docId}/rt-ticket`, { client_type: clientType })
    },
    update(
      docId: CollabId,
      body: { title?: string; content?: string; version?: number; content_format?: CollabDocContentFormat },
    ) {
      return put<CollabDoc>(`/api/collab/v1/docs/${docId}`, body)
    },
    versions(docId: CollabId, params: { page?: number; size?: number } = {}) {
      return get<PageResult<CollabDocVersion>>(`/api/collab/v1/docs/${docId}/versions`, params)
    },
    createVersion(docId: CollabId, body: { version_type?: string; comment?: string } = {}) {
      return post<{ version_no: number; snapshot_file_id?: string; editor_id?: CollabId }>(
        `/api/collab/v1/docs/${docId}/versions`,
        body,
      )
    },
    rollback(docId: CollabId, versionNo: number) {
      return post<{ current_version: number; rolled_back_from: number }>(
        `/api/collab/v1/docs/${docId}/rollback/${versionNo}`,
      )
    },
    collaborators(docId: CollabId) {
      return get<CollabCollaborator[]>(`/api/collab/v1/docs/${docId}/collaborators`)
    },
    addCollaborator(docId: CollabId, body: { subject_type: string; subject_id: CollabId; permission: string }) {
      return post<CollabCollaborator>(`/api/collab/v1/docs/${docId}/collaborators`, body)
    },
    shareLink(docId: CollabId, body: { expire_days?: number; access_code?: string } = {}) {
      return post<CollabShareLink>(`/api/collab/v1/docs/${docId}/share-link`, body)
    },
    openShared(token: string) {
      return get<CollabDoc>(`/api/collab/v1/docs/shared/${token}`)
    },
    uploadImage(docId: CollabId, file: File) {
      const form = new FormData()
      form.append('file', file)
      return postForm<CollabDocImage>(`/api/collab/v1/docs/${docId}/images`, form)
    },
    comments(docId: CollabId) {
      return get<CollabComment[]>(`/api/collab/v1/docs/${docId}/comments`)
    },
    createComment(docId: CollabId, body: { content: string; parent_id?: CollabId; mention_ids?: CollabId[] }) {
      return post<CollabComment>(`/api/collab/v1/docs/${docId}/comments`, body)
    },
    folders() {
      return get<CollabDocFolder[]>('/api/collab/v1/docs/folders')
    },
    createFolder(body: { name: string; parent_id?: string }) {
      return post<{ folder_id: string; name: string }>('/api/collab/v1/docs/folders', body)
    },
    renameFolder(folderId: string, name: string) {
      return put<{ folder_id: string; name: string }>(`/api/collab/v1/docs/folders/${folderId}`, { name })
    },
    deleteFolder(folderId: string) {
      return del<void>(`/api/collab/v1/docs/folders/${folderId}`)
    },
    moveDocToFolder(folderId: string, docId: CollabId) {
      return post<{ folder_id: string; doc_id: string }>(
        `/api/collab/v1/docs/folders/${folderId}/documents`,
        { doc_id: String(docId) },
      )
    },
    unfileDoc(folderId: string, docId: CollabId) {
      return del<void>(`/api/collab/v1/docs/folders/${folderId}/documents/${docId}`)
    },
  },

  docFolders: {
    list() {
      return get<CollabDocFolder[]>('/api/collab/v1/docs/folders')
    },
  },

  calendar: {
    calendars() {
      return get<CollabCalendar[]>('/api/collab/v1/calendars')
    },
    createCalendar(body: { name: string; cal_type: string; color?: string; visible_scope?: string; dept_id?: CollabId }) {
      return post<CollabCalendar>('/api/collab/v1/calendars', body)
    },
    shares(calendarId: CollabId) {
      return get<CollabCalendarShare[]>(`/api/collab/v1/calendars/${calendarId}/shares`)
    },
    shareCalendar(calendarId: CollabId, body: { user_id: CollabId; permission?: 'READ' | 'WRITE' }) {
      return post<CollabCalendarShare>(`/api/collab/v1/calendars/${calendarId}/shares`, body)
    },
    unshareCalendar(calendarId: CollabId, userId: CollabId) {
      return del<void>(`/api/collab/v1/calendars/${calendarId}/shares/${userId}`)
    },
    subscribeCalendar(calendarId: CollabId) {
      return post<CollabCalendarShare>(`/api/collab/v1/calendars/${calendarId}/subscribe`)
    },
    unsubscribeCalendar(calendarId: CollabId) {
      return del<void>(`/api/collab/v1/calendars/${calendarId}/subscribe`)
    },
    events(params: { startTime: string; endTime: string; calendarId?: CollabId }) {
      return get<CollabEvent[]>('/api/collab/v1/events', params)
    },
    myEvents(params: { startTime: string; endTime: string; invitedOnly?: boolean }) {
      return get<CollabEvent[]>('/api/collab/v1/events/my', params)
    },
    respondEvent(eventId: CollabId, response: 'ACCEPTED' | 'DECLINED' | 'TENTATIVE') {
      return post<CollabEvent>(`/api/collab/v1/events/${eventId}/respond`, { response })
    },
    createEvent(body: {
      calendar_id: CollabId
      title: string
      description?: string
      location?: string
      start_at: string
      end_at: string
      all_day?: boolean
      rrule?: string
      reminder_minutes?: number[]
      attendee_ids?: CollabId[]
      room_id?: string
    }) {
      return post<CollabEvent>('/api/collab/v1/events', body)
    },
    event(eventId: CollabId) {
      return get<CollabEvent>(`/api/collab/v1/events/${eventId}`)
    },
    updateEvent(eventId: CollabId, body: {
      title?: string
      description?: string
      location?: string
      start_at?: string
      end_at?: string
      all_day?: boolean
    }) {
      return put<CollabEvent>(`/api/collab/v1/events/${eventId}`, body)
    },
    cancelEvent(eventId: CollabId) {
      return post<void>(`/api/collab/v1/events/${eventId}/cancel`)
    },
    freeBusy(body: { user_ids: CollabId[]; start_time?: string; end_time?: string }) {
      return post<CollabFreeBusy>('/api/collab/v1/events/free-busy', body)
    },
    suggestSlots(body: { user_ids?: CollabId[]; duration_minutes?: number; search_days?: number } = {}) {
      return post<CollabSlotSuggestion>('/api/collab/v1/events/suggest-slots', body)
    },
  },

  meetings: {
    list(params: {
      page?: number
      size?: number
      status?: string
      from?: string
      to?: string
      invitedOnly?: boolean
    } = {}) {
      return get<PageResult<CollabMeeting>>('/api/collab/v1/meetings', params)
    },
    invites(params: { response?: string; page?: number; size?: number } = {}) {
      return get<PageResult<CollabInvite>>('/api/collab/v1/meetings/invites', params)
    },
    respondInvite(meetingId: CollabId, response: 'ACCEPTED' | 'DECLINED' | 'TENTATIVE') {
      return post<CollabInvite>(`/api/collab/v1/meetings/${meetingId}/invites/respond`, { response })
    },
    minutesHistory(meetingId: CollabId) {
      return get<CollabMinutes[]>(`/api/collab/v1/meetings/${meetingId}/minutes`)
    },
    statusHistory(meetingId: CollabId) {
      return get<CollabMeetingStatusHistory[]>(`/api/collab/v1/meetings/${meetingId}/status-history`)
    },
    create(body: {
      title: string
      start_at: string
      end_at: string
      meeting_mode?: string
      room_id?: string
      external_allowed?: boolean
      agenda?: string
    }) {
      return post<CollabMeeting>('/api/collab/v1/meetings', body)
    },
    detail(meetingId: CollabId) {
      return get<CollabMeetingDetail>(`/api/collab/v1/meetings/${meetingId}`)
    },
    checkin(meetingId: CollabId, body: { method?: string; code?: string } = {}) {
      return post<{ checked_in: boolean; checkin_at?: string }>(`/api/collab/v1/meetings/${meetingId}/checkin`, body)
    },
    saveMinutes(meetingId: CollabId, body: {
      template_id?: CollabId
      topics?: string[]
      conclusions?: string[]
      content?: string
      publish?: boolean
    }) {
      return post<{ minutes_id: CollabId; status: string }>(`/api/collab/v1/meetings/${meetingId}/minutes`, body)
    },
    addActions(meetingId: CollabId, body: {
      minutes_id?: CollabId
      actions: Array<{ content: string; assignee_id?: CollabId; due_at?: string }>
    }) {
      return post<{ todo_ids: CollabId[] }>(`/api/collab/v1/meetings/${meetingId}/actions`, body)
    },
    cancel(meetingId: CollabId) {
      return post<void>(`/api/collab/v1/meetings/${meetingId}/cancel`)
    },
    rooms(params: { bookable?: boolean } = {}) {
      return get<CollabRoom[]>('/api/collab/v1/meeting-rooms', params)
    },
    searchRooms(params: {
      bookable?: boolean
      capacityMin?: number
      equipment?: string
      page?: number
      size?: number
    } = {}) {
      return get<PageResult<CollabRoom>>('/api/collab/v1/meeting-rooms/search', params)
    },
    availableRooms(params: { startTime: string; endTime: string }) {
      return get<CollabRoom[]>('/api/collab/v1/meeting-rooms/available', params)
    },
    reserve(roomId: CollabId, body: { start_at: string; end_at: string; meeting_id?: CollabId }) {
      return post<{ reservation_id: string; status: string }>(
        `/api/collab/v1/meeting-rooms/${roomId}/reserve`,
        body,
      )
    },
  },

  okr: {
    periods() {
      return get<CollabPeriod[]>('/api/collab/v1/okr/periods')
    },
    myPeriods() {
      return get<CollabPeriod[]>('/api/collab/v1/okr/periods/my')
    },
    closePeriod(periodId: CollabId) {
      return post<void>(`/api/collab/v1/okr/periods/${periodId}/close`)
    },
    reopenPeriod(periodId: CollabId) {
      return post<CollabPeriod>(`/api/collab/v1/okr/periods/${periodId}/reopen`)
    },
    summary(params: { ownerId?: CollabId } = {}) {
      return get<Array<Record<string, unknown>>>(`/api/collab/v1/okr/summary`, params)
    },
    deptTree() {
      return get<{ degraded: boolean; reason?: string | null; departments: Array<Record<string, unknown>> }>(
        '/api/collab/v1/okr/dept-tree',
      )
    },
    updateObjective(objectiveId: CollabId, body: {
      obj_type?: string
      dept_id?: CollabId
      title: string
      description?: string
      visibility?: string
    }) {
      return put<CollabObjective>(`/api/collab/v1/okr/objectives/${objectiveId}`, body)
    },
    deleteObjective(objectiveId: CollabId) {
      return del<void>(`/api/collab/v1/okr/objectives/${objectiveId}`)
    },
    updateKr(krId: CollabId, body: {
      title: string
      metric_type?: string
      target_value?: number
      current_value?: number
      confidence?: string
    }) {
      return put<CollabKr>(`/api/collab/v1/okr/key-results/${krId}`, body)
    },
    deleteKr(krId: CollabId) {
      return del<void>(`/api/collab/v1/okr/key-results/${krId}`)
    },
    objectives(params: { periodId?: CollabId; ownerId?: CollabId; deptId?: CollabId } = {}) {
      return get<CollabObjective[]>('/api/collab/v1/okr/objectives', params)
    },
    myObjectives(params: { periodId?: CollabId } = {}) {
      return get<CollabObjective[]>('/api/collab/v1/okr/objectives/my', params)
    },
    createObjective(body: {
      period_id: CollabId
      obj_type: string
      dept_id?: CollabId
      title: string
      description?: string
      visibility?: string
    }) {
      return post<CollabObjective>('/api/collab/v1/okr/objectives', body)
    },
    createKr(objectiveId: CollabId, body: {
      title: string
      metric_type: string
      target_value?: number
      current_value?: number
      confidence?: string
    }) {
      return post<CollabKr>(`/api/collab/v1/okr/objectives/${objectiveId}/key-results`, body)
    },
    createKrSelf(objectiveId: CollabId, body: {
      title: string
      metric_type: string
      target_value?: number
      current_value?: number
      confidence?: string
    }) {
      return post<CollabKr>(`/api/collab/v1/okr/objectives/${objectiveId}/key-results/self`, body)
    },
    align(objectiveId: CollabId, body: { parent_objective_id: CollabId; align_type?: string; weight?: number }) {
      return post<{ alignment_id: CollabId }>(`/api/collab/v1/okr/objectives/${objectiveId}/align`, body)
    },
    progress(krId: CollabId, body: { progress: number; confidence?: string; note?: string }) {
      return post<{ progress: number; confidence?: string; reported_at?: string }>(
        `/api/collab/v1/okr/key-results/${krId}/progress`,
        body,
      )
    },
    alignmentGraph(params: { periodId?: CollabId } = {}) {
      return get<{
        nodes: Array<{ id: string; title: string; obj_type: string; owner_id?: CollabId }>
        edges: Array<{ child_id: string; parent_id: string; align_type: string }>
      }>('/api/collab/v1/okr/alignment-graph', params)
    },
  },

  approvals: {
    templates() {
      return get<CollabApprovalTemplate[]>('/api/collab/v1/approvals/templates')
    },
    submit(body: {
      template_id: CollabId
      form_data?: Record<string, unknown>
      approver_id?: CollabId
      idempotency_key?: string
      cc_user_ids?: CollabId[]
    }) {
      return post<CollabApprovalInstance>('/api/collab/v1/approvals/instances', body)
    },
    instance(instanceId: CollabId) {
      return get<CollabApprovalInstance>(`/api/collab/v1/approvals/instances/${instanceId}`)
    },
    cancel(instanceId: CollabId) {
      return post<void>(`/api/collab/v1/approvals/instances/${instanceId}/cancel`)
    },
    myInstances(params: { page?: number; size?: number } = {}) {
      return get<CollabApprovalRow[]>('/api/collab/v1/approvals/instances/my', params)
    },
    myTasks() {
      return get<CollabApprovalRow[]>('/api/collab/v1/approvals/tasks/my')
    },
    doneTasks(params: { action?: string; page?: number; size?: number } = {}) {
      return get<PageResult<CollabApprovalRow & { comment?: string }>>(
        '/api/collab/v1/approvals/tasks/done',
        params,
      )
    },
    approve(taskId: string | number, comment?: string) {
      return post<{ task_status: string; instance_status: string }>(
        `/api/collab/v1/approvals/tasks/${taskId}/approve`,
        { comment },
      )
    },
    reject(taskId: string | number, comment?: string) {
      return post<{ task_status: string; instance_status: string }>(
        `/api/collab/v1/approvals/tasks/${taskId}/reject`,
        { comment },
      )
    },
    transfer(taskId: string | number, body: { assignee_id: CollabId; reason?: string }) {
      return post<void>(`/api/collab/v1/approvals/tasks/${taskId}/transfer`, body)
    },
    addSign(taskId: string | number, body: { assignee_id: CollabId; position?: string }) {
      return post<void>(`/api/collab/v1/approvals/tasks/${taskId}/add-sign`, body)
    },
    myCc(params: { page?: number; size?: number } = {}) {
      return get<PageResult<CollabApprovalRow>>('/api/collab/v1/approvals/cc/my', params)
    },
    readCc(ccId: string | number) {
      return post<void>(`/api/collab/v1/approvals/cc/${ccId}/read`)
    },
  },

  workbench: {
    todos(params: { status?: string; page?: number; size?: number } = {}) {
      return get<PageResult<CollabTodo>>('/api/collab/v1/workbench/todos', params)
    },
    completeTodo(todoId: string | number) {
      return post<void>(`/api/collab/v1/workbench/todos/${todoId}/done`)
    },
    notifications(params: { unreadOnly?: boolean; page?: number; size?: number } = {}) {
      return get<PageResult<CollabNotification>>('/api/collab/v1/notifications', params)
    },
    readNotification(notificationId: string | number) {
      return post<{ notification_id: string; read: boolean }>(
        `/api/collab/v1/notifications/${notificationId}/read`,
      )
    },
    readAllNotifications() {
      return post<{ updated: number }>('/api/collab/v1/notifications/read-all')
    },
    deleteNotification(notificationId: string | number) {
      return del<void>(`/api/collab/v1/notifications/${notificationId}`)
    },
    batchDeleteNotifications(ids: Array<string | number>) {
      return post<{ deleted: number }>('/api/collab/v1/notifications/batch-delete', { ids })
    },
    unreadCount() {
      return get<{ unread: number }>('/api/collab/v1/notifications/unread-count')
    },
  },

  admin: {
    auditConversations(params: {
      keyword?: string
      startTime?: number
      endTime?: number
      page?: number
      size?: number
    } = {}) {
      return get<CollabConversationAuditPage>('/api/collab/v1/admin/im/audit/conversations', params)
    },
    exportConversation(conversationId: CollabId) {
      return get<CollabConversationExport>(`/api/collab/v1/admin/im/conversations/${conversationId}/export`)
    },
    banConversation(conversationId: CollabId, body: { reason?: string } = {}) {
      return post<CollabConversationGovernance>(
        `/api/collab/v1/admin/im/conversations/${conversationId}/ban`,
        body,
      )
    },
    unbanConversation(conversationId: CollabId) {
      return post<CollabConversationGovernance>(
        `/api/collab/v1/admin/im/conversations/${conversationId}/unban`,
      )
    },
    sensitiveWords() {
      return get<CollabSensitiveWordPolicy>('/api/collab/v1/admin/im/sensitive-words')
    },
    saveSensitiveWords(body: { words: string[]; action: string; scope?: string; enabled?: boolean }) {
      return post<CollabSensitiveWordPolicy>('/api/collab/v1/admin/im/sensitive-words', body)
    },
    docPolicy() {
      return get<CollabDocPolicy>('/api/collab/v1/admin/docs/policy')
    },
    saveDocPolicy(body: {
      confidential_no_link?: boolean
      confidential_no_download?: boolean
      watermark_template?: string
      max_concurrent_editors?: number
    }) {
      return put<CollabDocPolicy>('/api/collab/v1/admin/docs/policy', body)
    },
    createPublicCalendar(body: {
      name: string
      cal_type: string
      color?: string
      visible_scope?: string
      dept_id?: CollabId
    }) {
      return post<CollabCalendar>('/api/collab/v1/admin/calendars', body)
    },
    createMeetingRoom(body: {
      name: string
      location?: string
      capacity?: number
      equipments?: string[]
      dept_id?: CollabId
      bookable?: boolean
    }) {
      return post<CollabRoom>('/api/collab/v1/admin/meeting-rooms', body)
    },
    upsertPeriod(body: {
      name: string
      start_date?: string
      end_date?: string
      score_policy?: string
      status?: string
    }) {
      return put<CollabPeriod>('/api/collab/v1/admin/okr/periods', body)
    },
    createApprovalTemplate(body: {
      code: string
      name: string
      category?: string
      form_schema?: Record<string, unknown>
      process_key?: string
      enabled?: boolean
      dept_scope?: number[]
    }) {
      return post<CollabApprovalTemplate>('/api/collab/v1/admin/approvals/templates', body)
    },
    listApprovalTemplates() {
      return get<CollabApprovalTemplate[]>('/api/collab/v1/admin/approvals/templates')
    },
    updateApprovalTemplate(templateId: CollabId, body: {
      name?: string
      category?: string
      form_schema?: Record<string, unknown>
      process_key?: string
      enabled?: boolean
      dept_scope?: number[]
    }) {
      return put<CollabApprovalTemplate>(`/api/collab/v1/admin/approvals/templates/${templateId}`, body)
    },
    setApprovalTemplateEnabled(templateId: CollabId, enabled: boolean) {
      return post<CollabApprovalTemplate>(
        `/api/collab/v1/admin/approvals/templates/${templateId}/enabled?enabled=${enabled ? 'true' : 'false'}`,
      )
    },
    deleteApprovalTemplate(templateId: CollabId) {
      return request<void>(`/api/collab/v1/admin/approvals/templates/${templateId}`, { method: 'DELETE' })
    },
  },
}
