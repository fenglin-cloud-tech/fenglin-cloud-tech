// 应收真实接口适配层：把 /api/fin/ar/**、/api/fin/partners 出参转换为组件视图模型，
// 并把表单翻译为契约入参（契约见 ecosystem/contracts/openapi/fin.yaml）。
//
// 与契约的对齐约定（P21 联调）：
// - 客户主数据统一走 /api/fin/partners?type=CUSTOMER，前端“等级/行业/简称/地址”契约未建模，
//   以 remark 前缀 `extra:` + JSON 透传，保证编辑往返不丢失；CRM 接管后按 source_system 迁移。
// - 发票/收款状态使用契约枚举（ISSUED/PARTIALLY_RECEIVED/SETTLED/CANCELLED 等），
//   适配层映射为界面展示枚举（ISSUED/PARTIAL/PAID/VOID），逾期由到期日与未收金额推导。
// - 看板、催收清单等聚合视图由真实分页接口在前端聚合，不引入 mock 数据。
import { AR_AGING_BUCKETS } from './constants'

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

const AR_INVOICE_STATUS = {
  DRAFT: 'DRAFT',
  ISSUED: 'ISSUED',
  PARTIALLY_RECEIVED: 'PARTIAL',
  SETTLED: 'PAID',
  CANCELLED: 'VOID'
}

const AR_INVOICE_STATUS_BACKEND = {
  DRAFT: 'DRAFT',
  ISSUED: 'ISSUED',
  PARTIAL: 'PARTIALLY_RECEIVED',
  PAID: 'SETTLED',
  VOID: 'CANCELLED'
}

const AR_RECEIPT_STATUS = {
  DRAFT: 'DRAFT',
  CONFIRMED: 'DRAFT',
  PARTIALLY_ALLOCATED: 'PARTIAL',
  ALLOCATED: 'ALLOCATED'
}

const AR_RECEIPT_STATUS_BACKEND = {
  DRAFT: 'CONFIRMED',
  PARTIAL: 'PARTIALLY_ALLOCATED',
  ALLOCATED: 'ALLOCATED'
}

const AGING_KEY = {
  NOT_DUE: 'CURRENT',
  CURRENT: 'CURRENT',
  D1_30: 'D1_30',
  D31_60: 'D31_60',
  D61_90: 'D61_90',
  D90_PLUS: 'D90_PLUS'
}

const AGING_LABEL = AR_AGING_BUCKETS.reduce((acc, item) => {
  acc[item.key] = item.label
  return acc
}, {})

const DUNNING_LEVEL = {
  LEVEL_1: 'NORMAL',
  LEVEL_2: 'NORMAL',
  LEVEL_3: 'URGENT',
  LEVEL_4: 'ESCALATED'
}

const COLLECTION_LEVEL_BACKEND = {
  NORMAL: 'LEVEL_2',
  URGENT: 'LEVEL_3',
  ESCALATED: 'LEVEL_4'
}

function arInvoiceStatus(row, overdue) {
  const mapped = AR_INVOICE_STATUS[row.status] || row.status || 'DRAFT'
  if (overdue && (mapped === 'ISSUED' || mapped === 'PARTIAL')) {
    return 'OVERDUE'
  }
  return mapped
}

// 列表查询参数：丢弃 ALL，并把界面枚举翻译为契约枚举
export function toInvoiceQuery(params = {}) {
  return {
    customerId: params.customerId,
    status: params.status && params.status !== 'ALL' && params.status !== 'OVERDUE'
      ? AR_INVOICE_STATUS_BACKEND[params.status]
      : undefined,
    keyword: params.keyword,
    page: params.page,
    size: params.size
  }
}

export function toReceiptQuery(params = {}) {
  return {
    customerId: params.customerId,
    status: params.status && params.status !== 'ALL'
      ? AR_RECEIPT_STATUS_BACKEND[params.status]
      : undefined,
    keyword: params.keyword,
    page: params.page,
    size: params.size
  }
}

export function toPartnerQuery(params = {}, type = 'CUSTOMER') {
  return {
    type,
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
    level: body.level || '',
    industry: body.industry || '',
    address: body.address || ''
  })}`
}

function invoiceStats(rawInvoices, customerId) {
  const rows = (rawInvoices || []).filter(row => row.customerId === customerId
    && ['ISSUED', 'PARTIALLY_RECEIVED'].includes(row.status))
  const asOf = today()
  const overdue = rows.filter(row => dayDiff(row.dueDate, asOf) > 0)
  return {
    usedCredit: sum(rows, row => row.outstandingAmount),
    overdueAmount: sum(overdue, row => row.outstandingAmount),
    invoiceCount: rows.length
  }
}

export function toCustomer(partner = {}, stats = {}) {
  const extra = decodeExtra(partner.remark)
  const creditLimit = num(pick(partner, ['creditLimit'], 0))
  const usedCredit = num(stats.usedCredit)
  const creditRatio = creditLimit > 0 ? round2((usedCredit / creditLimit) * 100) : 0
  return {
    id: text(pick(partner, ['id'], '')),
    code: text(pick(partner, ['code'], '')),
    name: pick(partner, ['name'], ''),
    shortName: extra.shortName || '',
    level: extra.level || 'C',
    industry: extra.industry || '',
    contact: pick(partner, ['contactName'], ''),
    phone: pick(partner, ['contactPhone'], ''),
    email: pick(partner, ['contactEmail'], ''),
    taxNo: pick(partner, ['taxNo'], ''),
    address: extra.address || '',
    creditLimit,
    usedCredit,
    availableCredit: round2(Math.max(0, creditLimit - usedCredit)),
    creditRatio,
    creditStatus: creditRatio >= 100 ? 'EXCEEDED' : creditRatio >= 80 ? 'WARNING' : 'NORMAL',
    paymentTerms: Number(pick(partner, ['creditDays'], 30)) || 30,
    status: pick(partner, ['status'], 'ACTIVE') === 'DISABLED' ? 'FROZEN' : 'ACTIVE',
    owner: pick(partner, ['sourceSystem'], ''),
    overdueAmount: num(stats.overdueAmount),
    invoiceCount: Number(stats.invoiceCount) || 0,
    createdAt: dateOnly(pick(partner, ['createdAt'], ''))
  }
}

export function toCustomerPage({ partners, invoices } = {}) {
  const invoiceRows = listOf(invoices)
  const items = listOf(partners).map(partner => toCustomer(partner, invoiceStats(invoiceRows, partner.id)))
  return {
    items,
    total: Number(partners?.total) || items.length,
    page: Number(partners?.page) || 1,
    size: Number(partners?.size) || items.length,
    summary: {
      total: items.length,
      exceeded: items.filter(item => item.creditStatus === 'EXCEEDED').length,
      warning: items.filter(item => item.creditStatus === 'WARNING').length,
      frozen: items.filter(item => item.status === 'FROZEN').length
    }
  }
}

export function toCustomerRequest(body = {}) {
  return {
    type: 'CUSTOMER',
    code: body.code || `CUS${Date.now().toString().slice(-8)}`,
    name: (body.name || '').trim(),
    taxNo: body.taxNo || null,
    creditLimit: num(body.creditLimit),
    creditDays: Number(body.paymentTerms) || 30,
    contactName: body.contact || null,
    contactPhone: body.phone || null,
    contactEmail: body.email || null,
    status: body.status === 'FROZEN' ? 'DISABLED' : 'ACTIVE',
    remark: encodeExtra(body)
  }
}

export function toCustomerUpdate(body = {}) {
  const { type, code, ...rest } = toCustomerRequest(body)
  return rest
}

// ---------------------------------------------------------------- 销售发票

export function toInvoice(invoice = {}, asOf = today()) {
  const amount = num(pick(invoice, ['totalAmount', 'amount'], 0))
  const paidAmount = num(pick(invoice, ['receivedAmount', 'paidAmount'], 0))
  const outstanding = num(pick(invoice, ['outstandingAmount'], amount - paidAmount))
  const dueDate = dateOnly(pick(invoice, ['dueDate'], ''))
  const overdueDays = outstanding > 0 && dueDate ? Math.max(0, dayDiff(dueDate, asOf)) : 0
  // 契约 taxRate 为 0-1 小数，界面按百分比展示
  const rateFraction = Number(pick(invoice, ['taxRate'], 0.13))
  const taxRate = Number.isFinite(rateFraction) ? round2(rateFraction * 100) : 13
  const netAmount = num(pick(invoice, ['amountNet'], 0))
  const status = arInvoiceStatus(invoice, overdueDays > 0)
  const memo = pick(invoice, ['description', 'memo'], '')
  return {
    id: text(pick(invoice, ['id', 'invoiceId'], '')),
    no: pick(invoice, ['invoiceNo', 'no'], ''),
    customerId: text(pick(invoice, ['customerId'], '')),
    customerName: pick(invoice, ['customerName'], ''),
    customerCode: pick(invoice, ['customerCode'], ''),
    customerLevel: '',
    issueDate: dateOnly(pick(invoice, ['invoiceDate', 'issueDate'], '')),
    dueDate,
    amount,
    paidAmount,
    outstanding,
    overdueDays,
    overdue: overdueDays > 0,
    status,
    netAmount,
    taxAmount: num(pick(invoice, ['taxAmount'], 0)),
    currency: pick(invoice, ['currency'], 'CNY'),
    memo,
    owner: '',
    voucherNo: pick(invoice, ['voucherNo'], ''),
    // 契约未建模发票行，明细按不含税金额与税率还原一行，保证账实一致
    lines: [{
      name: memo || '销售商品/服务',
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
    customerId: body.customerId,
    source: 'MANUAL',
    currency: 'CNY',
    amountNet: round2(amount - taxAmount),
    taxRate: Math.round((taxRate / 100) * 1000000) / 1000000,
    taxAmount,
    description: (body.memo || '').trim()
  }
}

// ---------------------------------------------------------------- 收款

export function toReceipt(receipt = {}) {
  const allocations = listOf({ items: receipt.allocations || [] }).map(item => ({
    invoiceId: text(pick(item, ['invoiceId'], '')),
    invoiceNo: pick(item, ['invoiceNo'], ''),
    amount: num(pick(item, ['amount'], 0)),
    allocatedAt: dateOnly(pick(item, ['allocatedAt'], ''))
  }))
  const amount = num(pick(receipt, ['amount'], 0))
  const allocatedAmount = num(pick(receipt, ['allocatedAmount'], 0))
  return {
    id: text(pick(receipt, ['id', 'receiptId'], '')),
    no: pick(receipt, ['receiptNo', 'no'], ''),
    customerId: text(pick(receipt, ['customerId'], '')),
    customerName: pick(receipt, ['customerName'], ''),
    customerCode: pick(receipt, ['customerCode'], ''),
    date: dateOnly(pick(receipt, ['receiptDate', 'date'], '')),
    amount,
    method: pick(receipt, ['method'], 'BANK'),
    bankAccount: pick(receipt, ['referenceNo', 'bankAccount'], ''),
    memo: pick(receipt, ['remark', 'memo'], ''),
    owner: '',
    allocatedAmount,
    remaining: num(pick(receipt, ['unallocatedAmount'], amount - allocatedAmount)),
    status: AR_RECEIPT_STATUS[receipt.status] || receipt.status || 'DRAFT',
    allocations
  }
}

export function toReceiptPage(payload = {}) {
  const items = listOf(payload).map(toReceipt)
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

export function toReceiptRequest(body = {}) {
  return {
    receiptDate: body.date,
    customerId: body.customerId,
    amount: num(body.amount),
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

export function toWriteOffRequest(body = {}) {
  return {
    allocations: (body.allocations || []).map(item => ({
      invoiceId: item.invoiceId,
      amount: num(item.amount)
    }))
  }
}

// ---------------------------------------------------------------- 详情

export function toInvoiceDetail({ invoice, partner, receipts, invoices } = {}) {
  const asOf = today()
  const row = invoice || {}
  const mapped = toInvoice(row, asOf)
  const stats = invoiceStats(listOf(invoices), mapped.customerId)
  const customer = partner ? toCustomer(partner, stats) : toCustomer({ id: mapped.customerId, name: mapped.customerName })
  const receiptList = listOf(receipts)
    .map(toReceipt)
    .filter(item => item.customerId === mapped.customerId)
  const projected = mapped.status === 'DRAFT'
    ? round2(stats.usedCredit + mapped.amount)
    : stats.usedCredit
  const projectedRatio = customer.creditLimit > 0
    ? round2((projected / customer.creditLimit) * 100)
    : 0

  const timeline = []
  if (row.createdAt) {
    timeline.push({ title: '发票创建（草稿）', by: '', at: dateOnly(row.createdAt) })
  }
  if (row.status !== 'DRAFT') {
    timeline.push({ title: '确认开票', by: '', at: mapped.issueDate })
  }
  if (row.revenueRecognizedAt) {
    timeline.push({ title: '收入确认并生成凭证', by: '', at: dateOnly(row.revenueRecognizedAt) })
  }
  receiptList.forEach(item => {
    (item.allocations || []).filter(line => line.invoiceId === mapped.id).forEach(line => {
      timeline.push({
        title: `收款核销 ${item.no} · ${line.amount}`,
        by: '',
        at: line.allocatedAt || item.date
      })
    })
  })
  if (row.status === 'SETTLED') {
    timeline.push({ title: '发票已结清', by: '', at: dateOnly(row.updatedAt, mapped.dueDate) })
  }
  timeline.sort((left, right) => String(left.at).localeCompare(String(right.at)))

  return {
    invoice: mapped,
    customer,
    receipts: receiptList,
    credit: {
      creditLimit: customer.creditLimit,
      usedCredit: stats.usedCredit,
      availableCredit: round2(Math.max(0, customer.creditLimit - stats.usedCredit)),
      creditRatio: customer.creditRatio,
      creditStatus: customer.creditStatus,
      projected,
      projectedRatio
    },
    timeline
  }
}

// ---------------------------------------------------------------- 账龄

function mapBuckets(report = {}) {
  const total = num(report.totalOutstanding)
  const rows = listOf({ items: report.buckets || [] })
  return rows.map(item => {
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
  const customers = listOf({ items: report.partners || [] }).map(item => {
    const related = rows.filter(row => row.customerId === item.partnerId)
    const overdueDays = related.reduce((max, row) => Math.max(max, row.overdueDays), 0)
    return {
      customerId: text(item.partnerId),
      customerName: item.partnerName,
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
    customers,
    invoices: rows
  }
}

// ---------------------------------------------------------------- 催收

export function toCollectionList(report = {}) {
  const asOf = dateOnly(report.asOf, today())
  const items = listOf({ items: report.items || [] }).map(item => {
    const level = DUNNING_LEVEL[item.level] || 'NORMAL'
    return {
      id: text(item.invoiceId),
      invoiceId: text(item.invoiceId),
      invoiceNo: item.invoiceNo,
      customerId: text(item.partnerId),
      customerName: item.partnerName,
      dueDate: dateOnly(item.dueDate),
      overdueDays: Number(item.daysOverdue) || 0,
      outstanding: num(item.outstandingAmount),
      level,
      status: level === 'ESCALATED' ? 'ESCALATED' : 'OPEN',
      lastContact: dateOnly(item.lastRemindedAt),
      promiseDate: '',
      owner: '',
      history: []
    }
  })
  return {
    asOfDate: asOf,
    items,
    summary: {
      open: items.filter(item => item.status !== 'CLOSED').length,
      promised: items.filter(item => item.status === 'PROMISED').length,
      escalated: items.filter(item => item.status === 'ESCALATED').length,
      amount: sum(items, item => item.outstanding)
    }
  }
}

export function toDunningRequest(body = {}) {
  const level = COLLECTION_LEVEL_BACKEND[body.level] || 'LEVEL_2'
  const note = [body.note, body.promiseDate ? `承诺回款 ${body.promiseDate}` : '']
    .filter(Boolean)
    .join('；')
  return {
    level,
    channel: body.channel || '电话',
    note: note || null
  }
}

// ---------------------------------------------------------------- 看板

export function toDashboard({ invoices, receipts, aging, dunning, partners } = {}) {
  const asOf = today()
  const rawInvoices = listOf(invoices)
  const openRows = rawInvoices.filter(row => ['ISSUED', 'PARTIALLY_RECEIVED'].includes(row.status))
  const mappedOpen = openRows.map(row => toInvoice(row, asOf))
  const receiptRows = listOf(receipts).filter(row => ['CONFIRMED', 'PARTIALLY_ALLOCATED', 'ALLOCATED'].includes(row.status))
  const month = asOf.slice(0, 7)
  const dunningReport = dunning || {}
  const customerRows = listOf(partners).map(partner => toCustomer(partner, invoiceStats(rawInvoices, partner.id)))
  const creditAlerts = customerRows
    .filter(item => item.creditLimit > 0 && item.creditRatio >= 80)
    .sort((left, right) => right.creditRatio - left.creditRatio)
  const agingRows = mapBuckets(aging)

  const trend = monthsBack(asOf, 3).map(key => ({
    month: key,
    issued: sum(rawInvoices.filter(row => dateOnly(row.invoiceDate).startsWith(key)
      && !['DRAFT', 'CANCELLED'].includes(row.status)), row => row.totalAmount),
    collected: sum(receiptRows.filter(row => dateOnly(row.receiptDate).startsWith(key)), row => row.amount)
  }))

  return {
    asOfDate: asOf,
    currency: 'CNY',
    kpis: {
      totalOutstanding: sum(mappedOpen, item => item.outstanding),
      overdue: sum(mappedOpen.filter(item => item.overdue), item => item.outstanding),
      dueIn30: sum(mappedOpen.filter(item => {
        const days = dayDiff(asOf, item.dueDate)
        return days >= 0 && days <= 30
      }), item => item.outstanding),
      collectedThisMonth: sum(receiptRows.filter(row => dateOnly(row.receiptDate).startsWith(month)), row => row.amount),
      invoiceCount: mappedOpen.length,
      overdueCount: mappedOpen.filter(item => item.overdue).length,
      creditAlerts: creditAlerts.length,
      collectionOpen: Number(dunningReport.count) || listOf({ items: dunningReport.items || [] }).length
    },
    aging: agingRows,
    topCustomers: customerRows
      .filter(item => item.usedCredit > 0)
      .sort((left, right) => right.usedCredit - left.usedCredit)
      .slice(0, 5)
      .map(item => ({
        customerId: item.id,
        customerName: item.name,
        level: item.level,
        outstanding: item.usedCredit,
        overdueAmount: item.overdueAmount,
        creditRatio: item.creditRatio
      })),
    creditAlerts: creditAlerts.slice(0, 5),
    collectionReminders: toCollectionList(dunningReport).items.slice(0, 5),
    trend
  }
}
