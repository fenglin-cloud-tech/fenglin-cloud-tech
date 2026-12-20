// 订阅计费枚举与中文文案：取值严格对齐设计文档 02/04 的附录枚举
export const SUBSCRIPTION_STATUSES = [
  'TRIAL',
  'ACTIVE',
  'PAST_DUE',
  'SUSPENDED',
  'CANCELLED',
  'EXPIRED'
]

export const BILL_STATUSES = ['DRAFT', 'ISSUED', 'PARTIALLY_PAID', 'PAID', 'OVERDUE', 'VOID']

export const INVOICE_STATUSES = ['APPLIED', 'ISSUED', 'SENT', 'VOID']

const LABELS = {
  // 订阅
  TRIAL: '试用中',
  ACTIVE: '生效中',
  PAST_DUE: '已逾期',
  SUSPENDED: '已停用',
  CANCELLED: '已取消',
  EXPIRED: '已过期',
  // 账单
  DRAFT: '草稿',
  ISSUED: '已出账',
  PARTIALLY_PAID: '部分收款',
  PAID: '已结清',
  OVERDUE: '已逾期',
  VOID: '已作废',
  // 发票
  APPLIED: '已申请',
  SENT: '已发送',
  // 收款
  REGISTERED: '已登记',
  CONFIRMED: '已确认',
  REVERSED: '已冲正',
  // 开通编排
  PROVISIONING: '开通中',
  PROVISIONED: '已完成',
  PROVISION_FAILED: '开通失败',
  // 步骤
  PENDING: '待执行',
  RUNNING: '执行中',
  DONE: '已完成',
  FAILED: '已失败',
  SKIPPED: '已跳过',
  // 套餐版本
  PUBLISHED: '已发布',
  DEPRECATED: '已弃用',
  // 租户
  FROZEN: '已冻结',
  TERMINATED: '已终止'
}

const TONES = {
  TRIAL: 'warn',
  ACTIVE: 'ok',
  PAST_DUE: 'warn',
  SUSPENDED: 'danger',
  CANCELLED: 'gray',
  EXPIRED: 'danger',
  DRAFT: 'gray',
  ISSUED: 'info',
  PARTIALLY_PAID: 'warn',
  PAID: 'ok',
  OVERDUE: 'danger',
  VOID: 'gray',
  APPLIED: 'warn',
  SENT: 'ok',
  REGISTERED: 'warn',
  CONFIRMED: 'ok',
  REVERSED: 'gray',
  PROVISIONING: 'warn',
  PROVISIONED: 'ok',
  PROVISION_FAILED: 'danger',
  PENDING: 'gray',
  RUNNING: 'warn',
  DONE: 'ok',
  FAILED: 'danger',
  SKIPPED: 'gray',
  PUBLISHED: 'ok',
  DEPRECATED: 'gray',
  FROZEN: 'danger',
  TERMINATED: 'gray'
}

export function statusLabel(status) {
  return LABELS[status] || status || '—'
}

export function statusTone(status) {
  return TONES[status] || 'gray'
}

const INVOICE_LABELS = {
  APPLIED: '已申请',
  ISSUED: '已开具',
  SENT: '已发送',
  VOID: '已作废'
}

export function invoiceStatusLabel(status) {
  return INVOICE_LABELS[status] || status || '—'
}

export const EDITION_LABELS = {
  BASIC: '基础版 BASIC',
  PRO: '专业版 PRO',
  ULTIMATE: '旗舰版 ULTIMATE',
  INTERNAL: '内部版 INTERNAL'
}

export const BILLING_CYCLE_LABELS = {
  MONTH: '按月',
  YEAR: '按年'
}

export const PAYMENT_METHODS = [
  { value: 'BANK_TRANSFER', label: '银行转账' },
  { value: 'ALIPAY', label: '支付宝' },
  { value: 'WECHAT', label: '微信支付' },
  { value: 'OFFLINE', label: '线下汇款' },
  { value: 'OTHER', label: '其他' }
]

export const INVOICE_TYPES = [
  { value: 'VAT_SPECIAL', label: '增值税专用发票' },
  { value: 'VAT_NORMAL', label: '增值税普通发票' },
  { value: 'ELECTRONIC', label: '电子发票' }
]

export const EFFECTIVE_MODES = [
  { value: 'IMMEDIATE', label: '立即生效' },
  { value: 'NEXT_PERIOD', label: '下期生效' }
]

// 计量项口径来自设计文档 02 §3.1；本期做实/留桩在 UI 中明确标注
export const METER_META = {
  seat_active: { label: '活跃席位', aggregation: 'MAX', resetPeriod: 'MONTH', enforcement: 'HARD', live: true },
  unit_subscribed: { label: '已订阅单元', aggregation: 'MAX', resetPeriod: 'MONTH', enforcement: 'HARD', live: true },
  api_calls: { label: 'API 调用', aggregation: 'SUM', resetPeriod: 'MONTH', enforcement: 'SOFT', live: false },
  storage_gb: { label: '存储占用（GB）', aggregation: 'MAX', resetPeriod: 'MONTH', enforcement: 'SOFT', live: false },
  event_pushes: { label: '事件推送', aggregation: 'SUM', resetPeriod: 'MONTH', enforcement: 'NONE', live: false },
  workflow_instances: { label: '流程实例', aggregation: 'SUM', resetPeriod: 'MONTH', enforcement: 'SOFT', live: false }
}

export function meterLabel(code) {
  return METER_META[code]?.label || code
}
