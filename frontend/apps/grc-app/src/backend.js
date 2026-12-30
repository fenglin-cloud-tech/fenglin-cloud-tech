// 真实接口适配层：把 /api/grc/** 的契约出参转换为组件视图模型，并把表单字段翻译为契约入参。
// 契约文件 ecosystem/contracts/openapi/grc.yaml 由后端团队维护；本层对常见字段命名做兼容映射
// （contractNo/code、counterparty/customer、expireDate/endDate 等），路径保持 /api/grc/** 的 REST 布局。

import {
  AUDIT_CONTROL_STATUS_MAP,
  AUDIT_ISSUE_SEVERITY_MAP,
  AUDIT_ISSUE_STATUS_MAP,
  AUDIT_PLAN_STATUS_BACKEND,
  AUDIT_PLAN_STATUS_MAP,
  AUDIT_WORKPAPER_STATUS_MAP,
  CLAUSE_RISK_MAP,
  CONSULTATION_PRIORITY_MAP,
  CONSULTATION_STATUS_MAP,
  CONTRACT_STATUS_LABELS,
  CONTRACT_TYPE_LABELS,
  IP_STATUS_MAP,
  IP_TYPE_LABELS,
  LAWYER_STATUS_MAP,
  LEGAL_CASE_STAGE_BACKEND,
  LEGAL_CASE_STAGE_MAP,
  LEGAL_CASE_STAGE_VIEW,
  LEGAL_CASE_TYPE_LABELS,
  LEGAL_FEE_STATUS_MAP,
  LEGAL_FEE_TYPE_LABELS,
  LEGAL_RISK_STATUS_MAP,
  MILESTONE_STATUS_MAP,
  PARTY_TYPE_LABELS,
  RISK_LEVEL_MAP,
  WHISTLE_CHANNEL_LABELS,
  WHISTLE_STATUS_MAP
} from './constants'
import { daysUntil } from './format'

function num(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

function text(value) {
  return value === undefined || value === null ? '' : String(value)
}

function pickFirst(...values) {
  return values.find(value => value !== undefined && value !== null && value !== '')
}

// 后端状态机以 SIGNED/PERFORMING 表示执行中，前端视图沿用 ACTIVE 统一展示与动作判断。
const STATUS_ALIASES = { SIGNED: 'ACTIVE', PERFORMING: 'ACTIVE' }

function normalizeStatus(value) {
  const status = value || 'DRAFT'
  return STATUS_ALIASES[status] || status
}

// 后端合同类型编码为 CTR-SALES / CTR-PURCHASE，视图层以分类 SALES / PURCHASE 展示。
function categoryOf(value) {
  const text = String(value || '').toUpperCase()
  return text.startsWith('CTR-') ? text.slice(4) : text
}

function toIsoDateTime(value) {
  const text = String(value || '').trim()
  if (!text) {
    return null
  }
  if (text.length === 10) {
    const now = new Date()
    const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(
      now.getDate()
    ).padStart(2, '0')}`
    // 当天日期取当前时刻，历史/未来日期按本地中午落库，保证同日动作的时间线顺序正确
    if (text === today) {
      return now.toISOString()
    }
    const local = new Date(`${text}T12:00:00`)
    return Number.isNaN(local.getTime()) ? `${text}T00:00:00Z` : local.toISOString()
  }
  return text
}

const APPROVAL_NODE_LABELS = { SUBMIT: '提交审批', APPROVE: '审批通过', REJECT: '审批驳回' }
const APPROVAL_STATUS = { APPROVE: 'APPROVED', REJECT: 'REJECTED', SUBMIT: 'APPROVED' }
const SIGN_METHODS = { INTERNAL: 'ESIGN', SCAN: 'PAPER', ESIGN: 'ESIGN', PAPER: 'PAPER' }

function pageOf(payload) {
  if (Array.isArray(payload)) {
    return { items: payload, total: payload.length, page: 1, size: payload.length }
  }
  return payload || {}
}

function listItems(payload) {
  if (Array.isArray(payload)) {
    return payload
  }
  const page = pageOf(payload)
  return page.items || page.records || []
}

export function toClause(item, index = 0) {
  const risk = item.risk || item.riskLevel || 'LOW'
  return {
    id: item.id || item.clauseId || `cl_${index}`,
    code: text(pickFirst(item.code, item.clauseNo, item.id)),
    title: text(pickFirst(item.title, item.name, '合同条款')),
    category: text(pickFirst(item.category, item.clauseType, '通用条款')),
    risk,
    riskLabel: item.riskLabel || item.riskLevelLabel || CLAUSE_RISK_MAP[risk]?.label || '低风险',
    content: text(pickFirst(item.content, item.text, item.summary)),
    required: Boolean(item.required),
    usageCount: num(item.usageCount)
  }
}

export function toAttachment(item, index = 0) {
  return {
    id: item.id || `att_${index}`,
    name: item.name || item.fileName || '附件',
    size: item.size || item.fileSize || '—',
    type: item.type || text(item.name || item.fileName).split('.').pop(),
    uploadedAt: item.uploadedAt || item.createdAt || '',
    placeholder: item.placeholder !== false
  }
}

export function toApproval(item, index = 0) {
  const action = item.action || item.type
  const status =
    item.status ||
    APPROVAL_STATUS[action] ||
    (item.decision === 'APPROVE' ? 'APPROVED' : item.decision === 'REJECT' ? 'REJECTED' : 'PENDING')
  return {
    id: item.id || `ap_${index}`,
    node: text(pickFirst(item.node, item.step, item.nodeName, APPROVAL_NODE_LABELS[action], '审批节点')),
    approver: text(pickFirst(item.approver, item.approverName, item.operator)),
    status,
    comment: text(item.comment || item.opinion || item.remark),
    at: text(pickFirst(item.at, item.approvedAt, item.createdAt))
  }
}

export function toSignature(item, index = 0) {
  return {
    id: item.id || `sg_${index}`,
    party: text(pickFirst(item.party, item.partyName, item.signerParty, '签署方')),
    signer: text(pickFirst(item.signer, item.signerName, item.operator)),
    method: SIGN_METHODS[item.signType || item.method || item.signMethod] || 'ESIGN',
    status: item.status || 'SIGNED',
    signedAt: text(pickFirst(item.signedAt, item.at, item.createdAt))
  }
}

export function toMilestone(item, index = 0) {
  const status = item.status || 'PENDING'
  return {
    id: item.id || `ms_${index}`,
    name: text(pickFirst(item.name, item.title, '履约里程碑')),
    plannedDate: text(pickFirst(item.plannedDate, item.dueDate, item.planDate)),
    actualDate: text(pickFirst(item.actualDate, item.completedAt)),
    status,
    statusLabel: item.statusLabel || MILESTONE_STATUS_MAP[status]?.label || status,
    owner: text(pickFirst(item.owner, item.ownerName)),
    amount: num(pickFirst(item.amount, item.value)),
    remark: text(item.remark)
  }
}

export function toTimelineItem(item, index = 0) {
  return {
    id: item.id || `tl_${index}`,
    at: text(pickFirst(item.at, item.occurredAt, item.createdAt, item.eventDate)),
    type: item.type || item.eventType || item.action || 'EVENT',
    title: text(pickFirst(item.title, item.eventLabel, item.actionLabel, '合同动态')),
    operator: text(pickFirst(item.operator, item.operatorName)),
    detail: text(pickFirst(item.detail, item.remark, item.comment))
  }
}

export function toChange(item, index = 0) {
  return {
    id: item.id || `chg_${index}`,
    type: item.type || item.changeType || 'CHANGE',
    summary: text(pickFirst(item.summary, item.title, item.reason, '合同变更')),
    oldAmount: num(pickFirst(item.oldAmount, item.amountBefore)),
    newAmount: num(pickFirst(item.newAmount, item.amountAfter)),
    oldExpireDate: text(pickFirst(item.oldExpireDate, item.expireDateBefore)),
    newExpireDate: text(pickFirst(item.newExpireDate, item.expireDateAfter)),
    operator: text(pickFirst(item.operator, item.operatorName)),
    at: text(pickFirst(item.at, item.occurredAt, item.createdAt)),
    remark: text(item.remark)
  }
}

export function toContract(raw) {
  if (!raw) {
    return null
  }
  const counterparty = raw.counterparty || raw.party || {}
  const type = categoryOf(raw.typeCode || raw.type || raw.contractType) || 'SALES'
  const status = normalizeStatus(raw.status)
  const expireDate = text(pickFirst(raw.expireDate, raw.endDate, raw.expiryDate))
  const daysRemaining = daysUntil(expireDate)
  return {
    id: raw.id || raw.contractId || '',
    contractNo: text(pickFirst(raw.contractNo, raw.code, raw.number, raw.no)),
    name: text(pickFirst(raw.name, raw.title, '未命名合同')),
    typeId: text(raw.typeId),
    type,
    typeLabel: raw.typeLabel || raw.typeName || CONTRACT_TYPE_LABELS[type] || type,
    status,
    statusLabel: raw.statusLabel || CONTRACT_STATUS_LABELS[status] || status,
    owner: text(pickFirst(raw.owner, raw.ownerName)),
    ownerId: text(raw.ownerId),
    department: text(pickFirst(raw.department, raw.departmentName, raw.ownerDepartment)),
    counterpartyId: text(pickFirst(raw.counterpartyId, counterparty.id, raw.partyId)),
    counterpartyName: text(
      pickFirst(raw.counterpartyName, counterparty.name, raw.partyName, raw.customerName)
    ),
    amount: num(pickFirst(raw.amount, raw.totalAmount, raw.contractAmount)),
    currency: raw.currency || 'CNY',
    signDate: text(pickFirst(raw.signDate, raw.signedAt)),
    effectiveDate: text(pickFirst(raw.effectiveDate, raw.startDate, raw.beginDate)),
    expireDate,
    autoRenew: Boolean(raw.autoRenew),
    templateId: text(pickFirst(raw.templateId, raw.template?.id)),
    templateName: text(pickFirst(raw.templateName, raw.template?.name)),
    clauseIds: raw.clauseIds || (raw.clauses || []).map(item => item.id).filter(Boolean),
    clauses: (raw.clauses || raw.terms || []).map(toClause),
    attachments: (raw.attachments || raw.files || []).map(toAttachment),
    approvals: (raw.approvals || raw.approvalRecords || []).map(toApproval),
    signatures: (raw.signatures || raw.signRecords || []).map(toSignature),
    milestones: (raw.milestones || raw.performances || []).map(toMilestone),
    timeline: (raw.timeline || raw.events || []).map(toTimelineItem),
    changes: (raw.changes || raw.amendments || []).map(toChange),
    createdAt: text(pickFirst(raw.createdAt, raw.draftedAt)),
    updatedAt: text(raw.updatedAt),
    archivedAt: text(raw.archivedAt),
    terminateDate: text(pickFirst(raw.terminateDate, raw.terminatedAt)),
    terminateReason: text(pickFirst(raw.terminateReason, raw.reason)),
    remark: text(raw.remark),
    daysRemaining
  }
}

/** 详情接口返回 { contract, timeline }；兼容直接返回合同卡片的实现 */
export function toContractDetail(raw) {
  if (!raw) {
    return null
  }
  const contract = toContract(raw.contract || raw)
  if (!contract) {
    return null
  }
  const timeline = raw.timeline || contract.timeline || []
  return { ...contract, timeline: timeline.map(toTimelineItem) }
}

export function toContractPage(payload) {
  const page = pageOf(payload)
  return {
    items: (page.items || page.records || []).map(toContract),
    total: num(page.total),
    page: num(page.page) || 1,
    size: num(page.size) || 10,
    summary: page.summary
      ? {
          count: num(page.summary.count),
          amount: num(pickFirst(page.summary.amount, page.summary.totalAmount))
        }
      : null
  }
}

export function toOverview(raw) {
  if (!raw) {
    return null
  }
  const totals = raw.totals || {}
  return {
    totals: {
      count: num(pickFirst(totals.count, totals.contractCount)),
      activeCount: num(pickFirst(totals.activeCount, totals.inProgressCount)),
      pendingApprovalCount: num(pickFirst(totals.pendingApprovalCount, totals.pendingCount)),
      expiringCount: num(totals.expiringCount),
      amount: num(pickFirst(totals.amount, totals.totalAmount, totals.contractAmount)),
      signPendingCount: num(totals.signPendingCount),
      archivedCount: num(totals.archivedCount)
    },
    byType: (raw.byType || raw.types || []).map(item => ({
      type: item.type || item.value,
      name: text(pickFirst(item.name, item.label, CONTRACT_TYPE_LABELS[item.type])),
      count: num(item.count),
      amount: num(pickFirst(item.amount, item.totalAmount)),
      ratio: num(item.ratio)
    })),
    byStatus: (raw.byStatus || raw.statuses || []).map(item => ({
      status: item.status || item.value,
      name: text(pickFirst(item.name, item.label, CONTRACT_STATUS_LABELS[item.status])),
      count: num(item.count),
      ratio: num(item.ratio)
    })),
    expiringContracts: (raw.expiringContracts || raw.expiring || raw.reminders || []).map(toReminderItem),
    recentActivities: (raw.recentActivities || raw.activities || []).map((item, index) => ({
      id: item.id || `act_${index}`,
      contractId: text(pickFirst(item.contractId, item.sourceId)),
      contractNo: text(item.contractNo),
      contractName: text(pickFirst(item.contractName, item.name)),
      at: text(pickFirst(item.at, item.occurredAt, item.createdAt)),
      type: item.type || item.action || 'EVENT',
      title: text(pickFirst(item.title, item.actionLabel, '合同动态')),
      operator: text(pickFirst(item.operator, item.operatorName)),
      detail: text(item.detail)
    }))
  }
}

function toReminderItem(item, index = 0) {
  const expireDate = text(pickFirst(item.expireDate, item.endDate, item.dueDate))
  const status = normalizeStatus(item.status || 'PENDING')
  return {
    id: item.id || item.contractId || `rm_${index}`,
    contractId: text(pickFirst(item.contractId, item.id)),
    contractNo: text(item.contractNo),
    name: text(pickFirst(item.name, item.contractName)),
    counterpartyName: text(pickFirst(item.counterpartyName, item.partyName)),
    owner: text(pickFirst(item.owner, item.ownerName)),
    amount: num(pickFirst(item.amount, item.totalAmount)),
    expireDate,
    daysRemaining: item.daysRemaining === undefined ? daysUntil(expireDate) : num(item.daysRemaining),
    status,
    statusLabel: item.statusLabel || (status === 'PENDING' ? '待处理' : status === 'READ' ? '已读' : '已忽略'),
    statusTone: status === 'PENDING' ? 'warn' : status === 'READ' ? 'ok' : 'gray',
    reminderType: item.reminderType || '',
    reminderTypeLabel: item.reminderTypeLabel || '',
    message: text(item.message)
  }
}

export function toReminders(payload) {
  return listItems(payload).map(toReminderItem)
}

export function toTemplate(raw) {
  const clauses = (raw.clauses || []).map(toClause)
  const type = categoryOf(raw.typeCode || raw.type || raw.contractType) || 'SALES'
  return {
    id: raw.id || '',
    code: text(pickFirst(raw.code, raw.templateNo, raw.id)),
    name: text(pickFirst(raw.name, raw.title, '合同模板')),
    typeId: text(raw.typeId),
    type,
    typeLabel: raw.typeLabel || raw.typeName || CONTRACT_TYPE_LABELS[type] || type,
    version: text(pickFirst(raw.version, raw.versionNo)) || 'v1.0',
    status: raw.status || 'PUBLISHED',
    description: text(raw.description),
    owner: text(pickFirst(raw.owner, raw.ownerName)),
    usageCount: num(pickFirst(raw.usageCount, raw.usedCount)),
    updatedAt: text(pickFirst(raw.updatedAt, raw.createdAt)),
    clauseCount: num(pickFirst(raw.clauseCount, clauses.length)),
    clauses
  }
}

export function toTemplates(payload) {
  return listItems(payload).map(toTemplate)
}

export function toClauses(payload) {
  return listItems(payload).map(toClause)
}

export function toParty(raw) {
  const status = raw.status || 'ACTIVE'
  return {
    id: raw.id || '',
    code: text(pickFirst(raw.code, raw.partyNo, raw.id)),
    name: text(pickFirst(raw.name, raw.partyName, '相对方')),
    shortName: text(raw.shortName),
    type: raw.type || raw.partyType || 'CUSTOMER',
    typeLabel: raw.typeLabel || PARTY_TYPE_LABELS[raw.type || raw.partyType] || '客户',
    creditCode: text(pickFirst(raw.creditCode, raw.unifiedSocialCreditCode, raw.taxNo)),
    contact: text(pickFirst(raw.contact, raw.contactName)),
    phone: text(raw.phone || raw.mobile),
    email: text(raw.email),
    address: text(raw.address),
    status,
    level: text(pickFirst(raw.level, raw.rating)) || 'A',
    contractCount: num(raw.contractCount),
    activeContractCount: num(pickFirst(raw.activeContractCount, raw.executingCount)),
    totalAmount: num(pickFirst(raw.totalAmount, raw.contractAmount)),
    lastContractAt: text(pickFirst(raw.lastContractAt, raw.updatedAt)),
    remark: text(raw.remark)
  }
}

export function toParties(payload) {
  return listItems(payload).map(toParty)
}

export function toMeta(raw) {
  const data = raw || {}
  const optionsOf = (list = []) =>
    list.map(item => ({
      value: item.code || item.value || item.type || '',
      label: item.name || item.label || item.code || ''
    }))
  return {
    types: (data.types || data.contractTypes || []).map(item => ({
      id: text(item.id || item.typeId),
      code: text(item.code),
      name: text(pickFirst(item.name, item.label)),
      category: categoryOf(item.category || item.code || item.value),
      label: text(pickFirst(item.label, item.name))
    })),
    statuses: optionsOf(data.statuses || data.contractStatuses),
    departments: (data.departments || []).map(item => ({
      id: item.id || item.code,
      name: text(item.name)
    })),
    owners: (data.owners || []).map(item => ({
      id: item.id || item.code,
      name: text(pickFirst(item.name, item.displayName)),
      department: text(item.department)
    })),
    parties: (data.parties || data.counterparties || []).map(toParty),
    templates: (data.templates || []).map(toTemplate),
    clauses: (data.clauses || []).map(toClause)
  }
}

/** 起草/编辑入参：契约 CreateContractRequest / UpdateContractRequest */
export function toContractRequest(body = {}) {
  const type = body.typeId || body.type || 'SALES'
  return {
    contractNo: body.contractNo || null,
    name: text(body.name).trim(),
    // 契约字段
    typeId: type,
    counterpartyId: body.counterpartyId || null,
    amount: Number(body.amount) || 0,
    currency: body.currency || 'CNY',
    startDate: body.startDate || body.effectiveDate || null,
    endDate: body.endDate || body.expireDate || null,
    ownerId: body.ownerId || null,
    ownerName: body.ownerName || body.owner || null,
    departmentId: body.departmentId || null,
    departmentName: body.departmentName || body.department || null,
    remark: body.remark || null,
    // 演示数据兼容字段（真实接口忽略未声明字段）
    type: body.type || null,
    effectiveDate: body.effectiveDate || null,
    expireDate: body.expireDate || null,
    owner: body.owner || null,
    department: body.department || null,
    signDate: body.signDate || null,
    autoRenew: Boolean(body.autoRenew),
    templateId: body.templateId || null,
    clauseIds: body.clauseIds || []
  }
}

/** 动作入参：与 /api/grc/contracts/{id}/{action} 的请求体一致 */
export function toActionRequest(action, body = {}) {
  switch (action) {
    case 'submit':
      return { comment: body.comment || body.remark || null }
    case 'approve':
      return {
        decision: body.decision || 'APPROVE',
        comment: body.comment || body.remark || null
      }
    case 'sign': {
      const rawMethod = String(body.signType || body.method || 'INTERNAL').toUpperCase()
      const signType = ['SCAN', 'PAPER'].includes(rawMethod) ? 'SCAN' : 'INTERNAL'
      return {
        signType,
        signerName: body.signerName || body.signer || null,
        signedAt: toIsoDateTime(body.signedAt || body.date),
        fileName: body.fileName || (signType === 'SCAN' ? '纸质合同扫描件.pdf' : null),
        fileRef: body.fileRef || null,
        fileHash: body.fileHash || null,
        remark: body.remark || null,
        // 演示数据兼容字段
        signer: body.signer || body.signerName || null,
        method: body.method || 'ESIGN',
        date: body.date || null
      }
    }
    case 'change': {
      const amount =
        body.amount === '' || body.amount === undefined || body.amount === null
          ? null
          : Number(body.amount)
      const currentAmount = Number(body.currentAmount)
      const amountDelta =
        amount !== null && Number.isFinite(currentAmount) ? amount - currentAmount : null
      return {
        changeType: body.changeType || 'CHANGE',
        title: body.summary || body.title || body.remark || null,
        description: body.description || body.remark || null,
        amountDelta,
        effectiveDate: body.effectiveDate || null,
        endDate: body.endDate || body.expireDate || null,
        remark: body.remark || null,
        // 演示数据兼容字段
        summary: body.summary || null,
        amount: amount,
        expireDate: body.expireDate || null
      }
    }
    case 'renew':
      return {
        newStartDate: body.newStartDate || null,
        newEndDate: body.newEndDate || body.expireDate || null,
        amount:
          body.amount === '' || body.amount === undefined || body.amount === null
            ? null
            : Number(body.amount),
        remark: body.remark || null,
        // 演示数据兼容字段
        expireDate: body.expireDate || null
      }
    case 'terminate':
      return {
        reason: body.reason || body.remark || null,
        terminatedAt: toIsoDateTime(body.terminatedAt || body.terminateDate || body.date),
        // 演示数据兼容字段
        terminateDate: body.terminateDate || body.date || null
      }
    case 'archive':
      return { remark: body.remark || null }
    default:
      return { ...body }
  }
}

/* ---------- 法务与诉讼适配 ---------- */
/*
 * 后端契约 ecosystem/contracts/openapi/grc.yaml 与 backend/domains/grc 的 GrcLegalAuditDtos 已发布；
 * 路径见 api.js，字段/枚举差异集中在以下适配函数，视图模型字段名保持不变。
 */

const LEGAL_ROLE_LABELS = { PLAINTIFF: '原告', DEFENDANT: '被告', THIRD: '第三人' }
// 后端契约咨询分类枚举为 CONTRACT/LABOR/COMPLIANCE/IP/OTHER，视图沿用中文分类
const CONSULTATION_CATEGORY_LABELS = {
  CONTRACT: '合同审查',
  LABOR: '劳动用工',
  COMPLIANCE: '合规审查',
  IP: '知识产权',
  OTHER: '其他',
  合同审查: '合同审查',
  数据合规: '数据合规',
  劳动用工: '劳动用工',
  知识产权: '知识产权',
  合规审查: '合规审查'
}
const CONSULTATION_CATEGORY_CODES = {
  合同审查: 'CONTRACT',
  数据合规: 'COMPLIANCE',
  劳动用工: 'LABOR',
  知识产权: 'IP',
  合规审查: 'COMPLIANCE'
}
const WHISTLE_CATEGORY_LABELS = {
  FRAUD: '舞弊',
  BRIBE: '商业贿赂',
  BRIBERY: '商业贿赂',
  CONFLICT: '利益冲突',
  CONFLICT_OF_INTEREST: '利益冲突',
  SAFETY: '安全环保',
  MISCONDUCT: '违规违纪',
  OTHER: '其他'
}
const AUDIT_SOURCE_LABELS = { AUDIT: '审计发现', SELF_ASSESSMENT: '内控自评', WHISTLE: '举报线索' }
const AUDIT_CONTROL_TYPE_LABELS = { PREVENTIVE: '预防性', DETECTIVE: '检查性' }
const AUDIT_PLAN_TYPE_LABELS = { ANNUAL: '年度计划', SPECIAL: '专项审计', FOLLOW_UP: '后续审计' }
// 后端契约审计项目状态为 PLANNED/IN_PROGRESS/FIELDWORK/REPORTING/CLOSED
const AUDIT_PROJECT_STATUS_LABELS = {
  PLANNED: '待启动',
  IN_PROGRESS: '执行中',
  FIELDWORK: '现场审计',
  REPORTING: '报告阶段',
  CLOSED: '已结项'
}
// 后端契约审计项目无进度字段，按状态折算用于视图进度条
const AUDIT_PROJECT_PROGRESS = {
  PLANNED: 0,
  IN_PROGRESS: 40,
  FIELDWORK: 60,
  REPORTING: 80,
  CLOSED: 100
}
// 后端契约审计问题无整改进度字段，按状态折算（OPEN/RECTIFYING/VERIFIED/CLOSED）
const AUDIT_ISSUE_PROGRESS = {
  OPEN: 0,
  OVERDUE: 40,
  RECTIFYING: 50,
  PENDING_VERIFY: 80,
  VERIFIED: 100,
  CLOSED: 100
}
// 后端契约法律风险分类枚举为 CONTRACT/LITIGATION/COMPLIANCE/IP/LABOR/OTHER
const LEGAL_RISK_CATEGORY_LABELS = {
  CONTRACT: '合同履约',
  LITIGATION: '诉讼争议',
  COMPLIANCE: '合规审查',
  IP: '知识产权',
  LABOR: '劳动用工',
  OTHER: '外部资源'
}
const LEGAL_RISK_CATEGORY_CODES = {
  合同履约: 'CONTRACT',
  劳动用工: 'LABOR',
  知识产权: 'IP',
  数据合规: 'COMPLIANCE',
  外部资源: 'OTHER',
  商业合规: 'COMPLIANCE'
}
// 后端契约法律风险来源枚举为 CASE/CONTRACT/OTHER
const LEGAL_RISK_SOURCE_LABELS = { CASE: '案件关联', CONTRACT: '合同关联', OTHER: '人工登记' }
const LEGAL_RISK_SOURCE_CODES = { 案件关联: 'CASE', 合同关联: 'CONTRACT', 人工登记: 'OTHER' }
// 后端契约 probability/impact 为 LOW/MEDIUM/HIGH 字符串，视图沿用 1-5 级刻度
const RISK_SCALE = { LOW: 1, MEDIUM: 3, HIGH: 5 }
// 后端契约费用类型枚举为 AGENCY/SUCCESS/CONSULTING/COURT/PRESERVATION/OTHER
const LEGAL_FEE_TYPE_CODES = {
  LITIGATION: 'COURT',
  COUNSEL: 'AGENCY',
  ARBITRATION: 'COURT',
  NOTARY: 'OTHER',
  IP: 'OTHER'
}
// 后端契约费用状态枚举为 PENDING/PAID
const LEGAL_FEE_STATUS_CODES = {
  PLANNED: 'PENDING',
  APPROVED: 'PENDING',
  REJECTED: 'PENDING',
  PAID: 'PAID'
}

function listOf(payload) {
  return listItems(payload).slice()
}

function riskLevelOfScale(value) {
  const scale = Number(value)
  if (!Number.isFinite(scale)) {
    return 'MEDIUM'
  }
  return scale >= 4 ? 'HIGH' : scale === 3 ? 'MEDIUM' : 'LOW'
}

// 后端契约案件阶段 FILED/TRIAL 映射为视图阶段，保证"下一阶段"仍受后端只向前推进的约束
function viewStageOf(stage) {
  return LEGAL_CASE_STAGE_VIEW[stage] || stage
}

// 视图阶段 → 后端契约阶段（grc.yaml LegalCaseStage：FILED/TRIAL/JUDGMENT/ENFORCEMENT/CLOSED）
export function toLegalCaseStage(stage) {
  return LEGAL_CASE_STAGE_BACKEND[stage] || stage
}

export function toLegalCase(raw) {
  if (!raw) {
    return null
  }
  // 后端契约详情为 { legalCase, stages, fees, recoveries }，列表项为 LegalCase 本体
  const record = raw.legalCase || raw
  const stage = viewStageOf(record.stage || record.status || 'INTAKE')
  const type = record.type || record.caseType || 'CONTRACT'
  const risk = record.risk || record.riskLevel || 'MEDIUM'
  // 详情的时间线来自 stages（CaseStage：stage/occurredAt/operator/summary）
  const stages = raw.stages || record.timeline || record.events || []
  return {
    id: record.id || record.caseId || '',
    caseNo: text(pickFirst(record.caseNo, record.code, record.no)),
    title: text(pickFirst(record.title, record.name, '未命名案件')),
    type,
    typeLabel: LEGAL_CASE_TYPE_LABELS[type] || record.typeLabel || type,
    role: record.role || record.caseRole || 'PLAINTIFF',
    roleLabel: record.roleLabel || LEGAL_ROLE_LABELS[record.role || record.caseRole] || '原告',
    counterparty: text(
      pickFirst(
        record.counterparty,
        record.counterpartyName,
        record.opposingParty,
        record.opponent,
        record.partyName
      )
    ),
    court: text(pickFirst(record.court, record.courtName, record.arbitrationCommission)),
    courtCaseNo: text(pickFirst(record.courtCaseNo, record.caseNumber, record.docketNo)),
    cause: text(record.cause),
    amount: num(pickFirst(record.amount, record.disputeAmount, record.claimAmount)),
    owner: text(pickFirst(record.owner, record.ownerName, record.manager)),
    lawyerId: text(record.lawyerId),
    lawyerName: text(pickFirst(record.lawyerName, record.agentLawyer)),
    stage,
    stageLabel: LEGAL_CASE_STAGE_MAP[stage]?.label || record.stageLabel || stage,
    risk,
    riskLabel: record.riskLabel || RISK_LEVEL_MAP[risk]?.label || risk,
    filedDate: text(pickFirst(record.filedDate, record.acceptedAt, record.filingDate)),
    nextHearingDate: text(pickFirst(record.nextHearingDate, record.hearingDate)),
    summary: text(pickFirst(record.summary, record.description, record.remark)),
    result: text(record.result),
    closedAt: text(record.closedAt),
    timeline: stages.map((item, index) => ({
      id: item.id || `lt_${index}`,
      at: text(pickFirst(item.at, item.occurredAt, item.createdAt)),
      type: item.type || item.stage || 'EVENT',
      title: text(
        pickFirst(
          item.title,
          item.label,
          item.stageLabel,
          LEGAL_CASE_STAGE_MAP[viewStageOf(item.stage)]?.label,
          '案件动态'
        )
      ),
      operator: text(pickFirst(item.operator, item.operatorName)),
      detail: text(pickFirst(item.detail, item.summary, item.comment, item.remark))
    })),
    evidence: (record.evidence || record.evidences || []).map((item, index) => ({
      id: item.id || `ev_${index}`,
      name: text(pickFirst(item.name, item.fileName, '证据材料')),
      type: text(item.type || item.fileType || 'pdf'),
      submittedAt: text(pickFirst(item.submittedAt, item.createdAt))
    })),
    updatedAt: text(record.updatedAt)
  }
}

export function toLegalCases(payload) {
  return listOf(payload).map(toLegalCase)
}

export function toLawyer(raw) {
  const status = raw.status || 'ACTIVE'
  const specialty = Array.isArray(raw.specialty)
    ? raw.specialty
    : String(raw.specialty || raw.specialties || '')
        .split(/[;,，、]/)
        .map(item => item.trim())
        .filter(Boolean)
  return {
    id: raw.id || raw.lawyerId || '',
    name: text(pickFirst(raw.name, raw.lawyerName, '承办律师')),
    firm: text(pickFirst(raw.firm, raw.lawFirm, raw.firmName, raw.organization)),
    firmId: text(raw.firmId),
    licenseNo: text(pickFirst(raw.licenseNo, raw.practiceNo, raw.licenseCode)),
    specialty,
    phone: text(raw.phone || raw.mobile),
    email: text(raw.email),
    rating: num(pickFirst(raw.rating, raw.score)),
    status,
    statusLabel: raw.statusLabel || LAWYER_STATUS_MAP[status]?.label || status,
    caseCount: num(pickFirst(raw.caseCount, raw.activeCases)),
    hourlyRate: num(pickFirst(raw.hourlyRate, raw.rate)),
    partner: text(pickFirst(raw.partner, raw.owner, raw.contact)),
    since: text(pickFirst(raw.since, raw.cooperatedAt, raw.createdAt)),
    remark: text(raw.remark)
  }
}

export function toLawyers(payload) {
  return listOf(payload).map(toLawyer)
}

export function toConsultation(raw) {
  const status = raw.status || 'OPEN'
  const priority = raw.priority || 'MEDIUM'
  const category = text(pickFirst(raw.category, raw.consultType, 'CONTRACT'))
  return {
    id: raw.id || raw.ticketId || '',
    ticketNo: text(pickFirst(raw.ticketNo, raw.code, raw.no)),
    title: text(pickFirst(raw.title, raw.subject, '法律咨询')),
    department: text(pickFirst(raw.department, raw.departmentName)),
    requester: text(pickFirst(raw.requester, raw.requesterName, raw.createdBy)),
    category: CONSULTATION_CATEGORY_LABELS[category] || category,
    priority,
    priorityLabel: raw.priorityLabel || CONSULTATION_PRIORITY_MAP[priority]?.label || priority,
    status,
    statusLabel: raw.statusLabel || CONSULTATION_STATUS_MAP[status]?.label || status,
    assignee: text(pickFirst(raw.assignee, raw.assigneeName, raw.owner)),
    question: text(pickFirst(raw.question, raw.content, raw.description)),
    answer: text(pickFirst(raw.answer, raw.reply, raw.resolution)),
    createdAt: text(pickFirst(raw.createdAt, raw.submittedAt)),
    dueDate: text(raw.dueDate),
    answeredAt: text(pickFirst(raw.answeredAt, raw.repliedAt)),
    closedAt: text(raw.closedAt)
  }
}

export function toConsultations(payload) {
  return listOf(payload).map(toConsultation)
}

export function toIpAsset(raw) {
  const type = raw.type || raw.ipType || 'PATENT'
  const status = raw.status || 'DRAFT'
  const risk = raw.risk || raw.riskLevel || 'LOW'
  return {
    id: raw.id || raw.ipId || '',
    ipNo: text(pickFirst(raw.ipNo, raw.code, raw.no)),
    name: text(pickFirst(raw.name, raw.title, '知识产权')),
    type,
    typeLabel: raw.typeLabel || IP_TYPE_LABELS[type] || type,
    ownerDept: text(pickFirst(raw.ownerDept, raw.department, raw.ownerDepartment)),
    inventors: text(pickFirst(raw.inventors, raw.inventor, raw.authors)),
    applicationNo: text(pickFirst(raw.applicationNo, raw.appNo, raw.registrationNo, raw.ipNo)),
    applicationDate: text(pickFirst(raw.applicationDate, raw.applyDate, raw.filedAt)),
    grantedDate: text(pickFirst(raw.grantedDate, raw.grantDate, raw.grantedAt)),
    expireDate: text(pickFirst(raw.expireDate, raw.expiryDate)),
    status,
    statusLabel: raw.statusLabel || IP_STATUS_MAP[status]?.label || status,
    risk,
    riskLabel: raw.riskLabel || RISK_LEVEL_MAP[risk]?.label || risk,
    annualFee: num(pickFirst(raw.annualFee, raw.annuity)),
    jurisdiction: text(pickFirst(raw.jurisdiction, raw.region, '中国'))
  }
}

export function toIpAssets(payload) {
  return listOf(payload).map(toIpAsset)
}

export function toLegalRisk(raw) {
  // 后端契约 probability/impact 为 LOW/MEDIUM/HIGH 字符串，视图沿用 1-5 级刻度展示
  const probability = num(
    pickFirst(RISK_SCALE[raw.probability], raw.probability, raw.likelihood)
  )
  const impact = num(pickFirst(RISK_SCALE[raw.impact], raw.impact))
  const score = num(pickFirst(raw.score, probability * impact))
  const level = raw.level || raw.riskLevel || (score >= 20 ? 'CRITICAL' : score >= 12 ? 'HIGH' : score >= 6 ? 'MEDIUM' : 'LOW')
  const status = raw.status || 'OPEN'
  const category = text(pickFirst(raw.category, raw.riskType))
  const source = text(pickFirst(raw.source, raw.channel))
  return {
    id: raw.id || raw.riskId || '',
    riskNo: text(pickFirst(raw.riskNo, raw.code, raw.no)),
    title: text(pickFirst(raw.title, raw.name, '法律风险')),
    category: LEGAL_RISK_CATEGORY_LABELS[category] || category,
    source: LEGAL_RISK_SOURCE_LABELS[source] || source,
    department: text(pickFirst(raw.department, raw.departmentName)),
    probability,
    impact,
    score,
    level,
    levelLabel: raw.levelLabel || RISK_LEVEL_MAP[level]?.label || level,
    trend: raw.trend || 'FLAT',
    status,
    statusLabel: raw.statusLabel || LEGAL_RISK_STATUS_MAP[status]?.label || status,
    owner: text(pickFirst(raw.owner, raw.ownerName)),
    identifiedDate: text(pickFirst(raw.identifiedDate, raw.identifiedAt, raw.createdAt)),
    dueDate: text(raw.dueDate),
    mitigation: text(pickFirst(raw.mitigation, raw.measure, raw.strategy)),
    linkedCaseNo: text(pickFirst(raw.linkedCaseNo, raw.caseNo)),
    // 后端契约关联案件字段为 relatedCaseId（前端仅有案件编号，无法反查）
    relatedCaseId: text(raw.relatedCaseId)
  }
}

export function toLegalRisks(payload) {
  return listOf(payload).map(toLegalRisk)
}

export function toLegalFee(raw) {
  // 后端契约费用字段为 feeType/feeTypeLabel，费用只挂在案件下（caseId）
  const type = raw.type || raw.feeType || 'OTHER'
  const status = raw.status || 'PENDING'
  return {
    id: raw.id || raw.feeId || '',
    feeNo: text(pickFirst(raw.feeNo, raw.code, raw.no)),
    caseId: text(raw.caseId),
    caseNo: text(pickFirst(raw.caseNo, raw.caseCode)),
    type,
    typeLabel: LEGAL_FEE_TYPE_LABELS[type] || raw.typeLabel || raw.feeTypeLabel || type,
    payee: text(pickFirst(raw.payee, raw.payeeName, raw.vendor)),
    amount: num(raw.amount),
    currency: raw.currency || 'CNY',
    status,
    statusLabel: raw.statusLabel || LEGAL_FEE_STATUS_MAP[status]?.label || status,
    invoiceNo: text(pickFirst(raw.invoiceNo, raw.invoiceNumber)),
    incurredDate: text(pickFirst(raw.incurredDate, raw.occurredAt, raw.paidAt)),
    applicant: text(pickFirst(raw.applicant, raw.applicantName)),
    remark: text(raw.remark)
  }
}

export function toLegalFees(payload) {
  const page = pageOf(payload)
  return {
    items: (page.items || page.records || []).map(toLegalFee),
    total: num(page.total) || listItems(payload).length,
    summary: page.summary
      ? {
          amount: num(page.summary.amount),
          paid: num(page.summary.paid),
          pending: num(pickFirst(page.summary.pending, page.summary.unpaid))
        }
      : null
  }
}

/* ---------- 内控与审计适配 ---------- */

export function toAuditRisk(raw) {
  // 后端契约风险矩阵仅有一个 score（likelihood×impact），固有/剩余风险同源展示
  const inherent = num(pickFirst(raw.inherentScore, raw.grossScore, raw.score))
  const residual = num(pickFirst(raw.residualScore, raw.netScore, raw.residual, raw.score))
  const level = raw.level || raw.riskLevel || (residual >= 20 ? 'CRITICAL' : residual >= 12 ? 'HIGH' : residual >= 6 ? 'MEDIUM' : 'LOW')
  return {
    id: raw.id || raw.code || '',
    code: text(pickFirst(raw.code, raw.riskNo, raw.id)),
    name: text(pickFirst(raw.name, raw.title, '风险事项')),
    process: text(pickFirst(raw.process, raw.processName)),
    department: text(pickFirst(raw.department, raw.departmentName)),
    likelihood: num(pickFirst(raw.likelihood, raw.probability)),
    impact: num(raw.impact),
    inherentScore: inherent,
    residualScore: residual,
    level,
    levelLabel: raw.levelLabel || RISK_LEVEL_MAP[level]?.label || level,
    owner: text(pickFirst(raw.owner, raw.ownerName)),
    controlCount: num(pickFirst(raw.controlCount, raw.controls)),
    trend: raw.trend || 'FLAT'
  }
}

export function toAuditRisks(payload) {
  return listOf(payload).map(toAuditRisk)
}

export function toAuditControl(raw, process) {
  const status = raw.status || 'PENDING'
  const type = raw.type || raw.controlType || 'PREVENTIVE'
  return {
    id: raw.id || raw.controlId || '',
    // 后端契约为控制点 code，非 controlNo
    controlNo: text(pickFirst(raw.controlNo, raw.code, raw.no)),
    processId: text(pickFirst(raw.processId, process?.id)),
    name: text(pickFirst(raw.name, raw.title, '关键控制点')),
    // 摊平自 /audit/processes：流程名取流程 name，控制目标取流程 description 兜底
    process: text(pickFirst(raw.process, raw.processName, process?.name)),
    objective: text(
      pickFirst(raw.objective, raw.controlObjective, raw.description, process?.description)
    ),
    type,
    typeLabel: raw.typeLabel || raw.controlTypeLabel || AUDIT_CONTROL_TYPE_LABELS[type] || type,
    frequency: text(pickFirst(raw.frequency, raw.frequencyLabel)),
    owner: text(pickFirst(raw.owner, raw.ownerName, raw.responsible)),
    keyControl: Boolean(pickFirst(raw.keyControl, raw.isKey)),
    status,
    statusLabel: raw.statusLabel || AUDIT_CONTROL_STATUS_MAP[status]?.label || status,
    lastTestedAt: text(pickFirst(raw.lastTestedAt, raw.testedAt)),
    evidenceCount: num(pickFirst(raw.evidenceCount, raw.sampleCount)),
    deficiency: text(pickFirst(raw.deficiency, raw.weakness, raw.remark))
  }
}

// 后端契约 /audit/processes 每个流程含 controlPoints[]，摊平为控制点列表
export function toAuditControls(payload) {
  return listOf(payload).flatMap(process =>
    (process.controlPoints || []).map(point => toAuditControl(point, process))
  )
}

function toAuditProject(item, index = 0) {
  const status = item.status || 'PLANNED'
  return {
    id: text(pickFirst(item.id, item.projectId)),
    code: text(pickFirst(item.code, item.projectNo, item.id, `P_${index}`)),
    name: text(pickFirst(item.name, item.title, '审计项目')),
    scope: text(pickFirst(item.scope, item.objective)),
    lead: text(pickFirst(item.lead, item.leadAuditor, item.owner, item.leader)),
    status,
    statusLabel:
      item.statusLabel ||
      AUDIT_PROJECT_STATUS_LABELS[status] ||
      AUDIT_PLAN_STATUS_MAP[status]?.label ||
      status,
    // 后端契约项目无进度字段，按状态折算后在视图展示进度条
    progress: item.progress === undefined ? AUDIT_PROJECT_PROGRESS[status] ?? 0 : num(item.progress),
    startDate: text(item.startDate),
    endDate: text(item.endDate)
  }
}

export function toAuditPlan(raw) {
  if (!raw) {
    return null
  }
  const status = raw.status || 'DRAFT'
  const type = raw.type || raw.planType || 'ANNUAL'
  const projects = (raw.projects || raw.items || []).map(toAuditProject)
  // 后端契约计划字段为 planNo / planYear / projectCount，项目清单需另查 /audit/projects?planId=
  const progress =
    raw.progress === undefined
      ? projects.length
        ? Math.round(projects.reduce((total, item) => total + item.progress, 0) / projects.length)
        : 0
      : num(raw.progress)
  return {
    id: raw.id || raw.planId || '',
    planNo: text(pickFirst(raw.planNo, raw.code, raw.no)),
    name: text(pickFirst(raw.name, raw.title, '审计计划')),
    type,
    typeLabel: raw.typeLabel || raw.planTypeLabel || AUDIT_PLAN_TYPE_LABELS[type] || type,
    year: num(pickFirst(raw.year, raw.planYear)),
    scope: text(raw.scope),
    lead: text(pickFirst(raw.lead, raw.ownerName, raw.owner, raw.leader)),
    team: Array.isArray(raw.team) ? raw.team : String(raw.team || '').split(/[;,，、]/).filter(Boolean),
    startDate: text(raw.startDate),
    endDate: text(raw.endDate),
    status,
    statusLabel: raw.statusLabel || AUDIT_PLAN_STATUS_MAP[status]?.label || status,
    progress,
    findings: num(raw.findings),
    projectCount: num(pickFirst(raw.projectCount, projects.length)),
    approvedAt: text(raw.approvedAt),
    projects
  }
}

export function toAuditPlans(payload) {
  return listOf(payload).map(toAuditPlan)
}

export function toWorkpaper(raw) {
  const status = raw.status || 'DRAFT'
  return {
    id: raw.id || raw.paperId || '',
    // 后端契约为底稿 workpaperNo，且底稿只挂在项目下（projectId）
    paperNo: text(pickFirst(raw.paperNo, raw.workpaperNo, raw.code, raw.no)),
    projectId: text(raw.projectId),
    planNo: text(pickFirst(raw.planNo, raw.auditNo, raw.planCode)),
    title: text(pickFirst(raw.title, raw.name, '审计底稿')),
    procedure: text(pickFirst(raw.procedure, raw.procedureDesc, raw.description)),
    preparer: text(pickFirst(raw.preparer, raw.preparedBy, raw.preparerName, raw.owner)),
    reviewer: text(pickFirst(raw.reviewer, raw.reviewedBy, raw.reviewerName)),
    preparedAt: text(pickFirst(raw.preparedAt, raw.submittedAt, raw.createdAt)),
    status,
    statusLabel: raw.statusLabel || AUDIT_WORKPAPER_STATUS_MAP[status]?.label || status,
    conclusion: text(pickFirst(raw.conclusion, raw.result, raw.remark)),
    // 后端契约无证据数量字段，以抽样数量兜底
    evidenceCount: num(pickFirst(raw.evidenceCount, raw.attachmentCount, raw.sampleSize)),
    sampleSize: num(raw.sampleSize),
    index: text(pickFirst(raw.index, raw.indexNo, raw.ref)),
    reviewedAt: text(raw.reviewedAt)
  }
}

export function toWorkpapers(payload) {
  return listOf(payload).map(toWorkpaper)
}

export function toAuditIssue(raw) {
  const status = raw.status || 'OPEN'
  const severity = raw.severity || raw.level || 'MEDIUM'
  const source = raw.source || 'AUDIT'
  return {
    id: raw.id || raw.issueId || '',
    // 后端契约为问题 findingNo，责任部门/责任人为 responsibleDept / responsiblePerson
    issueNo: text(pickFirst(raw.issueNo, raw.findingNo, raw.code, raw.no)),
    title: text(pickFirst(raw.title, raw.name, '审计问题')),
    source,
    sourceLabel: raw.sourceLabel || AUDIT_SOURCE_LABELS[source] || source,
    severity,
    severityLabel: raw.severityLabel || AUDIT_ISSUE_SEVERITY_MAP[severity]?.label || severity,
    department: text(pickFirst(raw.department, raw.responsibleDept, raw.departmentName)),
    owner: text(pickFirst(raw.owner, raw.responsiblePerson, raw.ownerName, raw.responsible)),
    foundDate: text(pickFirst(raw.foundDate, raw.raisedAt, raw.foundAt)),
    dueDate: text(raw.dueDate),
    status,
    statusLabel: raw.statusLabel || AUDIT_ISSUE_STATUS_MAP[status]?.label || status,
    // 后端契约无整改进度字段，按问题状态折算
    progress: raw.progress === undefined ? AUDIT_ISSUE_PROGRESS[status] ?? 0 : num(raw.progress),
    rectification: text(pickFirst(raw.rectification, raw.action, raw.measure)),
    verifier: text(pickFirst(raw.verifier, raw.verifierName, raw.verifiedBy)),
    linkedPlan: text(pickFirst(raw.linkedPlan, raw.planNo, raw.projectNo)),
    closedAt: text(raw.closedAt)
  }
}

export function toAuditIssues(payload) {
  const page = pageOf(payload)
  const items = (page.items || page.records || []).map(toAuditIssue)
  return {
    items,
    total: num(page.total) || items.length,
    summary: page.summary
      ? {
          open: num(page.summary.open),
          overdue: num(page.summary.overdue),
          closed: num(page.summary.closed)
        }
      : null
  }
}

export function toWhistleCase(raw) {
  const status = raw.status || 'RECEIVED'
  const channel = raw.channel || 'HOTLINE'
  const category = raw.category || 'OTHER'
  const severity = raw.severity || raw.level || 'MEDIUM'
  return {
    id: raw.id || raw.caseId || '',
    // 后端契约举报字段为 reportNo / content / receivedAt / investigationNo
    caseNo: text(pickFirst(raw.caseNo, raw.reportNo, raw.code, raw.no)),
    channel,
    channelLabel: raw.channelLabel || WHISTLE_CHANNEL_LABELS[channel] || channel,
    category,
    categoryLabel: raw.categoryLabel || WHISTLE_CATEGORY_LABELS[category] || category,
    severity,
    severityLabel: raw.severityLabel || AUDIT_ISSUE_SEVERITY_MAP[severity]?.label || severity,
    anonymous: Boolean(raw.anonymous),
    reportedAt: text(pickFirst(raw.reportedAt, raw.receivedAt, raw.createdAt)),
    status,
    statusLabel: raw.statusLabel || WHISTLE_STATUS_MAP[status]?.label || status,
    investigator: text(pickFirst(raw.investigator, raw.investigatorName, raw.leadInvestigator)),
    department: text(pickFirst(raw.department, raw.departmentName)),
    summary: text(pickFirst(raw.summary, raw.content, raw.description)),
    findings: text(pickFirst(raw.findings, raw.conclusion, raw.result)),
    protection: text(pickFirst(raw.protection, raw.protectionMeasure))
  }
}

export function toWhistleCases(payload) {
  return listOf(payload).map(toWhistleCase)
}

/* ---------- 法务与审计动作入参 ---------- */

// 案件阶段推进：POST /legal/cases/{caseId}/stages，body {stage, occurredAt, summary}
export function toCaseStageRequest(body = {}) {
  return {
    stage: toLegalCaseStage(body.stage),
    occurredAt: body.occurredAt || null,
    summary: body.summary || body.comment || null
  }
}

// 案件结案：POST /legal/cases/{caseId}/close，body {result, closedAt, summary}
export function toCloseCaseRequest(body = {}) {
  return {
    result: body.result || null,
    closedAt: body.closedAt || null,
    summary: body.summary || body.comment || null
  }
}

// 咨询工单：POST /legal/consultations，body {subject, category, priority, requesterId, requesterName, departmentName, question, assigneeId, assigneeName}
export function toConsultationRequest(body = {}) {
  return {
    subject: text(body.subject || body.title).trim(),
    question: text(body.question).trim(),
    category: CONSULTATION_CATEGORY_CODES[body.category] || body.category || 'OTHER',
    priority: body.priority || 'MEDIUM',
    requesterId: body.requesterId || null,
    requesterName: body.requesterName || body.requester || null,
    departmentName: body.departmentName || body.department || null,
    assigneeId: body.assigneeId || null,
    assigneeName: body.assigneeName || body.assignee || null
  }
}

// 法律风险：POST /legal/risks，probability/impact 为 LOW/MEDIUM/HIGH 字符串
export function toLegalRiskRequest(body = {}) {
  const probability = Number(body.probability) || 3
  const impact = Number(body.impact) || 3
  const score = probability * impact
  return {
    title: text(body.title).trim(),
    // 后端契约风险分类枚举 CONTRACT/LITIGATION/COMPLIANCE/IP/LABOR/OTHER
    category: LEGAL_RISK_CATEGORY_CODES[body.category] || body.category || 'OTHER',
    level: body.level || (score >= 15 ? 'HIGH' : score >= 6 ? 'MEDIUM' : 'LOW'),
    // 后端契约 probability/impact 为 LOW/MEDIUM/HIGH 字符串
    probability: riskLevelOfScale(probability),
    impact: riskLevelOfScale(impact),
    status: body.status || 'OPEN',
    ownerId: body.ownerId || null,
    ownerName: body.ownerName || body.owner || null,
    departmentName: body.departmentName || body.department || null,
    dueDate: body.dueDate || null,
    mitigation: body.mitigation || null,
    // 后端契约风险来源枚举 CASE/CONTRACT/OTHER
    source: LEGAL_RISK_SOURCE_CODES[body.source] || body.source || 'OTHER',
    // 后端契约关联案件为 relatedCaseId，前端仅有案件编号，无法反查时留空
    relatedCaseId: body.relatedCaseId || null
  }
}

// 费用登记：POST /legal/cases/{caseId}/fees，body {feeType, amount, currency, incurredDate, payee, status, invoiceNo, remark}
export function toLegalFeeRequest(body = {}) {
  const type = body.feeType || body.type || 'OTHER'
  const status = body.status || 'PENDING'
  return {
    // 后端契约费用类型为 AGENCY/SUCCESS/CONSULTING/COURT/PRESERVATION/OTHER，状态为 PENDING/PAID
    feeType: LEGAL_FEE_TYPE_CODES[type] || type,
    amount: Number(body.amount) || 0,
    currency: body.currency || 'CNY',
    incurredDate: body.incurredDate || null,
    payee: text(body.payee).trim(),
    status: LEGAL_FEE_STATUS_CODES[status] || status,
    invoiceNo: body.invoiceNo || null,
    remark: body.remark || null
  }
}

// 整改登记：POST /audit/findings/{findingId}/rectifications，body {action, ownerName, dueDate, remark}
export function toRectificationRequest(body = {}) {
  // 后端契约 required：action 与 dueDate；视图整改对话框只采集进度与措施，期限缺省按 14 天补齐
  const dueDate = body.dueDate || body.deadline || defaultDueDate()
  return {
    action: text(body.action || body.rectification).trim(),
    ownerName: body.ownerName || body.owner || null,
    dueDate,
    remark: body.remark || null
  }
}

function defaultDueDate() {
  const date = new Date()
  date.setDate(date.getDate() + 14)
  return date.toISOString().slice(0, 10)
}

// 整改提交：POST /audit/rectifications/{rectificationId}/submit，body {evidence}
export function toRectificationSubmitRequest(body = {}) {
  return { evidence: body.evidence || body.rectification || null }
}

// 发起调查：POST /audit/reports/{reportId}/investigate，body {leadInvestigator, teamMembers, startDate}
export function toInvestigationRequest(body = {}) {
  return {
    leadInvestigator: body.leadInvestigator || body.investigator || null,
    teamMembers: body.teamMembers || null,
    startDate: body.startDate || null
  }
}

// 审计计划目标状态 → 后端契约状态（后端无 REVIEW，结项用 COMPLETED）
export function toAuditPlanStatus(status) {
  return AUDIT_PLAN_STATUS_BACKEND[status] || status
}
