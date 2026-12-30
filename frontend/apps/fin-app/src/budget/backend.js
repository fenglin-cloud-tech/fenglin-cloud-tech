// 全面预算真实接口适配层：把 /api/fin/budget/** 出参转换为组件视图模型
// 契约见 ecosystem/contracts/openapi/fin.yaml 的「预算」部分：
// 后端以「预算版本」为资源（budgetNo + versionNo），一个 budgetNo 的多个版本
// 即界面上的「预算模型 + 版本列表」，因此这里按 budgetNo 分组得到模型视图。

import { budgetAlert, executionRate } from './constants'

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
  const number = Number(value)
  return Number.isFinite(number) ? round2(number) : 0
}

function normalizeLevel(value) {
  const text = String(value || '').toUpperCase()
  if (['PASS', 'OK', 'SUCCESS'].includes(text)) {
    return 'PASS'
  }
  if (['BLOCK', 'BLOCKED', 'ERROR', 'FAIL'].includes(text)) {
    return 'BLOCK'
  }
  return 'WARN'
}

function normalizeStatus(value, fallback = 'DRAFT') {
  const text = String(value || '').toUpperCase()
  return text || fallback
}

function toTotals(source, lines = []) {
  const fallback = lines.reduce((acc, line) => ({
    budget: acc.budget + line.budget,
    occupied: acc.occupied + line.occupied,
    actual: acc.actual + line.actual
  }), { budget: 0, occupied: 0, actual: 0 })
  const budget = source ? num(pick(source, ['budget', 'budgetAmount', 'totalBudget'], fallback.budget)) : round2(fallback.budget)
  const occupied = source ? num(pick(source, ['occupied', 'occupiedAmount', 'committedAmount', 'preoccupied'], fallback.occupied)) : round2(fallback.occupied)
  const actual = source ? num(pick(source, ['actual', 'actualAmount', 'executed'], fallback.actual)) : round2(fallback.actual)
  const used = round2(occupied + actual)
  return {
    budget,
    occupied,
    actual,
    used,
    available: round2(budget - used),
    rate: budget > 0 ? used / budget : 0
  }
}

export function toBudgetLine(line = {}) {
  const budget = num(pick(line, ['budget', 'budgetAmount', 'amount'], 0))
  const occupied = num(pick(line, ['occupied', 'occupiedAmount', 'preoccupied'], 0))
  const actual = num(pick(line, ['actual', 'actualAmount', 'executed'], 0))
  const base = {
    id: String(pick(line, ['id', 'lineId'], '')),
    templateId: String(pick(line, ['templateId', 'lineId', 'id'], '')),
    accountCode: String(pick(line, ['accountCode', 'accountNo', 'code'], '')),
    accountName: pick(line, ['accountName', 'account', 'name'], ''),
    department: pick(line, ['department', 'departmentName', 'dept'], ''),
    project: pick(line, ['project', 'projectName'], ''),
    period: pick(line, ['period', 'periodNo', 'budgetPeriod'], ''),
    memo: pick(line, ['memo', 'remark', 'note'], ''),
    budget,
    occupied,
    actual,
    available: round2(num(pick(line, ['available', 'remaining'], budget - occupied - actual)))
  }
  return {
    ...base,
    rate: executionRate(base),
    alert: budgetAlert(base)
  }
}

export function toBudgetChecks(payload) {
  return listOf(payload?.items || payload).map((item, index) => ({
    id: String(pick(item, ['id', 'checkId'], `check_${index}`)),
    rule: pick(item, ['rule', 'ruleName', 'name'], '预算检查'),
    level: normalizeLevel(pick(item, ['level', 'result', 'status'], 'WARN')),
    title: pick(item, ['title', 'name', 'ruleName'], '预算检查'),
    detail: pick(item, ['detail', 'message', 'description'], ''),
    target: pick(item, ['target', 'expected'], ''),
    value: pick(item, ['value', 'actual'], ''),
    source: pick(item, ['source', 'stage'], '')
  }))
}

export function toBudgetVariance(payload = {}) {
  const byDimension = listOf(payload.byDimension || payload.dimensions).map(item => {
    const budget = num(pick(item, ['budget', 'budgetAmount'], 0))
    const occupied = num(pick(item, ['occupied', 'occupiedAmount'], 0))
    const actual = num(pick(item, ['actual', 'actualAmount'], 0))
    const used = round2(occupied + actual)
    const row = {
      key: pick(item, ['key', 'department', 'label'], ''),
      label: pick(item, ['label', 'department', 'name'], ''),
      budget,
      occupied,
      actual,
      used,
      available: round2(budget - used),
      rate: budget > 0 ? used / budget : 0,
      lineCount: Number(pick(item, ['lineCount', 'count'], 0)) || 0
    }
    return { ...row, alert: budgetAlert(row) }
  })
  const alerts = listOf(payload.alerts).map(item => ({
    modelId: pick(item, ['modelId'], ''),
    modelName: pick(item, ['modelName'], ''),
    versionId: pick(item, ['versionId'], ''),
    versionNo: pick(item, ['versionNo'], ''),
    lineId: pick(item, ['lineId', 'id'], ''),
    title: pick(item, ['title', 'name'], '预算预警'),
    detail: pick(item, ['detail', 'message'], ''),
    level: String(pick(item, ['level', 'alertLevel'], 'warning')).toLowerCase(),
    tone: pick(item, ['tone'], 'warn'),
    rate: Number(pick(item, ['rate', 'executionRate'], 0)) || 0,
    budget: num(pick(item, ['budget'], 0)),
    used: num(pick(item, ['used'], 0)),
    project: pick(item, ['project'], '')
  }))
  const summarySource = payload.summary || {}
  return {
    byDimension,
    alerts,
    summary: {
      budget: num(pick(summarySource, ['budget', 'totalBudget'], 0)),
      used: num(pick(summarySource, ['used', 'executed'], 0)),
      available: num(pick(summarySource, ['available', 'remaining'], 0)),
      rate: Number(pick(summarySource, ['rate', 'executionRate'], 0)) || 0,
      alertCount: Number(pick(summarySource, ['alertCount'], alerts.length)) || alerts.length,
      exceededCount: Number(pick(summarySource, ['exceededCount'], 0)) || 0,
      warningCount: Number(pick(summarySource, ['warningCount'], 0)) || 0
    }
  }
}

function toVersionSummary(version = {}, model = {}) {
  const totals = toTotals(version.totals || version)
  return {
    id: String(pick(version, ['id', 'versionId'], '')),
    no: pick(version, ['no', 'versionNo', 'code'], ''),
    name: pick(version, ['name', 'versionName'], ''),
    status: normalizeStatus(pick(version, ['status'], 'DRAFT')),
    isCurrent: pick(version, ['isCurrent', 'current'], false) === true,
    createdBy: pick(version, ['createdBy', 'creatorName'], ''),
    createdAt: pick(version, ['createdAt'], ''),
    submittedAt: pick(version, ['submittedAt'], ''),
    approvedBy: pick(version, ['approvedBy', 'approverName'], ''),
    approvedAt: pick(version, ['approvedAt'], ''),
    lockedAt: pick(version, ['lockedAt'], ''),
    rejectReason: pick(version, ['rejectReason'], ''),
    note: pick(version, ['note', 'remark'], ''),
    modelId: pick(version, ['modelId'], model.id || ''),
    modelCode: pick(version, ['modelCode'], model.code || ''),
    modelName: pick(version, ['modelName'], model.name || ''),
    year: Number(pick(version, ['year'], model.year || 0)) || 0,
    scope: pick(version, ['scope'], model.scope || ''),
    dimensionKeys: pick(version, ['dimensionKeys', 'dimensions'], model.dimensionKeys || []),
    totals,
    executionRate: totals.rate,
    alertCount: Number(pick(version, ['alertCount'], 0)) || 0
  }
}

export function toBudgetModel(payload = {}) {
  const model = payload.model || payload
  const versions = listOf(payload.versions || payload.items).map(item => toVersionSummary(item, model))
  return {
    model: {
      id: String(pick(model, ['id', 'modelId'], '')),
      code: pick(model, ['code', 'modelCode'], ''),
      name: pick(model, ['name', 'modelName'], ''),
      year: Number(pick(model, ['year', 'budgetYear'], 0)) || 0,
      scope: pick(model, ['scope', 'orgScope'], ''),
      owner: pick(model, ['owner', 'ownerName'], ''),
      status: normalizeStatus(pick(model, ['status'], 'ACTIVE'), 'ACTIVE'),
      dimensionKeys: pick(model, ['dimensionKeys', 'dimensions'], []),
      description: pick(model, ['description', 'remark'], ''),
      createdAt: pick(model, ['createdAt'], '')
    },
    versions,
    currentVersionId: String(pick(payload, ['currentVersionId'], versions.find(item => item.isCurrent)?.id || ''))
  }
}

export function toBudgetVersions(payload) {
  const rows = listOf(payload)
  return { items: rows.map(item => toVersionSummary(item)), total: Number(payload?.total) || rows.length }
}

export function toBudgetVersion(payload = {}) {
  const versionSource = payload.version || payload
  const modelSource = payload.model || {}
  const model = {
    id: String(pick(modelSource, ['id', 'modelId'], versionSource.modelId || '')),
    code: pick(modelSource, ['code', 'modelCode'], versionSource.modelCode || ''),
    name: pick(modelSource, ['name', 'modelName'], versionSource.modelName || ''),
    year: Number(pick(modelSource, ['year'], versionSource.year || 0)) || 0,
    scope: pick(modelSource, ['scope'], versionSource.scope || ''),
    owner: pick(modelSource, ['owner', 'ownerName'], ''),
    status: normalizeStatus(pick(modelSource, ['status'], 'ACTIVE'), 'ACTIVE'),
    dimensionKeys: pick(modelSource, ['dimensionKeys', 'dimensions'], versionSource.dimensionKeys || []),
    description: pick(modelSource, ['description'], '')
  }
  const lines = listOf(payload.lines || payload.items).map(toBudgetLine)
  const totals = toTotals(payload.totals || versionSource.totals, lines)
  const version = {
    ...toVersionSummary({ ...versionSource, totals }, model),
    totals,
    executionRate: totals.rate
  }
  const varianceSource = payload.variance || {}
  const variance = toBudgetVariance({
    ...varianceSource,
    summary: varianceSource.summary || {
      budget: totals.budget,
      used: totals.used,
      available: totals.available,
      rate: totals.rate,
      alertCount: (varianceSource.alerts || []).length
    }
  })
  return {
    version,
    model,
    lines,
    totals,
    variance,
    checks: toBudgetChecks(payload.checks || payload.checkResults),
    timeline: listOf(payload.timeline).map(item => ({
      at: pick(item, ['at', 'time', 'createdAt'], ''),
      title: pick(item, ['title', 'action'], ''),
      by: pick(item, ['by', 'actor', 'operator'], ''),
      note: pick(item, ['note', 'remark'], '')
    }))
  }
}

export function toBudgetModels(payload) {
  const rows = listOf(payload)
  const items = rows.map(item => {
    const totals = toTotals(item.totals || item)
    return {
      id: String(pick(item, ['id', 'modelId'], '')),
      code: pick(item, ['code', 'modelCode'], ''),
      name: pick(item, ['name', 'modelName'], ''),
      year: Number(pick(item, ['year', 'budgetYear'], 0)) || 0,
      scope: pick(item, ['scope', 'orgScope'], ''),
      owner: pick(item, ['owner', 'ownerName'], ''),
      status: normalizeStatus(pick(item, ['status'], 'ACTIVE'), 'ACTIVE'),
      versionCount: Number(pick(item, ['versionCount'], 0)) || 0,
      currentVersionId: pick(item, ['currentVersionId'], ''),
      currentVersionNo: pick(item, ['currentVersionNo'], ''),
      currentStatus: normalizeStatus(pick(item, ['currentStatus'], 'DRAFT')),
      totals
    }
  })
  const summarySource = payload?.summary || {}
  return {
    items,
    total: Number(payload?.total) || items.length,
    summary: {
      modelCount: Number(pick(summarySource, ['modelCount'], items.length)) || items.length,
      versionCount: Number(pick(summarySource, ['versionCount'], 0)) || 0,
      pendingApproval: Number(pick(summarySource, ['pendingApproval'], 0)) || 0,
      totalBudget: num(pick(summarySource, ['totalBudget'], items.reduce((sum, item) => sum + item.totals.budget, 0)))
    }
  }
}

export function toBudgetDashboard(payload = {}) {
  const kpisSource = payload.kpis || payload.summary || {}
  const totalBudget = num(pick(kpisSource, ['totalBudget', 'budget'], 0))
  const occupied = num(pick(kpisSource, ['occupied', 'occupiedAmount'], 0))
  const actual = num(pick(kpisSource, ['actual', 'actualAmount'], 0))
  const used = round2(occupied + actual)
  return {
    asOfDate: pick(payload, ['asOfDate'], ''),
    year: Number(pick(payload, ['year'], 0)) || 0,
    currency: pick(payload, ['currency'], 'CNY'),
    kpis: {
      totalBudget,
      occupied,
      actual,
      available: num(pick(kpisSource, ['available'], totalBudget - used)),
      executionRate: Number(pick(kpisSource, ['executionRate', 'rate'], totalBudget > 0 ? used / totalBudget : 0)) || 0,
      warningCount: Number(pick(kpisSource, ['warningCount'], 0)) || 0,
      exceededCount: Number(pick(kpisSource, ['exceededCount'], 0)) || 0,
      pendingApproval: Number(pick(kpisSource, ['pendingApproval'], 0)) || 0,
      modelCount: Number(pick(kpisSource, ['modelCount'], 0)) || 0,
      versionCount: Number(pick(kpisSource, ['versionCount'], 0)) || 0
    },
    models: listOf(payload.models).map(item => ({
      id: pick(item, ['id', 'modelId'], ''),
      code: pick(item, ['code', 'modelCode'], ''),
      name: pick(item, ['name', 'modelName'], ''),
      year: Number(pick(item, ['year'], 0)) || 0,
      scope: pick(item, ['scope'], ''),
      owner: pick(item, ['owner', 'ownerName'], ''),
      status: normalizeStatus(pick(item, ['status'], 'ACTIVE'), 'ACTIVE'),
      currentVersionId: pick(item, ['currentVersionId'], ''),
      currentVersionNo: pick(item, ['currentVersionNo'], ''),
      currentStatus: normalizeStatus(pick(item, ['currentStatus'], 'DRAFT')),
      totals: toTotals(item.totals || item)
    })),
    alerts: toBudgetVariance({ alerts: payload.alerts }).alerts,
    checks: toBudgetChecks(payload.checks),
    trend: listOf(payload.trend).map(item => ({
      month: pick(item, ['month', 'period'], ''),
      budget: num(pick(item, ['budget'], 0)),
      actual: num(pick(item, ['actual', 'executed'], 0))
    }))
  }
}

export function toBudgetLinesRequest(body = {}) {
  const lines = Array.isArray(body.lines) ? body.lines : []
  return {
    items: lines.map(line => ({
      accountCode: line.accountCode || '',
      legalEntity: line.legalEntity || null,
      department: line.department || null,
      costCenter: line.costCenter || null,
      project: line.project || null,
      periodNo: line.periodNo || line.period || '',
      amount: num(line.budget)
    }))
  }
}

// ------------------------------------------------------------------ 契约映射
// 契约资源：GET /api/fin/budget/budgets（BudgetPage/Budget）、
// GET /api/fin/budget/budgets/{id}/variance（BudgetVarianceReport）。
// 契约没有「模型」资源：同一 budgetNo 的多个版本在界面上聚合为一个模型。

const PERIOD_TYPE_LABEL = { ANNUAL: '年度', QUARTERLY: '季度', MONTHLY: '月度' }

export function budgetScope(budget = {}) {
  const label = PERIOD_TYPE_LABEL[budget.periodType] || budget.periodType || ''
  return [label, budget.periodNo].filter(Boolean).join(' ')
}

export function budgetDimensionKeys(items = []) {
  const keys = []
  if ((items || []).some(item => item.department)) {
    keys.push('DEPARTMENT')
  }
  if ((items || []).some(item => item.project)) {
    keys.push('PROJECT')
  }
  if ((items || []).some(item => item.periodNo)) {
    keys.push('PERIOD')
  }
  if ((items || []).some(item => item.legalEntity)) {
    keys.push('LEGAL_ENTITY')
  }
  if ((items || []).some(item => item.costCenter)) {
    keys.push('COST_CENTER')
  }
  return keys
}

/** 契约 Budget → 版本摘要（BudgetStatus：DRAFT/SUBMITTED/APPROVED/LOCKED） */
export function toBudgetVersionSummary(budget = {}, model = {}) {
  const totals = toTotals(budget.summary || budget)
  return {
    id: String(pick(budget, ['id'], '')),
    no: budget.versionNo ? `V${budget.versionNo}` : '',
    name: pick(budget, ['name'], ''),
    status: normalizeStatus(budget.status, 'DRAFT'),
    isCurrent: budget.isCurrent === true,
    createdBy: pick(budget, ['createdByName', 'createdBy'], ''),
    createdAt: pick(budget, ['createdAt'], ''),
    submittedAt: pick(budget, ['submittedAt'], ''),
    approvedBy: pick(budget, ['approvedByName', 'approvedBy'], ''),
    approvedAt: pick(budget, ['approvedAt'], ''),
    lockedAt: pick(budget, ['lockedAt'], ''),
    rejectReason: '',
    note: pick(budget, ['description'], ''),
    modelId: pick(budget, ['budgetNo'], model.id || ''),
    modelCode: pick(budget, ['budgetNo'], model.code || ''),
    modelName: pick(budget, ['name'], model.name || ''),
    year: Number(pick(budget, ['fiscalYear'], model.year || 0)) || 0,
    scope: budgetScope(budget),
    dimensionKeys: budgetDimensionKeys(budget.items),
    totals,
    executionRate: totals.rate,
    alertCount: Number(pick(budget, ['alertCount'], 0)) || 0
  }
}

function currentBudget(versions = []) {
  const byVersion = [...versions].sort((a, b) => Number(a.versionNo || 0) - Number(b.versionNo || 0))
  const locked = [...byVersion].reverse().find(item => item.status === 'LOCKED')
  if (locked) {
    return locked
  }
  const approved = [...byVersion].reverse().find(item => item.status === 'APPROVED')
  return approved || byVersion[byVersion.length - 1] || null
}

function modelOf(versions = []) {
  const current = currentBudget(versions)
  const latest = versions[0] || {}
  const totals = toTotals(current?.summary || {})
  return {
    id: String(pick(latest, ['budgetNo'], '')),
    code: pick(latest, ['budgetNo'], ''),
    name: pick(latest, ['name'], ''),
    year: Number(pick(latest, ['fiscalYear'], 0)) || 0,
    scope: budgetScope(latest),
    owner: pick(latest, ['createdByName', 'createdBy'], ''),
    status: current && ['APPROVED', 'LOCKED'].includes(current.status) ? 'ACTIVE' : 'DRAFT',
    dimensionKeys: budgetDimensionKeys(latest.items),
    description: pick(latest, ['description'], ''),
    createdAt: pick(latest, ['createdAt'], ''),
    versionCount: versions.length,
    currentVersionId: String(pick(current, ['id'], '')),
    currentVersionNo: current?.versionNo ? `V${current.versionNo}` : '',
    currentStatus: normalizeStatus(current?.status, 'DRAFT'),
    totals
  }
}

function groupBudgets(payload) {
  const groups = new Map()
  listOf(payload).forEach(budget => {
    const key = budget.budgetNo || budget.id
    if (!key) {
      return
    }
    if (!groups.has(key)) {
      groups.set(key, [])
    }
    groups.get(key).push(budget)
  })
  groups.forEach(rows => rows.sort((a, b) => Number(b.versionNo || 0) - Number(a.versionNo || 0)))
  return groups
}

/** GET /api/fin/budget/budgets → 模型列表（按 budgetNo 聚合版本） */
export function toBudgetModelsFromBudgets(payload) {
  const groups = groupBudgets(payload)
  const models = [...groups.values()].map(modelOf)
  const versionCount = models.reduce((sum, item) => sum + item.versionCount, 0)
  const pendingApproval = [...groups.values()]
    .flat()
    .filter(item => item.status === 'SUBMITTED').length
  return {
    items: models,
    total: models.length,
    summary: {
      modelCount: models.length,
      versionCount,
      pendingApproval,
      totalBudget: round2(models.reduce((sum, item) => sum + item.totals.budget, 0))
    }
  }
}

/** GET /api/fin/budget/budgets（按 budgetNo 过滤）→ 模型详情 + 版本列表 */
export function toBudgetModelFromBudgets(payload, budgetNo) {
  const groups = groupBudgets(payload)
  const versions = groups.get(budgetNo)
    || groups.get([...groups.keys()].find(key => key === budgetNo) || '')
    || []
  const model = versions.length ? modelOf(versions) : {
    id: budgetNo,
    code: budgetNo,
    name: '',
    year: 0,
    scope: '',
    owner: '',
    status: 'DRAFT',
    dimensionKeys: [],
    description: '',
    createdAt: '',
    versionCount: 0,
    currentVersionId: '',
    currentVersionNo: '',
    currentStatus: 'DRAFT',
    totals: toTotals({})
  }
  const current = currentBudget(versions)
  return {
    model,
    versions: versions.map(item =>
      toBudgetVersionSummary({ ...item, isCurrent: item.id === current?.id }, model)),
    currentVersionId: String(pick(current, ['id'], ''))
  }
}

function lineOfVariance(item = {}) {
  return {
    id: String(pick(item, ['itemId', 'id'], '')),
    templateId: String(pick(item, ['itemId', 'id'], '')),
    accountCode: pick(item, ['accountCode'], ''),
    accountName: pick(item, ['accountName'], ''),
    legalEntity: pick(item, ['legalEntity'], ''),
    department: pick(item, ['department'], ''),
    costCenter: pick(item, ['costCenter'], ''),
    project: pick(item, ['project'], ''),
    period: pick(item, ['periodNo'], ''),
    periodNo: pick(item, ['periodNo'], ''),
    memo: '',
    budget: num(pick(item, ['budgetAmount', 'amount'], 0)),
    occupied: num(pick(item, ['committedAmount'], 0)),
    actual: num(pick(item, ['actualAmount'], 0)),
    available: num(pick(item, ['availableAmount'], 0))
  }
}

/** 差异报告 → 部门维度差异 + 条目级预警 */
export function toBudgetVarianceFromReport(report = {}) {
  const rows = listOf(report.items)
  const groups = new Map()
  rows.forEach(item => {
    const key = item.department || 'UNASSIGNED'
    if (!groups.has(key)) {
      groups.set(key, {
        key,
        label: item.department || '未分配部门',
        budget: 0,
        occupied: 0,
        actual: 0,
        lineCount: 0
      })
    }
    const group = groups.get(key)
    group.budget = round2(group.budget + num(item.budgetAmount))
    group.occupied = round2(group.occupied + num(item.committedAmount))
    group.actual = round2(group.actual + num(item.actualAmount))
    group.lineCount += 1
  })
  const byDimension = [...groups.values()].map(item => {
    const used = round2(item.occupied + item.actual)
    const row = {
      ...item,
      used,
      available: round2(item.budget - used),
      rate: item.budget > 0 ? used / item.budget : 0
    }
    return { ...row, alert: budgetAlert(row) }
  })
  const alerts = rows
    .filter(item => item.alertLevel)
    .map(item => {
      const used = num(item.usedAmount)
      const budget = num(item.budgetAmount)
      const level = String(item.alertLevel).toUpperCase() === 'EXCEEDED' ? 'exceeded' : 'warning'
      return {
        modelId: report.budgetNo || '',
        modelName: report.name || '',
        versionId: report.budgetId || '',
        versionNo: '',
        lineId: String(pick(item, ['itemId'], '')),
        title: `${item.accountCode || ''} ${item.accountName || ''}`.trim() || '预算预警',
        detail: level === 'exceeded'
          ? `预算超支：已用 ${used}，预算 ${budget}`
          : `预算预警：使用率 ${(num(item.usageRate) * 100).toFixed(2)}%，已用 ${used}，预算 ${budget}`,
        level,
        tone: level === 'exceeded' ? 'danger' : 'warn',
        rate: num(item.usageRate),
        budget,
        used,
        project: item.project || item.department || ''
      }
    })
  const exceededCount = alerts.filter(item => item.level === 'exceeded').length
  return {
    byDimension,
    alerts,
    summary: {
      budget: num(report.budgetAmount),
      used: num(report.usedAmount),
      available: num(report.availableAmount),
      rate: num(report.usageRate),
      alertCount: Number(report.alertCount) || alerts.length,
      exceededCount,
      warningCount: alerts.length - exceededCount
    }
  }
}

/**
 * 预算检查结果：契约只提供单次预算检查接口（POST /api/fin/budget/check，供费用/应付调用），
 * 没有「按版本返回规则清单」的端点，因此这里按契约字段在适配层生成提交前检查项。
 */
export function toBudgetChecksFromReport(budget = {}, report = {}) {
  const rows = listOf(report.items)
  const total = num(report.budgetAmount)
  const rate = num(report.usageRate)
  const checks = []
  const push = (id, level, title, detail, target, value, source) => {
    checks.push({ id, rule: title, level, title, detail, target, value, source })
  }
  push('budget-total', total > 0 ? 'PASS' : 'BLOCK', '预算总额检查',
    total > 0 ? `预算总额 ${total} 元，可用于执行控制` : '预算总额为 0，无法作为执行基线',
    '> 0', String(total), '预算版本')
  const zeroRows = rows.filter(item => num(item.budgetAmount) <= 0)
  push('budget-zero', zeroRows.length ? 'BLOCK' : 'PASS', '零预算明细检查',
    zeroRows.length ? `${zeroRows.length} 条预算项金额为 0` : '所有预算项金额均大于 0',
    '0 条零预算', `${zeroRows.length} 条`, '预算项')
  const level = rate >= 1 ? 'BLOCK' : rate >= 0.9 ? 'WARN' : 'PASS'
  push('budget-usage', level, '执行率检查',
    level === 'BLOCK' ? `执行率 ${(rate * 100).toFixed(2)}%，已超出预算`
      : level === 'WARN' ? `执行率 ${(rate * 100).toFixed(2)}%，接近预算上限`
        : `执行率 ${(rate * 100).toFixed(2)}%，处于安全区间`,
    '< 90%', `${(rate * 100).toFixed(2)}%`, '预算执行')
  const missingDept = rows.filter(item => !item.department).length
  push('budget-dimension', missingDept ? 'WARN' : 'PASS', '维度完整性检查',
    missingDept ? `${missingDept} 条预算项缺少部门维度` : '法人 / 部门 / 成本中心 / 项目维度完整',
    '维度齐全', missingDept ? `${missingDept} 条缺失` : '齐全', '预算项')
  const description = String(budget.description || '').trim()
  push('budget-memo', description ? 'PASS' : 'WARN', '编制说明检查',
    description ? '已填写编制说明' : '未填写编制说明，建议补充口径与依据',
    '非空', description ? '已填写' : '未填写', '预算版本')
  return checks
}

export function toBudgetTimeline(budget = {}) {
  const rows = [
    { at: budget.createdAt, title: '预算编制', by: budget.createdByName || budget.createdBy },
    { at: budget.submittedAt, title: '提交审批', by: budget.submittedByName || budget.submittedBy },
    { at: budget.approvedAt, title: '审批通过', by: budget.approvedByName || budget.approvedBy },
    { at: budget.lockedAt, title: '锁定执行基线', by: budget.lockedByName || budget.lockedBy }
  ]
  return rows.filter(item => item.at).map(item => ({
    at: item.at,
    title: item.title,
    by: item.by || '',
    note: budget.description || ''
  }))
}

/** GET /budgets/{id} + GET /budgets/{id}/variance → 版本详情视图 */
export function toBudgetVersionDetail(budget = {}, report = {}, group = []) {
  const versions = (group || []).length ? group : [budget]
  const current = currentBudget(versions)
  const model = modelOf(versions)
  const versionSource = { ...budget, isCurrent: budget.id === current?.id }
  const version = toBudgetVersionSummary(versionSource, model)
  const rows = listOf(report.items)
  const lines = rows.length
    ? rows.map(lineOfVariance).map(item => ({ ...item, rate: executionRate(item), alert: budgetAlert(item) }))
    : listOf(budget.items).map(item => {
      const line = lineOfVariance({
        itemId: item.id,
        accountCode: item.accountCode,
        accountName: item.accountName,
        legalEntity: item.legalEntity,
        department: item.department,
        costCenter: item.costCenter,
        project: item.project,
        periodNo: item.periodNo,
        budgetAmount: item.amount
      })
      return { ...line, rate: executionRate(line), alert: budgetAlert(line) }
    })
  const totals = toTotals(report.items ? report : budget.summary || budget, lines)
  const variance = toBudgetVarianceFromReport(report)
  variance.alerts = variance.alerts.map(item => ({
    ...item,
    modelId: model.id,
    modelName: model.name,
    versionId: budget.id,
    versionNo: version.no
  }))
  return {
    version: { ...version, totals, executionRate: totals.rate },
    model,
    lines,
    totals,
    variance,
    checks: toBudgetChecksFromReport(budget, report),
    timeline: toBudgetTimeline(budget)
  }
}

/** 每个 budgetNo 的当前执行版本 ID（LOCKED 优先，其次 APPROVED，最后最新版本） */
export function budgetCurrentIds(payload) {
  const result = {}
  groupBudgets(payload).forEach((versions, key) => {
    const current = currentBudget(versions)
    if (current) {
      result[key] = String(current.id)
    }
  })
  return result
}

export function toBudgetVersionsFromBudgets(payload) {
  const rows = listOf(payload)
  const groups = groupBudgets(payload)
  const currentByNo = new Map()
  groups.forEach((versions, key) => {
    currentByNo.set(key, currentBudget(versions)?.id)
  })
  const items = rows.map(item => toBudgetVersionSummary({
    ...item,
    isCurrent: item.id === currentByNo.get(item.budgetNo)
  }, { id: item.budgetNo, code: item.budgetNo, name: item.name, year: item.fiscalYear }))
  return { items, total: Number(payload?.total) || items.length }
}

/** 预算看板：由预算版本 + 当前版本差异报告聚合 */
export function toBudgetDashboardFromBudgets(payload, reports = {}) {
  const groups = groupBudgets(payload)
  const models = [...groups.values()].map(modelOf)
  const rows = listOf(payload)
  const currentIds = new Set(Object.values(budgetCurrentIds(payload)))
  const currentRows = rows.filter(item => currentIds.has(String(item.id)))
  const totals = currentRows.reduce((acc, item) => {
    const summary = item.summary || {}
    return {
      budget: round2(acc.budget + num(summary.budgetAmount)),
      occupied: round2(acc.occupied + num(summary.committedAmount)),
      actual: round2(acc.actual + num(summary.actualAmount))
    }
  }, { budget: 0, occupied: 0, actual: 0 })
  const alerts = []
  const checks = []
  const trendMap = new Map()
  models.forEach(model => {
    const report = reports[model.currentVersionId]
    if (!report) {
      return
    }
    const variance = toBudgetVarianceFromReport(report)
    variance.alerts.forEach(alert => {
      alerts.push({ ...alert, modelId: model.id, modelName: model.name, versionNo: model.currentVersionNo })
    })
    const currentBudgetRow = groups.get(model.id)?.find(item => item.id === model.currentVersionId) || {}
    toBudgetChecksFromReport(currentBudgetRow, report)
      .filter(item => item.level !== 'PASS')
      .forEach(item => checks.push(item))
    listOf(report.items).forEach(item => {
      const key = item.periodNo || ''
      if (!trendMap.has(key)) {
        trendMap.set(key, { month: key, budget: 0, actual: 0 })
      }
      const row = trendMap.get(key)
      row.budget = round2(row.budget + num(item.budgetAmount))
      row.actual = round2(row.actual + num(item.usedAmount))
    })
  })
  const used = round2(totals.occupied + totals.actual)
  return {
    asOfDate: new Date().toISOString().slice(0, 10),
    year: models[0]?.year || new Date().getFullYear(),
    currency: 'CNY',
    kpis: {
      totalBudget: totals.budget,
      occupied: totals.occupied,
      actual: totals.actual,
      available: round2(totals.budget - used),
      executionRate: totals.budget > 0 ? used / totals.budget : 0,
      warningCount: alerts.filter(item => item.level !== 'exceeded').length,
      exceededCount: alerts.filter(item => item.level === 'exceeded').length,
      pendingApproval: rows.filter(item => item.status === 'SUBMITTED').length,
      modelCount: models.length,
      versionCount: rows.length
    },
    models,
    alerts,
    checks,
    trend: [...trendMap.values()].sort((a, b) => String(a.month).localeCompare(String(b.month)))
  }
}

