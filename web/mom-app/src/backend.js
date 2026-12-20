// 真实接口适配层：/api/mom/** 响应 → 微应用视图模型
// 契约：ecosystem/contracts/openapi/mom.yaml（后端 fl-biz-mom 拥有）。
// 集成约定：路径、字段名、枚举、百分比口径、聚合结构差异全部收敛在本文件，组件不感知后端差异。
// 百分比口径：BOM 损耗率、产能负荷率后端均为「百分点」（2.00 = 2%），不再做 0~1 归一。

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

function round(value, digits = 2) {
  const factor = 10 ** digits
  return Math.round((Number(value) || 0) * factor) / factor
}

function dayText(date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}`
    + `-${String(date.getDate()).padStart(2, '0')}`
}

function parseDay(value) {
  const raw = text(value).slice(0, 10)
  if (!raw) {
    return null
  }
  const date = new Date(`${raw}T00:00:00`)
  return Number.isNaN(date.getTime()) ? null : date
}

function addDays(date, days) {
  const copy = new Date(date.getTime())
  copy.setDate(copy.getDate() + days)
  return copy
}

function mondayOf(date) {
  const copy = new Date(date.getFullYear(), date.getMonth(), date.getDate())
  copy.setDate(copy.getDate() - ((copy.getDay() + 6) % 7))
  return copy
}

function daysBetween(start, end) {
  const from = parseDay(start)
  const to = parseDay(end)
  if (!from || !to) {
    return 0
  }
  return Math.max(0, Math.round((to.getTime() - from.getTime()) / 86400000))
}

// ---------------------------------------------------------------- 枚举映射
const BOM_STATUS_TO_VIEW = {
  DRAFT: 'DRAFT',
  RELEASED: 'RELEASED',
  ACTIVE: 'RELEASED',
  INACTIVE: 'INACTIVE',
  OBSOLETE: 'INACTIVE',
  DISABLED: 'INACTIVE'
}

const ECN_STATUS_TO_VIEW = {
  DRAFT: 'DRAFT',
  SUBMITTED: 'PENDING',
  PENDING: 'PENDING',
  IN_REVIEW: 'PENDING',
  APPROVED: 'APPROVED',
  EFFECTIVE: 'EFFECTIVE',
  REJECTED: 'REJECTED'
}

const MPS_STATUS_TO_VIEW = {
  DRAFT: 'DRAFT',
  CONFIRMED: 'CONFIRMED',
  RELEASED: 'CONFIRMED',
  CLOSED: 'CLOSED'
}

const WORK_ORDER_STATUS_TO_VIEW = {
  CREATED: 'PLANNED',
  DRAFT: 'PLANNED',
  PLANNED: 'PLANNED',
  RELEASED: 'RELEASED',
  IN_PROGRESS: 'IN_PROGRESS',
  RUNNING: 'IN_PROGRESS',
  DONE: 'DONE',
  FINISHED: 'DONE',
  COMPLETED: 'DONE',
  CLOSED: 'DONE',
  CANCELLED: 'CANCELLED'
}

const MRP_ORDER_TYPE = { MAKE: 'MAKE', BUY: 'BUY' }

// 视图优先级（HIGH/MEDIUM/LOW）↔ 契约优先级（1~9，1 最高）
export function priorityLabel(value) {
  if (typeof value === 'string' && /^[A-Z]+$/.test(value)) {
    return pick({ HIGH: 'HIGH', MEDIUM: 'MEDIUM', NORMAL: 'MEDIUM', LOW: 'LOW' }, [value], 'MEDIUM')
  }
  const level = num(value)
  if (!level) {
    return 'MEDIUM'
  }
  if (level <= 3) {
    return 'HIGH'
  }
  return level >= 7 ? 'LOW' : 'MEDIUM'
}

export function priorityCode(value) {
  return pick({ HIGH: 1, MEDIUM: 5, LOW: 9 }, [String(value || 'MEDIUM').toUpperCase()], 5)
}

// ---------------------------------------------------------------- BOM
export function toBomLine(raw = {}, depth = 1) {
  const children = pick(raw, ['children', 'components', 'items', 'lines'], [])
  return {
    id: text(pick(raw, ['id', 'lineId', 'componentId'], `line_${raw.level || depth}_${raw.materialCode || ''}`)),
    seq: text(pick(raw, ['seq', 'sequence', 'lineNo'], '')),
    depth,
    materialCode: text(pick(raw, ['materialCode', 'componentCode', 'itemCode'])),
    materialName: text(pick(raw, ['materialName', 'componentName', 'itemName'])),
    spec: text(pick(raw, ['spec', 'specification', 'model'])),
    unit: text(pick(raw, ['unit', 'uom'], 'PCS')),
    qty: num(pick(raw, ['qty', 'quantity', 'usageQty', 'quantityPerParent'], 0)),
    // 契约 lossRate 为百分点（2.00 = 2%），与视图口径一致，不再做 0~1 归一
    scrapRate: num(pick(raw, ['scrapRate', 'lossRate'], 0)),
    substitutes: mapItems(pick(raw, ['substitutes', 'substituteMaterials', 'alternatives'], []), item => ({
      materialCode: text(pick(item, ['materialCode', 'componentCode', 'itemCode'])),
      materialName: text(pick(item, ['materialName', 'componentName', 'itemName'])),
      priority: num(pick(item, ['priority', 'rank', 'substituteRank'], 1)),
      ratio: num(pick(item, ['ratio', 'substituteRatio'], 100)),
      remark: text(pick(item, ['remark', 'note', 'reason'], ''))
    })),
    children: Array.isArray(children) ? children.map(item => toBomLine(item, depth + 1)) : []
  }
}

function flattenLines(lines = []) {
  const rows = []
  lines.forEach(item => {
    rows.push(item)
    if (item.children?.length) {
      rows.push(...flattenLines(item.children))
    }
  })
  return rows
}

export function toBom(raw = {}) {
  const lines = mapItems(pick(raw, ['lines', 'items', 'components', 'bomLines'], []), item => toBomLine(item, 1))
  const flat = flattenLines(lines)
  const route = pick(raw, ['route', 'routing'], null)
  return {
    id: text(pick(raw, ['id', 'bomId'], '')),
    bomNo: text(pick(raw, ['bomNo', 'no', 'code', 'bomCode'])),
    name: text(pick(raw, ['name', 'bomName', 'title', 'materialName'])),
    materialCode: text(pick(raw, ['materialCode', 'productCode', 'itemCode'])),
    materialName: text(pick(raw, ['materialName', 'productName', 'itemName'])),
    spec: text(pick(raw, ['spec', 'specification', 'model'])),
    unit: text(pick(raw, ['unit', 'uom'], '台')),
    version: text(pick(raw, ['version', 'revision'], 'V1.0')),
    status: mapEnum(BOM_STATUS_TO_VIEW, pick(raw, ['status', 'state']), 'DRAFT'),
    effectDate: text(pick(raw, ['effectDate', 'effectiveDate', 'effectiveFrom'])).slice(0, 10),
    expiryDate: text(pick(raw, ['expiryDate', 'effectiveTo', 'invalidDate'])).slice(0, 10),
    plant: text(pick(raw, ['plant', 'plantName', 'factory'], '')),
    owner: text(pick(raw, ['owner', 'ownerName', 'createdBy'], '')),
    scrapRate: num(pick(raw, ['scrapRate', 'lossRate'], 0)),
    yieldRate: num(pick(raw, ['yieldRate', 'yield'], 100)),
    description: text(pick(raw, ['description', 'remark', 'note'], '')),
    lineCount: num(pick(raw, ['lineCount', 'componentCount'], flat.length)),
    levelCount: num(pick(raw, ['levelCount', 'maxLevel'], flat.reduce((max, item) => Math.max(max, item.depth), 0))),
    substituteCount: num(pick(raw, ['substituteCount'], flat.reduce((total, item) => total + item.substitutes.length, 0))),
    lines,
    versions: mapItems(pick(raw, ['versions', 'revisions', 'versionHistory'], []), item => ({
      version: text(pick(item, ['version', 'revision'])),
      status: mapEnum(BOM_STATUS_TO_VIEW, pick(item, ['status', 'state']), 'DRAFT'),
      effectDate: text(pick(item, ['effectDate', 'effectiveDate', 'effectiveFrom'])).slice(0, 10),
      releasedBy: text(pick(item, ['releasedBy', 'publisher', 'approvedBy'], '')),
      changeNo: text(pick(item, ['changeNo', 'ecnNo', 'changeOrderNo'], '')),
      note: text(pick(item, ['note', 'remark', 'description'], ''))
    })),
    route: route
      ? {
        id: text(pick(route, ['id', 'routeId'], '')),
        code: text(pick(route, ['code', 'routeNo', 'no', 'routingNo'])),
        name: text(pick(route, ['name', 'routeName'], '')),
        version: text(pick(route, ['version', 'revision'], '')),
        status: mapEnum(BOM_STATUS_TO_VIEW, pick(route, ['status', 'state']), 'DRAFT'),
        effectDate: text(pick(route, ['effectDate', 'effectiveDate', 'effectiveFrom'])).slice(0, 10),
        owner: text(pick(route, ['owner', 'ownerName', 'releasedBy'], '')),
        operationCount: num(pick(route, ['operationCount'], pick(route, ['operations', 'steps'], []).length))
      }
      : null,
    ecns: mapItems(pick(raw, ['ecns', 'changes', 'ecnList'], []), toEcn)
  }
}

export function toBomPage(payload) {
  const items = mapItems(payload, toBom)
  const summary = payload?.summary || {}
  return {
    items,
    total: num(pick(payload, ['total', 'totalElements', 'count'], items.length)),
    summary: {
      total: num(pick(summary, ['total'], items.length)),
      released: num(pick(summary, ['released', 'releasedCount'], items.filter(item => item.status === 'RELEASED').length)),
      draft: num(pick(summary, ['draft', 'draftCount'], items.filter(item => item.status === 'DRAFT').length)),
      inactive: num(pick(summary, ['inactive', 'inactiveCount'], items.filter(item => item.status === 'INACTIVE').length)),
      substituteCount: num(pick(summary, ['substituteCount'], items.reduce((total, item) => total + item.substituteCount, 0))),
      levelCount: num(pick(summary, ['levelCount'], items.reduce((max, item) => Math.max(max, item.levelCount), 0))),
      avgScrapRate: num(pick(summary, ['avgScrapRate'], 0))
    }
  }
}

// ---------------------------------------------------------------- 工艺路线
export function toRouting(raw = {}) {
  const operations = mapItems(pick(raw, ['operations', 'steps', 'processes'], []), (item, index) => ({
    id: text(pick(item, ['id', 'operationId'], `op_${index + 1}`)),
    seq: text(pick(item, ['seq', 'sequence', 'seqNo', 'operationNo'], String((index + 1) * 10))),
    name: text(pick(item, ['name', 'operationName', 'processName'])),
    workCenter: text(pick(item, ['workCenter', 'workCenterCode', 'centerCode'])),
    workCenterName: text(pick(item, ['workCenterName', 'centerName'], pick(item, ['workCenter', 'workCenterCode'], ''))),
    setupMinutes: num(pick(item, ['setupMinutes', 'setupTime', 'prepareMinutes'], 0)),
    runMinutes: num(pick(item, ['runMinutes', 'runMinutesPerUnit', 'cycleTime', 'runTime'], 0)),
    queueMinutes: num(pick(item, ['queueMinutes', 'queueTime', 'waitMinutes'], 0)),
    description: text(pick(item, ['description', 'remark', 'note'], '')),
    parameters: normalizeParameters(pick(item, ['parameters', 'params', 'processParameters'], []))
  }))
  return {
    id: text(pick(raw, ['id', 'routingId', 'routeId'], '')),
    bomId: text(pick(raw, ['bomId', 'productBomId'], '')),
    code: text(pick(raw, ['code', 'routeNo', 'no', 'routingNo'])),
    name: text(pick(raw, ['name', 'routeName', 'materialName'], '')),
    version: text(pick(raw, ['version', 'revision'], 'V1.0')),
    status: mapEnum(BOM_STATUS_TO_VIEW, pick(raw, ['status', 'state']), 'DRAFT'),
    effectDate: text(pick(raw, ['effectDate', 'effectiveDate', 'effectiveFrom'])).slice(0, 10),
    owner: text(pick(raw, ['owner', 'ownerName', 'releasedBy'], '')),
    description: text(pick(raw, ['description', 'remark'], '')),
    operations,
    operationCount: operations.length,
    totalSetupMinutes: operations.reduce((total, item) => total + item.setupMinutes, 0),
    totalRunMinutes: operations.reduce((total, item) => total + item.runMinutes, 0),
    parameterCount: operations.reduce((total, item) => total + item.parameters.length, 0)
  }
}

/** 工序参数契约可能为 [{key,value}] 或 {温度:'245℃'}，统一为数组 */
function normalizeParameters(raw) {
  if (Array.isArray(raw)) {
    return raw
      .map(item => ({
        name: text(pick(item, ['name', 'key', 'paramName'])),
        value: text(pick(item, ['value', 'paramValue', 'val']))
      }))
      .filter(item => item.name)
  }
  if (raw && typeof raw === 'object') {
    return Object.entries(raw).map(([name, value]) => ({ name, value: text(value) }))
  }
  return []
}

/** 工序级编辑 → 契约整单更新请求（PUT /routings/{routingId} 全量替换工序） */
export function toOperationUpdateRequest(routing = {}, operationId = '', body = {}) {
  const operations = (routing.operations || []).map(operation => {
    const editing = operation.id === operationId
    const parameters = editing ? (body.parameters || []) : (operation.parameters || [])
    return {
      seqNo: num(operation.seqNo) || undefined,
      operationCode: operation.operationCode,
      name: operation.name,
      workCenterId: operation.workCenterId,
      setupMinutes: editing ? num(body.setupMinutes) : num(operation.setupMinutes),
      runMinutesPerUnit: editing ? num(body.runMinutes) : num(operation.runMinutesPerUnit),
      queueMinutes: editing ? num(body.queueMinutes) : num(operation.queueMinutes),
      description: operation.description,
      parameters: parameters.map(item => ({
        key: text(pick(item, ['key', 'name'])),
        value: text(item.value),
        unit: text(item.unit) || null
      }))
    }
  })
  return {
    materialId: routing.materialId,
    version: num(routing.version) || undefined,
    plantId: routing.plantId || null,
    effectiveFrom: routing.effectiveFrom || null,
    effectiveTo: routing.effectiveTo || null,
    description: routing.description || null,
    operations
  }
}

// ---------------------------------------------------------------- ECN
export function toEcn(raw = {}) {
  return {
    id: text(pick(raw, ['id', 'ecnId', 'changeId'], '')),
    ecnNo: text(pick(raw, ['ecnNo', 'no', 'code', 'changeNo'])),
    bomId: text(pick(raw, ['bomId', 'targetBomId', 'productBomId'], '')),
    bomNo: text(pick(raw, ['bomNo', 'bomCode', 'materialCode'], '')),
    bomName: text(pick(raw, ['bomName', 'materialName'], '')),
    type: mapEnum({ ROUTING: 'ROUTING', PROCESS: 'ROUTING', BOTH: 'BOTH', BOM: 'BOM' },
      pick(raw, ['type', 'changeType'], 'BOM'), 'BOM'),
    title: text(pick(raw, ['title', 'name', 'subject'])),
    reason: text(pick(raw, ['reason', 'description', 'changeReason'], '')),
    applicant: text(pick(raw, ['applicant', 'createdBy', 'submittedBy', 'submitter'], '')),
    createdAt: text(pick(raw, ['createdAt', 'submittedAt', 'applyAt'], '')).slice(0, 19),
    effectDate: text(pick(raw, ['effectDate', 'effectiveDate', 'planEffectDate'])).slice(0, 10),
    status: mapEnum(ECN_STATUS_TO_VIEW, pick(raw, ['status', 'state']), 'DRAFT'),
    approver: text(pick(raw, ['approver', 'approvedBy'], '')),
    decidedAt: text(pick(raw, ['decidedAt', 'approvedAt', 'rejectedAt'], '')).slice(0, 19),
    comment: text(pick(raw, ['comment', 'approvalComment', 'rejectReason'], '')),
    impactLines: num(pick(raw, ['impactLines', 'lineCount', 'affectedLines'],
      Array.isArray(raw?.lines) ? raw.lines.length : 0))
  }
}

export function toEcnPage(payload) {
  const items = mapItems(payload, toEcn)
  const summary = payload?.summary || {}
  return {
    items,
    total: num(pick(payload, ['total', 'totalElements', 'count'], items.length)),
    summary: {
      total: num(pick(summary, ['total'], items.length)),
      pending: num(pick(summary, ['pending', 'pendingCount'], items.filter(item => item.status === 'PENDING').length)),
      approved: num(pick(summary, ['approved', 'approvedCount'], items.filter(item => item.status === 'APPROVED').length)),
      rejected: num(pick(summary, ['rejected', 'rejectedCount'], items.filter(item => item.status === 'REJECTED').length)),
      draft: num(pick(summary, ['draft', 'draftCount'], items.filter(item => item.status === 'DRAFT').length))
    }
  }
}

/**
 * ECN 发起请求：契约要求 materialId + lines[]，而表单只维护「影响行数」。
 * 集成口径：按目标 BOM 当前行生成同等数量的 UPDATE 明细（数量/损耗保持原值，等效不改数），
 * 保证「发起 → 提交 → 审批 → 生效」链路可走通；行级改数留待前端补齐行编辑器。
 */
export function toEcnRequest(body = {}, bom = {}) {
  const limit = Math.max(1, num(body.impactLines) || 1)
  const lines = (bom.lines || []).slice(0, limit).map(line => ({
    changeAction: 'UPDATE',
    bomLineId: line.id,
    componentMaterialId: line.componentMaterialId,
    componentCode: line.componentCode,
    componentName: line.componentName,
    unit: line.unit,
    quantity: num(line.quantity),
    lossRate: num(line.lossRate),
    substituteGroup: line.substituteGroup || null,
    substituteRank: num(line.substituteRank),
    remark: line.remark || null
  }))
  return {
    title: text(body.title),
    changeReason: text(body.reason),
    changeType: text(body.type) || 'BOM',
    materialId: text(bom.materialId),
    targetBomId: text(body.bomId),
    effectiveDate: body.effectDate || null,
    lines
  }
}

// ---------------------------------------------------------------- MPS
export function toMps(raw = {}) {
  return {
    id: text(pick(raw, ['id', 'mpsId'], '')),
    mpsNo: text(pick(raw, ['mpsNo', 'no', 'code'])),
    name: text(pick(raw, ['name', 'mpsName'], '')),
    materialCode: text(pick(raw, ['materialCode', 'productCode', 'itemCode'])),
    materialName: text(pick(raw, ['materialName', 'productName', 'itemName'])),
    unit: text(pick(raw, ['unit', 'uom'], '台')),
    period: text(pick(raw, ['period', 'planPeriod', 'month'], '')),
    demandDate: text(pick(raw, ['demandDate', 'requiredDate', 'dueDate'])).slice(0, 10),
    quantity: num(pick(raw, ['quantity', 'planQty', 'qty'], 0)),
    status: mapEnum(MPS_STATUS_TO_VIEW, pick(raw, ['status', 'state']), 'DRAFT'),
    priority: priorityLabel(pick(raw, ['priority'], 'MEDIUM')),
    planner: text(pick(raw, ['planner', 'owner', 'createdBy'], '')),
    remark: text(pick(raw, ['remark', 'note'], '')),
    confirmedAt: text(pick(raw, ['confirmedAt', 'releasedAt'], '')).slice(0, 19)
  }
}

/** 契约 MPS 为「计划头 + 独立需求行」，视图为按需求行平铺的表格 */
export function toMpsListPage(payload) {
  const rows = []
  listOf(payload).forEach(mps => {
    const lines = Array.isArray(mps.lines) && mps.lines.length ? mps.lines : [{}]
    lines.forEach(line => {
      const row = toMps({
        ...line,
        mpsNo: mps.mpsNo,
        name: mps.name,
        period: line.period || mps.period,
        status: mps.status,
        createdBy: mps.createdBy,
        releasedAt: mps.releasedAt,
        remark: line.remark || mps.remark,
        priority: line.priority
      })
      row.id = text(mps.id)
      row.lineId = text(line.id)
      row.mpsNo = text(mps.mpsNo)
      row.plantId = text(mps.plantId)
      rows.push(row)
    })
  })
  return {
    items: rows,
    total: rows.length,
    summary: {
      total: rows.length,
      draft: rows.filter(item => item.status === 'DRAFT').length,
      confirmed: rows.filter(item => item.status === 'CONFIRMED').length,
      closed: rows.filter(item => item.status === 'CLOSED').length,
      plannedQty: rows.reduce((total, item) => total + item.quantity, 0),
      confirmedQty: rows.filter(item => item.status === 'CONFIRMED')
        .reduce((total, item) => total + item.quantity, 0)
    }
  }
}

/** 视图新建表单 → 契约 MpsRequest（工厂与物料由主数据解析后传入） */
export function toMpsRequest(body = {}, material = {}, plantId = '') {
  return {
    name: `${text(body.period) || '当期'} ${text(material.name) || text(body.materialName)} 主生产计划`,
    plantId,
    period: text(body.period) || null,
    remark: text(body.remark) || null,
    lines: [{
      materialId: text(material.id),
      demandDate: body.demandDate,
      quantity: num(body.quantity),
      priority: priorityCode(body.priority),
      remark: text(body.remark) || null
    }]
  }
}

// ---------------------------------------------------------------- MRP
export function toMrpRunDetail(payload = {}) {
  const run = payload.run || {}
  const demands = Array.isArray(payload.demands) ? payload.demands : []
  const orders = Array.isArray(payload.plannedOrders) ? payload.plannedOrders : []
  const orderByMaterial = new Map(orders.map(order => [text(order.materialCode), order]))
  const results = demands.map(demand => {
    const order = orderByMaterial.get(text(demand.materialCode))
    const dueDate = text(pick(order, ['dueDate'], demand.plannedStartDate)).slice(0, 10)
    const orderDate = text(pick(order, ['startDate'], demand.plannedReleaseDate)).slice(0, 10)
    return {
      id: text(demand.id),
      materialCode: text(demand.materialCode),
      materialName: text(demand.materialName),
      unit: text(demand.unit),
      demandDate: dueDate,
      grossRequirement: num(demand.grossRequirement),
      onHand: num(demand.onHandQty),
      scheduledReceipts: num(demand.inTransitQty),
      safetyStock: num(demand.safetyStock),
      netRequirement: num(demand.netRequirement),
      plannedOrderQty: num(pick(order, ['quantity'], demand.plannedOrderQty)),
      orderType: mapEnum(MRP_ORDER_TYPE, pick(order, ['orderType'], ''), ''),
      leadTimeDays: daysBetween(orderDate, dueDate),
      orderDate,
      source: text(demand.sourceType) === 'MPS'
        ? `MPS · ${text(demand.materialCode)}`
        : text(demand.parentMaterialCode) || text(demand.sourceType),
      shortage: num(demand.netRequirement) > 0 && !order
    }
  })
  return {
    id: text(run.id),
    runNo: text(run.runNo),
    createdAt: text(run.runAt).slice(0, 19),
    durationMs: 0,
    params: {
      demandDate: '',
      horizonDays: 0,
      lotPolicy: 'LOT_FOR_LOT',
      includeInventory: true,
      safetyStockMode: 'MATERIAL',
      planScope: 'CONFIRMED_MPS'
    },
    results,
    summary: {
      materialCount: results.length,
      grossRequirement: results.reduce((total, item) => total + item.grossRequirement, 0),
      netRequirement: results.reduce((total, item) => total + item.netRequirement, 0),
      plannedOrderQty: results.reduce((total, item) => total + item.plannedOrderQty, 0),
      plannedOrders: orders.length,
      shortageItems: results.filter(item => item.shortage).length
    }
  }
}

/** 视图 MRP 参数 → 契约 MrpRunRequest（当前契约按 MPS 运行，展望期/批量策略由 MPS 计划期决定） */
export function toMrpRequest(mpsId) {
  return {
    mpsId: text(mpsId),
    remark: '制造域工作台 MRP 运算（按已发布 MPS 展开）'
  }
}

// ---------------------------------------------------------------- 产能负荷
/** 契约产能负荷为「工作中心 × 日期」扁平行，视图为「工作中心 × 周」矩阵 */
export function toCapacityView(payload) {
  const loads = listOf(payload)
  const empty = {
    weeks: [],
    rows: [],
    summary: { avgUtilization: 0, overloadCount: 0, totalLoad: 0, totalCapacity: 0, bottleneck: '' }
  }
  if (!loads.length) {
    return empty
  }
  const dates = loads.map(item => parseDay(item.loadDate)).filter(Boolean).sort((a, b) => a - b)
  if (!dates.length) {
    return empty
  }
  const weeks = []
  const weekByStart = new Map()
  let cursor = mondayOf(dates[0])
  const lastMonday = mondayOf(dates[dates.length - 1])
  for (let index = 0; index < 6 && cursor <= lastMonday; index++) {
    const end = addDays(cursor, 6)
    const week = {
      key: `W${index + 1}`,
      label: `W${index + 1}`,
      range: `${dayText(cursor).slice(5).replace('-', '/')}–${dayText(end).slice(5).replace('-', '/')}`
    }
    weeks.push(week)
    weekByStart.set(dayText(cursor), week)
    cursor = addDays(cursor, 7)
  }

  const centers = new Map()
  loads.forEach(item => {
    const date = parseDay(item.loadDate)
    const week = date ? weekByStart.get(dayText(mondayOf(date))) : null
    if (!week) {
      return
    }
    const code = text(item.workCenterCode)
    const key = code || text(item.workCenterId)
    if (!centers.has(key)) {
      centers.set(key, {
        workCenterCode: code,
        workCenterName: text(item.workCenterName) || code,
        cells: new Map()
      })
    }
    const center = centers.get(key)
    const cell = center.cells.get(week.key) || { loadMinutes: 0, capacityMinutes: 0 }
    cell.loadMinutes += num(item.requiredMinutes)
    cell.capacityMinutes += num(item.availableMinutes)
    center.cells.set(week.key, cell)
  })

  const rows = [...centers.values()].map(center => {
    const cells = weeks.map(week => {
      const cell = center.cells.get(week.key) || { loadMinutes: 0, capacityMinutes: 0 }
      const loadHours = round(cell.loadMinutes / 60, 1)
      const capacityHours = round(cell.capacityMinutes / 60, 1)
      const utilization = cell.capacityMinutes ? cell.loadMinutes / cell.capacityMinutes : 0
      return {
        week: week.key,
        label: week.label,
        loadHours,
        capacityHours,
        utilization: round(utilization, 4),
        state: utilization > 1 ? 'OVER' : (utilization >= 0.85 ? 'SATURATED' : 'IDLE')
      }
    })
    const totalLoad = round(cells.reduce((total, cell) => total + cell.loadHours, 0), 1)
    const totalCapacity = round(cells.reduce((total, cell) => total + cell.capacityHours, 0), 1)
    return {
      workCenterCode: center.workCenterCode,
      workCenterName: center.workCenterName,
      capacityHours: round(Math.max(...cells.map(cell => cell.capacityHours), 0), 1),
      cells,
      totalLoad,
      totalCapacity,
      utilization: totalCapacity ? round(totalLoad / totalCapacity, 4) : 0
    }
  })

  const totalLoad = round(rows.reduce((total, row) => total + row.totalLoad, 0), 1)
  const totalCapacity = round(rows.reduce((total, row) => total + row.totalCapacity, 0), 1)
  const bottleneck = rows.slice().sort((left, right) => right.utilization - left.utilization)[0]
  return {
    weeks,
    rows,
    summary: {
      avgUtilization: totalCapacity ? round(totalLoad / totalCapacity, 4) : 0,
      overloadCount: rows.reduce((total, row) => total + row.cells.filter(cell => cell.state === 'OVER').length, 0),
      totalLoad,
      totalCapacity,
      bottleneck: bottleneck ? bottleneck.workCenterName : ''
    }
  }
}

// ---------------------------------------------------------------- APS
/** 契约排程为「工序级扁平行」，视图为「工作中心泳道 + 任务」 */
export function toApsView(payload, orders = []) {
  const items = listOf(payload, ['items', 'schedules', 'records'])
  const orderMap = new Map(listOf(orders).map(order => [text(order.orderNo), order]))
  const lines = new Map()
  items.forEach(item => {
    const code = text(item.workCenterCode) || text(item.workCenterId)
    if (!lines.has(code)) {
      lines.set(code, {
        workCenterCode: code,
        workCenterName: text(item.workCenterName) || code,
        tasks: []
      })
    }
    const order = orderMap.get(text(item.orderNo))
    lines.get(code).tasks.push({
      id: text(item.id),
      orderNo: text(item.orderNo),
      materialCode: text(item.materialCode),
      materialName: text(item.materialName),
      qty: num(pick(order, ['quantity'], 0)),
      unit: text(pick(order, ['unit'], '')),
      start: text(item.plannedStart).slice(0, 10),
      end: text(item.plannedEnd).slice(0, 10),
      status: mapEnum(WORK_ORDER_STATUS_TO_VIEW, pick(item, ['status'], 'PLANNED'), 'PLANNED'),
      priority: priorityLabel(item.priority),
      operationSeq: num(item.operationSeq),
      operationName: text(item.operationName),
      minutes: num(item.requiredMinutes)
    })
  })
  const rows = [...lines.values()].map(row => ({
    ...row,
    tasks: row.tasks.sort((left, right) =>
      left.start.localeCompare(right.start) || left.operationSeq - right.operationSeq)
  }))
  const tasks = rows.flatMap(row => row.tasks)
  const starts = tasks.map(task => task.start).filter(Boolean).sort()
  const ends = tasks.map(task => task.end).filter(Boolean).sort()
  return {
    from: starts[0] || '',
    to: ends[ends.length - 1] || '',
    version: text(pick(payload, ['scheduleNo'], items[0]?.scheduleNo || '')),
    updatedAt: '',
    rows,
    summary: {
      workCenterCount: rows.length,
      taskCount: tasks.length,
      planned: tasks.filter(item => item.status === 'PLANNED').length,
      released: tasks.filter(item => item.status === 'RELEASED').length,
      inProgress: tasks.filter(item => item.status === 'IN_PROGRESS').length
    }
  }
}

export function toScheduleRequest(runId, params = {}) {
  return {
    runId: text(runId),
    priorityRule: text(params.priorityRule) || 'DUE_DATE',
    startDate: params.startDate || null,
    horizonDays: num(params.horizonDays) || 30
  }
}

// ---------------------------------------------------------------- 工单
export function toWorkOrder(raw = {}) {
  return {
    id: text(pick(raw, ['id', 'workOrderId'], '')),
    orderNo: text(pick(raw, ['orderNo', 'workOrderNo', 'no', 'code'])),
    materialCode: text(pick(raw, ['materialCode', 'productCode', 'itemCode'])),
    materialName: text(pick(raw, ['materialName', 'productName', 'itemName'])),
    qty: num(pick(raw, ['qty', 'quantity', 'planQty'], 0)),
    unit: text(pick(raw, ['unit', 'uom'], '')),
    workCenterCode: text(pick(raw, ['workCenterCode', 'workCenter'], '')),
    workCenterName: text(pick(raw, ['workCenterName', 'centerName'], '')),
    planStart: text(pick(raw, ['planStart', 'plannedStart', 'plannedStartDate', 'startDate'])).slice(0, 10),
    planEnd: text(pick(raw, ['planEnd', 'plannedEnd', 'plannedEndDate', 'endDate'])).slice(0, 10),
    status: mapEnum(WORK_ORDER_STATUS_TO_VIEW, pick(raw, ['status', 'state'], 'PLANNED'), 'PLANNED'),
    sourceMpsNo: text(pick(raw, ['sourceMpsNo', 'mpsNo', 'mpsId', 'sourceNo'], '')),
    sourceType: text(pick(raw, ['sourceType'], '')),
    releasedAt: text(pick(raw, ['releasedAt', 'releaseTime'], '')).slice(0, 19),
    releasedBy: text(pick(raw, ['releasedBy', 'publisher'], ''))
  }
}

export function toWorkOrderPage(payload) {
  const items = mapItems(payload, toWorkOrder)
  const summary = payload?.summary || {}
  return {
    items,
    total: num(pick(payload, ['total', 'totalElements', 'count'], items.length)),
    summary: {
      total: num(pick(summary, ['total'], items.length)),
      planned: num(pick(summary, ['planned', 'plannedCount'], items.filter(item => item.status === 'PLANNED').length)),
      released: num(pick(summary, ['released', 'releasedCount'], items.filter(item => item.status === 'RELEASED').length)),
      inProgress: num(pick(summary, ['inProgress', 'inProgressCount'], items.filter(item => item.status === 'IN_PROGRESS').length)),
      done: num(pick(summary, ['done', 'doneCount'], items.filter(item => item.status === 'DONE').length)),
      pendingRelease: num(pick(summary, ['pendingRelease'], items.filter(item => item.status === 'PLANNED').length))
    }
  }
}

// ---------------------------------------------------------------- 通用比率
/** 契约比率可能为 0~1 或百分点，统一为 0~1 */
export function ratio(value, fallback = 0) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return fallback
  }
  return number > 1 ? number / 100 : number
}

function minutesBetween(start, end) {
  const from = parseDay(start) ? new Date(text(start)) : null
  const to = parseDay(end) ? new Date(text(end)) : null
  if (!from || !to || Number.isNaN(from.getTime()) || Number.isNaN(to.getTime())) {
    return 0
  }
  return Math.max(0, Math.round((to.getTime() - from.getTime()) / 60000))
}

function localMoment(value) {
  const raw = text(value)
  if (!raw) {
    return ''
  }
  const date = new Date(raw)
  if (Number.isNaN(date.getTime())) {
    return raw.slice(0, 19)
  }
  const pad = part => String(part).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} `
    + `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

// ---------------------------------------------------------------- 车间执行
// 契约口径：mom.yaml「MOM-02 车间执行」；状态机 DISPATCHED → IN_PROGRESS → COMPLETED。
const DISPATCH_STATUS = {
  PENDING: 'PENDING',
  DISPATCHED: 'DISPATCHED',
  IN_PROGRESS: 'IN_PROGRESS',
  COMPLETED: 'DONE',
  DONE: 'DONE',
  CANCELLED: 'DONE'
}

export function toDispatch(raw = {}) {
  return {
    id: text(pick(raw, ['id', 'dispatchId'], '')),
    dispatchNo: text(pick(raw, ['dispatchNo', 'no'], '')),
    orderNo: text(pick(raw, ['orderNo', 'workOrderNo'])),
    materialCode: text(pick(raw, ['materialCode', 'productCode'])),
    materialName: text(pick(raw, ['materialName', 'productName'])),
    operationSeq: text(pick(raw, ['operationSeq', 'seqNo'], '')),
    operationName: text(pick(raw, ['operationName', 'processName'])),
    workCenterCode: text(pick(raw, ['workCenterCode', 'workCenter'], '')),
    workCenterName: text(pick(raw, ['workCenterName', 'centerName'], '')),
    workstationCode: text(pick(raw, ['workstationCode'], '')),
    workStation: text(pick(raw, ['workstationCode'], '')),
    planQty: num(pick(raw, ['planQty', 'plannedQty'], 0)),
    reportedGood: num(pick(raw, ['reportedGood', 'goodQty'], 0)),
    reportedDefect: num(pick(raw, ['reportedDefect', 'defectQty'], 0)),
    planStart: text(pick(raw, ['planStart', 'plannedStart'])).slice(0, 10),
    planEnd: text(pick(raw, ['planEnd', 'plannedEnd'])).slice(0, 10),
    team: text(pick(raw, ['team', 'teamCode', 'teamId'], '')),
    teamName: text(pick(raw, ['teamName', 'teamCode'], '')),
    operator: text(pick(raw, ['operator', 'assignedTo'], '')),
    shift: text(pick(raw, ['shift'], '')),
    priority: priorityLabel(pick(raw, ['priority'], 'MEDIUM')),
    status: mapEnum(DISPATCH_STATUS, pick(raw, ['status'], 'PENDING'), 'PENDING'),
    barcodePrefix: text(pick(raw, ['barcodePrefix'], '')),
    lastReportAt: localMoment(pick(raw, ['lastReportAt', 'updatedAt'], ''))
  }
}

export function toDispatchPage(payload) {
  const items = mapItems(payload, toDispatch)
  const summary = payload?.summary || {}
  const goodQty = num(pick(summary, ['goodQty'], items.reduce((total, item) => total + item.reportedGood, 0)))
  const defectQty = num(pick(summary, ['defectQty'], items.reduce((total, item) => total + item.reportedDefect, 0)))
  return {
    items,
    total: num(pick(payload, ['total', 'totalElements', 'count'], items.length)),
    summary: {
      total: num(pick(summary, ['total'], items.length)),
      pending: num(pick(summary, ['pending'], items.filter(item => item.status === 'PENDING').length)),
      dispatched: num(pick(summary, ['dispatched'], items.filter(item => item.status === 'DISPATCHED').length)),
      inProgress: num(pick(summary, ['inProgress'], items.filter(item => item.status === 'IN_PROGRESS').length)),
      done: num(pick(summary, ['done'], items.filter(item => item.status === 'DONE').length)),
      planQty: num(pick(summary, ['planQty'], items.reduce((total, item) => total + item.planQty, 0))),
      goodQty,
      defectQty,
      yieldRate: ratio(pick(summary, ['yieldRate'], goodQty + defectQty ? goodQty / (goodQty + defectQty) : 0))
    }
  }
}

export function toReport(raw = {}) {
  const laborMinutes = num(pick(raw, ['laborMinutes', 'workMinutes'], 0))
  return {
    id: text(pick(raw, ['id', 'reportId'], '')),
    reportNo: text(pick(raw, ['reportNo', 'no'])),
    dispatchId: text(pick(raw, ['dispatchId'], '')),
    orderNo: text(pick(raw, ['orderNo', 'workOrderNo'])),
    materialName: text(pick(raw, ['materialName', 'productName'], '')),
    operationName: text(pick(raw, ['operationName', 'processName'], '')),
    workCenterName: text(pick(raw, ['workCenterName', 'centerName'], '')),
    operator: text(pick(raw, ['operator', 'reportedBy'], '')),
    shift: text(pick(raw, ['shift'], '')),
    goodQty: num(pick(raw, ['goodQty'], 0)),
    defectQty: num(pick(raw, ['defectQty', 'scrapQty'], 0)),
    // 契约按分钟记录工时，视图按小时展示
    workHours: pick(raw, ['workHours'], round(laborMinutes / 60, 2)),
    defectReason: text(pick(raw, ['defectReason', 'defectCode'], '')),
    reportedAt: localMoment(pick(raw, ['reportedAt', 'createdAt'], ''))
  }
}

export function toReportPage(payload) {
  const items = mapItems(payload, toReport)
  const summary = payload?.summary || {}
  const goodQty = num(pick(summary, ['goodQty'], items.reduce((total, item) => total + item.goodQty, 0)))
  const defectQty = num(pick(summary, ['defectQty'], items.reduce((total, item) => total + item.defectQty, 0)))
  return {
    items,
    total: num(pick(payload, ['total', 'totalElements', 'count'], items.length)),
    summary: {
      total: num(pick(summary, ['total'], items.length)),
      goodQty,
      defectQty,
      workHours: num(pick(summary, ['workHours'], round(items.reduce((total, item) => total + item.workHours, 0), 2))),
      defectRate: ratio(pick(summary, ['defectRate'], goodQty + defectQty ? defectQty / (goodQty + defectQty) : 0))
    }
  }
}

const BARCODE_STATUS = {
  ACTIVE: 'CREATED',
  CREATED: 'CREATED',
  PRINTED: 'CREATED',
  VOID: 'HOLD',
  HOLD: 'HOLD'
}

export function toBarcode(raw = {}) {
  return {
    id: text(pick(raw, ['id', 'barcodeId'], '')),
    barcode: text(pick(raw, ['barcode', 'code', 'barcodeNo'])),
    barcodeType: text(pick(raw, ['barcodeType', 'type'], '')),
    orderNo: text(pick(raw, ['orderNo', 'workOrderNo'])),
    materialCode: text(pick(raw, ['materialCode', 'productCode'])),
    materialName: text(pick(raw, ['materialName', 'productName'])),
    batchNo: text(pick(raw, ['batchNo', 'lotNo'])),
    qty: num(pick(raw, ['qty', 'quantity'], 0)),
    unit: text(pick(raw, ['unit', 'uom'], 'PCS')),
    workCenterCode: text(pick(raw, ['workCenterCode', 'workCenter'], '')),
    workCenterName: text(pick(raw, ['workCenterName', 'centerName'], '')),
    status: mapEnum(BARCODE_STATUS, pick(raw, ['status'], 'CREATED'), 'CREATED'),
    printedAt: localMoment(pick(raw, ['printedAt', 'createdAt'], '')),
    operator: text(pick(raw, ['operator', 'printedBy'], ''))
  }
}

export function toBarcodePage(payload) {
  const items = mapItems(payload, toBarcode)
  const summary = payload?.summary || {}
  return {
    items,
    total: num(pick(payload, ['total', 'totalElements', 'count'], items.length)),
    summary: {
      total: num(pick(summary, ['total'], items.length)),
      inProcess: num(pick(summary, ['inProcess'], items.filter(item => item.status === 'IN_PROCESS').length)),
      finished: num(pick(summary, ['finished'], items.filter(item => item.status === 'FINISHED').length)),
      hold: num(pick(summary, ['hold'], items.filter(item => item.status === 'HOLD').length)),
      qty: num(pick(summary, ['qty'], items.reduce((total, item) => total + item.qty, 0)))
    }
  }
}

const WIP_STATUS = { WIP: 'IN_PROGRESS', COMPLETED: 'DONE', PENDING: 'PENDING' }

export function toWipRow(raw = {}) {
  const inputQty = num(pick(raw, ['inputQty', 'planQty'], 0))
  const goodQty = num(pick(raw, ['goodQty'], 0))
  const defectQty = num(pick(raw, ['defectQty'], 0))
  const operationSeq = text(pick(raw, ['operationSeq', 'seqNo'], ''))
  return {
    id: text(pick(raw, ['id', 'wipId'], '')),
    orderNo: text(pick(raw, ['orderNo', 'workOrderNo'])),
    materialCode: text(pick(raw, ['materialCode', 'productCode'])),
    materialName: text(pick(raw, ['materialName', 'productName'])),
    workCenterCode: text(pick(raw, ['workCenterCode', 'workCenter'], '')),
    workCenterName: text(pick(raw, ['workCenterName', 'centerName'], '')),
    // 契约 WIP 按「工单 + 工序」汇总，无工序名称字段，按工序号展示
    operationName: text(pick(raw, ['operationName', 'operationCode'], operationSeq ? `工序 ${operationSeq}` : '')),
    inputQty,
    goodQty,
    defectQty,
    wipQty: num(pick(raw, ['wipQty'], goodQty)),
    progress: ratio(pick(raw, ['progress'], inputQty ? (goodQty + defectQty) / inputQty : 0)),
    status: mapEnum(WIP_STATUS, pick(raw, ['status'], 'PENDING'), 'PENDING'),
    wipAgeHours: num(pick(raw, ['wipAgeHours', 'ageHours'], 0)),
    planEnd: text(pick(raw, ['planEnd', 'plannedEnd', 'updatedAt'], '')).slice(0, 10)
  }
}

export function toWipView(payload) {
  const items = listOf(payload).map(toWipRow)
  const summary = payload?.summary || {}
  return {
    items,
    total: num(pick(payload, ['total', 'totalElements', 'count'], items.length)),
    summary: {
      orders: num(pick(summary, ['orders', 'total'], items.length)),
      active: num(pick(summary, ['active'], items.filter(item => item.status !== 'DONE').length)),
      inputQty: num(pick(summary, ['inputQty'], items.reduce((total, item) => total + item.inputQty, 0))),
      goodQty: num(pick(summary, ['goodQty'], items.reduce((total, item) => total + item.goodQty, 0))),
      defectQty: num(pick(summary, ['defectQty'], items.reduce((total, item) => total + item.defectQty, 0))),
      avgProgress: ratio(pick(summary, ['avgProgress'], items.length
        ? items.reduce((total, item) => total + item.progress, 0) / items.length
        : 0)),
      delayed: num(pick(summary, ['delayed'], 0))
    }
  }
}

const ANDON_STATUS = { OPEN: 'OPEN', RESPONDED: 'ACK', RESOLVED: 'CLOSED', CLOSED: 'CLOSED' }
const ANDON_LEVEL = { L1: 'HIGH', L2: 'MEDIUM', L3: 'LOW' }

export function toAndon(raw = {}) {
  const raisedAt = localMoment(pick(raw, ['raisedAt', 'createdAt'], ''))
  const ackAt = localMoment(pick(raw, ['respondedAt', 'ackAt'], ''))
  return {
    id: text(pick(raw, ['id', 'andonId'], '')),
    andonNo: text(pick(raw, ['callNo', 'andonNo', 'no'])),
    type: mapEnum({
      EQUIPMENT: 'EQUIPMENT', MATERIAL: 'MATERIAL', QUALITY: 'QUALITY',
      PROCESS: 'PROCESS', SAFETY: 'SAFETY'
    }, pick(raw, ['callType', 'type', 'andonType'], 'EQUIPMENT'), 'EQUIPMENT'),
    level: mapEnum(ANDON_LEVEL, pick(raw, ['callLevel', 'level'], 'L2'), 'MEDIUM'),
    workCenterCode: text(pick(raw, ['workCenterCode', 'workCenter'], '')),
    workCenterName: text(pick(raw, ['workCenterName', 'centerName'], '')),
    equipmentCode: text(pick(raw, ['equipmentCode'], '')),
    equipmentName: text(pick(raw, ['equipmentName'], '')),
    orderNo: text(pick(raw, ['orderNo', 'workOrderNo'], '')),
    description: text(pick(raw, ['description', 'content'], '')),
    status: mapEnum(ANDON_STATUS, pick(raw, ['status'], 'OPEN'), 'OPEN'),
    raisedBy: text(pick(raw, ['raisedBy', 'reportedBy'], '')),
    raisedAt,
    ackBy: text(pick(raw, ['respondedBy', 'ackBy'], '')),
    ackAt,
    resolvedBy: text(pick(raw, ['resolvedBy'], '')),
    resolvedAt: localMoment(pick(raw, ['resolvedAt'], '')),
    resolution: text(pick(raw, ['resolution', 'solution'], '')),
    responseMinutes: num(pick(raw, ['responseMinutes'], ackAt && raisedAt ? minutesBetween(raisedAt, ackAt) : 0))
  }
}

export function toAndonPage(payload) {
  const items = mapItems(payload, toAndon)
  const summary = payload?.summary || {}
  return {
    items,
    total: num(pick(payload, ['total', 'totalElements', 'count'], items.length)),
    summary: {
      total: num(pick(summary, ['total'], items.length)),
      open: num(pick(summary, ['open'], items.filter(item => item.status === 'OPEN').length)),
      ack: num(pick(summary, ['ack'], items.filter(item => item.status === 'ACK').length)),
      closed: num(pick(summary, ['closed'], items.filter(item => item.status === 'CLOSED').length)),
      high: num(pick(summary, ['high'], items.filter(item => item.level === 'HIGH' && item.status !== 'CLOSED').length)),
      avgResponseMinutes: num(pick(summary, ['avgResponseMinutes'], 0))
    }
  }
}

export function toExecutionDashboard(payload = {}) {
  const items = listOf(payload)
  const rowOf = item => ({
    workCenterCode: text(pick(item, ['orderNo'], '')),
    workCenterName: text(pick(item, ['materialCode', 'materialName'], '')),
    planQty: num(pick(item, ['plannedQty'], 0)),
    goodQty: num(pick(item, ['goodQty'], 0)),
    defectQty: num(pick(item, ['defectQty'], 0)),
    orders: 1,
    progress: ratio(pick(item, ['achievementRate', 'progress'], 0))
  })
  return {
    summary: {
      planQty: num(pick(payload, ['plannedQty', 'planQty'], 0)),
      goodQty: num(pick(payload, ['goodQty'], 0)),
      defectQty: num(pick(payload, ['defectQty'], 0)),
      yieldRate: ratio(pick(payload, ['yieldRate'], num(payload?.goodQty) + num(payload?.defectQty)
        ? num(payload.goodQty) / (num(payload.goodQty) + num(payload.defectQty))
        : 0)),
      completionRate: ratio(pick(payload, ['achievementRate', 'completionRate'], 0)),
      activeOrders: num(pick(payload, ['inProgressCount', 'activeOrders'], 0)),
      openAndons: num(pick(payload, ['openAndonCount', 'openAndons'], 0)),
      highAndons: num(pick(payload, ['highAndonCount'], 0)),
      operators: num(pick(payload, ['operatorCount'], 0))
    },
    hourly: [],
    // 契约看板按工单给出计划/良品/不良与达成率，视图表格按行展示
    workCenters: items.map(rowOf),
    defects: [],
    andons: []
  }
}

// ---------------------------------------------------------------- 质量管理
const INSPECTION_STATUS = {
  PENDING: 'PENDING',
  PASS: 'PASS',
  FAIL: 'FAIL',
  CONDITIONAL: 'CONCESSION',
  CONCESSION: 'CONCESSION'
}

// 契约 inspectionType 为中文标签，视图为 IQC/IPQC/OQC
const INSPECTION_TYPE = {
  来料检验: 'IQC',
  过程检验: 'IPQC',
  出货检验: 'OQC',
  IQC: 'IQC',
  IPQC: 'IPQC',
  OQC: 'OQC'
}

function inspectionTypeOf(value) {
  return INSPECTION_TYPE[text(value)] || 'IPQC'
}

export function toInspectionItem(raw = {}) {
  return {
    id: text(pick(raw, ['id', 'itemId'], '')),
    name: text(pick(raw, ['itemName', 'name'], '')),
    standard: text(pick(raw, ['standardValue', 'standard'], '')),
    method: text(pick(raw, ['itemType', 'method'], '')),
    unit: text(pick(raw, ['unit', 'uom'], '')),
    measured: text(pick(raw, ['measuredValue', 'measured'], '')),
    result: mapEnum({ PASS: 'PASS', OK: 'PASS', FAIL: 'FAIL', NG: 'FAIL', NA: 'NA' },
      pick(raw, ['result', 'judge'], 'PASS'), 'PASS')
  }
}

export function toInspection(raw = {}) {
  const sampleSize = num(pick(raw, ['sampleQty', 'sampleSize'], 0))
  const rejectQty = num(pick(raw, ['defectQty', 'rejectQty'], 0))
  return {
    id: text(pick(raw, ['id', 'inspectionId'], '')),
    inspectionNo: text(pick(raw, ['inspectionNo', 'no'])),
    type: inspectionTypeOf(pick(raw, ['inspectionType', 'type'])),
    materialCode: text(pick(raw, ['materialCode', 'productCode'])),
    materialName: text(pick(raw, ['materialName', 'productName'])),
    batchNo: text(pick(raw, ['batchNo', 'lotNo'])),
    supplier: text(pick(raw, ['supplier', 'supplierName'], '')),
    orderNo: text(pick(raw, ['orderNo', 'workOrderNo'], '')),
    workCenterCode: text(pick(raw, ['workCenterCode'], '')),
    workCenterName: text(pick(raw, ['workCenterName'], '')),
    lotSize: num(pick(raw, ['lotQty', 'lotSize'], 0)),
    sampleSize,
    aql: num(pick(raw, ['aql'], 1.0)),
    acceptQty: num(pick(raw, ['acceptQty'], Math.max(0, sampleSize - rejectQty))),
    rejectQty,
    // 契约用 result 表达判定结论，status 仅 DRAFT/COMPLETED
    status: mapEnum(INSPECTION_STATUS, pick(raw, ['result', 'status'], 'PENDING'), 'PENDING'),
    inspector: text(pick(raw, ['inspector'], '')),
    createdAt: localMoment(pick(raw, ['createdAt'], '')),
    decidedAt: localMoment(pick(raw, ['inspectedAt', 'decidedAt'], '')),
    comment: text(pick(raw, ['remark', 'comment'], '')),
    items: listOf(pick(raw, ['items'], [])).map(toInspectionItem)
  }
}

export function toInspectionPage(payload) {
  const items = mapItems(payload, toInspection)
  const summary = payload?.summary || {}
  const decided = items.filter(item => item.status !== 'PENDING')
  const accepted = decided.filter(item => ['PASS', 'CONCESSION'].includes(item.status))
  return {
    items,
    total: num(pick(payload, ['total', 'totalElements', 'count'], items.length)),
    summary: {
      total: num(pick(summary, ['total'], items.length)),
      pending: num(pick(summary, ['pending'], items.filter(item => item.status === 'PENDING').length)),
      pass: num(pick(summary, ['pass'], items.filter(item => item.status === 'PASS').length)),
      fail: num(pick(summary, ['fail'], items.filter(item => item.status === 'FAIL').length)),
      concession: num(pick(summary, ['concession'], items.filter(item => item.status === 'CONCESSION').length)),
      passRate: ratio(pick(summary, ['passRate'], decided.length ? accepted.length / decided.length : 0)),
      samples: num(pick(summary, ['samples'], items.reduce((total, item) => total + item.sampleSize, 0)))
    }
  }
}

export function toSamplingPlan(raw = {}) {
  const lotFrom = num(pick(raw, ['lotSizeMin', 'lotFrom'], 0))
  const lotTo = num(pick(raw, ['lotSizeMax', 'lotTo'], 0))
  return {
    id: text(pick(raw, ['id', 'planId'], '')),
    planNo: text(pick(raw, ['planNo'], '')),
    name: text(pick(raw, ['name'], '')),
    inspectionType: inspectionTypeOf(pick(raw, ['inspectionType'], '')),
    level: text(pick(raw, ['level'], 'II')),
    lotRange: lotFrom && lotTo ? `${lotFrom} ~ ${lotTo}` : (lotFrom ? `≥ ${lotFrom}` : ''),
    lotFrom,
    lotTo: lotTo || Number.MAX_SAFE_INTEGER,
    sampleSize: num(pick(raw, ['sampleSize', 'sampleQty'], 0)),
    aql: num(pick(raw, ['aql'], 1.0)),
    accept: num(pick(raw, ['acceptQty', 'accept'], 0)),
    reject: num(pick(raw, ['rejectQty', 'reject'], 1)),
    appliesTo: text(pick(raw, ['remark', 'appliesTo'], '')),
    status: text(pick(raw, ['status'], 'ACTIVE'))
  }
}

export function toSamplingPage(payload) {
  const items = listOf(payload).map(toSamplingPlan)
  return { items, total: items.length }
}

const NCR_STATUS = {
  OPEN: 'OPEN',
  DISPOSED: 'ACTION',
  ACTION: 'ACTION',
  CLOSED: 'CLOSED'
}

export function toNcr(raw = {}) {
  const eightD = listOf(pick(raw, ['eightD', 'steps'], [])).map((item, index) => ({
    stage: text(pick(item, ['stage', 'code'], `D${index + 1}`)),
    title: text(pick(item, ['title', 'name'], '')),
    content: text(pick(item, ['content', 'description'], '')),
    owner: text(pick(item, ['owner', 'assignee'], '')),
    date: text(pick(item, ['date', 'completedAt'], '')).slice(0, 10),
    done: item?.done === true || Boolean(text(pick(item, ['content'], '')))
  }))
  const disposition = text(pick(raw, ['disposition'], ''))
  return {
    id: text(pick(raw, ['id', 'ncrId'], '')),
    ncrNo: text(pick(raw, ['ncrNo', 'no'])),
    source: text(pick(raw, ['source', 'sourceType'], 'IPQC')),
    inspectionNo: text(pick(raw, ['inspectionNo'], '')),
    materialCode: text(pick(raw, ['materialCode', 'productCode'])),
    materialName: text(pick(raw, ['materialName', 'productName'])),
    batchNo: text(pick(raw, ['batchNo', 'lotNo'], '')),
    defectQty: num(pick(raw, ['defectQty', 'qty'], 0)),
    lotQty: num(pick(raw, ['lotQty'], 0)),
    defectType: text(pick(raw, ['defectType'], '')),
    severity: mapEnum({ CRITICAL: 'CRITICAL', MAJOR: 'MAJOR', MINOR: 'MINOR' },
      pick(raw, ['severity'], 'MAJOR'), 'MAJOR'),
    status: mapEnum(NCR_STATUS, pick(raw, ['status'], 'OPEN'), 'OPEN'),
    title: text(pick(raw, ['title', 'defectDesc'], '')),
    owner: text(pick(raw, ['owner', 'assignedTo'], '')),
    createdAt: localMoment(pick(raw, ['createdAt', 'raisedAt'], '')),
    dueDate: text(pick(raw, ['dueDate'], '')).slice(0, 10),
    closedAt: localMoment(pick(raw, ['closedAt'], '')),
    containment: text(pick(raw, ['containment', 'remark'], '')),
    disposition,
    rootCause: text(pick(raw, ['rootCause'], '')),
    corrective: text(pick(raw, ['corrective', 'correctiveAction'], '')),
    preventive: text(pick(raw, ['preventive'], '')),
    eightD
  }
}

export function toNcrPage(payload) {
  const items = mapItems(payload, toNcr)
  const summary = payload?.summary || {}
  return {
    items,
    total: num(pick(payload, ['total', 'totalElements', 'count'], items.length)),
    summary: {
      total: num(pick(summary, ['total'], items.length)),
      open: num(pick(summary, ['open'], items.filter(item => item.status === 'OPEN').length)),
      analysis: num(pick(summary, ['analysis'], items.filter(item => item.status === 'ANALYSIS').length)),
      action: num(pick(summary, ['action'], items.filter(item => item.status === 'ACTION').length)),
      closed: num(pick(summary, ['closed'], items.filter(item => item.status === 'CLOSED').length)),
      overdue: num(pick(summary, ['overdue'], 0))
    }
  }
}

/** 契约追溯为「事件流」扁平行（生产/检验/派工/消耗），视图为「批次 + 工序 + 检验」聚合 */
export function toTrace(payload = []) {
  const rows = Array.isArray(payload) ? payload : listOf(payload)
  const label = item => text(pick(item, ['eventType'], ''))
  const isProduce = item => ['生产', 'PRODUCE'].includes(label(item))
  const isInspect = item => ['检验', 'INSPECT'].includes(label(item))
  const isConsume = item => ['消耗', 'CONSUME'].includes(label(item))
  if (!rows.length) {
    return {
      batchNo: '', materialCode: '', materialName: '', qty: 0, unit: '', orderNo: '',
      workCenter: '', status: '', supplier: '', receivedAt: '',
      operations: [], materials: [], inspections: [], shipments: []
    }
  }
  const first = rows[0]
  const produce = rows.filter(isProduce)
  return {
    batchNo: text(pick(first, ['batchNo', 'serialNo'])),
    materialCode: text(pick(first, ['materialCode'])),
    materialName: text(pick(first, ['materialName'], '')),
    qty: produce.reduce((total, item) => total + num(item.quantity), 0) || num(first.quantity),
    unit: text(pick(first, ['unit'], '')),
    orderNo: text(pick(first, ['orderNo'], '')),
    workCenter: text(pick(first, ['remark'], '')),
    status: text(pick(first, ['status'], '')),
    supplier: '',
    receivedAt: localMoment(pick(first, ['occurredAt', 'createdAt'], '')),
    operations: rows.filter(item => isProduce(item) || ['派工', 'DISPATCH'].includes(label(item)))
      .map(item => ({
        seq: text(pick(item, ['operationSeq'], '')),
        name: label(item) === '派工' || label(item) === 'DISPATCH'
          ? '工序派工'
          : `工序 ${text(pick(item, ['operationSeq'], ''))}`,
        workCenter: '',
        operator: '',
        start: localMoment(pick(item, ['occurredAt'], '')),
        end: localMoment(pick(item, ['occurredAt'], '')),
        goodQty: isProduce(item) ? num(item.quantity) : 0,
        defectQty: 0,
        equipment: '',
        refNo: text(pick(item, ['refNo'], '')),
        remark: text(pick(item, ['remark'], ''))
      })),
    materials: rows.filter(isConsume).map(item => ({
      materialCode: text(pick(item, ['materialCode'], '')),
      materialName: text(pick(item, ['materialName'], '')),
      batchNo: text(pick(item, ['batchNo'], '')),
      supplier: '',
      qty: num(item.quantity)
    })),
    inspections: rows.filter(isInspect).map(item => ({
      inspectionNo: text(pick(item, ['refNo'], '')),
      type: '',
      result: mapEnum(INSPECTION_STATUS, text(pick(item, ['remark'], '')).includes('FAIL') ? 'FAIL' : 'PASS', 'PASS'),
      at: localMoment(pick(item, ['occurredAt'], '')),
      inspector: ''
    })),
    shipments: [],
    records: rows
  }
}

/** 批次候选：契约无批次清单接口，从追溯事件流去重得到 */
export function toTraceBatches(payload = []) {
  const rows = Array.isArray(payload) ? payload : listOf(payload)
  const seen = new Map()
  rows.forEach(item => {
    const batchNo = text(pick(item, ['batchNo'], ''))
    if (!batchNo || seen.has(batchNo)) {
      return
    }
    seen.set(batchNo, {
      batchNo,
      materialName: text(pick(item, ['materialName', 'materialCode'], '')),
      orderNo: text(pick(item, ['orderNo'], '')),
      status: text(pick(item, ['status'], ''))
    })
  })
  return [...seen.values()]
}

/** SPC：契约按子组返回样本，视图按「检验项」聚合为控制图 */
export function toSpcChart(payload = []) {
  const samples = (Array.isArray(payload) ? payload : listOf(payload))
    .slice()
    .sort((left, right) => num(left.subgroupNo) - num(right.subgroupNo))
  if (!samples.length) {
    return {
      key: '', name: '', unit: '', chartType: 'X̄-R', workCenter: '', equipment: '',
      sampleSize: 5, usl: null, lsl: null, cl: 0, ucl: 0, lcl: 0, sigma: 0, cp: 0, cpk: 0,
      outOfControl: 0, points: []
    }
  }
  const last = samples[samples.length - 1]
  const ucl = num(pick(last, ['ucl'], 0))
  const lcl = num(pick(last, ['lcl'], 0))
  const points = samples.map((item, index) => {
    const value = num(pick(item, ['meanValue', 'value'], 0))
    return { index: index + 1, value, outOfControl: value > ucl || value < lcl }
  })
  const name = text(pick(last, ['itemName'], ''))
  return {
    key: name,
    name,
    unit: text(pick(last, ['unit'], '')),
    chartType: text(pick(last, ['chartType'], 'XBAR_R')) === 'XBAR_R' ? 'X̄-R' : text(pick(last, ['chartType'], '')),
    workCenter: '',
    equipment: '',
    sampleSize: num(pick(last, ['sampleSize'], 5)),
    usl: null,
    lsl: null,
    cl: num(pick(last, ['cl'], 0)),
    ucl,
    lcl,
    sigma: num(pick(last, ['stdDev'], 0)),
    cp: 0,
    cpk: 0,
    outOfControl: points.filter(item => item.outOfControl).length,
    points
  }
}

export function toSpcList(payload = []) {
  const samples = Array.isArray(payload) ? payload : listOf(payload)
  const groups = new Map()
  samples.forEach(item => {
    const key = text(pick(item, ['itemName'], ''))
    if (!groups.has(key)) {
      groups.set(key, [])
    }
    groups.get(key).push(item)
  })
  const items = [...groups.values()].map(group => toSpcChart(group))
  return { items, total: items.length }
}

// ---------------------------------------------------------------- 设备与 TPM
const EQUIPMENT_STATUS = {
  RUNNING: 'RUNNING',
  IDLE: 'IDLE',
  MAINTENANCE: 'MAINTENANCE',
  FAULT: 'FAULT',
  SCRAPPED: 'SCRAPPED'
}

export function toEquipmentAsset(raw = {}) {
  return {
    id: text(pick(raw, ['id', 'equipmentId'], '')),
    code: text(pick(raw, ['equipmentNo', 'code'])),
    name: text(pick(raw, ['name', 'equipmentName'])),
    model: text(pick(raw, ['model'], '')),
    spec: text(pick(raw, ['spec'], '')),
    category: text(pick(raw, ['equipmentType', 'category'], '')),
    workCenterCode: text(pick(raw, ['workCenterCode', 'workCenter'], '')),
    workCenterName: text(pick(raw, ['workCenterName', 'centerName'], '')),
    workCenterId: text(pick(raw, ['workCenterId'], '')),
    location: text(pick(raw, ['location'], '')),
    status: mapEnum(EQUIPMENT_STATUS, pick(raw, ['status'], 'RUNNING'), 'RUNNING'),
    vendor: text(pick(raw, ['vendor', 'manufacturer'], '')),
    commissionedAt: text(pick(raw, ['commissionedDate', 'commissionedAt'], '')).slice(0, 10),
    // 契约设备台账不含关键度/MTBF/MTTR/OEE，视图按默认值展示
    criticality: text(pick(raw, ['criticality'], 'C')),
    mtbfHours: num(pick(raw, ['mtbfHours'], 0)),
    mttrMinutes: num(pick(raw, ['mttrMinutes'], 0)),
    oee: ratio(pick(raw, ['oee'], 0)),
    owner: text(pick(raw, ['owner'], '')),
    eamAssetNo: text(pick(raw, ['eamAssetNo'], '')),
    remark: text(pick(raw, ['remark'], ''))
  }
}

export function toEquipmentPage(payload) {
  const items = mapItems(payload, toEquipmentAsset)
  const summary = payload?.summary || {}
  return {
    items,
    total: num(pick(payload, ['total', 'totalElements', 'count'], items.length)),
    summary: {
      total: num(pick(summary, ['total'], items.length)),
      running: num(pick(summary, ['running'], items.filter(item => item.status === 'RUNNING').length)),
      idle: num(pick(summary, ['idle'], items.filter(item => item.status === 'IDLE').length)),
      maintenance: num(pick(summary, ['maintenance'], items.filter(item => item.status === 'MAINTENANCE').length)),
      fault: num(pick(summary, ['fault'], items.filter(item => item.status === 'FAULT').length)),
      critical: num(pick(summary, ['critical'], items.filter(item => item.criticality === 'A').length)),
      avgOee: ratio(pick(summary, ['avgOee'], items.length
        ? items.reduce((total, item) => total + item.oee, 0) / items.length
        : 0))
    }
  }
}

const MAINTENANCE_STATUS = { ACTIVE: 'PENDING', PAUSED: 'PENDING', PENDING: 'PENDING' }

/** 点检/保养计划：契约 planType 为中文标签（点检/保养），视图按周期展示类型 */
export function toMaintenancePlan(raw = {}) {
  const planType = text(pick(raw, ['planType'], ''))
  const cycleDays = num(pick(raw, ['cycleDays'], 0))
  const type = planType.includes('保养')
    ? (cycleDays >= 30 ? 'MONTHLY' : 'WEEKLY')
    : 'DAILY'
  return {
    id: text(pick(raw, ['id', 'planId'], '')),
    planNo: text(pick(raw, ['planNo', 'no'])),
    equipmentCode: text(pick(raw, ['equipmentNo', 'equipmentCode'], '')),
    equipmentName: text(pick(raw, ['equipmentName'], '')),
    workCenterName: text(pick(raw, ['workCenterName'], '')),
    type,
    planType,
    cycleDays: cycleDays || 1,
    standardMinutes: num(pick(raw, ['standardMinutes'], 0)),
    nextDue: text(pick(raw, ['nextDueDate', 'nextDue'], '')).slice(0, 10),
    status: mapEnum(MAINTENANCE_STATUS, pick(raw, ['status'], 'PENDING'), 'PENDING'),
    owner: text(pick(raw, ['assignee', 'owner'], '')),
    lastDoneAt: localMoment(pick(raw, ['lastExecuteAt'], '')),
    lastResult: text(pick(raw, ['result'], '')),
    lastRemark: text(pick(raw, ['remark'], '')),
    items: Array.isArray(raw.items)
      ? raw.items.map(item => ({ name: text(pick(item, ['name', 'itemName'], '')), standard: text(pick(item, ['standard'], '')) }))
      : text(pick(raw, ['items'], ''))
        .split(/[;；,]/)
        .map(name => name.trim())
        .filter(Boolean)
        .map(name => ({ name, standard: '' }))
  }
}

export function toMaintenancePage(payload) {
  const items = mapItems(payload, toMaintenancePlan)
  const summary = payload?.summary || {}
  return {
    items,
    total: num(pick(payload, ['total', 'totalElements', 'count'], items.length)),
    summary: {
      total: num(pick(summary, ['total'], items.length)),
      pending: num(pick(summary, ['pending'], items.filter(item => item.status === 'PENDING').length)),
      overdue: num(pick(summary, ['overdue'], items.filter(item => item.status === 'OVERDUE').length)),
      done: num(pick(summary, ['done'], items.filter(item => item.status === 'DONE').length)),
      compliance: ratio(pick(summary, ['compliance'], items.length
        ? items.filter(item => item.status === 'DONE').length / items.length
        : 0))
    }
  }
}

const REPAIR_STATUS = {
  OPEN: 'OPEN',
  IN_PROGRESS: 'PROCESSING',
  COMPLETED: 'DONE',
  CLOSED: 'DONE',
  CANCELLED: 'DONE'
}

const REPAIR_LEVEL = {
  HIGH: 'URGENT',
  URGENT: 'URGENT',
  MEDIUM: 'NORMAL',
  NORMAL: 'NORMAL',
  LOW: 'PLAN',
  PLAN: 'PLAN'
}

export function toRepairOrder(raw = {}) {
  return {
    id: text(pick(raw, ['id', 'orderId'], '')),
    repairNo: text(pick(raw, ['orderNo', 'repairNo'])),
    equipmentCode: text(pick(raw, ['equipmentNo', 'equipmentCode'], '')),
    equipmentName: text(pick(raw, ['equipmentName'], '')),
    workCenterName: text(pick(raw, ['workCenterName'], '')),
    faultType: text(pick(raw, ['maintenanceType', 'faultType'], '')),
    maintenanceType: text(pick(raw, ['maintenanceType'], '')),
    level: mapEnum(REPAIR_LEVEL, pick(raw, ['priority', 'level'], 'MEDIUM'), 'NORMAL'),
    description: text(pick(raw, ['faultDesc', 'description'], '')),
    reportedBy: text(pick(raw, ['reportedBy'], '')),
    reportedAt: localMoment(pick(raw, ['reportedAt', 'createdAt'], '')),
    status: mapEnum(REPAIR_STATUS, pick(raw, ['status'], 'OPEN'), 'OPEN'),
    assignee: text(pick(raw, ['assignedTo', 'assignee'], '')),
    downMinutes: num(pick(raw, ['downtimeMinutes', 'downMinutes'], 0)),
    solution: text(pick(raw, ['remark', 'solution'], '')),
    closedAt: localMoment(pick(raw, ['completedAt', 'closedAt'], '')),
    partsUsed: []
  }
}

export function toRepairPage(payload) {
  const items = mapItems(payload, toRepairOrder)
  const summary = payload?.summary || {}
  return {
    items,
    total: num(pick(payload, ['total', 'totalElements', 'count'], items.length)),
    summary: {
      total: num(pick(summary, ['total'], items.length)),
      open: num(pick(summary, ['open'], items.filter(item => item.status === 'OPEN').length)),
      processing: num(pick(summary, ['processing'], items.filter(item => item.status === 'PROCESSING').length)),
      waitingParts: num(pick(summary, ['waitingParts'], items.filter(item => item.status === 'WAITING_PARTS').length)),
      done: num(pick(summary, ['done'], items.filter(item => item.status === 'DONE').length)),
      downMinutes: num(pick(summary, ['downMinutes'], items.reduce((total, item) => total + item.downMinutes, 0)))
    }
  }
}

export function toSparePart(raw = {}) {
  return {
    id: text(pick(raw, ['id', 'partId'], '')),
    partNo: text(pick(raw, ['partNo', 'materialCode', 'code'])),
    name: text(pick(raw, ['name', 'materialName'], '')),
    spec: text(pick(raw, ['spec'], '')),
    unit: text(pick(raw, ['unit', 'uom'], 'PCS')),
    stock: num(pick(raw, ['stock', 'stockQty'], 0)),
    safetyStock: num(pick(raw, ['safetyStock'], 0)),
    location: text(pick(raw, ['location', 'warehouseId'], '')),
    unitPrice: num(pick(raw, ['unitPrice'], 0)),
    lastIssuedAt: localMoment(pick(raw, ['lastIssuedAt'], '')),
    leadTimeDays: num(pick(raw, ['leadTimeDays'], 0))
  }
}

export function toSparePage(payload) {
  const items = mapItems(payload, toSparePart)
  const summary = payload?.summary || {}
  return {
    items,
    total: num(pick(payload, ['total', 'totalElements', 'count'], items.length)),
    summary: {
      total: num(pick(summary, ['total'], items.length)),
      lowStock: num(pick(summary, ['lowStock'], items.filter(item => item.stock < item.safetyStock).length)),
      stockValue: num(pick(summary, ['stockValue'], 0)),
      issuedQty: num(pick(summary, ['issuedQty'], 0))
    }
  }
}

export function toSpareIssue(raw = {}) {
  return {
    id: text(pick(raw, ['id', 'issueId'], '')),
    issueNo: text(pick(raw, ['issueNo', 'no'])),
    partNo: text(pick(raw, ['materialCode', 'partNo'], '')),
    partName: text(pick(raw, ['materialName', 'partName'], '')),
    qty: num(pick(raw, ['quantity', 'qty'], 0)),
    equipmentCode: text(pick(raw, ['equipmentNo', 'equipmentCode'], '')),
    repairNo: text(pick(raw, ['maintenanceOrderNo', 'repairNo'], '')),
    applicant: text(pick(raw, ['issuedBy', 'applicant'], '')),
    issuedAt: localMoment(pick(raw, ['issuedAt', 'createdAt'], '')),
    status: text(pick(raw, ['status'], 'ISSUED'))
  }
}

export function toSpareIssuePage(payload) {
  const items = listOf(payload).map(toSpareIssue)
  return { items, total: items.length }
}

const DOWNTIME_REASON = {
  UNPLANNED: 'FAULT',
  PLANNED: 'MAINTENANCE',
  SETUP: 'SETUP',
  IDLE: 'NO_ORDER'
}

export function toDowntimeRecord(raw = {}) {
  const start = localMoment(pick(raw, ['startAt', 'start'], ''))
  const end = localMoment(pick(raw, ['endAt', 'end'], ''))
  return {
    id: text(pick(raw, ['id', 'recordId'], '')),
    recordNo: text(pick(raw, ['recordNo'], '')),
    equipmentCode: text(pick(raw, ['equipmentNo', 'equipmentCode'], '')),
    equipmentName: text(pick(raw, ['equipmentName'], '')),
    workCenterName: text(pick(raw, ['workCenterName'], '')),
    // 契约停机类型 UNPLANNED/PLANNED/SETUP/IDLE → 视图原因分类
    reasonType: ['FAULT', 'SETUP', 'MATERIAL', 'MAINTENANCE', 'NO_ORDER']
      .includes(text(pick(raw, ['reasonCode'], '')))
      ? text(pick(raw, ['reasonCode'], ''))
      : mapEnum(DOWNTIME_REASON, pick(raw, ['downtimeType'], 'UNPLANNED'), 'FAULT'),
    downtimeType: text(pick(raw, ['downtimeType'], '')),
    reasonCode: text(pick(raw, ['reasonCode'], '')),
    reason: text(pick(raw, ['reason'], '')),
    start,
    end,
    minutes: num(pick(raw, ['minutes'], start && end ? minutesBetween(start, end) : 0)),
    orderNo: text(pick(raw, ['orderNo'], '')),
    remark: text(pick(raw, ['remark'], ''))
  }
}

export function toDowntimeView(payload) {
  const items = listOf(payload).map(toDowntimeRecord)
  const byReason = {}
  items.forEach(item => {
    byReason[item.reasonType] = (byReason[item.reasonType] || 0) + item.minutes
  })
  return {
    items,
    total: items.length,
    summary: {
      total: items.length,
      minutes: items.reduce((total, item) => total + item.minutes, 0),
      byReason
    }
  }
}

/** OEE 按设备逐台返回，视图为多设备矩阵 + 汇总 */
export function toOeeView(payload = []) {
  const rows = listOf(payload).map(item => {
    const totalQty = num(pick(item, ['totalQty', 'planQty'], 0))
    const goodQty = num(pick(item, ['goodQty'], 0))
    return {
      equipmentCode: text(pick(item, ['equipmentNo', 'equipmentCode'], '')),
      equipmentName: text(pick(item, ['equipmentName', 'name'], '')),
      workCenterName: text(pick(item, ['workCenterName'], '')),
      plannedMinutes: num(pick(item, ['plannedMinutes'], 0)),
      runMinutes: num(pick(item, ['runMinutes'], 0)),
      availability: ratio(pick(item, ['availability'], 0)),
      performance: ratio(pick(item, ['performance'], 0)),
      quality: ratio(pick(item, ['quality'], 0)),
      oee: ratio(pick(item, ['oee'], 0)),
      downtimeMinutes: num(pick(item, ['downtimeMinutes'], 0)),
      setupMinutes: num(pick(item, ['setupMinutes'], 0)),
      speedLossMinutes: num(pick(item, ['speedLossMinutes'], 0)),
      defectQty: Math.max(0, totalQty - goodQty),
      planQty: totalQty
    }
  })
  const summary = payload?.summary || {}
  const avg = key => (rows.length ? round(rows.reduce((total, item) => total + item[key], 0) / rows.length, 4) : 0)
  const worst = rows.slice().sort((left, right) => left.oee - right.oee)[0]
  return {
    rows,
    summary: {
      availability: ratio(pick(summary, ['availability'], avg('availability'))),
      performance: ratio(pick(summary, ['performance'], avg('performance'))),
      quality: ratio(pick(summary, ['quality'], avg('quality'))),
      oee: ratio(pick(summary, ['oee'], avg('oee'))),
      plannedMinutes: num(pick(summary, ['plannedMinutes'], rows.reduce((total, item) => total + item.plannedMinutes, 0))),
      runMinutes: num(pick(summary, ['runMinutes'], rows.reduce((total, item) => total + item.runMinutes, 0))),
      downtimeMinutes: num(pick(summary, ['downtimeMinutes'], rows.reduce((total, item) => total + item.downtimeMinutes, 0))),
      setupMinutes: num(pick(summary, ['setupMinutes'], 0)),
      speedLossMinutes: num(pick(summary, ['speedLossMinutes'], 0)),
      worstEquipment: text(pick(summary, ['worstEquipment'], worst ? worst.equipmentName : ''))
    }
  }
}

// ---------------------------------------------------------------- MOM-V01 制造成本核算
// 契约：MomCostDtos。字段已为 camelCase，适配层只做数值归一与视图辅助字段。

function toCostStandardLine(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    lineNo: num(pick(payload, ['lineNo'], 0)),
    element: text(pick(payload, ['element'], 'MATERIAL')),
    costObject: text(pick(payload, ['costObject'], '')),
    componentMaterialId: text(pick(payload, ['componentMaterialId'], '')),
    componentMaterialCode: text(pick(payload, ['componentMaterialCode'], '')),
    operationSeq: payload.operationSeq === null || payload.operationSeq === undefined
      ? null : num(payload.operationSeq),
    operationCode: text(pick(payload, ['operationCode'], '')),
    workCenterId: text(pick(payload, ['workCenterId'], '')),
    quantity: num(pick(payload, ['quantity'], 0)),
    rate: num(pick(payload, ['rate'], 0)),
    amount: num(pick(payload, ['amount'], 0)),
    unit: text(pick(payload, ['unit'], '')),
    remark: text(pick(payload, ['remark'], ''))
  }
}

export function toCostStandard(payload = {}) {
  const baseQty = num(pick(payload, ['baseQty'], 1)) || 1
  return {
    id: text(pick(payload, ['id'], '')),
    standardNo: text(pick(payload, ['standardNo'], '')),
    materialId: text(pick(payload, ['materialId'], '')),
    materialCode: text(pick(payload, ['materialCode'], '')),
    materialName: text(pick(payload, ['materialName'], '')),
    plantId: text(pick(payload, ['plantId'], '')),
    period: text(pick(payload, ['period'], '')),
    version: num(pick(payload, ['version'], 0)),
    status: text(pick(payload, ['status'], 'DRAFT')),
    statusLabel: text(pick(payload, ['statusLabel'], '')),
    source: text(pick(payload, ['source'], 'MANUAL')),
    baseQty,
    materialCost: num(pick(payload, ['materialCost'], 0)),
    laborCost: num(pick(payload, ['laborCost'], 0)),
    overheadCost: num(pick(payload, ['overheadCost'], 0)),
    totalCost: num(pick(payload, ['totalCost'], 0)),
    unitCost: round(num(pick(payload, ['totalCost'], 0)) / baseQty, 4),
    currency: text(pick(payload, ['currency'], 'CNY')),
    description: text(pick(payload, ['description'], '')),
    createdBy: text(pick(payload, ['createdBy'], '')),
    releasedBy: text(pick(payload, ['releasedBy'], '')),
    releasedAt: text(pick(payload, ['releasedAt'], '')),
    createdAt: text(pick(payload, ['createdAt'], '')),
    lines: listOf(payload.lines).map(toCostStandardLine)
  }
}

export function toCostStandardPage(payload) {
  const items = mapItems(payload, toCostStandard)
  return {
    items,
    total: items.length,
    summary: {
      total: items.length,
      released: items.filter(item => item.status === 'RELEASED').length,
      draft: items.filter(item => item.status === 'DRAFT').length,
      obsolete: items.filter(item => item.status === 'OBSOLETE').length,
      totalCost: round(items.filter(item => item.status === 'RELEASED')
        .reduce((total, item) => total + item.totalCost, 0), 2)
    }
  }
}

export function toCostCollection(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    collectNo: text(pick(payload, ['collectNo'], '')),
    orderId: text(pick(payload, ['orderId'], '')),
    orderNo: text(pick(payload, ['orderNo'], '')),
    materialId: text(pick(payload, ['materialId'], '')),
    materialCode: text(pick(payload, ['materialCode'], '')),
    plantId: text(pick(payload, ['plantId'], '')),
    period: text(pick(payload, ['period'], '')),
    element: text(pick(payload, ['element'], 'MATERIAL')),
    sourceType: text(pick(payload, ['sourceType'], 'MANUAL')),
    sourceRef: text(pick(payload, ['sourceRef'], '')),
    componentMaterialId: text(pick(payload, ['componentMaterialId'], '')),
    componentMaterialCode: text(pick(payload, ['componentMaterialCode'], '')),
    quantity: num(pick(payload, ['quantity'], 0)),
    unit: text(pick(payload, ['unit'], '')),
    rate: num(pick(payload, ['rate'], 0)),
    amount: num(pick(payload, ['amount'], 0)),
    currency: text(pick(payload, ['currency'], 'CNY')),
    collectedBy: text(pick(payload, ['collectedBy'], '')),
    collectedAt: text(pick(payload, ['collectedAt'], '')),
    remark: text(pick(payload, ['remark'], ''))
  }
}

export function toCostCollectionPage(payload) {
  const items = mapItems(payload, toCostCollection)
  const byElement = { MATERIAL: 0, LABOR: 0, OVERHEAD: 0 }
  items.forEach(item => {
    byElement[item.element] = round((byElement[item.element] || 0) + item.amount, 2)
  })
  return {
    items,
    total: items.length,
    summary: {
      total: items.length,
      amount: round(items.reduce((total, item) => total + item.amount, 0), 2),
      ...byElement
    }
  }
}

function toCostVariance(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    settlementId: text(pick(payload, ['settlementId'], '')),
    orderId: text(pick(payload, ['orderId'], '')),
    orderNo: text(pick(payload, ['orderNo'], '')),
    period: text(pick(payload, ['period'], '')),
    element: text(pick(payload, ['element'], 'MATERIAL')),
    varianceType: text(pick(payload, ['varianceType'], 'PRICE')),
    varianceTypeLabel: text(pick(payload, ['varianceTypeLabel'], '')),
    actualQty: num(pick(payload, ['actualQty'], 0)),
    standardQty: num(pick(payload, ['standardQty'], 0)),
    actualRate: num(pick(payload, ['actualRate'], 0)),
    standardRate: num(pick(payload, ['standardRate'], 0)),
    amount: num(pick(payload, ['amount'], 0)),
    favorable: Boolean(payload.favorable),
    remark: text(pick(payload, ['remark'], ''))
  }
}

export function toCostSettlement(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    runId: text(pick(payload, ['runId'], '')),
    orderId: text(pick(payload, ['orderId'], '')),
    orderNo: text(pick(payload, ['orderNo'], '')),
    materialId: text(pick(payload, ['materialId'], '')),
    materialCode: text(pick(payload, ['materialCode'], '')),
    plantId: text(pick(payload, ['plantId'], '')),
    period: text(pick(payload, ['period'], '')),
    orderQty: num(pick(payload, ['orderQty'], 0)),
    completedQty: num(pick(payload, ['completedQty'], 0)),
    openingWip: num(pick(payload, ['openingWip'], 0)),
    openingMaterial: num(pick(payload, ['openingMaterial'], 0)),
    openingLabor: num(pick(payload, ['openingLabor'], 0)),
    openingOverhead: num(pick(payload, ['openingOverhead'], 0)),
    actualMaterial: num(pick(payload, ['actualMaterial'], 0)),
    actualLabor: num(pick(payload, ['actualLabor'], 0)),
    actualOverhead: num(pick(payload, ['actualOverhead'], 0)),
    actualTotal: num(pick(payload, ['actualTotal'], 0)),
    standardMaterial: num(pick(payload, ['standardMaterial'], 0)),
    standardLabor: num(pick(payload, ['standardLabor'], 0)),
    standardOverhead: num(pick(payload, ['standardOverhead'], 0)),
    standardTotal: num(pick(payload, ['standardTotal'], 0)),
    transferredMaterial: num(pick(payload, ['transferredMaterial'], 0)),
    transferredLabor: num(pick(payload, ['transferredLabor'], 0)),
    transferredOverhead: num(pick(payload, ['transferredOverhead'], 0)),
    transferredCost: num(pick(payload, ['transferredCost'], 0)),
    closingWip: num(pick(payload, ['closingWip'], 0)),
    closingMaterial: num(pick(payload, ['closingMaterial'], 0)),
    closingLabor: num(pick(payload, ['closingLabor'], 0)),
    closingOverhead: num(pick(payload, ['closingOverhead'], 0)),
    unitCost: num(pick(payload, ['unitCost'], 0)),
    varianceTotal: num(pick(payload, ['varianceTotal'], 0)),
    standardId: text(pick(payload, ['standardId'], '')),
    status: text(pick(payload, ['status'], 'WIP')),
    statusLabel: text(pick(payload, ['statusLabel'], '')),
    createdAt: text(pick(payload, ['createdAt'], '')),
    variances: listOf(payload.variances).map(toCostVariance)
  }
}

export function toCostRun(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    runNo: text(pick(payload, ['runNo'], '')),
    period: text(pick(payload, ['period'], '')),
    plantId: text(pick(payload, ['plantId'], '')),
    status: text(pick(payload, ['status'], 'COMPLETED')),
    statusLabel: text(pick(payload, ['statusLabel'], '')),
    orderCount: num(pick(payload, ['orderCount'], 0)),
    totalActual: num(pick(payload, ['totalActual'], 0)),
    totalStandard: num(pick(payload, ['totalStandard'], 0)),
    totalVariance: num(pick(payload, ['totalVariance'], 0)),
    totalTransferred: num(pick(payload, ['totalTransferred'], 0)),
    totalClosingWip: num(pick(payload, ['totalClosingWip'], 0)),
    currency: text(pick(payload, ['currency'], 'CNY')),
    runBy: text(pick(payload, ['runBy'], '')),
    runAt: text(pick(payload, ['runAt'], '')),
    remark: text(pick(payload, ['remark'], '')),
    settlements: listOf(payload.settlements).map(toCostSettlement)
  }
}

export function toCostRunPage(payload) {
  const items = mapItems(payload, toCostRun)
  return { items, total: items.length }
}

export function toCostVarianceReport(payload = {}) {
  return {
    orderId: text(pick(payload, ['orderId'], '')),
    orderNo: text(pick(payload, ['orderNo'], '')),
    period: text(pick(payload, ['period'], '')),
    actualTotal: num(pick(payload, ['actualTotal'], 0)),
    standardTotal: num(pick(payload, ['standardTotal'], 0)),
    varianceTotal: num(pick(payload, ['varianceTotal'], 0)),
    variances: listOf(payload.variances).map(toCostVariance)
  }
}

export function toWipBalance(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    orderId: text(pick(payload, ['orderId'], '')),
    orderNo: text(pick(payload, ['orderNo'], '')),
    materialId: text(pick(payload, ['materialId'], '')),
    materialCode: text(pick(payload, ['materialCode'], '')),
    plantId: text(pick(payload, ['plantId'], '')),
    period: text(pick(payload, ['period'], '')),
    openingWip: num(pick(payload, ['openingWip'], 0)),
    openingMaterial: num(pick(payload, ['openingMaterial'], 0)),
    openingLabor: num(pick(payload, ['openingLabor'], 0)),
    openingOverhead: num(pick(payload, ['openingOverhead'], 0)),
    currentMaterial: num(pick(payload, ['currentMaterial'], 0)),
    currentLabor: num(pick(payload, ['currentLabor'], 0)),
    currentOverhead: num(pick(payload, ['currentOverhead'], 0)),
    currentTotal: num(pick(payload, ['currentTotal'], 0)),
    transferredMaterial: num(pick(payload, ['transferredMaterial'], 0)),
    transferredLabor: num(pick(payload, ['transferredLabor'], 0)),
    transferredOverhead: num(pick(payload, ['transferredOverhead'], 0)),
    transferredCost: num(pick(payload, ['transferredCost'], 0)),
    closingWip: num(pick(payload, ['closingWip'], 0)),
    closingMaterial: num(pick(payload, ['closingMaterial'], 0)),
    closingLabor: num(pick(payload, ['closingLabor'], 0)),
    closingOverhead: num(pick(payload, ['closingOverhead'], 0)),
    status: text(pick(payload, ['status'], 'WIP')),
    statusLabel: text(pick(payload, ['statusLabel'], '')),
    runId: text(pick(payload, ['runId'], '')),
    updatedAt: text(pick(payload, ['updatedAt'], ''))
  }
}

export function toCostRestorationLine(payload = {}) {
  return {
    level: num(pick(payload, ['level'], 0)),
    materialId: text(pick(payload, ['materialId'], '')),
    materialCode: text(pick(payload, ['materialCode'], '')),
    materialName: text(pick(payload, ['materialName'], '')),
    element: text(pick(payload, ['element'], 'MATERIAL')),
    elementLabel: text(pick(payload, ['elementLabel'], '')),
    quantity: num(pick(payload, ['quantity'], 0)),
    unitCost: num(pick(payload, ['unitCost'], 0)),
    amount: num(pick(payload, ['amount'], 0)),
    remark: text(pick(payload, ['remark'], ''))
  }
}

export function toCostRestoration(payload = {}) {
  return {
    orderId: text(pick(payload, ['orderId'], '')),
    orderNo: text(pick(payload, ['orderNo'], '')),
    materialId: text(pick(payload, ['materialId'], '')),
    materialCode: text(pick(payload, ['materialCode'], '')),
    period: text(pick(payload, ['period'], '')),
    quantity: num(pick(payload, ['quantity'], 0)),
    unitCost: num(pick(payload, ['unitCost'], 0)),
    totalCost: num(pick(payload, ['totalCost'], 0)),
    materialCost: num(pick(payload, ['materialCost'], 0)),
    laborCost: num(pick(payload, ['laborCost'], 0)),
    overheadCost: num(pick(payload, ['overheadCost'], 0)),
    standardId: text(pick(payload, ['standardId'], '')),
    lines: listOf(payload.lines).map(toCostRestorationLine)
  }
}

export function toProductionOrderOption(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    orderNo: text(pick(payload, ['orderNo'], '')),
    materialId: text(pick(payload, ['materialId'], '')),
    materialCode: text(pick(payload, ['materialCode'], '')),
    materialName: text(pick(payload, ['materialName'], '')),
    plantId: text(pick(payload, ['plantId'], '')),
    quantity: num(pick(payload, ['quantity', 'qty'], 0)),
    unit: text(pick(payload, ['unit'], '')),
    status: text(pick(payload, ['status'], ''))
  }
}

export function toMaterialOption(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    code: text(pick(payload, ['code'], '')),
    name: text(pick(payload, ['name'], '')),
    unit: text(pick(payload, ['unit'], '')),
    spec: text(pick(payload, ['spec'], ''))
  }
}

export function toPlantOption(payload = {}) {
  return {
    id: text(pick(payload, ['id'], '')),
    code: text(pick(payload, ['code'], '')),
    name: text(pick(payload, ['name'], '')),
    companyId: text(pick(payload, ['companyId'], ''))
  }
}

export function toCostStandardRequest(body = {}, material = null, plantId = '') {
  return {
    materialId: body.materialId || material?.id || '',
    plantId: body.plantId || plantId || '',
    period: body.period,
    currency: body.currency || 'CNY',
    description: body.description || null,
    lines: (body.lines || []).map(line => ({
      element: line.element,
      componentMaterialId: line.componentMaterialId || null,
      operationSeq: line.operationSeq === '' || line.operationSeq === undefined
        ? null : Number(line.operationSeq),
      operationCode: line.operationCode || null,
      quantity: Number(line.quantity || 1),
      rate: Number(line.rate || line.amount || 0),
      amount: Number(line.amount || 0),
      unit: line.unit || null,
      remark: line.remark || null
    }))
  }
}

export function toCostRollupRequest(body = {}, material = null, plantId = '') {
  return {
    materialId: body.materialId || material?.id || '',
    plantId: body.plantId || plantId || '',
    period: body.period,
    currency: body.currency || 'CNY',
    laborRate: Number(body.laborRate || 0),
    overheadRate: Number(body.overheadRate || 0),
    description: body.description || null
  }
}

export function toCostCollectRequest(body = {}, order = null) {
  return {
    orderId: body.orderId || order?.id || '',
    element: body.element,
    sourceType: body.sourceType || 'MANUAL',
    sourceRef: body.sourceRef || `MANUAL-${Date.now()}`,
    componentMaterialId: body.componentMaterialId || null,
    quantity: Number(body.quantity || 0),
    unit: body.unit || null,
    rate: Number(body.rate || 0),
    amount: Number(body.amount || 0),
    period: body.period,
    currency: body.currency || 'CNY',
    remark: body.remark || null
  }
}
