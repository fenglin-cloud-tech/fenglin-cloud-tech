// 集团合并真实接口适配层：把 /api/fin/consolidation/** 出参转换为组件视图模型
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

const ENTITY_METHOD = {
  FULL: 'FULL',
  CONSOLIDATION: 'FULL',
  EQUITY: 'EQUITY',
  NONE: 'COST',
  COST: 'COST'
}

const INTERCOMPANY_STATUS = {
  MATCHED: 'MATCHED',
  MATCH: 'MATCHED',
  CONFIRMED: 'MATCHED',
  ELIMINATED: 'MATCHED',
  DIFF: 'DIFF',
  DIFFERENT: 'DIFF',
  DIFFERENCE: 'DIFF',
  UNMATCHED: 'UNMATCHED',
  OPEN: 'UNMATCHED',
  PENDING: 'UNMATCHED',
  DRAFT: 'UNMATCHED'
}

const ELIMINATION_STATUS = {
  DRAFT: 'DRAFT',
  POSTED: 'POSTED',
  APPROVED: 'POSTED',
  REVERSED: 'REVERSED'
}

export function toConsolidationEntity(item = {}) {
  // 契约持股比例为百分数（100 = 100%），视图按 0-1 比例展示
  const rawOwnership = Number(pick(item, ['ownership', 'ownershipPct', 'holdingRatio', 'shareRatio'], 0))
  const rawEffective = Number(pick(item, ['effectivePct', 'indirectPct'], rawOwnership))
  const ownership = rawOwnership > 1 ? rawOwnership / 100 : rawOwnership
  const effective = rawEffective > 1 ? rawEffective / 100 : rawEffective
  return {
    id: String(pick(item, ['id', 'entityId'], '')),
    name: pick(item, ['name', 'entityName', 'legalName'], ''),
    shortName: pick(item, ['shortName', 'alias', 'abbr'], pick(item, ['name'], '')),
    code: pick(item, ['code', 'entityCode'], ''),
    // 契约以 parentCode 表达层级，父节点 id 在 toConsolidationStructure 中按 code→id 反查
    parentId: pick(item, ['parentId', 'parentEntityId', 'parentCode'], null),
    level: Number(pick(item, ['level', 'depth'], 0)) || 0,
    directHolding: ownership,
    indirectHolding: effective > ownership ? effective - ownership : 0,
    ownership,
    effectiveHolding: effective,
    method: ENTITY_METHOD[upper(pick(item, ['method', 'consolidationMethod'], 'FULL'))] || 'FULL',
    currency: upper(pick(item, ['currency', 'currencyCode'], 'CNY')),
    status: upper(pick(item, ['status'], 'ACTIVE')),
    minority: 1 - effective,
    registeredCapital: num(pick(item, ['registeredCapital', 'capital'], 0))
  }
}

export function toConsolidationStructure(payload = {}) {
  const entities = listOf(payload?.entities || payload).map(toConsolidationEntity)
  const codeIndex = new Map(entities.map(item => [item.code, item.id]))
  entities.forEach(item => {
    item.parentId = item.parentId ? codeIndex.get(item.parentId) || null : null
    item.level = item.parentId ? 1 : 0
  })
  const root = entities.find(item => !item.parentId) || entities[0] || {}
  return {
    asOfDate: pick(payload, ['asOfDate'], ''),
    period: pick(payload, ['period', 'periodNo'], ''),
    group: {
      id: String(pick(payload?.group, ['id'], '')),
      name: pick(payload?.group, ['name', 'groupName'], root.name || '合并范围'),
      code: pick(payload?.group, ['code', 'groupCode'], root.code || ''),
      reportingCurrency: upper(pick(payload?.group, ['reportingCurrency', 'currency'],
        root.currency || 'CNY')),
      consolidationLevel: Number(pick(payload?.group, ['consolidationLevel', 'level'], 0))
        || (entities.length > 1 ? 2 : 1),
      auditor: pick(payload?.group, ['auditor', 'auditFirm'], ''),
      period: pick(payload?.group, ['period'], pick(payload, ['period'], ''))
    },
    entities,
    summary: {
      total: Number(pick(payload?.summary, ['total'], entities.length)),
      consolidated: Number(pick(payload?.summary, ['consolidated'], 0))
        || entities.filter(item => item.method === 'FULL').length,
      equityMethod: Number(pick(payload?.summary, ['equityMethod'], 0))
        || entities.filter(item => item.method === 'EQUITY').length,
      costMethod: Number(pick(payload?.summary, ['costMethod'], 0))
        || entities.filter(item => item.method === 'COST').length,
      minority: Number(pick(payload?.summary, ['minority'], 0)),
      registeredCapital: num(pick(payload?.summary, ['registeredCapital'], 0))
    }
  }
}

export function toIntercompanyTransaction(item = {}) {
  const amount = num(pick(item, ['amount', 'transactionAmount'], 0))
  const matchedAmount = num(pick(item, ['matchedAmount', 'counterpartyAmount', 'confirmedAmount'], 0))
  const status = INTERCOMPANY_STATUS[upper(pick(item, ['status'], 'UNMATCHED'))] || 'UNMATCHED'
  return {
    id: String(pick(item, ['id', 'transactionId'], '')),
    no: pick(item, ['no', 'transactionNo', 'code'], ''),
    period: pick(item, ['period', 'periodNo'], ''),
    seller: pick(item, ['seller', 'sellerName', 'fromEntityName', 'fromEntityId'], ''),
    buyer: pick(item, ['buyer', 'buyerName', 'toEntityName', 'toEntityId'], ''),
    type: upper(pick(item, ['type', 'transactionType'], 'SALE')),
    amount,
    matchedAmount,
    difference: num(pick(item, ['difference', 'diffAmount'], amount - matchedAmount)),
    currency: upper(pick(item, ['currency', 'currencyCode'], 'CNY')),
    status,
    invoiceNo: pick(item, ['invoiceNo', 'invoiceCode'], ''),
    matchedAt: pick(item, ['matchedAt', 'matchTime', 'updatedAt'], ''),
    memo: pick(item, ['memo', 'remark', 'description'], '')
  }
}

export function toIntercompanyTransactions(payload) {
  const rows = listOf(payload)
  return {
    items: rows.map(toIntercompanyTransaction),
    total: Number(payload?.total) || rows.length,
    summary: {
      total: Number(pick(payload?.summary, ['total'], rows.length)),
      matched: Number(pick(payload?.summary, ['matched'], 0)),
      diff: Number(pick(payload?.summary, ['diff'], 0)),
      unmatched: Number(pick(payload?.summary, ['unmatched'], 0)),
      amount: num(pick(payload?.summary, ['amount', 'totalAmount'], 0)),
      difference: num(pick(payload?.summary, ['difference'], 0))
    }
  }
}

export function toEliminationEntry(item = {}) {
  return {
    id: String(pick(item, ['id', 'entryId'], '')),
    no: pick(item, ['no', 'entryNo', 'code'], ''),
    period: pick(item, ['period', 'periodNo'], ''),
    type: upper(pick(item, ['type', 'eliminationType'], 'INTERCOMPANY_AR_AP')),
    debitAccount: pick(item, ['debitAccount', 'debitAccountName'], ''),
    creditAccount: pick(item, ['creditAccount', 'creditAccountName'], ''),
    amount: num(pick(item, ['amount', 'eliminationAmount'], 0)),
    entity: pick(item, ['entity', 'entityScope'], ''),
    status: ELIMINATION_STATUS[upper(pick(item, ['status'], 'DRAFT'))] || 'DRAFT',
    auto: pick(item, ['auto', 'automatic'], false) === true,
    createdBy: pick(item, ['createdBy', 'creator', 'createdByName'], ''),
    createdAt: pick(item, ['createdAt', 'createTime'], ''),
    postedAt: pick(item, ['postedAt', 'postTime'], ''),
    memo: pick(item, ['memo', 'remark'], '')
  }
}

export function toEliminationEntries(payload) {
  const rows = listOf(payload)
  return {
    items: rows.map(toEliminationEntry),
    total: Number(payload?.total) || rows.length,
    summary: {
      draft: Number(pick(payload?.summary, ['draft'], 0)),
      posted: Number(pick(payload?.summary, ['posted'], 0)),
      reversed: Number(pick(payload?.summary, ['reversed'], 0)),
      amount: num(pick(payload?.summary, ['amount', 'totalAmount'], 0))
    }
  }
}

export function toEliminationCreate(body = {}) {
  return {
    type: body.type,
    debitAccount: body.debitAccount || null,
    creditAccount: body.creditAccount || null,
    amount: num(body.amount),
    entity: body.entity || null,
    period: body.period || null,
    memo: body.memo || null
  }
}

export function toConsolidatedStatements(payload = {}) {
  const statements = (payload?.statements || []).map(statement => ({
    key: pick(statement, ['key', 'code'], ''),
    label: pick(statement, ['label', 'name'], ''),
    unit: pick(statement, ['unit'], '元'),
    rows: (statement.rows || []).map(row => {
      const amount = num(pick(row, ['amount', 'consolidatedAmount', 'beforeElimination'], 0))
      const elimination = num(pick(row, ['elimination', 'eliminationAmount'], 0))
      return {
        label: pick(row, ['label', 'item', 'name'], ''),
        amount,
        elimination,
        net: num(pick(row, ['net', 'finalAmount'], amount - elimination)),
        level: Number(pick(row, ['level'], 1)) || 1,
        group: pick(row, ['group'], false) === true,
        total: pick(row, ['total'], false) === true
      }
    }),
    check: {
      balanced: pick(statement?.check, ['balanced'], true) !== false,
      difference: num(pick(statement?.check, ['difference'], 0))
    }
  }))
  return {
    asOfDate: pick(payload, ['asOfDate'], ''),
    period: pick(payload, ['period', 'periodNo'], ''),
    standard: upper(pick(payload, ['standard'], 'CAS')),
    standards: payload?.standards || ['CAS', 'IFRS', 'MGMT'],
    statements
  }
}

export function toConsolidationDisclosure(payload = {}) {
  return {
    period: pick(payload, ['period', 'periodNo'], ''),
    scope: upper(pick(payload, ['scope', 'standard'], 'CAS')),
    asOfDate: pick(payload, ['asOfDate'], ''),
    items: (payload?.items || []).map(item => ({
      id: String(pick(item, ['id', 'metricCode'], '')),
      metric: pick(item, ['metric', 'name', 'item'], ''),
      cas: num(pick(item, ['cas', 'casAmount'], 0)),
      ifrs: num(pick(item, ['ifrs', 'ifrsAmount'], 0)),
      mgmt: num(pick(item, ['mgmt', 'managementAmount'], 0)),
      note: pick(item, ['note', 'remark'], '')
    })),
    segments: (payload?.segments || []).map(item => ({
      id: String(pick(item, ['id', 'segmentId'], '')),
      name: pick(item, ['name', 'segmentName'], ''),
      revenue: num(pick(item, ['revenue'], 0)),
      profit: num(pick(item, ['profit', 'netProfit'], 0)),
      assets: num(pick(item, ['assets', 'totalAssets'], 0)),
      share: Number(pick(item, ['share', 'ratio'], 0)) || 0
    })),
    summary: {
      revenue: num(pick(payload?.summary, ['revenue'], 0)),
      netProfit: num(pick(payload?.summary, ['netProfit'], 0)),
      assets: num(pick(payload?.summary, ['assets'], 0)),
      segments: Number(pick(payload?.summary, ['segments'], 0))
    }
  }
}

/* ---------- 合并批次（/api/fin/consolidation/runs）出参适配 ---------- */
/*
 * 契约没有独立的抵消分录与报表资源：抵消分录与合并三表都挂在合并批次快照上，
 * 因此抵消视图与报表视图统一读取最近一个 COMPLETED 批次。
 */

const STATEMENT_KEY = { BS: 'balance-sheet', PL: 'income-statement', CF: 'cash-flow' }
const STATEMENT_LABEL = { BS: '合并资产负债表', PL: '合并利润表', CF: '合并现金流量表' }
// 视图口径 CAS/IFRS/管理 ↔ 契约口径 STATUTORY/MANAGEMENT（契约暂只出具法定与管理两口径）
const CALIBER_BY_STANDARD = {
  CAS: 'STATUTORY',
  STATUTORY: 'STATUTORY',
  IFRS: 'MANAGEMENT',
  MGMT: 'MANAGEMENT',
  MANAGEMENT: 'MANAGEMENT'
}

export function toRunEliminations(run = {}) {
  const period = run?.periodNo || ''
  return (run?.eliminations || []).map(item => ({
    id: String(pick(item, ['id'], '')),
    no: pick(item, ['sourceRef', 'id'], ''),
    period,
    type: upper(pick(item, ['eliminationType'], 'INTERNAL_TRANSACTION')),
    debitAccount: pick(item, ['debitAccountName', 'debitAccount'], ''),
    creditAccount: pick(item, ['creditAccountName', 'creditAccount'], ''),
    amount: num(pick(item, ['amount'], 0)),
    description: pick(item, ['description'], ''),
    entity: pick(item, ['lineNo'], ''),
    // 批次内抵消分录一次性过账
    status: 'POSTED',
    auto: true,
    createdBy: '合并批次',
    postedAt: pick(run, ['completedAt'], ''),
    memo: pick(item, ['description'], '')
  }))
}

export function toStatementsFromRun(run = {}, standard = 'CAS') {
  const all = run?.statements || []
  const calibers = Array.isArray(run?.calibers) && run.calibers.length
    ? run.calibers
    : [...new Set(all.map(item => item.caliber))]
  const target = CALIBER_BY_STANDARD[upper(standard, 'CAS')] || calibers[0]
  const picked = all.filter(item => item.caliber === target)
  const source = picked.length ? picked : all
  const statements = source.map(statement => {
    const sections = statement.sections || []
    const rows = []
    sections.forEach(section => {
      const lines = section.lines || []
      rows.push({
        label: section.sectionName || section.section,
        amount: num(section.total),
        elimination: 0,
        net: num(section.total),
        level: 1,
        group: true,
        total: false
      })
      lines.forEach(line => {
        const amount = num(line.entityAmount)
        const net = num(line.consolidatedAmount)
        rows.push({
          label: line.lineName || line.lineCode,
          amount,
          elimination: num(amount - net),
          net,
          level: 2,
          group: false,
          total: false
        })
      })
    })
    return {
      key: STATEMENT_KEY[statement.statement] || String(statement.statement || '').toLowerCase(),
      label: STATEMENT_LABEL[statement.statement] || statement.statementName || statement.statement,
      unit: '元',
      rows,
      check: {
        balanced: run?.balanced !== false,
        difference: num(Number(run?.totalAssets || 0) - Number(run?.totalLiabilitiesAndEquity || 0))
      }
    }
  })
  return {
    asOfDate: String(pick(run, ['completedAt'], '')).slice(0, 10),
    period: run?.periodNo || '',
    standard: upper(standard, 'CAS'),
    standards: ['CAS', 'IFRS', 'MGMT'],
    runNo: run?.runNo || '',
    statements
  }
}

export function toDisclosureFromRun(run = {}, scope = 'CAS') {
  const total = key => num(pick(run, [key], 0))
  const items = [
    {
      id: 'totalAssets',
      metric: '资产总计',
      cas: total('totalAssets'),
      ifrs: total('totalAssets'),
      mgmt: total('totalAssets'),
      note: '契约同源主体报表数汇总'
    },
    {
      id: 'totalLiabilities',
      metric: '负债合计',
      cas: total('totalLiabilities'),
      ifrs: total('totalLiabilities'),
      mgmt: total('totalLiabilities'),
      note: '含内部往来抵消'
    },
    {
      id: 'totalEquity',
      metric: '所有者权益合计',
      cas: total('totalEquity'),
      ifrs: total('totalEquity'),
      mgmt: total('totalEquity'),
      note: '权益抵消后含少数股东权益'
    },
    {
      id: 'revenue',
      metric: '营业收入',
      cas: total('revenue'),
      ifrs: total('revenue'),
      mgmt: total('revenue'),
      note: '内部交易收入已抵消'
    },
    {
      id: 'profit',
      metric: '净利润',
      cas: total('profit'),
      ifrs: total('profit'),
      mgmt: total('profit'),
      note: '契约暂未单独出具 IFRS 口径，按管理口径列示'
    }
  ]
  return {
    period: run?.periodNo || '',
    scope: upper(scope, 'CAS'),
    asOfDate: String(pick(run, ['completedAt'], '')).slice(0, 10),
    items,
    segments: [],
    summary: {
      revenue: total('revenue'),
      netProfit: total('profit'),
      assets: total('totalAssets'),
      segments: 0
    }
  }
}
