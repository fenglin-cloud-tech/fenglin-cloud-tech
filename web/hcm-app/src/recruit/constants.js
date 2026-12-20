// 招聘与人才常量：权限点、招聘阶段、需求 / 面试 / Offer 状态
// 真实模式接口统一位于 /api/hcm/recruit/**，字段语义与工作台应用清单保持一致

export const RECRUIT_PERMISSIONS = {
  READ: 'hcm:recruit:read',
  WRITE: 'hcm:recruit:write',
  APPROVE: 'hcm:recruit:approve'
}

export const RECRUIT_PERMISSION_LABELS = {
  [RECRUIT_PERMISSIONS.READ]: '查看招聘与人才',
  [RECRUIT_PERMISSIONS.WRITE]: '维护招聘需求、候选人与面试',
  [RECRUIT_PERMISSIONS.APPROVE]: '审批 Offer 与录用'
}

export const RECRUIT_SECTIONS = [
  { key: 'requisitions', label: '招聘需求' },
  { key: 'pipeline', label: '候选人管道' },
  { key: 'interviews', label: '面试安排' },
  { key: 'offers', label: 'Offer 审批' }
]

// 候选人管道阶段：按顺序流转，看板列与流转动作共用
export const PIPELINE_STAGES = [
  { key: 'NEW', label: '新简历', tone: 'info', hint: '待简历筛选' },
  { key: 'SCREENING', label: '初筛', tone: 'warn', hint: 'HR 电话/视频初筛' },
  { key: 'INTERVIEW', label: '面试中', tone: 'info', hint: '业务与 HR 面试' },
  { key: 'OFFER', label: 'Offer 审批', tone: 'warn', hint: '待审批与发放' },
  { key: 'ONBOARD', label: '待入职', tone: 'ok', hint: '可转员工建档' },
  { key: 'HIRED', label: '已入职', tone: 'ok', hint: '已完成入职' }
]

export const STAGE_MAP = PIPELINE_STAGES.reduce((acc, item) => {
  acc[item.key] = item
  return acc
}, {})

export const REQUISITION_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'OPEN', label: '招聘中', tone: 'ok' },
  { value: 'PAUSED', label: '已暂停', tone: 'warn' },
  { value: 'CLOSED', label: '已关闭', tone: 'gray' }
]

export const REQUISITION_STATUS_MAP = REQUISITION_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const PRIORITIES = [
  { value: 'HIGH', label: '高', tone: 'danger' },
  { value: 'MEDIUM', label: '中', tone: 'warn' },
  { value: 'LOW', label: '低', tone: 'gray' }
]

export const PRIORITY_MAP = PRIORITIES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const INTERVIEW_STATUSES = [
  { value: 'SCHEDULED', label: '待面试', tone: 'warn' },
  { value: 'COMPLETED', label: '已完成', tone: 'ok' },
  { value: 'CANCELED', label: '已取消', tone: 'gray' }
]

export const INTERVIEW_STATUS_MAP = INTERVIEW_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const INTERVIEW_RESULTS = [
  { value: 'PENDING', label: '待反馈', tone: 'gray' },
  { value: 'PASS', label: '通过', tone: 'ok' },
  { value: 'HOLD', label: '待定', tone: 'warn' },
  { value: 'FAIL', label: '不通过', tone: 'danger' }
]

export const INTERVIEW_RESULT_MAP = INTERVIEW_RESULTS.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const INTERVIEW_TYPES = [
  { value: 'PHONE', label: '电话初筛' },
  { value: 'TECH', label: '技术面' },
  { value: 'MANAGER', label: '主管面' },
  { value: 'HR', label: 'HR 面' },
  { value: 'FINAL', label: '综合面' }
]

export const INTERVIEW_TYPE_MAP = INTERVIEW_TYPES.reduce((acc, item) => {
  acc[item.value] = item.label
  return acc
}, {})

export const OFFER_STATUSES = [
  { value: 'PENDING_APPROVAL', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '已通过', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' },
  { value: 'ACCEPTED', label: '已接受', tone: 'ok' },
  { value: 'DECLINED', label: '已拒绝', tone: 'gray' }
]

export const OFFER_STATUS_MAP = OFFER_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const CANDIDATE_SOURCES = ['内推', '猎头', '招聘官网', '招聘平台', '校园招聘']

export const CHANNELS = ['社会招聘', '校园招聘', '内部竞聘']

export const PAGE_SIZE = 10

export function stageMeta(key) {
  return STAGE_MAP[key] || { key, label: key || '未知', tone: 'gray', hint: '' }
}

export function stageIndex(key) {
  return PIPELINE_STAGES.findIndex(item => item.key === key)
}

export function nextStage(key) {
  const index = stageIndex(key)
  if (index < 0 || index >= PIPELINE_STAGES.length - 1) {
    return ''
  }
  return PIPELINE_STAGES[index + 1].key
}

export function requisitionStatusMeta(status) {
  return REQUISITION_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function priorityMeta(priority) {
  return PRIORITY_MAP[priority] || { value: priority, label: priority || '中', tone: 'gray' }
}

export function interviewStatusMeta(status) {
  return INTERVIEW_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function interviewResultMeta(result) {
  return INTERVIEW_RESULT_MAP[result] || { value: result, label: result || '待反馈', tone: 'gray' }
}

export function offerStatusMeta(status) {
  return OFFER_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function interviewTypeLabel(type) {
  return INTERVIEW_TYPE_MAP[type] || type || '面试'
}

export function requiredPermissionLabel(permission) {
  return RECRUIT_PERMISSION_LABELS[permission] || permission
}
