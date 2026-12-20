// 全面预算常量：权限点、版本状态、维度、检查级别与预警口径
// 真实模式接口位于 /api/fin/budget/**，与财务会计共用同一租户与登录态

export const BUDGET_PERMISSIONS = {
  READ: 'fin:budget:read',
  WRITE: 'fin:budget:write',
  APPROVE: 'fin:budget:approve'
}

export const BUDGET_PERMISSION_LABELS = {
  [BUDGET_PERMISSIONS.READ]: '查看全面预算',
  [BUDGET_PERMISSIONS.WRITE]: '编制与提交预算版本',
  [BUDGET_PERMISSIONS.APPROVE]: '审批与锁定预算版本'
}

export const BUDGET_SECTIONS = [
  { key: 'dashboard', label: '预算看板' },
  { key: 'models', label: '模型与版本' },
  { key: 'prepare', label: '按维度编制' },
  { key: 'variance', label: '执行与差异' },
  { key: 'checks', label: '预算检查' }
]

export const BUDGET_VERSION_STATUSES = [
  { value: 'DRAFT', label: '编制中', tone: 'gray' },
  { value: 'SUBMITTED', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '已批准', tone: 'info' },
  { value: 'LOCKED', label: '已锁定', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' }
]

export const BUDGET_VERSION_STATUS_MAP = BUDGET_VERSION_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const BUDGET_MODEL_STATUSES = [
  { value: 'ACTIVE', label: '执行中', tone: 'ok' },
  { value: 'DRAFT', label: '草拟中', tone: 'gray' },
  { value: 'ARCHIVED', label: '已归档', tone: 'gray' }
]

export const BUDGET_DIMENSIONS = [
  { key: 'DEPARTMENT', label: '部门' },
  { key: 'PROJECT', label: '项目' },
  { key: 'PERIOD', label: '期间' },
  { key: 'LEGAL_ENTITY', label: '法人主体' },
  { key: 'COST_CENTER', label: '成本中心' }
]

export const BUDGET_DIMENSION_MAP = BUDGET_DIMENSIONS.reduce((acc, item) => {
  acc[item.key] = item.label
  return acc
}, {})

export const BUDGET_CHECK_LEVELS = [
  { value: 'PASS', label: '通过', tone: 'ok' },
  { value: 'WARN', label: '预警', tone: 'warn' },
  { value: 'BLOCK', label: '阻断', tone: 'danger' }
]

export const BUDGET_CHECK_LEVEL_MAP = BUDGET_CHECK_LEVELS.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const BUDGET_ALERT_LEVELS = [
  { key: 'normal', label: '执行正常', tone: 'ok' },
  { key: 'warning', label: '接近上限', tone: 'warn' },
  { key: 'exceeded', label: '已超预算', tone: 'danger' }
]

export function budgetVersionStatusMeta(status) {
  return BUDGET_VERSION_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function budgetModelStatusMeta(status) {
  return BUDGET_MODEL_STATUSES.find(item => item.value === status)
    || { value: status, label: status || '未知', tone: 'gray' }
}

export function budgetCheckLevelMeta(level) {
  return BUDGET_CHECK_LEVEL_MAP[level] || { value: level, label: level || '未知', tone: 'gray' }
}

export function dimensionLabel(key) {
  return BUDGET_DIMENSION_MAP[key] || key
}

/** 预算执行率：(占用 + 实际) / 预算；预算为零时返回 0 */
export function executionRate(line) {
  const budget = Number(line?.budget) || 0
  if (budget <= 0) {
    return 0
  }
  const used = (Number(line?.occupied) || 0) + (Number(line?.actual) || 0)
  return used / budget
}

/** 执行预警：>100% 超预算，>=90% 接近上限 */
export function budgetAlert(line) {
  const rate = executionRate(line)
  if (rate >= 1) {
    return { key: 'exceeded', label: '已超预算', tone: 'danger', rate }
  }
  if (rate >= 0.9) {
    return { key: 'warning', label: '接近上限', tone: 'warn', rate }
  }
  return { key: 'normal', label: '执行正常', tone: 'ok', rate }
}

export function percentText(value, digits = 1) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '0.0%'
  }
  return `${(number * 100).toFixed(digits)}%`
}
