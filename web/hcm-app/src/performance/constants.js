// 绩效与目标常量：权限点、周期阶段、目标类型、评价类型与结果等级
// 真实模式接口统一位于 /api/hcm/performance/**，字段语义与后端契约保持同名

export const PERF_PERMISSIONS = {
  READ: 'hcm:perf:read',
  WRITE: 'hcm:perf:write',
  CLOSE: 'hcm:perf:close'
}

export const PERF_PERMISSION_LABELS = {
  [PERF_PERMISSIONS.READ]: '查看绩效与目标',
  [PERF_PERMISSIONS.WRITE]: '编辑目标与提交评价',
  [PERF_PERMISSIONS.CLOSE]: '校准、发布结果与关闭周期'
}

export const PERF_SECTIONS = [
  { key: 'cycles', label: '绩效周期' },
  { key: 'goals', label: '目标与 OKR' },
  { key: 'reviews', label: '评价表单' },
  { key: 'calibration', label: '校准与结果' }
]

export const CYCLE_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'ACTIVE', label: '执行中', tone: 'warn' },
  { value: 'GOAL_SETTING', label: '目标制定', tone: 'info' },
  { value: 'IN_PROGRESS', label: '执行中', tone: 'warn' },
  { value: 'SELF_REVIEW', label: '自评中', tone: 'info' },
  { value: 'MANAGER_REVIEW', label: '上级评价', tone: 'warn' },
  { value: 'CALIBRATION', label: '校准中', tone: 'warn' },
  { value: 'CLOSED', label: '已关闭', tone: 'gray' }
]

export const CYCLE_STATUS_MAP = CYCLE_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const CYCLE_TYPES = [
  { value: 'QUARTER', label: '季度' },
  { value: 'HALF_YEAR', label: '半年' },
  { value: 'ANNUAL', label: '年度' }
]

export const CYCLE_TYPE_MAP = CYCLE_TYPES.reduce((acc, item) => {
  acc[item.value] = item.label
  return acc
}, {})

export const GOAL_TYPES = [
  { value: 'OKR', label: 'OKR' },
  { value: 'KPI', label: 'KPI' },
  { value: 'MBO', label: '目标管理' }
]

export const GOAL_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'ACTIVE', label: '进行中', tone: 'info' },
  { value: 'ACHIEVED', label: '已达成', tone: 'ok' },
  { value: 'DONE', label: '已完成', tone: 'ok' },
  { value: 'CLOSED', label: '已关闭', tone: 'gray' }
]

export const GOAL_STATUS_MAP = GOAL_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const CONFIDENCES = [
  { value: 'ON_TRACK', label: '进展顺利', tone: 'ok' },
  { value: 'AT_RISK', label: '存在风险', tone: 'warn' },
  { value: 'OFF_TRACK', label: '已偏离', tone: 'danger' }
]

export const CONFIDENCE_MAP = CONFIDENCES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const REVIEW_TYPES = [
  { key: 'SELF', label: '自评', desc: '员工本人总结目标达成与关键贡献' },
  { key: 'MANAGER', label: '上级评', desc: '直属上级评价业绩、能力与价值观' },
  { key: 'PEER', label: '互评', desc: '协作方对合作方式与交付质量反馈' }
]

export const REVIEW_TYPE_MAP = REVIEW_TYPES.reduce((acc, item) => {
  acc[item.key] = item
  return acc
}, {})

export const REVIEW_STATUSES = [
  { value: 'PENDING', label: '待填写', tone: 'warn' },
  { value: 'DRAFT', label: '草稿', tone: 'info' },
  { value: 'SUBMITTED', label: '已提交', tone: 'ok' }
]

export const REVIEW_STATUS_MAP = REVIEW_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const RESULT_GRADES = [
  { value: 'S', label: 'S · 卓越', tone: 'ok' },
  { value: 'A', label: 'A · 优秀', tone: 'ok' },
  { value: 'B+', label: 'B+ · 良好', tone: 'info' },
  { value: 'B', label: 'B · 达标', tone: 'gray' },
  { value: 'C', label: 'C · 待改进', tone: 'warn' },
  { value: 'D', label: 'D · 不合格', tone: 'danger' }
]

export const GRADE_MAP = RESULT_GRADES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const RESULT_STATUSES = [
  { value: 'PENDING', label: '待校准', tone: 'warn' },
  { value: 'CALIBRATED', label: '已校准', tone: 'info' },
  { value: 'PUBLISHED', label: '已发布', tone: 'ok' }
]

export const RESULT_STATUS_MAP = RESULT_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const SCORE_DIMENSIONS = [
  { key: 'performance', label: '业绩达成' },
  { key: 'capability', label: '专业能力' },
  { key: 'values', label: '价值观' }
]

export const SCOPES = [
  { value: 'PERSONAL', label: '个人视图' },
  { value: 'TEAM', label: '团队视图' }
]

export function cycleStatusMeta(status) {
  return CYCLE_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function cycleTypeLabel(type) {
  return CYCLE_TYPE_MAP[type] || type || '周期'
}

export function goalStatusMeta(status) {
  return GOAL_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function confidenceMeta(value) {
  return CONFIDENCE_MAP[value] || { value, label: value || '进展顺利', tone: 'gray' }
}

export function reviewStatusMeta(status) {
  return REVIEW_STATUS_MAP[status] || { value: status, label: status || '待填写', tone: 'gray' }
}

export function gradeMeta(value) {
  return GRADE_MAP[value] || { value, label: value || '—', tone: 'gray' }
}

export function resultStatusMeta(status) {
  return RESULT_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function requiredPermissionLabel(permission) {
  return PERF_PERMISSION_LABELS[permission] || permission
}
