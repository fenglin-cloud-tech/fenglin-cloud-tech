// 应付真实接口适配层：把 /api/fin/ap/**、/api/fin/partners 出参转换为组件视图模型，
// 并把表单翻译为契约入参（契约见 ecosystem/contracts/openapi/fin.yaml）。
//
// 与契约的对齐约定（P21 联调）：
// - 供应商主数据统一走 /api/fin/partners?type=SUPPLIER，前端“类别/简称/开户行”契约未建模，
//   以 remark 前缀 `extra:` + JSON 透传，保证编辑往返不丢失。
// - 预付款是付款单的一种（paymentType=PREPAYMENT），不再单独建模接口。
// - 状态枚举映射：REGISTERED/PARTIALLY_PAID/SETTLED/CANCELLED → REGISTERED/PARTIAL/PAID/VOID，
//   逾期由到期日与未付金额推导；付款单 CONFIRMED 在界面展示为“待核销”。
import { AP_AGING_BUCKETS } from './constants'

const EXTRA_PREFIX = 'extra:'
const round2 = value => Math.round((Number(value) || 0) * 100) / 100

function pick(source, keys, fallback = undefined) {
  if (!source || typeof source !== 'object') {
    return fallback
  }
  for (const key of keys) {
    if (source[key] !== undefined && source[key] !== null && source[key] !== '') {
      return source[key]
    }
  }
  return fallback
}

function listOf(payload) {
  if (!payload) {
    return []
  }
  if (Array.isArray(payload)) {
    return payload
  }
  const value = payload.items || payload.records || payload.rows || payload.list || payload.content
  return Array.isArray(value) ? value : []
}

function num(value) {
  const result = Number(value)
  return Number.isFinite(result) ? round2(result) : 0
}

function text(value, fallback = '') {
  return value === undefined || value === null ? fallback : String(value)
}

function today() {
  return new Date().toISOString().slice(0, 10)
}

function dateOnly(value, fallback = '') {
  if (!value) {
    return fallback
  }
  return String(value).slice(0, 10)
}

function dayDiff(from, to) {
  const start = Date.parse(`${dateOnly(from)}T00:00:00Z`)
  const end = Date.parse(`${dateOnly(to)}T00:00:00Z`)
  if (!Number.isFinite(start) || !Number.isFinite(end)) {
    return 0
  }
  return Math.round((end - start) / 86400000)
}

function monthsBack(asOf, count) {
  const base = new Date(`${asOf.slice(0, 7)}-01T00:00:00Z`)
  const result = []
  for (let index = count - 1; index >= 0; index -= 1) {
    const date = new Date(base)
    date.setUTCMonth(date.getUTCMonth() - index)
    result.push(date.toISOString().slice(0, 7))
  }
  return result
}

function sum(rows, selector) {
  return round2(rows.reduce((total, row) => total + num(selector(row)), 0))
}

// ---------------------------------------------------------------- 枚举映射

const AP_INVOICE_STATUS = {
  DRAFT: 'DRAFT',
  REGISTERED: 'REGISTERED',
  PARTIALLY_PAID: 'PARTIAL',
  SETTLED: 'PAID',
  CANCELLED: 'VOID'
}

const AP_INVOICE_STATUS_BACKEND = {
  DRAFT: 'DRAFT',
  REGISTERED: 'REGISTERED',
  PARTIAL: 'PARTIALLY_PAID',
  PAID: 'SETTLED',
  VOID: 'CANCELLED'
}

const AP_PAYMENT_STATUS = {
  DRAFT: 'DRAFT',
  CONFIRMED: 'DRAFT',
  PARTIALLY_ALLOCATED: 'PARTIAL',
  ALLOCATED: 'ALLOCATED'
}

const AP_PAYMENT_STATUS_BACKEND = {
  DRAFT: 'CONFIRMED',
  PARTIAL: 'PARTIALLY_ALLOCATED',
  ALLOCATED: 'ALLOCATED'
}

const PREPAYMENT_STATUS = {
  DRAFT: 'OPEN',
  CONFIRMED: 'OPEN',
  PARTIALLY_ALLOCATED: 'PARTIAL',
  ALLOCATED: 'APPLIED'
}

const AGING_KEY = {
  NOT_DUE: 'CURRENT',
  CURRENT: 'CURRENT',
  D1_30: 'D1_30',
  D31_60: 'D31_60',
  D61_90: 'D61_90',
  D90_PLUS: 'D90_PLUS'
}

const AGING_LABEL = AP_AGING_BUCKETS.reduce((acc, item) => {
  acc[item.key] = item.label
  return acc
}, {})

function apInvoiceStatus(row, overdue) {
  const mapped = AP_INVOICE_STATUS[row.status] || row.status || 'DRAFT'
  if (overdue && (mapped === 'REGISTERED' || mapped === 'PARTIAL')) {
    return 'OVERDUE'
  }
  return mapped
}

export function toInvoiceQuery(params = {}) {
  return {
    supplierId: params.supplierId,
    status: params.status && params.status !== 'ALL' && params.status !== 'OVERDUE'
      ? AP_INVOICE_STATUS_BACKEND[params.status]
      : undefined,
    keyword: params.keyword,
    page: params.page,
    size: params.size
  }
}

export function toPaymentQuery(params = {}) {
  return {
    supplierId: params.supplierId,
    status: params.status && params.status !== 'ALL'
      ? AP_PAYMENT_STATUS_BACKEND[params.status]
      : undefined,
    keyword: params.keyword,
    page: params.page,
    size: params.size
  }
}

export function toPartnerQuery(params = {}) {
  return {
    type: 'SUPPLIER',
    keyword: params.keyword,
    status: params.status && params.status !== 'ALL'
      ? (params.status === 'FROZEN' ? 'DISABLED' : 'ACTIVE')
      : undefined,
    page: params.page,
    size: params.size || 200
  }
}

// ---------------------------------------------------------------- 往来单位

function decodeExtra(remark) {
  if (typeof remark === 'string' && remark.startsWith(EXTRA_PREFIX)) {
    try {
      return JSON.parse(remark.slice(EXTRA_PREFIX.length)) || {}
    } catch {
      return {}
    }
  }
  return {}
}

function encodeExtra(body = {}) {
  return `${EXTRA_PREFIX}${JSON.stringify({
    shortName: body.shortName || '',
    category: body.category || '',
    bankAccount: body.bankAccount || ''
  })}`
}

function supplierStats(rawInvoices, rawPayments, supplierId) {
  const invoices = (rawInvoices || []).filter(row => row.supplierId === supplierId
    && ['REGISTERED', 'PARTIALLY_PAID'].includes(row.status))
  const asOf = today()
  const overdue = invoices.filter(row => dayDiff(row.dueDate, asOf) > 0)
  const prepayments = (rawPayments || []).filter(row => row.supplierId === supplierId
    && row.paymentType === 'PREPAYMENT'
    && ['CONFIRMED', 'PARTIALLY_ALLOCATED'].includes(row.status))
  return {
    payableBalance: sum(invoices, row => row.outstandingAmount),
    overdueAmount: sum(overdue, row => row.outstandingAmount),
    prepaidBalance: sum(prepayments, row => row.unallocatedAmount),
    invoiceCount: invoices.length
  }
}

export function toSupplier(partner = {}, stats = {}) {
  const extra = decodeExtra(partner.remark)
  return {
    id: text(pick(partner, ['id'], '')),
    code: text(pick(partner, ['code'], '')),
    name: pick(partner, ['name'], ''),
    shortName: extra.shortName || '',
    category: extra.category || 'MATERIAL',
    contact: pick(partner, ['contactName'], ''),
    phone: pick(partner, ['contactPhone'], ''),
    email: pick(partner, ['contactEmail'], ''),
    taxNo: pick(partner, ['taxNo'], ''),
    bankAccount: extra.bankAccount || '',
    paymentTerms: Number(pick(partner, ['creditDays'], 30)) || 30,
    status: pick(partner, ['status'], 'ACTIVE') === 'DISABLED' ? 'FROZEN' : 'ACTIVE',
    owner: pick(partner, ['sourceSystem'], ''),
    payableBalance: num(stats.payableBalance),
    overdueAmount: num(stats.overdueAmount),
    prepaidBalance: num(stats.prepaidBalance),
    invoiceCount: Number(stats.invoiceCount) || 0,
    createdAt: dateOnly(pick(partner, ['createdAt'], ''))
  }
}

export function toSupplierPage({ partners, invoices, payments } = {}) {
  const invoiceRows = listOf(invoices)
  const paymentRows = listOf(payments)
  const items = listOf(partners).map(partner =>
    toSupplier(partner, supplierStats(invoiceRows, paymentRows, partner.id)))
  return {
    items,
    total: Number(partners?.total) || items.length,
    page: Number(partners?.page) || 1,
    size: Number(partners?.size) || items.length,
    summary: {
      total: items.length,
      payable: sum(items, item => item.payableBalance),
      overdue: sum(items, item => item.overdueAmount),
      prepaid: sum(items, item => item.prepaidBalance),
      frozen: items.filter(item => item.status === 'FROZEN').length
    }
  }
}

export function toSupplierRequest(body = {}) {
  return {
    type: 'SUPPLIER',
    code: body.code || `SUP${Date.now().toString().slice(-8)}`,
    name: (body.name || '').trim(),
    taxNo: body.taxNo || null,
    creditDays: Number(body.paymentTerms) || 30,
    contactName: body.contact || null,
    contactPhone: body.phone || null,
    contactEmail: body.email || null,
    status: body.status === 'FROZEN' ? 'DISABLED' : 'ACTIVE',
    remark: encodeExtra(body)
  }
}

export function toSupplierUpdate(body = {}) {
  const { type, code, ...rest } = toSupplierRequest(body)
  return rest
}

// ---------------------------------------------------------------- 采购发票

export function toInvoice(invoice = {}, asOf = today()) {
  const amount = num(pick(invoice, ['totalAmount', 'amount'], 0))
  const paidAmount = num(pick(invoice, ['paidAmount'], 0))
  const outstanding = num(pick(invoice, ['outstandingAmount'], amount - paidAmount))
  const dueDate = dateOnly(pick(invoice, ['dueDate'], ''))
  const overdueDays = outstanding > 0 && dueDate ? Math.max(0, dayDiff(dueDate, asOf)) : 0
  // 契约 taxRate 为 0-1 小数，界面按百分比展示
  const rateFraction = Number(pick(invoice, ['taxRate'], 0.13))
  const taxRate = Number.isFinite(rateFraction) ? round2(rateFraction * 100) : 13
  const netAmount = num(pick(invoice, ['amountNet'], 0))
  const memo = pick(invoice, ['description', 'memo'], '')
  return {
    id: text(pick(invoice, ['id', 'invoiceId'], '')),
    no: pick(invoice, ['invoiceNo', 'no'], ''),
    invoiceNo: pick(invoice, ['sourceRef'], ''),
    supplierId: text(pick(invoice, ['supplierId'], '')),
    supplierName: pick(invoice, ['supplierName'], ''),
    supplierCode: pick(invoice, ['supplierCode'], ''),
    supplierStatus: '',
    issueDate: dateOnly(pick(invoice, ['invoiceDate', 'issueDate'], '')),
    dueDate,
    amount,
    paidAmount,
    outstanding,
    overdueDays,
    overdue: overdueDays > 0,
    status: apInvoiceStatus(invoice, overdueDays > 0),
    netAmount,
    taxAmount: num(pick(invoice, ['taxAmount'], 0)),
    taxRate,
    currency: pick(invoice, ['currency'], 'CNY'),
    expenseAccountCode: pick(invoice, ['expenseAccountCode'], ''),
    memo,
    owner: '',
    voucherNo: pick(invoice, ['voucherNo'], ''),
    // 契约未建模发票行，明细按不含税金额与税率还原一行，保证账实一致
    lines: [{
      name: memo || '采购商品/服务',
      qty: 1,
      unitPrice: netAmount,
      taxRate,
      amount
    }]
  }
}

export function toInvoicePage(payload = {}, asOf = today()) {
  const items = listOf(payload).map(item => toInvoice(item, asOf))
  return {
    items,
    total: Number(payload?.total) || items.length,
    page: Number(payload?.page) || 1,
    size: Number(payload?.size) || 10,
    summary: {
      count: items.length,
      amount: sum(items, item => item.amount),
      outstanding: sum(items, item => item.outstanding),
      overdue: sum(items.filter(item => item.overdue), item => item.outstanding)
    },
    statusCounts: payload?.statusCounts || {}
  }
}

export function toInvoiceRequest(body = {}) {
  const amount = num(body.amount)
  const taxRate = Number(body.taxRate) || 13
  const taxAmount = round2((amount * taxRate) / (100 + taxRate))
  return {
    invoiceDate: body.issueDate,
    dueDate: body.dueDate,
    supplierId: body.supplierId,
    source: 'MANUAL',
    sourceRef: body.invoiceNo || null,
    currency: 'CNY',
    amountNet: round2(amount - taxAmount),
    taxRate: Math.round((taxRate / 100) * 1000000) / 1000000,
    taxAmount,
    description: (body.memo || '').trim()
  }
}

// ---------------------------------------------------------------- 付款

export function toPayment(payment = {}) {
  const allocations = listOf({ items: payment.allocations || [] }).map(item => ({
    invoiceId: text(pick(item, ['invoiceId'], '')),
    invoiceNo: pick(item, ['invoiceNo'], ''),
    amount: num(pick(item, ['amount'], 0)),
    allocatedAt: dateOnly(pick(item, ['allocatedAt'], ''))
  }))
  const amount = num(pick(payment, ['amount'], 0))
  const allocatedAmount = num(pick(payment, ['allocatedAmount'], 0))
  return {
    id: text(pick(payment, ['id', 'paymentId'], '')),
    no: pick(payment, ['paymentNo', 'no'], ''),
    supplierId: text(pick(payment, ['supplierId'], '')),
    supplierName: pick(payment, ['supplierName'], ''),
    supplierCode: pick(payment, ['supplierCode'], ''),
    date: dateOnly(pick(payment, ['paymentDate', 'date'], '')),
    amount,
    method: pick(payment, ['method'], 'BANK'),
    bankAccount: pick(payment, ['referenceNo', 'bankAccount'], ''),
    memo: pick(payment, ['remark', 'memo'], ''),
    owner: '',
    type: pick(payment, ['paymentType'], 'NORMAL'),
    allocatedAmount,
    remaining: num(pick(payment, ['unallocatedAmount'], amount - allocatedAmount)),
    status: AP_PAYMENT_STATUS[payment.status] || payment.status || 'DRAFT',
    allocations
  }
}

export function toPaymentPage(payload = {}) {
  const items = listOf(payload).map(toPayment)
  return {
    items,
    total: Number(payload?.total) || items.length,
    page: Number(payload?.page) || 1,
    size: Number(payload?.size) || 10,
    summary: {
      count: items.length,
      amount: sum(items, item => item.amount),
      unallocated: sum(items, item => item.remaining)
    }
  }
}

export function toPaymentRequest(body = {}) {
  return {
    paymentDate: body.date,
    supplierId: body.supplierId,
    amount: num(body.amount),
    paymentType: 'NORMAL',
    method: body.method === 'ACCEPTANCE' || body.method === 'OFFSET' ? 'OTHER' : (body.method || 'BANK'),
    referenceNo: body.bankAccount || null,
    currency: 'CNY',
    remark: (body.memo || '').trim(),
    allocations: (body.allocations || []).map(item => ({
      invoiceId: item.invoiceId,
      amount: num(item.amount)
    }))
  }
}

export function toPrepaymentRequest(body = {}) {
  return {
    paymentDate: body.date,
    supplierId: body.supplierId,
    amount: num(body.amount),
    paymentType: 'PREPAYMENT',
    method: body.method === 'ACCEPTANCE' || body.method === 'OFFSET' ? 'OTHER' : (body.method || 'BANK'),
    referenceNo: null,
    currency: 'CNY',
    remark: [body.purpose, body.memo].filter(Boolean).join('｜')
  }
}

export function toWriteOffRequest(body = {}) {
  return {
    allocations: (body.allocations || []).map(item => ({
      invoiceId: item.invoiceId,
      amount: num(item.amount)
    }))
  }
}

// ---------------------------------------------------------------- 预付款

export function toPrepayment(payment = {}) {
  const base = toPayment(payment)
  return {
    id: base.id,
    no: base.no,
    supplierId: base.supplierId,
    supplierName: base.supplierName,
    supplierCode: base.supplierCode,
    date: base.date,
    amount: base.amount,
    appliedAmount: base.allocatedAmount,
    remaining: base.remaining,
    method: base.method,
    purpose: base.memo,
    memo: base.memo,
    owner: base.owner,
    status: PREPAYMENT_STATUS[payment.status] || 'OPEN',
    allocations: base.allocations
  }
}

export function toPrepaymentPage(payload = {}, params = {}) {
  const rows = listOf(payload).filter(row => row.paymentType === 'PREPAYMENT')
  let items = rows.map(toPrepayment)
  if (params.keyword) {
    const keyword = String(params.keyword).toLowerCase()
    items = items.filter(item => [item.no, item.supplierName, item.purpose, item.memo]
      .some(value => String(value || '').toLowerCase().includes(keyword)))
  }
  if (params.status && params.status !== 'ALL') {
    items = items.filter(item => item.status === params.status)
  }
  return {
    items,
    total: items.length,
    page: 1,
    size: items.length,
    summary: {
      count: items.length,
      amount: sum(items, item => item.amount),
      remaining: sum(items, item => item.remaining)
    }
  }
}

// ---------------------------------------------------------------- 详情

export function toInvoiceDetail({ invoice, partner, payments } = {}) {
  const asOf = today()
  const row = invoice || {}
  const mapped = toInvoice(row, asOf)
  const supplier = partner
    ? toSupplier(partner, supplierStats([row], listOf(payments), mapped.supplierId))
    : toSupplier({ id: mapped.supplierId, name: mapped.supplierName })
  mapped.supplierStatus = supplier.status

  const paymentList = listOf(payments)
    .map(toPayment)
    .filter(item => item.supplierId === mapped.supplierId && item.type !== 'PREPAYMENT')
  const prepaymentList = listOf(payments)
    .filter(item => item.paymentType === 'PREPAYMENT' && item.supplierId === mapped.supplierId)
    .map(toPrepayment)

  const timeline = []
  if (row.createdAt) {
    timeline.push({ title: '采购发票录入（草稿）', by: '', at: dateOnly(row.createdAt) })
  }
  if (row.status !== 'DRAFT') {
    timeline.push({ title: '发票登记入账并生成凭证', by: '', at: mapped.issueDate })
  }
  paymentList.forEach(item => {
    (item.allocations || []).filter(line => line.invoiceId === mapped.id).forEach(line => {
      timeline.push({ title: `付款核销 ${item.no} · ${line.amount}`, by: '', at: line.allocatedAt || item.date })
    })
  })
  prepaymentList.forEach(item => {
    (item.allocations || []).filter(line => line.invoiceId === mapped.id).forEach(line => {
      timeline.push({ title: `预付款核销 ${item.no} · ${line.amount}`, by: '', at: line.allocatedAt || item.date })
    })
  })
  if (row.status === 'SETTLED') {
    timeline.push({ title: '发票已付清', by: '', at: dateOnly(row.updatedAt, mapped.dueDate) })
  }
  timeline.sort((left, right) => String(left.at).localeCompare(String(right.at)))

  return {
    invoice: mapped,
    supplier,
    payments: paymentList,
    prepayments: prepaymentList,
    timeline
  }
}

// ---------------------------------------------------------------- 账龄

function mapBuckets(report = {}) {
  const total = num(report.totalOutstanding)
  return listOf({ items: report.buckets || [] }).map(item => {
    const key = AGING_KEY[item.code] || item.code || 'CURRENT'
    const amount = num(item.amount)
    return {
      key,
      label: AGING_LABEL[key] || item.label || key,
      amount,
      count: Number(item.count) || 0,
      ratio: total > 0 ? round2((amount / total) * 100) : 0
    }
  })
}

export function toAging({ aging, invoices } = {}) {
  const report = aging || {}
  const asOf = dateOnly(report.asOf, today())
  const rows = listOf(invoices).map(item => toInvoice(item, asOf))
  const suppliers = listOf({ items: report.partners || [] }).map(item => {
    const related = rows.filter(row => row.supplierId === item.partnerId)
    const overdueDays = related.reduce((max, row) => Math.max(max, row.overdueDays), 0)
    return {
      supplierId: text(item.partnerId),
      supplierName: item.partnerName,
      outstanding: num(item.total),
      overdueDays,
      buckets: {
        CURRENT: num(item.notDue),
        D1_30: num(item.days1To30),
        D31_60: num(item.days31To60),
        D61_90: num(item.days61To90),
        D90_PLUS: num(item.above90)
      }
    }
  })
  return {
    asOfDate: asOf,
    total: num(report.totalOutstanding),
    buckets: mapBuckets(report),
    suppliers,
    invoices: rows
  }
}

// ---------------------------------------------------------------- 看板

export function toDashboard({ invoices, payments, aging, partners } = {}) {
  const asOf = today()
  const rawInvoices = listOf(invoices)
  const openRows = rawInvoices.filter(row => ['REGISTERED', 'PARTIALLY_PAID'].includes(row.status))
  const mappedOpen = openRows.map(row => toInvoice(row, asOf))
  const paymentRows = listOf(payments).filter(row => ['CONFIRMED', 'PARTIALLY_ALLOCATED', 'ALLOCATED'].includes(row.status))
  const month = asOf.slice(0, 7)
  const supplierRows = listOf(partners).map(partner => toSupplier(partner, supplierStats(rawInvoices, paymentRows, partner.id)))
  const prepaymentBalance = sum(paymentRows.filter(row => row.paymentType === 'PREPAYMENT'), row => row.unallocatedAmount)
  const mappedPrepayments = paymentRows
    .filter(row => row.paymentType === 'PREPAYMENT' && num(row.unallocatedAmount) > 0)
    .map(toPrepayment)

  const upcoming = mappedOpen
    .filter(item => item.overdueDays === 0)
    .map(item => ({ ...item, daysLeft: Math.max(0, dayDiff(asOf, item.dueDate)) }))
    .sort((left, right) => left.daysLeft - right.daysLeft)
    .slice(0, 5)
    .map(item => ({
      invoiceId: item.id,
      invoiceNo: item.no,
      supplierName: item.supplierName,
      dueDate: item.dueDate,
      daysLeft: item.daysLeft,
      outstanding: item.outstanding
    }))

  const trend = monthsBack(asOf, 3).map(key => ({
    month: key,
    invoiced: sum(rawInvoices.filter(row => dateOnly(row.invoiceDate).startsWith(key)
      && !['DRAFT', 'CANCELLED'].includes(row.status)), row => row.totalAmount),
    paid: sum(paymentRows.filter(row => dateOnly(row.paymentDate).startsWith(key)
      && row.paymentType !== 'PREPAYMENT'), row => row.amount)
  }))

  return {
    asOfDate: asOf,
    currency: 'CNY',
    kpis: {
      totalPayable: sum(mappedOpen, item => item.outstanding),
      overdue: sum(mappedOpen.filter(item => item.overdue), item => item.outstanding),
      dueIn30: sum(mappedOpen.filter(item => {
        const days = dayDiff(asOf, item.dueDate)
        return days >= 0 && days <= 30
      }), item => item.outstanding),
      paidThisMonth: sum(paymentRows.filter(row => dateOnly(row.paymentDate).startsWith(month)
        && row.paymentType !== 'PREPAYMENT'), row => row.amount),
      pendingPayments: listOf(payments).filter(row => row.status === 'CONFIRMED').length,
      prepaymentBalance,
      invoiceCount: mappedOpen.length,
      overdueCount: mappedOpen.filter(item => item.overdue).length
    },
    aging: mapBuckets(aging),
    topSuppliers: supplierRows
      .filter(item => item.payableBalance > 0 || item.prepaidBalance > 0)
      .sort((left, right) => right.payableBalance - left.payableBalance)
      .slice(0, 5)
      .map(item => ({
        supplierId: item.id,
        supplierName: item.name,
        category: item.category,
        outstanding: item.payableBalance,
        overdueAmount: item.overdueAmount,
        prepaidBalance: item.prepaidBalance,
        status: item.status
      })),
    upcomingPayments: upcoming,
    prepayments: mappedPrepayments.slice(0, 5),
    trend
  }
}
