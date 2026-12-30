// 税务与发票真实接口适配层：把 /api/fin/tax/** 出参转换为组件视图模型
// 契约见 ecosystem/contracts/openapi/fin.yaml 的「税务」部分：税率税码、发票池
// （status 为 REGISTERED/VOID，查验结果为 verificationStatus）、增值税汇总/申报
// （summaries，状态 CALCULATED/FILED/PARTIALLY_PAID/PAID）、税款缴纳与税务台账。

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
  return round2(Number(value) || 0)
}

function rateOf(value) {
  const rate = Number(value)
  if (!Number.isFinite(rate)) {
    return 0
  }
  return rate > 1 ? rate / 100 : rate
}

function normalizeRate(value, fallback = 'ACTIVE') {
  return String(value || fallback).toUpperCase()
}

export function toTaxRate(item = {}) {
  return {
    id: String(pick(item, ['id', 'rateId', 'taxRateId'], '')),
    code: pick(item, ['code', 'taxCode', 'rateCode'], ''),
    name: pick(item, ['name', 'taxName', 'label'], ''),
    category: normalizeRate(pick(item, ['taxType', 'category', 'taxCategory', 'type'], 'VAT')),
    kind: normalizeRate(pick(item, ['kind', 'taxKind', 'calcType'], 'STANDARD')),
    rate: rateOf(pick(item, ['rate', 'taxRate'], 0)),
    scope: normalizeRate(pick(item, ['scope'], 'BOTH')),
    effectiveFrom: pick(item, ['effectiveFrom', 'startDate'], ''),
    status: normalizeRate(pick(item, ['status'], 'ACTIVE')),
    system: pick(item, ['system', 'preset', 'builtIn'], false) === true,
    remark: pick(item, ['remark', 'description', 'memo'], '')
  }
}

export function toTaxRates(payload) {
  const rows = listOf(payload)
  return {
    items: rows.map(toTaxRate),
    total: Number(payload?.total) || rows.length,
    summary: { active: Number(pick(payload?.summary, ['active'], 0)) || rows.filter(item => normalizeRate(item.status) === 'ACTIVE').length }
  }
}

export function toTaxRateRequest(body = {}) {
  return {
    code: String(body.code || '').trim().toUpperCase(),
    name: String(body.name || '').trim(),
    taxType: body.category || body.taxType || 'VAT',
    scope: body.scope || 'BOTH',
    rate: rateOf(body.rate),
    status: body.status || 'ACTIVE',
    effectiveFrom: body.effectiveFrom || null,
    remark: body.remark || null
  }
}

export function toTaxRateUpdate(body = {}) {
  const payload = {
    name: body.name,
    category: body.category,
    kind: body.kind,
    status: body.status,
    effectiveFrom: body.effectiveFrom,
    remark: body.remark
  }
  if (body.rate !== undefined) {
    payload.rate = rateOf(body.rate)
  }
  return payload
}

const INVOICE_TYPE_LABEL = {
  SPECIAL: 'VAT_SPECIAL',
  GENERAL: 'VAT_NORMAL',
  ELECTRONIC: 'E_INVOICE'
}

/** 契约发票：status 为 REGISTERED/VOID，查验结果在 verificationStatus（PENDING/VERIFIED/FAILED） */
function invoiceStatusOf(item = {}) {
  const status = normalizeRate(pick(item, ['status'], 'REGISTERED'))
  const verification = normalizeRate(pick(item, ['verificationStatus'], ''))
  if (status === 'VOID') {
    return 'VOID'
  }
  if (verification === 'FAILED') {
    return 'ABNORMAL'
  }
  if (verification === 'VERIFIED') {
    return 'VERIFIED'
  }
  if (verification === 'PENDING') {
    return 'PENDING'
  }
  return status
}

export function toTaxInvoice(item = {}) {
  const net = num(pick(item, ['amount', 'amountNet', 'netAmount', 'amountWithoutTax'], 0))
  const taxAmount = num(pick(item, ['taxAmount', 'tax'], 0))
  const rawType = normalizeRate(pick(item, ['type', 'invoiceType'], 'VAT_SPECIAL'))
  return {
    id: String(pick(item, ['id', 'invoiceId'], '')),
    direction: normalizeRate(pick(item, ['direction', 'invoiceDirection'], 'OUTPUT')),
    type: INVOICE_TYPE_LABEL[rawType] || rawType,
    code: pick(item, ['code', 'invoiceCode'], ''),
    no: pick(item, ['no', 'invoiceNo', 'number'], ''),
    invoiceDate: pick(item, ['invoiceDate', 'date', 'bizDate'], ''),
    period: pick(item, ['period', 'periodNo'], ''),
    counterparty: pick(item, ['counterparty', 'partnerName', 'counterpartyName'], ''),
    taxNo: pick(item, ['taxNo', 'partnerTaxNo', 'taxpayerId'], ''),
    amount: net,
    taxRate: rateOf(pick(item, ['taxRate', 'rate'], 0)),
    taxAmount,
    total: num(pick(item, ['total', 'totalAmount', 'amountWithTax'], net + taxAmount)),
    status: invoiceStatusOf(item),
    verifiedAt: pick(item, ['verifiedAt', 'verifyTime'], ''),
    registeredAt: pick(item, ['registeredAt', 'createdAt'], ''),
    voucherNo: pick(item, ['voucherNo', 'voucherNumber'], ''),
    abnormalReason: pick(item, ['abnormalReason', 'remark'], ''),
    memo: pick(item, ['memo', 'remark'], ''),
    source: normalizeRate(pick(item, ['source'], 'POOL')),
    // 契约在登记发票（POST /invoices）时即写入 REGISTERED，没有独立「入账」动作
    canRegister: false
  }
}

export function taxInvoiceSummary(items = []) {
  const rows = items || []
  const output = rows.filter(item => item.direction === 'OUTPUT')
  const input = rows.filter(item => item.direction === 'INPUT')
  return {
    count: rows.length,
    amount: num(rows.reduce((sum, item) => sum + item.total, 0)),
    taxAmount: num(rows.reduce((sum, item) => sum + item.taxAmount, 0)),
    outputTax: num(output.reduce((sum, item) => sum + item.taxAmount, 0)),
    inputTax: num(input.reduce((sum, item) => sum + item.taxAmount, 0)),
    pending: rows.filter(item => item.status === 'PENDING').length,
    abnormal: rows.filter(item => item.status === 'ABNORMAL').length
  }
}

export function toTaxInvoices(payload) {
  const rows = listOf(payload)
  const items = rows.map(toTaxInvoice)
  return {
    items,
    total: Number(payload?.total) || items.length,
    summary: taxInvoiceSummary(items)
  }
}

export function toTaxInvoiceRequest(body = {}) {
  const typeMap = {
    VAT_SPECIAL: 'SPECIAL',
    VAT_NORMAL: 'GENERAL',
    E_INVOICE: 'ELECTRONIC',
    TOLL: 'GENERAL'
  }
  const net = round2(body.amount)
  const rate = rateOf(body.taxRate)
  return {
    direction: body.direction || 'OUTPUT',
    invoiceNo: String(body.no || '').trim(),
    invoiceCode: body.code ? String(body.code).trim() : null,
    invoiceType: typeMap[body.type] || 'SPECIAL',
    invoiceDate: body.invoiceDate,
    partnerName: String(body.counterparty || '').trim(),
    partnerTaxNo: body.taxNo || null,
    amountNet: net,
    taxRate: rate,
    taxAmount: round2(net * rate),
    source: 'MANUAL',
    remark: body.memo || null
  }
}

export function toTaxVatSummary(payload = {}) {
  return {
    period: pick(payload, ['period', 'periodNo'], ''),
    outputNet: num(pick(payload, ['outputNet', 'outputAmount'], 0)),
    outputTax: num(pick(payload, ['outputTax', 'outputTaxAmount'], 0)),
    inputNet: num(pick(payload, ['inputNet', 'inputAmount'], 0)),
    inputTax: num(pick(payload, ['inputTax', 'inputTaxAmount'], 0)),
    inputTransferOut: num(pick(payload, ['inputTransferOut', 'transferOut'], 0)),
    previousCredit: num(pick(payload, ['previousCredit', 'creditCarryForward'], 0)),
    payable: num(pick(payload, ['payable', 'vatPayable'], 0)),
    outputCount: Number(pick(payload, ['outputCount'], 0)) || 0,
    inputCount: Number(pick(payload, ['inputCount'], 0)) || 0,
    pendingCount: Number(pick(payload, ['pendingCount'], 0)) || 0,
    abnormalCount: Number(pick(payload, ['abnormalCount'], 0)) || 0,
    byRate: listOf(payload.byRate).map(item => ({
      rate: rateOf(pick(item, ['rate', 'taxRate'], 0)),
      outputNet: num(pick(item, ['outputNet'], 0)),
      outputTax: num(pick(item, ['outputTax'], 0)),
      inputNet: num(pick(item, ['inputNet'], 0)),
      inputTax: num(pick(item, ['inputTax'], 0)),
      netTax: num(pick(item, ['netTax'], 0))
    }))
  }
}

export function toTaxSurtax(payload = {}) {
  const items = listOf(payload.items).map(item => ({
    key: pick(item, ['key', 'code'], ''),
    name: pick(item, ['name', 'label'], ''),
    rate: rateOf(pick(item, ['rate', 'taxRate'], 0)),
    base: num(pick(item, ['base', 'taxBase'], 0)),
    amount: num(pick(item, ['amount', 'taxAmount'], 0))
  }))
  return {
    period: pick(payload, ['period'], ''),
    vatPayable: num(pick(payload, ['vatPayable', 'base'], 0)),
    items,
    total: num(pick(payload, ['total'], items.reduce((sum, item) => sum + item.amount, 0))),
    note: pick(payload, ['note', 'description'], '')
  }
}

export function toTaxCit(payload = {}) {
  const history = listOf(payload.history).map(item => ({
    quarter: pick(item, ['quarter', 'period'], ''),
    revenue: num(pick(item, ['revenue'], 0)),
    cost: num(pick(item, ['cost'], 0)),
    profit: num(pick(item, ['profit'], 0)),
    taxRate: rateOf(pick(item, ['taxRate', 'rate'], 0)),
    taxPayable: num(pick(item, ['taxPayable', 'payable'], 0)),
    prepaid: num(pick(item, ['prepaid', 'prepaidAmount'], 0)),
    due: num(pick(item, ['due', 'dueAmount'], 0)),
    paidAt: pick(item, ['paidAt'], ''),
    status: normalizeRate(pick(item, ['status'], 'PENDING')),
    voucherNo: pick(item, ['voucherNo'], '')
  }))
  return {
    period: pick(payload, ['period'], ''),
    quarter: pick(payload, ['quarter'], ''),
    revenue: num(pick(payload, ['revenue'], 0)),
    cost: num(pick(payload, ['cost'], 0)),
    profit: num(pick(payload, ['profit'], 0)),
    taxRate: rateOf(pick(payload, ['taxRate', 'rate'], 0)),
    taxPayable: num(pick(payload, ['taxPayable', 'payable'], 0)),
    prepaid: num(pick(payload, ['prepaid', 'prepaidAmount'], 0)),
    due: num(pick(payload, ['due', 'dueAmount'], 0)),
    status: normalizeRate(pick(payload, ['status'], 'PENDING')),
    history
  }
}

export function toTaxPayments(payload) {
  const rows = listOf(payload)
  const items = rows.map(item => ({
    id: String(pick(item, ['id', 'paymentId'], '')),
    no: pick(item, ['no', 'paymentNo'], ''),
    taxType: normalizeRate(pick(item, ['taxType', 'type'], 'VAT')),
    period: pick(item, ['period'], ''),
    dueDate: pick(item, ['dueDate'], ''),
    amount: num(pick(item, ['amount', 'taxAmount'], 0)),
    status: normalizeRate(pick(item, ['status'], 'PENDING')),
    paidAt: pick(item, ['paidAt', 'paymentDate'], ''),
    method: pick(item, ['method', 'paymentMethod'], ''),
    voucherNo: pick(item, ['voucherNo'], ''),
    memo: pick(item, ['memo', 'description'], '')
  }))
  return {
    items,
    total: Number(payload?.total) || items.length,
    summary: {
      pending: Number(pick(payload?.summary, ['pending'], 0)) || items.filter(item => item.status !== 'PAID').length,
      paid: Number(pick(payload?.summary, ['paid'], 0)) || items.filter(item => item.status === 'PAID').length,
      overdue: Number(pick(payload?.summary, ['overdue'], 0)) || items.filter(item => item.status === 'OVERDUE').length,
      pendingAmount: num(pick(payload?.summary, ['pendingAmount'], items.filter(item => item.status !== 'PAID').reduce((sum, item) => sum + item.amount, 0))),
      paidAmount: num(pick(payload?.summary, ['paidAmount'], items.filter(item => item.status === 'PAID').reduce((sum, item) => sum + item.amount, 0)))
    }
  }
}

export function toTaxPaymentRequest(body = {}) {
  return {
    method: body.method || 'TIPS',
    paidAt: body.paidAt || null,
    remark: body.remark || null
  }
}

export function toTaxLedger(payload) {
  const rows = listOf(payload)
  const items = rows.map(item => ({
    id: String(pick(item, ['id', 'entryId'], '')),
    date: pick(item, ['date', 'bizDate'], ''),
    period: pick(item, ['period'], ''),
    taxType: normalizeRate(pick(item, ['taxType', 'type'], 'VAT')),
    summary: pick(item, ['summary', 'memo', 'description'], ''),
    debit: num(pick(item, ['debit', 'debitAmount'], 0)),
    credit: num(pick(item, ['credit', 'creditAmount'], 0)),
    balance: num(pick(item, ['balance'], 0)),
    voucherNo: pick(item, ['voucherNo'], ''),
    voucherId: pick(item, ['voucherId'], '')
  }))
  return {
    items,
    total: Number(payload?.total) || items.length,
    summary: {
      debit: num(pick(payload?.summary, ['debit'], items.reduce((sum, item) => sum + item.debit, 0))),
      credit: num(pick(payload?.summary, ['credit'], items.reduce((sum, item) => sum + item.credit, 0))),
      balance: num(pick(payload?.summary, ['balance'], items[0]?.balance || 0))
    }
  }
}

export function toTaxDashboard(payload = {}) {
  const kpisSource = payload.kpis || payload.summary || {}
  return {
    asOfDate: pick(payload, ['asOfDate'], ''),
    period: pick(payload, ['period'], ''),
    currency: pick(payload, ['currency'], 'CNY'),
    kpis: {
      outputTax: num(pick(kpisSource, ['outputTax'], 0)),
      inputTax: num(pick(kpisSource, ['inputTax'], 0)),
      vatPayable: num(pick(kpisSource, ['vatPayable'], 0)),
      surtaxTotal: num(pick(kpisSource, ['surtaxTotal'], 0)),
      citPrepaid: num(pick(kpisSource, ['citPrepaid'], 0)),
      citDue: num(pick(kpisSource, ['citDue'], 0)),
      pendingPaymentCount: Number(pick(kpisSource, ['pendingPaymentCount'], 0)) || 0,
      pendingPaymentAmount: num(pick(kpisSource, ['pendingPaymentAmount'], 0)),
      invoiceCount: Number(pick(kpisSource, ['invoiceCount'], 0)) || 0,
      pendingInvoice: Number(pick(kpisSource, ['pendingInvoice'], 0)) || 0,
      abnormalInvoice: Number(pick(kpisSource, ['abnormalInvoice'], 0)) || 0,
      taxBurdenRate: Number(pick(kpisSource, ['taxBurdenRate'], 0)) || 0
    },
    invoiceStats: {
      total: Number(pick(payload.invoiceStats, ['total'], 0)) || 0,
      outputCount: Number(pick(payload.invoiceStats, ['outputCount'], 0)) || 0,
      inputCount: Number(pick(payload.invoiceStats, ['inputCount'], 0)) || 0,
      pending: Number(pick(payload.invoiceStats, ['pending'], 0)) || 0,
      abnormal: Number(pick(payload.invoiceStats, ['abnormal'], 0)) || 0,
      verified: Number(pick(payload.invoiceStats, ['verified'], 0)) || 0,
      registered: Number(pick(payload.invoiceStats, ['registered'], 0)) || 0,
      outputAmount: num(pick(payload.invoiceStats, ['outputAmount'], 0)),
      inputAmount: num(pick(payload.invoiceStats, ['inputAmount'], 0))
    },
    vat: toTaxVatSummary(payload.vat || {}),
    surtax: toTaxSurtax(payload.surtax || {}),
    cit: toTaxCit(payload.cit || {}),
    alerts: listOf(payload.alerts).map(item => ({
      id: pick(item, ['id'], ''),
      tone: pick(item, ['tone', 'level'], 'warn'),
      title: pick(item, ['title', 'name'], ''),
      detail: pick(item, ['detail', 'message'], ''),
      action: pick(item, ['action', 'target'], '')
    })),
    filingCalendar: listOf(payload.filingCalendar).map(item => ({
      key: pick(item, ['key'], ''),
      title: pick(item, ['title', 'name'], ''),
      period: pick(item, ['period'], ''),
      dueDate: pick(item, ['dueDate'], ''),
      status: pick(item, ['status'], '')
    })),
    recentLedger: toTaxLedger({ items: payload.recentLedger }).items
  }
}

// ------------------------------------------------------------------ 契约映射
// 契约资源：/rates、/invoices、/summaries（增值税汇总与申报）、/payments、/ledger。
// 契约没有 dashboard / periods / vat-summary / surtax / cit 端点，这些视图由适配层
// 从上述资源聚合，字段口径与 fin.yaml 的 TaxSummary / TaxInvoice / TaxPayment 一致。

/** 契约 TaxSummary → 汇总视图（状态 CALCULATED/FILED/PARTIALLY_PAID/PAID） */
export function toTaxSummaryView(summary = {}) {
  return {
    id: String(pick(summary, ['id'], '')),
    period: pick(summary, ['periodNo', 'period'], ''),
    outputTax: num(pick(summary, ['outputTax'], 0)),
    inputTax: num(pick(summary, ['inputTax'], 0)),
    vatPayable: num(pick(summary, ['vatPayable'], 0)),
    creditCarryForward: num(pick(summary, ['creditCarryForward'], 0)),
    surtaxRate: rateOf(pick(summary, ['surtaxRate'], 0)),
    surtaxAmount: num(pick(summary, ['surtaxAmount'], 0)),
    citRate: rateOf(pick(summary, ['citRate'], 0)),
    citBase: num(pick(summary, ['citBase'], 0)),
    citAmount: num(pick(summary, ['citAmount'], 0)),
    totalPayable: num(pick(summary, ['totalPayable'], 0)),
    paidAmount: num(pick(summary, ['paidAmount'], 0)),
    status: normalizeRate(pick(summary, ['status'], 'CALCULATED')),
    voucherId: pick(summary, ['voucherId'], ''),
    voucherNo: pick(summary, ['voucherNo'], ''),
    remark: pick(summary, ['remark'], ''),
    filedAt: pick(summary, ['filedAt'], ''),
    updatedAt: pick(summary, ['updatedAt'], '')
  }
}

export function toTaxSummaries(payload) {
  const rows = listOf(payload)
  return { items: rows.map(toTaxSummaryView), total: Number(payload?.total) || rows.length }
}

function sumBy(rows, picker) {
  return round2(rows.reduce((sum, item) => sum + picker(item), 0))
}

/** 按税率归集销项 / 进项：契约未提供分税率汇总，用发票池明细聚合 */
export function taxRateBuckets(invoices = []) {
  const buckets = new Map()
  invoices.forEach(item => {
    const key = String(item.taxRate || 0)
    if (!buckets.has(key)) {
      buckets.set(key, {
        rate: Number(item.taxRate) || 0,
        outputNet: 0,
        outputTax: 0,
        inputNet: 0,
        inputTax: 0,
        netTax: 0
      })
    }
    const bucket = buckets.get(key)
    if (item.direction === 'INPUT') {
      bucket.inputNet = round2(bucket.inputNet + item.amount)
      bucket.inputTax = round2(bucket.inputTax + item.taxAmount)
    } else {
      bucket.outputNet = round2(bucket.outputNet + item.amount)
      bucket.outputTax = round2(bucket.outputTax + item.taxAmount)
    }
    bucket.netTax = round2(bucket.outputTax - bucket.inputTax)
  })
  return [...buckets.values()].sort((a, b) => b.rate - a.rate)
}

/** 增值税汇总：TaxSummary + 当期发票池（分税率、张数、待查验/异常） */
export function toTaxVatSummaryFrom(invoices = [], summary = null) {
  const rows = invoices || []
  const view = summary ? toTaxSummaryView(summary) : null
  const outputRows = rows.filter(item => item.direction === 'OUTPUT')
  const inputRows = rows.filter(item => item.direction === 'INPUT')
  const outputTax = sumBy(outputRows, item => item.taxAmount)
  const inputTax = sumBy(inputRows, item => item.taxAmount)
  const payable = view ? view.vatPayable : round2(Math.max(0, outputTax - inputTax))
  return {
    id: view?.id || '',
    status: view?.status || '',
    voucherNo: view?.voucherNo || '',
    filedAt: view?.filedAt || '',
    period: view?.period || rows[0]?.period || '',
    outputNet: sumBy(outputRows, item => item.amount),
    outputTax,
    inputNet: sumBy(inputRows, item => item.amount),
    inputTax,
    inputTransferOut: 0,
    previousCredit: view?.creditCarryForward || 0,
    payable,
    surtaxRate: view?.surtaxRate || 0,
    surtaxAmount: view?.surtaxAmount || 0,
    citRate: view?.citRate || 0,
    citBase: view?.citBase || 0,
    citAmount: view?.citAmount || 0,
    totalPayable: view?.totalPayable || 0,
    paidAmount: view?.paidAmount || 0,
    outputCount: outputRows.length,
    inputCount: inputRows.length,
    pendingCount: rows.filter(item => item.status === 'PENDING').length,
    abnormalCount: rows.filter(item => item.status === 'ABNORMAL').length,
    byRate: taxRateBuckets(rows)
  }
}

/** 附加税：契约在增值税汇总内给出 surtaxRate / surtaxAmount，无独立税种明细 */
export function toTaxSurtaxFrom(summary = null) {
  if (!summary) {
    return null
  }
  const view = toTaxSummaryView(summary)
  return {
    period: view.period,
    vatPayable: view.vatPayable,
    items: [{
      key: 'SURTAX',
      name: '附加税费合计（城建税 7% + 教育费附加 3% + 地方教育附加 2%）',
      rate: view.surtaxRate,
      base: view.vatPayable,
      amount: view.surtaxAmount
    }],
    total: view.surtaxAmount,
    note: '附加税以当期应纳增值税为计征依据，随增值税汇总申报并生成计提凭证。'
  }
}

function quarterOf(period = '') {
  const month = Number(String(period).slice(5, 7)) || 0
  return month ? `Q${Math.ceil(month / 3)}` : ''
}

/** 企业所得税预缴：契约只提供预缴基数与税额（citBase/citAmount），无收入成本口径 */
export function toTaxCitFrom(summary = null) {
  if (!summary) {
    return null
  }
  const view = toTaxSummaryView(summary)
  const prepaid = view.paidAmount
  const row = {
    quarter: `${String(view.period).slice(0, 4)}${quarterOf(view.period)}`,
    revenue: 0,
    cost: 0,
    profit: view.citBase,
    taxRate: view.citRate,
    taxPayable: view.citAmount,
    prepaid,
    due: round2(view.citAmount - prepaid),
    paidAt: view.filedAt,
    status: view.status === 'PAID' ? 'PAID' : 'PENDING',
    voucherNo: view.voucherNo
  }
  return {
    period: view.period,
    quarter: row.quarter,
    revenue: row.revenue,
    cost: row.cost,
    profit: row.profit,
    taxRate: row.taxRate,
    taxPayable: row.taxPayable,
    prepaid: row.prepaid,
    due: row.due,
    status: row.status,
    history: [row]
  }
}

const PAYMENT_STATUS_LABEL = { DRAFT: 'PENDING', CONFIRMED: 'PAID' }
const PAYMENT_METHOD_LABEL = { BANK: 'BANK', CASH: 'OFFLINE', OTHER: 'OFFLINE' }

export function toTaxPayment(item = {}) {
  const status = normalizeRate(pick(item, ['status'], 'DRAFT'))
  return {
    id: String(pick(item, ['id', 'paymentId'], '')),
    no: pick(item, ['paymentNo', 'no'], ''),
    summaryId: pick(item, ['summaryId'], ''),
    taxType: normalizeRate(pick(item, ['taxType', 'type'], 'VAT')),
    period: pick(item, ['periodNo', 'period'], ''),
    dueDate: pick(item, ['paymentDate', 'dueDate'], ''),
    amount: num(pick(item, ['amount', 'taxAmount'], 0)),
    status: PAYMENT_STATUS_LABEL[status] || status,
    paidAt: pick(item, ['paidAt', 'paymentDate'], ''),
    method: PAYMENT_METHOD_LABEL[pick(item, ['method'], '')] || pick(item, ['method'], ''),
    voucherNo: pick(item, ['voucherNo'], ''),
    voucherId: pick(item, ['voucherId'], ''),
    memo: pick(item, ['remark', 'description'], ''),
    statusCode: status
  }
}

export function toTaxPaymentsFromPage(payload) {
  const items = listOf(payload).map(toTaxPayment)
  const paid = items.filter(item => item.status === 'PAID')
  const pending = items.filter(item => item.status !== 'PAID')
  return {
    items,
    total: Number(payload?.total) || items.length,
    summary: {
      pending: pending.length,
      paid: paid.length,
      overdue: items.filter(item => item.status === 'OVERDUE').length,
      pendingAmount: sumBy(pending, item => item.amount),
      paidAmount: sumBy(paid, item => item.amount)
    }
  }
}

/** 缴款单入参：契约 CreateTaxPaymentRequest（summaryId/taxType/amount/paymentDate/method） */
export function toTaxPaymentCreateRequest(body = {}) {
  const methodMap = { TIPS: 'BANK', BANK: 'BANK', OFFLINE: 'OTHER', CASH: 'CASH' }
  return {
    summaryId: body.summaryId,
    taxType: body.taxType || 'VAT',
    amount: round2(body.amount),
    paymentDate: body.paymentDate || body.paidAt || new Date().toISOString().slice(0, 10),
    method: methodMap[body.method] || 'BANK',
    referenceNo: body.referenceNo || null,
    remark: body.remark || null
  }
}

/** 税务台账：契约 TaxLedgerItem 的 direction 为 CREDIT（计提）/DEBIT（缴纳） */
export function toTaxLedgerReport(payload = {}, vouchers = {}) {
  const items = listOf(payload.items).map(item => {
    const sourceType = String(item.sourceType || '')
    const sourceRef = String(item.sourceRef || '')
    const voucher = vouchers[`${sourceType}:${sourceRef}`] || {}
    return {
      id: String(pick(item, ['id'], '')),
      date: pick(item, ['occurredAt'], ''),
      period: pick(item, ['periodNo', 'period'], ''),
      taxType: normalizeRate(pick(item, ['taxType'], 'VAT')),
      direction: normalizeRate(pick(item, ['direction'], 'CREDIT')),
      summary: pick(item, ['description'], ''),
      debit: String(item.direction).toUpperCase() === 'DEBIT' ? num(item.amount) : 0,
      credit: String(item.direction).toUpperCase() === 'CREDIT' ? num(item.amount) : 0,
      balance: num(pick(item, ['balanceAmount'], 0)),
      voucherNo: voucher.voucherNo || '',
      voucherId: voucher.voucherId || '',
      sourceType,
      sourceRef
    }
  })
  return {
    items,
    total: Number(payload.itemCount) || items.length,
    balances: payload.balances || {},
    summary: {
      debit: sumBy(items, item => item.debit),
      credit: sumBy(items, item => item.credit),
      balance: items.length ? items[items.length - 1].balance : 0
    }
  }
}

/** 所属期列表：契约没有期间资源，从汇总与发票池的 periodNo 聚合 */
export function toTaxPeriods(invoices = [], summaries = []) {
  const periods = new Set()
  ;(invoices || []).forEach(item => item.period && periods.add(item.period))
  ;(summaries || []).forEach(item => item.period && periods.add(item.period))
  return {
    items: [...periods].sort().reverse().map(period => ({ id: period, name: period }))
  }
}

/** 税务看板：由发票池、增值税汇总、缴款单与台账聚合 */
export function toTaxDashboardFrom({ invoices = [], summaries = [], payments = [], ledger = null, vouchers = {} } = {}) {
  const latest = [...summaries].sort((a, b) => String(a.period).localeCompare(String(b.period))).pop() || null
  const vat = toTaxVatSummaryFrom(
    (invoices || []).filter(item => !latest || item.period === latest.period),
    latest
  )
  const surtax = toTaxSurtaxFrom(latest)
  const cit = toTaxCitFrom(latest)
  const pendingPayments = (payments || []).filter(item => item.status !== 'PAID')
  const pendingInvoices = (invoices || []).filter(item => item.status === 'PENDING')
  const abnormalInvoices = (invoices || []).filter(item => item.status === 'ABNORMAL')
  const ledgerView = ledger
    ? toTaxLedgerReport(ledger, vouchers)
    : { items: [], total: 0, summary: { debit: 0, credit: 0, balance: 0 } }
  const alerts = []
  if (pendingInvoices.length) {
    alerts.push({
      id: 'tax-invoice-pending',
      tone: 'warn',
      title: `${pendingInvoices.length} 张发票待查验`,
      detail: '发票池中存在未查验发票，查验通过后方可作为进项抵扣与申报依据。',
      action: 'invoices'
    })
  }
  if (abnormalInvoices.length) {
    alerts.push({
      id: 'tax-invoice-abnormal',
      tone: 'danger',
      title: `${abnormalInvoices.length} 张发票查验未通过`,
      detail: '查验结果为 FAILED 的发票需作废后重新登记。',
      action: 'invoices'
    })
  }
  if (pendingPayments.length) {
    alerts.push({
      id: 'tax-payment-pending',
      tone: 'warn',
      title: `${pendingPayments.length} 笔税款待缴纳`,
      detail: `待缴金额 ${sumBy(pendingPayments, item => item.amount)} 元，请在申报期限内完成缴款。`,
      action: 'payments'
    })
  }
  return {
    asOfDate: new Date().toISOString().slice(0, 10),
    period: latest?.period || vat.period,
    currency: 'CNY',
    kpis: {
      outputTax: vat.outputTax,
      inputTax: vat.inputTax,
      vatPayable: vat.payable,
      surtaxTotal: vat.surtaxAmount,
      citPrepaid: cit?.prepaid || 0,
      citDue: cit?.due || 0,
      pendingPaymentCount: pendingPayments.length,
      pendingPaymentAmount: sumBy(pendingPayments, item => item.amount),
      invoiceCount: (invoices || []).length,
      pendingInvoice: pendingInvoices.length,
      abnormalInvoice: abnormalInvoices.length,
      taxBurdenRate: vat.outputNet > 0 ? vat.payable / vat.outputNet : 0
    },
    invoiceStats: {
      total: (invoices || []).length,
      outputCount: vat.outputCount,
      inputCount: vat.inputCount,
      pending: pendingInvoices.length,
      abnormal: abnormalInvoices.length,
      verified: (invoices || []).filter(item => item.status === 'VERIFIED').length,
      registered: (invoices || []).filter(item => item.status === 'REGISTERED').length,
      outputAmount: vat.outputNet,
      inputAmount: vat.inputNet
    },
    vat,
    surtax: surtax || { period: '', vatPayable: 0, items: [], total: 0 },
    cit: cit || { period: '', quarter: '', history: [] },
    alerts,
    filingCalendar: (summaries || []).map(item => ({
      key: `summary-${item.id}`,
      title: `${item.period} 增值税及附加税费申报`,
      period: item.period,
      dueDate: '',
      status: item.status
    })),
    recentLedger: ledgerView.items.slice(-5).reverse()
  }
}

