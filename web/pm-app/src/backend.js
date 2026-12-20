// 真实接口适配层：/api/pm/** 响应 → 微应用视图模型
// 契约文件 ecosystem/contracts/openapi/pm.yaml（P28 后端 9d94f7b 产出）。视图侧沿用 P28 前端的
// 字典与交互，所有差异（枚举、字段名、嵌套结构、单复数路径）只在此文件与 api.js 的真实分支消化。

function pick(source, keys, fallback = undefined) {
  for (const key of keys) {
    if (source && source[key] !== undefined && source[key] !== null && source[key] !== '') {
      return source[key]
    }
  }
  return fallback
}

function num(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

/** 进度 / 比例兼容 0-1 小数与 0-100 整数 */
function ratioOf(value) {
  const number = num(value)
  if (!number) {
    return 0
  }
  return number > 1 ? number / 100 : number
}

function text(value) {
  return value === undefined || value === null ? '' : String(value)
}

function listOf(payload, keys = ['items', 'records', 'list', 'content', 'data']) {
  if (Array.isArray(payload)) {
    return payload
  }
  for (const key of keys) {
    if (Array.isArray(payload?.[key])) {
      return payload[key]
    }
  }
  return []
}

function mapEnum(table, value, fallback = '') {
  if (value === undefined || value === null || value === '') {
    return fallback
  }
  return table[String(value).toUpperCase()] || String(value)
}

function mapItems(payload, mapper) {
  return listOf(payload).map(mapper)
}

// ---------------------------------------------------------------- 枚举映射
// 契约枚举（pm.yaml）↔ 视图枚举（constants.js）：单一方向转换集中在此，组件不感知。
const PROJECT_STATUS_TO_VIEW = {
  DRAFT: 'DRAFT',
  PENDING: 'PENDING_APPROVAL',
  APPROVED: 'APPROVED',
  REJECTED: 'REJECTED'
}

const PROJECT_TYPE_FROM_CONTRACT = {
  CUSTOMER: 'IMPLEMENTATION',
  INTERNAL: 'INTERNAL',
  RESEARCH: 'RND'
}

const PROJECT_TYPE_TO_CONTRACT = {
  IMPLEMENTATION: 'CUSTOMER',
  RND: 'RESEARCH',
  OPS: 'CUSTOMER',
  CONSULTING: 'CUSTOMER',
  INTERNAL: 'INTERNAL'
}

// BLOCKED 在视图侧并入「进行中」（视图无受阻列，契约无待验收态）
const TASK_STATUS_TO_VIEW = {
  TODO: 'TODO',
  IN_PROGRESS: 'DOING',
  BLOCKED: 'DOING',
  DONE: 'DONE'
}

// 视图「待验收」在契约中无对应状态，推进时折叠为 DONE，避免出现不可达列
const TASK_STATUS_TO_CONTRACT = {
  TODO: 'TODO',
  DOING: 'IN_PROGRESS',
  REVIEW: 'DONE',
  DONE: 'DONE'
}

const MILESTONE_STATUS_TO_VIEW = {
  PLANNED: 'PENDING',
  REACHED: 'DONE',
  DELAYED: 'DELAYED'
}

const ISSUE_STATUS_TO_VIEW = {
  OPEN: 'OPEN',
  IN_PROGRESS: 'TRACKING',
  RESOLVED: 'RESOLVED',
  CLOSED: 'CLOSED'
}

const CHANGE_STATUS_TO_VIEW = {
  DRAFT: 'DRAFT',
  SUBMITTED: 'PENDING',
  APPROVED: 'APPROVED',
  REJECTED: 'REJECTED'
}

const COST_TYPE_TO_VIEW = {
  LABOR: 'LABOR',
  EXPENSE: 'EXPENSE',
  PURCHASE: 'PROCUREMENT',
  OTHER: 'OTHER'
}

const COST_TYPE_TO_CONTRACT = {
  LABOR: 'LABOR',
  EXPENSE: 'EXPENSE',
  PROCUREMENT: 'PURCHASE',
  OTHER: 'OTHER'
}

const REVENUE_METHOD_TO_VIEW = {
  MILESTONE: 'MILESTONE',
  PERCENTAGE: 'PERCENTAGE'
}

const BUDGET_CATEGORY_TO_KEY = {
  LABOR: 'labor',
  EXPENSE: 'expense',
  PURCHASE: 'procurement',
  OTHER: 'contingency'
}

const BUDGET_KEY_TO_CATEGORY = {
  labor: 'LABOR',
  expense: 'EXPENSE',
  procurement: 'PURCHASE',
  contingency: 'OTHER'
}

// ---------------------------------------------------------------- 项目
export function toProject(payload = {}) {
  const raw = payload.project || payload
  const approval = raw.approval || {}
  const tasks = (raw.tasks || []).map(toTask)
  const milestones = (raw.milestones || []).map(toMilestone)
  const budget = toBudget(raw.budget || raw.budgets || {})
  const taskProgress = tasks.length
    ? tasks.reduce((total, task) => total + task.progress, 0) / tasks.length
    : 0
  return {
    id: text(pick(raw, ['id', 'projectId'])),
    no: text(pick(raw, ['projectNo', 'no'])),
    code: text(pick(raw, ['projectNo', 'code'])),
    name: text(pick(raw, ['name'])),
    type: mapEnum(PROJECT_TYPE_FROM_CONTRACT, pick(raw, ['projectType', 'type'], 'CUSTOMER'),
      'IMPLEMENTATION'),
    customer: text(pick(raw, ['customerName', 'customer'])),
    manager: text(pick(raw, ['managerName', 'manager'])),
    department: text(pick(raw, ['department'])),
    status: mapEnum(PROJECT_STATUS_TO_VIEW, pick(raw, ['status'], 'DRAFT'), 'DRAFT'),
    priority: pick(raw, ['priority'], 'MEDIUM'),
    // 契约无项目健康度字段，视图按默认健康展示
    health: pick(raw, ['health'], 'GREEN'),
    startDate: pick(raw, ['plannedStart', 'startDate'], ''),
    endDate: pick(raw, ['plannedEnd', 'endDate'], ''),
    progress: raw.progress === undefined ? Math.round(taskProgress) : Math.round(ratioOf(raw.progress) * 100),
    contractAmount: num(pick(raw, ['contractAmount'], 0)),
    budgetAmount: num(pick(raw, ['budgetAmount'], 0)),
    defaultHourlyRate: num(pick(raw, ['defaultHourlyRate'], 0)),
    revenueMethod: pick(raw, ['revenueMethod'], 'MILESTONE'),
    description: text(pick(raw, ['description'])),
    objective: '',
    scope: '',
    // 交付物/验收标准属于章程（CharterRequest.deliverables/successCriteria 为文本）
    deliverables: [],
    acceptance: '',
    members: [],
    approver: text(pick(raw, ['approvedBy', 'approver'])),
    approval: {
      at: pick(approval, ['at', 'approvedAt'], ''),
      comment: text(pick(approval, ['comment', 'approvalNote']))
    },
    rejectReason: text(pick(raw, ['rejectReason'])),
    tags: [],
    taskCount: tasks.length,
    doneTaskCount: tasks.filter(task => task.status === 'DONE').length,
    openIssueCount: 0,
    highRiskCount: 0,
    costTotal: 0,
    budgetTotal: num(pick(raw, ['budgetAmount'], 0)),
    budgetConsumed: 0,
    recognizedRevenue: 0,
    grossProfit: 0,
    grossMargin: 0,
    createdAt: pick(raw, ['createdAt'], ''),
    updatedAt: pick(raw, ['updatedAt'], ''),
    tasks,
    milestones,
    baselines: (raw.baselines || []).map(toBaseline),
    resources: (raw.resources || []).map(toResource),
    budget
  }
}

export function toProjectPage(payload = {}) {
  const items = mapItems(payload, toProject)
  const counts = payload.statusCounts || {}
  const contractAmount = items.reduce((total, item) => total + item.contractAmount, 0)
  const budgetAmount = items.reduce((total, item) => total + item.budgetAmount, 0)
  const avgProgress = items.length
    ? items.reduce((total, item) => total + item.progress, 0) / items.length
    : 0
  return {
    items,
    total: num(pick(payload, ['total', 'totalElements'], items.length)),
    page: num(pick(payload, ['page', 'number'], 1)) || 1,
    size: num(pick(payload, ['size', 'pageSize'], items.length)) || items.length,
    // 契约只返回 statusCounts + 当前页明细：汇总按状态计数与当前页金额推导
    summary: {
      total: num(pick(payload, ['total'], items.length)),
      active: num(pick(counts, ['APPROVED'], 0)),
      pendingApproval: num(pick(counts, ['PENDING'], 0)),
      atRisk: num(pick(counts, ['REJECTED'], 0)),
      contractAmount,
      budgetAmount,
      avgProgress: Math.round(avgProgress)
    }
  }
}

// ---------------------------------------------------------------- 任务 / 里程碑 / 基线 / 资源 / 预算
export function toTask(payload = {}) {
  return {
    id: text(pick(payload, ['id', 'taskId'])),
    projectId: text(pick(payload, ['projectId'])),
    parentId: text(payload.parentId),
    wbs: text(pick(payload, ['taskNo', 'wbs', 'code'])),
    name: text(pick(payload, ['name'])),
    owner: text(pick(payload, ['assigneeName', 'owner'])),
    ownerId: text(pick(payload, ['assigneeId'])),
    status: mapEnum(TASK_STATUS_TO_VIEW, pick(payload, ['status'], 'TODO'), 'TODO'),
    priority: pick(payload, ['priority'], 'MEDIUM'),
    startDate: pick(payload, ['plannedStart', 'startDate'], ''),
    endDate: pick(payload, ['plannedEnd', 'endDate'], ''),
    progress: Math.round(ratioOf(pick(payload, ['progress'], 0)) * 100),
    estimateHours: num(pick(payload, ['estimatedHours', 'estimateHours'], 0)),
    actualHours: num(pick(payload, ['actualHours'], 0)),
    milestoneId: text(payload.milestoneId),
    milestoneName: text(payload.milestoneName),
    dependsOn: payload.dependsOn || [],
    dependsOnText: text(payload.dependsOnText),
    projectName: text(payload.projectName)
  }
}

export function toMilestone(payload = {}) {
  return {
    id: text(pick(payload, ['id', 'milestoneId'])),
    projectId: text(pick(payload, ['projectId'])),
    name: text(pick(payload, ['name'])),
    dueDate: pick(payload, ['plannedDate', 'dueDate'], ''),
    actualDate: pick(payload, ['actualDate'], ''),
    status: mapEnum(MILESTONE_STATUS_TO_VIEW, pick(payload, ['status'], 'PLANNED'), 'PENDING'),
    // 契约 weight 为 0-1 小数，视图按百分比展示
    weight: Math.round(ratioOf(pick(payload, ['weight'], 0)) * 100),
    amount: num(pick(payload, ['revenueAmount', 'amount'], 0)),
    description: text(pick(payload, ['description'])),
    owner: text(pick(payload, ['reachedBy']))
  }
}

export function toBaseline(payload = {}) {
  const status = pick(payload, ['status'], 'DRAFT')
  return {
    id: text(pick(payload, ['id', 'baselineId'])),
    projectId: text(pick(payload, ['projectId'])),
    version: text(pick(payload, ['version'], '')),
    name: text(pick(payload, ['name'])),
    // 视图只有「当前基线 / 历史基线」两态：APPROVED → CURRENT，其余 → HISTORY
    status: status === 'APPROVED' ? 'CURRENT' : 'HISTORY',
    rawStatus: status,
    createdAt: pick(payload, ['baselineDate', 'createdAt'], ''),
    createdBy: text(pick(payload, ['approvedBy', 'createdBy'])),
    startDate: pick(payload, ['baselineDate'], ''),
    endDate: '',
    budget: num(pick(payload, ['totalCost', 'budget'], 0)),
    hours: num(pick(payload, ['totalHours'], 0)),
    scope: text(pick(payload, ['description'])),
    changeCount: 0,
    items: payload.items || []
  }
}

export function toResource(payload = {}) {
  return {
    id: text(pick(payload, ['id', 'resourceId'])),
    projectId: text(pick(payload, ['projectId'])),
    role: text(pick(payload, ['roleName', 'role'])),
    name: text(pick(payload, ['userName', 'name'])),
    userId: text(pick(payload, ['userId'])),
    headcount: 1,
    allocation: 1,
    startDate: pick(payload, ['startDate'], ''),
    endDate: pick(payload, ['endDate'], ''),
    // 契约只有小时费率，视图「月单价」列按同值展示
    monthlyRate: num(pick(payload, ['hourlyRate', 'monthlyRate'], 0)),
    hours: num(pick(payload, ['plannedHours'], 0)),
    cost: num(pick(payload, ['plannedCost', 'cost'], 0)),
    remark: text(pick(payload, ['remark']))
  }
}

/** 预算：契约按科目返回数组，视图按人工/费用/采购/预备费四项建模 */
export function toBudget(payload = {}) {
  const rows = Array.isArray(payload)
    ? payload
    : listOf(payload, ['items', 'budgets', 'data'])
  if (rows.length) {
    const result = { labor: 0, expense: 0, procurement: 0, contingency: 0 }
    rows.forEach(row => {
      const key = BUDGET_CATEGORY_TO_KEY[String(pick(row, ['category'], '')).toUpperCase()]
      if (key) {
        result[key] = num(row.budgetAmount)
      }
    })
    return result
  }
  const source = Array.isArray(payload) ? {} : payload
  return {
    labor: num(pick(source, ['labor'], 0)),
    expense: num(pick(source, ['expense'], 0)),
    procurement: num(pick(source, ['procurement'], 0)),
    contingency: num(pick(source, ['contingency'], 0))
  }
}

export function toCharter(payload = {}, project = null) {
  const raw = payload || {}
  // 契约 deliverables/successCriteria 为单段文本，视图为「每行一项 + 验收标准」
  const deliverables = String(pick(raw, ['deliverables'], ''))
    .split(/\r?\n/)
    .map(item => item.trim())
    .filter(Boolean)
  return {
    id: text(pick(raw, ['id'], '')),
    projectId: text(pick(raw, ['projectId', 'project', 'id'], '')),
    version: num(pick(raw, ['version'], 0)),
    background: text(pick(raw, ['background'], '')),
    objective: text(pick(raw, ['objectives'], '')),
    scope: text(pick(raw, ['scope'], '')),
    deliverables,
    acceptance: text(pick(raw, ['successCriteria'], '')),
    assumptions: text(pick(raw, ['assumptions'], '')),
    constraints: text(pick(raw, ['constraints'], '')),
    status: pick(raw, ['status'], 'DRAFT'),
    customer: text(project?.customer || ''),
    manager: text(project?.manager || ''),
    members: project?.members || [],
    confirmedBy: text(pick(raw, ['confirmedBy'], '')),
    confirmedAt: pick(raw, ['confirmedAt'], ''),
    updatedAt: pick(raw, ['updatedAt', 'createdAt'], '')
  }
}

// ---------------------------------------------------------------- 工时
/** 单条工时（api.js 已将周工时单展开为「明细行 + sheetId」） */
export function toTimesheet(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    sheetId: text(pick(payload, ['sheetId'], '')),
    timesheetNo: text(pick(payload, ['timesheetNo'], '')),
    projectId: text(pick(payload, ['projectId'], '')),
    projectName: text(pick(payload, ['projectName'], '')),
    taskId: text(pick(payload, ['taskId'], '')),
    taskName: text(pick(payload, ['taskName'], '')),
    user: text(pick(payload, ['userName', 'user'], '')),
    date: pick(payload, ['workDate', 'weekStart', 'date'], ''),
    weekStart: pick(payload, ['weekStart'], ''),
    weekEnd: pick(payload, ['weekEnd'], ''),
    hours: num(pick(payload, ['hours', 'totalHours'], 0)),
    workType: text(pick(payload, ['workType'], '')),
    note: text(pick(payload, ['workContent', 'remark'])),
    status: pick(payload, ['status'], 'DRAFT'),
    approver: text(pick(payload, ['approver'], '')),
    approvedAt: pick(payload, ['approvedAt'], ''),
    submittedAt: pick(payload, ['submittedAt'], ''),
    approveComment: text(pick(payload, ['rejectReason'], ''))
  }
}

// ---------------------------------------------------------------- 问题 / 变更
export function toIssue(payload = {}) {
  const type = String(pick(payload, ['itemType', 'type'], 'ISSUE')).toUpperCase()
  return {
    id: text(pick(payload, ['id', 'issueId'])),
    projectId: text(pick(payload, ['projectId'])),
    projectName: text(pick(payload, ['projectName'])),
    no: text(pick(payload, ['issueNo', 'no'])),
    type: type === 'RISK' ? 'RISK' : 'ISSUE',
    title: text(pick(payload, ['title'])),
    level: pick(payload, ['severity', 'level'], 'MEDIUM'),
    status: mapEnum(ISSUE_STATUS_TO_VIEW, pick(payload, ['status'], 'OPEN'), 'OPEN'),
    owner: text(pick(payload, ['ownerName', 'owner'])),
    raisedAt: pick(payload, ['raisedOn', 'raisedAt'], ''),
    dueDate: pick(payload, ['dueDate'], ''),
    // 契约只有 description/resolution：「影响」取描述，「应对」取处理结果
    impact: text(pick(payload, ['description', 'impact'])),
    action: text(pick(payload, ['resolution', 'action']))
  }
}

export function toChange(payload = {}) {
  return {
    id: text(pick(payload, ['id', 'changeId'])),
    projectId: text(pick(payload, ['projectId'])),
    projectName: text(pick(payload, ['projectName'])),
    no: text(pick(payload, ['crNo', 'no'])),
    title: text(pick(payload, ['title'])),
    reason: text(pick(payload, ['description', 'reason'])),
    scopeImpact: text(pick(payload, ['impactScope', 'scopeImpact'])),
    budgetDelta: num(pick(payload, ['impactCost', 'budgetDelta'], 0)),
    scheduleDeltaDays: num(pick(payload, ['impactDays', 'scheduleDeltaDays'], 0)),
    status: mapEnum(CHANGE_STATUS_TO_VIEW, pick(payload, ['status'], 'DRAFT'), 'DRAFT'),
    requester: text(pick(payload, ['requesterName', 'requester'])),
    approver: text(pick(payload, ['approver'])),
    createdAt: pick(payload, ['createdAt'], ''),
    decidedAt: pick(payload, ['decidedAt'], ''),
    comment: text(pick(payload, ['decisionNote', 'comment']))
  }
}

// ---------------------------------------------------------------- 成本 / 收入 / 开票 / 损益
export function toCost(payload = {}) {
  return {
    id: text(pick(payload, ['id', 'costId'])),
    projectId: text(pick(payload, ['projectId'])),
    projectName: text(pick(payload, ['projectName'])),
    no: text(pick(payload, ['costNo', 'no'])),
    type: mapEnum(COST_TYPE_TO_VIEW, pick(payload, ['costType', 'type'], 'EXPENSE'), 'EXPENSE'),
    typeLabel: text(pick(payload, ['costTypeLabel'], '')),
    // 契约无成本类别字段：录入时类别写入 vendor，回读映射为「类别」列
    category: text(pick(payload, ['vendor', 'category'])),
    description: text(pick(payload, ['description'])),
    amount: num(pick(payload, ['amount'], 0)),
    hours: num(pick(payload, ['hours'], 0)),
    date: pick(payload, ['incurredOn', 'date'], ''),
    source: text(pick(payload, ['sourceType', 'source'], '')),
    status: 'CONFIRMED'
  }
}

export function toRevenue(payload = {}) {
  return {
    id: text(pick(payload, ['id', 'revenueId'])),
    projectId: text(pick(payload, ['projectId'])),
    no: text(pick(payload, ['revenueNo', 'no'])),
    method: mapEnum(REVENUE_METHOD_TO_VIEW, pick(payload, ['method'], 'MILESTONE'), 'MILESTONE'),
    milestoneId: text(pick(payload, ['milestoneId'], '')),
    milestoneName: text(pick(payload, ['milestoneName'], '')),
    // 契约收入记录无会计期间，按确认日期归月
    period: String(pick(payload, ['recognizedOn', 'period'], '')).slice(0, 7),
    amount: num(pick(payload, ['amount'], 0)),
    percent: ratioOf(pick(payload, ['percent'], 0)),
    recognizedAt: pick(payload, ['recognizedOn', 'recognizedAt'], ''),
    status: 'RECOGNIZED',
    note: text(pick(payload, ['remark', 'note']))
  }
}

export function toBillingPlan(payload = {}) {
  return {
    id: text(pick(payload, ['id', 'planId'])),
    projectId: text(pick(payload, ['projectId'])),
    projectName: text(pick(payload, ['projectName'])),
    no: `INV-${String(num(pick(payload, ['seqNo'], 0))).padStart(4, '0')}`,
    seqNo: num(pick(payload, ['seqNo'], 0)),
    name: text(pick(payload, ['name'])),
    milestoneId: text(pick(payload, ['milestoneId'], '')),
    milestoneName: text(pick(payload, ['milestoneName'], '')),
    amount: num(pick(payload, ['amount'], 0)),
    plannedDate: pick(payload, ['planDate', 'plannedDate'], ''),
    invoicedDate: pick(payload, ['invoicedAt'], ''),
    receivedDate: '',
    invoiceNo: text(pick(payload, ['invoiceNo'], '')),
    status: pick(payload, ['status'], 'PLANNED')
  }
}

/** 项目损益（ProfitLoss）→ 视图财务模型：成本结构、收入结构、开票与预算执行按契约字段推导 */
export function toFinance(payload = {}) {
  const totalCost = num(pick(payload, ['totalCost'], 0))
  const recognizedRevenue = num(pick(payload, ['recognizedRevenue'], 0))
  const contractAmount = num(pick(payload, ['contractAmount'], 0))
  const budgetAmount = num(pick(payload, ['budgetAmount'], 0))
  const costRows = [
    { type: 'LABOR', label: '人工成本', amount: num(pick(payload, ['laborCost'], 0)) },
    { type: 'EXPENSE', label: '费用成本', amount: num(pick(payload, ['expenseCost'], 0)) },
    { type: 'PROCUREMENT', label: '采购成本', amount: num(pick(payload, ['purchaseCost'], 0)) },
    { type: 'OTHER', label: '其他成本', amount: num(pick(payload, ['otherCost'], 0)) }
  ].map(item => ({ ...item, ratio: totalCost > 0 ? item.amount / totalCost : 0 }))
  return {
    projectId: text(pick(payload, ['projectId'], '')),
    projectNo: text(pick(payload, ['projectNo'], '')),
    projectName: text(pick(payload, ['name', 'projectName'], '')),
    contractAmount,
    budgetAmount,
    recognizedRevenue,
    recognitionRate: contractAmount > 0 ? recognizedRevenue / contractAmount : 0,
    totalCost,
    pendingCost: 0,
    grossProfit: num(pick(payload, ['grossProfit'], recognizedRevenue - totalCost)),
    grossMargin: ratioOf(pick(payload, ['grossMargin'], 0)),
    budgetConsumed: budgetAmount > 0 ? totalCost / budgetAmount : 0,
    budgetVariance: num(pick(payload, ['budgetVariance'], budgetAmount - totalCost)),
    costByType: costRows,
    revenueByMethod: recognizedRevenue > 0
      ? [{ method: 'MILESTONE', label: '已确认收入', amount: recognizedRevenue, ratio: 1 }]
      : [],
    billing: {
      planned: 0,
      invoiced: num(pick(payload, ['invoicedAmount'], 0)),
      received: 0,
      overdue: 0,
      overdueCount: 0
    },
    budgetBreakdown: toBudget(payload.budgets || []),
    // 契约无月度成本聚合，趋势表按空态展示
    monthly: []
  }
}

// ---------------------------------------------------------------- 请求体
export function toProjectQuery(params = {}) {
  return {
    keyword: params.keyword || undefined,
    status: params.status && params.status !== 'ALL'
      ? mapEnum({
        DRAFT: 'DRAFT',
        PENDING_APPROVAL: 'PENDING',
        APPROVED: 'APPROVED',
        REJECTED: 'REJECTED',
        ACTIVE: 'APPROVED',
        ON_HOLD: 'APPROVED',
        CLOSED: 'APPROVED'
      }, params.status, '') || undefined
      : undefined,
    managerName: undefined,
    page: params.page,
    size: params.size
  }
}

export function toProjectRequest(body = {}) {
  return {
    name: body.name,
    projectType: PROJECT_TYPE_TO_CONTRACT[String(body.type || '').toUpperCase()] || 'CUSTOMER',
    customerName: body.customer || null,
    managerName: body.manager || null,
    department: body.department || null,
    priority: body.priority || 'MEDIUM',
    plannedStart: body.startDate || null,
    plannedEnd: body.endDate || null,
    contractAmount: body.contractAmount === '' ? 0 : num(body.contractAmount),
    budgetAmount: body.budgetAmount === '' ? 0 : num(body.budgetAmount),
    defaultHourlyRate: body.defaultHourlyRate === undefined ? undefined : num(body.defaultHourlyRate),
    revenueMethod: body.revenueMethod || undefined,
    description: body.description || null
  }
}

export function toCharterRequest(body = {}) {
  const deliverables = Array.isArray(body.deliverables)
    ? body.deliverables.filter(Boolean).join('\n')
    : text(body.deliverables)
  return {
    objectives: body.objective || null,
    scope: body.scope || null,
    deliverables: deliverables || null,
    successCriteria: body.acceptance || null,
    status: body.status || 'DRAFT'
  }
}

export function toTaskRequest(body = {}) {
  return {
    wbsId: body.wbsId || undefined,
    name: body.name,
    assigneeName: body.owner || null,
    priority: body.priority || 'MEDIUM',
    progress: body.progress === undefined ? undefined : Math.round(ratioOf(body.progress) * 100),
    plannedStart: body.startDate || null,
    plannedEnd: body.endDate || null,
    estimatedHours: body.estimateHours === undefined ? 0 : num(body.estimateHours),
    description: body.description || null
  }
}

export function toTaskStatusRequest(body = {}) {
  const status = mapEnum(TASK_STATUS_TO_CONTRACT, body.status, '')
  return {
    status: status || 'IN_PROGRESS',
    progress: body.progress === undefined ? undefined : Math.round(ratioOf(body.progress) * 100),
    comment: body.comment || null
  }
}

export function toMilestoneRequest(body = {}) {
  return {
    name: body.name,
    plannedDate: body.dueDate || null,
    // 视图填百分比，契约要求 0-1 小数
    weight: ratioOf(body.weight),
    revenueAmount: body.amount === '' ? 0 : num(body.amount),
    description: body.description || null
  }
}

export function toTimesheetRequest(body = {}) {
  return {
    projectId: body.projectId,
    weekStart: body.weekStart,
    remark: body.remark || null,
    entries: [{
      taskId: body.taskId || null,
      workDate: body.date,
      hours: num(body.hours),
      workContent: body.note || null,
      billable: true
    }]
  }
}

export function toTimesheetQuery(params = {}) {
  return {
    projectId: params.projectId || undefined,
    status: params.status && params.status !== 'ALL' ? params.status : undefined,
    page: params.page,
    size: params.size
  }
}

export function toIssueRequest(body = {}) {
  return {
    itemType: body.type === 'RISK' ? 'RISK' : 'ISSUE',
    title: body.title,
    severity: body.level || 'MEDIUM',
    ownerName: body.owner || null,
    dueDate: body.dueDate || null,
    // 契约无「影响/应对」独立字段：影响入描述，应对在解决时作为处理结果
    description: body.impact || body.action || null
  }
}

export function toIssueStatusRequest(body = {}) {
  return {
    status: mapEnum({
      OPEN: 'OPEN',
      TRACKING: 'IN_PROGRESS',
      IN_PROGRESS: 'IN_PROGRESS',
      RESOLVED: 'RESOLVED',
      CLOSED: 'CLOSED'
    }, body.status, 'RESOLVED'),
    resolution: body.resolution || null
  }
}

export function toChangeRequest(body = {}) {
  return {
    title: body.title,
    description: body.reason || null,
    impactScope: body.scopeImpact || null,
    impactCost: Math.max(0, num(body.budgetDelta)),
    impactDays: Math.max(0, Math.round(num(body.scheduleDeltaDays)))
  }
}

export function toCostRequest(body = {}) {
  return {
    costType: COST_TYPE_TO_CONTRACT[String(body.type || 'EXPENSE').toUpperCase()] || 'EXPENSE',
    amount: num(body.amount),
    incurredOn: body.date || null,
    // 契约无成本类别字段，类别写入 vendor 便于回读展示
    vendor: body.category || null,
    description: body.description || null
  }
}

export function toRevenueRequest(body = {}) {
  return {
    method: body.method || 'MILESTONE',
    milestoneId: body.milestoneId || undefined,
    percent: body.percent === undefined || body.percent === 0
      ? undefined
      : ratioOf(body.percent),
    amount: num(body.amount) > 0 ? num(body.amount) : undefined,
    recognizedOn: body.recognizedAt || null,
    remark: body.note || null
  }
}

export function toApprovalRequest(body = {}) {
  const rejected = String(body.decision || 'APPROVE').toUpperCase().startsWith('REJECT')
  return {
    comment: rejected ? null : (body.comment || ''),
    reason: rejected ? (body.comment || '审批驳回') : null
  }
}

export { BUDGET_KEY_TO_CATEGORY }

// ---------------------------------------------------------------- PM-V01 施工进度计量
// 契约：PmConstructionDtos，字段已为 camelCase；适配层做数值归一与视图辅助字段。

export function toWbsNode(payload = {}) {
  return {
    id: text(pick(payload, ['id', 'wbsId'], '')),
    projectId: text(pick(payload, ['projectId'], '')),
    parentId: text(pick(payload, ['parentId'], '')),
    code: text(pick(payload, ['wbsCode', 'code', 'taskNo'], '')),
    name: text(pick(payload, ['name'], '')),
    level: num(pick(payload, ['level'], 1)),
    status: text(pick(payload, ['status'], ''))
  }
}

export function toBoqItem(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    projectId: text(pick(payload, ['projectId'], '')),
    wbsId: text(pick(payload, ['wbsId'], '')),
    itemCode: text(pick(payload, ['itemCode'], '')),
    name: text(pick(payload, ['name'], '')),
    unit: text(pick(payload, ['unit'], '')),
    contractQuantity: num(pick(payload, ['contractQuantity'], 0)),
    unitPrice: num(pick(payload, ['unitPrice'], 0)),
    amount: num(pick(payload, ['amount'], 0)),
    changeQuantity: num(pick(payload, ['changeQuantity'], 0)),
    measuredQuantity: num(pick(payload, ['measuredQuantity'], 0)),
    remainingQuantity: num(pick(payload, ['remainingQuantity'], 0)),
    measuredPercent: ratioOf(pick(payload, ['measuredPercent'], 0)),
    status: text(pick(payload, ['status'], 'ACTIVE')),
    remark: text(pick(payload, ['remark'], '')),
    createdAt: text(pick(payload, ['createdAt'], '')),
    updatedAt: text(pick(payload, ['updatedAt'], ''))
  }
}

export function toBoqItemRequest(body = {}) {
  return {
    wbsId: body.wbsId || null,
    itemCode: body.itemCode,
    name: body.name,
    unit: body.unit,
    quantity: Number(body.quantity || 0),
    unitPrice: Number(body.unitPrice || 0),
    remark: body.remark || null
  }
}

export function toWbsProgress(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    projectId: text(pick(payload, ['projectId'], '')),
    wbsId: text(pick(payload, ['wbsId'], '')),
    wbsCode: text(pick(payload, ['wbsCode'], '')),
    wbsName: text(pick(payload, ['wbsName'], '')),
    period: text(pick(payload, ['period'], '')),
    reportedPercent: ratioOf(pick(payload, ['reportedPercent'], 0)),
    cumulativePercent: ratioOf(pick(payload, ['cumulativePercent'], 0)),
    description: text(pick(payload, ['description'], '')),
    status: text(pick(payload, ['status'], 'DRAFT')),
    statusLabel: text(pick(payload, ['statusLabel'], '')),
    reporterId: text(pick(payload, ['reporterId'], '')),
    reporterName: text(pick(payload, ['reporterName'], '')),
    approver: text(pick(payload, ['approver'], '')),
    submittedAt: text(pick(payload, ['submittedAt'], '')),
    approvedAt: text(pick(payload, ['approvedAt'], '')),
    rejectReason: text(pick(payload, ['rejectReason'], '')),
    createdAt: text(pick(payload, ['createdAt'], '')),
    updatedAt: text(pick(payload, ['updatedAt'], ''))
  }
}

export function toWbsProgressRequest(body = {}) {
  return {
    wbsId: body.wbsId,
    period: body.period,
    reportedPercent: Number(body.reportedPercent || 0),
    description: body.description || null
  }
}

export function toVisualProgress(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    projectId: text(pick(payload, ['projectId'], '')),
    period: text(pick(payload, ['period'], '')),
    milestoneId: text(pick(payload, ['milestoneId'], '')),
    nodeName: text(pick(payload, ['nodeName'], '')),
    plannedPercent: ratioOf(pick(payload, ['plannedPercent'], 0)),
    actualPercent: ratioOf(pick(payload, ['actualPercent'], 0)),
    description: text(pick(payload, ['description'], '')),
    status: text(pick(payload, ['status'], 'DRAFT')),
    statusLabel: text(pick(payload, ['statusLabel'], '')),
    reporterName: text(pick(payload, ['reporterName'], '')),
    confirmedBy: text(pick(payload, ['confirmedBy'], '')),
    confirmedAt: text(pick(payload, ['confirmedAt'], '')),
    createdAt: text(pick(payload, ['createdAt'], '')),
    updatedAt: text(pick(payload, ['updatedAt'], ''))
  }
}

export function toVisualProgressRequest(body = {}) {
  return {
    period: body.period,
    milestoneId: body.milestoneId || null,
    nodeName: body.nodeName,
    plannedPercent: Number(body.plannedPercent || 0),
    actualPercent: Number(body.actualPercent || 0),
    description: body.description || null
  }
}

export function toChangeOrder(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    projectId: text(pick(payload, ['projectId'], '')),
    changeNo: text(pick(payload, ['changeNo'], '')),
    changeType: text(pick(payload, ['changeType'], 'CHANGE')),
    changeTypeLabel: text(pick(payload, ['changeTypeLabel'], '')),
    title: text(pick(payload, ['title'], '')),
    reason: text(pick(payload, ['reason'], '')),
    boqItemId: text(pick(payload, ['boqItemId'], '')),
    boqItemName: text(pick(payload, ['boqItemName'], '')),
    quantityDelta: num(pick(payload, ['quantityDelta'], 0)),
    amount: num(pick(payload, ['amount'], 0)),
    measuredQuantity: num(pick(payload, ['measuredQuantity'], 0)),
    status: text(pick(payload, ['status'], 'DRAFT')),
    statusLabel: text(pick(payload, ['statusLabel'], '')),
    requesterId: text(pick(payload, ['requesterId'], '')),
    requesterName: text(pick(payload, ['requesterName'], '')),
    approver: text(pick(payload, ['approver'], '')),
    decidedAt: text(pick(payload, ['decidedAt'], '')),
    decisionNote: text(pick(payload, ['decisionNote'], '')),
    createdAt: text(pick(payload, ['createdAt'], '')),
    updatedAt: text(pick(payload, ['updatedAt'], ''))
  }
}

export function toChangeOrderRequest(body = {}) {
  return {
    changeType: body.changeType || 'CHANGE',
    title: body.title,
    reason: body.reason || null,
    boqItemId: body.boqItemId || null,
    quantityDelta: Number(body.quantityDelta || 0),
    amount: Number(body.amount || 0)
  }
}

function toMeasurementLine(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    boqItemId: text(pick(payload, ['boqItemId'], '')),
    boqItemCode: text(pick(payload, ['boqItemCode'], '')),
    boqItemName: text(pick(payload, ['boqItemName'], '')),
    changeOrderId: text(pick(payload, ['changeOrderId'], '')),
    sourceType: text(pick(payload, ['sourceType'], 'BOQ')),
    currentQuantity: num(pick(payload, ['currentQuantity'], 0)),
    cumulativeQuantity: num(pick(payload, ['cumulativeQuantity'], 0)),
    unitPrice: num(pick(payload, ['unitPrice'], 0)),
    amount: num(pick(payload, ['amount'], 0)),
    remark: text(pick(payload, ['remark'], ''))
  }
}

export function toMeasurementSheet(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    projectId: text(pick(payload, ['projectId'], '')),
    projectNo: text(pick(payload, ['projectNo'], '')),
    contractId: text(pick(payload, ['contractId'], '')),
    sheetNo: text(pick(payload, ['sheetNo'], '')),
    period: text(pick(payload, ['period'], '')),
    measurementDate: text(pick(payload, ['measurementDate'], '')),
    boqAmount: num(pick(payload, ['boqAmount'], 0)),
    changeAmount: num(pick(payload, ['changeAmount'], 0)),
    grossAmount: num(pick(payload, ['grossAmount'], 0)),
    retentionRate: ratioOf(pick(payload, ['retentionRate'], 0)),
    retentionAmount: num(pick(payload, ['retentionAmount'], 0)),
    payableAmount: num(pick(payload, ['payableAmount'], 0)),
    status: text(pick(payload, ['status'], 'DRAFT')),
    statusLabel: text(pick(payload, ['statusLabel'], '')),
    submittedBy: text(pick(payload, ['submittedBy'], '')),
    submittedAt: text(pick(payload, ['submittedAt'], '')),
    approvedBy: text(pick(payload, ['approvedBy'], '')),
    approvedAt: text(pick(payload, ['approvedAt'], '')),
    rejectReason: text(pick(payload, ['rejectReason'], '')),
    remark: text(pick(payload, ['remark'], '')),
    lines: listOf(payload.lines).map(toMeasurementLine),
    createdAt: text(pick(payload, ['createdAt'], '')),
    updatedAt: text(pick(payload, ['updatedAt'], ''))
  }
}

export function toMeasurementSheetRequest(body = {}) {
  return {
    projectId: body.projectId,
    contractId: body.contractId || null,
    period: body.period,
    measurementDate: body.measurementDate || null,
    retentionRate: Number(body.retentionRate || 0),
    remark: body.remark || null,
    lines: (body.lines || []).map(line => ({
      boqItemId: line.boqItemId || null,
      changeOrderId: line.changeOrderId || null,
      currentQuantity: Number(line.currentQuantity || 0),
      remark: line.remark || null
    }))
  }
}

export function toOutputValue(payload = {}) {
  return {
    projectId: text(pick(payload, ['projectId'], '')),
    projectNo: text(pick(payload, ['projectNo'], '')),
    contractId: text(pick(payload, ['contractId'], '')),
    contractAmount: num(pick(payload, ['contractAmount'], 0)),
    budgetAmount: num(pick(payload, ['budgetAmount'], 0)),
    approvedChangeAmount: num(pick(payload, ['approvedChangeAmount'], 0)),
    boqAmount: num(pick(payload, ['boqAmount'], 0)),
    measuredBoqAmount: num(pick(payload, ['measuredBoqAmount'], 0)),
    measuredChangeAmount: num(pick(payload, ['measuredChangeAmount'], 0)),
    cumulativeMeasuredAmount: num(pick(payload, ['cumulativeMeasuredAmount'], 0)),
    retentionAmount: num(pick(payload, ['retentionAmount'], 0)),
    payableAmount: num(pick(payload, ['payableAmount'], 0)),
    measuredPercent: ratioOf(pick(payload, ['measuredPercent'], 0)),
    wbsProgress: ratioOf(pick(payload, ['wbsProgress'], 0)),
    visualProgress: ratioOf(pick(payload, ['visualProgress'], 0)),
    subcontractAmount: num(pick(payload, ['subcontractAmount'], 0)),
    subcontractMeasuredAmount: num(pick(payload, ['subcontractMeasuredAmount'], 0)),
    subcontractSettledAmount: num(pick(payload, ['subcontractSettledAmount'], 0)),
    subcontractPayableAmount: num(pick(payload, ['subcontractPayableAmount'], 0)),
    boqItems: listOf(payload.boqItems).map(toBoqItem)
  }
}

export function toSubcontract(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    projectId: text(pick(payload, ['projectId'], '')),
    subcontractNo: text(pick(payload, ['subcontractNo'], '')),
    contractId: text(pick(payload, ['contractId'], '')),
    supplierId: text(pick(payload, ['supplierId'], '')),
    supplierName: text(pick(payload, ['supplierName'], '')),
    name: text(pick(payload, ['name'], '')),
    contractAmount: num(pick(payload, ['contractAmount'], 0)),
    retentionRate: ratioOf(pick(payload, ['retentionRate'], 0)),
    measuredAmount: num(pick(payload, ['measuredAmount'], 0)),
    settledAmount: num(pick(payload, ['settledAmount'], 0)),
    remainingAmount: num(pick(payload, ['remainingAmount'], 0)),
    signedOn: text(pick(payload, ['signedOn'], '')),
    status: text(pick(payload, ['status'], 'ACTIVE')),
    statusLabel: text(pick(payload, ['statusLabel'], '')),
    remark: text(pick(payload, ['remark'], '')),
    createdAt: text(pick(payload, ['createdAt'], '')),
    updatedAt: text(pick(payload, ['updatedAt'], ''))
  }
}

export function toSubcontractRequest(body = {}) {
  return {
    subcontractNo: body.subcontractNo,
    contractId: body.contractId || null,
    supplierId: body.supplierId || null,
    supplierName: body.supplierName,
    name: body.name,
    contractAmount: Number(body.contractAmount || 0),
    retentionRate: Number(body.retentionRate || 0),
    signedOn: body.signedOn || null,
    remark: body.remark || null
  }
}

export function toSubcontractMeasurement(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    projectId: text(pick(payload, ['projectId'], '')),
    subcontractId: text(pick(payload, ['subcontractId'], '')),
    measureNo: text(pick(payload, ['measureNo'], '')),
    period: text(pick(payload, ['period'], '')),
    quantity: num(pick(payload, ['quantity'], 0)),
    amount: num(pick(payload, ['amount'], 0)),
    retentionAmount: num(pick(payload, ['retentionAmount'], 0)),
    payableAmount: num(pick(payload, ['payableAmount'], 0)),
    status: text(pick(payload, ['status'], 'DRAFT')),
    statusLabel: text(pick(payload, ['statusLabel'], '')),
    measuredOn: text(pick(payload, ['measuredOn'], '')),
    remark: text(pick(payload, ['remark'], '')),
    createdAt: text(pick(payload, ['createdAt'], '')),
    updatedAt: text(pick(payload, ['updatedAt'], ''))
  }
}

export function toSubcontractMeasurementRequest(body = {}) {
  return {
    period: body.period,
    quantity: Number(body.quantity || 0),
    amount: Number(body.amount || 0),
    measuredOn: body.measuredOn || null,
    remark: body.remark || null
  }
}

export function toSubcontractSettlement(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    projectId: text(pick(payload, ['projectId'], '')),
    subcontractId: text(pick(payload, ['subcontractId'], '')),
    settlementNo: text(pick(payload, ['settlementNo'], '')),
    period: text(pick(payload, ['period'], '')),
    amount: num(pick(payload, ['amount'], 0)),
    deductionAmount: num(pick(payload, ['deductionAmount'], 0)),
    retentionAmount: num(pick(payload, ['retentionAmount'], 0)),
    payableAmount: num(pick(payload, ['payableAmount'], 0)),
    status: text(pick(payload, ['status'], 'DRAFT')),
    statusLabel: text(pick(payload, ['statusLabel'], '')),
    confirmedBy: text(pick(payload, ['confirmedBy'], '')),
    confirmedAt: text(pick(payload, ['confirmedAt'], '')),
    remark: text(pick(payload, ['remark'], '')),
    createdAt: text(pick(payload, ['createdAt'], '')),
    updatedAt: text(pick(payload, ['updatedAt'], ''))
  }
}

export function toSubcontractSettlementRequest(body = {}) {
  return {
    subcontractId: body.subcontractId || null,
    period: body.period,
    amount: Number(body.amount || 0),
    deductionAmount: Number(body.deductionAmount || 0),
    retentionRate: Number(body.retentionRate || 0),
    remark: body.remark || null
  }
}
