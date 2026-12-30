// 本地 mock 传输层：与 /api/grc/** 的请求/响应结构同形
// 通过 VITE_GRC_MOCK、?grcMock=、localStorage fl.grc.mock 或界面开关显式切换
import { createSeed } from './data'
import { daysUntil, today } from '../format'

const LEGAL_STAGE_LABELS = {
  INTAKE: '立案受理',
  EVIDENCE: '证据准备',
  FIRST_HEARING: '一审开庭',
  JUDGMENT: '判决裁决',
  ENFORCEMENT: '执行阶段',
  CLOSED: '已结案'
}

// 后端契约阶段（FILED/TRIAL）与演示数据阶段（INTAKE/EVIDENCE）互转
const MOCK_STAGE_OF = { FILED: 'INTAKE', TRIAL: 'EVIDENCE' }
// 演示数据的项目状态 → 后端契约项目状态（PLANNED/IN_PROGRESS/FIELDWORK/REPORTING/CLOSED）
const PROJECT_STATUS_BACKEND = {
  DRAFT: 'PLANNED',
  IN_PROGRESS: 'IN_PROGRESS',
  REVIEW: 'REPORTING',
  CLOSED: 'CLOSED'
}

const delay = ms => new Promise(resolve => setTimeout(resolve, ms))

function fail(status, code, message) {
  const error = new Error(message)
  error.status = status
  error.code = code
  return error
}

function splitPath(path) {
  const [rawPath, rawQuery = ''] = path.split('?')
  const query = {}
  new URLSearchParams(rawQuery).forEach((value, key) => {
    if (value !== '') {
      query[key] = value
    }
  })
  return { pathname: rawPath.replace(/\/+$/, ''), query }
}

function clone(value) {
  return JSON.parse(JSON.stringify(value))
}

function round2(value) {
  return Math.round((Number(value) || 0) * 100) / 100
}

function sum(items, pick) {
  return round2(items.reduce((total, item) => total + (Number(pick(item)) || 0), 0))
}

function nextId(prefix) {
  return `${prefix}_${Date.now().toString(36)}${Math.floor(Math.random() * 1000)}`
}

function nowText() {
  return new Date().toISOString().slice(0, 19)
}

function requireText(value, message) {
  if (!String(value || '').trim()) {
    throw fail(400, 'FL400400', message)
  }
  return String(value).trim()
}

export function createMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 120
  const state = clone(seed)

  function requireContract(id) {
    const contract = state.contracts.find(item => item.id === id)
    if (!contract) {
      throw fail(404, 'FL400404', '合同不存在或已删除')
    }
    return contract
  }

  function partyNameOf(id) {
    return state.parties.find(item => item.id === id)?.name || ''
  }

  function templateNameOf(id) {
    return state.templates.find(item => item.id === id)?.name || ''
  }

  function appendTimeline(contract, entry) {
    contract.timeline = [
      {
        id: nextId('tl'),
        at: entry.at || nowText(),
        type: entry.type,
        title: entry.title,
        operator: entry.operator || '合同管理员',
        detail: entry.detail || ''
      },
      ...(contract.timeline || [])
    ]
    contract.updatedAt = nowText()
  }

  function decorate(contract) {
    contract.counterpartyName = partyNameOf(contract.counterpartyId) || contract.counterpartyName || ''
    contract.templateName = contract.templateId
      ? templateNameOf(contract.templateId) || contract.templateName || ''
      : contract.templateName || ''
    if (contract.clauseIds?.length) {
      contract.clauses = contract.clauseIds
        .map(id => state.clauses.find(item => item.id === id))
        .filter(Boolean)
        .map(item => ({ ...item }))
    }
    return contract
  }

  function isExpiring(contract, windowDays = 30) {
    if (contract.status !== 'ACTIVE') {
      return false
    }
    const days = daysUntil(contract.expireDate)
    return days !== null && days >= 0 && days <= windowDays
  }

  function overview() {
    const active = state.contracts.filter(item => item.status === 'ACTIVE')
    const managed = state.contracts.filter(item => !['DRAFT', 'REJECTED'].includes(item.status))
    const count = state.contracts.length
    const byType = ['SALES', 'PURCHASE', 'SERVICE', 'LEASE', 'FRAMEWORK', 'NDA'].map(type => {
      const items = state.contracts.filter(item => item.type === type)
      return {
        type,
        count: items.length,
        amount: sum(items, item => item.amount),
        ratio: count ? items.length / count : 0
      }
    }).filter(item => item.count > 0)
    const byStatus = [
      'DRAFT',
      'PENDING_APPROVAL',
      'APPROVED',
      'ACTIVE',
      'EXPIRED',
      'TERMINATED',
      'ARCHIVED',
      'REJECTED'
    ].map(status => {
      const items = state.contracts.filter(item => item.status === status)
      return {
        status,
        count: items.length,
        ratio: count ? items.length / count : 0
      }
    })

    const activities = []
    state.contracts.forEach(contract => {
      ;(contract.timeline || []).forEach(item => {
        activities.push({
          id: item.id,
          contractId: contract.id,
          contractNo: contract.contractNo,
          contractName: contract.name,
          at: item.at,
          type: item.type,
          title: item.title,
          operator: item.operator,
          detail: item.detail
        })
      })
    })
    activities.sort((a, b) => String(b.at).localeCompare(String(a.at)))

    return {
      totals: {
        count,
        activeCount: active.length,
        pendingApprovalCount: state.contracts.filter(item => item.status === 'PENDING_APPROVAL').length,
        expiringCount: active.filter(item => isExpiring(item)).length,
        amount: sum(managed, item => item.amount),
        signPendingCount: state.contracts.filter(item => item.status === 'APPROVED').length,
        archivedCount: state.contracts.filter(item => item.status === 'ARCHIVED').length
      },
      byType,
      byStatus,
      expiringContracts: active
        .filter(item => {
          const days = daysUntil(item.expireDate)
          return days !== null && days >= 0 && days <= 30
        })
        .sort((a, b) => String(a.expireDate).localeCompare(String(b.expireDate)))
        .slice(0, 6)
        .map(item => ({
          contractId: item.id,
          contractNo: item.contractNo,
          name: item.name,
          counterpartyName: item.counterpartyName,
          owner: item.owner,
          amount: item.amount,
          expireDate: item.expireDate,
          daysRemaining: daysUntil(item.expireDate),
          status: item.status
        })),
      recentActivities: activities.slice(0, 8)
    }
  }

  function listContracts(query) {
    const keyword = (query.keyword || '').trim().toLowerCase()
    let items = state.contracts.slice()
    if (query.type && query.type !== 'ALL') {
      items = items.filter(item => item.type === query.type)
    }
    if (query.status && query.status !== 'ALL') {
      items = items.filter(item => item.status === query.status)
    }
    if (query.counterpartyId) {
      items = items.filter(item => item.counterpartyId === query.counterpartyId)
    }
    if (query.owner) {
      const owner = String(query.owner).toLowerCase()
      items = items.filter(item => String(item.owner).toLowerCase().includes(owner))
    }
    if (query.expireFrom) {
      items = items.filter(item => String(item.expireDate) >= query.expireFrom)
    }
    if (query.expireTo) {
      items = items.filter(item => String(item.expireDate) <= query.expireTo)
    }
    if (keyword) {
      items = items.filter(item =>
        [item.contractNo, item.name, item.counterpartyName, item.owner, item.department]
          .join(' ')
          .toLowerCase()
          .includes(keyword)
      )
    }
    items.sort((a, b) => String(b.updatedAt || b.createdAt).localeCompare(String(a.updatedAt || a.createdAt)))
    const page = Math.max(1, Number(query.page) || 1)
    const size = Math.max(1, Number(query.size) || 10)
    const start = (page - 1) * size
    return {
      items: clone(items.slice(start, start + size)).map(decorate),
      total: items.length,
      page,
      size,
      summary: {
        count: items.length,
        amount: sum(items, item => item.amount)
      }
    }
  }

  function createContract(payload) {
    const name = requireText(payload.name, '请输入合同名称')
    if (!payload.counterpartyId) {
      throw fail(400, 'FL400400', '请选择相对方')
    }
    if (!payload.owner) {
      throw fail(400, 'FL400400', '请选择合同负责人')
    }
    const amount = Number(payload.amount)
    if (!Number.isFinite(amount) || amount < 0) {
      throw fail(400, 'FL400400', '请输入有效的合同金额')
    }
    if (!payload.effectiveDate || !payload.expireDate) {
      throw fail(400, 'FL400400', '请选择生效日期与到期日期')
    }
    if (String(payload.expireDate) <= String(payload.effectiveDate)) {
      throw fail(400, 'FL400400', '到期日期必须晚于生效日期')
    }
    const year = payload.effectiveDate.slice(0, 4)
    const seq = String(state.contracts.length + 1).padStart(3, '0')
    const raw = {
      id: nextId('ctr'),
      contractNo: payload.contractNo || `CR-${year}-${seq}`,
      name,
      type: payload.type || 'SALES',
      status: 'DRAFT',
      owner: payload.owner,
      department: payload.department || '',
      counterpartyId: payload.counterpartyId,
      counterpartyName: partyNameOf(payload.counterpartyId),
      amount,
      currency: 'CNY',
      signDate: '',
      effectiveDate: payload.effectiveDate,
      expireDate: payload.expireDate,
      autoRenew: Boolean(payload.autoRenew),
      templateId: payload.templateId || '',
      templateName: templateNameOf(payload.templateId),
      clauseIds: payload.clauseIds || [],
      clauses: [],
      attachments: [
        {
          id: nextId('att'),
          name: `${payload.contractNo || `CR-${year}-${seq}`}-合同正文.pdf`,
          size: '1.1 MB',
          type: 'pdf',
          uploadedAt: nowText(),
          placeholder: true
        }
      ],
      approvals: [],
      signatures: [],
      milestones: [
        {
          id: nextId('ms'),
          name: '合同签署与生效',
          plannedDate: payload.effectiveDate,
          actualDate: '',
          status: 'PENDING',
          owner: payload.owner,
          amount: 0,
          remark: '等待审批与签署'
        },
        {
          id: nextId('ms'),
          name: '中期履约检查',
          plannedDate: payload.expireDate,
          actualDate: '',
          status: 'PENDING',
          owner: payload.owner,
          amount: 0,
          remark: ''
        }
      ],
      timeline: [],
      changes: [],
      createdAt: today(),
      updatedAt: nowText(),
      remark: payload.remark || ''
    }
    decorate(raw)
    appendTimeline(raw, {
      at: nowText(),
      type: 'CREATE',
      title: '合同起草',
      operator: payload.owner,
      detail: `相对方 ${raw.counterpartyName}，合同金额 ${amount} 元`
    })
    state.contracts.unshift(raw)
    return clone(raw)
  }

  function updateContract(id, payload) {
    const contract = requireContract(id)
    if (!['DRAFT', 'REJECTED'].includes(contract.status)) {
      throw fail(409, 'FL400409', '仅草稿或已驳回合同可编辑')
    }
    if (payload.name !== undefined) {
      contract.name = requireText(payload.name, '请输入合同名称')
    }
    if (payload.type) {
      contract.type = payload.type
    }
    if (payload.counterpartyId) {
      contract.counterpartyId = payload.counterpartyId
    }
    if (payload.amount !== undefined) {
      contract.amount = Number(payload.amount) || 0
    }
    if (payload.owner) {
      contract.owner = payload.owner
    }
    if (payload.department !== undefined) {
      contract.department = payload.department
    }
    if (payload.effectiveDate) {
      contract.effectiveDate = payload.effectiveDate
    }
    if (payload.expireDate) {
      contract.expireDate = payload.expireDate
    }
    if (String(contract.expireDate) <= String(contract.effectiveDate)) {
      throw fail(400, 'FL400400', '到期日期必须晚于生效日期')
    }
    if (payload.signDate !== undefined) {
      contract.signDate = payload.signDate
    }
    if (payload.autoRenew !== undefined) {
      contract.autoRenew = Boolean(payload.autoRenew)
    }
    if (payload.templateId !== undefined) {
      contract.templateId = payload.templateId
    }
    if (payload.clauseIds) {
      contract.clauseIds = payload.clauseIds
    }
    if (payload.remark !== undefined) {
      contract.remark = payload.remark
    }
    if (contract.status === 'REJECTED') {
      contract.status = 'DRAFT'
    }
    decorate(contract)
    appendTimeline(contract, {
      type: 'CHANGE',
      title: '合同信息更新',
      operator: contract.owner,
      detail: '更新合同基本信息与条款'
    })
    return clone(contract)
  }

  function submitContract(id, payload) {
    const contract = requireContract(id)
    if (!['DRAFT', 'REJECTED'].includes(contract.status)) {
      throw fail(409, 'FL400409', '仅草稿或已驳回合同可提交审批')
    }
    contract.status = 'PENDING_APPROVAL'
    contract.approvals = [
      {
        id: nextId('ap'),
        node: '商务初审',
        approver: '陈涛',
        status: 'APPROVED',
        comment: payload.comment || '商务条款与报价符合授权。',
        at: nowText()
      },
      { id: nextId('ap'), node: '法务会签', approver: '王敏', status: 'PENDING', comment: '', at: '' },
      { id: nextId('ap'), node: '财务会签', approver: '李思', status: 'PENDING', comment: '', at: '' }
    ]
    appendTimeline(contract, {
      type: 'SUBMIT',
      title: '提交审批',
      operator: contract.owner,
      detail: payload.comment || '提交法务与财务会签'
    })
    return clone(contract)
  }

  function approveContract(id, payload) {
    const contract = requireContract(id)
    if (contract.status !== 'PENDING_APPROVAL') {
      throw fail(409, 'FL400409', '仅待审批合同可审批')
    }
    const approved = payload.decision !== 'REJECT'
    contract.approvals = (contract.approvals || []).map(item =>
      item.status === 'PENDING'
        ? {
            ...item,
            status: approved ? 'APPROVED' : 'REJECTED',
            comment: payload.comment || (approved ? '同意。' : '条款需修订后重新提交。'),
            at: nowText()
          }
        : item
    )
    contract.status = approved ? 'APPROVED' : 'REJECTED'
    appendTimeline(contract, {
      type: approved ? 'APPROVE' : 'REJECT',
      title: approved ? '审批通过' : '审批驳回',
      operator: '王敏',
      detail: payload.comment || (approved ? '同意合同条款与金额' : '请修订后重新提交')
    })
    return clone(contract)
  }

  function signContract(id, payload) {
    const contract = requireContract(id)
    if (contract.status !== 'APPROVED') {
      throw fail(409, 'FL400409', '仅待签署合同可签署')
    }
    const signer = requireText(payload.signer, '请填写我方签署人')
    const date = payload.date || today()
    contract.status = 'ACTIVE'
    contract.signDate = date
    contract.signatures = [
      {
        id: nextId('sg'),
        party: '丰麟云创科技有限公司',
        signer,
        method: payload.method || 'ESIGN',
        status: 'SIGNED',
        signedAt: `${date}T10:00:00`
      },
      {
        id: nextId('sg'),
        party: partyNameOf(contract.counterpartyId),
        signer: state.parties.find(item => item.id === contract.counterpartyId)?.contact || '相对方签署人',
        method: payload.method || 'ESIGN',
        status: 'SIGNED',
        signedAt: `${date}T11:30:00`
      }
    ]
    appendTimeline(contract, {
      at: `${date}T11:30:00`,
      type: 'SIGN',
      title: '双方签署完成',
      operator: signer,
      detail: payload.remark || '电子签章完成，合同进入执行中'
    })
    return clone(contract)
  }

  function changeContract(id, payload) {
    const contract = requireContract(id)
    if (contract.status !== 'ACTIVE') {
      throw fail(409, 'FL400409', '仅执行中的合同可变更')
    }
    const summary = requireText(payload.summary, '请填写变更说明')
    const oldAmount = contract.amount
    const oldExpire = contract.expireDate
    if (payload.amount !== null && payload.amount !== undefined) {
      contract.amount = Number(payload.amount) || 0
    }
    if (payload.expireDate) {
      contract.expireDate = payload.expireDate
    }
    contract.changes = [
      {
        id: nextId('chg'),
        type: 'CHANGE',
        summary,
        oldAmount,
        newAmount: contract.amount,
        oldExpireDate: oldExpire,
        newExpireDate: contract.expireDate,
        operator: '合同管理员',
        at: nowText(),
        remark: payload.remark || ''
      },
      ...(contract.changes || [])
    ]
    appendTimeline(contract, {
      type: 'CHANGE',
      title: '合同变更',
      operator: '合同管理员',
      detail: summary
    })
    return clone(contract)
  }

  function renewContract(id, payload) {
    const contract = requireContract(id)
    if (!['ACTIVE', 'EXPIRED'].includes(contract.status)) {
      throw fail(409, 'FL400409', '仅执行中或已到期合同可续签')
    }
    const expireDate = requireText(payload.expireDate, '请选择续签后的到期日期')
    if (expireDate <= contract.expireDate) {
      throw fail(400, 'FL400400', '续签到期日期必须晚于当前到期日期')
    }
    const oldExpire = contract.expireDate
    const oldAmount = contract.amount
    contract.status = 'ACTIVE'
    contract.expireDate = expireDate
    if (payload.amount !== null && payload.amount !== undefined) {
      contract.amount = Number(payload.amount) || 0
    }
    contract.changes = [
      {
        id: nextId('chg'),
        type: 'RENEW',
        summary: payload.remark || '合同续签',
        oldAmount,
        newAmount: contract.amount,
        oldExpireDate: oldExpire,
        newExpireDate: expireDate,
        operator: '合同管理员',
        at: nowText(),
        remark: payload.remark || ''
      },
      ...(contract.changes || [])
    ]
    appendTimeline(contract, {
      type: 'RENEW',
      title: '合同续签',
      operator: '合同管理员',
      detail: `到期日由 ${oldExpire} 延长至 ${expireDate}`
    })
    return clone(contract)
  }

  function terminateContract(id, payload) {
    const contract = requireContract(id)
    if (!['ACTIVE', 'APPROVED'].includes(contract.status)) {
      throw fail(409, 'FL400409', '仅执行中或待签署合同可终止')
    }
    const reason = requireText(payload.reason, '请填写终止原因')
    const date = payload.terminateDate || today()
    contract.status = 'TERMINATED'
    contract.terminateDate = date
    contract.terminateReason = reason
    contract.changes = [
      {
        id: nextId('chg'),
        type: 'TERMINATE',
        summary: '合同提前终止',
        oldAmount: contract.amount,
        newAmount: contract.amount,
        oldExpireDate: contract.expireDate,
        newExpireDate: date,
        operator: '合同管理员',
        at: `${date}T17:00:00`,
        remark: reason
      },
      ...(contract.changes || [])
    ]
    appendTimeline(contract, {
      at: `${date}T17:00:00`,
      type: 'TERMINATE',
      title: '合同终止',
      operator: '合同管理员',
      detail: reason
    })
    return clone(contract)
  }

  function archiveContract(id, payload) {
    const contract = requireContract(id)
    if (!['EXPIRED', 'TERMINATED'].includes(contract.status)) {
      throw fail(409, 'FL400409', '仅已到期或已终止合同可归档')
    }
    contract.status = 'ARCHIVED'
    contract.archivedAt = today()
    appendTimeline(contract, {
      type: 'ARCHIVE',
      title: '合同归档',
      operator: '合同管理员',
      detail: payload.remark || '合同正文、签署与履约材料归档留存'
    })
    return clone(contract)
  }

  function listReminders(days = 30) {
    const windowDays = Math.max(1, Number(days) || 30)
    const items = state.contracts
      .filter(item => ['ACTIVE', 'EXPIRED'].includes(item.status))
      .map(item => ({
        contractId: item.id,
        contractNo: item.contractNo,
        name: item.name,
        counterpartyName: item.counterpartyName,
        owner: item.owner,
        amount: item.amount,
        expireDate: item.expireDate,
        daysRemaining: daysUntil(item.expireDate),
        status: item.status
      }))
      .filter(item => {
        if (item.daysRemaining === null) {
          return false
        }
        if (item.status === 'EXPIRED') {
          return item.daysRemaining >= -30
        }
        return item.daysRemaining >= 0 && item.daysRemaining <= windowDays
      })
      .sort((a, b) => a.daysRemaining - b.daysRemaining)
    return { items: clone(items), total: items.length, days: windowDays }
  }

  function saveClause(payload) {
    const title = requireText(payload.title, '请输入条款标题')
    const content = requireText(payload.content, '请输入条款内容')
    const clause = {
      id: payload.id || nextId('cl'),
      code: payload.code || `CL-${String(state.clauses.length + 1).padStart(3, '0')}`,
      title,
      category: payload.category || '通用条款',
      risk: payload.risk || 'LOW',
      required: Boolean(payload.required),
      usageCount: Number(payload.usageCount) || 0,
      content
    }
    const index = state.clauses.findIndex(item => item.id === clause.id)
    if (index >= 0) {
      state.clauses[index] = clause
    } else {
      state.clauses.push(clause)
    }
    return clone(clause)
  }

  function saveParty(payload) {
    const name = requireText(payload.name, '请输入相对方名称')
    const party = {
      id: payload.id || nextId('cp'),
      code: payload.code || `CP-${String(state.parties.length + 1).padStart(4, '0')}`,
      name,
      shortName: payload.shortName || '',
      type: payload.type || 'CUSTOMER',
      creditCode: payload.creditCode || '',
      contact: payload.contact || '',
      phone: payload.phone || '',
      email: payload.email || '',
      address: payload.address || '',
      status: payload.status || 'ACTIVE',
      level: payload.level || 'A',
      contractCount: Number(payload.contractCount) || 0,
      totalAmount: Number(payload.totalAmount) || 0,
      lastContractAt: payload.lastContractAt || '',
      remark: payload.remark || ''
    }
    const index = state.parties.findIndex(item => item.id === party.id)
    if (index >= 0) {
      state.parties[index] = party
    } else {
      state.parties.push(party)
    }
    return clone(party)
  }

  function filterList(items, query, fields) {
    const keyword = String(query.keyword || '').trim().toLowerCase()
    let list = items.slice()
    if (query.status && query.status !== 'ALL') {
      list = list.filter(item => item.status === query.status)
    }
    if (query.stage && query.stage !== 'ALL') {
      list = list.filter(item => item.stage === query.stage)
    }
    if (query.type && query.type !== 'ALL') {
      list = list.filter(item => item.type === query.type)
    }
    if (query.department && query.department !== 'ALL') {
      list = list.filter(item => item.department === query.department)
    }
    if (keyword) {
      list = list.filter(item =>
        fields
          .map(field => item[field])
          .join(' ')
          .toLowerCase()
          .includes(keyword)
      )
    }
    return list
  }

  function requireLegalCase(id) {
    const record = state.legalCases.find(item => item.id === id)
    if (!record) {
      throw fail(404, 'FL400404', '案件不存在或已删除')
    }
    return record
  }

  function advanceLegalCase(id, payload) {
    const record = requireLegalCase(id)
    const stages = ['INTAKE', 'EVIDENCE', 'FIRST_HEARING', 'JUDGMENT', 'ENFORCEMENT', 'CLOSED']
    const current = stages.indexOf(record.stage)
    const target = payload.stage || stages[Math.min(current + 1, stages.length - 1)]
    if (!stages.includes(target)) {
      throw fail(400, 'FL400400', '无效的案件阶段')
    }
    if (stages.indexOf(target) <= current) {
      throw fail(409, 'FL400409', '案件阶段只能向前推进')
    }
    if (target === record.stage) {
      throw fail(409, 'FL400409', '案件已处于最终阶段')
    }
    record.stage = target
    record.updatedAt = nowText()
    record.timeline = [
      {
        id: nextId('lt'),
        at: nowText(),
        type: target,
        title: `阶段推进至${LEGAL_STAGE_LABELS[target] || target}`,
        operator: payload.operator || '王敏',
        detail: payload.comment || '案件阶段推进'
      },
      ...(record.timeline || [])
    ]
    return clone(record)
  }

  function createConsultation(payload) {
    const title = requireText(payload.title, '请填写咨询标题')
    const question = requireText(payload.question, '请填写咨询问题')
    const item = {
      id: nextId('cs'),
      ticketNo: `LQ-${new Date().getFullYear()}-${String(state.consultations.length + 35).padStart(4, '0')}`,
      title,
      department: payload.department || '法务部',
      requester: payload.requester || '当前用户',
      category: payload.category || '合同审查',
      priority: payload.priority || 'MEDIUM',
      status: 'OPEN',
      assignee: '',
      question,
      answer: '',
      createdAt: today(),
      dueDate: payload.dueDate || '',
      answeredAt: ''
    }
    state.consultations.unshift(item)
    return clone(item)
  }

  function createLegalRisk(payload) {
    const title = requireText(payload.title, '请填写风险标题')
    const probability = Math.min(5, Math.max(1, Number(payload.probability) || 1))
    const impact = Math.min(5, Math.max(1, Number(payload.impact) || 1))
    const score = probability * impact
    const level = score >= 20 ? 'CRITICAL' : score >= 12 ? 'HIGH' : score >= 6 ? 'MEDIUM' : 'LOW'
    const item = {
      id: nextId('lr'),
      riskNo: `LR-${new Date().getFullYear()}-${String(state.legalRisks.length + 1).padStart(3, '0')}`,
      title,
      category: payload.category || '合同履约',
      source: payload.source || '人工登记',
      department: payload.department || '法务部',
      probability,
      impact,
      score,
      level,
      trend: 'FLAT',
      status: 'OPEN',
      owner: payload.owner || '王敏',
      identifiedDate: today(),
      dueDate: payload.dueDate || '',
      mitigation: payload.mitigation || '',
      linkedCaseNo: payload.linkedCaseNo || ''
    }
    state.legalRisks.unshift(item)
    return clone(item)
  }

  function createLegalFee(payload) {
    const amount = Number(payload.amount)
    if (!Number.isFinite(amount) || amount <= 0) {
      throw fail(400, 'FL400400', '请输入有效的费用金额')
    }
    const item = {
      id: nextId('lf'),
      feeNo: `LF-${new Date().getFullYear()}-${String(state.legalFees.length + 18).padStart(4, '0')}`,
      caseNo: payload.caseNo || '',
      type: payload.type || 'OTHER',
      payee: requireText(payload.payee, '请填写收款方'),
      amount,
      currency: 'CNY',
      status: 'PLANNED',
      invoiceNo: '',
      incurredDate: payload.incurredDate || today(),
      applicant: payload.applicant || '当前用户',
      remark: payload.remark || ''
    }
    state.legalFees.unshift(item)
    return clone(item)
  }

  function requireAuditPlan(id) {
    const plan = state.auditPlans.find(item => item.id === id || item.planNo === id)
    if (!plan) {
      throw fail(404, 'FL400404', '审计计划不存在')
    }
    return plan
  }

  function advanceAuditPlan(id, payload) {
    const plan = requireAuditPlan(id)
    const flow = ['DRAFT', 'APPROVED', 'IN_PROGRESS', 'REVIEW', 'CLOSED']
    const current = flow.indexOf(plan.status)
    const target = payload.status || flow[Math.min(current + 1, flow.length - 1)]
    if (!flow.includes(target) || flow.indexOf(target) <= current) {
      throw fail(409, 'FL400409', '审计计划状态只能按流程推进')
    }
    plan.status = target
    if (target === 'CLOSED') {
      plan.progress = 100
    }
    plan.updatedAt = nowText()
    return clone(plan)
  }

  function rectifyAuditIssue(id, payload) {
    const issue = state.auditIssues.find(item => item.id === id)
    if (!issue) {
      throw fail(404, 'FL400404', '审计问题不存在')
    }
    if (issue.status === 'CLOSED') {
      throw fail(409, 'FL400409', '问题已关闭')
    }
    const progress = Math.min(100, Math.max(0, Number(payload.progress ?? issue.progress) || 0))
    issue.progress = progress
    if (payload.rectification) {
      issue.rectification = payload.rectification
    }
    issue.status = progress >= 100 ? 'PENDING_VERIFY' : 'RECTIFYING'
    issue.updatedAt = nowText()
    return clone(issue)
  }

  function advanceWhistle(id, payload) {
    const record = state.whistleCases.find(item => item.id === id)
    if (!record) {
      throw fail(404, 'FL400404', '举报案件不存在')
    }
    const flow = ['RECEIVED', 'INVESTIGATING', 'REVIEW', 'CLOSED']
    const current = flow.indexOf(record.status)
    if (!flow.includes(payload.status) || flow.indexOf(payload.status) <= current) {
      throw fail(409, 'FL400409', '举报调查状态只能按流程推进')
    }
    record.status = payload.status
    if (payload.findings) {
      record.findings = payload.findings
    }
    record.updatedAt = nowText()
    return clone(record)
  }

  /* ---------- 真实契约投影：演示数据按后端 /api/grc/** 的结构返回 ---------- */

  const rectifications = []
  const investigations = []

  // 演示数据中处于调查中的举报补一份未结案调查记录，便于演示「调查结案」
  state.whistleCases
    .filter(item => ['INVESTIGATING', 'REVIEW'].includes(item.status))
    .forEach((item, index) => {
      investigations.push({
        id: `iv_seed_${index + 1}`,
        reportId: item.id,
        reportNo: item.caseNo,
        investigationNo: `IV-2026-${String(index + 1).padStart(4, '0')}`,
        leadInvestigator: item.investigator || '调查组',
        teamMembers: '',
        startDate: item.reportedAt,
        conclusion: '',
        status: 'ONGOING',
        statusLabel: '调查中',
        closedAt: ''
      })
    })

  function caseStages(record) {
    return (record.timeline || []).map((item, index) => ({
      id: item.id || `st_${index}`,
      caseId: record.id,
      stage: item.type,
      stageLabel: LEGAL_STAGE_LABELS[item.type] || item.type,
      occurredAt: item.at,
      operator: item.operator,
      summary: item.detail
    }))
  }

  function caseFees(record) {
    return state.legalFees.filter(item => item.caseNo === record.caseNo)
  }

  function projectRecords(plan) {
    return (plan.projects || []).map((project, index) => ({
      id: `${plan.id}_p${index + 1}`,
      projectNo: project.code,
      planId: plan.id,
      planNo: plan.planNo,
      name: project.name,
      objective: project.scope,
      riskLevel: 'MEDIUM',
      startDate: project.startDate,
      endDate: project.endDate,
      leadAuditor: project.lead,
      departmentName: '',
      status: PROJECT_STATUS_BACKEND[project.status] || project.status,
      progress: project.progress,
      workpaperCount: 0,
      findingCount: 0,
      openFindingCount: 0
    }))
  }

  function allProjectRecords(query = {}) {
    const plans = query.planId
      ? state.auditPlans.filter(item => item.id === query.planId)
      : state.auditPlans
    return plans.flatMap(plan => projectRecords(plan))
  }

  function findProject(projectId) {
    for (const plan of state.auditPlans) {
      const index = (plan.projects || []).findIndex(
        (project, position) => `${plan.id}_p${position + 1}` === projectId
      )
      if (index >= 0) {
        return { plan, index, project: plan.projects[index] }
      }
    }
    return null
  }

  function requireProject(projectId) {
    const found = findProject(projectId)
    if (!found) {
      throw fail(404, 'FL400404', '审计项目不存在')
    }
    return found
  }

  function projectWorkpapers(projectId) {
    const found = requireProject(projectId)
    const siblings = (found.plan.projects || []).length || 1
    return state.workpapers
      .filter(item => item.planNo === found.plan.planNo)
      .filter((item, index) => index % siblings === found.index)
      .map(item => ({
        id: item.id,
        projectId,
        workpaperNo: item.paperNo,
        title: item.title,
        procedureDesc: item.procedure,
        sampleSize: item.evidenceCount,
        conclusion: item.conclusion,
        status: item.status,
        preparedBy: item.preparer,
        reviewedBy: item.reviewer,
        submittedAt: item.preparedAt,
        reviewedAt: ''
      }))
  }

  function controlProcesses() {
    const groups = new Map()
    state.auditControls.forEach(control => {
      const name = control.process || '未分类流程'
      if (!groups.has(name)) {
        groups.set(name, [])
      }
      groups.get(name).push(control)
    })
    return [...groups.entries()].map(([name, controls], index) => {
      const id = `proc_${index + 1}`
      const controlPoints = controls.map(item => ({
        id: item.id,
        processId: id,
        code: item.controlNo,
        name: item.name,
        controlType: item.type,
        frequency: item.frequency,
        keyControl: item.keyControl,
        testMethod: item.objective,
        ownerName: item.owner,
        status: item.status
      }))
      return {
        id,
        code: `PROC-${String(index + 1).padStart(2, '0')}`,
        name,
        domain: 'OTHER',
        ownerName: '',
        departmentName: '',
        status: 'ACTIVE',
        description: controls[0]?.objective || '',
        keyControlCount: controlPoints.filter(item => item.keyControl).length,
        controlPoints
      }
    })
  }

  async function handle(path, { method = 'GET', body } = {}) {
    const { pathname, query } = splitPath(path)
    const verb = method.toUpperCase()
    const payload = body || {}

    if (latency) {
      await delay(latency)
    }

    if (pathname === '/api/grc/meta/options' && verb === 'GET') {
      return {
        currentPeriod: state.meta.currentPeriod,
        types: [
          { code: 'SALES', name: '销售合同' },
          { code: 'PURCHASE', name: '采购合同' },
          { code: 'SERVICE', name: '服务合同' },
          { code: 'LEASE', name: '租赁合同' },
          { code: 'FRAMEWORK', name: '框架协议' },
          { code: 'NDA', name: '保密协议' }
        ],
        statuses: [
          { code: 'DRAFT', name: '草稿' },
          { code: 'PENDING_APPROVAL', name: '待审批' },
          { code: 'APPROVED', name: '待签署' },
          { code: 'ACTIVE', name: '执行中' },
          { code: 'EXPIRED', name: '已到期' },
          { code: 'TERMINATED', name: '已终止' },
          { code: 'ARCHIVED', name: '已归档' },
          { code: 'REJECTED', name: '已驳回' }
        ],
        departments: clone(state.meta.departments),
        owners: clone(state.meta.owners),
        parties: clone(state.parties),
        templates: clone(state.templates),
        clauses: clone(state.clauses),
        counts: {
          contracts: state.contracts.length,
          templates: state.templates.length,
          clauses: state.clauses.length,
          parties: state.parties.length
        }
      }
    }

    if (pathname === '/api/grc/overview' && verb === 'GET') {
      return overview()
    }

    if (pathname === '/api/grc/contracts' && verb === 'GET') {
      return listContracts(query)
    }

    if (pathname === '/api/grc/contracts' && verb === 'POST') {
      return createContract(payload)
    }

    const contractMatch = pathname.match(/^\/api\/grc\/contracts\/([^/]+)$/)
    if (contractMatch && verb === 'GET') {
      const contract = requireContract(contractMatch[1])
      return { contract: clone(decorate(contract)), timeline: clone(contract.timeline || []) }
    }
    if (contractMatch && verb === 'PUT') {
      return updateContract(contractMatch[1], payload)
    }

    const actionMatch = pathname.match(/^\/api\/grc\/contracts\/([^/]+)\/(submit|approve|sign|change|renew|terminate|archive)$/)
    if (actionMatch && verb === 'POST') {
      const [, id, action] = actionMatch
      switch (action) {
        case 'submit':
          return submitContract(id, payload)
        case 'approve':
          return approveContract(id, payload)
        case 'sign':
          return signContract(id, payload)
        case 'change':
          return changeContract(id, payload)
        case 'renew':
          return renewContract(id, payload)
        case 'terminate':
          return terminateContract(id, payload)
        default:
          return archiveContract(id, payload)
      }
    }

    if (pathname === '/api/grc/templates' && verb === 'GET') {
      return {
        items: clone(
          state.templates.map(item => ({
            ...item,
            clauseCount: item.clauseIds?.length || 0
          }))
        ),
        total: state.templates.length
      }
    }

    if (pathname === '/api/grc/clauses' && verb === 'GET') {
      return { items: clone(state.clauses), total: state.clauses.length }
    }

    if (pathname === '/api/grc/clauses' && verb === 'POST') {
      return saveClause(payload)
    }

    if (pathname === '/api/grc/counterparties' && verb === 'GET') {
      const items = state.parties.map(party => {
        const related = state.contracts.filter(item => item.counterpartyId === party.id)
        return {
          ...party,
          contractCount: related.length,
          activeContractCount: related.filter(item => item.status === 'ACTIVE').length,
          totalAmount: sum(related, item => item.amount)
        }
      })
      return { items: clone(items), total: items.length }
    }

    if (pathname === '/api/grc/counterparties' && verb === 'POST') {
      return saveParty(payload)
    }

    if (pathname === '/api/grc/reminders' && verb === 'GET') {
      return listReminders(query.days)
    }

    // ---------- 法务与诉讼（历史演示路径；真实模式已对齐后端契约路径） ----------
    if (pathname === '/api/grc/legal/cases' && verb === 'GET') {
      const items = filterList(state.legalCases, query, ['caseNo', 'title', 'counterparty', 'court', 'owner'])
      return { items: clone(items), total: items.length }
    }

    const legalCaseMatch = pathname.match(/^\/api\/grc\/legal\/cases\/([^/]+)$/)
    if (legalCaseMatch && verb === 'GET') {
      // 后端契约详情返回 { legalCase, stages, fees, recoveries }
      const record = requireLegalCase(legalCaseMatch[1])
      return {
        legalCase: clone(record),
        stages: clone(caseStages(record)),
        fees: clone(caseFees(record)),
        recoveries: []
      }
    }

    // 后端契约：阶段推进走 /cases/{id}/stages，结案走 /cases/{id}/close
    const legalCaseStage = pathname.match(/^\/api\/grc\/legal\/cases\/([^/]+)\/stages$/)
    if (legalCaseStage && verb === 'POST') {
      const record = requireLegalCase(legalCaseStage[1])
      // 后端 TRIAL 对应演示数据的 EVIDENCE/FIRST_HEARING 两级，按当前阶段取下一个
      const target =
        payload.stage === 'TRIAL'
          ? record.stage === 'INTAKE'
            ? 'EVIDENCE'
            : 'FIRST_HEARING'
          : MOCK_STAGE_OF[payload.stage] || payload.stage
      return advanceLegalCase(legalCaseStage[1], { stage: target, comment: payload.summary })
    }

    const legalCaseClose = pathname.match(/^\/api\/grc\/legal\/cases\/([^/]+)\/close$/)
    if (legalCaseClose && verb === 'POST') {
      const record = requireLegalCase(legalCaseClose[1])
      record.stage = 'CLOSED'
      record.result = payload.result || record.result || ''
      record.closedAt = payload.closedAt || nowText()
      record.updatedAt = nowText()
      record.timeline = [
        {
          id: nextId('lt'),
          at: record.closedAt,
          type: 'CLOSED',
          title: '案件结案',
          operator: '王敏',
          detail: payload.summary || '案件结案归档'
        },
        ...(record.timeline || [])
      ]
      return clone(record)
    }

    // 后端契约：费用只挂在案件下
    const caseFeesMatch = pathname.match(/^\/api\/grc\/legal\/cases\/([^/]+)\/fees$/)
    if (caseFeesMatch && verb === 'GET') {
      return clone(caseFees(requireLegalCase(caseFeesMatch[1])))
    }
    if (caseFeesMatch && verb === 'POST') {
      const record = requireLegalCase(caseFeesMatch[1])
      return createLegalFee({
        ...payload,
        caseNo: record.caseNo,
        type: payload.feeType || payload.type,
        status: payload.status
      })
    }

    const legalCaseAdvance = pathname.match(/^\/api\/grc\/legal\/cases\/([^/]+)\/advance$/)
    if (legalCaseAdvance && verb === 'POST') {
      return advanceLegalCase(legalCaseAdvance[1], payload)
    }

    if (pathname === '/api/grc/legal/lawyers' && verb === 'GET') {
      const items = filterList(state.lawyers, query, ['name', 'firm', 'licenseNo', 'partner'])
      return { items: clone(items), total: items.length }
    }

    if (pathname === '/api/grc/legal/consultations' && verb === 'GET') {
      const items = filterList(state.consultations, query, ['ticketNo', 'title', 'requester', 'department', 'category'])
      return { items: clone(items), total: items.length }
    }
    if (pathname === '/api/grc/legal/consultations' && verb === 'POST') {
      return createConsultation(payload)
    }

    if (pathname === '/api/grc/legal/ip-assets' && verb === 'GET') {
      const items = filterList(state.ipAssets, query, ['ipNo', 'name', 'applicationNo', 'ownerDept', 'inventors'])
      return { items: clone(items), total: items.length }
    }

    if (pathname === '/api/grc/legal/risks' && verb === 'GET') {
      const items = filterList(state.legalRisks, query, ['riskNo', 'title', 'category', 'department', 'owner'])
      return { items: clone(items), total: items.length }
    }
    if (pathname === '/api/grc/legal/risks' && verb === 'POST') {
      return createLegalRisk(payload)
    }

    if (pathname === '/api/grc/legal/fees' && verb === 'GET') {
      const items = filterList(state.legalFees, query, ['feeNo', 'caseNo', 'payee', 'applicant', 'invoiceNo'])
      return {
        items: clone(items),
        total: items.length,
        summary: {
          amount: sum(items, item => item.amount),
          paid: sum(items.filter(item => item.status === 'PAID'), item => item.amount),
          pending: sum(items.filter(item => ['PLANNED', 'APPROVED'].includes(item.status)), item => item.amount)
        }
      }
    }
    if (pathname === '/api/grc/legal/fees' && verb === 'POST') {
      return createLegalFee(payload)
    }

    // ---------- 内控与审计（历史演示路径；真实模式已对齐后端契约路径） ----------
    if (pathname === '/api/grc/audit/risk-matrix' && verb === 'GET') {
      const items = filterList(state.auditRisks, query, ['code', 'name', 'process', 'department', 'owner'])
      return { items: clone(items), total: items.length }
    }

    if (pathname === '/api/grc/audit/controls' && verb === 'GET') {
      const items = filterList(state.auditControls, query, ['controlNo', 'name', 'process', 'owner', 'objective'])
      return { items: clone(items), total: items.length }
    }

    if (pathname === '/api/grc/audit/plans' && verb === 'GET') {
      const items = filterList(state.auditPlans, query, ['planNo', 'name', 'scope', 'lead'])
      return { items: clone(items), total: items.length }
    }

    const auditPlanMatch = pathname.match(/^\/api\/grc\/audit\/plans\/([^/]+)$/)
    if (auditPlanMatch && verb === 'GET') {
      return clone(requireAuditPlan(auditPlanMatch[1]))
    }

    const auditPlanAdvance = pathname.match(/^\/api\/grc\/audit\/plans\/([^/]+)\/advance$/)
    if (auditPlanAdvance && verb === 'POST') {
      return advanceAuditPlan(auditPlanAdvance[1], payload)
    }

    if (pathname === '/api/grc/audit/workpapers' && verb === 'GET') {
      const items = filterList(state.workpapers, query, ['paperNo', 'title', 'planNo', 'preparer', 'conclusion'])
      return { items: clone(items), total: items.length }
    }

    if (pathname === '/api/grc/audit/issues' && verb === 'GET') {
      const items = filterList(state.auditIssues, query, ['issueNo', 'title', 'department', 'owner', 'rectification'])
      return {
        items: clone(items),
        total: items.length,
        summary: {
          open: items.filter(item => ['OPEN', 'RECTIFYING', 'OVERDUE'].includes(item.status)).length,
          overdue: items.filter(item => item.status === 'OVERDUE').length,
          closed: items.filter(item => item.status === 'CLOSED').length
        }
      }
    }

    const issueRectify = pathname.match(/^\/api\/grc\/audit\/issues\/([^/]+)\/rectify$/)
    if (issueRectify && verb === 'POST') {
      return rectifyAuditIssue(issueRectify[1], payload)
    }

    if (pathname === '/api/grc/audit/whistleblowing' && verb === 'GET') {
      const items = filterList(state.whistleCases, query, ['caseNo', 'summary', 'department', 'investigator', 'findings'])
      return { items: clone(items), total: items.length }
    }

    const whistleAdvance = pathname.match(/^\/api\/grc\/audit\/whistleblowing\/([^/]+)\/advance$/)
    if (whistleAdvance && verb === 'POST') {
      return advanceWhistle(whistleAdvance[1], payload)
    }

    // ---------- 真实契约路径（与 GrcAuditController 一致） ----------
    if (pathname === '/api/grc/audit/processes' && verb === 'GET') {
      return controlProcesses()
    }

    const planApprove = pathname.match(/^\/api\/grc\/audit\/plans\/([^/]+)\/approve$/)
    if (planApprove && verb === 'POST') {
      const plan = requireAuditPlan(planApprove[1])
      plan.status = 'APPROVED'
      plan.updatedAt = nowText()
      return clone(plan)
    }

    if (pathname === '/api/grc/audit/projects' && verb === 'GET') {
      return allProjectRecords(query)
    }

    const projectStart = pathname.match(/^\/api\/grc\/audit\/projects\/([^/]+)\/start$/)
    if (projectStart && verb === 'POST') {
      const found = requireProject(projectStart[1])
      if (found.project.status !== 'DRAFT') {
        throw fail(409, 'FL400409', '仅待启动项目可以启动')
      }
      found.project.status = 'IN_PROGRESS'
      found.plan.status = 'IN_PROGRESS'
      found.plan.updatedAt = nowText()
      return clone(projectRecords(found.plan)[found.index])
    }

    const projectClose = pathname.match(/^\/api\/grc\/audit\/projects\/([^/]+)\/close$/)
    if (projectClose && verb === 'POST') {
      const found = requireProject(projectClose[1])
      found.project.status = 'CLOSED'
      found.project.progress = 100
      if ((found.plan.projects || []).every(item => item.status === 'CLOSED')) {
        found.plan.status = 'COMPLETED'
        found.plan.progress = 100
      }
      found.plan.updatedAt = nowText()
      return clone(projectRecords(found.plan)[found.index])
    }

    const projectWorkpaperMatch = pathname.match(/^\/api\/grc\/audit\/projects\/([^/]+)\/workpapers$/)
    if (projectWorkpaperMatch && verb === 'GET') {
      return projectWorkpapers(projectWorkpaperMatch[1])
    }
    if (projectWorkpaperMatch && verb === 'POST') {
      const found = requireProject(projectWorkpaperMatch[1])
      const item = {
        id: nextId('wp'),
        paperNo: `WP-${new Date().getFullYear()}-${String(state.workpapers.length + 60).padStart(4, '0')}`,
        planNo: found.plan.planNo,
        title: requireText(payload.title, '请填写底稿标题'),
        procedure: payload.procedureDesc || '',
        preparer: payload.preparedBy || '当前用户',
        reviewer: '',
        preparedAt: today(),
        status: 'DRAFT',
        conclusion: payload.conclusion || '',
        evidenceCount: Number(payload.sampleSize) || 0,
        index: ''
      }
      state.workpapers.unshift(item)
      return {
        id: item.id,
        projectId: projectWorkpaperMatch[1],
        workpaperNo: item.paperNo,
        title: item.title,
        procedureDesc: item.procedure,
        sampleSize: item.evidenceCount,
        conclusion: item.conclusion,
        status: item.status,
        preparedBy: item.preparer,
        reviewedBy: '',
        submittedAt: item.preparedAt,
        reviewedAt: ''
      }
    }

    if (pathname === '/api/grc/audit/findings' && verb === 'GET') {
      return clone(
        state.auditIssues.map(item => {
          const related = rectifications.filter(record => record.findingId === item.id)
          return {
            ...item,
            findingNo: item.issueNo,
            projectNo: item.linkedPlan,
            responsibleDept: item.department,
            responsiblePerson: item.owner,
            raisedAt: item.foundDate,
            rectificationCount: related.length,
            verifiedRectificationCount: related.filter(record => record.status === 'VERIFIED').length
          }
        })
      )
    }

    const findingRectifications = pathname.match(
      /^\/api\/grc\/audit\/findings\/([^/]+)\/rectifications$/
    )
    if (findingRectifications && verb === 'GET') {
      return clone(rectifications.filter(item => item.findingId === findingRectifications[1]))
    }
    if (findingRectifications && verb === 'POST') {
      const issue = state.auditIssues.find(item => item.id === findingRectifications[1])
      if (!issue) {
        throw fail(404, 'FL400404', '审计问题不存在')
      }
      const record = {
        id: nextId('rc'),
        findingId: issue.id,
        action: payload.action || '',
        ownerName: payload.ownerName || issue.owner,
        dueDate: payload.dueDate || issue.dueDate,
        status: 'PENDING',
        evidence: '',
        submittedAt: '',
        verifiedAt: '',
        verifiedBy: '',
        remark: payload.remark || ''
      }
      rectifications.unshift(record)
      return clone(record)
    }

    const rectificationSubmit = pathname.match(
      /^\/api\/grc\/audit\/rectifications\/([^/]+)\/submit$/
    )
    if (rectificationSubmit && verb === 'POST') {
      const record = rectifications.find(item => item.id === rectificationSubmit[1])
      if (!record) {
        throw fail(404, 'FL400404', '整改记录不存在')
      }
      record.status = 'SUBMITTED'
      record.evidence = payload.evidence || ''
      record.submittedAt = nowText()
      const issue = state.auditIssues.find(item => item.id === record.findingId)
      if (issue) {
        issue.status = 'RECTIFYING'
        issue.progress = 100
        if (record.action) {
          issue.rectification = record.action
        }
        issue.updatedAt = nowText()
      }
      return clone(record)
    }

    const rectificationVerify = pathname.match(
      /^\/api\/grc\/audit\/rectifications\/([^/]+)\/verify$/
    )
    if (rectificationVerify && verb === 'POST') {
      const record = rectifications.find(item => item.id === rectificationVerify[1])
      if (!record) {
        throw fail(404, 'FL400404', '整改记录不存在')
      }
      const verified = payload.result !== 'REJECT'
      record.status = verified ? 'VERIFIED' : 'REJECTED'
      record.verifiedAt = nowText()
      record.verifiedBy = payload.remark || '内控审计'
      const issue = state.auditIssues.find(item => item.id === record.findingId)
      if (issue && verified) {
        issue.status = 'VERIFIED'
        issue.updatedAt = nowText()
      }
      return clone(record)
    }

    if (pathname === '/api/grc/audit/reports' && verb === 'GET') {
      return clone(
        state.whistleCases.map(item => ({
          ...item,
          reportNo: item.caseNo,
          receivedAt: item.reportedAt,
          content: item.summary
        }))
      )
    }

    const reportInvestigate = pathname.match(/^\/api\/grc\/audit\/reports\/([^/]+)\/investigate$/)
    if (reportInvestigate && verb === 'POST') {
      const record = state.whistleCases.find(item => item.id === reportInvestigate[1])
      if (!record) {
        throw fail(404, 'FL400404', '举报案件不存在')
      }
      if (record.status !== 'RECEIVED') {
        throw fail(409, 'FL400409', '只有待受理的举报可以发起调查')
      }
      const investigation = {
        id: nextId('iv'),
        reportId: record.id,
        reportNo: record.caseNo,
        investigationNo: `IV-${new Date().getFullYear()}-${String(investigations.length + 1).padStart(4, '0')}`,
        leadInvestigator: payload.leadInvestigator || record.investigator || '调查组',
        teamMembers: payload.teamMembers || '',
        startDate: payload.startDate || today(),
        conclusion: '',
        status: 'ONGOING',
        statusLabel: '调查中',
        closedAt: ''
      }
      investigations.unshift(investigation)
      record.status = 'INVESTIGATING'
      record.investigationNo = investigation.investigationNo
      record.investigator = investigation.leadInvestigator
      return clone(investigation)
    }

    if (pathname === '/api/grc/audit/investigations' && verb === 'GET') {
      return clone(investigations.filter(item => !query.status || item.status === query.status))
    }

    const investigationClose = pathname.match(
      /^\/api\/grc\/audit\/investigations\/([^/]+)\/close$/
    )
    if (investigationClose && verb === 'POST') {
      const record = investigations.find(item => item.id === investigationClose[1])
      if (!record) {
        throw fail(404, 'FL400404', '调查不存在')
      }
      record.status = 'CLOSED'
      record.statusLabel = '已结案'
      record.conclusion = requireText(payload.conclusion, '请填写调查结论')
      record.closedAt = nowText()
      const report = state.whistleCases.find(item => item.id === record.reportId)
      if (report) {
        report.status = 'CLOSED'
        report.closedAt = record.closedAt
      }
      return clone(record)
    }

    throw fail(404, 'FL400404', `mock 未实现该接口：${verb} ${pathname}`)
  }

  return { handle, state }
}

export const mockTransport = createMockTransport()
