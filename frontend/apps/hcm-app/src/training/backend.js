// 培训真实接口适配层：把 /api/hcm/training/** 的契约响应转换为组件视图模型。
// 契约见 ecosystem/contracts/openapi/hcm.yaml 的 training 部分（2026-12 版，26 path / 36 operation）。
// 仅真实模式使用；mock 传输层已直接返回视图模型，两者字段保持一致。
// 视图模型（组件字段名与结构）保持不变，契约缺口在字段注释中标注并给出合理默认值。

import { certificateStatusMeta, daysLeft } from './constants'

// ---------------------------------------------------------------- 枚举映射
// 课程分类：视图历史使用 PROFESSIONAL，契约使用 TECHNICAL（同为「专业技能」）
const COURSE_CATEGORY_FROM_CONTRACT = { TECHNICAL: 'PROFESSIONAL' }
const COURSE_CATEGORY_TO_CONTRACT = { PROFESSIONAL: 'TECHNICAL' }

// 授课形式：视图 LIVE/OFFLINE/BLENDED/RECORDED ↔ 契约 ONLINE/ONSITE/BLENDED/SELF_PACED
const COURSE_FORMAT_FROM_CONTRACT = {
  ONSITE: 'OFFLINE',
  ONLINE: 'LIVE',
  BLENDED: 'BLENDED',
  SELF_PACED: 'RECORDED'
}
const COURSE_FORMAT_TO_CONTRACT = {
  OFFLINE: 'ONSITE',
  LIVE: 'ONLINE',
  BLENDED: 'BLENDED',
  RECORDED: 'SELF_PACED'
}

// 计划状态：视图 PENDING（审批中）↔ 契约 SUBMITTED
const PLAN_STATUS_FROM_CONTRACT = { SUBMITTED: 'PENDING' }
const PLAN_STATUS_TO_CONTRACT = { PENDING: 'SUBMITTED' }

// 班次状态：契约 DRAFT/OPEN 均为「待开课」，COMPLETED→FINISHED、CANCELLED→CANCELED
const SESSION_STATUS_FROM_CONTRACT = {
  DRAFT: 'PLANNED',
  OPEN: 'PLANNED',
  ONGOING: 'ONGOING',
  COMPLETED: 'FINISHED',
  CANCELLED: 'CANCELED'
}
const SESSION_STATUS_TO_CONTRACT = {
  PLANNED: 'OPEN',
  ONGOING: 'ONGOING',
  FINISHED: 'COMPLETED',
  CANCELED: 'CANCELLED'
}

// 报名状态：契约 CANCELLED ↔ 视图 CANCELED（仅拼写差异）
const ENROLLMENT_STATUS_FROM_CONTRACT = { CANCELLED: 'CANCELED' }
const ENROLLMENT_STATUS_TO_CONTRACT = { CANCELED: 'CANCELLED' }

// 签到状态：PRESENT→已签到；LEAVE（请假）不属于缺勤，按「待处理」呈现（写测试说明）
const ATTENDANCE_STATUS_FROM_CONTRACT = {
  PRESENT: 'SIGNED',
  LATE: 'LATE',
  ABSENT: 'ABSENT',
  LEAVE: 'PENDING'
}
const ATTENDANCE_STATUS_TO_CONTRACT = {
  SIGNED: 'PRESENT',
  LATE: 'LATE',
  ABSENT: 'ABSENT',
  PENDING: 'PRESENT'
}

// 题型：视图 JUDGE ↔ 契约 TRUE_FALSE
const QUESTION_TYPE_FROM_CONTRACT = { TRUE_FALSE: 'JUDGE' }
const QUESTION_TYPE_TO_CONTRACT = { JUDGE: 'TRUE_FALSE' }

// 课件类型：契约 LINK 在视图中按文档展示（视图无「外部链接」类型）
const MATERIAL_TYPE_FROM_CONTRACT = { LINK: 'DOC' }

// 合规目标类型 → 视图规则类型
const RULE_TYPE_FROM_TARGET_TYPE = { ALL: 'ANNUAL', DEPARTMENT: 'ROLE' }

// ---------------------------------------------------------------- 基础工具

function num(value, fallback = 0) {
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : fallback
}

function round1(value) {
  return Math.round(num(value) * 10) / 10
}

function listOf(payload, keys = ['items']) {
  if (Array.isArray(payload)) {
    return payload
  }
  for (const key of keys) {
    if (Array.isArray(payload?.[key])) {
      return payload[key]
    }
  }
  return []
}

function formatDateTime(value) {
  if (!value) {
    return ''
  }
  return String(value).replace('T', ' ').slice(0, 16)
}

function formatDate(value) {
  if (!value) {
    return ''
  }
  return String(value).replace('T', ' ').slice(0, 10)
}

function pad2(value) {
  return String(value).padStart(2, '0')
}

// 契约的 date-time 入参要求 yyyy-MM-ddTHH:mm:ss，界面 datetime-local 只给到分钟
export function toContractDateTime(value) {
  if (!value) {
    return null
  }
  const text = value instanceof Date
    ? `${value.getFullYear()}-${pad2(value.getMonth() + 1)}-${pad2(value.getDate())}`
      + `T${pad2(value.getHours())}:${pad2(value.getMinutes())}:${pad2(value.getSeconds())}`
    : String(value).trim().replace(' ', 'T')
  if (!text) {
    return null
  }
  if (/^\d{4}-\d{2}-\d{2}$/.test(text)) {
    return `${text}T00:00:00`
  }
  if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/.test(text)) {
    return `${text}:00`
  }
  return text
}

function formatBytes(sizeBytes) {
  const size = num(sizeBytes, 0)
  if (!size) {
    return '—'
  }
  return `${round1(size / 1048576)} MB`
}

// 契约必填编号（courseNo / instructorNo / planNo / sessionNo）界面未采集时按前缀生成
// 起始序号取当前毫秒偏移，避免刷新页面后从 001 重新计数撞上已存在的业务编号
let sequence = Date.now() % 700
function autoNumber(prefix) {
  sequence += 1
  const now = new Date()
  const stamp = `${now.getFullYear()}${pad2(now.getMonth() + 1)}`
  return `${prefix}-${stamp}-${String(sequence).padStart(3, '0')}`
}

function sessionLabel(session = {}) {
  const startAt = formatDateTime(session.startAt || session.start_time)
  const courseTitle = session.courseTitle || ''
  if (!startAt) {
    return session.sessionNo || ''
  }
  return `${startAt.slice(5, 10)} ${courseTitle}`.trim()
}

// ---------------------------------------------------------------- 课程与课件

export function toMaterialView(item = {}, index = 0) {
  const materialType = item.materialType || item.type || 'DOC'
  return {
    id: item.id || `mat_${index + 1}`,
    name: item.title || item.name || '未命名课件',
    type: MATERIAL_TYPE_FROM_CONTRACT[materialType] || materialType,
    size: item.file?.sizeBytes ? formatBytes(item.file.sizeBytes) : (item.size || '—'),
    version: item.version || 'V1.0',
    updatedAt: formatDate(item.updatedAt || item.createdAt)
  }
}

export function toCourseCategoryParam(category) {
  if (!category || category === 'ALL') {
    return category || undefined
  }
  return COURSE_CATEGORY_TO_CONTRACT[category] || category
}

export function toCourseView(item = {}) {
  const status = item.status || 'DRAFT'
  const materials = listOf(item, ['materials'])
  return {
    id: item.id,
    code: item.courseNo || item.code || '',
    title: item.title || '',
    category: COURSE_CATEGORY_FROM_CONTRACT[item.category] || item.category || 'GENERAL',
    format: COURSE_FORMAT_FROM_CONTRACT[item.deliveryMode] || item.deliveryMode || 'LIVE',
    status,
    // 契约无适用对象/目标人群之外的分级字段，targetAudience 直接作为展示层级
    level: item.targetAudience || '全员',
    durationHours: num(item.creditHours ?? item.durationHours),
    // 契约课程无讲师字段：ownerName/ownerEmployeeId 是课程负责人，用作讲师列展示
    instructorId: item.ownerEmployeeId || '',
    instructorName: item.ownerName || '',
    departmentName: item.departmentName || '',
    objectives: Array.isArray(item.objectives) ? item.objectives : [],
    description: item.description || '',
    // 契约课程不含报名人数/完成率/评分，真实模式给默认值
    enrolledCount: num(item.enrolledCount),
    completionRate: num(item.completionRate),
    rating: num(item.rating),
    publishedAt: status === 'PUBLISHED'
      ? formatDate(item.publishedAt || item.createdAt)
      : '',
    updatedAt: formatDate(item.updatedAt || item.createdAt),
    materials: materials.map(toMaterialView)
  }
}

export function toCourseDetail(payload = {}) {
  const course = payload.course || payload
  const materials = Array.isArray(payload.materials) ? payload.materials : []
  return {
    ...toCourseView(course),
    materials: materials.map(toMaterialView)
  }
}

export function toCoursePage(payload) {
  const rows = listOf(payload)
  const items = rows.map(toCourseView)
  const published = items.filter(item => item.status === 'PUBLISHED')
  return {
    items,
    total: num(payload?.total, items.length),
    summary: {
      total: items.length,
      published: published.length,
      draft: items.filter(item => item.status === 'DRAFT').length,
      // 列表契约只给 materialCount，不展开课件数组
      materials: rows.reduce((sum, row) => sum + num(row.materialCount), 0),
      avgCompletion: published.length
        ? round1(published.reduce((sum, item) => sum + item.completionRate, 0) / published.length)
        : 0
    }
  }
}

export function toCourseRequest(body = {}) {
  const category = toCourseCategoryParam(body.category || 'GENERAL')
  const creditHours = Math.min(200, Math.max(0.5, num(body.durationHours, 4)))
  return {
    courseNo: body.courseNo || body.code || autoNumber('CRS'),
    title: body.title,
    category,
    deliveryMode: COURSE_FORMAT_TO_CONTRACT[body.format] || body.deliveryMode || null,
    provider: body.provider || 'INTERNAL',
    creditHours,
    compliance: body.compliance === undefined ? category === 'COMPLIANCE' : Boolean(body.compliance),
    description: body.description || null,
    targetAudience: body.level || null,
    coverArticleId: body.coverArticleId || null,
    ownerEmployeeId: body.ownerEmployeeId || null
  }
}

export function toMaterialRequest(body = {}) {
  const materialType = body.materialType || body.type || 'DOC'
  return {
    title: body.title || body.name,
    materialType,
    articleId: body.articleId || null,
    file: body.file || undefined,
    durationMinutes: body.durationMinutes || null,
    sortOrder: body.sortOrder || null
  }
}

// ---------------------------------------------------------------- 讲师

export function toInstructorView(item = {}) {
  return {
    id: item.id,
    name: item.name || '',
    type: item.instructorType || item.type || 'INTERNAL',
    title: item.title || '',
    // 契约用 organization 表示外部机构 / 内部归属，视图以部门列展示
    departmentName: item.organization || item.departmentName || '',
    expertise: Array.isArray(item.expertise)
      ? item.expertise
      : String(item.expertise || '').split(/[,，、\s]+/).filter(Boolean),
    // 契约讲师不含授课门数/场次/评分
    courseCount: num(item.courseCount),
    sessionCount: num(item.sessionCount),
    rating: num(item.rating),
    phone: item.mobile || item.phone || '',
    email: item.email || '',
    status: item.status || 'ACTIVE',
    joinedAt: formatDate(item.joinedAt || item.createdAt),
    bio: item.bio || ''
  }
}

export function toInstructorList(payload) {
  const items = listOf(payload).map(toInstructorView)
  return {
    items,
    total: num(payload?.total, items.length),
    summary: {
      total: items.length,
      internal: items.filter(item => item.type === 'INTERNAL').length,
      external: items.filter(item => item.type === 'EXTERNAL').length,
      avgRating: items.length
        ? round1(items.reduce((sum, item) => sum + item.rating, 0) / items.length)
        : 0,
      sessions: items.reduce((sum, item) => sum + item.sessionCount, 0)
    }
  }
}

export function toInstructorRequest(body = {}) {
  const type = body.type || body.instructorType || 'INTERNAL'
  return {
    instructorNo: body.instructorNo || autoNumber('INS'),
    name: body.name,
    instructorType: type,
    employeeId: body.employeeId || null,
    organization: body.organization || body.departmentName || null,
    title: body.title || null,
    mobile: body.mobile || body.phone || null,
    email: body.email || null,
    expertise: Array.isArray(body.expertise)
      ? body.expertise.filter(Boolean).join('、')
      : (body.expertise || null),
    status: body.status || 'ACTIVE'
  }
}

// ---------------------------------------------------------------- 计划与预算

export function toPlanStatusParam(status) {
  if (!status || status === 'ALL') {
    return status || undefined
  }
  return PLAN_STATUS_TO_CONTRACT[status] || status
}

export function toPlanView(item = {}) {
  return {
    id: item.id,
    code: item.planNo || item.code || '',
    name: item.name || '',
    year: num(item.year, new Date().getFullYear()),
    departmentId: item.departmentId || '',
    departmentName: item.departmentName || '',
    ownerName: item.ownerName || '',
    status: PLAN_STATUS_FROM_CONTRACT[item.status] || item.status || 'DRAFT',
    budget: num(item.budgetAmount ?? item.budget),
    usedBudget: num(item.usedAmount ?? item.usedBudget),
    // 契约只给 usedAmount 与 budgetUsageRate，无「已占用」口径
    committedBudget: num(item.committedBudget),
    // 契约计划不含课程明细与参训人数
    courseCount: num(item.courseCount, listOf(item, ['courses']).length),
    participantTarget: num(item.participantTarget),
    participantActual: num(item.participantActual),
    startDate: formatDate(item.periodStart || item.startDate),
    endDate: formatDate(item.periodEnd || item.endDate),
    approvalComment: item.approvalComment || '',
    submittedAt: formatDateTime(item.submittedAt),
    approvedAt: formatDateTime(item.approvedAt),
    updatedAt: formatDate(item.updatedAt || item.createdAt),
    courses: listOf(item, ['courses']).map(course => ({
      id: course.id || '',
      title: course.title || course.name || '',
      budget: num(course.budget),
      sessions: num(course.sessions ?? course.sessionCount)
    }))
  }
}

export function toPlanList(payload) {
  const items = listOf(payload).map(toPlanView)
  return {
    items,
    total: num(payload?.total, items.length),
    summary: {
      total: items.length,
      pending: items.filter(item => item.status === 'PENDING').length,
      approved: items.filter(item => item.status === 'APPROVED').length,
      budget: items.reduce((sum, item) => sum + item.budget, 0),
      usedBudget: items.reduce((sum, item) => sum + item.usedBudget, 0)
    }
  }
}

export function toPlanRequest(body = {}) {
  const year = num(body.year, new Date().getFullYear())
  return {
    // 契约必填 planNo：界面未采集时按 PLN-yyyyMM-序号 生成
    planNo: body.planNo || body.code || autoNumber('PLN'),
    name: body.name,
    year,
    // 契约必填周期：界面只有起止日期（或仅年度），按年度首末日兜底
    periodStart: body.periodStart || body.startDate || `${year}-01-01`,
    periodEnd: body.periodEnd || body.endDate || `${year}-12-31`,
    departmentId: body.departmentId || null,
    ownerEmployeeId: body.ownerEmployeeId || null,
    budgetAmount: num(body.budgetAmount ?? body.budget),
    currency: body.currency || 'CNY'
  }
}

export function toPlanStatusRequest(status, comment) {
  return {
    status: PLAN_STATUS_TO_CONTRACT[status] || status,
    comment: comment || null
  }
}

// ---------------------------------------------------------------- 班次与排课

export function toSessionStatusParam(status) {
  if (!status || status === 'ALL' || status === 'PLANNED') {
    // PLANNED 收敛了契约的 DRAFT 与 OPEN，交由调用方在映射后再过滤
    return undefined
  }
  return SESSION_STATUS_TO_CONTRACT[status] || status
}

export function toSessionView(item = {}) {
  return {
    id: item.id,
    code: item.sessionNo || item.code || '',
    courseId: item.courseId || '',
    courseTitle: item.courseTitle || '',
    startAt: formatDateTime(item.startAt),
    endAt: formatDateTime(item.endAt),
    location: item.location || '待定',
    instructorName: item.instructorName || '',
    capacity: num(item.capacity),
    enrolled: num(item.enrolledCount ?? item.enrolled),
    status: SESSION_STATUS_FROM_CONTRACT[item.status] || item.status || 'PLANNED',
    mode: COURSE_FORMAT_FROM_CONTRACT[item.deliveryMode] || item.mode || 'OFFLINE',
    note: item.scheduleNote || item.note || ''
  }
}

export function toSessionList(payload) {
  const items = listOf(payload).map(toSessionView)
  return {
    items,
    total: num(payload?.total, items.length),
    summary: {
      total: items.length,
      planned: items.filter(item => item.status === 'PLANNED').length,
      ongoing: items.filter(item => item.status === 'ONGOING').length,
      finished: items.filter(item => item.status === 'FINISHED').length,
      seats: items.reduce((sum, item) => sum + item.capacity, 0),
      enrolled: items.reduce((sum, item) => sum + item.enrolled, 0)
    }
  }
}

export function toSessionRequest(body = {}, options = {}) {
  return {
    // 契约必填 sessionNo：界面未采集时自动生成
    sessionNo: body.sessionNo || body.code || autoNumber('SES'),
    // 契约必填 planId：由调用方解析「已批准计划」后传入
    planId: body.planId || options.planId || null,
    courseId: body.courseId,
    instructorId: body.instructorId || null,
    title: body.title || options.courseTitle || null,
    startAt: toContractDateTime(body.startAt),
    endAt: toContractDateTime(body.endAt),
    location: body.location || null,
    deliveryMode: COURSE_FORMAT_TO_CONTRACT[body.mode || body.format] || null,
    capacity: Math.min(500, Math.max(1, num(body.capacity, 30))),
    costAmount: num(body.costAmount, 0),
    scheduleNote: body.note || body.scheduleNote || null
  }
}

export function toSessionStatusRequest(status, note) {
  return {
    status: SESSION_STATUS_TO_CONTRACT[status] || status,
    note: note || null
  }
}

// ---------------------------------------------------------------- 报名与审批

export function toEnrollmentStatusParam(status) {
  if (!status || status === 'ALL') {
    return undefined
  }
  return ENROLLMENT_STATUS_TO_CONTRACT[status] || status
}

export function toEnrollmentView(item = {}, context = {}) {
  const session = context.session || {}
  const course = context.course || {}
  return {
    id: item.id,
    employeeId: item.employeeId || '',
    employeeName: item.employeeName || '',
    // 契约报名不含部门，真实模式不展示
    departmentName: '',
    // 契约报名只有 sessionId：由 /sessions 索引回填课程与班次
    courseId: session.courseId || course.id || '',
    courseTitle: session.courseTitle || course.title || '',
    sessionId: item.sessionId || '',
    sessionName: sessionLabel(session) || item.sessionNo || '待排课',
    type: item.source || 'SELF',
    status: ENROLLMENT_STATUS_FROM_CONTRACT[item.status] || item.status || 'PENDING',
    appliedAt: formatDateTime(item.enrolledAt || item.createdAt),
    // 契约只有审批人 id（approvedBy），无法反解姓名
    approverName: '',
    approvedAt: formatDateTime(item.approvedAt),
    comment: item.approvalComment || '',
    creditHours: num(course.creditHours)
  }
}

export function toEnrollmentList(payload, context = {}) {
  const items = listOf(payload).map(item => toEnrollmentView(item, {
    session: context.sessionsById?.[item.sessionId] || null,
    course: context.coursesById?.[context.sessionsById?.[item.sessionId]?.courseId] || null
  }))
  return {
    items,
    total: num(payload?.total, items.length),
    summary: {
      total: items.length,
      pending: items.filter(item => item.status === 'PENDING').length,
      approved: items.filter(item => item.status === 'APPROVED').length,
      completed: items.filter(item => item.status === 'COMPLETED').length,
      rejected: items.filter(item => item.status === 'REJECTED').length
    }
  }
}

export function toEnrollmentRequest(body = {}) {
  // 契约入参仅 {sessionId, employeeId?}
  return {
    sessionId: body.sessionId || null,
    employeeId: body.employeeId || null
  }
}

export function toEnrollmentApprovalRequest(body = {}) {
  return { comment: body.comment || null }
}

// ---------------------------------------------------------------- 签到与学时

export function checkinStatusOf(status) {
  return ATTENDANCE_STATUS_FROM_CONTRACT[status] || status || 'PENDING'
}

export function toCheckinView(item = {}, context = {}) {
  const session = context.session || {}
  const status = checkinStatusOf(item.status)
  return {
    id: item.id,
    sessionId: item.sessionId || session.id || '',
    sessionName: sessionLabel(session),
    courseTitle: session.courseTitle || '',
    employeeId: item.employeeId || '',
    employeeName: item.employeeName || '',
    // 契约签到不含部门
    departmentName: '',
    status,
    checkinAt: formatDateTime(item.checkInAt),
    // 契约无签到方式字段，补录时写入的 remark 作为方式展示
    method: item.remark || '',
    hours: num(item.earnedHours),
    verified: status === 'SIGNED' || status === 'LATE'
  }
}

export function toCheckinList(payload, sessionsById = {}) {
  const rows = listOf(payload)
  const items = rows.map(row => toCheckinView(row, { session: sessionsById[row.sessionId] }))
  return {
    items,
    total: num(payload?.total, items.length),
    summary: {
      total: items.length,
      signed: items.filter(item => item.status === 'SIGNED').length,
      late: items.filter(item => item.status === 'LATE').length,
      absent: items.filter(item => item.status === 'ABSENT').length,
      pending: items.filter(item => item.status === 'PENDING').length,
      hours: round1(items.reduce((sum, item) => sum + item.hours, 0))
    }
  }
}

export function toAttendanceRequest(body = {}) {
  return {
    employeeId: body.employeeId || null,
    checkInAt: toContractDateTime(body.checkInAt) || toContractDateTime(new Date()),
    checkOutAt: toContractDateTime(body.checkOutAt),
    status: ATTENDANCE_STATUS_TO_CONTRACT[body.status] || body.status || 'PRESENT',
    earnedHours: num(body.hours ?? body.earnedHours),
    remark: body.remark || body.method || null
  }
}

// ---------------------------------------------------------------- 考试与题库

export function toExamView(item = {}) {
  return {
    id: item.id,
    title: item.title || '',
    courseId: item.courseId || '',
    courseTitle: item.courseTitle || '',
    status: item.status || 'DRAFT',
    questionCount: num(item.questionCount),
    totalScore: num(item.totalScore),
    passScore: num(item.passScore),
    duration: num(item.durationMinutes ?? item.duration),
    // 契约考试不含参考人数与通过率（需由 /exams/{id}/attempts 汇总）
    participants: num(item.participants),
    passRate: num(item.passRate),
    publishedAt: formatDate(item.publishedAt),
    updatedAt: formatDate(item.updatedAt || item.createdAt)
  }
}

export function toExamList(payload) {
  const items = listOf(payload).map(toExamView)
  const withParticipants = items.filter(item => item.participants > 0)
  return {
    items,
    total: num(payload?.total, items.length),
    summary: {
      total: items.length,
      published: items.filter(item => item.status === 'PUBLISHED').length,
      draft: items.filter(item => item.status === 'DRAFT').length,
      questions: items.reduce((sum, item) => sum + item.questionCount, 0),
      avgPassRate: withParticipants.length
        ? round1(withParticipants.reduce((sum, item) => sum + item.passRate, 0) / withParticipants.length)
        : 0
    }
  }
}

function parseOptionsJson(value) {
  if (Array.isArray(value)) {
    return value.map((option, index) => ({
      key: option.key || String.fromCharCode(65 + index),
      text: option.text || option.label || ''
    }))
  }
  const text = String(value || '').trim()
  if (!text) {
    return []
  }
  try {
    const parsed = JSON.parse(text)
    return Array.isArray(parsed) ? parseOptionsJson(parsed) : []
  } catch {
    return []
  }
}

export function toQuestionView(item = {}) {
  return {
    id: item.id,
    type: QUESTION_TYPE_FROM_CONTRACT[item.questionType] || item.questionType || item.type || 'SINGLE',
    stem: item.stem || '',
    options: parseOptionsJson(item.optionsJson ?? item.options),
    answer: Array.isArray(item.answer) ? item.answer.join('') : (item.answer || ''),
    score: num(item.score),
    // 契约题目不含解析文本
    analysis: item.analysis || ''
  }
}

export function toQuestionList(payload) {
  const items = listOf(payload).map(toQuestionView)
  return {
    exam: payload?.exam ? toExamView(payload.exam) : null,
    items,
    total: num(payload?.total, items.length)
  }
}

export function toQuestionRequest(body = {}) {
  const type = body.type || body.questionType || 'SINGLE'
  const options = Array.isArray(body.options) ? body.options : []
  return {
    questionId: body.questionId || null,
    questionType: QUESTION_TYPE_TO_CONTRACT[type] || type,
    stem: body.stem,
    optionsJson: options.length ? JSON.stringify(options.map((option, index) => ({
      key: option.key || String.fromCharCode(65 + index),
      text: option.text || ''
    }))) : null,
    answer: Array.isArray(body.answer) ? body.answer.join('') : (body.answer || null),
    score: num(body.score, 5),
    difficulty: body.difficulty || 'MEDIUM'
  }
}

// ---------------------------------------------------------------- 证书

export function certificateStatusOf(item = {}) {
  const contractStatus = item.status || 'ISSUED'
  if (contractStatus === 'REVOKED') {
    return 'REVOKED'
  }
  const left = item.daysToExpire === null || item.daysToExpire === undefined
    ? daysLeft(formatDate(item.expiresOn || item.expireAt))
    : num(item.daysToExpire, null)
  if (contractStatus === 'EXPIRED') {
    return 'EXPIRED'
  }
  if (left === null) {
    return 'VALID'
  }
  if (left < 0) {
    return 'EXPIRED'
  }
  return left <= 30 ? 'EXPIRING' : 'VALID'
}

export function toCertificateView(item = {}) {
  const expireAt = formatDate(item.expiresOn || item.expireAt)
  const status = certificateStatusOf(item)
  const left = item.daysToExpire === null || item.daysToExpire === undefined
    ? daysLeft(expireAt)
    : num(item.daysToExpire, null)
  return {
    id: item.id,
    employeeId: item.employeeId || '',
    employeeName: item.employeeName || '',
    // 契约证书不含部门
    departmentName: '',
    certificateName: item.title || item.certificateName || '',
    certificateNo: item.certificateNo || '',
    issuer: item.issuer || '',
    courseTitle: item.courseTitle || '',
    issuedAt: formatDate(item.issuedAt),
    expireAt,
    status,
    statusLabel: certificateStatusMeta(status).label,
    daysLeft: left,
    remindedAt: formatDateTime(item.lastRemindedAt || item.remindedAt)
  }
}

export function toCertificateList(payload) {
  const items = listOf(payload).map(toCertificateView)
  return {
    items,
    total: num(payload?.total, items.length),
    summary: {
      total: items.length,
      valid: items.filter(item => item.status === 'VALID').length,
      expiring: items.filter(item => item.status === 'EXPIRING').length,
      expired: items.filter(item => item.status === 'EXPIRED').length,
      revoked: items.filter(item => item.status === 'REVOKED').length
    }
  }
}

// ---------------------------------------------------------------- 培训档案与合规

// 档案视图按员工聚合：契约 /records 是「员工 × 课程 × 班次」粒度
function aggregateRecords(rows) {
  const groups = new Map()
  rows.forEach(row => {
    const key = row.employeeId || 'unknown'
    if (!groups.has(key)) {
      groups.set(key, {
        employeeId: key,
        employeeName: row.employeeName || '',
        departmentName: '',
        positionName: '',
        completedHours: 0,
        lastTrainingAt: '',
        courseIds: new Set(),
        certificateIds: new Set(),
        records: []
      })
    }
    const group = groups.get(key)
    const hours = num(row.earnedHours)
    group.completedHours = round1(group.completedHours + hours)
    if (row.courseId) {
      group.courseIds.add(row.courseId)
    }
    if (row.certificateId) {
      group.certificateIds.add(row.certificateId)
    }
    const completedAt = formatDate(row.completedAt)
    if (completedAt > group.lastTrainingAt) {
      group.lastTrainingAt = completedAt
    }
    group.records.push({
      id: row.id || '',
      courseTitle: row.courseTitle || '',
      // 契约档案不含课程分类
      category: row.category || '',
      hours,
      score: num(row.finalScore),
      result: row.completionStatus === 'ABSENT'
        ? '缺勤'
        : row.passed === false
          ? '未通过'
          : row.completionStatus === 'COMPLETED' ? '通过' : '未完成',
      finishedAt: completedAt
    })
  })
  return [...groups.values()].map(group => {
    // 契约无必修学时口径：以已完成学时作为基数（缺口恒为 0，完成率 100），
    // 待契约补充 requiredHours 后改为真实必修口径。
    const requiredHours = group.completedHours
    return {
      employeeId: group.employeeId,
      employeeName: group.employeeName,
      departmentName: group.departmentName,
      positionName: group.positionName,
      requiredHours,
      completedHours: group.completedHours,
      courseCount: group.courseIds.size,
      certificateCount: group.certificateIds.size,
      lastTrainingAt: group.lastTrainingAt,
      completionRate: requiredHours ? round1((group.completedHours / requiredHours) * 100) : 0,
      gapHours: round1(Math.max(0, requiredHours - group.completedHours)),
      records: group.records
    }
  })
}

export function toTrainingRecordList(payload, options = {}) {
  const rows = listOf(payload)
  const keyword = String(options.keyword || '').trim().toLowerCase()
  const filtered = keyword
    ? rows.filter(row => String(row.employeeName || '').toLowerCase().includes(keyword))
    : rows
  const items = aggregateRecords(filtered)
  return {
    items,
    total: keyword ? items.length : num(payload?.total, items.length),
    summary: {
      employees: items.length,
      requiredHours: round1(items.reduce((sum, item) => sum + item.requiredHours, 0)),
      completedHours: round1(items.reduce((sum, item) => sum + item.completedHours, 0)),
      avgCompletion: items.length
        ? round1(items.reduce((sum, item) => sum + item.completionRate, 0) / items.length)
        : 0,
      courses: items.reduce((sum, item) => sum + item.courseCount, 0)
    }
  }
}

export function complianceStatusOf(row = {}) {
  const total = num(row.targetCount ?? row.totalEmployees)
  const completed = num(row.completedCount ?? row.completedEmployees)
  const rate = total ? (completed / total) * 100 : num(row.completionRate)
  const dueDate = formatDate(row.requiredBy || row.dueDate)
  const left = daysLeft(dueDate)
  if (left !== null && left < 0 && rate < 100) {
    return 'OVERDUE'
  }
  if (rate >= 90) {
    return 'ON_TRACK'
  }
  if (rate >= 75) {
    return 'AT_RISK'
  }
  return 'OVERDUE'
}

export function toComplianceView(item = {}) {
  const totalEmployees = num(item.targetCount ?? item.totalEmployees)
  const completedEmployees = num(item.completedCount ?? item.completedEmployees)
  const rate = num(
    item.completionRate,
    totalEmployees ? (completedEmployees / totalEmployees) * 100 : 0
  )
  return {
    id: item.id,
    name: item.name || '',
    // 契约 targetType ALL/DEPARTMENT → 视图规则类型 ANNUAL/ROLE
    ruleType: RULE_TYPE_FROM_TARGET_TYPE[item.targetType] || item.ruleType || 'ANNUAL',
    targetGroup: item.targetName || item.targetGroup
      || (item.targetType === 'ALL' ? '全体在职员工' : ''),
    // 契约一行对应一门必修课程
    requiredCourseCount: item.courseId ? 1 : num(item.requiredCourseCount),
    // 契约合规行不含必修学时
    requiredHours: num(item.requiredHours),
    totalEmployees,
    completedEmployees,
    // 契约不含逾期人数
    overdueEmployees: num(item.overdueEmployees),
    completionRate: round1(rate),
    status: complianceStatusOf(item),
    dueDate: formatDate(item.requiredBy || item.dueDate),
    lastRemindedAt: formatDateTime(item.lastRemindedAt),
    // 契约合规报告不含部门明细
    departments: listOf(item, ['departments']).map(row => ({
      name: row.name || row.departmentName || '',
      total: num(row.total),
      completed: num(row.completed),
      rate: num(row.rate, row.total ? (row.completed / row.total) * 100 : 0)
    }))
  }
}

export function toComplianceList(payload, options = {}) {
  const all = listOf(payload).map(toComplianceView)
  const status = options.status && options.status !== 'ALL' ? options.status : ''
  const items = status ? all.filter(item => item.status === status) : all
  const computedRate = round1(items.length
    ? items.reduce((sum, item) => sum + item.completionRate, 0) / items.length
    : 0)
  return {
    items,
    total: num(payload?.requirementCount, items.length),
    summary: {
      rules: items.length,
      employees: items.reduce((sum, item) => sum + item.totalEmployees, 0),
      completed: items.reduce((sum, item) => sum + item.completedEmployees, 0),
      overdue: items.reduce((sum, item) => sum + item.overdueEmployees, 0),
      // 契约报告给了整体完成率 overallRate，筛选后回落到可见行均值
      avgRate: status ? computedRate : round1(num(payload?.overallRate, computedRate))
    }
  }
}
