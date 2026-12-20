// 应收与收入常量：权限点、发票/收款状态、账龄区间与催收级别
// 真实模式接口统一位于 /api/fin/ar/**，与财务会计共用同一租户与登录态

export const AR_PERMISSIONS = {
  READ: 'fin:ar:read',
  WRITE: 'fin:ar:write',
  ISSUE: 'fin:ar:issue',
  RECEIPT: 'fin:ar:receipt'
}

export const AR_PERMISSION_LABELS = {
  [AR_PERMISSIONS.READ]: '查看应收与收入',
  [AR_PERMISSIONS.WRITE]: '维护客户与销售发票',
  [AR_PERMISSIONS.ISSUE]: '确认开票（收入确认）',
  [AR_PERMISSIONS.RECEIPT]: '登记收款单与核销'
}

export const AR_SECTIONS = [
  { key: 'dashboard', label: '应收看板' },
  { key: 'customers', label: '客户主数据' },
  { key: 'invoices', label: '销售发票' },
  { key: 'receipts', label: '收款与核销' },
  { key: 'aging', label: '账龄分析' },
  { key: 'collections', label: '催收提醒' }
]

export const AR_INVOICE_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'ISSUED', label: '已开票', tone: 'info' },
  { value: 'PARTIAL', label: '部分收款', tone: 'warn' },
  { value: 'PAID', label: '已收款', tone: 'ok' },
  { value: 'OVERDUE', label: '已逾期', tone: 'danger' },
  { value: 'VOID', label: '已作废', tone: 'gray' }
]

export const AR_INVOICE_STATUS_MAP = AR_INVOICE_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const AR_RECEIPT_STATUSES = [
  { value: 'DRAFT', label: '待核销', tone: 'warn' },
  { value: 'PARTIAL', label: '部分核销', tone: 'info' },
  { value: 'ALLOCATED', label: '已核销', tone: 'ok' }
]

export const AR_RECEIPT_STATUS_MAP = AR_RECEIPT_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const AR_RECEIPT_METHODS = [
  { value: 'BANK', label: '银行转账' },
  { value: 'ACCEPTANCE', label: '银行承兑' },
  { value: 'CASH', label: '现金' },
  { value: 'OFFSET', label: '冲抵' },
  { value: 'OTHER', label: '其他' }
]

export const AR_RECEIPT_METHOD_MAP = AR_RECEIPT_METHODS.reduce((acc, item) => {
  acc[item.value] = item.label
  return acc
}, {})

export const AR_CUSTOMER_LEVELS = [
  { value: 'A', label: '战略客户', tone: 'ok' },
  { value: 'B', label: '重点客户', tone: 'info' },
  { value: 'C', label: '普通客户', tone: 'gray' }
]

export const AR_CUSTOMER_LEVEL_MAP = AR_CUSTOMER_LEVELS.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const AR_CUSTOMER_STATUSES = [
  { value: 'ACTIVE', label: '合作中', tone: 'ok' },
  { value: 'FROZEN', label: '已冻结', tone: 'danger' }
]

export const AR_AGING_BUCKETS = [
  { key: 'CURRENT', label: '未到期', tone: 'ok' },
  { key: 'D1_30', label: '逾期 1-30 天', tone: 'info' },
  { key: 'D31_60', label: '逾期 31-60 天', tone: 'warn' },
  { key: 'D61_90', label: '逾期 61-90 天', tone: 'warn' },
  { key: 'D90_PLUS', label: '逾期 90 天以上', tone: 'danger' }
]

export const AR_COLLECTION_LEVELS = [
  { value: 'NORMAL', label: '常规提醒', tone: 'info' },
  { value: 'URGENT', label: '重点催收', tone: 'warn' },
  { value: 'ESCALATED', label: '升级处理', tone: 'danger' }
]

export const AR_COLLECTION_LEVEL_MAP = AR_COLLECTION_LEVELS.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const AR_COLLECTION_STATUSES = [
  { value: 'OPEN', label: '待跟进', tone: 'warn' },
  { value: 'PROMISED', label: '已承诺回款', tone: 'info' },
  { value: 'ESCALATED', label: '已升级', tone: 'danger' },
  { value: 'CLOSED', label: '已关闭', tone: 'ok' }
]

export const AR_COLLECTION_STATUS_MAP = AR_COLLECTION_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const AR_PAGE_SIZE = 10

export function arInvoiceStatusMeta(status) {
  return AR_INVOICE_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function arReceiptStatusMeta(status) {
  return AR_RECEIPT_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function arCustomerLevelMeta(level) {
  return AR_CUSTOMER_LEVEL_MAP[level] || { value: level, label: level || '普通客户', tone: 'gray' }
}

export function arCustomerStatusMeta(status) {
  return AR_CUSTOMER_STATUSES.find(item => item.value === status)
    || { value: status, label: status || '未知', tone: 'gray' }
}

export function arCollectionLevelMeta(level) {
  return AR_COLLECTION_LEVEL_MAP[level] || { value: level, label: level || '常规提醒', tone: 'info' }
}

export function arCollectionStatusMeta(status) {
  return AR_COLLECTION_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function arReceiptMethodLabel(method) {
  return AR_RECEIPT_METHOD_MAP[method] || method || '银行转账'
}

/** 信用额度占用比例，超过 1 表示已超额 */
export function creditUsage(customer) {
  const limit = Number(customer?.creditLimit) || 0
  if (limit <= 0) {
    return 0
  }
  return (Number(customer?.usedCredit) || 0) / limit
}

export function creditState(customer) {
  const usage = creditUsage(customer)
  if (usage >= 1) {
    return { key: 'exceeded', label: '已超信用额度', tone: 'danger', usage }
  }
  if (usage >= 0.8) {
    return { key: 'warning', label: '接近信用额度', tone: 'warn', usage }
  }
  return { key: 'normal', label: '额度正常', tone: 'ok', usage }
}
