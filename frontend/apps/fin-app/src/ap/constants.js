// 应付与结算常量：权限点、采购发票/付款状态、账龄区间与预付款状态
// 真实模式接口统一位于 /api/fin/ap/**，与财务会计共用同一租户与登录态

export const AP_PERMISSIONS = {
  READ: 'fin:ap:read',
  WRITE: 'fin:ap:write',
  REGISTER: 'fin:ap:register',
  PAYMENT: 'fin:ap:payment'
}

export const AP_PERMISSION_LABELS = {
  [AP_PERMISSIONS.READ]: '查看应付与结算',
  [AP_PERMISSIONS.WRITE]: '维护供应商与采购发票',
  [AP_PERMISSIONS.REGISTER]: '登记采购发票（认证入账）',
  [AP_PERMISSIONS.PAYMENT]: '登记付款单、预付款与核销'
}

export const AP_SECTIONS = [
  { key: 'dashboard', label: '应付看板' },
  { key: 'suppliers', label: '供应商主数据' },
  { key: 'invoices', label: '采购发票' },
  { key: 'payments', label: '付款与核销' },
  { key: 'aging', label: '账龄分析' },
  { key: 'prepayments', label: '预付款' }
]

export const AP_INVOICE_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'REGISTERED', label: '已登记', tone: 'info' },
  { value: 'PARTIAL', label: '部分付款', tone: 'warn' },
  { value: 'PAID', label: '已付清', tone: 'ok' },
  { value: 'OVERDUE', label: '已逾期', tone: 'danger' },
  { value: 'VOID', label: '已作废', tone: 'gray' }
]

export const AP_INVOICE_STATUS_MAP = AP_INVOICE_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const AP_PAYMENT_STATUSES = [
  { value: 'DRAFT', label: '待核销', tone: 'warn' },
  { value: 'PARTIAL', label: '部分核销', tone: 'info' },
  { value: 'ALLOCATED', label: '已核销', tone: 'ok' }
]

export const AP_PAYMENT_STATUS_MAP = AP_PAYMENT_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const AP_PAYMENT_METHODS = [
  { value: 'BANK', label: '银行转账' },
  { value: 'ACCEPTANCE', label: '银行承兑' },
  { value: 'CASH', label: '现金' },
  { value: 'OFFSET', label: '冲抵' },
  { value: 'OTHER', label: '其他' }
]

export const AP_PAYMENT_METHOD_MAP = AP_PAYMENT_METHODS.reduce((acc, item) => {
  acc[item.value] = item.label
  return acc
}, {})

export const AP_SUPPLIER_CATEGORIES = [
  { value: 'MATERIAL', label: '材料' },
  { value: 'SERVICE', label: '服务' },
  { value: 'EQUIPMENT', label: '设备' },
  { value: 'LOGISTICS', label: '物流' }
]

export const AP_SUPPLIER_CATEGORY_MAP = AP_SUPPLIER_CATEGORIES.reduce((acc, item) => {
  acc[item.value] = item.label
  return acc
}, {})

export const AP_SUPPLIER_STATUSES = [
  { value: 'ACTIVE', label: '合作中', tone: 'ok' },
  { value: 'FROZEN', label: '已冻结', tone: 'danger' }
]

export const AP_AGING_BUCKETS = [
  { key: 'CURRENT', label: '未到期', tone: 'ok' },
  { key: 'D1_30', label: '逾期 1-30 天', tone: 'info' },
  { key: 'D31_60', label: '逾期 31-60 天', tone: 'warn' },
  { key: 'D61_90', label: '逾期 61-90 天', tone: 'warn' },
  { key: 'D90_PLUS', label: '逾期 90 天以上', tone: 'danger' }
]

export const AP_PREPAYMENT_STATUSES = [
  { value: 'OPEN', label: '待核销', tone: 'warn' },
  { value: 'PARTIAL', label: '部分核销', tone: 'info' },
  { value: 'APPLIED', label: '已核销', tone: 'ok' }
]

export const AP_PREPAYMENT_STATUS_MAP = AP_PREPAYMENT_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const AP_PAGE_SIZE = 10

export function apInvoiceStatusMeta(status) {
  return AP_INVOICE_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function apPaymentStatusMeta(status) {
  return AP_PAYMENT_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function apPaymentMethodLabel(method) {
  return AP_PAYMENT_METHOD_MAP[method] || method || '银行转账'
}

export function apSupplierCategoryLabel(category) {
  return AP_SUPPLIER_CATEGORY_MAP[category] || category || '材料'
}

export function apSupplierStatusMeta(status) {
  return AP_SUPPLIER_STATUSES.find(item => item.value === status)
    || { value: status, label: status || '未知', tone: 'gray' }
}

export function apPrepaymentStatusMeta(status) {
  return AP_PREPAYMENT_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}
