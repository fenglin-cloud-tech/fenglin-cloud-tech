// 培训与学习常量：权限点、页签、状态与统计口径
// 真实模式接口统一位于 /api/hcm/training/**，字段语义按 ecosystem/contracts/openapi/hcm.yaml 对齐
// 契约与 IAM 迁移（backend/platform/iam V32__training_permissions.sql）只授予 read / write / publish：
// APPROVE、MANAGE 保留为视图可读别名，取值统一指向 hcm:training:publish，避免按钮永远不可用。

export const TRAINING_PERMISSIONS = {
  READ: 'hcm:training:read',
  WRITE: 'hcm:training:write',
  PUBLISH: 'hcm:training:publish',
  APPROVE: 'hcm:training:publish',
  MANAGE: 'hcm:training:publish'
}

export const TRAINING_PERMISSION_LABELS = {
  [TRAINING_PERMISSIONS.READ]: '查看培训与学习',
  [TRAINING_PERMISSIONS.WRITE]: '维护课程、讲师、计划、班次与签到',
  [TRAINING_PERMISSIONS.PUBLISH]: '审批计划与报名、发布课程考试、发放证书'
}

export const TRAINING_SECTIONS = [
  { key: 'courses', label: '课程与课件' },
  { key: 'instructors', label: '讲师' },
  { key: 'plans', label: '培训计划与预算' },
  { key: 'enrollments', label: '报名与审批' },
  { key: 'sessions', label: '班次排课' },
  { key: 'checkins', label: '签到与学时' },
  { key: 'exams', label: '考试与题库' },
  { key: 'certificates', label: '证书与到期提醒' },
  { key: 'records', label: '培训档案与学时统计' },
  { key: 'compliance', label: '合规完成率' }
]

export const COURSE_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'PUBLISHED', label: '已发布', tone: 'ok' },
  { value: 'ARCHIVED', label: '已归档', tone: 'gray' }
]

export const COURSE_STATUS_MAP = COURSE_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const COURSE_CATEGORIES = [
  { value: 'ONBOARDING', label: '新员工培训' },
  { value: 'PROFESSIONAL', label: '专业技能' },
  { value: 'LEADERSHIP', label: '管理领导力' },
  { value: 'COMPLIANCE', label: '合规与安全' },
  { value: 'GENERAL', label: '通用素养' }
]

export const COURSE_CATEGORY_MAP = COURSE_CATEGORIES.reduce((acc, item) => {
  acc[item.value] = item.label
  return acc
}, {})

export const COURSE_FORMATS = [
  { value: 'LIVE', label: '线上直播' },
  { value: 'OFFLINE', label: '线下面授' },
  { value: 'BLENDED', label: '混合式' },
  { value: 'RECORDED', label: '录播课程' }
]

export const COURSE_FORMAT_MAP = COURSE_FORMATS.reduce((acc, item) => {
  acc[item.value] = item.label
  return acc
}, {})

export const MATERIAL_TYPES = [
  { value: 'SLIDE', label: '课件' },
  { value: 'VIDEO', label: '视频' },
  { value: 'DOC', label: '文档' },
  { value: 'QUIZ', label: '练习' }
]

export const MATERIAL_TYPE_MAP = MATERIAL_TYPES.reduce((acc, item) => {
  acc[item.value] = item.label
  return acc
}, {})

export const INSTRUCTOR_TYPES = [
  { value: 'INTERNAL', label: '内部讲师', tone: 'info' },
  { value: 'EXTERNAL', label: '外部讲师', tone: 'gray' }
]

export const PLAN_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'PENDING', label: '审批中', tone: 'warn' },
  { value: 'APPROVED', label: '已批准', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' },
  { value: 'CLOSED', label: '已关闭', tone: 'gray' }
]

export const PLAN_STATUS_MAP = PLAN_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const ENROLLMENT_STATUSES = [
  { value: 'PENDING', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '已通过', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' },
  { value: 'CANCELED', label: '已取消', tone: 'gray' },
  { value: 'COMPLETED', label: '已完成', tone: 'info' }
]

export const ENROLLMENT_STATUS_MAP = ENROLLMENT_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const SESSION_STATUSES = [
  { value: 'PLANNED', label: '待开课', tone: 'info' },
  { value: 'ONGOING', label: '进行中', tone: 'warn' },
  { value: 'FINISHED', label: '已结束', tone: 'ok' },
  { value: 'CANCELED', label: '已取消', tone: 'gray' }
]

export const SESSION_STATUS_MAP = SESSION_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const CHECKIN_STATUSES = [
  { value: 'PENDING', label: '待签到', tone: 'gray' },
  { value: 'SIGNED', label: '已签到', tone: 'ok' },
  { value: 'LATE', label: '迟到', tone: 'warn' },
  { value: 'ABSENT', label: '缺勤', tone: 'danger' }
]

export const CHECKIN_STATUS_MAP = CHECKIN_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const CHECKIN_METHODS = ['扫码签到', '人脸识别', '线下点名', '手动补录']

export const EXAM_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'PUBLISHED', label: '已发布', tone: 'ok' },
  { value: 'CLOSED', label: '已结束', tone: 'gray' }
]

export const EXAM_STATUS_MAP = EXAM_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const QUESTION_TYPES = [
  { value: 'SINGLE', label: '单选题' },
  { value: 'MULTIPLE', label: '多选题' },
  { value: 'JUDGE', label: '判断题' }
]

export const QUESTION_TYPE_MAP = QUESTION_TYPES.reduce((acc, item) => {
  acc[item.value] = item.label
  return acc
}, {})

export const CERTIFICATE_STATUSES = [
  { value: 'VALID', label: '有效', tone: 'ok' },
  { value: 'EXPIRING', label: '即将到期', tone: 'warn' },
  { value: 'EXPIRED', label: '已过期', tone: 'danger' },
  { value: 'REVOKED', label: '已吊销', tone: 'gray' }
]

export const CERTIFICATE_STATUS_MAP = CERTIFICATE_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const COMPLIANCE_RULE_TYPES = [
  { value: 'ANNUAL', label: '年度必修' },
  { value: 'ROLE', label: '岗位必修' },
  { value: 'SAFETY', label: '安全合规' }
]

export const COMPLIANCE_STATUSES = [
  { value: 'ON_TRACK', label: '达标', tone: 'ok' },
  { value: 'AT_RISK', label: '预警', tone: 'warn' },
  { value: 'OVERDUE', label: '逾期', tone: 'danger' }
]

export const COMPLIANCE_STATUS_MAP = COMPLIANCE_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export function courseStatusMeta(status) {
  return COURSE_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function planStatusMeta(status) {
  return PLAN_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function enrollmentStatusMeta(status) {
  return ENROLLMENT_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function sessionStatusMeta(status) {
  return SESSION_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function checkinStatusMeta(status) {
  return CHECKIN_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function examStatusMeta(status) {
  return EXAM_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function certificateStatusMeta(status) {
  return CERTIFICATE_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function complianceStatusMeta(status) {
  return COMPLIANCE_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function courseCategoryLabel(value) {
  return COURSE_CATEGORY_MAP[value] || value || '未分类'
}

export function courseFormatLabel(value) {
  return COURSE_FORMAT_MAP[value] || value || '—'
}

export function requiredPermissionLabel(permission) {
  return TRAINING_PERMISSION_LABELS[permission] || permission
}

export function daysLeft(expireAt) {
  if (!expireAt) {
    return null
  }
  const target = new Date(`${String(expireAt).slice(0, 10)}T00:00:00`)
  if (Number.isNaN(target.getTime())) {
    return null
  }
  const today = new Date()
  const start = new Date(today.getFullYear(), today.getMonth(), today.getDate())
  return Math.round((target.getTime() - start.getTime()) / 86400000)
}

export function expiryText(expireAt) {
  const left = daysLeft(expireAt)
  if (left === null) {
    return '长期有效'
  }
  if (left < 0) {
    return `已过期 ${Math.abs(left)} 天`
  }
  if (left === 0) {
    return '今日到期'
  }
  return `${left} 天后到期`
}
