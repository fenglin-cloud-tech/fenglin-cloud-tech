// 税务与发票常量：权限点、发票状态、税种与申报口径
// 真实模式接口位于 /api/fin/tax/**，与财务会计共用同一租户与登录态

export const TAX_PERMISSIONS = {
  READ: 'fin:tax:read',
  WRITE: 'fin:tax:write',
  FILE: 'fin:tax:file'
}

export const TAX_PERMISSION_LABELS = {
  [TAX_PERMISSIONS.READ]: '查看税务与发票',
  [TAX_PERMISSIONS.WRITE]: '维护税率税码与缴纳税款',
  [TAX_PERMISSIONS.FILE]: '发票查验登记与归档'
}

export const TAX_SECTIONS = [
  { key: 'dashboard', label: '税务看板' },
  { key: 'rates', label: '税率税码' },
  { key: 'invoices', label: '发票池' },
  { key: 'vat', label: '增值税汇总' },
  { key: 'surtax', label: '附加税' },
  { key: 'cit', label: '企业所得税' },
  { key: 'payments', label: '税款缴纳' },
  { key: 'ledger', label: '税务台账' }
]

export const TAX_RATE_CATEGORIES = [
  { value: 'VAT', label: '增值税', tone: 'info' },
  { value: 'CIT', label: '企业所得税', tone: 'warn' },
  { value: 'SURTAX', label: '附加税费', tone: 'gray' },
  { value: 'STAMP', label: '印花税', tone: 'gray' }
]

export const TAX_RATE_CATEGORY_MAP = TAX_RATE_CATEGORIES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const TAX_RATE_KINDS = [
  { value: 'STANDARD', label: '一般计税' },
  { value: 'SIMPLIFIED', label: '简易计税' },
  { value: 'EXEMPT', label: '免税 / 零税率' },
  { value: 'LEVY', label: '征收率' }
]

export const TAX_INVOICE_DIRECTIONS = [
  { value: 'OUTPUT', label: '销项发票', tone: 'info' },
  { value: 'INPUT', label: '进项发票', tone: 'ok' }
]

export const TAX_INVOICE_DIRECTION_MAP = TAX_INVOICE_DIRECTIONS.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const TAX_INVOICE_TYPES = [
  { value: 'VAT_SPECIAL', label: '增值税专用发票' },
  { value: 'VAT_NORMAL', label: '增值税普通发票' },
  { value: 'E_INVOICE', label: '电子发票' },
  { value: 'TOLL', label: '通行费发票' }
]

export const TAX_INVOICE_TYPE_MAP = TAX_INVOICE_TYPES.reduce((acc, item) => {
  acc[item.value] = item.label
  return acc
}, {})

export const TAX_INVOICE_STATUSES = [
  { value: 'PENDING', label: '待查验', tone: 'warn' },
  { value: 'VERIFIED', label: '已查验', tone: 'info' },
  { value: 'REGISTERED', label: '已入账', tone: 'ok' },
  { value: 'ABNORMAL', label: '异常发票', tone: 'danger' }
]

export const TAX_INVOICE_STATUS_MAP = TAX_INVOICE_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const TAX_PAYMENT_TYPES = [
  { value: 'VAT', label: '增值税' },
  { value: 'SURTAX', label: '附加税费' },
  { value: 'CIT', label: '企业所得税' },
  { value: 'STAMP', label: '印花税' }
]

export const TAX_PAYMENT_TYPE_MAP = TAX_PAYMENT_TYPES.reduce((acc, item) => {
  acc[item.value] = item.label
  return acc
}, {})

export const TAX_PAYMENT_STATUSES = [
  { value: 'PENDING', label: '待缴纳', tone: 'warn' },
  { value: 'PAID', label: '已缴纳', tone: 'ok' },
  { value: 'OVERDUE', label: '已逾期', tone: 'danger' }
]

export const TAX_PAYMENT_STATUS_MAP = TAX_PAYMENT_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const TAX_PAYMENT_METHODS = [
  { value: 'TIPS', label: '三方协议扣款' },
  { value: 'BANK', label: '银行转账' },
  { value: 'OFFLINE', label: '办税厅缴纳' }
]

export const TAX_PAYMENT_METHOD_MAP = TAX_PAYMENT_METHODS.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export function taxRateCategoryMeta(category) {
  return TAX_RATE_CATEGORY_MAP[category] || { value: category, label: category || '其他', tone: 'gray' }
}

export function taxInvoiceDirectionMeta(direction) {
  return TAX_INVOICE_DIRECTION_MAP[direction] || { value: direction, label: direction || '未知', tone: 'gray' }
}

export function taxInvoiceTypeLabel(type) {
  return TAX_INVOICE_TYPE_MAP[type] || type || '发票'
}

export function taxInvoiceStatusMeta(status) {
  return TAX_INVOICE_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function taxPaymentTypeLabel(type) {
  return TAX_PAYMENT_TYPE_MAP[type] || type || '税款'
}

export function taxPaymentStatusMeta(status) {
  return TAX_PAYMENT_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function taxPaymentMethodLabel(method) {
  return TAX_PAYMENT_METHOD_MAP[method] || method || '未填写'
}

export function rateText(rate) {
  const value = Number(rate)
  if (!Number.isFinite(value)) {
    return '0%'
  }
  return `${(value * 100).toFixed(value * 100 % 1 === 0 ? 0 : 2)}%`
}
