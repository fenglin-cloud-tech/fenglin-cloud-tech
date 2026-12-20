// 资金与银企真实接口适配层：把 /api/fin/treasury/** 出参转换为组件视图模型
// 后端契约并行扩展中：字段命名差异集中在此，未就绪字段按 REST 约定兜底，联调时仅收敛本文件。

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

function upper(value, fallback = '') {
  return String(value || fallback).toUpperCase()
}

function num(value) {
  return round2(Number(value) || 0)
}

const ACCOUNT_STATUS = { OPEN: 'ACTIVE', NORMAL: 'ACTIVE', ACTIVE: 'ACTIVE', FROZEN: 'FROZEN', LOCKED: 'FROZEN', CLOSED: 'CLOSED' }
const PLAN_STATUS = {
  DRAFT: 'DRAFT',
  EDITING: 'DRAFT',
  SUBMITTED: 'SUBMITTED',
  PENDING: 'SUBMITTED',
  APPROVED: 'APPROVED',
  CLOSED: 'APPROVED'
}
// 契约收付款指令为「一次确认执行」：DRAFT 在视图呈现为待执行（后端无独立提交态）
const INSTRUCTION_STATUS = {
  DRAFT: 'PENDING',
  PENDING: 'PENDING',
  SUBMITTED: 'PENDING',
  EXECUTED: 'EXECUTED',
  DONE: 'EXECUTED',
  FAILED: 'FAILED',
  REJECTED: 'FAILED',
  CANCELLED: 'CANCELLED'
}
const BILL_STATUS = {
  IN_HOUSE: 'IN_STOCK',
  IN_STOCK: 'IN_STOCK',
  STOCK: 'IN_STOCK',
  DISCOUNTED: 'DISCOUNTED',
  ENDORSED: 'ENDORSED',
  MATURED: 'MATURED'
}
// 契约支付方式 BANK_DIRECT/TRANSFER/CHECK ↔ 视图 WIRE/TRANSFER/CHECK
const METHOD_TO_VIEW = { BANK_DIRECT: 'WIRE', WIRE: 'WIRE', TRANSFER: 'TRANSFER', CHECK: 'CHECK' }
const METHOD_TO_CONTRACT = { WIRE: 'BANK_DIRECT', BANK_DIRECT: 'BANK_DIRECT', TRANSFER: 'TRANSFER', CHECK: 'CHECK' }

export function toTreasuryAccount(item = {}) {
  const balance = num(pick(item, ['balance', 'currentBalance', 'amount', 'bookBalance'], 0))
  return {
    id: String(pick(item, ['id', 'accountId'], '')),
    no: pick(item, ['no', 'accountCode', 'accountNo', 'code'], ''),
    name: pick(item, ['name', 'accountName', 'holderName'], ''),
    bank: pick(item, ['bank', 'bankName'], ''),
    branch: pick(item, ['branch', 'branchName', 'bankBranch'], ''),
    accountNo: pick(item, ['accountNo', 'accountNumber', 'bankAccountNo'], ''),
    type: upper(pick(item, ['type', 'accountType'], 'GENERAL')),
    currency: upper(pick(item, ['currency', 'currencyCode'], 'CNY')),
    balance,
    available: num(pick(item, ['available', 'availableBalance'], balance)),
    frozen: num(pick(item, ['frozen', 'frozenAmount'], 0)),
    status: ACCOUNT_STATUS[upper(pick(item, ['status'], 'ACTIVE'))] || 'ACTIVE',
    isMain: pick(item, ['isMain', 'mainAccount', 'primary'], false) === true
      || upper(pick(item, ['accountType'], '')) === 'BASIC',
    entity: pick(item, ['entity', 'entityName', 'entityCode', 'legalEntity'], ''),
    openedAt: pick(item, ['openedAt', 'openDate'], ''),
    lastSyncAt: pick(item, ['lastSyncAt', 'syncedAt', 'updatedAt'], '')
  }
}

export function toTreasuryAccounts(payload) {
  const rows = listOf(payload)
  return {
    items: rows.map(toTreasuryAccount),
    total: Number(payload?.total) || rows.length,
    summary: {
      active: Number(pick(payload?.summary, ['active'], 0)),
      frozen: Number(pick(payload?.summary, ['frozen'], 0)),
      balance: num(pick(payload?.summary, ['balance', 'totalBalance'], 0)),
      available: num(pick(payload?.summary, ['available', 'availableBalance'], 0))
    }
  }
}

export function toTreasuryPlan(item = {}) {
  const plannedInflow = num(pick(item, ['plannedInflow', 'inflowTotal', 'planInflow'], 0))
  const plannedOutflow = num(pick(item, ['plannedOutflow', 'outflowTotal', 'planOutflow'], 0))
  const actualInflow = num(pick(item, ['actualInflow', 'executedInflow'], 0))
  const actualOutflow = num(pick(item, ['actualOutflow', 'executedOutflow'], 0))
  return {
    id: String(pick(item, ['id', 'planId'], '')),
    no: pick(item, ['no', 'planNo', 'code'], ''),
    name: pick(item, ['name', 'planName'], ''),
    period: pick(item, ['period', 'periodNo', 'month'], ''),
    entity: pick(item, ['entity', 'entityName', 'entityCode', 'legalEntity'], ''),
    category: upper(pick(item, ['category', 'planCategory', 'cashflowType'], 'OPERATING')),
    plannedInflow,
    plannedOutflow,
    actualInflow,
    actualOutflow,
    difference: num(pick(item, ['difference', 'variance', 'netAmount'],
      (actualInflow - actualOutflow) - (plannedInflow - plannedOutflow))),
    status: PLAN_STATUS[upper(pick(item, ['status'], 'DRAFT'))] || 'DRAFT',
    owner: pick(item, ['owner', 'ownerName', 'createdByName'], ''),
    submittedAt: pick(item, ['submittedAt', 'submitTime'], ''),
    approvedAt: pick(item, ['approvedAt', 'approveTime'], ''),
    items: Array.isArray(item.items) ? item.items : []
  }
}

export function toTreasuryPlans(payload) {
  const rows = listOf(payload)
  return {
    items: rows.map(toTreasuryPlan),
    total: Number(payload?.total) || rows.length,
    summary: {
      draft: Number(pick(payload?.summary, ['draft'], 0)),
      submitted: Number(pick(payload?.summary, ['submitted'], 0)),
      approved: Number(pick(payload?.summary, ['approved'], 0)),
      plannedInflow: num(pick(payload?.summary, ['plannedInflow'], 0)),
      plannedOutflow: num(pick(payload?.summary, ['plannedOutflow'], 0)),
      actualInflow: num(pick(payload?.summary, ['actualInflow'], 0)),
      actualOutflow: num(pick(payload?.summary, ['actualOutflow'], 0))
    }
  }
}

export function toTreasuryInstruction(item = {}) {
  return {
    id: String(pick(item, ['id', 'instructionId', 'paymentId'], '')),
    no: pick(item, ['no', 'instructionNo', 'paymentNo', 'code'], ''),
    type: upper(pick(item, ['type', 'direction', 'instructionType'], 'PAYMENT')) === 'RECEIPT' ? 'RECEIPT' : 'PAYMENT',
    counterparty: pick(item, ['counterparty', 'counterpartName', 'counterpartyName', 'payeeName', 'payerName'], ''),
    accountName: pick(item, ['accountName', 'payerName', 'holderName'], ''),
    accountNo: pick(item, ['accountNo', 'accountNumber'], ''),
    bank: pick(item, ['bank', 'bankName', 'accountBank'], ''),
    amount: num(pick(item, ['amount', 'instructionAmount'], 0)),
    currency: upper(pick(item, ['currency', 'currencyCode'], 'CNY')),
    method: METHOD_TO_VIEW[upper(pick(item, ['method', 'payMethod', 'channel'], 'WIRE'))] || 'WIRE',
    plannedDate: pick(item, ['plannedDate', 'planDate', 'valueDate', 'createdAt'], ''),
    status: INSTRUCTION_STATUS[upper(pick(item, ['status'], 'DRAFT'))] || 'PENDING',
    executedAt: pick(item, ['executedAt', 'executeTime'], ''),
    bankRef: pick(item, ['bankRef', 'bankSerialNo', 'referenceNo'], ''),
    bankMessage: pick(item, ['bankMessage'], ''),
    failReason: pick(item, ['failReason'], ''),
    memo: pick(item, ['memo', 'remark', 'purpose'], ''),
    maker: pick(item, ['maker', 'createdByName'], ''),
    approver: pick(item, ['approver', 'executedByName', 'approverName'], '')
  }
}

export function toTreasuryInstructions(payload) {
  const rows = listOf(payload)
  return {
    items: rows.map(toTreasuryInstruction),
    total: Number(payload?.total) || rows.length,
    summary: {
      pending: Number(pick(payload?.summary, ['pending'], 0)),
      executed: Number(pick(payload?.summary, ['executed'], 0)),
      failed: Number(pick(payload?.summary, ['failed'], 0)),
      pendingAmount: num(pick(payload?.summary, ['pendingAmount'], 0)),
      executedAmount: num(pick(payload?.summary, ['executedAmount'], 0))
    }
  }
}

export function toTreasuryInstructionCreate(body = {}) {
  return {
    planId: body.planId || null,
    direction: body.type === 'RECEIPT' ? 'RECEIPT' : 'PAYMENT',
    accountId: body.accountId,
    counterpartName: body.counterparty,
    amount: num(body.amount),
    currency: body.currency || 'CNY',
    method: METHOD_TO_CONTRACT[upper(body.method, 'WIRE')] || 'BANK_DIRECT'
  }
}

export function toTreasuryPosition(item = {}) {
  return {
    id: String(pick(item, ['id', 'positionId'], pick(item, ['currency'], 'pos'))),
    currency: upper(pick(item, ['currency', 'currencyCode'], 'CNY')),
    amount: num(pick(item, ['amount', 'balance'], 0)),
    available: num(pick(item, ['available', 'availableAmount'], 0)),
    frozen: num(pick(item, ['frozen', 'frozenAmount'], 0)),
    rate: Number(pick(item, ['rate', 'exchangeRate'], 1)) || 1,
    cnyAmount: num(pick(item, ['cnyAmount', 'baseAmount'], 0))
  }
}

export function toTreasuryPositions(payload = {}) {
  // 契约 /positions 返回单对象（合计 + 账户明细），视图需要按币种头寸 + 主体余额
  const accounts = Array.isArray(payload?.accounts) ? payload.accounts : []
  const byCurrency = new Map()
  accounts.forEach(account => {
    const currency = upper(account.currency, 'CNY')
    const row = byCurrency.get(currency) || {
      id: `pos_${currency}`, currency, amount: 0, available: 0, frozen: 0, rate: 1, cnyAmount: 0
    }
    row.amount = num(row.amount + num(account.balance))
    row.available = num(row.available + num(account.balance))
    row.rate = currency === 'CNY' ? 1 : Number(account.rate) || 1
    row.cnyAmount = num(row.amount * row.rate)
    byCurrency.set(currency, row)
  })
  const positions = byCurrency.size
    ? [...byCurrency.values()]
    : (listOf(payload?.items || payload).length
      ? listOf(payload?.items || payload).map(toTreasuryPosition)
      : [])
  const entityMap = new Map()
  accounts.forEach(account => {
    const entity = pick(account, ['entityCode', 'entity', 'entityName'], '未归属主体')
    entityMap.set(entity, num((entityMap.get(entity) || 0) + num(account.balance)))
  })
  const totalBalance = num(pick(payload, ['totalBalance'], positions.reduce((sum, item) => sum + item.amount, 0)))
  return {
    asOfDate: pick(payload, ['asOfDate'], ''),
    currency: upper(pick(payload, ['currency'], 'CNY')),
    items: positions,
    entities: [...entityMap.entries()].map(([entity, balance]) => ({
      id: `entity_${entity}`,
      entity,
      balance,
      share: totalBalance ? Number((balance / totalBalance).toFixed(4)) : 0
    })),
    forecast: Array.isArray(payload?.forecast) ? payload.forecast : [],
    // 契约给出当月经批准资金计划的流入/流出与预计头寸，视图按当日预测呈现
    plannedInflow: num(pick(payload, ['plannedInflow'], 0)),
    plannedOutflow: num(pick(payload, ['plannedOutflow'], 0)),
    projectedBalance: num(pick(payload, ['projectedBalance'], 0)),
    total: Number(pick(payload, ['accountCount'], positions.length)) || positions.length,
    summary: {
      cnyAmount: totalBalance,
      available: num(pick(payload, ['availableBalance'], 0)),
      frozen: num(totalBalance - num(pick(payload, ['availableBalance'], totalBalance)))
    }
  }
}

export function toTreasuryBill(item = {}) {
  return {
    id: String(pick(item, ['id', 'billId'], '')),
    no: pick(item, ['no', 'billNo', 'code'], ''),
    type: upper(pick(item, ['type', 'billType'], 'BANK_ACCEPTANCE')),
    direction: upper(pick(item, ['direction'], 'RECEIVED')),
    drawer: pick(item, ['drawer', 'drawerName', 'issuer'], ''),
    amount: num(pick(item, ['amount', 'faceAmount'], 0)),
    currency: upper(pick(item, ['currency', 'currencyCode'], 'CNY')),
    issueDate: pick(item, ['issueDate', 'issuedAt'], ''),
    dueDate: pick(item, ['dueDate', 'maturityDate'], ''),
    status: BILL_STATUS[upper(pick(item, ['status'], 'IN_HOUSE'))] || 'IN_STOCK',
    bank: pick(item, ['bank', 'bankName'], ''),
    memo: pick(item, ['memo', 'remark'], ''),
    endorsedTo: pick(item, ['endorsedTo', 'endorsee'], ''),
    endorsedAt: pick(item, ['endorsedAt', 'endorseTime'], '')
  }
}

export function toTreasuryBills(payload) {
  const rows = listOf(payload)
  return {
    items: rows.map(toTreasuryBill),
    total: Number(payload?.total) || rows.length,
    summary: {
      inStock: Number(pick(payload?.summary, ['inStock'], 0))
        || rows.filter(item => toTreasuryBill(item).status === 'IN_STOCK').length,
      discounted: Number(pick(payload?.summary, ['discounted'], 0))
        || rows.filter(item => toTreasuryBill(item).status === 'DISCOUNTED').length,
      endorsed: Number(pick(payload?.summary, ['endorsed'], 0))
        || rows.filter(item => toTreasuryBill(item).status === 'ENDORSED').length,
      matured: Number(pick(payload?.summary, ['matured'], 0))
        || rows.filter(item => toTreasuryBill(item).status === 'MATURED').length,
      inStockAmount: num(pick(payload?.summary, ['inStockAmount', 'stockAmount'],
        pick(payload, ['receivedTotal'], 0)))
    }
  }
}

export function toTreasurySweep(payload = {}) {
  // 契约资金归集以资金池表达：GET /pools 返回池 + 成员账户；上划流水由 POST /pools/{id}/sweep 生成
  const pools = Array.isArray(payload) ? payload : (listOf(payload?.pools || payload) || [])
  const groups = pools.map(pool => {
    const members = Array.isArray(pool.members) ? pool.members : []
    return {
      id: String(pick(pool, ['id', 'poolId'], '')),
      name: pick(pool, ['name', 'poolNo'], '资金池'),
      parentAccount: pick(pool, ['mainAccountNo', 'mainAccountId'], ''),
      rule: '成员账户保留阈值后余额上划主账户',
      threshold: num(pick(pool, ['thresholdAmount'], 0)),
      balance: num(pick(pool, ['memberBalance'], 0)) + num(pick(pool, ['mainBalance'], 0)),
      children: members.map(member => ({
        entity: '',
        account: pick(member, ['accountName', 'accountNo'], ''),
        balance: num(pick(member, ['balance'], 0)),
        swept: 0
      }))
    }
  })
  const items = (payload?.items || []).map(item => ({
    id: String(pick(item, ['id', 'recordId'], '')),
    date: pick(item, ['date', 'sweepDate', 'sweptAt'], ''),
    type: upper(pick(item, ['type', 'direction'], 'UP')) === 'DOWN' ? 'DOWN' : 'UP',
    from: pick(item, ['from', 'fromAccountId'], ''),
    to: pick(item, ['to', 'toAccountId'], ''),
    amount: num(pick(item, ['amount'], 0)),
    status: upper(pick(item, ['status'], 'SUCCESS'))
  }))
  return {
    asOfDate: pick(payload, ['asOfDate'], new Date().toISOString().slice(0, 10)),
    groups,
    items,
    summary: {
      groups: groups.length,
      children: groups.reduce((sum, group) => sum + group.children.length, 0),
      sweptAmount: num(pick(payload?.summary, ['sweptAmount'], 0)),
      failed: Number(pick(payload?.summary, ['failed'], 0))
    }
  }
}

export function toTreasuryDashboard({
  accounts = [],
  positions = null,
  instructions = [],
  plans = [],
  bills = []
} = {}) {
  const accountRows = (accounts || []).map(toTreasuryAccount)
  const positionView = positions ? toTreasuryPositions(positions) : { items: [], summary: {} }
  const instructionRows = (instructions || []).map(toTreasuryInstruction)
  const billRows = (bills || []).map(toTreasuryBill)
  const today = positionView.items.length ? { inflow: 0, outflow: 0 } : { inflow: 0, outflow: 0 }
  const totalBalance = num(positionView.summary?.cnyAmount)
    || round2(accountRows.reduce((sum, item) => sum + (item.currency === 'CNY' ? item.balance : 0), 0))
  return {
    asOfDate: positions?.asOfDate || new Date().toISOString().slice(0, 10),
    currentPeriod: String(new Date().toISOString().slice(0, 7)),
    kpis: {
      totalBalance,
      available: num(positionView.summary?.available),
      frozen: num(positionView.summary?.frozen),
      todayInflow: today.inflow,
      todayOutflow: today.outflow,
      plannedInflow: num(positions?.plannedInflow),
      plannedOutflow: num(positions?.plannedOutflow),
      projectedBalance: num(positions?.projectedBalance),
      pendingInstructions: instructionRows.filter(item => item.status === 'PENDING').length,
      failedInstructions: instructionRows.filter(item => item.status === 'FAILED').length,
      billBalance: round2(billRows.filter(item => item.status === 'IN_STOCK')
        .reduce((sum, item) => sum + item.amount, 0)),
      accountCount: Number(accountRows.length)
    },
    accounts: accountRows.slice(0, 5),
    forecast: [],
    positions: positionView.items,
    alerts: [],
    plans: (plans || []).map(toTreasuryPlan)
  }
}
