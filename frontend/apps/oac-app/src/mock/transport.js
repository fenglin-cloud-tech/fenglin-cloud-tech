// 协同办公演示数据服务：与真实接口 /api/oac/** 同一套路径、查询参数与出参形状
import { createOacState } from './data'
import { TASK_ACTIONS } from '../constants'
import { addDays, todayISO } from '../format'

const BASE = 'http://oac.mock'

function clone(value) {
  return JSON.parse(JSON.stringify(value))
}

function nowIso() {
  const date = new Date()
  const pad = value => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:00`
}

function today() {
  return todayISO()
}

function fail(message, status = 400) {
  const error = new Error(message)
  error.status = status
  throw error
}

function text(value) {
  return String(value || '').toLowerCase()
}

function pageOf(items, page = 1, size = 50) {
  const current = Math.max(1, Number(page) || 1)
  const pageSize = Math.max(1, Number(size) || 50)
  return {
    items: items.slice((current - 1) * pageSize, current * pageSize),
    total: items.length,
    page: current,
    size: pageSize
  }
}

function summaryOf(item) {
  const { body, receipts, ...rest } = item
  return rest
}

function myTasks(state) {
  return state.tasks.filter(task =>
    task.ownerId === state.currentUser.id || (task.collaborators || []).includes(state.currentUser.name))
}

function taskDetail(task) {
  return {
    ...task,
    comments: [...(task.comments || [])].sort((a, b) => String(a.at).localeCompare(String(b.at)))
  }
}

export function createMockTransport(initialState = createOacState()) {
  const state = initialState

  function overview() {
    const day = today()
    const published = state.announcements.filter(item => item.status === 'PUBLISHED')
    const meetings = state.meetings
      .filter(item => String(item.startAt).startsWith(day))
      .sort((a, b) => String(a.startAt).localeCompare(String(b.startAt)))
    const mine = myTasks(state)
    return {
      stats: {
        unreadAnnouncements: published.filter(item => !item.isRead).length,
        pendingTodos: state.todos.filter(item => item.status === 'PENDING').length,
        todayMeetings: meetings.filter(item => item.status !== 'CANCELLED').length,
        activeTasks: mine.filter(item => item.status !== 'DONE').length,
        documents: state.documents.length
      },
      announcements: published
        .slice()
        .sort((a, b) => Number(b.pinned) - Number(a.pinned) || String(b.publishedAt).localeCompare(String(a.publishedAt)))
        .slice(0, 4)
        .map(summaryOf),
      todos: state.todos.slice(0, 5),
      meetings,
      tasks: mine
        .slice()
        .sort((a, b) => String(a.dueAt).localeCompare(String(b.dueAt)))
        .slice(0, 4),
      schedule: state.schedules
        .filter(item => item.ownerId === state.currentUser.id && String(item.startAt).startsWith(day))
        .sort((a, b) => String(a.startAt).localeCompare(String(b.startAt)))
    }
  }

  function listAnnouncements(query) {
    const keyword = text(query.get('keyword'))
    const status = query.get('status') || ''
    const category = query.get('category') || ''
    let items = state.announcements.slice()
    if (keyword) {
      items = items.filter(item =>
        text(item.title).includes(keyword) || text(item.summary).includes(keyword))
    }
    if (status && status !== 'ALL') {
      items = items.filter(item => item.status === status)
    }
    if (category && category !== 'ALL') {
      items = items.filter(item => item.category === category)
    }
    items.sort((a, b) => Number(b.pinned) - Number(a.pinned)
      || String(b.updatedAt).localeCompare(String(a.updatedAt)))
    return pageOf(items.map(summaryOf), query.get('page'), query.get('size'))
  }

  function findAnnouncement(id) {
    const item = state.announcements.find(entry => entry.id === id)
    if (!item) {
      fail('公告不存在或已被删除', 404)
    }
    return item
  }

  function publishAnnouncement(body) {
    if (!body?.title) {
      fail('公告标题不能为空', 422)
    }
    const item = {
      id: `a_${Date.now()}`,
      title: body.title,
      category: body.category || 'COMPANY',
      status: body.publish === false ? 'DRAFT' : 'PUBLISHED',
      priority: body.priority || 'NORMAL',
      department: body.department || state.currentUser.department,
      author: state.currentUser.name,
      authorId: state.currentUser.id,
      publishedAt: body.publish === false ? '' : nowIso(),
      updatedAt: nowIso(),
      audience: body.audience || '全体员工',
      pinned: Boolean(body.pinned),
      isRead: true,
      readCount: body.publish === false ? 0 : 1,
      totalCount: body.totalCount || 52,
      summary: body.summary || String(body.content || '').slice(0, 80),
      body: String(body.content || '')
        .split('\n')
        .map(line => line.trim())
        .filter(Boolean),
      attachments: body.attachments || [],
      receipts: body.publish === false ? [] : [{
        userId: state.currentUser.id,
        name: state.currentUser.name,
        department: state.currentUser.department,
        readAt: nowIso(),
        channel: '工作台'
      }]
    }
    state.announcements.unshift(item)
    return clone(item)
  }

  function markAnnouncementRead(id) {
    const item = findAnnouncement(id)
    if (!item.isRead) {
      item.isRead = true
      item.readCount = Math.min(item.totalCount, item.readCount + 1)
      if (!item.receipts.some(receipt => receipt.userId === state.currentUser.id)) {
        item.receipts.unshift({
          userId: state.currentUser.id,
          name: state.currentUser.name,
          department: state.currentUser.department,
          readAt: nowIso(),
          channel: '工作台'
        })
      }
    }
    return clone(item)
  }

  function withdrawAnnouncement(id) {
    const item = findAnnouncement(id)
    if (item.status !== 'PUBLISHED') {
      fail('只有已发布的公告可以撤回', 409)
    }
    item.status = 'WITHDRAWN'
    item.updatedAt = nowIso()
    return clone(item)
  }

  function listDocuments(query) {
    const keyword = text(query.get('keyword'))
    const folderId = query.get('folderId') || ''
    const permission = query.get('permission') || ''
    let items = state.documents.slice()
    if (keyword) {
      items = items.filter(item =>
        text(item.name).includes(keyword)
        || (item.tags || []).some(tag => text(tag).includes(keyword))
        || text(item.summary).includes(keyword))
    }
    if (folderId && folderId !== 'ALL') {
      items = items.filter(item => item.folderId === folderId)
    }
    if (permission && permission !== 'ALL_PERMISSION') {
      items = items.filter(item => item.permission === permission)
    }
    items.sort((a, b) => String(b.updatedAt).localeCompare(String(a.updatedAt)))
    return pageOf(items, query.get('page'), query.get('size'))
  }

  function findDocument(id) {
    const item = state.documents.find(entry => entry.id === id)
    if (!item) {
      fail('文档不存在或无权访问', 404)
    }
    return item
  }

  function createDocument(body) {
    if (!body?.name) {
      fail('文档名称不能为空', 422)
    }
    const version = body.version || 'v1.0'
    const size = body.size || 358400
    const item = {
      id: `doc_${Date.now()}`,
      folderId: body.folderId || 'fld_policy',
      name: body.name,
      version,
      type: body.type || 'DOC',
      size,
      updatedAt: nowIso(),
      ownerId: state.currentUser.id,
      owner: state.currentUser.name,
      department: state.currentUser.department,
      permission: body.permission || 'DEPARTMENT',
      tags: body.tags || [],
      summary: body.summary || '新建文档，等待补充内容。',
      versions: [{
        version,
        size,
        author: state.currentUser.name,
        note: body.note || '创建文档',
        createdAt: nowIso(),
        current: true
      }]
    }
    state.documents.unshift(item)
    return clone(item)
  }

  function addDocumentVersion(id, body) {
    const item = findDocument(id)
    const current = parseFloat(String(item.version).replace('v', '')) || 1
    const version = `v${(current + 0.1).toFixed(1)}`
    const size = body?.size || Math.round(item.size * 1.08)
    item.versions = item.versions.map(entry => ({ ...entry, current: false }))
    item.versions.unshift({
      version,
      size,
      author: state.currentUser.name,
      note: body?.note || '上传新版本',
      createdAt: nowIso(),
      current: true
    })
    item.version = version
    item.size = size
    item.updatedAt = nowIso()
    return clone(item)
  }

  function listMeetings(query) {
    const from = query.get('from') || ''
    const to = query.get('to') || ''
    const items = state.meetings
      .filter(item => {
        const date = String(item.startAt).slice(0, 10)
        if (from && date < from) {
          return false
        }
        if (to && date > to) {
          return false
        }
        return true
      })
      .sort((a, b) => String(a.startAt).localeCompare(String(b.startAt)))
    return pageOf(items, 1, 100)
  }

  function findMeeting(id) {
    const item = state.meetings.find(entry => entry.id === id)
    if (!item) {
      fail('会议不存在或已被取消', 404)
    }
    return item
  }

  function createMeeting(body) {
    if (!body?.title) {
      fail('会议主题不能为空', 422)
    }
    if (!body.date || !body.startTime || !body.endTime) {
      fail('请选择会议日期与时间', 422)
    }
    if (body.endTime <= body.startTime) {
      fail('结束时间需晚于开始时间', 422)
    }
    const startAt = `${body.date}T${body.startTime}:00`
    const endAt = `${body.date}T${body.endTime}:00`
    const roomId = body.roomId || 'room_online'
    const conflict = state.meetings.find(item =>
      item.roomId === roomId
      && ['BOOKED'].includes(item.status)
      && startAt < item.endAt
      && endAt > item.startAt)
    if (conflict) {
      fail(`该会议室在所选时段已有「${conflict.title}」，请更换时间或会议室`, 409)
    }
    const item = {
      id: `mt_${Date.now()}`,
      title: body.title,
      roomId,
      room: body.roomName || (roomId === 'room_online' ? '线上会议室' : roomId),
      organizer: state.currentUser.name,
      organizerId: state.currentUser.id,
      startAt,
      endAt,
      status: 'BOOKED',
      type: body.type || '会议',
      participants: (body.participants || []).map(person => ({
        id: person.id,
        name: person.name,
        department: person.department,
        title: person.title || '',
        role: '参会人',
        rsvp: 'INVITED'
      })),
      agenda: body.agenda || [],
      minutes: '',
      minutesUpdatedAt: ''
    }
    state.meetings.push(item)
    return clone(item)
  }

  function saveMinutes(id, body) {
    const item = findMeeting(id)
    item.minutes = body?.minutes || ''
    item.minutesUpdatedAt = nowIso()
    if (item.status === 'BOOKED') {
      item.status = 'FINISHED'
    }
    return clone(item)
  }

  function listSchedules(query) {
    const scope = query.get('scope') || 'mine'
    const from = query.get('from') || ''
    const to = query.get('to') || ''
    let items = state.schedules.slice()
    if (scope === 'mine') {
      items = items.filter(item => item.ownerId === state.currentUser.id)
    }
    if (from) {
      items = items.filter(item => String(item.startAt).slice(0, 10) >= from)
    }
    if (to) {
      items = items.filter(item => String(item.startAt).slice(0, 10) <= to)
    }
    items.sort((a, b) => String(a.startAt).localeCompare(String(b.startAt)))
    return pageOf(items, 1, 100)
  }

  function createSchedule(body) {
    if (!body?.title) {
      fail('日程标题不能为空', 422)
    }
    const item = {
      id: `sc_${Date.now()}`,
      ownerId: state.currentUser.id,
      owner: state.currentUser.name,
      department: state.currentUser.department,
      title: body.title,
      type: body.type || 'MEETING',
      startAt: `${body.date}T${body.startTime || '09:00'}:00`,
      endAt: `${body.date}T${body.endTime || '10:00'}:00`,
      location: body.location || '',
      visibility: body.visibility || 'TEAM'
    }
    state.schedules.push(item)
    return clone(item)
  }

  function listTasks(query) {
    const scope = query.get('scope') || 'mine'
    const status = query.get('status') || ''
    const keyword = text(query.get('keyword'))
    let items = scope === 'team' ? state.tasks.slice() : myTasks(state)
    if (status && status !== 'ALL') {
      items = items.filter(item => item.status === status)
    }
    if (keyword) {
      items = items.filter(item =>
        text(item.title).includes(keyword) || text(item.code).includes(keyword))
    }
    items.sort((a, b) => String(a.dueAt).localeCompare(String(b.dueAt)))
    return pageOf(items.map(taskDetail), 1, 100)
  }

  function findTask(id) {
    const item = state.tasks.find(entry => entry.id === id)
    if (!item) {
      fail('任务不存在或已被删除', 404)
    }
    return item
  }

  function createTask(body) {
    if (!body?.title) {
      fail('任务标题不能为空', 422)
    }
    const item = {
      id: `tk_${Date.now()}`,
      code: `OAC-${230 + state.tasks.length}`,
      title: body.title,
      status: 'TODO',
      priority: body.priority || 'MEDIUM',
      ownerId: state.currentUser.id,
      owner: state.currentUser.name,
      department: state.currentUser.department,
      collaborators: body.collaborators || [],
      dueAt: body.dueDate ? `${body.dueDate}T18:00:00` : '',
      progress: 0,
      tags: body.tags || [],
      description: body.description || '',
      createdAt: nowIso(),
      updatedAt: nowIso(),
      comments: []
    }
    state.tasks.unshift(item)
    return clone(taskDetail(item))
  }

  function changeTaskStatus(id, body) {
    const item = findTask(id)
    const action = TASK_ACTIONS.find(entry => entry.value === body?.action)
    if (!action) {
      fail('不支持的任务动作', 422)
    }
    if (item.status !== action.from) {
      fail(`当前状态（${item.status}）无法执行「${action.label}」`, 409)
    }
    item.status = action.to
    item.progress = action.to === 'DONE' ? 100 : action.to === 'REVIEW' ? Math.max(item.progress, 90) : item.progress
    item.updatedAt = nowIso()
    return clone(taskDetail(item))
  }

  function addComment(id, body) {
    if (!body?.content) {
      fail('评论内容不能为空', 422)
    }
    const item = findTask(id)
    item.comments = item.comments || []
    item.comments.push({
      id: `c_${Date.now()}`,
      author: state.currentUser.name,
      at: nowIso(),
      content: body.content
    })
    item.updatedAt = nowIso()
    return clone(taskDetail(item))
  }

  // ---------------------------------------------------------------- 档案管理
  function daysBetween(from, to) {
    const start = new Date(`${from}T00:00:00`).getTime()
    const end = new Date(`${to}T00:00:00`).getTime()
    if (Number.isNaN(start) || Number.isNaN(end)) {
      return null
    }
    return Math.round((end - start) / 86400000)
  }

  function withRetention(volume) {
    const item = clone(volume)
    const { versions, accessLogs, ...rest } = item
    const days = item.retentionEndAt ? daysBetween(today(), item.retentionEndAt) : null
    return {
      ...rest,
      daysToExpire: days,
      retentionStatus: days === null
        ? 'NORMAL'
        : days < 0 ? 'EXPIRED' : days <= 30 ? 'DUE_SOON' : 'NORMAL'
    }
  }

  function listArchiveCategories() {
    const counts = state.archiveVolumes.reduce((result, item) => {
      result[item.categoryId] = (result[item.categoryId] || 0) + 1
      return result
    }, {})
    return state.archiveCategories.map(category => ({
      ...category,
      volumeCount: counts[category.id] || 0
    }))
  }

  function listArchiveVolumes(query) {
    const keyword = text(query.get('keyword'))
    const categoryId = query.get('categoryId') || ''
    const retention = query.get('retention') || ''
    const retentionStatus = query.get('retentionStatus') || ''
    const status = query.get('status') || ''
    let items = state.archiveVolumes.slice()
    if (categoryId && categoryId !== 'ALL') {
      items = items.filter(item => item.categoryId === categoryId)
    }
    if (retention && retention !== 'ALL') {
      items = items.filter(item => item.retention === retention)
    }
    if (status && status !== 'ALL') {
      items = items.filter(item => item.status === status)
    }
    items.sort((a, b) => String(b.updatedAt).localeCompare(String(a.updatedAt)))
    let mapped = items.map(withRetention)
    if (retentionStatus && retentionStatus !== 'ALL') {
      mapped = mapped.filter(item => item.retentionStatus === retentionStatus)
    }
    if (keyword) {
      mapped = mapped.filter(item =>
        text(item.title).includes(keyword)
        || text(item.code).includes(keyword)
        || text(item.department).includes(keyword)
        || text(item.description).includes(keyword)
        || (item.keywords || []).some(tag => text(tag).includes(keyword)))
    }
    return pageOf(mapped, query.get('page'), query.get('size'))
  }

  function findArchiveVolume(id) {
    const item = state.archiveVolumes.find(entry => entry.id === id)
    if (!item) {
      fail('案卷不存在或已移交档案室', 404)
    }
    return item
  }

  function recordArchiveAccess(volume, action, detail) {
    volume.accessLogs = volume.accessLogs || []
    const last = volume.accessLogs[0]
    if (last && last.user === state.currentUser.name && last.action === action
      && String(last.at).slice(0, 16) === nowIso().slice(0, 16)) {
      return
    }
    volume.accessLogs.unshift({
      id: `al_${Date.now()}`,
      at: nowIso(),
      user: state.currentUser.name,
      action,
      detail,
      ip: '10.20.31.42'
    })
  }

  function archiveVolumeDetail(id) {
    const item = findArchiveVolume(id)
    recordArchiveAccess(item, '查阅案卷', '查看案卷详情与卷内文件目录')
    return withRetention(item)
  }

  function archiveVolume(id) {
    const item = findArchiveVolume(id)
    if (item.status === 'DESTROYED') {
      fail('已销毁案卷不可归档', 409)
    }
    item.status = 'CLOSED'
    item.updatedAt = nowIso()
    recordArchiveAccess(item, '归档入库', `案卷 ${item.code} 已归档`)
    return withRetention(item)
  }

  function addArchiveVersion(id, body) {
    const item = findArchiveVolume(id)
    if (!body?.note) {
      fail('版本变更说明不能为空', 422)
    }
    const current = String(item.versions[0]?.version || 'v1.0').replace('v', '')
    const [major, minor = '0'] = current.split('.')
    const version = `v${major}.${Number(minor) + 1}`
    item.versions = item.versions.map(entry => ({ ...entry, current: false }))
    item.versions.unshift({
      version,
      note: body.note,
      author: state.currentUser.name,
      createdAt: nowIso(),
      current: true
    })
    item.updatedAt = nowIso()
    recordArchiveAccess(item, '登记新版本', `新增版本 ${version}`)
    return withRetention(item)
  }

  function findArchiveBorrow(id) {
    const item = state.archiveBorrows.find(entry => entry.id === id)
    if (!item) {
      fail('借阅申请不存在', 404)
    }
    return item
  }

  function listArchiveBorrows(query) {
    const status = query.get('status') || ''
    const scope = query.get('scope') || 'all'
    const volumeId = query.get('volumeId') || ''
    let items = state.archiveBorrows.slice()
    if (status && status !== 'ALL') {
      items = items.filter(item => item.status === status)
    }
    if (scope === 'mine') {
      items = items.filter(item => item.applicantId === state.currentUser.id)
    }
    if (volumeId) {
      items = items.filter(item => item.volumeId === volumeId)
    }
    items.sort((a, b) => String(b.submittedAt).localeCompare(String(a.submittedAt)))
    return { items: clone(items), total: items.length }
  }

  function createArchiveBorrow(body) {
    if (!body?.volumeId) {
      fail('请选择借阅案卷', 422)
    }
    if (!body?.purpose) {
      fail('借阅用途不能为空', 422)
    }
    const volume = findArchiveVolume(body.volumeId)
    if (volume.status === 'DESTROYED' || volume.status === 'TRANSFERRED') {
      fail('该案卷已销毁或移交，无法借阅', 409)
    }
    const duplicated = state.archiveBorrows.find(item =>
      item.volumeId === body.volumeId
      && item.applicantId === state.currentUser.id
      && ['PENDING', 'APPROVED'].includes(item.status))
    if (duplicated) {
      fail('该案卷已有进行中的借阅申请，请勿重复提交', 409)
    }
    const days = Math.min(30, Math.max(1, Number(body.days) || 7))
    const sequence = String(state.archiveBorrows.length + 32).padStart(4, '0')
    const file = (volume.files || []).find(entry => entry.id === body.fileId)
    const item = {
      id: `br_${Date.now()}`,
      code: `JY-${new Date().getFullYear()}-${sequence}`,
      volumeId: volume.id,
      volumeCode: volume.code,
      volumeTitle: volume.title,
      fileId: file ? file.id : '',
      fileTitle: file ? file.title : '',
      applicant: state.currentUser.name,
      applicantId: state.currentUser.id,
      department: state.currentUser.department,
      purpose: body.purpose,
      borrowType: body.borrowType || 'VIEW',
      status: 'PENDING',
      submittedAt: nowIso(),
      days,
      dueAt: '',
      approvedAt: '',
      approver: '',
      approverId: '',
      comment: ''
    }
    state.archiveBorrows.unshift(item)
    recordArchiveAccess(volume, '提交借阅申请', `${item.code} · ${body.purpose}`)
    return clone(item)
  }

  function reviewArchiveBorrow(id, body) {
    const item = findArchiveBorrow(id)
    if (item.status !== 'PENDING') {
      fail('只有待审批的借阅申请可以审批', 409)
    }
    if (body?.approved) {
      item.status = 'APPROVED'
      item.approver = state.currentUser.name
      item.approverId = state.currentUser.id
      item.approvedAt = nowIso()
      item.dueAt = addDays(today(), item.days)
    } else {
      item.status = 'REJECTED'
      item.approver = state.currentUser.name
      item.approverId = state.currentUser.id
      item.approvedAt = nowIso()
    }
    item.comment = body?.comment || ''
    const volume = state.archiveVolumes.find(entry => entry.id === item.volumeId)
    if (volume) {
      recordArchiveAccess(volume, body?.approved ? '借阅审批通过' : '借阅审批驳回',
        `${item.code} · ${item.comment || '无附加说明'}`)
    }
    return clone(item)
  }

  function returnArchiveBorrow(id) {
    const item = findArchiveBorrow(id)
    if (item.status !== 'APPROVED') {
      fail('只有借阅中的记录可以登记归还', 409)
    }
    item.status = 'RETURNED'
    item.returnedAt = nowIso()
    const volume = state.archiveVolumes.find(entry => entry.id === item.volumeId)
    if (volume) {
      recordArchiveAccess(volume, '登记归还', `${item.code} 已归还`)
    }
    return clone(item)
  }

  // ---------------------------------------------------------------- 知识库
  function listKnowledgeSpaces() {
    return state.knowledgeSpaces.map(space => {
      const categories = state.knowledgeCategories
        .filter(category => category.spaceId === space.id)
        .map(category => ({
          ...category,
          articleCount: state.knowledgeArticles
            .filter(article => article.categoryId === category.id).length
        }))
      return {
        ...space,
        categories,
        articleCount: state.knowledgeArticles
          .filter(article => article.spaceId === space.id).length
      }
    })
  }

  function listKnowledgeCategories(query) {
    const spaceId = query.get('spaceId') || ''
    return state.knowledgeCategories
      .filter(category => !spaceId || category.spaceId === spaceId)
      .map(category => ({
        ...category,
        articleCount: state.knowledgeArticles
          .filter(article => article.categoryId === category.id).length
      }))
  }

  function articleSummary(article) {
    const { content, versions, comments, attachments, ...rest } = article
    return {
      ...rest,
      attachmentCount: (attachments || []).length,
      commentCount: (comments || []).length
    }
  }

  function listKnowledgeArticles(query) {
    const keyword = text(query.get('keyword'))
    const spaceId = query.get('spaceId') || ''
    const categoryId = query.get('categoryId') || ''
    const status = query.get('status') || ''
    const visibility = query.get('visibility') || ''
    const sort = query.get('sort') || 'updated'
    let items = state.knowledgeArticles.slice()
    if (spaceId && spaceId !== 'ALL') {
      items = items.filter(item => item.spaceId === spaceId)
    }
    if (categoryId && categoryId !== 'ALL') {
      items = items.filter(item => item.categoryId === categoryId)
    }
    if (status && status !== 'ALL') {
      items = items.filter(item => item.status === status)
    }
    if (visibility && visibility !== 'ALL') {
      items = items.filter(item => item.visibility === visibility)
    }
    if (keyword) {
      items = items.filter(item =>
        text(item.title).includes(keyword)
        || text(item.summary).includes(keyword)
        || text(item.code).includes(keyword)
        || (item.tags || []).some(tag => text(tag).includes(keyword))
        || (item.content || []).some(paragraph => text(paragraph).includes(keyword)))
    }
    if (sort === 'views') {
      items.sort((a, b) => (b.viewCount || 0) - (a.viewCount || 0))
    } else if (sort === 'published') {
      items.sort((a, b) => String(b.publishedAt || '').localeCompare(String(a.publishedAt || '')))
    } else {
      items.sort((a, b) => String(b.updatedAt).localeCompare(String(a.updatedAt)))
    }
    return pageOf(items.map(articleSummary), query.get('page'), query.get('size'))
  }

  function findKnowledgeArticle(id) {
    const item = state.knowledgeArticles.find(entry => entry.id === id)
    if (!item) {
      fail('文章不存在或已被删除', 404)
    }
    return item
  }

  function knowledgeArticleDetail(id) {
    const item = findKnowledgeArticle(id)
    item.viewCount = (item.viewCount || 0) + 1
    return clone(item)
  }

  function createKnowledgeArticle(body) {
    if (!body?.title) {
      fail('文章标题不能为空', 422)
    }
    if (!body?.content) {
      fail('文章正文不能为空', 422)
    }
    const space = state.knowledgeSpaces.find(entry => entry.id === body.spaceId)
    const category = state.knowledgeCategories.find(entry => entry.id === body.categoryId)
    const item = {
      id: `ka_${Date.now()}`,
      code: `KB-${new Date().getFullYear()}-${String(state.knowledgeArticles.length + 147).padStart(4, '0')}`,
      spaceId: body.spaceId || space?.id || 'ks_policy',
      spaceName: space?.name || '制度与流程',
      categoryId: body.categoryId || category?.id || '',
      categoryName: category?.name || '未分类',
      title: body.title,
      summary: body.summary || String(body.content).slice(0, 80),
      status: 'DRAFT',
      visibility: body.visibility || 'DEPARTMENT',
      author: state.currentUser.name,
      authorId: state.currentUser.id,
      department: state.currentUser.department,
      version: 'v1.0',
      versionNo: 1,
      publishedAt: '',
      updatedAt: nowIso(),
      createdAt: nowIso(),
      viewCount: 0,
      reviewer: '',
      reviewedAt: '',
      reviewComment: '',
      tags: body.tags || [],
      content: String(body.content)
        .split(/\r?\n/)
        .map(line => line.trim())
        .filter(Boolean),
      attachments: body.attachments || [],
      versions: [{
        version: 'v1.0',
        versionNo: 1,
        note: body.changeNote || '创建文章',
        author: state.currentUser.name,
        createdAt: nowIso(),
        current: true
      }],
      comments: []
    }
    state.knowledgeArticles.unshift(item)
    return clone(item)
  }

  function updateKnowledgeArticle(id, body) {
    const item = findKnowledgeArticle(id)
    if (!body?.title) {
      fail('文章标题不能为空', 422)
    }
    if (!body?.content) {
      fail('文章正文不能为空', 422)
    }
    const versionNo = (item.versionNo || 1) + 1
    const current = String(item.version || 'v1.0').replace('v', '').split('.')
    const version = `v${current[0]}.${Number(current[1] || 0) + 1}`
    if (body.title !== undefined) {
      item.title = body.title
    }
    if (body.summary !== undefined) {
      item.summary = body.summary
    }
    if (body.visibility) {
      item.visibility = body.visibility
    }
    if (body.tags) {
      item.tags = body.tags
    }
    if (body.categoryId) {
      item.categoryId = body.categoryId
      const category = state.knowledgeCategories.find(entry => entry.id === body.categoryId)
      item.categoryName = category?.name || item.categoryName
    }
    item.content = String(body.content)
      .split(/\r?\n/)
      .map(line => line.trim())
      .filter(Boolean)
    item.version = version
    item.versionNo = versionNo
    // 已发布或待审核的文章修改后回到草稿，需要重新提交审核
    item.status = 'DRAFT'
    item.updatedAt = nowIso()
    item.versions = (item.versions || []).map(entry => ({ ...entry, current: false }))
    item.versions.unshift({
      version,
      versionNo,
      note: body.changeNote || '更新文章内容',
      author: state.currentUser.name,
      createdAt: nowIso(),
      current: true
    })
    return clone(item)
  }

  function submitKnowledgeArticle(id) {
    const item = findKnowledgeArticle(id)
    if (!['DRAFT', 'REJECTED'].includes(item.status)) {
      fail('只有草稿或已驳回的文章可以提交审核', 409)
    }
    if (!(item.content || []).length) {
      fail('文章正文为空，无法提交审核', 422)
    }
    item.status = 'PENDING'
    item.reviewComment = ''
    item.updatedAt = nowIso()
    return clone(item)
  }

  function reviewKnowledgeArticle(id, body) {
    const item = findKnowledgeArticle(id)
    if (item.status !== 'PENDING') {
      fail('只有待审核的文章可以审核', 409)
    }
    if (body?.approved) {
      item.status = 'PUBLISHED'
      item.publishedAt = nowIso()
      item.reviewer = state.currentUser.name
      item.reviewedAt = nowIso()
      item.reviewComment = body.comment || ''
    } else {
      item.status = 'REJECTED'
      item.reviewer = state.currentUser.name
      item.reviewedAt = nowIso()
      item.reviewComment = body?.comment || '内容需要补充后重新提交'
    }
    item.updatedAt = nowIso()
    return clone(item)
  }

  function addKnowledgeComment(id, body) {
    if (!body?.content) {
      fail('评论内容不能为空', 422)
    }
    const item = findKnowledgeArticle(id)
    item.comments = item.comments || []
    item.comments.push({
      id: `kc_${Date.now()}`,
      author: state.currentUser.name,
      at: nowIso(),
      content: body.content
    })
    return clone(item)
  }

  // ---------------------------------------------------------------- 行政服务
  function findVehicleRequest(id) {
    const item = state.adminVehicleRequests.find(entry => entry.id === id)
    if (!item) {
      fail('用车申请不存在或已被撤销', 404)
    }
    return item
  }

  function listVehicleRequests(query) {
    const keyword = text(query.get('keyword'))
    const status = query.get('status') || ''
    let items = state.adminVehicleRequests.slice()
    if (status && status !== 'ALL') {
      items = items.filter(item => item.status === status)
    }
    if (keyword) {
      items = items.filter(item =>
        text(item.code).includes(keyword)
        || text(item.purpose).includes(keyword)
        || text(item.destination).includes(keyword)
        || text(item.applicant).includes(keyword))
    }
    items.sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)))
    return pageOf(items, query.get('page'), query.get('size'))
  }

  function createVehicleRequest(body = {}) {
    if (!body.purpose) {
      fail('请填写用车事由', 422)
    }
    if (!body.destination) {
      fail('请填写目的地', 422)
    }
    if (!body.startTime || !body.endTime) {
      fail('请填写用车起止时间', 422)
    }
    if (String(body.endTime) <= String(body.startTime)) {
      fail('用车结束时间需晚于开始时间', 422)
    }
    const item = {
      id: `car_${Date.now()}`,
      code: `CAR-${new Date().getFullYear()}-${String(state.adminVehicleRequests.length + 135).padStart(4, '0')}`,
      purpose: body.purpose,
      destination: body.destination,
      passengerCount: Number(body.passengerCount) || 1,
      vehicleType: body.vehicleType || 'SEDAN',
      startAt: body.startTime,
      endAt: body.endTime,
      applicant: state.currentUser.name,
      department: state.currentUser.department,
      status: 'PENDING',
      vehicleId: '',
      vehicleName: '',
      plateNo: '',
      driverId: '',
      driverName: '',
      dispatchNote: '',
      dispatchedAt: '',
      returnedAt: '',
      mileage: null,
      returnNote: '',
      note: body.note || '',
      createdAt: nowIso()
    }
    state.adminVehicleRequests.unshift(item)
    return clone(item)
  }

  function dispatchVehicle(id, body = {}) {
    const item = findVehicleRequest(id)
    if (item.status !== 'PENDING') {
      fail('仅待派车申请可执行派车', 409)
    }
    const vehicle = state.adminVehicles.find(entry => entry.id === body.vehicleId)
    if (!vehicle) {
      fail('请选择可用车辆', 422)
    }
    if (vehicle.status !== 'AVAILABLE') {
      fail(`车辆 ${vehicle.name} 当前${vehicle.status === 'MAINTENANCE' ? '维保中' : '出车中'}，不可派车`, 409)
    }
    item.status = 'DISPATCHED'
    item.vehicleId = vehicle.id
    item.vehicleName = vehicle.name
    item.plateNo = vehicle.plateNo
    item.driverId = body.driverId || vehicle.driverId
    item.driverName = body.driverId
      ? (state.adminVehicles.find(entry => entry.driverId === body.driverId)?.driverName || vehicle.driverName)
      : vehicle.driverName
    item.dispatchNote = body.note || ''
    item.dispatchedAt = nowIso()
    vehicle.status = 'DISPATCHED'
    return clone(item)
  }

  function returnVehicle(id, body = {}) {
    const item = findVehicleRequest(id)
    if (item.status !== 'DISPATCHED') {
      fail('仅用车中的申请可登记归还', 409)
    }
    const mileage = Number(body.mileage)
    if (!Number.isFinite(mileage) || mileage < 0) {
      fail('请填写有效的归还里程', 422)
    }
    item.status = 'RETURNED'
    item.returnedAt = body.returnAt || nowIso()
    item.mileage = mileage
    item.returnNote = body.note || ''
    const vehicle = state.adminVehicles.find(entry => entry.id === item.vehicleId)
    if (vehicle) {
      vehicle.status = 'AVAILABLE'
    }
    return clone(item)
  }

  function listSupplyItems(query) {
    const keyword = text(query.get('keyword'))
    const category = query.get('category') || ''
    let items = state.adminSupplyItems.slice()
    if (category && category !== 'ALL') {
      items = items.filter(item => item.category === category)
    }
    if (keyword) {
      items = items.filter(item =>
        text(item.name).includes(keyword) || text(item.code).includes(keyword))
    }
    return items
  }

  function restockSupplyItem(id, body = {}) {
    const item = state.adminSupplyItems.find(entry => entry.id === id)
    if (!item) {
      fail('用品档案不存在', 404)
    }
    const quantity = Number(body.quantity)
    if (!Number.isFinite(quantity) || quantity <= 0) {
      fail('补货数量需大于 0', 422)
    }
    item.stock += quantity
    return clone(item)
  }

  function listSupplyRequests(query) {
    const keyword = text(query.get('keyword'))
    const status = query.get('status') || ''
    let items = state.adminSupplyRequests.slice()
    if (status && status !== 'ALL') {
      items = items.filter(item => item.status === status)
    }
    if (keyword) {
      items = items.filter(item =>
        text(item.code).includes(keyword)
        || text(item.itemName).includes(keyword)
        || text(item.applicant).includes(keyword))
    }
    items.sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)))
    return pageOf(items, query.get('page'), query.get('size'))
  }

  function createSupplyRequest(body = {}) {
    const item = state.adminSupplyItems.find(entry => entry.id === body.itemId)
    if (!item) {
      fail('请选择领用用品', 422)
    }
    const quantity = Number(body.quantity)
    if (!Number.isFinite(quantity) || quantity <= 0) {
      fail('领用数量需大于 0', 422)
    }
    const created = {
      id: `sup_req_${Date.now()}`,
      code: `SUP-${new Date().getFullYear()}-${String(state.adminSupplyRequests.length + 314).padStart(4, '0')}`,
      itemId: item.id,
      itemName: item.name,
      unit: item.unit,
      quantity,
      reason: body.reason || '',
      neededBy: body.neededBy || '',
      applicant: state.currentUser.name,
      department: state.currentUser.department,
      status: 'PENDING',
      issuedQuantity: null,
      issuedAt: '',
      note: '',
      createdAt: nowIso()
    }
    state.adminSupplyRequests.unshift(created)
    return clone(created)
  }

  function issueSupplyRequest(id, body = {}) {
    const request = state.adminSupplyRequests.find(entry => entry.id === id)
    if (!request) {
      fail('领用申请不存在', 404)
    }
    if (request.status !== 'PENDING') {
      fail('仅待发放申请可执行发放', 409)
    }
    const item = state.adminSupplyItems.find(entry => entry.id === request.itemId)
    const issued = body.issuedQuantity === undefined || body.issuedQuantity === null
      ? request.quantity
      : Number(body.issuedQuantity)
    if (!Number.isFinite(issued) || issued <= 0) {
      fail('发放数量需大于 0', 422)
    }
    if (item && item.stock < issued) {
      fail(`${item.name} 库存不足（现有 ${item.stock} ${item.unit}），请先补货`, 409)
    }
    if (item) {
      item.stock -= issued
      item.monthlyIssued += issued
    }
    request.status = 'ISSUED'
    request.issuedQuantity = issued
    request.issuedAt = nowIso()
    request.note = body.note || ''
    return clone(request)
  }

  function listMealMenus(query) {
    const from = query.get('from') || ''
    const to = query.get('to') || ''
    return state.adminMealMenus
      .filter(item => (!from || item.date >= from) && (!to || item.date <= to))
      .slice()
      .sort((a, b) => String(a.date).localeCompare(String(b.date)))
  }

  function listMealOrders(query) {
    const date = query.get('date') || ''
    const status = query.get('status') || ''
    let items = state.adminMealOrders.slice()
    if (date) {
      items = items.filter(item => item.date === date)
    }
    if (status && status !== 'ALL') {
      items = items.filter(item => item.status === status)
    }
    items.sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)))
    return pageOf(items, query.get('page'), query.get('size'))
  }

  function createMealOrder(body = {}) {
    const menu = state.adminMealMenus.find(entry => entry.id === body.menuId)
    if (!menu) {
      fail('请选择订餐菜单', 422)
    }
    if (menu.quota - menu.ordered <= 0) {
      fail('该餐次已订满，请选择其他餐次', 409)
    }
    const duplicated = state.adminMealOrders.find(item =>
      item.date === menu.date
      && item.mealType === menu.mealType
      && item.applicant === state.currentUser.name
      && item.status === 'RESERVED')
    if (duplicated) {
      fail('当天该餐次已订餐，无需重复提交', 409)
    }
    const created = {
      id: `meal_${Date.now()}`,
      code: `MEAL-${new Date().getFullYear()}-${String(state.adminMealOrders.length + 792).padStart(4, '0')}`,
      date: menu.date,
      mealType: menu.mealType,
      menuId: menu.id,
      menuTitle: menu.title,
      applicant: state.currentUser.name,
      department: state.currentUser.department,
      status: 'RESERVED',
      note: body.note || '',
      createdAt: nowIso()
    }
    state.adminMealOrders.unshift(created)
    menu.ordered += 1
    return clone(created)
  }

  function cancelMealOrder(id) {
    const order = state.adminMealOrders.find(entry => entry.id === id)
    if (!order) {
      fail('订餐记录不存在', 404)
    }
    if (order.status !== 'RESERVED') {
      fail('仅已订餐记录可取消', 409)
    }
    order.status = 'CANCELLED'
    const menu = state.adminMealMenus.find(entry => entry.id === order.menuId)
    if (menu) {
      menu.ordered = Math.max(0, menu.ordered - 1)
    }
    return clone(order)
  }

  function listDormRooms(query) {
    const status = query.get('status') || ''
    return state.adminDormRooms.filter(item => !status || status === 'ALL' || item.status === status)
  }

  function listDormAssignments(query) {
    const status = query.get('status') || ''
    let items = state.adminDormAssignments.slice()
    if (status && status !== 'ALL') {
      items = items.filter(item => item.status === status)
    }
    items.sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)))
    return pageOf(items, query.get('page'), query.get('size'))
  }

  function createDormAssignment(body = {}) {
    const room = state.adminDormRooms.find(entry => entry.id === body.roomId)
    if (!room) {
      fail('请选择宿舍房间', 422)
    }
    if (room.status === 'MAINTENANCE') {
      fail('该房间维修中，暂不可分配', 409)
    }
    if (room.occupied >= room.capacity) {
      fail('该房间已满员', 409)
    }
    if (!body.employeeName) {
      fail('请填写入住员工', 422)
    }
    if (!body.checkInDate) {
      fail('请填写入住日期', 422)
    }
    const created = {
      id: `dorm_as_${Date.now()}`,
      employeeId: body.employeeId || '',
      employeeName: body.employeeName,
      department: body.department || '',
      roomId: room.id,
      building: room.building,
      roomNo: room.roomNo,
      checkInDate: body.checkInDate,
      checkOutDate: '',
      status: 'ACTIVE',
      note: body.note || '',
      createdAt: nowIso()
    }
    room.occupied += 1
    room.status = room.occupied >= room.capacity ? 'FULL' : 'AVAILABLE'
    state.adminDormAssignments.unshift(created)
    return clone(created)
  }

  function checkoutDormAssignment(id, body = {}) {
    const assignment = state.adminDormAssignments.find(entry => entry.id === id)
    if (!assignment) {
      fail('住宿记录不存在', 404)
    }
    if (assignment.status !== 'ACTIVE') {
      fail('该记录已退宿', 409)
    }
    assignment.status = 'CHECKED_OUT'
    assignment.checkOutDate = body.checkOutDate || today()
    assignment.note = body.note || assignment.note
    const room = state.adminDormRooms.find(entry => entry.id === assignment.roomId)
    if (room) {
      room.occupied = Math.max(0, room.occupied - 1)
      if (room.status !== 'MAINTENANCE') {
        room.status = room.occupied >= room.capacity ? 'FULL' : 'AVAILABLE'
      }
    }
    return clone(assignment)
  }

  function listAdminExpenses(query) {
    const keyword = text(query.get('keyword'))
    const status = query.get('status') || ''
    const category = query.get('category') || ''
    let items = state.adminExpenses.slice()
    if (status && status !== 'ALL') {
      items = items.filter(item => item.status === status)
    }
    if (category && category !== 'ALL') {
      items = items.filter(item => item.category === category)
    }
    if (keyword) {
      items = items.filter(item =>
        text(item.code).includes(keyword)
        || text(item.reason).includes(keyword)
        || text(item.applicant).includes(keyword))
    }
    items.sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)))
    return pageOf(items, query.get('page'), query.get('size'))
  }

  function createAdminExpense(body = {}) {
    const amount = Number(body.amount)
    if (!Number.isFinite(amount) || amount <= 0) {
      fail('申请金额需大于 0', 422)
    }
    if (!body.reason) {
      fail('请填写费用事由', 422)
    }
    if (!body.category) {
      fail('请选择费用类别', 422)
    }
    const created = {
      id: `exp_${Date.now()}`,
      code: `EXP-${new Date().getFullYear()}-${String(state.adminExpenses.length + 221).padStart(4, '0')}`,
      category: body.category,
      amount,
      reason: body.reason,
      occurredAt: body.occurredAt || today(),
      applicant: state.currentUser.name,
      department: state.currentUser.department,
      status: 'PENDING',
      approver: '',
      approvedAt: '',
      comment: '',
      note: body.note || '',
      createdAt: nowIso()
    }
    state.adminExpenses.unshift(created)
    return clone(created)
  }

  function reviewAdminExpense(id, body = {}) {
    const expense = state.adminExpenses.find(entry => entry.id === id)
    if (!expense) {
      fail('费用申请不存在', 404)
    }
    if (expense.status !== 'PENDING') {
      fail('该费用申请已审批', 409)
    }
    if (!body.approved && !body.comment) {
      fail('驳回费用申请需填写审批意见', 422)
    }
    expense.status = body.approved ? 'APPROVED' : 'REJECTED'
    expense.approver = state.currentUser.name
    expense.approvedAt = nowIso()
    expense.comment = body.comment || ''
    return clone(expense)
  }

  function listServiceTickets(query) {
    const keyword = text(query.get('keyword'))
    const status = query.get('status') || ''
    let items = state.adminServiceTickets.slice()
    if (status && status !== 'ALL') {
      items = items.filter(item => item.status === status)
    }
    if (keyword) {
      items = items.filter(item =>
        text(item.code).includes(keyword)
        || text(item.title).includes(keyword)
        || text(item.catalogName).includes(keyword)
        || text(item.requester).includes(keyword))
    }
    items.sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)))
    return pageOf(items, query.get('page'), query.get('size'))
  }

  function createServiceTicket(body = {}) {
    const catalog = state.adminServiceCatalog.find(entry => entry.id === body.catalogId)
    if (!catalog) {
      fail('请选择服务目录', 422)
    }
    if (!body.title) {
      fail('请填写工单标题', 422)
    }
    if (!body.description) {
      fail('请填写需求描述', 422)
    }
    const created = {
      id: `tkt_${Date.now()}`,
      code: `TKT-${new Date().getFullYear()}-${String(state.adminServiceTickets.length + 455).padStart(4, '0')}`,
      catalogId: catalog.id,
      catalogName: catalog.name,
      title: body.title,
      description: body.description,
      priority: body.priority || 'MEDIUM',
      status: 'OPEN',
      requester: state.currentUser.name,
      department: state.currentUser.department,
      assignee: '',
      solution: '',
      createdAt: nowIso(),
      resolvedAt: ''
    }
    state.adminServiceTickets.unshift(created)
    return clone(created)
  }

  function assignServiceTicket(id, body = {}) {
    const ticket = state.adminServiceTickets.find(entry => entry.id === id)
    if (!ticket) {
      fail('工单不存在', 404)
    }
    if (['RESOLVED', 'CLOSED'].includes(ticket.status)) {
      fail('已结束工单不可再指派', 409)
    }
    if (!body.assignee) {
      fail('请选择处理人', 422)
    }
    ticket.assignee = body.assignee
    ticket.status = 'ASSIGNED'
    if (body.note) {
      ticket.description = `${ticket.description}\n处理备注：${body.note}`
    }
    return clone(ticket)
  }

  function resolveServiceTicket(id, body = {}) {
    const ticket = state.adminServiceTickets.find(entry => entry.id === id)
    if (!ticket) {
      fail('工单不存在', 404)
    }
    if (ticket.status === 'CLOSED') {
      fail('工单已关闭', 409)
    }
    if (!body.solution) {
      fail('请填写处理结果', 422)
    }
    ticket.status = 'RESOLVED'
    ticket.solution = body.solution
    ticket.resolvedAt = nowIso()
    return clone(ticket)
  }

  function handle(rawPath, { method = 'GET', body } = {}) {
    const url = new URL(rawPath, BASE)
    const path = url.pathname
    const query = url.searchParams
    const upper = String(method).toUpperCase()

    if (path === '/api/oac/overview' && upper === 'GET') {
      return clone(overview())
    }
    if (path === '/api/oac/announcements' && upper === 'GET') {
      return clone(listAnnouncements(query))
    }
    if (path === '/api/oac/announcements' && upper === 'POST') {
      return publishAnnouncement(body)
    }
    if (path === '/api/oac/folders' && upper === 'GET') {
      const counts = state.documents.reduce((result, item) => {
        result[item.folderId] = (result[item.folderId] || 0) + 1
        return result
      }, {})
      return clone(state.folders.map(folder => ({ ...folder, count: counts[folder.id] || 0 })))
    }
    if (path === '/api/oac/documents' && upper === 'GET') {
      return clone(listDocuments(query))
    }
    if (path === '/api/oac/documents' && upper === 'POST') {
      return createDocument(body)
    }
    if (path === '/api/oac/meetings' && upper === 'GET') {
      return clone(listMeetings(query))
    }
    if (path === '/api/oac/meetings' && upper === 'POST') {
      return createMeeting(body)
    }
    if (path === '/api/oac/schedules' && upper === 'GET') {
      return clone(listSchedules(query))
    }
    if (path === '/api/oac/schedules' && upper === 'POST') {
      return createSchedule(body)
    }
    if (path === '/api/oac/tasks' && upper === 'GET') {
      return clone(listTasks(query))
    }
    if (path === '/api/oac/tasks' && upper === 'POST') {
      return createTask(body)
    }

    const announcementMatch = path.match(/^\/api\/oac\/announcements\/([^/]+)$/)
    if (announcementMatch && upper === 'GET') {
      return clone(findAnnouncement(announcementMatch[1]))
    }
    const announcementAction = path.match(/^\/api\/oac\/announcements\/([^/]+)\/(read|withdraw)$/)
    if (announcementAction && upper === 'POST') {
      return announcementAction[2] === 'read'
        ? markAnnouncementRead(announcementAction[1])
        : withdrawAnnouncement(announcementAction[1])
    }

    const documentMatch = path.match(/^\/api\/oac\/documents\/([^/]+)$/)
    if (documentMatch && upper === 'GET') {
      return clone(findDocument(documentMatch[1]))
    }
    const documentVersion = path.match(/^\/api\/oac\/documents\/([^/]+)\/versions$/)
    if (documentVersion && upper === 'POST') {
      return addDocumentVersion(documentVersion[1], body)
    }

    const meetingMatch = path.match(/^\/api\/oac\/meetings\/([^/]+)$/)
    if (meetingMatch && upper === 'GET') {
      return clone(findMeeting(meetingMatch[1]))
    }
    const minutesMatch = path.match(/^\/api\/oac\/meetings\/([^/]+)\/minutes$/)
    if (minutesMatch && ['PUT', 'POST'].includes(upper)) {
      return saveMinutes(minutesMatch[1], body)
    }

    const taskMatch = path.match(/^\/api\/oac\/tasks\/([^/]+)$/)
    if (taskMatch && upper === 'GET') {
      return clone(taskDetail(findTask(taskMatch[1])))
    }
    const taskStatus = path.match(/^\/api\/oac\/tasks\/([^/]+)\/status$/)
    if (taskStatus && ['PATCH', 'POST'].includes(upper)) {
      return changeTaskStatus(taskStatus[1], body)
    }
    const taskComment = path.match(/^\/api\/oac\/tasks\/([^/]+)\/comments$/)
    if (taskComment && upper === 'POST') {
      return addComment(taskComment[1], body)
    }

    // ---------- 档案管理 ----------
    if (path === '/api/oac/archive/categories' && upper === 'GET') {
      return clone(listArchiveCategories())
    }
    if (path === '/api/oac/archive/volumes' && upper === 'GET') {
      return clone(listArchiveVolumes(query))
    }
    if (path === '/api/oac/archive/borrows' && upper === 'GET') {
      return clone(listArchiveBorrows(query))
    }
    if (path === '/api/oac/archive/borrows' && upper === 'POST') {
      return createArchiveBorrow(body)
    }
    const archiveVolumeMatch = path.match(/^\/api\/oac\/archive\/volumes\/([^/]+)$/)
    if (archiveVolumeMatch && upper === 'GET') {
      return clone(archiveVolumeDetail(archiveVolumeMatch[1]))
    }
    if (archiveVolumeMatch && upper === 'PATCH') {
      return archiveVolume(archiveVolumeMatch[1])
    }
    const archiveVersionMatch = path.match(/^\/api\/oac\/archive\/volumes\/([^/]+)\/versions$/)
    if (archiveVersionMatch) {
      if (upper === 'GET') {
        return clone(findArchiveVolume(archiveVersionMatch[1]).versions || [])
      }
      if (upper === 'POST') {
        return addArchiveVersion(archiveVersionMatch[1], body)
      }
    }
    const archiveLogMatch = path.match(/^\/api\/oac\/archive\/volumes\/([^/]+)\/access-logs$/)
    if (archiveLogMatch && upper === 'GET') {
      return clone(findArchiveVolume(archiveLogMatch[1]).accessLogs || [])
    }
    const archiveReviewMatch = path.match(/^\/api\/oac\/archive\/borrows\/([^/]+)\/approve$/)
    if (archiveReviewMatch && ['POST', 'PATCH'].includes(upper)) {
      return reviewArchiveBorrow(archiveReviewMatch[1], body)
    }
    const archiveReturnMatch = path.match(/^\/api\/oac\/archive\/borrows\/([^/]+)\/return$/)
    if (archiveReturnMatch && upper === 'POST') {
      return returnArchiveBorrow(archiveReturnMatch[1])
    }

    // ---------- 知识库 ----------
    if (path === '/api/oac/knowledge/spaces' && upper === 'GET') {
      return clone(listKnowledgeSpaces())
    }
    if (path === '/api/oac/knowledge/categories' && upper === 'GET') {
      return clone(listKnowledgeCategories(query))
    }
    if (path === '/api/oac/knowledge/articles' && upper === 'GET') {
      return clone(listKnowledgeArticles(query))
    }
    if (path === '/api/oac/knowledge/articles' && upper === 'POST') {
      return createKnowledgeArticle(body)
    }
    const knowledgeArticleMatch = path.match(/^\/api\/oac\/knowledge\/articles\/([^/]+)$/)
    if (knowledgeArticleMatch) {
      if (upper === 'GET') {
        return knowledgeArticleDetail(knowledgeArticleMatch[1])
      }
      if (upper === 'PUT') {
        return updateKnowledgeArticle(knowledgeArticleMatch[1], body)
      }
    }
    const knowledgeVersionsMatch = path.match(/^\/api\/oac\/knowledge\/articles\/([^/]+)\/versions$/)
    if (knowledgeVersionsMatch && upper === 'GET') {
      return clone(findKnowledgeArticle(knowledgeVersionsMatch[1]).versions || [])
    }
    const knowledgeCommentsMatch = path.match(/^\/api\/oac\/knowledge\/articles\/([^/]+)\/comments$/)
    if (knowledgeCommentsMatch) {
      if (upper === 'GET') {
        return clone(findKnowledgeArticle(knowledgeCommentsMatch[1]).comments || [])
      }
      if (upper === 'POST') {
        return addKnowledgeComment(knowledgeCommentsMatch[1], body)
      }
    }
    const knowledgeSubmitMatch = path.match(/^\/api\/oac\/knowledge\/articles\/([^/]+)\/submit$/)
    if (knowledgeSubmitMatch && upper === 'POST') {
      return submitKnowledgeArticle(knowledgeSubmitMatch[1])
    }
    const knowledgeReviewMatch = path.match(/^\/api\/oac\/knowledge\/articles\/([^/]+)\/review$/)
    if (knowledgeReviewMatch && upper === 'POST') {
      return reviewKnowledgeArticle(knowledgeReviewMatch[1], body)
    }

    // ---------- 行政服务 ----------
    if (path === '/api/oac/vehicles' && upper === 'GET') {
      return clone(state.adminVehicles)
    }
    if (path === '/api/oac/vehicle-requests' && upper === 'GET') {
      return clone(listVehicleRequests(query))
    }
    if (path === '/api/oac/vehicle-requests' && upper === 'POST') {
      return createVehicleRequest(body)
    }
    const vehicleDispatchMatch = path.match(/^\/api\/oac\/vehicle-requests\/([^/]+)\/dispatch$/)
    if (vehicleDispatchMatch && upper === 'POST') {
      return dispatchVehicle(vehicleDispatchMatch[1], body)
    }
    const vehicleReturnMatch = path.match(/^\/api\/oac\/vehicle-requests\/([^/]+)\/return$/)
    if (vehicleReturnMatch && upper === 'POST') {
      return returnVehicle(vehicleReturnMatch[1], body)
    }

    if (path === '/api/oac/supply-items' && upper === 'GET') {
      return clone(listSupplyItems(query))
    }
    const supplyRestockMatch = path.match(/^\/api\/oac\/supply-items\/([^/]+)\/restock$/)
    if (supplyRestockMatch && upper === 'POST') {
      return restockSupplyItem(supplyRestockMatch[1], body)
    }
    if (path === '/api/oac/supply-requests' && upper === 'GET') {
      return clone(listSupplyRequests(query))
    }
    if (path === '/api/oac/supply-requests' && upper === 'POST') {
      return createSupplyRequest(body)
    }
    const supplyIssueMatch = path.match(/^\/api\/oac\/supply-requests\/([^/]+)\/issue$/)
    if (supplyIssueMatch && upper === 'POST') {
      return issueSupplyRequest(supplyIssueMatch[1], body)
    }

    if (path === '/api/oac/meal-menus' && upper === 'GET') {
      return clone(listMealMenus(query))
    }
    if (path === '/api/oac/meal-orders' && upper === 'GET') {
      return clone(listMealOrders(query))
    }
    if (path === '/api/oac/meal-orders' && upper === 'POST') {
      return createMealOrder(body)
    }
    const mealCancelMatch = path.match(/^\/api\/oac\/meal-orders\/([^/]+)\/cancel$/)
    if (mealCancelMatch && upper === 'POST') {
      return cancelMealOrder(mealCancelMatch[1])
    }

    if (path === '/api/oac/dorm-rooms' && upper === 'GET') {
      return clone(listDormRooms(query))
    }
    if (path === '/api/oac/dorm-assignments' && upper === 'GET') {
      return clone(listDormAssignments(query))
    }
    if (path === '/api/oac/dorm-assignments' && upper === 'POST') {
      return createDormAssignment(body)
    }
    const dormCheckoutMatch = path.match(/^\/api\/oac\/dorm-assignments\/([^/]+)\/checkout$/)
    if (dormCheckoutMatch && upper === 'POST') {
      return checkoutDormAssignment(dormCheckoutMatch[1], body)
    }

    if (path === '/api/oac/admin-expenses' && upper === 'GET') {
      return clone(listAdminExpenses(query))
    }
    if (path === '/api/oac/admin-expenses' && upper === 'POST') {
      return createAdminExpense(body)
    }
    const expenseReviewMatch = path.match(/^\/api\/oac\/admin-expenses\/([^/]+)\/approve$/)
    if (expenseReviewMatch && ['POST', 'PATCH'].includes(upper)) {
      return reviewAdminExpense(expenseReviewMatch[1], body)
    }

    if (path === '/api/oac/service-catalog' && upper === 'GET') {
      return clone(state.adminServiceCatalog)
    }
    if (path === '/api/oac/service-tickets' && upper === 'GET') {
      return clone(listServiceTickets(query))
    }
    if (path === '/api/oac/service-tickets' && upper === 'POST') {
      return createServiceTicket(body)
    }
    const ticketAssignMatch = path.match(/^\/api\/oac\/service-tickets\/([^/]+)\/assign$/)
    if (ticketAssignMatch && upper === 'POST') {
      return assignServiceTicket(ticketAssignMatch[1], body)
    }
    const ticketResolveMatch = path.match(/^\/api\/oac\/service-tickets\/([^/]+)\/resolve$/)
    if (ticketResolveMatch && upper === 'POST') {
      return resolveServiceTicket(ticketResolveMatch[1], body)
    }

    fail(`演示服务未实现的接口：${upper} ${path}`, 404)
  }

  return { handle, state }
}

export const mockTransport = createMockTransport()

export function resetMockState() {
  const fresh = createOacState()
  Object.keys(mockTransport.state).forEach(key => {
    delete mockTransport.state[key]
  })
  Object.assign(mockTransport.state, fresh)
}
