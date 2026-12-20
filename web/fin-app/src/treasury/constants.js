// 资金与银企常量：权限点、账户/计划/指令/票据/归集状态
// 真实模式接口位于 /api/fin/treasury/**，与财务会计共用同一租户与登录态

export const TREASURY_PERMISSIONS = {
  READ: 'fin:treasury:read',
  WRITE: 'fin:treasury:write',
  EXECUTE: 'fin:treasury:execute'
}

export const TREASURY_PERMISSION_LABELS = {
  [TREASURY_PERMISSIONS.READ]: '查看资金与银企',
  [TREASURY_PERMISSIONS.WRITE]: '维护资金计划与收付款指令',
  [TREASURY_PERMISSIONS.EXECUTE]: '执行银企直连指令'
}

export const TREASURY_SECTIONS = [
  { key: 'dashboard', label: '资金看板' },
  { key: 'accounts', label: '银行账户' },
  { key: 'plans', label: '资金计划' },
  { key: 'instructions', label: '收付款指令' },
  { key: 'positions', label: '头寸与余额' },
  { key: 'bills', label: '票据管理' },
  { key: 'sweep', label: '归集视图' }
]

export const TREASURY_ACCOUNT_TYPES = [
  { value: 'BASIC', label: '基本存款账户', tone: 'info' },
  { value: 'GENERAL', label: '一般存款账户', tone: 'ok' },
  { value: 'SPECIAL', label: '专用存款账户', tone: 'warn' },
  { value: 'TEMP', label: '临时存款账户', tone: 'gray' }
]

export const TREASURY_ACCOUNT_TYPE_MAP = TREASURY_ACCOUNT_TYPES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const TREASURY_ACCOUNT_STATUSES = [
  { value: 'ACTIVE', label: '正常', tone: 'ok' },
  { value: 'FROZEN', label: '冻结', tone: 'danger' },
  { value: 'CLOSED', label: '已销户', tone: 'gray' }
]

export const TREASURY_ACCOUNT_STATUS_MAP = TREASURY_ACCOUNT_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const TREASURY_PLAN_STATUSES = [
  { value: 'DRAFT', label: '编制中', tone: 'gray' },
  { value: 'SUBMITTED', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '已批准', tone: 'ok' }
]

export const TREASURY_PLAN_STATUS_MAP = TREASURY_PLAN_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const TREASURY_PLAN_CATEGORIES = [
  { value: 'OPERATING', label: '经营活动' },
  { value: 'INVESTING', label: '投资活动' },
  { value: 'FINANCING', label: '筹资活动' }
]

export const TREASURY_INSTRUCTION_TYPES = [
  { value: 'PAYMENT', label: '付款指令', tone: 'danger' },
  { value: 'RECEIPT', label: '收款指令', tone: 'ok' }
]

export const TREASURY_INSTRUCTION_TYPE_MAP = TREASURY_INSTRUCTION_TYPES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const TREASURY_INSTRUCTION_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'PENDING', label: '待执行', tone: 'warn' },
  { value: 'EXECUTED', label: '已执行', tone: 'ok' },
  { value: 'FAILED', label: '执行失败', tone: 'danger' },
  { value: 'CANCELLED', label: '已取消', tone: 'gray' }
]

export const TREASURY_INSTRUCTION_STATUS_MAP = TREASURY_INSTRUCTION_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const TREASURY_PAY_METHODS = [
  { value: 'WIRE', label: '银企直连汇款' },
  { value: 'BATCH', label: '批量代发' },
  { value: 'BILL', label: '票据支付' },
  { value: 'INTERNAL', label: '内部转账' }
]

export const TREASURY_BILL_TYPES = [
  { value: 'BANK_ACCEPTANCE', label: '银行承兑汇票', tone: 'info' },
  { value: 'COMMERCIAL_ACCEPTANCE', label: '商业承兑汇票', tone: 'warn' },
  { value: 'LETTER_OF_CREDIT', label: '信用证', tone: 'ok' }
]

export const TREASURY_BILL_TYPE_MAP = TREASURY_BILL_TYPES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const TREASURY_BILL_STATUSES = [
  { value: 'IN_STOCK', label: '在库', tone: 'info' },
  { value: 'DISCOUNTED', label: '已贴现', tone: 'ok' },
  { value: 'ENDORSED', label: '已背书', tone: 'warn' },
  { value: 'MATURED', label: '已到期', tone: 'gray' }
]

export const TREASURY_BILL_STATUS_MAP = TREASURY_BILL_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export function treasuryAccountTypeMeta(type) {
  return TREASURY_ACCOUNT_TYPE_MAP[type] || { value: type, label: type || '账户', tone: 'gray' }
}

export function treasuryAccountStatusMeta(status) {
  return TREASURY_ACCOUNT_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function treasuryPlanStatusMeta(status) {
  return TREASURY_PLAN_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function treasuryPlanCategoryLabel(category) {
  return TREASURY_PLAN_CATEGORIES.find(item => item.value === category)?.label || category || '其他'
}

export function treasuryInstructionTypeMeta(type) {
  return TREASURY_INSTRUCTION_TYPE_MAP[type] || { value: type, label: type || '指令', tone: 'gray' }
}

export function treasuryInstructionStatusMeta(status) {
  return TREASURY_INSTRUCTION_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function treasuryPayMethodLabel(method) {
  return TREASURY_PAY_METHODS.find(item => item.value === method)?.label || method || '未填写'
}

export function treasuryBillTypeMeta(type) {
  return TREASURY_BILL_TYPE_MAP[type] || { value: type, label: type || '票据', tone: 'gray' }
}

export function treasuryBillStatusMeta(status) {
  return TREASURY_BILL_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}
