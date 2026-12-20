// 真实接口适配层：/api/crm/** 响应 → 微应用视图模型
// 契约文件 ecosystem/contracts/openapi/crm.yaml 由后端产出；未就绪前按 REST 约定实现，
// 所有字段差异（camelCase / snake_case、金额单位、嵌套结构）只在此文件消化，组件层不感知。

function pick(source, keys, fallback = undefined) {
  for (const key of keys) {
    if (source && source[key] !== undefined && source[key] !== null) {
      return source[key]
    }
  }
  return fallback
}

function asArray(value) {
  return Array.isArray(value) ? value : []
}

function num(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

/** 概率兼容 0-1 小数与 0-100 整数 */
function probabilityOf(value) {
  const number = num(value)
  if (!number) {
    return 0
  }
  return number > 1 ? number / 100 : number
}

// ---------------------------------------------------------------- 枚举映射
// 契约（ecosystem/contracts/openapi/crm.yaml）与视图枚举的差异只在此文件消化：
// 账户状态 契约 ACTIVE/INACTIVE ↔ 视图 ACTIVE/POTENTIAL/INACTIVE/CHURNED
// 账户等级 契约 KA/A/B/C ↔ 视图 A/B/C/D
// 线索状态 契约 NEW/QUALIFIED/CONVERTED/INVALID ↔ 视图 NEW/CONTACTED/QUALIFIED/CONVERTED/LOST
// 线索来源 契约 WEBSITE/PHONE/… ↔ 视图 WEB/OUTBOUND/AD/…
// 商机阶段 契约 QUALIFICATION/SOLUTION ↔ 视图 QUALIFY/PROPOSAL
// 报价状态 契约 DRAFT/PENDING/APPROVED/REJECTED ↔ 视图 DRAFT/PENDING_APPROVAL/APPROVED/REJECTED（已转合同由 convertedContractId 推导 CONVERTED）
// 合同状态 契约 DRAFT/PENDING/SIGNED/PERFORMING/COMPLETED/TERMINATED ↔ 视图 DRAFT/PENDING_SIGN/SIGNED/ACTIVE/CLOSED

const ACCOUNT_STATUS_TO_API = {
  ACTIVE: 'ACTIVE',
  POTENTIAL: 'ACTIVE',
  INACTIVE: 'INACTIVE',
  CHURNED: 'INACTIVE'
}

const ACCOUNT_LEVEL_TO_API = { A: 'KA', B: 'A', C: 'B', D: 'C' }
const ACCOUNT_LEVEL_TO_VIEW = { KA: 'A', A: 'B', B: 'C', C: 'D' }

const LEAD_STATUS_TO_API = {
  NEW: 'NEW',
  CONTACTED: 'QUALIFIED',
  QUALIFIED: 'QUALIFIED',
  CONVERTED: 'CONVERTED',
  LOST: 'INVALID'
}
const LEAD_STATUS_TO_VIEW = {
  NEW: 'NEW',
  QUALIFIED: 'QUALIFIED',
  CONVERTED: 'CONVERTED',
  INVALID: 'LOST'
}

const LEAD_SOURCE_TO_API = {
  WEB: 'WEBSITE',
  WEBSITE: 'WEBSITE',
  EXHIBITION: 'EXHIBITION',
  REFERRAL: 'REFERRAL',
  PARTNER: 'PARTNER',
  AD: 'ADVERTISEMENT',
  ADVERTISEMENT: 'ADVERTISEMENT',
  OUTBOUND: 'OTHER',
  PHONE: 'PHONE',
  OTHER: 'OTHER'
}
const LEAD_SOURCE_TO_VIEW = {
  WEBSITE: 'WEB',
  PHONE: 'PHONE',
  EXHIBITION: 'EXHIBITION',
  REFERRAL: 'REFERRAL',
  PARTNER: 'PARTNER',
  ADVERTISEMENT: 'AD',
  OTHER: 'OTHER'
}

const STAGE_TO_API = {
  QUALIFY: 'QUALIFICATION',
  QUALIFICATION: 'QUALIFICATION',
  PROPOSAL: 'SOLUTION',
  SOLUTION: 'SOLUTION',
  NEGOTIATION: 'NEGOTIATION',
  WON: 'WON',
  LOST: 'LOST'
}
const STAGE_TO_VIEW = {
  QUALIFICATION: 'QUALIFY',
  SOLUTION: 'PROPOSAL',
  NEGOTIATION: 'NEGOTIATION',
  WON: 'WON',
  LOST: 'LOST'
}

const QUOTE_STATUS_TO_API = {
  DRAFT: 'DRAFT',
  PENDING_APPROVAL: 'PENDING',
  APPROVED: 'APPROVED',
  CONVERTED: 'APPROVED',
  REJECTED: 'REJECTED'
}
const QUOTE_STATUS_TO_VIEW = {
  DRAFT: 'DRAFT',
  PENDING: 'PENDING_APPROVAL',
  APPROVED: 'APPROVED',
  REJECTED: 'REJECTED'
}

const CONTRACT_STATUS_TO_API = {
  DRAFT: 'DRAFT',
  PENDING_SIGN: 'PENDING',
  SIGNED: 'SIGNED',
  ACTIVE: 'PERFORMING',
  CLOSED: 'COMPLETED'
}
const CONTRACT_STATUS_TO_VIEW = {
  DRAFT: 'DRAFT',
  PENDING: 'PENDING_SIGN',
  SIGNED: 'SIGNED',
  PERFORMING: 'ACTIVE',
  COMPLETED: 'CLOSED',
  TERMINATED: 'CLOSED'
}

// 售后服务与工单、渠道与经销：契约枚举 ↔ 视图枚举（契约见 crm.yaml）
const SERVICE_STATUS_TO_VIEW = {
  NEW: 'PENDING',
  ASSIGNED: 'ASSIGNED',
  IN_PROGRESS: 'IN_PROGRESS',
  COMPLETED: 'RESOLVED',
  FOLLOW_UP: 'RESOLVED',
  CLOSED: 'CLOSED',
  CANCELLED: 'CANCELLED'
}
const SERVICE_STATUS_TO_API = {
  PENDING: 'NEW',
  ASSIGNED: 'ASSIGNED',
  IN_PROGRESS: 'IN_PROGRESS',
  RESOLVED: 'COMPLETED',
  CLOSED: 'CLOSED',
  CANCELLED: 'CANCELLED'
}
const SERVICE_PRIORITY_TO_VIEW = { URGENT: 'P1', HIGH: 'P2', NORMAL: 'P3', LOW: 'P4' }
const SERVICE_PRIORITY_TO_API = { P1: 'URGENT', P2: 'HIGH', P3: 'NORMAL', P4: 'LOW' }
const SERVICE_TYPE_TO_VIEW = {
  REPAIR: 'INCIDENT',
  INSTALL: 'INSTALL',
  MAINTENANCE: 'MAINTENANCE',
  CONSULT: 'CONSULT',
  OTHER: 'INCIDENT'
}
const SERVICE_TYPE_TO_API = {
  INCIDENT: 'REPAIR',
  CONSULT: 'CONSULT',
  INSTALL: 'INSTALL',
  MAINTENANCE: 'MAINTENANCE',
  COMPLAINT: 'OTHER'
}
const DEALER_LEVEL_TO_VIEW = { S: 'STRATEGIC', A: 'GOLD', B: 'SILVER', C: 'BRONZE' }
const DEALER_LEVEL_TO_API = { STRATEGIC: 'S', GOLD: 'A', SILVER: 'B', BRONZE: 'C' }
const REBATE_BASIS_TO_VIEW = { ORDER_AMOUNT: 'SALES', SALES_AMOUNT: 'SALES' }
const REBATE_BASIS_TO_API = { SALES: 'ORDER_AMOUNT', PAYMENT: 'ORDER_AMOUNT', GROWTH: 'ORDER_AMOUNT' }
const REBATE_STATUS_TO_VIEW = { DRAFT: 'PENDING', CANCELLED: 'CANCELLED' }
const REBATE_STATUS_TO_API = { PENDING: 'DRAFT', PAID: 'SETTLED' }

function mapEnum(table, value, fallback = '') {
  if (value === undefined || value === null || value === '') {
    return fallback
  }
  return table[String(value).toUpperCase()] || String(value)
}

/** 列表查询参数：视图枚举 → 契约枚举，ALL/空值不下发 */
export function toAccountQuery(params = {}) {
  return {
    ...params,
    status: params.status && params.status !== 'ALL'
      ? mapEnum(ACCOUNT_STATUS_TO_API, params.status) : undefined,
    level: params.level && params.level !== 'ALL'
      ? mapEnum(ACCOUNT_LEVEL_TO_API, params.level) : undefined
  }
}

export function toLeadQuery(params = {}) {
  return {
    ...params,
    status: params.status && params.status !== 'ALL'
      ? mapEnum(LEAD_STATUS_TO_API, params.status) : undefined,
    source: params.source && params.source !== 'ALL'
      ? mapEnum(LEAD_SOURCE_TO_API, params.source) : undefined
  }
}

export function toOpportunityQuery(params = {}) {
  return {
    ...params,
    stage: params.stage && params.stage !== 'ALL'
      ? mapEnum(STAGE_TO_API, params.stage) : undefined
  }
}

/** 阶段推进请求：视图阶段 → 契约阶段 */
export function toAdvanceRequest(stage) {
  return { stage: mapEnum(STAGE_TO_API, stage) }
}

export function toQuoteQuery(params = {}) {
  return {
    ...params,
    status: params.status && params.status !== 'ALL'
      ? mapEnum(QUOTE_STATUS_TO_API, params.status) : undefined
  }
}

export function toContractQuery(params = {}) {
  return {
    ...params,
    status: params.status && params.status !== 'ALL'
      ? mapEnum(CONTRACT_STATUS_TO_API, params.status) : undefined
  }
}

export function toMeta(payload) {
  return {
    owners: pick(payload, ['owners', 'salesOwners'], []) || [],
    industries: pick(payload, ['industries'], []) || [],
    taxRates: pick(payload, ['taxRates', 'tax_rates'], [0.13, 0.09, 0.06, 0.03]) || []
  }
}

export function toContact(payload = {}) {
  return {
    id: String(pick(payload, ['id', 'contactId', 'contact_id'], '')),
    name: pick(payload, ['name', 'contactName', 'contact_name'], ''),
    title: pick(payload, ['title', 'position', 'jobTitle', 'job_title'], ''),
    phone: pick(payload, ['phone', 'mobile'], ''),
    email: pick(payload, ['email'], ''),
    primary: Boolean(pick(payload, ['primary', 'isPrimary', 'is_primary'], false))
  }
}

export function toAccount(payload = {}) {
  const contacts = pick(payload, ['contacts'], [])
  const tags = pick(payload, ['tags'], [])
  return {
    id: String(pick(payload, ['id', 'accountId', 'account_id'], '')),
    no: pick(payload, ['no', 'code', 'accountNo', 'account_no'], ''),
    name: pick(payload, ['name', 'accountName', 'account_name'], ''),
    shortName: pick(payload, ['shortName', 'short_name'], ''),
    industry: pick(payload, ['industry'], 'IT'),
    scale: pick(payload, ['scale', 'companySize', 'company_size'], 'MEDIUM'),
    level: mapEnum(ACCOUNT_LEVEL_TO_VIEW, pick(payload, ['level', 'grade'], 'C'), 'C'),
    status: pick(payload, ['status'], 'ACTIVE'),
    owner: pick(payload, ['owner', 'ownerName', 'owner_name'], ''),
    region: pick(payload, ['region'], ''),
    website: pick(payload, ['website'], ''),
    phone: pick(payload, ['phone'], ''),
    email: pick(payload, ['email'], ''),
    address: pick(payload, ['address'], ''),
    taxNo: pick(payload, ['taxNo', 'tax_no'], ''),
    creditLimit: num(pick(payload, ['creditLimit', 'credit_limit'], 0)),
    annualRevenue: num(pick(payload, ['annualRevenue', 'annual_revenue'], 0)),
    employees: num(pick(payload, ['employees', 'employeeCount', 'employee_count'], 0)),
    healthScore: num(pick(payload, ['healthScore', 'health_score'], 0)),
    source: pick(payload, ['source'], ''),
    tags: Array.isArray(tags) ? tags.map(item => (typeof item === 'string' ? item : item?.name)).filter(Boolean) : [],
    contacts: (Array.isArray(contacts) ? contacts : []).map(toContact),
    contactCount: num(pick(payload, ['contactCount', 'contact_count'], (contacts || []).length)),
    primaryContact: pick(payload, ['primaryContact', 'primary_contact'], ''),
    opportunityCount: num(pick(payload, ['opportunityCount', 'opportunity_count'], 0)),
    openOpportunityCount: num(pick(payload, ['openOpportunityCount', 'open_opportunity_count'], 0)),
    pipelineAmount: num(pick(payload, ['pipelineAmount', 'pipeline_amount'], 0)),
    contractCount: num(pick(payload, ['contractCount', 'contract_count'], 0)),
    contractAmount: num(pick(payload, ['contractAmount', 'contract_amount'], 0)),
    invoiceAmount: num(pick(payload, ['invoiceAmount', 'invoice_amount'], 0)),
    unpaidAmount: num(pick(payload, ['unpaidAmount', 'unpaid_amount'], 0)),
    createdAt: pick(payload, ['createdAt', 'created_at'], ''),
    updatedAt: pick(payload, ['updatedAt', 'updated_at'], ''),
    lastActivityAt: pick(payload, ['lastActivityAt', 'last_activity_at'], ''),
    remark: pick(payload, ['remark', 'note', 'description'], '')
  }
}

export function toAccountPage(payload = {}) {
  const items = asArray(pick(payload, ['items', 'records', 'list', 'content'], []))
  return {
    items: items.map(toAccount),
    total: num(pick(payload, ['total', 'totalElements', 'total_elements'], items.length)),
    page: num(pick(payload, ['page', 'pageNo', 'number'], 1)) || 1,
    size: num(pick(payload, ['size', 'pageSize', 'page_size'], items.length)) || items.length,
    summary: payload.summary ? {
      total: num(payload.summary.total),
      active: num(payload.summary.active),
      potential: num(payload.summary.potential),
      churned: num(payload.summary.churned),
      pipelineAmount: num(pick(payload.summary, ['pipelineAmount', 'pipeline_amount'], 0)),
      contractAmount: num(pick(payload.summary, ['contractAmount', 'contract_amount'], 0)),
      unpaidAmount: num(pick(payload.summary, ['unpaidAmount', 'unpaid_amount'], 0)),
      highValue: num(pick(payload.summary, ['highValue', 'high_value'], 0))
    } : null
  }
}

function toTimelineItem(item = {}) {
  return {
    id: String(pick(item, ['id', 'activityId', 'activity_id'], '')),
    accountId: String(pick(item, ['accountId', 'account_id'], '')),
    accountName: pick(item, ['accountName', 'account_name'], ''),
    type: pick(item, ['type', 'activityType', 'activity_type'], 'NOTE'),
    typeLabel: pick(item, ['typeLabel', 'type_label'], ''),
    title: pick(item, ['title', 'subject'], ''),
    content: pick(item, ['content', 'description', 'detail'], ''),
    actor: pick(item, ['actor', 'operator', 'createdBy', 'created_by'], ''),
    at: pick(item, ['at', 'occurredAt', 'occurred_at', 'createdAt', 'created_at'], '')
  }
}

export function toTimeline(payload = {}) {
  const items = Array.isArray(payload) ? payload : (pick(payload, ['items', 'records', 'list'], []) || [])
  return items.map(toTimelineItem)
}

export function toAggregate(payload = {}) {
  // 契约 /accounts/{id}/360 返回 { account, contacts, timeline, stats, opportunities, quotes, contracts, invoices, orders }
  const stats = payload.stats || payload.summary || payload
  const timeline = Array.isArray(payload.timeline) ? payload.timeline.map(toTimelineItem) : []
  const opportunities = (payload.opportunities || []).map(toOpportunity)
  const quotes = (payload.quotes || []).map(toQuote)
  const contracts = (payload.contracts || []).map(toContract)
  const invoices = (payload.invoices || []).map(item => ({
    id: String(pick(item, ['id', 'invoiceId', 'invoice_id'], '')),
    no: pick(item, ['no', 'invoiceNo', 'invoice_no'], ''),
    contractId: String(pick(item, ['contractId', 'contract_id'], '')),
    accountId: String(pick(item, ['accountId', 'account_id'], '')),
    amount: num(pick(item, ['amount', 'totalAmount', 'total_amount'], 0)),
    paidAmount: num(pick(item, ['paidAmount', 'paid_amount'], 0)),
    status: pick(item, ['status'], 'ISSUED'),
    issuedAt: pick(item, ['issuedAt', 'issued_at', 'issueDate', 'issue_date', 'invoiceDate',
      'invoice_date'], ''),
    dueAt: pick(item, ['dueAt', 'due_at', 'dueDate', 'due_date'], '')
  }))
  const round = value => Math.round(value * 100) / 100
  const weightedAmount = opportunities.reduce((total, item) => total + item.weightedAmount, 0)
  const invoicedAmount = invoices.reduce((total, item) => total + item.amount, 0)
  const unpaidAmount = invoices.reduce((total, item) => total + (item.amount - item.paidAmount), 0)
  return {
    accountId: String(pick(payload, ['accountId', 'account_id'], '')),
    account: payload.account ? toAccount(payload.account) : null,
    contacts: (payload.contacts || []).map(toContact),
    timeline,
    summary: {
      opportunityCount: num(pick(stats, ['opportunityCount', 'opportunity_count'],
        opportunities.length)),
      openOpportunityCount: num(pick(stats, ['openOpportunityCount', 'open_opportunity_count'],
        opportunities.filter(item => item.isOpen).length)),
      pipelineAmount: num(pick(stats, ['pipelineAmount', 'pipeline_amount', 'openOpportunityAmount',
        'open_opportunity_amount'], opportunities.filter(item => item.isOpen)
        .reduce((total, item) => total + item.amount, 0))),
      weightedAmount: num(pick(stats, ['weightedAmount', 'weighted_amount'], round(weightedAmount))),
      quoteCount: num(pick(stats, ['quoteCount', 'quote_count'], quotes.length)),
      quoteAmount: num(pick(stats, ['quoteAmount', 'quote_amount', 'approvedQuoteAmount',
        'approved_quote_amount'], quotes.reduce((total, item) => total + item.amount, 0))),
      contractCount: num(pick(stats, ['contractCount', 'contract_count'], contracts.length)),
      contractAmount: num(pick(stats, ['contractAmount', 'contract_amount',
        'signedContractAmount', 'signed_contract_amount'], contracts
        .reduce((total, item) => total + item.amount, 0))),
      invoiceCount: num(pick(stats, ['invoiceCount', 'invoice_count'], invoices.length)),
      invoicedAmount: num(pick(stats, ['invoicedAmount', 'invoiced_amount'], round(invoicedAmount))),
      unpaidAmount: num(pick(stats, ['unpaidAmount', 'unpaid_amount'], round(unpaidAmount))),
      overdueCount: num(pick(stats, ['overdueCount', 'overdue_count'],
        invoices.filter(item => item.status === 'OVERDUE').length)),
      lastActivityAt: pick(stats, ['lastActivityAt', 'last_activity_at'], timeline[0]?.at || '')
    },
    opportunities,
    quotes,
    contracts,
    invoices
  }
}

export function toLead(payload = {}) {
  const leadNo = pick(payload, ['no', 'code', 'leadNo', 'lead_no'], '')
  const source = mapEnum(LEAD_SOURCE_TO_VIEW, pick(payload, ['source'], 'OTHER'), 'OTHER')
  return {
    id: String(pick(payload, ['id', 'leadId', 'lead_id'], '')),
    no: leadNo,
    name: pick(payload, ['name', 'leadName', 'lead_name'], ''),
    company: pick(payload, ['company', 'companyName', 'company_name', 'name'], ''),
    contactName: pick(payload, ['contactName', 'contact_name'], ''),
    title: pick(payload, ['title'], ''),
    phone: pick(payload, ['phone', 'mobile', 'contactPhone', 'contact_phone'], ''),
    email: pick(payload, ['email', 'contactEmail', 'contact_email'], ''),
    source,
    status: mapEnum(LEAD_STATUS_TO_VIEW, pick(payload, ['status'], 'NEW'), 'NEW'),
    owner: pick(payload, ['owner', 'ownerName', 'owner_name'], ''),
    industry: pick(payload, ['industry'], 'IT'),
    region: pick(payload, ['region'], ''),
    score: num(pick(payload, ['score'], 0)),
    estimatedAmount: num(pick(payload, ['estimatedAmount', 'estimated_amount'], 0)),
    createdAt: pick(payload, ['createdAt', 'created_at'], ''),
    updatedAt: pick(payload, ['updatedAt', 'updated_at'], ''),
    remark: pick(payload, ['remark', 'note'], ''),
    lostReason: pick(payload, ['lostReason', 'lost_reason', 'invalidReason', 'invalid_reason'], ''),
    convertedAccountId: String(pick(payload, ['convertedAccountId', 'converted_account_id',
      'accountId', 'account_id'], '')),
    accountName: pick(payload, ['accountName', 'account_name'], ''),
    opportunities: (payload.opportunities || []).map(toOpportunity)
  }
}

export function toLeadPage(payload = {}) {
  const items = asArray(pick(payload, ['items', 'records', 'list', 'content'], []))
  return {
    items: items.map(toLead),
    total: num(pick(payload, ['total', 'totalElements', 'total_elements'], items.length)),
    page: num(pick(payload, ['page', 'pageNo', 'number'], 1)) || 1,
    size: num(pick(payload, ['size', 'pageSize', 'page_size'], items.length)) || items.length,
    summary: payload.summary ? {
      total: num(payload.summary.total),
      newCount: num(pick(payload.summary, ['newCount', 'new_count'], 0)),
      qualified: num(payload.summary.qualified),
      converted: num(payload.summary.converted),
      lost: num(payload.summary.lost),
      estimatedAmount: num(pick(payload.summary, ['estimatedAmount', 'estimated_amount'], 0))
    } : null
  }
}

export function toOpportunity(payload = {}) {
  const amountValue = num(pick(payload, ['amount', 'expectedAmount', 'expected_amount', 'totalAmount', 'total_amount'], 0))
  const probability = probabilityOf(pick(payload, ['probability', 'winRate', 'win_rate'], 0))
  const competitors = pick(payload, ['competitors'], []) || []
  const stage = mapEnum(STAGE_TO_VIEW, pick(payload, ['stage'], 'QUALIFICATION'), 'QUALIFY')
  const competitorText = pick(payload, ['competitor'], '')
  return {
    id: String(pick(payload, ['id', 'opportunityId', 'opportunity_id'], '')),
    no: pick(payload, ['no', 'code', 'opportunityNo', 'opportunity_no'], ''),
    name: pick(payload, ['name', 'opportunityName', 'opportunity_name'], ''),
    accountId: String(pick(payload, ['accountId', 'account_id'], '')),
    accountName: pick(payload, ['accountName', 'account_name'], ''),
    accountLevel: pick(payload, ['accountLevel', 'account_level'], ''),
    stage,
    amount: amountValue,
    probability,
    weightedAmount: num(pick(payload, ['weightedAmount', 'weighted_amount', 'forecastAmount',
      'forecast_amount'], amountValue * probability)),
    expectedCloseDate: pick(payload, ['expectedCloseDate', 'expected_close_date'], ''),
    owner: pick(payload, ['owner', 'ownerName', 'owner_name'], ''),
    source: pick(payload, ['source'], ''),
    competitor: competitorText,
    competitors: (Array.isArray(competitors) ? competitors : []).map(item => ({
      name: pick(item, ['name', 'competitorName', 'competitor_name'], ''),
      threat: pick(item, ['threat', 'level'], 'MEDIUM'),
      note: pick(item, ['note', 'remark', 'description'], '')
    })),
    competitorCount: num(pick(payload, ['competitorCount', 'competitor_count'],
      (competitors || []).length || (competitorText ? 1 : 0))),
    winReason: pick(payload, ['winReason', 'win_reason'], ''),
    lossReason: pick(payload, ['lossReason', 'loss_reason'], ''),
    closeNote: pick(payload, ['closeNote', 'close_note'], ''),
    isOpen: pick(payload, ['isOpen', 'is_open'], !['WON', 'LOST'].includes(stage)),
    createdAt: pick(payload, ['createdAt', 'created_at'], ''),
    updatedAt: pick(payload, ['updatedAt', 'updated_at'], ''),
    account: payload.account ? toAccount(payload.account) : null
  }
}

export function toOpportunityPage(payload = {}) {
  const items = asArray(pick(payload, ['items', 'records', 'list', 'content'], []))
  return {
    items: items.map(toOpportunity),
    total: num(pick(payload, ['total', 'totalElements', 'total_elements'], items.length)),
    summary: payload.summary ? {
      total: num(payload.summary.total),
      open: num(payload.summary.open),
      pipelineAmount: num(pick(payload.summary, ['pipelineAmount', 'pipeline_amount'], 0)),
      weightedAmount: num(pick(payload.summary, ['weightedAmount', 'weighted_amount'], 0)),
      wonAmount: num(pick(payload.summary, ['wonAmount', 'won_amount'], 0)),
      wonCount: num(pick(payload.summary, ['wonCount', 'won_count'], 0)),
      lostCount: num(pick(payload.summary, ['lostCount', 'lost_count'], 0)),
      expectedCloseSoon: num(pick(payload.summary, ['expectedCloseSoon', 'expected_close_soon'], 0))
    } : null
  }
}

function toQuoteLine(payload = {}, index = 0) {
  const quantityValue = num(pick(payload, ['quantity', 'qty'], 1))
  const unitPrice = num(pick(payload, ['unitPrice', 'unit_price', 'price'], 0))
  const discountRate = num(pick(payload, ['discountRate', 'discount_rate', 'discount'], 0))
  return {
    id: String(pick(payload, ['id', 'lineId', 'line_id'], `line_${index}`)),
    itemName: pick(payload, ['itemName', 'item_name', 'name', 'productName', 'product_name'], ''),
    spec: pick(payload, ['spec', 'specification'], ''),
    unit: pick(payload, ['unit'], '项'),
    quantity: quantityValue,
    unitPrice,
    discountRate: discountRate > 1 ? discountRate / 100 : discountRate
  }
}

export function toQuote(payload = {}) {
  const lines = (pick(payload, ['lines', 'items'], []) || []).map(toQuoteLine)
  const computedGross = lines.reduce((total, line) => total + line.quantity * line.unitPrice, 0)
  const gross = num(pick(payload, ['subtotalAmount', 'subtotal_amount'], computedGross))
  const discountRate = num(pick(payload, ['discountRate', 'discount_rate'], 0))
  const totalAmount = num(pick(payload, ['totalAmount', 'total_amount', 'amount'],
    gross * (1 - discountRate)))
  const convertedContractId = String(pick(payload, ['convertedContractId', 'converted_contract_id'], ''))
  const status = convertedContractId
    ? 'CONVERTED'
    : mapEnum(QUOTE_STATUS_TO_VIEW, pick(payload, ['status'], 'DRAFT'), 'DRAFT')
  const version = num(pick(payload, ['version'], 1)) || 1
  const rawVersions = pick(payload, ['versions'], []) || []
  const versions = (rawVersions.length ? rawVersions : [{
    version,
    amount: totalAmount,
    discountRate,
    status,
    createdAt: pick(payload, ['createdAt', 'created_at'], ''),
    note: pick(payload, ['remark'], '')
  }]).map(item => ({
    version: num(pick(item, ['version'], version)),
    amount: num(pick(item, ['amount', 'totalAmount', 'total_amount'], totalAmount)),
    discountRate: num(pick(item, ['discountRate', 'discount_rate'], discountRate)),
    status: mapEnum(QUOTE_STATUS_TO_VIEW, pick(item, ['status'], status), status),
    createdAt: pick(item, ['createdAt', 'created_at'], ''),
    note: pick(item, ['note', 'remark'], '')
  }))
  const approval = payload.approval || {
    approver: pick(payload, ['approvedBy', 'approved_by'], ''),
    at: pick(payload, ['approvedAt', 'approved_at'], ''),
    comment: pick(payload, ['approvalNote', 'approval_note'], ''),
    decision: pick(payload, ['status'], '') === 'APPROVED' ? 'APPROVED'
      : (pick(payload, ['status'], '') === 'REJECTED' ? 'REJECTED' : '')
  }
  const taxRate = num(pick(payload, ['taxRate', 'tax_rate'], 0))
  return {
    id: String(pick(payload, ['id', 'quoteId', 'quote_id'], '')),
    no: pick(payload, ['no', 'code', 'quoteNo', 'quote_no'], ''),
    accountId: String(pick(payload, ['accountId', 'account_id'], '')),
    accountName: pick(payload, ['accountName', 'account_name'], ''),
    opportunityId: String(pick(payload, ['opportunityId', 'opportunity_id'], '')),
    opportunityName: pick(payload, ['opportunityName', 'opportunity_name'], ''),
    status,
    latest: pick(payload, ['latest'], true),
    version,
    owner: pick(payload, ['owner', 'ownerName', 'owner_name'], ''),
    validUntil: pick(payload, ['validUntil', 'valid_until'], ''),
    taxRate,
    discountRate,
    currency: pick(payload, ['currency'], 'CNY'),
    lines,
    lineCount: lines.length,
    versions,
    versionCount: versions.length || 1,
    amount: totalAmount,
    gross,
    net: totalAmount,
    taxAmount: 0,
    approval: {
      approver: pick(approval, ['approver'], ''),
      at: pick(approval, ['at', 'approvedAt', 'approved_at'], ''),
      comment: pick(approval, ['comment'], ''),
      decision: pick(approval, ['decision'], '')
    },
    contractId: convertedContractId,
    createdAt: pick(payload, ['createdAt', 'created_at'], ''),
    updatedAt: pick(payload, ['updatedAt', 'updated_at'], ''),
    remark: pick(payload, ['remark', 'note'], '')
  }
}

export function toQuotePage(payload = {}) {
  const items = asArray(pick(payload, ['items', 'records', 'list', 'content'], []))
  return {
    items: items.map(toQuote),
    total: num(pick(payload, ['total', 'totalElements', 'total_elements'], items.length)),
    page: num(pick(payload, ['page', 'pageNo', 'number'], 1)) || 1,
    size: num(pick(payload, ['size', 'pageSize', 'page_size'], items.length)) || items.length,
    summary: payload.summary ? {
      total: num(payload.summary.total),
      pendingApproval: num(pick(payload.summary, ['pendingApproval', 'pending_approval'], 0)),
      approved: num(payload.summary.approved),
      converted: num(payload.summary.converted),
      totalAmount: num(pick(payload.summary, ['totalAmount', 'total_amount'], 0))
    } : null
  }
}

export function toContract(payload = {}) {
  const amountValue = num(pick(payload, ['amount', 'totalAmount', 'total_amount'], 0))
  const endDate = pick(payload, ['endDate', 'end_date'], '')
  const daysToEnd = endDate ? Math.ceil((new Date(endDate).getTime() - Date.now()) / 86400000) : 0
  return {
    id: String(pick(payload, ['id', 'contractId', 'contract_id'], '')),
    no: pick(payload, ['no', 'code', 'contractNo', 'contract_no'], ''),
    name: pick(payload, ['name', 'title', 'contractName', 'contract_name'], ''),
    accountId: String(pick(payload, ['accountId', 'account_id'], '')),
    accountName: pick(payload, ['accountName', 'account_name'], ''),
    opportunityId: String(pick(payload, ['opportunityId', 'opportunity_id'], '')),
    quoteId: String(pick(payload, ['quoteId', 'quote_id'], '')),
    grcContractId: String(pick(payload, ['grcContractId', 'grc_contract_id'], '')),
    amount: amountValue,
    status: mapEnum(CONTRACT_STATUS_TO_VIEW, pick(payload, ['status'], 'DRAFT'), 'DRAFT'),
    owner: pick(payload, ['owner', 'ownerName', 'owner_name'], ''),
    paymentTerms: pick(payload, ['paymentTerms', 'payment_terms'], ''),
    startDate: pick(payload, ['startDate', 'start_date'], ''),
    endDate,
    signAt: pick(payload, ['signAt', 'sign_at', 'signedAt', 'signed_at'], ''),
    signedBy: pick(payload, ['signedBy', 'signed_by'], ''),
    clientSigner: pick(payload, ['clientSigner', 'client_signer'], ''),
    invoiceCount: num(pick(payload, ['invoiceCount', 'invoice_count'], 0)),
    invoicedAmount: num(pick(payload, ['invoicedAmount', 'invoiced_amount'], 0)),
    paidAmount: num(pick(payload, ['paidAmount', 'paid_amount'], 0)),
    daysToEnd: num(pick(payload, ['daysToEnd', 'days_to_end'], daysToEnd)),
    createdAt: pick(payload, ['createdAt', 'created_at'], ''),
    updatedAt: pick(payload, ['updatedAt', 'updated_at'], ''),
    remark: pick(payload, ['remark', 'note'], ''),
    terms: payload.terms || [],
    installments: payload.installments || [],
    invoices: (payload.invoices || []).map(item => ({
      id: String(pick(item, ['id'], '')),
      no: pick(item, ['no', 'invoiceNo', 'invoice_no'], ''),
      amount: num(pick(item, ['amount'], 0)),
      paidAmount: num(pick(item, ['paidAmount', 'paid_amount'], 0)),
      status: pick(item, ['status'], 'ISSUED'),
      issuedAt: pick(item, ['issuedAt', 'issued_at'], ''),
      dueAt: pick(item, ['dueAt', 'due_at'], '')
    })),
    account: payload.account ? toAccount(payload.account) : null,
    quote: payload.quote ? toQuote(payload.quote) : null
  }
}

export function toContractPage(payload = {}) {
  const items = asArray(pick(payload, ['items', 'records', 'list', 'content'], []))
  return {
    items: items.map(toContract),
    total: num(pick(payload, ['total', 'totalElements', 'total_elements'], items.length)),
    page: num(pick(payload, ['page', 'pageNo', 'number'], 1)) || 1,
    size: num(pick(payload, ['size', 'pageSize', 'page_size'], items.length)) || items.length,
    summary: payload.summary ? {
      total: num(payload.summary.total),
      pendingSign: num(pick(payload.summary, ['pendingSign', 'pending_sign'], 0)),
      active: num(payload.summary.active),
      totalAmount: num(pick(payload.summary, ['totalAmount', 'total_amount'], 0)),
      expiring: num(payload.summary.expiring)
    } : null
  }
}

/** 请求体：统一转契约 camelCase 字段（契约缺口字段在此裁剪） */
export function toAccountRequest(body = {}) {
  return {
    name: body.name,
    shortName: body.shortName,
    industry: body.industry,
    scale: body.scale,
    level: body.level ? mapEnum(ACCOUNT_LEVEL_TO_API, body.level) : undefined,
    status: body.status ? mapEnum(ACCOUNT_STATUS_TO_API, body.status) : undefined,
    ownerName: body.owner,
    region: body.region,
    website: body.website,
    phone: body.phone,
    address: body.address,
    taxNo: body.taxNo,
    source: body.source,
    tags: body.tags,
    remark: body.remark
  }
}

export function toActivityRequest(body = {}) {
  return {
    contactId: body.contactId,
    opportunityId: body.opportunityId,
    type: body.type,
    subject: body.title || body.subject,
    content: body.content,
    occurredAt: body.occurredAt
  }
}

export function toContactRequest(body = {}) {  return {
    name: body.name,
    title: body.title,
    department: body.department,
    phone: body.phone,
    mobile: body.mobile,
    email: body.email,
    wechat: body.wechat,
    primary: Boolean(body.primary),
    remark: body.remark
  }
}

export function toLeadRequest(body = {}) {
  return {
    name: body.name,
    contactName: body.contactName,
    contactPhone: body.phone,
    contactEmail: body.email,
    source: body.source ? mapEnum(LEAD_SOURCE_TO_API, body.source) : undefined,
    ownerName: body.owner,
    industry: body.industry,
    region: body.region,
    scale: body.scale,
    estimatedAmount: body.estimatedAmount,
    remark: body.remark
  }
}

export function toConvertRequest(body = {}) {
  return {
    accountId: body.accountId,
    accountName: body.name,
    opportunityName: body.opportunityName,
    amount: body.amount,
    ownerName: body.owner,
    remark: body.remark
  }
}

export function toOpportunityRequest(body = {}) {
  const probability = Number(body.probability)
  return {
    name: body.name,
    accountId: body.accountId,
    leadId: body.leadId,
    amount: body.amount,
    // 视图赢率为 0-1 小数，契约为 0-100 整数
    probability: Number.isFinite(probability)
      ? Math.round(probability <= 1 ? probability * 100 : probability) : undefined,
    expectedCloseDate: body.expectedCloseDate,
    ownerName: body.owner,
    competitor: body.competitor,
    remark: body.remark
  }
}

export function toQuoteRequest(body = {}) {
  const lines = body.lines || []
  const gross = lines.reduce((total, line) => total + num(line.quantity) * num(line.unitPrice), 0)
  const net = lines.reduce(
    (total, line) => total + num(line.quantity) * num(line.unitPrice) * (1 - num(line.discountRate)), 0)
  const discountRate = gross > 0 ? Math.round(((gross - net) / gross) * 10000) / 10000 : 0
  return {
    accountId: body.accountId,
    opportunityId: body.opportunityId,
    validUntil: body.validUntil,
    discountRate,
    ownerName: body.owner,
    remark: body.remark,
    lines: lines.map((line, index) => ({
      productCode: line.productCode || `SKU-${String(index + 1).padStart(3, '0')}`,
      productName: line.itemName || line.productName,
      spec: line.spec,
      unit: line.unit || '项',
      quantity: num(line.quantity),
      listPrice: num(line.unitPrice),
      unitPrice: num(line.unitPrice)
    }))
  }
}

export function toContractRequest(body = {}) {
  return {
    name: body.name,
    accountId: body.accountId,
    opportunityId: body.opportunityId,
    quoteId: body.quoteId,
    amount: body.amount,
    currency: body.currency,
    startDate: body.startDate,
    endDate: body.endDate,
    ownerName: body.owner,
    remark: body.remark,
    terms: body.terms,
    installments: body.installments
  }
}

// ---------------------------------------------------------------- 订单与履约
// 订单状态与 openapi/crm.yaml 完全一致：DRAFT → CONFIRMED → ALLOCATED → SHIPPED → RECEIVED → CLOSED
const ORDER_STATUS_TO_VIEW = {
  DRAFT: 'DRAFT',
  CONFIRMED: 'CONFIRMED',
  ALLOCATED: 'ALLOCATED',
  SHIPPED: 'SHIPPED',
  RECEIVED: 'RECEIVED',
  CLOSED: 'CLOSED',
  CANCELLED: 'CANCELLED'
}

const ORDER_STATUS_TO_API = {
  DRAFT: 'DRAFT',
  CONFIRMED: 'CONFIRMED',
  ALLOCATED: 'ALLOCATED',
  SHIPPED: 'SHIPPED',
  RECEIVED: 'RECEIVED',
  CLOSED: 'CLOSED',
  CANCELLED: 'CANCELLED'
}

export function toOrderQuery(params = {}) {
  return {
    ...params,
    status: params.status && params.status !== 'ALL'
      ? mapEnum(ORDER_STATUS_TO_API, params.status) : undefined,
    paymentStatus: params.paymentStatus && params.paymentStatus !== 'ALL'
      ? params.paymentStatus : undefined
  }
}

export function toInvoiceBrief(item = {}) {
  return {
    id: String(pick(item, ['id', 'invoiceId', 'invoice_id'], '')),
    no: pick(item, ['no', 'invoiceNo', 'invoice_no'], ''),
    contractId: String(pick(item, ['contractId', 'contract_id'], '')),
    accountId: String(pick(item, ['accountId', 'account_id'], '')),
    amount: num(pick(item, ['amount', 'totalAmount', 'total_amount'], 0)),
    paidAmount: num(pick(item, ['paidAmount', 'paid_amount'], 0)),
    status: pick(item, ['status'], 'ISSUED'),
    issuedAt: pick(item, ['issuedAt', 'issued_at', 'invoiceDate', 'invoice_date'], ''),
    dueAt: pick(item, ['dueAt', 'due_at', 'dueDate', 'due_date'], '')
  }
}

function toShipment(item = {}) {
  return {
    id: String(pick(item, ['id', 'shipmentId', 'shipment_id'], '')),
    no: pick(item, ['no', 'shipmentNo', 'shipment_no'], ''),
    carrier: pick(item, ['carrier', 'logisticsCompany', 'logistics_company'], ''),
    trackingNo: pick(item, ['trackingNo', 'tracking_no', 'waybillNo', 'waybill_no'], ''),
    quantity: num(pick(item, ['quantity'], 1)),
    receiver: pick(item, ['receiver', 'receiverName', 'receiver_name', 'consignee'], ''),
    shippedAt: pick(item, ['shippedAt', 'shipped_at'], ''),
    signedAt: pick(item, ['signedAt', 'receivedAt', 'received_at'], ''),
    // 契约发货单状态：SHIPPED（在途）/ RECEIVED（已签收）
    status: { SHIPPED: 'IN_TRANSIT', RECEIVED: 'SIGNED' }[pick(item, ['status'], 'SHIPPED')]
      || pick(item, ['status'], 'IN_TRANSIT'),
    note: pick(item, ['note', 'remark'], '')
  }
}

function toReturn(item = {}) {
  return {
    id: String(pick(item, ['id', 'returnId', 'return_id'], '')),
    no: pick(item, ['no', 'returnNo', 'return_no'], ''),
    reason: pick(item, ['reason', 'returnReason', 'return_reason'], ''),
    quantity: num(pick(item, ['quantity'], 1)),
    amount: num(pick(item, ['amount', 'refundAmount', 'refund_amount'], 0)),
    status: pick(item, ['status'], 'PENDING'),
    at: pick(item, ['at', 'createdAt', 'created_at', 'returnedAt', 'returned_at'], ''),
    note: pick(item, ['note', 'remark'], '')
  }
}

export function toOrder(payload = {}) {
  const lines = asArray(pick(payload, ['lines', 'items', 'orderLines', 'order_lines'], [])).map((item, index) => {
    const listPrice = num(pick(item, ['listPrice', 'list_price'], 0))
    const unitPrice = num(pick(item, ['unitPrice', 'unit_price', 'price'], 0))
    const discountRate = num(pick(item, ['discountRate', 'discount_rate', 'discount'], 0))
    return {
      id: String(pick(item, ['id', 'lineId', 'line_id'], `line_${index}`)),
      itemName: pick(item, ['itemName', 'item_name', 'productName', 'product_name', 'name'], ''),
      spec: pick(item, ['spec', 'specification'], ''),
      unit: pick(item, ['unit'], '项'),
      quantity: num(pick(item, ['quantity', 'qty'], 1)),
      unitPrice,
      // 契约以 listPrice 与 unitPrice 表达行折扣，视图沿用折扣率
      discountRate: discountRate || (listPrice > 0 ? Math.round((1 - unitPrice / listPrice) * 10000) / 10000 : 0),
      amount: num(pick(item, ['amount'], 0)),
      allocatedQuantity: num(pick(item, ['allocatedQuantity', 'allocated_quantity'], 0)),
      shippedQuantity: num(pick(item, ['shippedQuantity', 'shipped_quantity'], 0)),
      receivedQuantity: num(pick(item, ['receivedQuantity', 'received_quantity'], 0)),
      returnedQuantity: num(pick(item, ['returnedQuantity', 'returned_quantity'], 0)),
      warehouseId: pick(item, ['warehouseId', 'warehouse_id'], ''),
      remark: pick(item, ['remark', 'note'], '')
    }
  })
  const amountValue = num(pick(payload, ['amount', 'totalAmount', 'total_amount', 'orderAmount', 'order_amount'], 0))
  const paidAmount = num(pick(payload, ['paidAmount', 'paid_amount', 'receivedAmount', 'received_amount'], 0))
  const shipments = asArray(pick(payload, ['shipments', 'shippingRecords', 'shipping_records'], [])).map(toShipment)
  const returns = asArray(pick(payload, ['returns', 'returnRecords', 'return_records'], [])).map(toReturn)
  const invoices = asArray(pick(payload, ['invoices'], [])).map(toInvoiceBrief)
  const sortedShipments = [...shipments].sort((a, b) => String(b.shippedAt).localeCompare(String(a.shippedAt)))
  const sortedReturns = [...returns].sort((a, b) => String(b.at).localeCompare(String(a.at)))
  return {
    id: String(pick(payload, ['id', 'orderId', 'order_id'], '')),
    no: pick(payload, ['no', 'code', 'orderNo', 'order_no'], ''),
    name: pick(payload, ['name', 'title', 'orderName', 'order_name'], ''),
    accountId: String(pick(payload, ['accountId', 'account_id', 'customerId', 'customer_id'], '')),
    accountName: pick(payload, ['accountName', 'account_name', 'customerName', 'customer_name'], ''),
    source: pick(payload, ['source', 'sourceType', 'source_type', 'orderSource', 'order_source'], 'MANUAL'),
    sourceLabel: pick(payload, ['sourceLabel', 'source_label'], ''),
    quoteId: String(pick(payload, ['quoteId', 'quote_id'], '')),
    contractId: String(pick(payload, ['contractId', 'contract_id'], '')),
    status: mapEnum(ORDER_STATUS_TO_VIEW, pick(payload, ['status'], 'DRAFT'), 'DRAFT'),
    statusLabel: pick(payload, ['statusLabel', 'status_label'], ''),
    paymentStatus: pick(payload, ['paymentStatus', 'payment_status'], 'UNPAID'),
    paymentStatusLabel: pick(payload, ['paymentStatusLabel', 'payment_status_label'], ''),
    owner: pick(payload, ['owner', 'ownerName', 'owner_name'], ''),
    taxRate: num(pick(payload, ['taxRate', 'tax_rate'], 0)),
    amount: amountValue,
    paidAmount,
    invoicedAmount: num(pick(payload, ['invoicedAmount', 'invoiced_amount'],
      invoices.reduce((total, item) => total + item.amount, 0))),
    invoiceStatus: pick(payload, ['invoiceStatus', 'invoice_status'], ''),
    outstandingAmount: num(pick(payload, ['outstandingAmount', 'outstanding_amount'],
      Math.max(0, amountValue - paidAmount))),
    orderDate: pick(payload, ['orderDate', 'order_date'], ''),
    expectedDeliveryDate: pick(payload, ['expectedDeliveryDate', 'expected_delivery_date',
      'deliveryDate', 'delivery_date'], ''),
    contactName: pick(payload, ['contactName', 'contact_name', 'receiver', 'consignee'], ''),
    contactPhone: pick(payload, ['contactPhone', 'contact_phone', 'receiverPhone', 'receiver_phone'], ''),
    shippingAddress: pick(payload, ['shippingAddress', 'shipping_address', 'deliveryAddress',
      'delivery_address', 'address'], ''),
    confirmedAt: pick(payload, ['confirmedAt', 'confirmed_at'], ''),
    allocatedAt: pick(payload, ['allocatedAt', 'allocated_at'], ''),
    shippedAt: pick(payload, ['shippedAt', 'shipped_at'], ''),
    receivedAt: pick(payload, ['receivedAt', 'received_at'], ''),
    closedAt: pick(payload, ['closedAt', 'closed_at'], ''),
    lines,
    lineCount: lines.length,
    shipments: sortedShipments,
    shipmentCount: shipments.length,
    latestShipment: sortedShipments[0] || null,
    returns: sortedReturns,
    returnCount: returns.length,
    latestReturn: sortedReturns[0] || null,
    payments: asArray(pick(payload, ['payments'], [])).map(item => ({
      id: String(pick(item, ['id'], '')),
      no: pick(item, ['paymentNo', 'payment_no'], ''),
      amount: num(pick(item, ['amount'], 0)),
      paidAt: pick(item, ['paidAt', 'paid_at'], ''),
      method: pick(item, ['method'], ''),
      remark: pick(item, ['remark'], '')
    })),
    invoices,
    invoiceCount: num(pick(payload, ['invoiceCount', 'invoice_count'], invoices.length)),
    remark: pick(payload, ['remark', 'note'], ''),
    createdAt: pick(payload, ['createdAt', 'created_at'], ''),
    updatedAt: pick(payload, ['updatedAt', 'updated_at'], ''),
    account: payload.account ? toAccount(payload.account) : null,
    quote: payload.quote ? toQuote(payload.quote) : null,
    contract: payload.contract ? toContract(payload.contract) : null
  }
}

export function toOrderPage(payload = {}) {
  const items = asArray(pick(payload, ['items', 'records', 'list', 'content'], []))
  const rows = items.map(toOrder)
  const counts = pick(payload, ['statusCounts', 'status_counts'], {}) || {}
  const computed = {
    total: rows.length,
    draft: rows.filter(item => item.status === 'DRAFT').length,
    confirmed: rows.filter(item => item.status === 'CONFIRMED').length,
    allocated: rows.filter(item => item.status === 'ALLOCATED').length,
    shipping: rows.filter(item => item.status === 'SHIPPED').length,
    received: rows.filter(item => item.status === 'RECEIVED').length,
    closed: rows.filter(item => item.status === 'CLOSED').length,
    cancelled: rows.filter(item => item.status === 'CANCELLED').length,
    open: rows.filter(item => !['CLOSED', 'CANCELLED'].includes(item.status)).length,
    totalAmount: rows.reduce((total, item) => total + item.amount, 0),
    paidAmount: rows.reduce((total, item) => total + item.paidAmount, 0),
    invoicedAmount: rows.reduce((total, item) => total + item.invoicedAmount, 0),
    outstandingAmount: rows.reduce((total, item) => total + item.outstandingAmount, 0)
  }
  return {
    items: rows,
    total: num(pick(payload, ['total', 'totalElements', 'total_elements'], rows.length)),
    page: num(pick(payload, ['page', 'pageNo', 'number'], 1)) || 1,
    size: num(pick(payload, ['size', 'pageSize', 'page_size'], rows.length)) || rows.length,
    summary: {
      ...computed,
      // 待确认沿用「草稿」，完成沿用「已关闭」；退货按退货记录数统计，逾期口径依赖应收到期日（订单不落库）
      pendingConfirm: num(pick(counts, ['DRAFT'], computed.draft)),
      completed: computed.closed,
      returned: rows.filter(item => item.returnCount > 0).length,
      overdue: 0
    }
  }
}

export function toOrderRequest(body = {}) {
  const lines = asArray(body.lines).map((line, index) => {
    const unitPrice = num(line.unitPrice)
    const discountRate = num(line.discountRate)
    return {
      productCode: line.productCode || `SKU-${String(index + 1).padStart(3, '0')}`,
      productName: line.itemName || line.productName,
      spec: line.spec,
      unit: line.unit || '项',
      quantity: num(line.quantity),
      listPrice: discountRate > 0 ? Math.round(unitPrice / (1 - discountRate) * 100) / 100 : unitPrice,
      unitPrice,
      remark: line.remark
    }
  })
  return {
    name: body.name,
    accountId: body.accountId,
    quoteId: body.quoteId || undefined,
    contractId: body.contractId || undefined,
    orderDate: body.orderDate,
    discountAmount: body.discountAmount ? num(body.discountAmount) : undefined,
    ownerName: body.owner || body.ownerName,
    remark: body.remark,
    lines
  }
}

// 报价/合同转入复用 POST /orders：契约以 quoteId / contractId 区分来源，行项目由后端按来源单据带出
export function toOrderFromQuoteRequest(body = {}) {
  return {
    quoteId: body.quoteId,
    name: body.name || undefined,
    ownerName: body.owner || undefined,
    remark: body.remark
  }
}

export function toOrderFromContractRequest(body = {}) {
  return {
    contractId: body.contractId,
    name: body.name || undefined,
    ownerName: body.owner || undefined,
    remark: body.remark
  }
}

export function toAllocationRequest(body = {}) {
  return {
    warehouseId: body.warehouseId,
    warehouseName: body.warehouseName || body.warehouseId,
    lines: asArray(body.lines).map(line => ({
      orderLineId: line.orderLineId || line.id,
      quantity: num(line.quantity)
    }))
  }
}

export function toShipmentRequest(body = {}) {
  return {
    warehouseId: body.warehouseId || undefined,
    warehouseName: body.warehouseName || undefined,
    carrier: body.carrier,
    trackingNo: body.trackingNo,
    remark: body.note || body.remark,
    lines: asArray(body.lines).map(line => ({
      orderLineId: line.orderLineId || line.id,
      quantity: num(line.quantity)
    }))
  }
}

export function toReceiveRequest(body = {}) {
  return {
    receiverName: body.receiverName || body.receiver || undefined,
    remark: body.remark
  }
}

// 契约退货以「发货单 + 行明细」表达；视图只采集总数量，按已签收未退数量顺序摊到行
export function toReturnRequest(body = {}) {
  const order = body.order || {}
  let remaining = num(body.quantity)
  const lines = []
  asArray(order.lines).forEach(line => {
    const available = num(line.receivedQuantity) - num(line.returnedQuantity)
    if (available <= 0 || remaining <= 0) {
      return
    }
    const quantity = Math.min(available, remaining)
    remaining -= quantity
    lines.push({ orderLineId: line.id, quantity })
  })
  return {
    shipmentId: body.shipmentId || order.latestShipment?.id || undefined,
    reason: body.reason,
    lines
  }
}

export function toPaymentRequest(body = {}) {
  const paidAt = body.paidAt ? String(body.paidAt) : ''
  return {
    paymentNo: body.paymentNo || body.no || undefined,
    amount: num(body.amount),
    // 契约 paidAt 为 date-time，后端按 ISO-8601 Instant 解析：日期补零时点
    paidAt: /^\d{4}-\d{2}-\d{2}$/.test(paidAt) ? `${paidAt}T00:00:00Z` : (paidAt || undefined),
    method: body.method || undefined,
    remark: body.remark || undefined
  }
}

export function toInvoiceRequest(body = {}) {
  return {
    invoiceNo: body.invoiceNo || body.no,
    invoiceDate: body.invoiceDate || undefined,
    amount: num(body.amount),
    status: body.status || 'ISSUED',
    remark: body.remark || undefined
  }
}

// ---------------------------------------------------------------- 会员与营销
// 等级编码来自租户等级配置（BRONZE/SILVER/GOLD/PLATINUM），与契约 Member.levelCode 一致
const MEMBER_LEVEL_TO_VIEW = { BRONZE: 'BRONZE', SILVER: 'SILVER', GOLD: 'GOLD', PLATINUM: 'PLATINUM' }
const MEMBER_LEVEL_TO_API = { BRONZE: 'BRONZE', SILVER: 'SILVER', GOLD: 'GOLD', PLATINUM: 'PLATINUM' }
const MEMBER_STATUS_TO_VIEW = { ACTIVE: 'ACTIVE', INACTIVE: 'INACTIVE' }

export function toMember(payload = {}) {
  const points = num(pick(payload, ['points', 'pointsBalance', 'points_balance'], 0))
  const ledger = Array.isArray(payload.points) ? payload.points : asArray(payload.pointsLedger)
  return {
    id: String(pick(payload, ['id', 'memberId', 'member_id'], '')),
    no: pick(payload, ['no', 'code', 'memberNo', 'member_no'], ''),
    name: pick(payload, ['name', 'memberName', 'member_name'], ''),
    phone: pick(payload, ['phone', 'mobile'], ''),
    email: pick(payload, ['email'], ''),
    gender: pick(payload, ['gender'], ''),
    level: mapEnum(MEMBER_LEVEL_TO_VIEW, pick(payload, ['level', 'levelCode', 'level_code'], 'BRONZE'), 'BRONZE'),
    levelName: pick(payload, ['levelName', 'level_name'], ''),
    discountRate: num(pick(payload, ['discountRate', 'discount_rate'], 1)),
    status: mapEnum(MEMBER_STATUS_TO_VIEW, pick(payload, ['status'], 'ACTIVE'), 'ACTIVE'),
    points,
    pointsBalance: points,
    totalPoints: num(pick(payload, ['totalPoints', 'total_points'], points)),
    totalSpend: num(pick(payload, ['totalSpend', 'total_spend', 'consumptionAmount', 'consumption_amount'], 0)),
    orderCount: num(pick(payload, ['orderCount', 'order_count'], 0)),
    joinDate: pick(payload, ['joinDate', 'join_date', 'createdAt', 'created_at'], ''),
    birthday: pick(payload, ['birthday'], ''),
    region: pick(payload, ['region'], ''),
    owner: pick(payload, ['owner', 'ownerName', 'owner_name'], ''),
    accountId: String(pick(payload, ['accountId', 'account_id'], '')),
    accountName: pick(payload, ['accountName', 'account_name'], ''),
    tags: Array.isArray(payload.tags)
      ? payload.tags.map(item => (typeof item === 'string' ? item : item?.name)).filter(Boolean)
      : [],
    preferredChannel: pick(payload, ['preferredChannel', 'preferred_channel'], 'WECHAT'),
    lastActiveAt: pick(payload, ['lastActiveAt', 'last_active_at', 'lastActiveTime', 'last_active_time'], ''),
    campaignCount: num(pick(payload, ['campaignCount', 'campaign_count'], 0)),
    convertedCampaignCount: num(pick(payload, ['convertedCampaignCount', 'converted_campaign_count'], 0)),
    remark: pick(payload, ['remark', 'note'], ''),
    createdAt: pick(payload, ['createdAt', 'created_at'], ''),
    updatedAt: pick(payload, ['updatedAt', 'updated_at'], ''),
    pointsLedger: ledger.map(toPointsEntry),
    campaigns: asArray(payload.campaigns).map(toCampaignMember),
    coupons: asArray(payload.coupons).map(toCoupon),
    account: payload.account ? toAccount(payload.account) : null
  }
}

export function toPointsEntry(payload = {}) {
  return {
    id: String(pick(payload, ['id', 'ledgerId', 'ledger_id'], '')),
    memberId: String(pick(payload, ['memberId', 'member_id'], '')),
    memberName: pick(payload, ['memberName', 'member_name'], ''),
    type: pick(payload, ['type', 'changeType', 'change_type'], 'EARN'),
    points: num(pick(payload, ['points', 'changePoints', 'change_points', 'amount'], 0)),
    balance: num(pick(payload, ['balance', 'balanceAfter', 'balance_after', 'pointsBalance', 'points_balance'], 0)),
    source: pick(payload, ['source', 'reason'], ''),
    refNo: pick(payload, ['refNo', 'ref_no', 'businessNo', 'business_no', 'referenceNo', 'reference_no'], ''),
    operator: pick(payload, ['operator'], ''),
    at: pick(payload, ['at', 'occurredAt', 'occurred_at', 'createdAt', 'created_at'], ''),
    note: pick(payload, ['note', 'remark'], '')
  }
}

export function toMemberPage(payload = {}) {
  const items = asArray(pick(payload, ['items', 'records', 'list', 'content'], []))
  const rows = items.map(toMember)
  const computed = {
    total: rows.length,
    active: rows.filter(item => item.status === 'ACTIVE').length,
    inactive: rows.filter(item => item.status === 'INACTIVE').length,
    highLevel: rows.filter(item => ['GOLD', 'PLATINUM'].includes(item.level)).length,
    points: rows.reduce((total, item) => total + item.points, 0),
    totalSpend: rows.reduce((total, item) => total + item.totalSpend, 0),
    avgSpend: rows.length ? rows.reduce((total, item) => total + item.totalSpend, 0) / rows.length : 0
  }
  return {
    items: rows,
    total: num(pick(payload, ['total', 'totalElements', 'total_elements'], rows.length)),
    page: num(pick(payload, ['page', 'pageNo', 'number'], 1)) || 1,
    size: num(pick(payload, ['size', 'pageSize', 'page_size'], rows.length)) || rows.length,
    summary: payload.summary ? { ...computed, ...payload.summary } : computed
  }
}

export function toPointsPage(payload = {}) {
  const items = asArray(pick(payload, ['items', 'records', 'list', 'content'], []))
  const rows = items.map(toPointsEntry)
  const computed = {
    total: rows.length,
    earn: rows.filter(item => item.type === 'EARN').reduce((total, item) => total + Math.abs(item.points), 0),
    redeem: rows.filter(item => item.type === 'REDEEM').reduce((total, item) => total + Math.abs(item.points), 0),
    adjust: rows.filter(item => item.type === 'ADJUST').reduce((total, item) => total + item.points, 0),
    expire: rows.filter(item => item.type === 'EXPIRE').reduce((total, item) => total + Math.abs(item.points), 0),
    net: rows.reduce((total, item) => total + item.points, 0)
  }
  return {
    items: rows,
    total: num(pick(payload, ['total', 'totalElements', 'total_elements'], rows.length)),
    page: num(pick(payload, ['page', 'pageNo', 'number'], 1)) || 1,
    size: num(pick(payload, ['size', 'pageSize', 'page_size'], rows.length)) || rows.length,
    summary: payload.summary ? { ...computed, ...payload.summary } : computed
  }
}

export function toMemberRequest(body = {}) {
  return {
    name: body.name,
    mobile: body.phone || body.mobile,
    email: body.email || undefined,
    gender: body.gender || undefined,
    status: body.status,
    birthday: body.birthday || undefined,
    accountId: body.accountId || undefined,
    tags: asArray(body.tags),
    remark: body.remark
  }
}

// 等级调整走独立接口 POST /members/{id}/level
export function toLevelRequest(body = {}) {
  return {
    levelCode: body.levelCode || body.level,
    reason: body.reason
  }
}

export function toPointsRequest(body = {}) {
  return {
    changeType: body.type || body.changeType || 'ADJUST',
    points: num(body.points),
    source: body.source,
    businessNo: body.refNo || body.businessNo || undefined,
    remark: body.note || body.remark || undefined
  }
}

export function toCoupon(payload = {}) {
  const type = pick(payload, ['type', 'couponType', 'coupon_type'], 'AMOUNT')
  const status = pick(payload, ['status'], 'UNUSED')
  const issued = num(pick(payload, ['issued', 'issuedCount', 'issued_count'], 1))
  const used = num(pick(payload, ['used', 'usedCount', 'used_count'], status === 'USED' ? 1 : 0))
  return {
    id: String(pick(payload, ['id', 'couponId', 'coupon_id'], '')),
    code: pick(payload, ['code', 'couponCode', 'coupon_code'], ''),
    name: pick(payload, ['name', 'couponName', 'coupon_name'], ''),
    type,
    // 折扣券取 discountRate，满减券取 faceValue，视图统一为「面值 / 折扣」
    value: num(pick(payload, ['value', 'discountValue', 'discount_value'],
      type === 'DISCOUNT'
        ? pick(payload, ['discountRate', 'discount_rate'], 0)
        : pick(payload, ['faceValue', 'face_value'], 0))),
    threshold: num(pick(payload, ['threshold', 'minAmount', 'min_amount'], 0)),
    status,
    statusLabel: pick(payload, ['statusLabel', 'status_label'], ''),
    issued,
    used,
    remaining: Math.max(0, issued - used),
    usedRate: issued > 0 ? used / issued : 0,
    memberId: String(pick(payload, ['memberId', 'member_id'], '')),
    validFrom: pick(payload, ['validFrom', 'valid_from', 'startDate', 'start_date'], ''),
    validTo: pick(payload, ['validTo', 'valid_to', 'endDate', 'end_date'], ''),
    memberLevel: mapEnum(MEMBER_LEVEL_TO_VIEW, pick(payload, ['memberLevel', 'member_level'], ''), ''),
    campaignId: String(pick(payload, ['campaignId', 'campaign_id'], '')),
    issuedAt: pick(payload, ['issuedAt', 'issued_at'], ''),
    usedAt: pick(payload, ['usedAt', 'used_at'], ''),
    createdAt: pick(payload, ['createdAt', 'created_at'], '')
  }
}

export function toCouponPage(payload = {}) {
  const items = asArray(pick(payload, ['items', 'records', 'list', 'content'], []))
  const rows = items.map(toCoupon)
  const computed = {
    total: rows.length,
    unused: rows.filter(item => item.status === 'UNUSED').length,
    used: rows.reduce((total, item) => total + item.used, 0),
    issued: rows.reduce((total, item) => total + item.issued, 0),
    expiring: rows.filter(item => item.status === 'EXPIRED').length
  }
  return {
    items: rows,
    total: num(pick(payload, ['total', 'totalElements', 'total_elements'], rows.length)),
    page: num(pick(payload, ['page', 'pageNo', 'number'], 1)) || 1,
    size: num(pick(payload, ['size', 'pageSize', 'page_size'], rows.length)) || rows.length,
    summary: { ...computed, active: computed.unused, scheduled: 0 }
  }
}

export function toCouponRequest(body = {}) {
  const type = body.type || 'AMOUNT'
  return {
    couponCode: body.code || body.couponCode,
    name: body.name,
    type,
    faceValue: type === 'AMOUNT' ? num(body.value) : undefined,
    discountRate: type === 'DISCOUNT' ? num(body.value) : undefined,
    minAmount: num(body.threshold),
    memberId: body.memberId || undefined,
    campaignId: body.campaignId || undefined,
    validFrom: body.validFrom || undefined,
    validTo: body.validTo || undefined,
    remark: body.remark
  }
}

const CAMPAIGN_STATUS_TO_VIEW = {
  DRAFT: 'DRAFT',
  LAUNCHED: 'LAUNCHED',
  COMPLETED: 'COMPLETED',
  CANCELLED: 'CANCELLED'
}

export function toCampaignMember(payload = {}) {
  return {
    id: String(pick(payload, ['id', 'campaignMemberId', 'campaign_member_id'], '')),
    campaignId: String(pick(payload, ['campaignId', 'campaign_id'], '')),
    memberId: String(pick(payload, ['memberId', 'member_id'], '')),
    memberName: pick(payload, ['memberName', 'member_name', 'name'], ''),
    memberNo: pick(payload, ['memberNo', 'member_no'], ''),
    // 契约 CampaignMember 不含会员等级，缺省留空避免误显示
    level: mapEnum(MEMBER_LEVEL_TO_VIEW, pick(payload, ['level', 'levelCode', 'level_code'], ''), ''),
    status: pick(payload, ['status'], 'JOINED'),
    channel: pick(payload, ['channel'], 'WECHAT'),
    joinedAt: pick(payload, ['joinedAt', 'joined_at'], ''),
    convertedAt: pick(payload, ['convertedAt', 'converted_at'], ''),
    revenue: num(pick(payload, ['revenue', 'convertedAmount', 'converted_amount'], 0)),
    member: payload.member ? toMember(payload.member) : null
  }
}

export function toCampaign(payload = {}) {
  const budget = num(pick(payload, ['budget', 'budgetAmount', 'budget_amount'], 0))
  const cost = num(pick(payload, ['cost', 'actualCost', 'actual_cost'], 0))
  const revenue = num(pick(payload, ['revenue', 'convertedRevenue', 'converted_revenue'], 0))
  const memberCount = num(pick(payload, ['memberCount', 'member_count'], 0))
  const orderCount = num(pick(payload, ['orderCount', 'order_count'], 0))
  const goal = pick(payload, ['goal', 'objective'], '')
  return {
    id: String(pick(payload, ['id', 'campaignId', 'campaign_id'], '')),
    no: pick(payload, ['no', 'code', 'campaignNo', 'campaign_no'], ''),
    name: pick(payload, ['name', 'campaignName', 'campaign_name'], ''),
    type: pick(payload, ['type', 'campaignType', 'campaign_type'], 'PROMOTION'),
    status: mapEnum(CAMPAIGN_STATUS_TO_VIEW, pick(payload, ['status'], 'DRAFT'), 'DRAFT'),
    statusLabel: pick(payload, ['statusLabel', 'status_label'], ''),
    channel: pick(payload, ['channel'], 'WECHAT'),
    segmentId: String(pick(payload, ['segmentId', 'segment_id'], '')),
    segmentName: pick(payload, ['segmentName', 'segment_name'], ''),
    segmentNo: pick(payload, ['segmentNo', 'segment_no'], ''),
    budget,
    cost,
    revenue,
    orderCount,
    leadCount: num(pick(payload, ['leadCount', 'lead_count'], 0)),
    memberCount,
    convertedCount: num(pick(payload, ['convertedCount', 'converted_count'], 0)),
    roi: num(pick(payload, ['roi'], cost > 0 ? (revenue - cost) / cost : 0)),
    conversionRate: num(pick(payload, ['conversionRate', 'conversion_rate'],
      memberCount > 0 ? num(pick(payload, ['convertedCount', 'converted_count'], 0)) / memberCount : 0)),
    remainingBudget: num(pick(payload, ['remainingBudget', 'remaining_budget'], Math.max(0, budget - cost))),
    budgetUsedRate: num(pick(payload, ['budgetUsedRate', 'budget_used_rate'],
      budget > 0 ? cost / budget : 0)),
    startDate: pick(payload, ['startDate', 'start_date'], ''),
    endDate: pick(payload, ['endDate', 'end_date'], ''),
    owner: pick(payload, ['owner', 'launchedBy', 'launched_by', 'ownerName', 'owner_name'], ''),
    // 契约 goal 为整数目标值，未填写（null/0）时回退描述文本，避免显示 0
    goal: goal === '' || Number(goal) === 0 ? pick(payload, ['description'], '') : String(goal),
    description: pick(payload, ['description'], ''),
    launchedAt: pick(payload, ['launchedAt', 'launched_at'], ''),
    createdAt: pick(payload, ['createdAt', 'created_at'], ''),
    updatedAt: pick(payload, ['updatedAt', 'updated_at'], ''),
    members: asArray(payload.members).map(toCampaignMember),
    segment: payload.segment ? toSegment(payload.segment) : null,
    metrics: payload.metrics ? toCampaignRoi(payload.metrics) : null
  }
}

export function toCampaignPage(payload = {}) {
  const items = asArray(pick(payload, ['items', 'records', 'list', 'content'], []))
  const rows = items.map(toCampaign)
  const cost = rows.reduce((total, item) => total + item.cost, 0)
  const revenue = rows.reduce((total, item) => total + item.revenue, 0)
  const computed = {
    total: rows.length,
    running: rows.filter(item => item.status === 'LAUNCHED').length,
    draft: rows.filter(item => item.status === 'DRAFT').length,
    finished: rows.filter(item => item.status === 'COMPLETED').length,
    budget: rows.reduce((total, item) => total + item.budget, 0),
    cost,
    revenue,
    roi: cost > 0 ? (revenue - cost) / cost : 0,
    orderCount: rows.reduce((total, item) => total + item.orderCount, 0),
    memberCount: rows.reduce((total, item) => total + item.memberCount, 0)
  }
  return {
    items: rows,
    total: num(pick(payload, ['total', 'totalElements', 'total_elements'], rows.length)),
    page: num(pick(payload, ['page', 'pageNo', 'number'], 1)) || 1,
    size: num(pick(payload, ['size', 'pageSize', 'page_size'], rows.length)) || rows.length,
    summary: { ...computed, scheduled: computed.draft }
  }
}

// 活动 ROI：GET /campaigns/{id}/roi 直接给出成本、收入、ROI 与转化漏斗
export function toCampaignRoi(payload = {}) {
  const budget = num(pick(payload, ['budget'], 0))
  const cost = num(pick(payload, ['cost'], 0))
  const revenue = num(pick(payload, ['revenue'], 0))
  const memberCount = num(pick(payload, ['memberCount', 'member_count'], 0))
  const conversions = num(pick(payload, ['conversions'], 0))
  return {
    budget,
    cost,
    revenue,
    roi: num(pick(payload, ['roi'], cost > 0 ? (revenue - cost) / cost : 0)),
    orderCount: num(pick(payload, ['orderCount', 'order_count'], conversions)),
    leadCount: num(pick(payload, ['leads'], 0)),
    memberCount,
    convertedCount: conversions,
    impressions: num(pick(payload, ['impressions'], 0)),
    clicks: num(pick(payload, ['clicks'], 0)),
    leads: num(pick(payload, ['leads'], 0)),
    conversions,
    conversionRate: num(pick(payload, ['conversionRate', 'conversion_rate'],
      memberCount > 0 ? conversions / memberCount : 0)),
    remainingBudget: Math.max(0, budget - cost),
    metrics: asArray(payload.metrics).map(item => ({
      id: String(pick(item, ['id'], '')),
      metricDate: pick(item, ['metricDate', 'metric_date'], ''),
      impressions: num(pick(item, ['impressions'], 0)),
      clicks: num(pick(item, ['clicks'], 0)),
      leads: num(pick(item, ['leads'], 0)),
      conversions: num(pick(item, ['conversions'], 0)),
      cost: num(pick(item, ['cost'], 0)),
      revenue: num(pick(item, ['revenue'], 0))
    }))
  }
}

export function toCampaignRequest(body = {}) {
  return {
    name: body.name,
    type: body.type,
    channel: body.channel,
    segmentId: body.segmentId || undefined,
    budget: num(body.budget),
    startDate: body.startDate || undefined,
    endDate: body.endDate || undefined,
    goal: body.goal === '' || body.goal === undefined ? undefined : num(body.goal),
    description: body.description || undefined
  }
}

export function toCampaignMemberRequest(body = {}) {
  return {
    memberId: body.memberId,
    remark: body.remark || undefined
  }
}

export function toMetricRequest(body = {}) {
  return {
    metricDate: body.metricDate || undefined,
    impressions: num(body.impressions),
    clicks: num(body.clicks),
    leads: num(body.leads),
    conversions: num(body.conversions),
    cost: num(body.cost),
    revenue: num(body.revenue)
  }
}

export function toSegment(payload = {}) {
  const raw = payload.criteria ?? payload.rule
  const criteria = raw && typeof raw === 'object' ? raw : { text: raw || '' }
  return {
    id: String(pick(payload, ['id', 'segmentId', 'segment_id'], '')),
    no: pick(payload, ['no', 'code', 'segmentNo', 'segment_no'], ''),
    name: pick(payload, ['name', 'segmentName', 'segment_name'], ''),
    description: pick(payload, ['description', 'desc'], ''),
    owner: pick(payload, ['owner', 'ownerName', 'owner_name'], ''),
    status: pick(payload, ['status'], 'ACTIVE'),
    memberCount: num(pick(payload, ['memberCount', 'member_count'], 0)),
    criteria: {
      text: criteria.text || '',
      levels: asArray(pick(criteria, ['levels', 'memberLevels', 'member_levels'], []))
        .map(item => mapEnum(MEMBER_LEVEL_TO_VIEW, item, item)),
      tags: asArray(pick(criteria, ['tags'], [])),
      regions: asArray(pick(criteria, ['regions', 'region'], [])),
      minSpend: num(pick(criteria, ['minSpend', 'min_spend'], 0)),
      lastActiveDays: num(pick(criteria, ['lastActiveDays', 'last_active_days'], 0))
    },
    createdAt: pick(payload, ['createdAt', 'created_at'], ''),
    updatedAt: pick(payload, ['updatedAt', 'updated_at'], '')
  }
}

export function toSegmentPage(payload = {}) {
  const items = Array.isArray(payload)
    ? payload
    : asArray(pick(payload, ['items', 'records', 'list', 'content'], []))
  const rows = items.map(toSegment)
  const summarySource = Array.isArray(payload) ? null : payload.summary
  return {
    items: rows,
    total: num(pick(payload, ['total', 'totalElements', 'total_elements'], rows.length)),
    summary: summarySource ? {
      total: num(summarySource.total),
      active: num(summarySource.active),
      memberCount: num(pick(summarySource, ['memberCount', 'member_count'], 0)),
      avgSize: num(pick(summarySource, ['avgSize', 'avg_size'], 0))
    } : {
      total: rows.length,
      active: rows.filter(item => item.status === 'ACTIVE').length,
      memberCount: rows.reduce((total, item) => total + item.memberCount, 0),
      avgSize: rows.length
        ? Math.round(rows.reduce((total, item) => total + item.memberCount, 0) / rows.length)
        : 0
    }
  }
}

// 契约 Segment.criteria 为文本；表单结构化条件序列化为可读规则串
export function toSegmentRequest(body = {}) {
  const criteria = body.criteria || {}
  const parts = []
  if (asArray(criteria.levels).length) {
    parts.push(`等级:${asArray(criteria.levels).join('|')}`)
  }
  if (asArray(criteria.tags).length) {
    parts.push(`标签:${asArray(criteria.tags).join('|')}`)
  }
  if (asArray(criteria.regions).length) {
    parts.push(`区域:${asArray(criteria.regions).join('|')}`)
  }
  if (num(criteria.minSpend) > 0) {
    parts.push(`累计消费≥${num(criteria.minSpend)}`)
  }
  if (num(criteria.lastActiveDays) > 0) {
    parts.push(`近${num(criteria.lastActiveDays)}天活跃`)
  }
  return {
    name: body.name,
    criteria: parts.join('；') || criteria.text || undefined,
    memberCount: num(body.memberCount),
    status: body.status || 'ACTIVE'
  }
}

// ---------------------------------------------------------------- 售后服务与工单
// 契约（crm.yaml）尚未包含 service 域，以下端点按 REST 约定实现：
// GET/POST /api/crm/service/requests、/{id}/dispatch|start|resolve|close|escalate|parts|follow-ups
// GET /api/crm/service/{engineers,parts,part-usages,records,contracts,plans}
const SERVICE_PRIORITY_MINUTES = {
  P1: { response: 30, resolve: 240 },
  P2: { response: 120, resolve: 480 },
  P3: { response: 240, resolve: 1440 },
  P4: { response: 480, resolve: 2880 }
}

export function toServiceQuery(params = {}) {
  return {
    keyword: params.keyword || undefined,
    status: params.status && params.status !== 'ALL'
      ? mapEnum(SERVICE_STATUS_TO_API, params.status) : undefined,
    priority: params.priority && params.priority !== 'ALL'
      ? mapEnum(SERVICE_PRIORITY_TO_API, params.priority) : undefined,
    accountId: params.accountId || undefined,
    engineerId: params.engineerId || undefined,
    page: params.page,
    size: params.size
  }
}

export function toServicePartUsage(item = {}) {
  return {
    id: String(pick(item, ['id', 'usageId', 'usage_id'], '')),
    partId: String(pick(item, ['partId', 'part_id'], '')),
    partNo: pick(item, ['partNo', 'part_no', 'no'], ''),
    name: pick(item, ['name', 'partName', 'part_name'], ''),
    quantity: num(pick(item, ['quantity', 'qty'], 1)),
    unit: pick(item, ['unit'], '件'),
    warehouse: pick(item, ['warehouse', 'warehouseName', 'warehouse_name'], ''),
    unitPrice: num(pick(item, ['unitPrice', 'unit_price'], 0)),
    amount: num(pick(item, ['amount'], 0)),
    operator: pick(item, ['operator', 'actor'], ''),
    at: pick(item, ['at', 'createdAt', 'created_at'], '')
  }
}

export function toServiceRecord(item = {}) {
  return {
    id: String(pick(item, ['id', 'recordId', 'record_id', 'requestId', 'request_id'], '')),
    requestId: String(pick(item, ['requestId', 'request_id', 'id'], '')),
    requestNo: pick(item, ['requestNo', 'request_no', 'no'], ''),
    accountName: pick(item, ['accountName', 'account_name', 'customerName', 'customer_name'], ''),
    product: pick(item, ['product', 'productName', 'product_name'], ''),
    issueType: pick(item, ['issueType', 'issue_type'], 'INCIDENT'),
    engineerName: pick(item, ['engineerName', 'engineer_name'], ''),
    status: pick(item, ['status'], 'RESOLVED'),
    resolutionType: pick(item, ['resolutionType', 'resolution_type'], ''),
    solution: pick(item, ['solution', 'resolution', 'content'], ''),
    reportedAt: pick(item, ['reportedAt', 'reported_at', 'createdAt', 'created_at'], ''),
    resolvedAt: pick(item, ['resolvedAt', 'resolved_at'], ''),
    closedAt: pick(item, ['closedAt', 'closed_at'], ''),
    durationMinutes: num(pick(item, ['durationMinutes', 'duration_minutes'], 0)),
    followUpAt: pick(item, ['followUpAt', 'follow_up_at'], ''),
    followUpResult: pick(item, ['followUpResult', 'follow_up_result'], ''),
    satisfaction: num(pick(item, ['satisfaction', 'score'], 0)),
    comment: pick(item, ['comment', 'followUpComment', 'follow_up_comment'], ''),
    slaState: pick(item, ['slaState', 'sla_state'], '')
  }
}

export function toServiceRequest(payload = {}) {
  const priority = mapEnum(SERVICE_PRIORITY_TO_VIEW,
    pick(payload, ['priority', 'urgency'], 'NORMAL'), 'P3')
  const minutes = SERVICE_PRIORITY_MINUTES[priority] || SERVICE_PRIORITY_MINUTES.P2
  const engineer = payload.engineer || {}
  const followUpList = asArray(pick(payload, ['followUps', 'follow_ups'], []))
  const followUpSource = payload.followUp || payload.follow_up
    || followUpList[followUpList.length - 1] || null
  const resolution = payload.resolution || {}
  const parts = asArray(pick(payload, ['parts', 'partUsages', 'part_usages'], []))
  const logs = asArray(pick(payload, ['logs', 'records'], []))
  const partAmount = parts.reduce((total, part) => total + num(pick(part, ['amount'], 0)), 0)
  return {
    id: String(pick(payload, ['id', 'requestId', 'request_id'], '')),
    no: pick(payload, ['no', 'requestNo', 'request_no', 'code'], ''),
    accountId: String(pick(payload, ['accountId', 'account_id', 'customerId', 'customer_id'], '')),
    accountName: pick(payload, ['accountName', 'account_name', 'customerName', 'customer_name'], ''),
    contactName: pick(payload, ['contactName', 'contact_name'], ''),
    contactPhone: pick(payload, ['contactPhone', 'contact_phone'], ''),
    product: pick(payload, ['product', 'productName', 'product_name', 'title'], ''),
    serialNo: pick(payload, ['serialNo', 'serial_no', 'sn'], ''),
    contractId: String(pick(payload, ['contractId', 'contract_id', 'serviceContractId'], '')),
    contractNo: pick(payload, ['contractNo', 'contract_no'], ''),
    issueType: mapEnum(SERVICE_TYPE_TO_VIEW,
      pick(payload, ['issueType', 'issue_type', 'serviceType']), 'INCIDENT'),
    priority,
    description: pick(payload, ['description', 'content', 'issue'], ''),
    source: pick(payload, ['source', 'channel'], 'PHONE'),
    status: mapEnum(SERVICE_STATUS_TO_VIEW, pick(payload, ['status'], 'NEW'), 'PENDING'),
    owner: pick(payload, ['owner', 'ownerName', 'owner_name'], ''),
    engineerId: String(pick(payload, ['engineerId', 'engineer_id'], engineer.id || '')),
    engineerName: pick(payload, ['engineerName', 'engineer_name'], engineer.name || ''),
    engineerLevel: pick(payload, ['engineerLevel', 'engineer_level'], engineer.level || ''),
    engineerPhone: pick(payload, ['engineerPhone', 'engineer_phone'], engineer.phone || ''),
    responseMinutes: num(pick(payload, ['responseMinutes', 'response_minutes'], minutes.response)),
    resolveMinutes: num(pick(payload, ['resolveMinutes', 'resolve_minutes'], minutes.resolve)),
    reportedAt: pick(payload, ['reportedAt', 'reported_at', 'createdAt', 'created_at'], ''),
    responseDueAt: pick(payload, ['responseDueAt', 'response_due_at'], ''),
    resolveDueAt: pick(payload, ['resolveDueAt', 'resolve_due_at', 'dueAt', 'due_at'], ''),
    respondedAt: pick(payload, ['respondedAt', 'responded_at', 'assignedAt', 'assigned_at'], ''),
    resolvedAt: pick(payload, ['resolvedAt', 'resolved_at', 'completedAt', 'completed_at'], ''),
    closedAt: pick(payload, ['closedAt', 'closed_at'], ''),
    escalated: Boolean(pick(payload, ['escalated'], false))
      || num(pick(payload, ['escalationLevel', 'escalation_level'], 0)) > 0,
    escalatedAt: pick(payload, ['escalatedAt', 'escalated_at'], ''),
    escalationReason: pick(payload, ['escalationReason', 'escalation_reason'], ''),
    recordCount: num(pick(payload, ['recordCount', 'record_count'], logs.length)),
    partCount: num(pick(payload, ['partCount', 'part_count'], parts.length)),
    partAmount: num(pick(payload, ['partAmount', 'part_amount'], partAmount)),
    slaStatus: pick(payload, ['slaStatus', 'sla_status'], ''),
    satisfaction: num(pick(payload, ['satisfaction', 'satisfactionScore', 'satisfaction_score'], 0)),
    resolution: {
      type: pick(resolution, ['type', 'resolutionType', 'resolution_type'],
        pick(payload, ['resolutionType', 'resolution_type'], '')),
      solution: pick(resolution, ['solution', 'content'],
        pick(payload, ['solution', 'completionSummary', 'completion_summary'], '')),
      at: pick(resolution, ['at', 'resolvedAt', 'resolved_at'],
        pick(payload, ['resolvedAt', 'resolved_at', 'completedAt', 'completed_at'], ''))
    },
    followUp: followUpSource ? {
      at: pick(followUpSource, ['at', 'followUpAt', 'follow_up_at', 'followedAt', 'followed_at'], ''),
      result: pick(followUpSource, ['result', 'followUpResult', 'follow_up_result'], ''),
      satisfaction: num(pick(followUpSource, ['satisfaction', 'score', 'satisfactionScore'],
        num(pick(followUpSource, ['satisfactionScore'], 0)))),
      comment: pick(followUpSource, ['comment', 'content'], ''),
      actor: pick(followUpSource, ['actor', 'operator', 'contactedName'], '')
    } : null
  }
}

export function toServiceRequestPage(payload = {}) {
  const source = Array.isArray(payload) ? { items: payload } : (payload || {})
  const rows = asArray(pick(source, ['items', 'content', 'records', 'list', 'data'], [])).map(toServiceRequest)
  const summarySource = pick(source, ['summary', 'statistics'], null)
  const counts = pick(source, ['statusCounts', 'status_counts'], null)
  return {
    items: rows,
    total: num(pick(source, ['total', 'totalElements', 'total_elements'], rows.length)),
    page: num(pick(source, ['page', 'pageNo', 'page_no'], 1)) || 1,
    size: num(pick(source, ['size', 'pageSize', 'page_size'], rows.length)) || rows.length,
    summary: summarySource
      ? {
          total: num(summarySource.total),
          pending: num(pick(summarySource, ['pending'], 0)),
          processing: num(pick(summarySource, ['processing', 'inProgress', 'in_progress'], 0)),
          atRisk: num(pick(summarySource, ['atRisk', 'at_risk'], 0)),
          breached: num(pick(summarySource, ['breached'], 0)),
          resolvedToday: num(pick(summarySource, ['resolvedToday', 'resolved_today'], 0)),
          avgSatisfaction: num(pick(summarySource, ['avgSatisfaction', 'avg_satisfaction'], 0))
        }
      : counts ? {
          total: rows.length,
          pending: num(pick(counts, ['NEW'], 0)),
          processing: num(pick(counts, ['ASSIGNED'], 0)) + num(pick(counts, ['IN_PROGRESS'], 0)),
          atRisk: 0,
          breached: rows.filter(row => ['BREACHED', 'ESCALATED'].includes(row.slaStatus)).length,
          resolvedToday: 0,
          avgSatisfaction: rows.length
            ? rows.reduce((total, row) => total + num(row.satisfaction), 0) / rows.length : 0
        } : null
  }
}

export function toServiceRequestDetail(payload = {}) {
  const source = payload.request || payload
  return {
    request: toServiceRequest(source),
    records: asArray(pick(payload, ['records', 'timeline', 'history'],
      pick(source, ['logs', 'records'], []))).map(toServiceRecord),
    parts: asArray(pick(payload, ['parts', 'partUsages', 'part_usages'],
      pick(source, ['parts', 'partUsages'], []))).map(toServicePartUsage),
    engineer: payload.engineer ? toServiceEngineer(payload.engineer) : null
  }
}

export function toServiceEngineer(payload = {}) {
  return {
    id: String(pick(payload, ['id', 'engineerId', 'engineer_id'], '')),
    name: pick(payload, ['name', 'engineerName', 'engineer_name'], ''),
    phone: pick(payload, ['phone', 'mobile'], ''),
    level: pick(payload, ['level', 'skillLevel', 'skill_level'], 'L2'),
    region: pick(payload, ['region', 'area'], ''),
    skills: asArray(pick(payload, ['skills', 'skillTags', 'skill_tags'], [])),
    status: pick(payload, ['status'], 'AVAILABLE'),
    workload: num(pick(payload, ['workload', 'openTickets', 'openRequests', 'open_requests'], 0)),
    rating: num(pick(payload, ['rating', 'score'], 0)),
    closedCount: num(pick(payload, ['closedCount', 'closed_count'], 0))
  }
}

export function toServicePart(payload = {}) {
  const stock = num(pick(payload, ['stock', 'quantity', 'availableQuantity', 'onHand', 'on_hand'], 0))
  const safetyStock = num(pick(payload, ['safetyStock', 'safety_stock'], 0))
  return {
    id: String(pick(payload, ['id', 'partId', 'part_id', 'materialId'], '')),
    no: pick(payload, ['no', 'partNo', 'part_no', 'sku', 'materialCode'], ''),
    name: pick(payload, ['name', 'partName', 'part_name', 'materialName'], ''),
    model: pick(payload, ['model', 'spec'], ''),
    unit: pick(payload, ['unit'], '件'),
    stock,
    safetyStock,
    warehouse: pick(payload, ['warehouse', 'warehouseName', 'warehouse_name', 'warehouseId'], ''),
    unitPrice: num(pick(payload, ['unitPrice', 'unit_price', 'avgCost'], 0)),
    status: stock <= safetyStock ? 'LOW' : 'NORMAL'
  }
}

export function toServiceContract(payload = {}) {
  const responseMinutes = num(pick(payload, ['responseMinutes', 'response_minutes'], 0))
  const resolveMinutes = num(pick(payload, ['resolveMinutes', 'resolve_minutes'], 0))
  return {
    id: String(pick(payload, ['id', 'contractId', 'contract_id'], '')),
    no: pick(payload, ['no', 'contractNo', 'contract_no'], ''),
    name: pick(payload, ['name', 'contractName', 'contract_name'], ''),
    accountId: String(pick(payload, ['accountId', 'account_id', 'customerId'], '')),
    accountName: pick(payload, ['accountName', 'account_name', 'customerName'], ''),
    level: pick(payload, ['level', 'serviceLevel', 'service_level'], 'STANDARD'),
    startDate: pick(payload, ['startDate', 'start_date'], ''),
    endDate: pick(payload, ['endDate', 'end_date'], ''),
    amount: num(pick(payload, ['amount', 'contractAmount', 'contract_amount'], 0)),
    responseHours: num(pick(payload, ['responseHours', 'response_hours'],
      responseMinutes ? Math.round((responseMinutes / 60) * 10) / 10 : 0)),
    resolveHours: num(pick(payload, ['resolveHours', 'resolve_hours'],
      resolveMinutes ? Math.round((resolveMinutes / 60) * 10) / 10 : 0)),
    visitsIncluded: num(pick(payload, ['visitsIncluded', 'visits_included'], 0)),
    visitsUsed: num(pick(payload, ['visitsUsed', 'visits_used'], 0)),
    owner: pick(payload, ['owner', 'ownerName', 'owner_name'], ''),
    status: pick(payload, ['status'], 'ACTIVE'),
    planCount: num(pick(payload, ['planCount', 'plan_count'], 0))
  }
}

export function toServicePlan(payload = {}) {
  return {
    id: String(pick(payload, ['id', 'planId', 'plan_id'], '')),
    no: pick(payload, ['no', 'planNo', 'plan_no'], ''),
    contractId: String(pick(payload, ['contractId', 'contract_id', 'serviceContractId'], '')),
    contractNo: pick(payload, ['contractNo', 'contract_no'], ''),
    accountId: String(pick(payload, ['accountId', 'account_id'], '')),
    accountName: pick(payload, ['accountName', 'account_name'], ''),
    name: pick(payload, ['name', 'planName', 'plan_name'], ''),
    frequency: pick(payload, ['frequency', 'cycle', 'cycleType', 'cycle_type'], 'QUARTERLY'),
    lastDate: pick(payload, ['lastDate', 'last_date', 'lastServiceDate', 'last_service_date'], ''),
    nextDate: pick(payload, ['nextDate', 'next_date', 'nextServiceDate', 'next_service_date',
      'plannedAt', 'planned_at'], ''),
    engineerName: pick(payload, ['engineerName', 'engineer_name', 'ownerName'], ''),
    status: pick(payload, ['status'], 'PENDING'),
    items: asArray(pick(payload, ['items', 'checkItems', 'check_items'], []))
  }
}

export function toServiceRequestRequest(body = {}) {
  return {
    accountId: body.accountId,
    accountName: body.accountName,
    contactName: body.contactName,
    contactPhone: body.contactPhone,
    product: body.product,
    serialNo: body.serialNo,
    contractId: body.contractId || undefined,
    issueType: body.issueType || 'INCIDENT',
    priority: body.priority || 'P3',
    description: body.description,
    source: body.source || 'PHONE',
    owner: body.owner
  }
}

export function toDispatchRequest(body = {}) {
  return {
    engineerId: body.engineerId,
    engineerName: body.engineerName,
    planStartAt: body.planStartAt || undefined,
    note: body.note || ''
  }
}

export function toServiceResolveRequest(body = {}) {
  return {
    resolutionType: body.resolutionType || 'REMOTE',
    solution: body.solution,
    resolvedAt: body.resolvedAt || undefined
  }
}

export function toServicePartRequest(body = {}) {
  return {
    partId: body.partId,
    quantity: num(body.quantity) || 1,
    warehouse: body.warehouse || undefined,
    note: body.note || ''
  }
}

export function toServiceFollowUpRequest(body = {}) {
  return {
    result: body.result || 'RESOLVED',
    satisfaction: num(body.satisfaction),
    comment: body.comment || '',
    at: body.at || undefined
  }
}

export function toServiceRecordPage(payload = {}) {
  const source = Array.isArray(payload) ? { items: payload } : (payload || {})
  const rows = asArray(pick(source, ['items', 'content', 'records', 'list', 'data'], [])).map(toServiceRecord)
  return {
    items: rows,
    total: num(pick(source, ['total', 'totalElements', 'total_elements'], rows.length)),
    page: num(pick(source, ['page', 'pageNo', 'page_no'], 1)) || 1,
    size: num(pick(source, ['size', 'pageSize', 'page_size'], rows.length)) || rows.length,
    summary: pick(source, ['summary'], null)
  }
}

export function toServiceContractPage(payload = {}) {
  const source = Array.isArray(payload) ? { items: payload } : (payload || {})
  const rows = asArray(pick(source, ['items', 'content', 'records', 'list', 'data'], [])).map(toServiceContract)
  return {
    items: rows,
    total: num(pick(source, ['total', 'totalElements', 'total_elements'], rows.length)),
    summary: pick(source, ['summary'], null)
  }
}

// ---------------------------------------------------------------- 渠道与经销
// 契约尚未包含 channel 域，端点按 REST 约定实现：
// GET/POST /api/crm/channel/dealers、/{id}/approve；GET /api/crm/channel/{policies,rebate-rules,rebates,orders,inventory,portal}
export function toDealerQuery(params = {}) {
  return {
    keyword: params.keyword || undefined,
    status: params.status && params.status !== 'ALL' ? params.status : undefined,
    level: params.level && params.level !== 'ALL'
      ? mapEnum(DEALER_LEVEL_TO_API, params.level) : undefined,
    region: params.region || undefined,
    page: params.page,
    size: params.size
  }
}

export function toDealer(payload = {}) {
  const ytdSales = num(pick(payload, ['ytdSales', 'ytd_sales', 'salesAmount', 'sales_amount'], 0))
  const annualTarget = num(pick(payload, ['annualTarget', 'annual_target', 'targetAmount', 'target_amount'], 0))
  return {
    id: String(pick(payload, ['id', 'dealerId', 'dealer_id'], '')),
    no: pick(payload, ['no', 'dealerNo', 'dealer_no', 'code'], ''),
    name: pick(payload, ['name', 'dealerName', 'dealer_name'], ''),
    shortName: pick(payload, ['shortName', 'short_name'], ''),
    region: pick(payload, ['region', 'area'], ''),
    city: pick(payload, ['city'], ''),
    level: mapEnum(DEALER_LEVEL_TO_VIEW, pick(payload, ['level', 'dealerLevel', 'dealer_level'], 'C'), 'BRONZE'),
    status: pick(payload, ['status'], 'PENDING'),
    admissionStage: pick(payload, ['admissionStage', 'admission_stage'],
      ({ PENDING: 'REVIEWING', ACTIVE: 'APPROVED', SUSPENDED: 'APPROVED', REJECTED: 'REJECTED' })[
        pick(payload, ['status'], 'PENDING')] || 'SUBMITTED'),
    contact: pick(payload, ['contact', 'contactName', 'contact_name'], ''),
    phone: pick(payload, ['phone', 'mobile'], ''),
    email: pick(payload, ['email'], ''),
    taxNo: pick(payload, ['taxNo', 'tax_no'], ''),
    creditLimit: num(pick(payload, ['creditLimit', 'credit_limit'], 0)),
    deposit: num(pick(payload, ['deposit', 'depositAmount', 'deposit_amount'], 0)),
    owner: pick(payload, ['owner', 'ownerName', 'owner_name'], ''),
    score: num(pick(payload, ['score', 'rating'], 0)),
    signedAt: pick(payload, ['signedAt', 'signed_at'], ''),
    annualTarget,
    ytdSales,
    achievementRate: annualTarget > 0 ? Math.round((ytdSales / annualTarget) * 1000) / 1000 : num(pick(payload, ['achievementRate', 'achievement_rate'], 0)),
    rebateRate: num(pick(payload, ['rebateRate', 'rebate_rate'], 0)),
    orderCount: num(pick(payload, ['orderCount', 'order_count'], 0)),
    openTickets: num(pick(payload, ['openTickets', 'open_tickets'], 0)),
    inventoryValue: num(pick(payload, ['inventoryValue', 'inventory_value'], 0)),
    submittedAt: pick(payload, ['submittedAt', 'submitted_at'], ''),
    approvedAt: pick(payload, ['approvedAt', 'approved_at'], ''),
    rejectReason: pick(payload, ['rejectReason', 'reject_reason'], ''),
    remark: pick(payload, ['remark', 'note'], '')
  }
}

export function toDealerPage(payload = {}) {
  const source = Array.isArray(payload) ? { items: payload } : (payload || {})
  const rows = asArray(pick(source, ['items', 'content', 'records', 'list', 'data'], [])).map(toDealer)
  const summarySource = pick(source, ['summary', 'statistics'], null)
  return {
    items: rows,
    total: num(pick(source, ['total', 'totalElements', 'total_elements'], rows.length)),
    page: num(pick(source, ['page', 'pageNo', 'page_no'], 1)) || 1,
    size: num(pick(source, ['size', 'pageSize', 'page_size'], rows.length)) || rows.length,
    summary: summarySource
      ? {
          total: num(summarySource.total),
          active: num(pick(summarySource, ['active'], 0)),
          pending: num(pick(summarySource, ['pending'], 0)),
          suspended: num(pick(summarySource, ['suspended'], 0)),
          ytdSales: num(pick(summarySource, ['ytdSales', 'ytd_sales'], 0)),
          rebatePending: num(pick(summarySource, ['rebatePending', 'rebate_pending'], 0)),
          avgAchievement: num(pick(summarySource, ['avgAchievement', 'avg_achievement'], 0))
        }
      : null
  }
}

export function toDealerRequest(body = {}) {
  return {
    name: body.name,
    shortName: body.shortName,
    region: body.region,
    city: body.city,
    level: body.level || 'BRONZE',
    contact: body.contact,
    phone: body.phone,
    email: body.email,
    taxNo: body.taxNo,
    creditLimit: num(body.creditLimit),
    deposit: num(body.deposit),
    annualTarget: num(body.annualTarget),
    owner: body.owner,
    remark: body.remark,
    submittedAt: body.submittedAt || undefined
  }
}

export function toDealerApprovalRequest(body = {}) {
  const approved = String(body.decision || 'APPROVE').toUpperCase().startsWith('APPROVE')
  return {
    decision: approved ? 'APPROVED' : 'REJECTED',
    level: body.level || undefined,
    comment: body.comment || '',
    approvedAt: body.approvedAt || undefined
  }
}

export function toChannelPolicy(payload = {}) {
  return {
    id: String(pick(payload, ['id', 'policyId', 'policy_id'], '')),
    level: mapEnum(DEALER_LEVEL_TO_VIEW, pick(payload, ['level', 'dealerLevel', 'dealer_level'], 'C'), 'BRONZE'),
    name: pick(payload, ['name', 'policyName', 'policy_name'], ''),
    discountFloor: num(pick(payload, ['discountFloor', 'discount_floor'],
      1 - num(pick(payload, ['discountRate', 'discount_rate'], 0)))),
    rebateRate: num(pick(payload, ['rebateRate', 'rebate_rate'], 0)),
    creditDays: num(pick(payload, ['creditDays', 'credit_days'], 0)),
    minAnnualSales: num(pick(payload, ['minAnnualSales', 'min_annual_sales', 'minAmount'], 0)),
    depositRequired: num(pick(payload, ['depositRequired', 'deposit_required'], 0)),
    benefits: asArray(pick(payload, ['benefits', 'rights', 'prices'], [])).map(item => (
      typeof item === 'string' ? item : `${item.productName || item.productCode} ¥${item.channelPrice ?? ''}`
    )),
    status: pick(payload, ['status'], 'ACTIVE')
  }
}

export function toRebateRule(payload = {}) {
  return {
    id: String(pick(payload, ['id', 'ruleId', 'rule_id'], '')),
    name: pick(payload, ['name', 'ruleName', 'rule_name'], ''),
    level: mapEnum(DEALER_LEVEL_TO_VIEW, pick(payload, ['level', 'dealerLevel', 'dealer_level'], 'C'), 'BRONZE'),
    basis: mapEnum(REBATE_BASIS_TO_VIEW, pick(payload, ['basis', 'rebateBasis', 'rebate_basis']), 'SALES'),
    rate: num(pick(payload, ['rate', 'rebateRate', 'rebate_rate'], 0)),
    threshold: num(pick(payload, ['threshold', 'minAmount', 'min_amount'], 0)),
    cap: num(pick(payload, ['cap', 'maxAmount', 'max_amount'], 0)),
    period: pick(payload, ['period', 'periodType', 'settlePeriod', 'settle_period'], 'QUARTERLY'),
    status: pick(payload, ['status'], 'ACTIVE')
  }
}

export function toRebateStatement(payload = {}) {
  return {
    id: String(pick(payload, ['id', 'statementId', 'statement_id'], '')),
    no: pick(payload, ['no', 'statementNo', 'statement_no', 'settlementNo', 'settlement_no'], ''),
    dealerId: String(pick(payload, ['dealerId', 'dealer_id'], '')),
    dealerName: pick(payload, ['dealerName', 'dealer_name'], ''),
    level: mapEnum(DEALER_LEVEL_TO_VIEW, pick(payload, ['level'], 'C'), 'BRONZE'),
    period: pick(payload, ['period', 'periodNo', 'settlePeriod', 'settle_period'], ''),
    ruleName: pick(payload, ['ruleName', 'rule_name'], ''),
    salesAmount: num(pick(payload, ['salesAmount', 'sales_amount', 'orderAmount', 'order_amount'], 0)),
    rebateRate: num(pick(payload, ['rebateRate', 'rebate_rate'], 0)),
    rebateAmount: num(pick(payload, ['rebateAmount', 'rebate_amount'], 0)),
    paidAmount: num(pick(payload, ['paidAmount', 'paid_amount'], 0)),
    status: mapEnum(REBATE_STATUS_TO_VIEW, pick(payload, ['status'], 'DRAFT'), 'PENDING'),
    generatedAt: pick(payload, ['generatedAt', 'generated_at', 'createdAt', 'created_at'], ''),
    settledAt: pick(payload, ['settledAt', 'settled_at'], '')
  }
}

export function toRebateStatementPage(payload = {}) {
  const source = Array.isArray(payload) ? { items: payload } : (payload || {})
  const rows = asArray(pick(source, ['items', 'content', 'records', 'list', 'data'], [])).map(toRebateStatement)
  return {
    items: rows,
    total: num(pick(source, ['total', 'totalElements', 'total_elements'], rows.length)),
    summary: pick(source, ['summary'], null),
    rules: asArray(pick(source, ['rules', 'rebateRules', 'rebate_rules'], [])).map(toRebateRule)
  }
}

export function toRebateSettleRequest(body = {}) {
  return {
    statementIds: asArray(body.statementIds),
    paidAmount: num(body.paidAmount),
    comment: body.comment || '',
    settledAt: body.settledAt || undefined
  }
}

export function toChannelOrder(payload = {}) {
  return {
    id: String(pick(payload, ['id', 'orderId', 'order_id'], '')),
    no: pick(payload, ['no', 'orderNo', 'order_no', 'channelOrderNo', 'channel_order_no'], ''),
    dealerId: String(pick(payload, ['dealerId', 'dealer_id'], '')),
    dealerName: pick(payload, ['dealerName', 'dealer_name'], ''),
    accountName: pick(payload, ['accountName', 'account_name', 'customerName'], ''),
    amount: num(pick(payload, ['amount', 'totalAmount', 'total_amount'], 0)),
    status: pick(payload, ['status'], 'SUBMITTED'),
    paymentStatus: pick(payload, ['paymentStatus', 'payment_status'], 'UNPAID'),
    orderDate: pick(payload, ['orderDate', 'order_date'], ''),
    expectedDate: pick(payload, ['expectedDate', 'expected_date'], ''),
    lineCount: num(pick(payload, ['lineCount', 'line_count'], 0)),
    owner: pick(payload, ['owner', 'ownerName', 'owner_name'], ''),
    productSummary: pick(payload, ['productSummary', 'product_summary'], '')
  }
}

export function toChannelOrderPage(payload = {}) {
  const source = Array.isArray(payload) ? { items: payload } : (payload || {})
  const rows = asArray(pick(source, ['items', 'content', 'records', 'list', 'data'], [])).map(toChannelOrder)
  return {
    items: rows,
    total: num(pick(source, ['total', 'totalElements', 'total_elements'], rows.length)),
    summary: pick(source, ['summary'], null)
  }
}

export function toChannelInventoryReport(payload = {}) {
  return {
    id: String(pick(payload, ['id', 'reportId', 'report_id', 'reportNo'], '')),
    dealerId: String(pick(payload, ['dealerId', 'dealer_id'], '')),
    dealerName: pick(payload, ['dealerName', 'dealer_name'], ''),
    period: pick(payload, ['period', 'reportDate', 'report_date'], ''),
    reportedAt: pick(payload, ['reportedAt', 'reported_at', 'reportDate', 'report_date'], ''),
    status: pick(payload, ['status'], 'SUBMITTED'),
    skuCount: num(pick(payload, ['skuCount', 'sku_count'], 0)),
    totalQuantity: num(pick(payload, ['totalQuantity', 'total_quantity'], 0)),
    totalValue: num(pick(payload, ['totalValue', 'total_value'], 0)),
    turnoverDays: num(pick(payload, ['turnoverDays', 'turnover_days'], 0)),
    items: asArray(pick(payload, ['items', 'lines', 'skus'], [])).map(item => ({
      sku: pick(item, ['sku', 'no', 'code'], ''),
      name: pick(item, ['name', 'skuName', 'sku_name'], ''),
      quantity: num(pick(item, ['quantity', 'qty', 'quantityOnHand', 'quantity_on_hand'], 0)),
      value: num(pick(item, ['value', 'amount'], 0)),
      lastMonthQuantity: num(pick(item, ['lastMonthQuantity', 'last_month_quantity'], 0))
    }))
  }
}

export function toChannelInventoryPage(payload = {}) {
  const source = Array.isArray(payload) ? { items: payload } : (payload || {})
  const rows = asArray(pick(source, ['items', 'content', 'records', 'list', 'data'], [])).map(toChannelInventoryReport)
  return {
    items: rows,
    total: num(pick(source, ['total', 'totalElements', 'total_elements'], rows.length)),
    summary: pick(source, ['summary'], null)
  }
}

export function toChannelPortal(payload = {}) {
  const summary = pick(payload, ['summary', 'overview'], {}) || {}
  return {
    summary: {
      dealers: num(pick(summary, ['dealers'], 0)),
      activeDealers: num(pick(summary, ['activeDealers', 'active_dealers'], 0)),
      portalUsers: num(pick(summary, ['portalUsers', 'portal_users'], 0)),
      monthlyOrders: num(pick(summary, ['monthlyOrders', 'monthly_orders'], 0)),
      monthlySales: num(pick(summary, ['monthlySales', 'monthly_sales'], 0)),
      rebatePending: num(pick(summary, ['rebatePending', 'rebate_pending'], 0)),
      inventoryValue: num(pick(summary, ['inventoryValue', 'inventory_value'], 0)),
      openTickets: num(pick(summary, ['openTickets', 'open_tickets'], 0))
    },
    dealers: asArray(pick(payload, ['dealers', 'items', 'list'], [])).map(item => ({
      dealerId: String(pick(item, ['dealerId', 'dealer_id', 'id'], '')),
      dealerName: pick(item, ['dealerName', 'dealer_name', 'name'], ''),
      level: mapEnum(DEALER_LEVEL_TO_VIEW, pick(item, ['level'], 'C'), 'BRONZE'),
      portalUsers: num(pick(item, ['portalUsers', 'portal_users'], 0)),
      lastLoginAt: pick(item, ['lastLoginAt', 'last_login_at'], ''),
      monthlyOrders: num(pick(item, ['monthlyOrders', 'monthly_orders'], 0)),
      monthlySales: num(pick(item, ['monthlySales', 'monthly_sales'], 0)),
      rebatePending: num(pick(item, ['rebatePending', 'rebate_pending'], 0)),
      inventoryValue: num(pick(item, ['inventoryValue', 'inventory_value'], 0)),
      openTickets: num(pick(item, ['openTickets', 'open_tickets'], 0)),
      status: pick(item, ['status'], 'ACTIVE')
    }))
  }
}

// ---------------------------------------------------------------- 契约请求体（真实模式）

export function toServiceCreateRequest(body = {}) {
  return {
    title: body.title || body.product || String(body.description || '').slice(0, 40) || '客户报修',
    description: body.description,
    accountId: body.accountId,
    contactName: body.contactName,
    contactPhone: body.contactPhone,
    serviceType: mapEnum(SERVICE_TYPE_TO_API, body.issueType, 'REPAIR'),
    priority: mapEnum(SERVICE_PRIORITY_TO_API, body.priority, 'NORMAL'),
    serviceContractId: body.contractId || undefined,
    maintenancePlanId: body.planId || undefined,
    reportedAt: body.reportedAt || undefined
  }
}

export function toServiceDispatchBody(body = {}) {
  return {
    engineerId: body.engineerId,
    remark: body.note || body.remark || ''
  }
}

export function toServiceCompleteBody(body = {}) {
  return {
    completionSummary: body.solution || body.completionSummary,
    remark: body.note || body.remark || ''
  }
}

export function toServiceFollowUpBody(body = {}) {
  return {
    method: body.method || 'PHONE',
    contactedName: body.contactedName || '',
    result: body.result || 'RESOLVED',
    satisfactionScore: num(body.satisfaction),
    comment: body.comment || '',
    followedAt: body.followedAt || undefined
  }
}

export function toServicePartBody(body = {}) {
  return {
    materialCode: body.materialCode || body.partNo || body.partId,
    materialName: body.materialName || body.name || body.materialCode || body.partNo || body.partId,
    quantity: num(body.quantity) || 1,
    unit: body.unit || '件',
    warehouseId: body.warehouseId || body.warehouse || undefined,
    stockRef: body.stockRef || undefined,
    unitPrice: num(body.unitPrice) || 0,
    remark: body.note || body.remark || ''
  }
}

export function toDealerCreateRequest(body = {}) {
  return {
    name: body.name,
    shortName: body.shortName,
    level: mapEnum(DEALER_LEVEL_TO_API, body.level, 'C'),
    region: body.region,
    contactName: body.contact,
    phone: body.phone,
    email: body.email,
    taxNo: body.taxNo,
    creditLimit: num(body.creditLimit),
    ownerName: body.owner,
    remark: body.remark
  }
}
