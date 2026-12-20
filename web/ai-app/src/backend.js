// 真实接口适配层：契约事实源为 ecosystem/contracts/openapi/ai.yaml（FL-DAI-04）。
// api.js 按契约聚合请求，本文件只做「契约字段 → 页面视图模型」的映射，
// 后端业务语义不得在此改写；契约未提供的字段统一置为 null / 空数组，由视图降级展示。

const ALGORITHM_LABELS = {
  MOVING_AVERAGE: '移动平均',
  EXPONENTIAL_SMOOTHING: '指数平滑',
  LINEAR_REGRESSION: '线性回归'
}

const TARGET_LABELS = {
  SALES: '销售收入',
  CASHFLOW: '经营现金流'
}

const SUBJECT_LABELS = {
  CUSTOMER: '客户',
  MATERIAL: '物料',
  REGION: '区域',
  WAREHOUSE: '仓库',
  TOTAL: '总账'
}

const SERIES_LABELS = {
  REVENUE: '营业收入',
  COST: '成本',
  INVENTORY: '库存',
  COLLECTION: '回款'
}

const DOC_TYPE_LABELS = {
  EXPENSE: '报销单',
  INVOICE: '发票',
  CONTRACT: '合同'
}

const SEVERITY_LEVEL = {
  HIGH: 'P1',
  MEDIUM: 'P2',
  LOW: 'P3'
}

// 预警状态 → 页面状态：契约 OPEN/ACKNOWLEDGED/CLOSED
const ALERT_STATUS = {
  OPEN: 'OPEN',
  ACKNOWLEDGED: 'FOLLOWING',
  CLOSED: 'RESOLVED'
}

// 异常事件只区分待确认 / 已确认 / 已忽略
const ANOMALY_STATUS = {
  OPEN: 'OPEN',
  ACKNOWLEDGED: 'CONFIRMED',
  CLOSED: 'IGNORED'
}

const AUDIT_ACTION_LABELS = {
  APPROVE: '通过',
  RETURN: '退回',
  ESCALATE: '转人工'
}

function text(value, fallback = '') {
  return value === null || value === undefined ? fallback : String(value)
}

function numberOr(value, fallback = 0) {
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : fallback
}

function numberOrNull(value) {
  if (value === null || value === undefined || value === '') {
    return null
  }
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : null
}

function round(value, digits = 2) {
  const factor = Math.pow(10, digits)
  return Math.round(numberOr(value) * factor) / factor
}

function normalizeLevel(value) {
  const level = text(value, 'LOW').toUpperCase()
  return ['HIGH', 'MEDIUM', 'LOW'].includes(level) ? level : 'MEDIUM'
}

function durationMs(from, to) {
  const start = Date.parse(from || '')
  const end = Date.parse(to || '')
  if (Number.isNaN(start) || Number.isNaN(end) || end < start) {
    return null
  }
  return end - start
}

function latestByCreatedAt(rows) {
  return [...rows].sort((left, right) =>
    (Date.parse(right.createdAt || right.completedAt || '') || 0)
    - (Date.parse(left.createdAt || left.completedAt || '') || 0))[0] || null
}

// ---------------------------------------------------------------- 智能预测

function toModelView(profile, runs) {
  const id = text(profile.code || profile.id)
  const matched = runs.filter(run => run.modelCode === id || run.algorithm === profile.algorithm)
  const latest = latestByCreatedAt(matched)
  return {
    id,
    name: text(profile.name, id || text(profile.algorithm)),
    family: ALGORITHM_LABELS[profile.algorithm] || text(profile.algorithm, '时序模型'),
    accuracy: numberOrNull(latest?.accuracyRate),
    mape: numberOrNull(latest?.mape),
    rmse: null,
    coverage: null,
    status: profile.status === 'INACTIVE' ? 'INACTIVE' : 'READY',
    description: text(profile.description),
    trainedAt: text(latest?.completedAt || profile.updatedAt)
  }
}

function deriveModels(profiles, runs) {
  if (profiles.length) {
    return profiles.map(profile => toModelView(profile, runs))
  }
  const seen = new Set()
  return runs
    .filter(run => {
      const key = text(run.modelCode || run.algorithm)
      if (!key || seen.has(key)) {
        return false
      }
      seen.add(key)
      return true
    })
    .map(run => ({
      id: text(run.modelCode || run.algorithm),
      name: text(run.modelCode || ALGORITHM_LABELS[run.algorithm], run.algorithm),
      family: ALGORITHM_LABELS[run.algorithm] || text(run.algorithm),
      accuracy: numberOrNull(run.accuracyRate),
      mape: numberOrNull(run.mape),
      rmse: null,
      coverage: null,
      status: 'READY',
      description: '',
      trainedAt: text(run.completedAt)
    }))
}

function deriveDimensions(runs) {
  const seen = new Set()
  const options = [{ value: 'ALL', label: '默认预测对象' }]
  runs.forEach(run => {
    const value = `${run.subjectType}:${run.subjectId}`
    if (!run.subjectId || seen.has(value)) {
      return
    }
    seen.add(value)
    options.push({
      value,
      label: `${text(run.subjectName, run.subjectId)}（${SUBJECT_LABELS[run.subjectType] || run.subjectType}）`
    })
  })
  return options
}

function toForecastRunView(run, models) {
  if (!run) {
    return null
  }
  const model = models.find(item => item.id === run.modelCode)
  return {
    id: text(run.id),
    metric: run.targetType === 'CASHFLOW' ? 'cashflow' : 'sales',
    dimension: `${run.subjectType}:${run.subjectId}`,
    dimensionLabel: text(run.subjectName, run.subjectId),
    modelId: text(run.modelCode),
    modelName: model?.name || text(run.modelCode, run.algorithm),
    periods: numberOr(run.horizon, 3),
    at: text(run.completedAt || run.createdAt),
    by: text(run.operatorName || run.operatorId, '—'),
    status: run.status === 'FAILED' ? 'FAILED' : 'SUCCESS',
    durationMs: durationMs(run.createdAt, run.completedAt),
    message: `${text(run.runNo)} · ${ALGORITHM_LABELS[run.algorithm] || run.algorithm}`
      + ` · 回测 MAPE ${run.mape === null || run.mape === undefined ? '—' : run.mape}%`
  }
}

/**
 * 预测总览：模型配置 + 历史批次 + 批次详情（预测点 / 回测样本）+ 准确率。
 * 契约中预测点只含未来期，历史实际值来自 backtest 样本。
 */
export function toForecastOverview({ models: profiles = [], runs = [], detail = null,
  accuracy = null, query = {} } = {}) {
  const models = deriveModels(profiles, runs)
  const run = detail?.run || null
  const historyPoints = (detail?.backtest || []).map(item => ({
    period: text(item.period),
    label: text(item.period).slice(2),
    actual: numberOrNull(item.actual),
    fitted: numberOrNull(item.predicted),
    forecast: null,
    lower: null,
    upper: null,
    errorRate: numberOrNull(item.errorRate),
    isFuture: false
  }))
  const futurePoints = (detail?.points || []).map(item => ({
    period: text(item.period),
    label: text(item.period).slice(2),
    actual: numberOrNull(item.actualValue),
    fitted: null,
    forecast: numberOrNull(item.forecastValue),
    lower: numberOrNull(item.lowerBound),
    upper: numberOrNull(item.upperBound),
    errorRate: null,
    isFuture: true
  }))
  const series = [...historyPoints, ...futurePoints]
  const first = futurePoints[0] || null
  const second = futurePoints[1] || null
  return {
    metric: {
      key: query.metric === 'cashflow' || run?.targetType === 'CASHFLOW' ? 'cashflow' : 'sales',
      label: TARGET_LABELS[run?.targetType || (query.metric === 'cashflow' ? 'CASHFLOW' : 'SALES')],
      unit: '元',
      format: 'currency'
    },
    dimension: run ? `${run.subjectType}:${run.subjectId}` : text(query.dimension, 'ALL'),
    dimensionLabel: text(run?.subjectName, run?.subjectId, '全集团'),
    periods: numberOr(run?.horizon, numberOr(query.periods, 3)),
    modelId: text(run?.modelCode, query.modelId || models[0]?.id || ''),
    dimensions: deriveDimensions(runs),
    periodsOptions: [3, 6, 9, 12].filter(item => item <= 12),
    models,
    series,
    backtest: {
      samples: (detail?.backtest || []).length,
      mape: numberOrNull(run?.mape),
      rmse: null,
      coverage: null,
      points: historyPoints.map(item => ({
        period: item.period,
        actual: item.actual,
        fitted: item.fitted,
        errorRate: item.errorRate
      }))
    },
    summary: {
      nextPeriod: text(first?.period),
      forecastValue: numberOrNull(first?.forecast),
      lower: numberOrNull(first?.lower),
      upper: numberOrNull(first?.upper),
      yoy: null,
      cumulative3: round(futurePoints.slice(0, 3).reduce((sum, item) => sum + numberOr(item.forecast), 0)),
      confidence: run?.confidenceLevel === null || run?.confidenceLevel === undefined
        ? null
        : Math.round(numberOr(run.confidenceLevel) * 100),
      accuracy: accuracy ? numberOrNull(accuracy.accuracyRate) : numberOrNull(run?.accuracyRate),
      biasRate: accuracy ? numberOrNull(accuracy.biasRate) : numberOrNull(run?.biasRate),
      secondPeriod: text(second?.period)
    },
    run: toForecastRunView(run, models),
    updatedAt: text(run?.completedAt || run?.createdAt)
  }
}

export function toForecastRunResult({ overview } = {}) {
  return {
    run: overview?.run || null,
    overview
  }
}

// ---------------------------------------------------------------- 风险预警

function toChurnFeature(item = {}) {
  const contribution = numberOr(item.contribution)
  return {
    key: text(item.code),
    label: text(item.label, item.code),
    unit: '',
    benchmark: `权重 ${round(numberOr(item.weight) * 100, 0)}%`,
    value: numberOrNull(item.dimensionScore),
    impact: numberOr(item.dimensionScore) >= 40 ? 'RISK' : 'SAFE',
    contribution: round(contribution, 2),
    note: text(item.value)
  }
}

function churnReasons(features) {
  return features
    .filter(item => item.value !== null && item.value >= 40)
    .map(item => `${item.label}：${item.note || '—'}（维度风险分 ${round(item.value, 1)}）`)
}

export function toRiskCustomer(item = {}, alert = null) {
  const features = (item.features || []).map(toChurnFeature)
  return {
    id: text(item.customerId),
    name: text(item.customerName),
    shortName: text(item.customerName),
    industry: '',
    region: text(item.region),
    owner: '',
    level: normalizeLevel(item.level),
    churnScore: round(item.score, 2),
    healthScore: null,
    arr: null,
    contractStart: '',
    contractEnd: '',
    renewalDays: null,
    seats: null,
    activeUsers: null,
    lastActiveAt: '',
    openTickets: numberOrNull(item.ticketCount),
    nps: null,
    status: ALERT_STATUS[alert?.status] || 'OPEN',
    tags: [],
    features,
    reasons: churnReasons(features),
    suggestions: [],
    contacts: [],
    followUps: [],
    orderCountRecent: numberOrNull(item.orderCountRecent),
    orderCountPrevious: numberOrNull(item.orderCountPrevious),
    amountRecent: numberOrNull(item.amountRecent),
    amountPrevious: numberOrNull(item.amountPrevious),
    complaintCount: numberOrNull(item.complaintCount),
    ticketCount: numberOrNull(item.ticketCount),
    lastOrderPeriod: text(item.lastOrderPeriod),
    modelCode: text(item.modelCode),
    updatedAt: text(item.evaluatedAt)
  }
}

function buildBoard(customers) {
  const total = customers.length || 1
  return ['HIGH', 'MEDIUM', 'LOW'].map(level => {
    const focus = customers.filter(item => item.level === level)
    return {
      level,
      label: level === 'HIGH' ? '高风险' : level === 'MEDIUM' ? '中风险' : '低风险',
      tone: level === 'HIGH' ? 'danger' : level === 'MEDIUM' ? 'warn' : 'ok',
      count: focus.length,
      share: Math.round(focus.length / total * 1000) / 10,
      arr: null,
      avgScore: focus.length
        ? round(focus.reduce((sum, item) => sum + item.churnScore, 0) / focus.length, 1)
        : 0
    }
  })
}

function buildDrivers(customers) {
  const order = ['activity', 'frequency', 'decline', 'complaint']
  const features = customers.flatMap(item => item.features)
  return order
    .map(code => {
      const rows = features.filter(item => item.key === code)
      if (!rows.length) {
        return null
      }
      const contribution = rows.reduce((sum, item) => sum + item.contribution, 0) / rows.length
      return {
        key: code,
        label: rows[0].label,
        contribution: round(contribution, 1),
        benchmark: rows[0].benchmark,
        impact: contribution >= 10 ? 'RISK' : 'SAFE',
        riskCount: rows.filter(item => item.value !== null && item.value >= 40).length
      }
    })
    .filter(Boolean)
}

export function toRiskOverview({ churn = [], alerts = [] } = {}) {
  const alertOf = customerId => alerts
    .filter(item => item.riskType === 'CHURN' && item.subjectId === customerId)
    .sort((left, right) => (Date.parse(right.detectedAt || '') || 0)
      - (Date.parse(left.detectedAt || '') || 0))[0] || null
  const items = churn.map(item => toRiskCustomer(item, alertOf(item.customerId)))
  return {
    items,
    total: items.length,
    board: buildBoard(items),
    drivers: buildDrivers(items),
    owners: [],
    updatedAt: items.length ? text(items[0].updatedAt) : ''
  }
}

export function toRiskCustomerDetail(item = {}, alert = null) {
  return toRiskCustomer(item, alert)
}

// ---------------------------------------------------------------- 经营异常

export function anomalyKey(point = {}) {
  return `${point.seriesType}:${point.subjectId}:${point.period}`
}

export function toAnomaly(point = {}, alert = null) {
  const deviation = round(numberOr(point.deviationRate) * 100, 2)
  const severity = normalizeLevel(point.severity)
  const actual = numberOrNull(point.actualValue)
  const expected = numberOrNull(point.expectedValue)
  const seriesLabel = SERIES_LABELS[point.seriesType] || text(point.seriesType)
  return {
    id: anomalyKey(point),
    title: `${seriesLabel}异常：${text(point.period)} ${text(point.subjectName, point.subjectId)}`,
    metric: seriesLabel,
    entity: text(point.subjectName, point.subjectId),
    level: SEVERITY_LEVEL[severity],
    severity,
    status: ANOMALY_STATUS[alert?.status] || 'OPEN',
    deviation,
    direction: text(point.direction, 'LOW'),
    window: `Z 分数 ${round(point.zscore, 2)}`,
    method: text(point.method, 'ZSCORE'),
    detectedAt: text(point.detectedAt),
    owner: '',
    impact: Math.abs(deviation) >= 30 ? '重大影响' : Math.abs(deviation) >= 15 ? '中等影响' : '轻微影响',
    cause: `实际 ${actual === null ? '—' : actual} 元，滚动窗口期望 `
      + `${expected === null ? '—' : expected} 元，Z 分数 ${round(point.zscore, 2)}`,
    suggestion: '',
    actual,
    expected,
    zscore: numberOrNull(point.zscore),
    period: text(point.period),
    seriesType: text(point.seriesType),
    points: [],
    relatedCustomers: [],
    alertId: text(alert?.id)
  }
}

export function toAnomalyList({ items = [], alerts = [] } = {}) {
  const alertOf = key => alerts.find(item => item.sourceId === key) || null
  const rows = items.map(item => toAnomaly(item, alertOf(anomalyKey(item))))
  return {
    items: rows,
    total: rows.length,
    summary: {
      open: rows.filter(item => item.status === 'OPEN').length,
      p1: rows.filter(item => item.level === 'P1').length,
      confirmed: rows.filter(item => item.status === 'CONFIRMED').length,
      total: rows.length
    },
    updatedAt: rows.length ? text(rows[0].detectedAt) : ''
  }
}

export function toAnomalyDetail({ point = null, alert = null } = {}) {
  return point ? toAnomaly(point, alert) : null
}

// ---------------------------------------------------------------- 智能审单

const AUDIT_STATUS = {
  PENDING: 'PENDING',
  CONFIRMED: 'APPROVED',
  REJECTED: 'RETURNED',
  ESCALATED: 'ESCALATED'
}

function toReviewRule(finding = {}) {
  return {
    code: text(finding.ruleCode),
    name: text(finding.findingType, finding.ruleCode),
    description: text(finding.message),
    weight: null,
    level: normalizeLevel(finding.severity),
    hit: true,
    evidence: text(finding.evidence),
    contribution: null,
    source: text(finding.source, 'RULE'),
    createdAt: text(finding.createdAt)
  }
}

export function toAuditTicket(reviewCase = {}, findings = null) {
  return {
    id: text(reviewCase.id),
    no: text(reviewCase.caseNo),
    type: DOC_TYPE_LABELS[reviewCase.docType] || text(reviewCase.docType),
    typeCode: text(reviewCase.docType),
    applicant: text(reviewCase.applicantName, '—'),
    department: text(reviewCase.department, '—'),
    amount: numberOr(reviewCase.amount),
    currency: text(reviewCase.currency, 'CNY'),
    vendor: text(reviewCase.vendorName, '—'),
    level: normalizeLevel(reviewCase.riskLevel),
    riskScore: round(reviewCase.riskScore, 2),
    status: AUDIT_STATUS[reviewCase.status] || 'PENDING',
    rawStatus: text(reviewCase.status),
    submittedAt: text(reviewCase.submittedAt),
    summary: text(reviewCase.title),
    modelCode: text(reviewCase.modelCode),
    rules: (findings || []).map(toReviewRule),
    // 列表端点不返回命中明细，未提供 findings 时命中数为未知
    hitCount: findings ? findings.length : null,
    suggestion: {
      action: null,
      confidence: null,
      reason: text(reviewCase.recommendation, '未提供建议文案')
    },
    attachments: [],
    attachmentCount: numberOr(reviewCase.attachmentCount),
    history: [],
    reviewedAt: text(reviewCase.reviewedAt),
    reviewer: text(reviewCase.reviewerName, '—'),
    decision: text(reviewCase.decision),
    reviewComment: text(reviewCase.reviewComment)
  }
}

function toTrail(caseRow = {}) {
  if (!caseRow.reviewedAt) {
    return null
  }
  const action = caseRow.decision === 'REJECT' ? 'RETURN'
    : caseRow.decision === 'ESCALATE' ? 'ESCALATE'
      : 'APPROVE'
  return {
    id: `trail_${text(caseRow.id)}`,
    ticketId: text(caseRow.id),
    actor: text(caseRow.reviewerName || caseRow.reviewerId, '—'),
    action,
    actionLabel: AUDIT_ACTION_LABELS[action],
    fromStatus: 'PENDING',
    toStatus: AUDIT_STATUS[caseRow.status] || '',
    comment: text(caseRow.reviewComment),
    at: text(caseRow.reviewedAt),
    ip: ''
  }
}

export function toAuditOverview({ cases = [], allCases = null } = {}) {
  const source = Array.isArray(allCases) ? allCases : cases
  const all = source.map(item => ({
    row: item,
    trail: toTrail(item)
  }))
  const pending = source.filter(item => item.status === 'PENDING')
  const reviewed = all.filter(item => item.trail)
  const items = cases.map(item => toAuditTicket(item))
  return {
    items,
    total: items.length,
    summary: {
      pending: pending.length,
      pendingAmount: pending.reduce((sum, item) => sum + numberOr(item.amount), 0),
      highRisk: pending.filter(item => item.riskLevel === 'HIGH').length,
      highRiskAmount: pending
        .filter(item => item.riskLevel === 'HIGH')
        .reduce((sum, item) => sum + numberOr(item.amount), 0),
      avgScore: pending.length
        ? round(pending.reduce((sum, item) => sum + numberOr(item.riskScore), 0) / pending.length, 1)
        : 0,
      reviewedToday: reviewed.length,
      total: source.length
    },
    types: [...new Set(source.map(item => item.docType))]
      .map(code => ({ value: code, label: DOC_TYPE_LABELS[code] || code })),
    trail: reviewed
      .map(item => item.trail)
      .sort((left, right) => (Date.parse(right.at || '') || 0) - (Date.parse(left.at || '') || 0))
      .slice(0, 10),
    updatedAt: ''
  }
}

export function toAuditTicketDetail({ reviewCase = null, findings = [] } = {}) {
  if (!reviewCase) {
    return null
  }
  const trail = toTrail(reviewCase)
  return {
    ...toAuditTicket(reviewCase, findings),
    trail: trail ? [trail] : []
  }
}

export function toAuditReviewResult({ reviewCase = null, findings = [] } = {}) {
  return {
    ticket: reviewCase ? toAuditTicket(reviewCase, findings) : null,
    trail: toTrail(reviewCase || {}),
    summary: null
  }
}

export function toAuditBatchResult({ processed = [], skipped = [] } = {}) {
  return {
    processed: processed.map(item => toAuditTicket(item)),
    skipped,
    summary: null,
    trail: []
  }
}

// ---------------------------------------------------------------- 智能问答

function toCitation(source = {}) {
  return {
    id: `${text(source.type, 'SOURCE')}:${text(source.id)}`,
    type: text(source.type, 'METRIC').toUpperCase(),
    name: text(source.name),
    ref: text(source.id),
    detail: text(source.detail),
    period: '',
    owner: ''
  }
}

function toCaliberCitation(caliber = {}) {
  return {
    id: `CALIBER:${text(caliber.code)}`,
    type: 'CALIBER',
    name: text(caliber.name, caliber.code),
    ref: text(caliber.code),
    detail: `${text(caliber.caliber)}（口径版本 v${text(caliber.version, '1')}）`,
    period: '',
    owner: text(caliber.sourceDomain)
  }
}

function toAnswerView(record = {}) {
  return {
    id: text(record.questionId),
    role: 'assistant',
    text: text(record.answer),
    at: text(record.askedAt),
    status: text(record.status, 'ANSWERED'),
    intent: text(record.intent),
    confidence: numberOrNull(record.confidence),
    points: [],
    citations: [
      ...(record.sources || []).map(toCitation),
      ...(record.calibers || []).map(toCaliberCitation)
    ],
    followUps: [],
    latencyMs: null,
    followUpOf: ''
  }
}

function toUserMessage(record = {}) {
  return {
    id: `${text(record.questionId)}_q`,
    role: 'user',
    text: text(record.question),
    at: text(record.askedAt)
  }
}

export function toAssistantSessions({ questions = [] } = {}) {
  const items = questions.map(record => ({
    id: text(record.questionId),
    title: text(record.question, text(record.questionNo)),
    pinned: false,
    messageCount: 2,
    updatedAt: text(record.askedAt),
    lastQuestion: text(record.question)
  }))
  return {
    items,
    total: items.length
  }
}

export function toAssistantSession({ record = null } = {}) {
  if (!record) {
    return null
  }
  return {
    id: text(record.questionId),
    title: text(record.question),
    pinned: false,
    updatedAt: text(record.askedAt),
    messages: [toUserMessage(record), toAnswerView(record)]
  }
}

export function toAssistantAnswer({ record = null } = {}) {
  if (!record) {
    return { sessionId: '', session: null, userMessage: null, answer: null }
  }
  const answer = toAnswerView(record)
  const question = text(record.question)
  return {
    // 契约以单条提问为记录单位：questionId 即本次会话标识
    sessionId: text(record.questionId),
    session: {
      id: text(record.questionId),
      title: question,
      pinned: false,
      updatedAt: text(record.askedAt),
      messages: [toUserMessage(record), answer]
    },
    userMessage: toUserMessage(record),
    answer
  }
}
