// 真实接口适配层：把 ecosystem/contracts/openapi/fin.yaml 的出参转换为组件视图模型，
// 并把组件表单字段翻译为契约入参。mock 模式不经过本层（mock 数据已按视图模型构造）。
// 契约文件由后端维护；字段命名存在 camelCase / 业务同义字段两种可能，这里做容错映射。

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

function normalizeCategory(value) {
  const text = String(value || '').toUpperCase()
  const map = {
    ASSET: 'ASSET',
    ASSETS: 'ASSET',
    LIABILITY: 'LIABILITY',
    LIABILITIES: 'LIABILITY',
    EQUITY: 'EQUITY',
    OWNER_EQUITY: 'EQUITY',
    COST: 'COST',
    PROFIT_LOSS: 'PROFIT_LOSS',
    PL: 'PROFIT_LOSS',
    INCOME: 'PROFIT_LOSS',
    REVENUE: 'PROFIT_LOSS',
    EXPENSE: 'PROFIT_LOSS'
  }
  return map[text] || 'ASSET'
}

function normalizeDirection(value) {
  const text = String(value || '').toUpperCase()
  if (text === 'CREDIT' || text === 'C' || text === '贷') {
    return 'CREDIT'
  }
  return 'DEBIT'
}

// 契约凭证状态为 DRAFT/SUBMITTED/REVIEWED/POSTED/REVERSED；
// 历史演示数据使用 PENDING 表示待审核，这里统一收敛到契约枚举。
function normalizeVoucherStatus(value) {
  const text = String(value || '').toUpperCase()
  return text === 'PENDING' ? 'SUBMITTED' : (text || 'DRAFT')
}

export function toAccount(node = {}) {
  const children = node.children || node.subAccounts || node.childrenAccounts || []
  const auxiliary = pick(node, ['auxiliary', 'auxiliaryTypes', 'auxiliaryAccounting', 'auxiliaryItems'], [])
  const opening = num(pick(node, ['opening', 'openingBalance', 'beginningBalance'], 0))
  const debit = num(pick(node, ['debit', 'periodDebit', 'currentDebit', 'debitAmount'], 0))
  const credit = num(pick(node, ['credit', 'periodCredit', 'currentCredit', 'creditAmount'], 0))
  const direction = normalizeDirection(pick(node, ['direction', 'balanceDirection', 'dcFlag'], 'DEBIT'))
  const explicitClosing = pick(node, ['closing', 'closingBalance', 'endingBalance'])
  return {
    id: String(pick(node, ['id', 'accountId'], '')),
    code: String(pick(node, ['code', 'accountCode', 'no'], '')),
    name: pick(node, ['name', 'accountName'], ''),
    category: normalizeCategory(pick(node, ['category', 'accountType', 'type'], 'ASSET')),
    direction,
    auxiliary: Array.isArray(auxiliary) ? auxiliary : [],
    remark: pick(node, ['remark', 'description', 'note'], ''),
    status: pick(node, ['status'], 'ACTIVE'),
    parentId: pick(node, ['parentId', 'parentAccountId'], ''),
    level: Number(pick(node, ['level'], 1)) || 1,
    isLeaf: node.leaf !== undefined ? Boolean(node.leaf) : children.length === 0,
    opening,
    debit,
    credit,
    closing: explicitClosing !== undefined
      ? num(explicitClosing)
      : round2(direction === 'DEBIT' ? opening + debit - credit : opening + credit - debit),
    children: children.map(toAccount)
  }
}

export function toAccountTree(payload) {
  const rawRoots = payload?.roots || payload?.tree || payload?.items || payload
  if (Array.isArray(rawRoots) && rawRoots.length) {
    return {
      period: payload?.period || '',
      roots: rawRoots.map(toAccount),
      items: listOf(payload).map(toAccount),
      totals: payload?.totals || null
    }
  }
  const roots = listOf(payload).map(toAccount)
  return { period: payload?.period || '', roots, items: roots, totals: payload?.totals || null }
}

export function toAccountList(payload) {
  return { items: listOf(payload).map(toAccount), total: Number(payload?.total) || listOf(payload).length }
}

export function toVoucher(voucher = {}) {
  const lines = listOf({ items: voucher.lines || voucher.entries || voucher.details || [] }).map((line, index) => ({
    id: String(pick(line, ['id', 'lineId'], `line_${index}`)),
    summary: pick(line, ['summary', 'digest', 'description'], ''),
    accountId: String(pick(line, ['accountId', 'account_id'], '')),
    accountCode: String(pick(line, ['accountCode', 'code', 'accountNo'], '')),
    accountName: pick(line, ['accountName', 'name'], ''),
    direction: normalizeDirection(pick(line, ['direction', 'balanceDirection'], 'DEBIT')),
    debit: num(pick(line, ['debit', 'debitAmount'], 0)),
    credit: num(pick(line, ['credit', 'creditAmount'], 0)),
    auxiliary: pick(line, ['auxiliary', 'auxiliaryItems', 'assist'], {})
  }))
  // 契约中辅助核算按维度平铺在分录上，组件按 {维度: 值} 渲染
  lines.forEach((line, index) => {
    const raw = (voucher.lines || [])[index] || {}
    if (!line.auxiliary || !Object.keys(line.auxiliary).length) {
      line.auxiliary = {
        LEGAL_ENTITY: raw.legalEntity,
        DEPARTMENT: raw.department,
        COST_CENTER: raw.costCenter,
        PROJECT: raw.project
      }
    }
  })
  const debitTotal = round2(lines.reduce((sum, line) => sum + line.debit, 0))
  const creditTotal = round2(lines.reduce((sum, line) => sum + line.credit, 0))
  const attachments = pick(voucher, ['attachments', 'attachmentList'], [])
  const attachment = pick(voucher, ['attachment'], null)
  const attachmentList = Array.isArray(attachments) && attachments.length
    ? attachments
    : (attachment ? [{
      name: pick(attachment, ['fileName', 'name'], '附件'),
      size: pick(attachment, ['sizeBytes', 'size'], 0)
    }] : [])
  return {
    id: String(pick(voucher, ['id', 'voucherId'], '')),
    no: pick(voucher, ['no', 'voucherNo', 'number'], ''),
    period: pick(voucher, ['periodId', 'period'], ''),
    periodNo: pick(voucher, ['periodNo'], ''),
    date: pick(voucher, ['date', 'voucherDate', 'bizDate'], ''),
    type: pick(voucher, ['type', 'voucherType', 'word'], '记'),
    status: normalizeVoucherStatus(pick(voucher, ['status'], 'DRAFT')),
    source: pick(voucher, ['source'], 'MANUAL'),
    sourceRef: pick(voucher, ['sourceRef'], ''),
    crossPeriod: pick(voucher, ['crossPeriod'], false),
    memo: pick(voucher, ['memo'], ''),
    summary: pick(voucher, ['summary', 'remark', 'description'], ''),
    createdBy: pick(voucher, ['createdByName', 'createdBy', 'creatorName'], ''),
    createdAt: pick(voucher, ['createdAt', 'createTime'], ''),
    reviewedBy: pick(voucher, ['reviewedByName', 'reviewedBy', 'reviewerName'], ''),
    reviewedAt: pick(voucher, ['reviewedAt', 'reviewTime'], ''),
    postedBy: pick(voucher, ['postedByName', 'postedBy', 'posterName'], ''),
    postedAt: pick(voucher, ['postedAt', 'postTime'], ''),
    reversedBy: pick(voucher, ['reversedByName', 'reversedBy'], ''),
    reversedAt: pick(voucher, ['reversedAt'], ''),
    reversalOf: pick(voucher, ['reversalOf', 'reversalVoucherId'], ''),
    attachments: attachmentList,
    lines,
    debitTotal: num(pick(voucher, ['debitTotal', 'totalDebit'], debitTotal)),
    creditTotal: num(pick(voucher, ['creditTotal', 'totalCredit'], creditTotal)),
    balanced: num(pick(voucher, ['debitTotal', 'totalDebit'], debitTotal)) === num(pick(voucher, ['creditTotal', 'totalCredit'], creditTotal))
  }
}

export function toVoucherPage(payload) {
  return {
    items: listOf(payload).map(toVoucher),
    total: Number(payload?.total) || 0,
    page: Number(payload?.page) || 1,
    size: Number(payload?.size) || 20
  }
}

export function toVoucherRequest(body = {}) {
  const lines = (body.lines || []).map(line => {
    const auxiliary = line.auxiliary || {}
    return {
      accountId: line.accountId || null,
      accountCode: line.accountCode || null,
      summary: (line.summary || '').trim(),
      debitAmount: num(line.debit),
      creditAmount: num(line.credit),
      legalEntity: auxiliary.LEGAL_ENTITY || null,
      department: auxiliary.DEPARTMENT || null,
      costCenter: auxiliary.COST_CENTER || null,
      project: auxiliary.PROJECT || null
    }
  })
  // 契约只承载单个附件元数据；界面为多附件占位，取第一份落库
  const attachment = (body.attachments || [])[0]
  return {
    voucherDate: body.date || body.voucherDate,
    periodId: body.period || body.periodId || null,
    summary: (body.summary || '').trim(),
    memo: body.memo || null,
    currency: body.currency || 'CNY',
    attachment: attachment
      ? {
        fileName: attachment.name || attachment.fileName,
        contentType: attachment.contentType || 'application/pdf',
        sizeBytes: Number(attachment.size || attachment.sizeBytes) || 0,
        storageKey: attachment.storageKey || `placeholder/${attachment.name || 'attachment.pdf'}`
      }
      : null,
    lines
  }
}

export function toAccountRequest(body = {}) {
  const category = String(body.category || 'ASSET').toUpperCase()
  return {
    code: (body.code || '').trim(),
    name: (body.name || '').trim(),
    parentId: body.parentId || null,
    // 界面把损益类合并展示，创建时按费用类科目落库
    accountType: category === 'PROFIT_LOSS' ? 'EXPENSE' : category,
    balanceDirection: normalizeDirection(body.direction),
    auxiliaryDimensions: body.auxiliary || []
  }
}

export function toAccountUpdate(body = {}) {
  return {
    name: (body.name || '').trim(),
    status: body.status || 'ACTIVE',
    auxiliaryDimensions: body.auxiliary || []
  }
}

export function toPeriod(period = {}) {
  const periodNo = pick(period, ['periodNo'], '')
  return {
    id: String(pick(period, ['id', 'period', 'periodId', 'code'], '')),
    name: pick(period, ['name', 'periodName', 'label'], periodNo),
    periodNo,
    status: pick(period, ['status'], 'OPEN'),
    startDate: pick(period, ['startDate', 'beginDate'], ''),
    endDate: pick(period, ['endDate'], ''),
    closedBy: pick(period, ['closedBy', 'closerName'], ''),
    closedAt: pick(period, ['closedAt', 'closeTime'], ''),
    voucherCount: Number(pick(period, ['voucherCount'], 0)) || 0,
    pendingCount: Number(pick(period, ['pendingCount', 'unreviewedCount'], 0)) || 0,
    draftCount: Number(pick(period, ['draftCount'], 0)) || 0,
    debitTotal: num(pick(period, ['debitTotal', 'totalDebit', 'periodDebit'], 0)),
    creditTotal: num(pick(period, ['creditTotal', 'totalCredit', 'periodCredit'], 0)),
    balanced: pick(period, ['balanced', 'trialBalanced'], true) !== false
  }
}

export function toPeriods(payload) {
  return { items: listOf(payload).map(toPeriod) }
}

function toOptions(list) {
  return (Array.isArray(list) ? list : []).map(item => ({
    value: pick(item, ['code', 'value'], ''),
    label: pick(item, ['label', 'name'], '')
  }))
}

export function toMetaOptions(payload = {}, periods = [], accounts = []) {
  const source = accounts.length ? accounts : (payload?.accounts || [])
  return {
    categories: toOptions(payload?.accountTypes),
    directions: toOptions(payload?.balanceDirections),
    auxiliaryTypes: toOptions(payload?.auxiliaryDimensionTypes),
    voucherStatuses: toOptions(payload?.voucherStatuses),
    periods: payload?.periods ? toPeriods(payload.periods).items : periods,
    // 凭证录入只能选启用状态的末级科目
    accounts: source
      .filter(item => item && item.isLeaf !== false && item.status !== 'DISABLED')
      .map(item => ({
        id: String(pick(item, ['id', 'accountId'], '')),
        code: String(pick(item, ['code', 'accountCode'], '')),
        name: pick(item, ['name', 'accountName'], ''),
        direction: normalizeDirection(pick(item, ['direction', 'balanceDirection'], 'DEBIT')),
        category: normalizeCategory(pick(item, ['category', 'accountType'], 'ASSET')),
        auxiliary: pick(item, ['auxiliary', 'auxiliaryDimensions', 'auxiliaryTypes'], [])
      }))
  }
}

// ---------------------------------------------------------------- 报表
// 契约口径：资产负债表 sections[].lines[].amount 为期末数（无年初数字段）；
// 利润表 sections[].lines 区分本期/本年累计；现金流量表按经营/投资/筹资三类活动归集；
// 科目余额表 balanced 即试算平衡结果。

function statementRows(lines = []) {
  return (Array.isArray(lines) ? lines : []).map(line => ({
    kind: 'row',
    code: pick(line, ['code'], ''),
    name: pick(line, ['name', 'label'], ''),
    closing: num(pick(line, ['amount', 'closing'], 0)),
    opening: undefined
  }))
}

function sectionOf(payload, code) {
  const sections = payload?.sections || []
  return sections.find(section => String(section.code || '').toUpperCase() === code)
}

export function toBalanceSheet(payload = {}) {
  const assets = statementRows(sectionOf(payload, 'ASSET')?.lines)
  const liabilities = statementRows(sectionOf(payload, 'LIABILITY')?.lines)
  const equity = statementRows(sectionOf(payload, 'EQUITY')?.lines)
  return {
    period: pick(payload, ['periodNo'], ''),
    currency: payload.currency || 'CNY',
    asOfDate: pick(payload, ['asOfDate'], ''),
    assets,
    liabilities,
    equity,
    totals: {
      assets: { closing: num(payload.totalAssets) },
      liabilities: { closing: num(payload.totalLiabilities) },
      equity: { closing: num(payload.totalEquity) },
      liabilitiesAndEquity: { closing: num(payload.totalLiabilitiesAndEquity) }
    },
    unclosedProfit: num(payload.unclosedProfit),
    balanced: payload.balanced !== false
  }
}

export function toIncomeStatement(payload = {}) {
  const rows = []
  ;(payload.sections || []).forEach(section => {
    rows.push({ kind: 'heading', name: section.name, current: 0, year: 0 })
    ;(section.lines || []).forEach(line => {
      rows.push({
        kind: 'row',
        code: line.code,
        name: line.name,
        current: num(line.currentAmount),
        year: num(line.yearAmount)
      })
    })
    rows.push({
      kind: 'subtotal',
      name: `${section.name}合计`,
      current: num(section.currentTotal),
      year: num(section.yearTotal)
    })
  })
  rows.push({
    kind: 'total',
    name: '净利润',
    current: num(payload.currentProfit),
    year: num(payload.yearProfit)
  })
  return {
    period: pick(payload, ['periodNo'], ''),
    rows,
    totals: {
      current: num(payload.currentProfit),
      year: num(payload.yearProfit)
    }
  }
}

export function toCashFlow(payload = {}) {
  const rows = []
  const group = (label, items, net, netLabel) => {
    rows.push({ kind: 'heading', name: label })
    ;(items || []).forEach(item => {
      rows.push({ kind: 'row', code: item.code, name: item.name, current: num(item.amount) })
    })
    rows.push({ kind: 'subtotal', name: netLabel, current: num(net) })
  }
  group('经营活动产生的现金流量', payload.operating, payload.operatingNet,
    '经营活动产生的现金流量净额')
  group('投资活动产生的现金流量', payload.investing, payload.investingNet,
    '投资活动产生的现金流量净额')
  group('筹资活动产生的现金流量', payload.financing, payload.financingNet,
    '筹资活动产生的现金流量净额')
  rows.push({ kind: 'total', name: '现金及现金等价物净增加额', current: num(payload.netIncrease) })
  return {
    period: pick(payload, ['periodNo'], ''),
    rows,
    totals: {
      netIncrease: num(payload.netIncrease),
      opening: num(payload.openingCash),
      closing: num(payload.closingCash)
    },
    balanced: payload.reconciled !== false
  }
}

export function toLedger(payload = {}) {
  const rows = (payload.accounts || []).map(row => ({
    accountId: String(pick(row, ['accountId'], '')),
    accountCode: String(pick(row, ['accountCode', 'code'], '')),
    accountName: pick(row, ['accountName', 'name'], ''),
    direction: normalizeDirection(pick(row, ['direction', 'balanceDirection'], 'DEBIT')),
    openingDebit: num(pick(row, ['openingDebit', 'beginDebit'], 0)),
    openingCredit: num(pick(row, ['openingCredit', 'beginCredit'], 0)),
    periodDebit: num(pick(row, ['periodDebit', 'debit'], 0)),
    periodCredit: num(pick(row, ['periodCredit', 'credit'], 0)),
    closingDebit: num(pick(row, ['closingDebit', 'endDebit'], 0)),
    closingCredit: num(pick(row, ['closingCredit', 'endCredit'], 0))
  }))
  const totals = {
    openingDebit: num(payload.totalOpeningDebit),
    openingCredit: num(payload.totalOpeningCredit),
    periodDebit: num(payload.totalPeriodDebit),
    periodCredit: num(payload.totalPeriodCredit),
    closingDebit: num(payload.totalClosingDebit),
    closingCredit: num(payload.totalClosingCredit)
  }
  const periodDiff = round2(totals.periodDebit - totals.periodCredit)
  return {
    period: pick(payload, ['periodNo'], ''),
    periodName: pick(payload, ['periodNo'], ''),
    rows,
    totals,
    balanced: payload.balanced !== false && periodDiff === 0
  }
}

export function toJournal(payload = {}) {
  const accountId = pick(payload, ['accountId'], '')
  const accountRow = (payload.accounts || []).find(row => row.accountId === accountId) || {}
  const rows = (payload.entries || []).map(row => ({
    date: pick(row, ['voucherDate', 'date'], ''),
    voucherId: pick(row, ['voucherId'], ''),
    voucherNo: pick(row, ['voucherNo', 'no'], ''),
    summary: pick(row, ['summary', 'digest'], ''),
    debit: num(pick(row, ['debitAmount', 'debit'], 0)),
    credit: num(pick(row, ['creditAmount', 'credit'], 0)),
    balance: num(pick(row, ['runningBalance', 'balance'], 0))
  }))
  const direction = normalizeDirection(pick(accountRow, ['balanceDirection', 'direction'], 'DEBIT'))
  const opening = round2(num(accountRow.openingDebit) - num(accountRow.openingCredit))
  return {
    period: pick(payload, ['periodNo'], ''),
    account: {
      code: pick(accountRow, ['accountCode'], ''),
      name: pick(accountRow, ['accountName'], ''),
      direction
    },
    opening,
    rows,
    totals: {
      debit: round2(rows.reduce((sum, row) => sum + row.debit, 0)),
      credit: round2(rows.reduce((sum, row) => sum + row.credit, 0)),
      balance: round2(num(accountRow.closingDebit) - num(accountRow.closingCredit))
    }
  }
}
