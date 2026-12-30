// 协同办公接口客户端：默认演示数据，显式开关切换真实接口 /api/oac/**
// - 环境变量 VITE_OAC_MOCK=0/1
// - URL ?oacMock=0/1（兼容 ?mock=0/1）
// - 界面右上角开关写入 localStorage fl.oac.mock
// - 未显式指定时：工作台嵌入且已有登录态走真实接口，独立预览无令牌走演示数据
//
// 契约对齐：ecosystem/contracts/openapi/oac.yaml 由后端维护，本客户端只消费其已发布接口，
// 真实模式下的路径、查询参数与出参适配全部收敛在本文件：
//   GET    /api/oac/overview                    由公告/任务/会议/日程/文档聚合而来（契约无该接口）
//   GET    /api/oac/announcement-categories
//   GET    /api/oac/announcements?keyword&status&categoryId&page&size
//   GET    /api/oac/announcements/{announcementId}
//   POST   /api/oac/announcements               新建草稿
//   POST   /api/oac/announcements/{announcementId}/publish
//   POST   /api/oac/announcements/{announcementId}/withdraw
//   POST   /api/oac/announcements/{announcementId}/read
//   GET    /api/oac/announcements/{announcementId}/receipts
//   GET    /api/oac/document-folders
//   GET    /api/oac/documents?folderId&visibility&keyword&page&size
//   GET    /api/oac/documents/{documentId}
//   POST   /api/oac/documents
//   PUT    /api/oac/documents/{documentId}       内容变更即产生新版本
//   GET    /api/oac/documents/{documentId}/versions
//   GET    /api/oac/meeting-rooms
//   GET    /api/oac/meetings?from&to&page&size
//   GET    /api/oac/meetings/{meetingId}
//   POST   /api/oac/meetings
//   GET    /api/oac/meetings/{meetingId}/minutes
//   PUT    /api/oac/meetings/{meetingId}/minutes
//   GET    /api/oac/schedules?scope&from&to
//   POST   /api/oac/schedules
//   GET    /api/oac/tasks?scope&status&keyword&taskType&page&size
//   GET    /api/oac/tasks/{taskId}
//   POST   /api/oac/tasks
//   PUT    /api/oac/tasks/{taskId}               状态流转按 TASK_ACTIONS 换算为 status
//   POST   /api/oac/tasks/{taskId}/comments
//
// 档案管理与知识库：真实模式严格对齐 ecosystem/contracts/openapi/oac.yaml 已发布的档案与知识接口，
// 路径、查询参数与出参适配集中在 src/adapters/archive.js 与 src/adapters/knowledge.js。
//   /api/oac/archive-**. 档案分类、案卷与卷内文件、保管期限到期状态、借阅审批归还、版本与访问日志
//   /api/oac/knowledge-**. 知识空间与分类、文章与版本、评论、附件元数据、发布与审核
// 行政服务：真实模式严格对齐 ecosystem/contracts/openapi/oac.yaml 已发布的 /api/oac/admin/**，
// 路径、请求体与出参适配集中收敛在 src/adapters/admin.js（演示模式仍走 mock transport 既有路径）。
//   /api/oac/admin/vehicles、vehicle-requests、visitors、access-passes、supply-items、supply-requests、
//   meal-menus、meal-orders、meal-subsidies、dorm-rooms、dorm-assignments、expenses、expense-claims、
//   service-catalogs、tickets
import { mockTransport } from './mock/transport'
import { TASK_ACTIONS } from './constants'
import { createAdminApi } from './adapters/admin'
import { createArchiveApi } from './adapters/archive'
import { createKnowledgeApi } from './adapters/knowledge'
import { localIso, toParagraphs } from './adapters/shared'

// URL 版本化：对外统一使用 /api/v1 前缀；网关与服务端保留 /api 兼容别名，存量调用不受影响
function withApiVersion(path) {
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/v1/')) {
    return path
  }
  return `/api/v1${path.slice(4)}`
}

const BASE = import.meta.env.VITE_API_BASE || ''
const MOCK_STORAGE_KEY = 'fl.oac.mock'

export function isMockEnabled(hasToken = false) {
  const env = import.meta.env.VITE_OAC_MOCK
  if (env === '0' || env === 'false') {
    return false
  }
  if (env === '1' || env === 'true') {
    return true
  }
  if (typeof window === 'undefined') {
    return true
  }
  try {
    const search = new URLSearchParams(window.location.search)
    const flag = search.get('oacMock') ?? search.get('mock')
    if (flag === '0' || flag === 'false') {
      return false
    }
    if (flag === '1' || flag === 'true') {
      return true
    }
    const stored = window.localStorage.getItem(MOCK_STORAGE_KEY)
    if (stored === '0') {
      return false
    }
    if (stored === '1') {
      return true
    }
  } catch {
    return true
  }
  return !hasToken
}

export function persistMockEnabled(enabled) {
  try {
    window.localStorage.setItem(MOCK_STORAGE_KEY, enabled ? '1' : '0')
  } catch {
    // 隐私模式下忽略
  }
}

function withQuery(path, params = {}) {
  const search = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') {
      search.append(key, value)
    }
  })
  const text = search.toString()
  return text ? `${path}?${text}` : path
}

function unwrap(payload) {
  if (payload && typeof payload === 'object' && 'data' in payload) {
    return payload.data
  }
  return payload
}

// ---------------------------------------------------------------- 真实接口适配
// 后端时间为 UTC ISO-8601，界面统一按本地时区展示与比较，故在此统一转成本地日期时间文本
function todayISO() {
  const now = new Date()
  const pad = item => String(item).padStart(2, '0')
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
}

function mapAttachment(file) {
  return {
    id: file.id,
    name: file.fileName,
    size: file.fileSize,
    url: file.fileUrl,
    contentType: file.contentType,
    uploadedAt: localIso(file.uploadedAt)
  }
}

function mapAnnouncement(item, categoryCodes) {
  return {
    id: item.id,
    title: item.title,
    summary: item.summary || '',
    // 后端以 categoryId 关联分类，界面按 code 展示与筛选
    category: categoryCodes[item.categoryId] || '',
    categoryName: item.categoryName || '',
    department: item.categoryName || '',
    status: item.status,
    priority: 'NORMAL',
    author: item.publisherName || '',
    publishedAt: localIso(item.publishedAt),
    updatedAt: localIso(item.updatedAt || item.publishedAt),
    pinned: Boolean(item.pinned),
    isRead: Boolean(item.readByCurrentUser),
    readCount: item.readCount || 0,
    // 契约未提供应读人数，界面按“已读 N 人”展示
    totalCount: null,
    audience: '全体员工',
    body: toParagraphs(item.content),
    content: item.content || '',
    attachments: (item.attachments || []).map(mapAttachment),
    receipts: []
  }
}

function mapFolder(folder) {
  return {
    id: folder.id,
    parentId: folder.parentId,
    name: folder.name,
    path: folder.path,
    count: folder.documentCount || 0
  }
}

function mapDocument(item) {
  return {
    id: item.id,
    folderId: item.folderId,
    folderName: item.folderName || '',
    name: item.title,
    title: item.title,
    summary: item.summary || '',
    version: `v${item.currentVersion || 1}`,
    currentVersion: item.currentVersion || 1,
    type: 'DOC',
    size: 0,
    ownerId: item.ownerId,
    owner: item.ownerName || '',
    department: item.departmentId || '',
    permission: item.visibility,
    status: item.status,
    content: item.content || '',
    changeNote: item.changeNote || '',
    updatedAt: localIso(item.updatedAt),
    createdAt: localIso(item.createdAt),
    tags: [],
    versions: [],
    attachments: (item.attachments || []).map(mapAttachment)
  }
}

function mapVersion(version, currentVersion) {
  return {
    version: `v${version.versionNo}`,
    versionNo: version.versionNo,
    size: 0,
    author: version.createdByName || version.createdBy || '',
    note: version.changeNote || '',
    createdAt: localIso(version.createdAt),
    current: version.versionNo === currentVersion
  }
}

function mapMeetingRoom(room) {
  return {
    id: room.id,
    code: room.code,
    name: room.name,
    capacity: room.capacity,
    floor: room.location || '',
    location: room.location || '',
    equipment: room.equipment || '',
    status: room.status
  }
}

function mapMeeting(item, minutes) {
  return {
    id: item.id,
    title: item.title,
    roomId: item.roomId,
    room: item.roomName || '',
    organizerId: item.organizerId,
    organizer: item.organizerName || '',
    startAt: localIso(item.startTime),
    endAt: localIso(item.endTime),
    status: item.status,
    type: '会议',
    agenda: toParagraphs(item.agenda),
    reminderMinutes: item.reminderMinutes || 0,
    participants: (item.participants || []).map(person => ({
      id: person.userId,
      name: person.userName,
      role: person.role === 'ORGANIZER' ? '主持人' : '参会人',
      // 参会人回执枚举与契约一致：INVITED / ACCEPTED / DECLINED
      rsvp: person.attendanceStatus
    })),
    minutes: minutes ? minutes.content || '' : '',
    minutesUpdatedAt: minutes ? localIso(minutes.updatedAt) : '',
    createdAt: localIso(item.createdAt),
    updatedAt: localIso(item.updatedAt)
  }
}

function mapSchedule(item) {
  return {
    id: item.id,
    ownerId: item.ownerId,
    owner: item.ownerName || '',
    department: item.departmentId || '',
    title: item.title,
    // 契约日程仅区分团队/个人，界面据此落到具体日程类型
    type: item.scheduleType === 'TEAM' ? 'MEETING' : 'PERSONAL',
    startAt: localIso(item.startTime),
    endAt: localIso(item.endTime),
    location: item.location || '',
    description: item.description || '',
    visibility: item.scheduleType
  }
}

function mapTask(item) {
  return {
    id: item.id,
    code: `OAC-${String(item.id).replace(/^task_/, '').toUpperCase()}`,
    title: item.title,
    description: item.description || '',
    status: item.status,
    taskType: item.taskType,
    priority: item.priority,
    ownerId: item.assigneeId,
    owner: item.assigneeName || '',
    creatorId: item.creatorId,
    creator: item.creatorName || '',
    department: item.departmentId || '',
    collaborators: [],
    tags: [],
    dueAt: item.dueDate || '',
    completedAt: localIso(item.completedAt),
    progress: item.status === 'DONE' ? 100 : item.status === 'REVIEW' ? 90
      : item.status === 'IN_PROGRESS' ? 50 : 0,
    commentCount: item.commentCount || 0,
    createdAt: localIso(item.createdAt),
    updatedAt: localIso(item.updatedAt),
    comments: (item.comments || []).map(comment => ({
      id: comment.id,
      author: comment.authorName || comment.authorId || '',
      at: localIso(comment.createdAt),
      content: comment.content
    }))
  }
}

export function createApi({ token, apiBase = BASE, mock = isMockEnabled(), transport } = {}) {
  const mockLayer = mock ? transport || mockTransport : null

  async function request(path, { method = 'GET', body } = {}) {
    if (mockLayer) {
      return mockLayer.handle(path, { method, body })
    }
    const headers = { 'Content-Type': 'application/json' }
    if (token) {
      headers.Authorization = `Bearer ${token}`
    }
    const response = await fetch(`${apiBase}${withApiVersion(path)}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body)
    })
    const raw = await response.text()
    let payload = null
    try {
      payload = raw ? JSON.parse(raw) : null
    } catch {
      payload = null
    }
    if (!response.ok) {
      const error = new Error(payload?.message || `请求失败（HTTP ${response.status}）`)
      error.code = payload?.code
      error.status = response.status
      throw error
    }
    if (payload === null && raw) {
      const error = new Error('协同办公接口返回非 JSON 数据，请确认网关与 /api/oac 服务已就绪')
      error.status = response.status
      error.code = 'FL_API_BAD_PAYLOAD'
      throw error
    }
    return unwrap(payload)
  }

  let categoryPromise = null

  function categories() {
    if (!categoryPromise) {
      categoryPromise = request('/api/oac/announcement-categories')
        .then(list => list || [])
        .catch(() => [])
    }
    return categoryPromise
  }

  async function categoryCodes() {
    const map = {}
    ;(await categories()).forEach(item => {
      map[item.id] = item.code
    })
    return map
  }

  async function categoryIdOf(code) {
    if (!code || code === 'ALL') {
      return undefined
    }
    const matched = (await categories()).find(item => item.code === code)
    return matched ? matched.id : undefined
  }

  async function announcementDetail(id) {
    const codes = await categoryCodes()
    const [detail, receipts] = await Promise.all([
      request(`/api/oac/announcements/${id}`),
      // 回执明细需要 oac:announcement:write，只读用户降级为空列表
      request(`/api/oac/announcements/${id}/receipts`).catch(() => [])
    ])
    const mapped = mapAnnouncement(detail, codes)
    mapped.receipts = (receipts || []).map(record => ({
      userId: record.userId,
      name: record.userName,
      department: '',
      readAt: localIso(record.readAt),
      channel: '工作台'
    }))
    return mapped
  }

  async function documentDetail(id) {
    const [detail, versions] = await Promise.all([
      request(`/api/oac/documents/${id}`),
      request(`/api/oac/documents/${id}/versions`).catch(() => [])
    ])
    const mapped = mapDocument(detail)
    mapped.versions = (versions || []).map(version =>
      mapVersion(version, mapped.currentVersion))
    return mapped
  }

  async function meetingDetail(id) {
    const [detail, minutes] = await Promise.all([
      request(`/api/oac/meetings/${id}`),
      request(`/api/oac/meetings/${id}/minutes`).catch(() => null)
    ])
    return mapMeeting(detail, minutes)
  }

  const archiveApi = createArchiveApi({ request, withQuery, mock: Boolean(mockLayer) })
  const knowledgeApi = createKnowledgeApi({ request, withQuery, mock: Boolean(mockLayer) })
  const adminApi = createAdminApi({ request, withQuery, mock: Boolean(mockLayer) })

  return {
    mock: Boolean(mockLayer),
    ...archiveApi,
    ...knowledgeApi,
    ...adminApi,

    overview: async () => {
      if (mockLayer) {
        return request('/api/oac/overview')
      }
      const day = todayISO()
      const codes = await categoryCodes()
      const [announcementPage, taskPage, meetingPage, documentPage, scheduleList] =
        await Promise.all([
          request(withQuery('/api/oac/announcements',
            { status: 'PUBLISHED', page: 1, size: 100 })),
          request(withQuery('/api/oac/tasks', { page: 1, size: 100 })),
          request(withQuery('/api/oac/meetings', { from: day, to: day, page: 1, size: 100 })),
          request(withQuery('/api/oac/documents', { page: 1, size: 1 })),
          request(withQuery('/api/oac/schedules', { scope: 'PERSONAL', from: day, to: day }))
        ])
      const announcements = (announcementPage.items || []).map(item =>
        mapAnnouncement(item, codes))
      const tasks = (taskPage.items || []).map(mapTask)
      const meetings = (meetingPage.items || []).map(item => mapMeeting(item, null))
      const todos = tasks
        .filter(task => task.status === 'TODO')
        .map(task => ({
          id: `todo_${task.id}`,
          type: 'TASK',
          title: task.title,
          dueAt: task.dueAt,
          priority: task.priority,
          status: 'PENDING',
          relatedId: task.id
        }))
      return {
        stats: {
          unreadAnnouncements: announcements.filter(item => !item.isRead).length,
          pendingTodos: todos.length,
          todayMeetings: meetings.filter(item => item.status !== 'CANCELLED').length,
          activeTasks: tasks.filter(task =>
            task.status === 'IN_PROGRESS' || task.status === 'REVIEW').length,
          documents: documentPage.total || 0
        },
        announcements: announcements.slice(0, 4),
        todos: todos.slice(0, 5),
        meetings,
        tasks: tasks
          .filter(task => task.status !== 'DONE' && task.status !== 'CANCELLED')
          .slice(0, 4),
        schedule: (scheduleList || []).map(mapSchedule)
      }
    },

    announcements: async (params = {}) => {
      if (mockLayer) {
        return request(withQuery('/api/oac/announcements', params))
      }
      const codes = await categoryCodes()
      const categoryId = await categoryIdOf(params.category)
      const page = await request(withQuery('/api/oac/announcements', {
        keyword: params.keyword,
        status: params.status === 'ALL' ? undefined : params.status,
        categoryId,
        page: params.page,
        size: params.size
      }))
      return {
        items: (page.items || []).map(item => mapAnnouncement(item, codes)),
        total: page.total || 0,
        page: page.page || 1,
        size: page.size || 20
      }
    },
    announcement: async id => (mockLayer
      ? request(`/api/oac/announcements/${id}`)
      : announcementDetail(id)),
    createAnnouncement: async body => {
      if (mockLayer) {
        return request('/api/oac/announcements', { method: 'POST', body })
      }
      const created = await request('/api/oac/announcements', {
        method: 'POST',
        body: {
          categoryId: await categoryIdOf(body.category),
          title: body.title,
          summary: body.summary,
          content: body.content,
          pinned: Boolean(body.pinned)
        }
      })
      if (body.publish !== false) {
        await request(`/api/oac/announcements/${created.id}/publish`, { method: 'POST' })
      }
      return announcementDetail(created.id)
    },
    withdrawAnnouncement: async id => {
      if (mockLayer) {
        return request(`/api/oac/announcements/${id}/withdraw`, { method: 'POST' })
      }
      await request(`/api/oac/announcements/${id}/withdraw`, { method: 'POST', body: {} })
      return announcementDetail(id)
    },
    markAnnouncementRead: async id => {
      if (mockLayer) {
        return request(`/api/oac/announcements/${id}/read`, { method: 'POST' })
      }
      await request(`/api/oac/announcements/${id}/read`, { method: 'POST' })
      return announcementDetail(id)
    },

    folders: async () => (mockLayer
      ? request('/api/oac/folders')
      : (await request('/api/oac/document-folders')).map(mapFolder)),
    documents: async (params = {}) => {
      if (mockLayer) {
        return request(withQuery('/api/oac/documents', params))
      }
      const page = await request(withQuery('/api/oac/documents', {
        folderId: params.folderId === 'ALL' ? undefined : params.folderId,
        visibility: params.permission || undefined,
        keyword: params.keyword,
        page: params.page,
        size: params.size
      }))
      return {
        items: (page.items || []).map(mapDocument),
        total: page.total || 0,
        page: page.page || 1,
        size: page.size || 20
      }
    },
    document: async id => (mockLayer
      ? request(`/api/oac/documents/${id}`)
      : documentDetail(id)),
    createDocument: async body => {
      if (mockLayer) {
        return request('/api/oac/documents', { method: 'POST', body })
      }
      const created = await request('/api/oac/documents', {
        method: 'POST',
        body: {
          folderId: body.folderId,
          title: body.name,
          summary: body.summary,
          visibility: body.permission,
          // 契约要求首版正文，界面只填摘要时以摘要作为首版内容
          content: body.summary || body.name,
          changeNote: '创建文档'
        }
      })
      return documentDetail(created.id)
    },
    uploadDocumentVersion: async (id, body = {}) => {
      if (mockLayer) {
        return request(`/api/oac/documents/${id}/versions`, { method: 'POST', body })
      }
      // 契约以 PUT /documents/{id} 携带新正文产生版本，先取当前正文再提交
      const current = await request(`/api/oac/documents/${id}`)
      await request(`/api/oac/documents/${id}`, {
        method: 'PUT',
        body: {
          content: current.content || body.note || '上传新版本',
          changeNote: body.note || '上传新版本'
        }
      })
      return documentDetail(id)
    },

    meetingRooms: async () => (mockLayer
      ? []
      : (await request('/api/oac/meeting-rooms')).map(mapMeetingRoom)),
    meetings: async (params = {}) => {
      if (mockLayer) {
        return request(withQuery('/api/oac/meetings', params))
      }
      const page = await request(withQuery('/api/oac/meetings', {
        from: params.from,
        to: params.to,
        page: params.page,
        size: params.size || 100
      }))
      return {
        items: (page.items || []).map(item => mapMeeting(item, null)),
        total: page.total || 0,
        page: page.page || 1,
        size: page.size || 100
      }
    },
    meeting: async id => (mockLayer
      ? request(`/api/oac/meetings/${id}`)
      : meetingDetail(id)),
    createMeeting: async body => {
      if (mockLayer) {
        return request('/api/oac/meetings', { method: 'POST', body })
      }
      const created = await request('/api/oac/meetings', {
        method: 'POST',
        body: {
          title: body.title,
          roomId: body.roomId,
          startTime: `${body.date}T${body.startTime}:00`,
          endTime: `${body.date}T${body.endTime}:00`,
          agenda: (body.agenda || []).join('\n'),
          participants: (body.participants || []).map(person => ({
            userId: person.id,
            userName: person.name
          }))
        }
      })
      return meetingDetail(created.id)
    },
    saveMeetingMinutes: async (id, minutes) => {
      if (mockLayer) {
        return request(`/api/oac/meetings/${id}/minutes`, { method: 'PUT', body: { minutes } })
      }
      // 契约字段为 content，会议状态由后端会话结束规则决定
      await request(`/api/oac/meetings/${id}/minutes`, {
        method: 'PUT',
        body: { content: minutes }
      })
      return meetingDetail(id)
    },

    schedules: async (params = {}) => {
      if (mockLayer) {
        return request(withQuery('/api/oac/schedules', params))
      }
      const list = await request(withQuery('/api/oac/schedules', {
        scope: params.scope === 'team' ? 'TEAM' : 'PERSONAL',
        from: params.from,
        to: params.to
      }))
      return { items: (list || []).map(mapSchedule), total: (list || []).length }
    },
    createSchedule: async body => {
      if (mockLayer) {
        return request('/api/oac/schedules', { method: 'POST', body })
      }
      const created = await request('/api/oac/schedules', {
        method: 'POST',
        body: {
          title: body.title,
          scheduleType: body.type === 'PERSONAL' || body.type === 'FOCUS' ? 'PERSONAL' : 'TEAM',
          startTime: `${body.date}T${body.startTime || '09:00'}:00`,
          endTime: `${body.date}T${body.endTime || '10:00'}:00`,
          location: body.location,
          description: body.description
        }
      })
      return mapSchedule(created)
    },

    tasks: async (params = {}) => {
      if (mockLayer) {
        return request(withQuery('/api/oac/tasks', params))
      }
      const page = await request(withQuery('/api/oac/tasks', {
        status: params.status === 'ALL' ? undefined : params.status,
        keyword: params.keyword,
        taskType: params.scope === 'team' ? 'TEAM' : undefined,
        page: params.page,
        size: params.size || 100
      }))
      return {
        items: (page.items || []).map(mapTask),
        total: page.total || 0,
        page: page.page || 1,
        size: page.size || 100
      }
    },
    task: async id => (mockLayer
      ? request(`/api/oac/tasks/${id}`)
      : mapTask(await request(`/api/oac/tasks/${id}`))),
    createTask: async body => {
      if (mockLayer) {
        return request('/api/oac/tasks', { method: 'POST', body })
      }
      const created = await request('/api/oac/tasks', {
        method: 'POST',
        body: {
          title: body.title,
          description: body.description,
          priority: body.priority,
          dueDate: body.dueDate,
          taskType: 'TEAM'
        }
      })
      return mapTask(created)
    },
    changeTaskStatus: async (id, action) => {
      if (mockLayer) {
        return request(`/api/oac/tasks/${id}/status`, { method: 'PATCH', body: { action } })
      }
      const transition = TASK_ACTIONS.find(item => item.value === action)
      if (!transition) {
        const error = new Error(`不支持的任务动作：${action}`)
        error.code = 'FL_API_BAD_REQUEST'
        throw error
      }
      // 契约用 PUT 更新任务，状态机由后端校验
      return mapTask(await request(`/api/oac/tasks/${id}`, {
        method: 'PUT',
        body: { status: transition.to }
      }))
    },
    addTaskComment: async (id, content) => {
      if (mockLayer) {
        return request(`/api/oac/tasks/${id}/comments`, { method: 'POST', body: { content } })
      }
      await request(`/api/oac/tasks/${id}/comments`, { method: 'POST', body: { content } })
      return mapTask(await request(`/api/oac/tasks/${id}`))
    }
  }
}
