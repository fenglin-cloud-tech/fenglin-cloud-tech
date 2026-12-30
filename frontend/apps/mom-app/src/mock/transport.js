// 本地 mock 传输层：与 /api/mom/** 的 REST 约定同形，返回与真实适配层一致的视图模型
// 通过 VITE_MOM_MOCK、?momMock=、localStorage fl.mom.mock 或界面开关显式切换
import { createSeed } from './data'
import { buildCostRun, buildStandardRow, materialOfCode, restoreStandard, rollupLines, round2, round4,
  settlementToWip } from './costData'
import { addDays, daysBetween, isWeekend, round, today } from '../format'

const delay = ms => new Promise(resolve => setTimeout(resolve, ms))

function fail(status, code, message) {
  const error = new Error(message)
  error.status = status
  error.code = code
  return error
}

function splitPath(path) {
  const [rawPath, rawQuery = ''] = String(path).split('?')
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

function nextId(prefix) {
  return `${prefix}_${Date.now().toString(36)}${Math.floor(Math.random() * 10000)}`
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

function includesKeyword(keyword, values) {
  if (!keyword) {
    return true
  }
  const text = String(keyword).trim().toLowerCase()
  return values.some(value => String(value || '').toLowerCase().includes(text))
}

function paginate(items, query, defaultSize = 10) {
  const page = Math.max(1, Number(query.page) || 1)
  const size = Math.max(1, Number(query.size) || defaultSize)
  const start = (page - 1) * size
  return { items: items.slice(start, start + size), total: items.length, page, size }
}

function flattenLines(lines = [], depth = 1) {
  const rows = []
  lines.forEach(item => {
    rows.push({ ...item, depth })
    if (item.children?.length) {
      rows.push(...flattenLines(item.children, depth + 1))
    }
  })
  return rows
}

function bomStats(bom) {
  const flat = flattenLines(bom.lines || [])
  return {
    lineCount: flat.length,
    levelCount: flat.reduce((max, item) => Math.max(max, item.depth), 0),
    substituteCount: flat.reduce((total, item) => total + (item.substitutes?.length || 0), 0)
  }
}

function bomListItem(bom) {
  return {
    id: bom.id,
    bomNo: bom.bomNo,
    name: bom.name,
    materialCode: bom.materialCode,
    materialName: bom.materialName,
    spec: bom.spec,
    unit: bom.unit,
    version: bom.version,
    status: bom.status,
    effectDate: bom.effectDate,
    expiryDate: bom.expiryDate,
    plant: bom.plant,
    owner: bom.owner,
    scrapRate: bom.scrapRate,
    yieldRate: bom.yieldRate,
    description: bom.description,
    ...bomStats(bom)
  }
}

function routeSummary(route) {
  if (!route) {
    return null
  }
  return {
    id: route.id,
    code: route.code,
    name: route.name,
    version: route.version,
    status: route.status,
    effectDate: route.effectDate,
    owner: route.owner,
    operationCount: route.operations.length
  }
}

function buildMrpResults(state, params, runSeq) {
  const demandDate = params.demandDate || today()
  const includeInventory = params.includeInventory !== false
  const safetyStockMode = params.safetyStockMode || 'MATERIAL'
  const policy = params.lotPolicy || 'LOT_FOR_LOT'
  return state.mrpMaterials.map((base, index) => {
    const onHand = includeInventory ? base.onHand : 0
    const scheduledReceipts = includeInventory ? base.scheduledReceipts : 0
    const safetyStock = safetyStockMode === 'NONE' ? 0 : base.safetyStock
    const netRequirement = Math.max(0, base.grossRequirement + safetyStock - onHand - scheduledReceipts)
    let plannedOrderQty = netRequirement
    if (policy === 'FIXED' && netRequirement > 0) {
      plannedOrderQty = Math.ceil(netRequirement / 500) * 500
    }
    if (policy === 'WEEKLY' && netRequirement > 0) {
      plannedOrderQty = Math.ceil(netRequirement / 1000) * 1000
    }
    const orderDate = addDays(demandDate, -base.leadTimeDays)
    return {
      id: `mrp_${runSeq}_${index + 1}`,
      materialCode: base.materialCode,
      materialName: base.materialName,
      unit: base.unit,
      demandDate,
      grossRequirement: base.grossRequirement,
      onHand,
      scheduledReceipts,
      safetyStock,
      netRequirement: round(netRequirement, 0),
      plannedOrderQty,
      orderType: base.orderType,
      leadTimeDays: base.leadTimeDays,
      orderDate,
      source: base.source,
      shortage: plannedOrderQty > 0 && orderDate < today()
    }
  })
}

function mrpSummary(results) {
  return {
    materialCount: results.length,
    grossRequirement: results.reduce((total, item) => total + item.grossRequirement, 0),
    netRequirement: results.reduce((total, item) => total + item.netRequirement, 0),
    plannedOrderQty: results.reduce((total, item) => total + item.plannedOrderQty, 0),
    plannedOrders: results.filter(item => item.plannedOrderQty > 0).length,
    shortageItems: results.filter(item => item.shortage).length
  }
}

function buildMrpRun(state, params, runNo, createdAt, durationMs) {
  const runSeq = state.mrpRuns.length + 1
  const results = buildMrpResults(state, params, runSeq)
  return {
    id: `run_${Date.now().toString(36)}${runSeq}`,
    runNo,
    createdAt,
    durationMs,
    params,
    results,
    summary: mrpSummary(results)
  }
}

function scheduleSummary(schedule) {
  const tasks = schedule.rows.flatMap(row => row.tasks)
  return {
    workCenterCount: schedule.rows.length,
    taskCount: tasks.length,
    planned: tasks.filter(item => item.status === 'PLANNED').length,
    released: tasks.filter(item => item.status === 'RELEASED').length,
    inProgress: tasks.filter(item => item.status === 'IN_PROGRESS').length
  }
}

export function createMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 80
  const state = clone(seed)

  // ---------------------------------------------------------------- 成本核算辅助
  function costMaterial(idOrCode) {
    return state.costMaterials.find(item => item.id === idOrCode || item.code === idOrCode)
      || materialOfCode(idOrCode)
  }

  function costStandardRows() {
    return state.costStandards.slice().sort((left, right) =>
      `${right.period}-${String(right.version).padStart(3, '0')}`
        .localeCompare(`${left.period}-${String(left.version).padStart(3, '0')}`))
  }

  function nextCostVersion(materialId, plantId, period) {
    const versions = state.costStandards
      .filter(item => item.materialId === materialId && item.plantId === plantId
        && item.period === period)
      .map(item => Number(item.version) || 0)
    return (versions.length ? Math.max(...versions) : 0) + 1
  }

  function costRunOf(id) {
    const run = state.costRuns.find(item => item.id === id)
    if (!run) {
      throw fail(404, 'FL404404', '成本结算批次不存在')
    }
    return run
  }

  function costOrderView(order) {
    const material = costMaterial(order.materialCode)
    return {
      id: order.id,
      orderNo: order.orderNo,
      materialId: material.id,
      materialCode: order.materialCode,
      materialName: order.materialName,
      plantId: state.costPlants[0].id,
      quantity: Number(order.qty || 0),
      unit: order.unit,
      status: order.status
    }
  }

  function openingOf(orderId, period) {
    const rows = state.costWipBalances
      .filter(item => item.orderId === orderId && item.period < period)
      .sort((left, right) => String(right.period).localeCompare(String(left.period)))
    const row = rows[0]
    return row ? { material: row.closingMaterial, labor: row.closingLabor,
      overhead: row.closingOverhead } : { material: 0, labor: 0, overhead: 0 }
  }

  function bomTreePayload(materialId) {
    const material = costMaterial(materialId)
    const bom = state.boms.find(item => item.materialCode === material.code)
    if (!bom) {
      return null
    }
    return { bom: bomListItem(bom), lines: clone(bom.lines) }
  }


  if (!state.mrpRuns.length) {
    const run = buildMrpRun(
      state,
      { ...state.mrpParams },
      'MRP-20261218-01',
      '2026-12-18T08:40:00',
      1280
    )
    state.mrpRuns.push(run)
  }

  function bomOf(id) {
    const bom = state.boms.find(item => item.id === id)
    if (!bom) {
      throw fail(404, 'FL404404', 'BOM 不存在')
    }
    return bom
  }

  function routeOfBom(bomId) {
    return state.routes.find(item => item.bomId === bomId)
  }

  function ecnOf(id) {
    const item = state.ecns.find(ecn => ecn.id === id)
    if (!item) {
      throw fail(404, 'FL404404', 'ECN 不存在')
    }
    return item
  }

  function bomDetail(bom) {
    const route = routeOfBom(bom.id)
    return {
      ...bom,
      ...bomStats(bom),
      route: routeSummary(route),
      ecns: state.ecns
        .filter(item => item.bomId === bom.id)
        .slice()
        .sort((left, right) => String(right.createdAt).localeCompare(String(left.createdAt)))
    }
  }

  function routeDetail(route) {
    return {
      ...route,
      operationCount: route.operations.length,
      totalSetupMinutes: route.operations.reduce((total, item) => total + Number(item.setupMinutes || 0), 0),
      totalRunMinutes: route.operations.reduce((total, item) => total + Number(item.runMinutes || 0), 0),
      parameterCount: route.operations.reduce((total, item) => total + item.parameters.length, 0)
    }
  }

  function listBoms(query) {
    const source = state.boms.filter(item =>
      (query.status ? item.status === query.status : true)
      && includesKeyword(query.keyword, [item.bomNo, item.name, item.materialCode, item.materialName, item.owner, item.plant]))
    const summary = {
      total: state.boms.length,
      released: state.boms.filter(item => item.status === 'RELEASED').length,
      draft: state.boms.filter(item => item.status === 'DRAFT').length,
      inactive: state.boms.filter(item => item.status === 'INACTIVE').length,
      substituteCount: state.boms.reduce((total, item) => total + bomStats(item).substituteCount, 0),
      levelCount: state.boms.reduce((max, item) => Math.max(max, bomStats(item).levelCount), 0),
      avgScrapRate: round(
        state.boms.reduce((total, item) => total + Number(item.scrapRate || 0), 0) / (state.boms.length || 1),
        2
      )
    }
    return { ...paginate(source.map(bomListItem), query), summary }
  }

  function listEcns(query) {
    const source = state.ecns
      .filter(item => (query.status ? item.status === query.status : true))
      .filter(item => (query.type ? item.type === query.type : true))
      .filter(item => (query.bomId ? item.bomId === query.bomId : true))
      .filter(item => includesKeyword(query.keyword, [item.ecnNo, item.title, item.bomNo, item.bomName, item.applicant]))
      .slice()
      .sort((left, right) => String(right.createdAt).localeCompare(String(left.createdAt)))
    const summary = {
      total: state.ecns.length,
      pending: state.ecns.filter(item => item.status === 'PENDING').length,
      approved: state.ecns.filter(item => item.status === 'APPROVED').length,
      rejected: state.ecns.filter(item => item.status === 'REJECTED').length,
      draft: state.ecns.filter(item => item.status === 'DRAFT').length
    }
    return { ...paginate(source, query), summary }
  }

  function listMps(query) {
    const source = state.mps
      .filter(item => (query.status ? item.status === query.status : true))
      .filter(item => (query.period ? item.period === query.period : true))
      .filter(item => includesKeyword(query.keyword, [item.mpsNo, item.materialCode, item.materialName, item.planner]))
      .slice()
      .sort((left, right) => String(left.demandDate).localeCompare(String(right.demandDate)))
    const summary = {
      total: state.mps.length,
      draft: state.mps.filter(item => item.status === 'DRAFT').length,
      confirmed: state.mps.filter(item => item.status === 'CONFIRMED').length,
      closed: state.mps.filter(item => item.status === 'CLOSED').length,
      plannedQty: state.mps.reduce((total, item) => total + Number(item.quantity || 0), 0),
      confirmedQty: state.mps
        .filter(item => item.status === 'CONFIRMED')
        .reduce((total, item) => total + Number(item.quantity || 0), 0)
    }
    return { ...paginate(source, query), summary }
  }

  function listWorkOrders(query) {
    const source = state.workOrders
      .filter(item => (query.status ? item.status === query.status : true))
      .filter(item => includesKeyword(query.keyword, [item.orderNo, item.materialCode, item.materialName, item.workCenterName]))
      .slice()
      .sort((left, right) => String(left.planStart).localeCompare(String(right.planStart)))
    const summary = {
      total: state.workOrders.length,
      planned: state.workOrders.filter(item => item.status === 'PLANNED').length,
      released: state.workOrders.filter(item => item.status === 'RELEASED').length,
      inProgress: state.workOrders.filter(item => item.status === 'IN_PROGRESS').length,
      done: state.workOrders.filter(item => item.status === 'DONE').length,
      pendingRelease: state.workOrders.filter(item => item.status === 'PLANNED').length
    }
    return { ...paginate(source, query), summary }
  }

  // ------------------------------------------------ 车间执行
  function listDispatches(query) {
    const source = state.dispatches
      .filter(item => (query.status ? item.status === query.status : true))
      .filter(item => (query.workCenter ? item.workCenterCode === query.workCenter : true))
      .filter(item => includesKeyword(query.keyword,
        [item.orderNo, item.materialCode, item.materialName, item.operationName, item.workCenterName, item.operator, item.teamName]))
      .slice()
      .sort((left, right) => String(left.planStart).localeCompare(String(right.planStart)))
    const planQty = state.dispatches.reduce((total, item) => total + item.planQty, 0)
    const goodQty = state.dispatches.reduce((total, item) => total + item.reportedGood, 0)
    const defectQty = state.dispatches.reduce((total, item) => total + item.reportedDefect, 0)
    return {
      ...paginate(source, query),
      summary: {
        total: state.dispatches.length,
        pending: state.dispatches.filter(item => item.status === 'PENDING').length,
        dispatched: state.dispatches.filter(item => item.status === 'DISPATCHED').length,
        inProgress: state.dispatches.filter(item => item.status === 'IN_PROGRESS').length,
        done: state.dispatches.filter(item => item.status === 'DONE').length,
        planQty,
        goodQty,
        defectQty,
        yieldRate: goodQty ? round(goodQty / (goodQty + defectQty), 4) : 0
      }
    }
  }

  function dispatchOf(id) {
    const item = state.dispatches.find(row => row.id === id)
    if (!item) {
      throw fail(404, 'FL404404', '派工任务不存在')
    }
    return item
  }

  function listReports(query) {
    const source = state.reports
      .slice()
      .sort((left, right) => String(right.reportedAt).localeCompare(String(left.reportedAt)))
      .filter(item => includesKeyword(query.keyword, [item.reportNo, item.orderNo, item.materialName, item.operator, item.workCenterName]))
    const goodQty = source.reduce((total, item) => total + item.goodQty, 0)
    const defectQty = source.reduce((total, item) => total + item.defectQty, 0)
    return {
      ...paginate(source, query),
      summary: {
        total: source.length,
        goodQty,
        defectQty,
        workHours: round(source.reduce((total, item) => total + item.workHours, 0), 1),
        defectRate: goodQty + defectQty ? round(defectQty / (goodQty + defectQty), 4) : 0
      }
    }
  }

  function createReport(body, actor) {
    const dispatch = dispatchOf(requireText(body.dispatchId, '请选择派工任务'))
    if (dispatch.status === 'PENDING') {
      throw fail(409, 'FL409201', '请先完成派工再报工')
    }
    if (dispatch.status === 'DONE') {
      throw fail(409, 'FL409202', '该任务已完工，不可继续报工')
    }
    const goodQty = Number(body.goodQty || 0)
    const defectQty = Number(body.defectQty || 0)
    const workHours = Number(body.workHours || 0)
    if (goodQty < 0 || defectQty < 0 || goodQty + defectQty <= 0) {
      throw fail(400, 'FL400201', '良品与不良数量之和必须大于 0')
    }
    if (goodQty + defectQty > dispatch.planQty - dispatch.reportedGood - dispatch.reportedDefect) {
      throw fail(400, 'FL400202', '报工数量超出剩余计划数量')
    }
    if (!(workHours > 0)) {
      throw fail(400, 'FL400203', '请填写有效的工时')
    }
    const report = {
      id: nextId('rep'),
      reportNo: `RPT-${today().replace(/-/g, '')}-${String(state.reports.length + 1).padStart(2, '0')}`,
      dispatchId: dispatch.id,
      orderNo: dispatch.orderNo,
      materialName: dispatch.materialName,
      operationName: dispatch.operationName,
      workCenterName: dispatch.workCenterName,
      operator: body.operator || dispatch.operator || actor || '当前用户',
      shift: dispatch.shift,
      goodQty,
      defectQty,
      workHours: round(workHours, 1),
      defectReason: body.defectReason || '',
      reportedAt: nowText()
    }
    dispatch.reportedGood += goodQty
    dispatch.reportedDefect += defectQty
    dispatch.lastReportAt = report.reportedAt
    const finished = dispatch.reportedGood + dispatch.reportedDefect >= dispatch.planQty
    dispatch.status = finished ? 'DONE' : 'IN_PROGRESS'
    const wipRow = state.wip.find(item => item.orderNo === dispatch.orderNo)
    if (wipRow) {
      wipRow.goodQty = dispatch.reportedGood
      wipRow.defectQty = dispatch.reportedDefect
      wipRow.progress = round((dispatch.reportedGood + dispatch.reportedDefect) / dispatch.planQty, 4)
      wipRow.status = dispatch.status
    }
    state.reports.unshift(report)
    return report
  }

  function listBarcodes(query) {
    const source = state.barcodes
      .filter(item => (query.status ? item.status === query.status : true))
      .filter(item => includesKeyword(query.keyword,
        [item.barcode, item.orderNo, item.materialCode, item.materialName, item.batchNo, item.workCenterName]))
      .slice()
      .sort((left, right) => String(right.printedAt).localeCompare(String(left.printedAt)))
    return {
      ...paginate(source, query),
      summary: {
        total: state.barcodes.length,
        inProcess: state.barcodes.filter(item => item.status === 'IN_PROCESS').length,
        finished: state.barcodes.filter(item => item.status === 'FINISHED').length,
        hold: state.barcodes.filter(item => item.status === 'HOLD').length,
        qty: state.barcodes.reduce((total, item) => total + item.qty, 0)
      }
    }
  }

  function listWip(query) {
    const source = state.wip
      .filter(item => (query.status ? item.status === query.status : true))
      .filter(item => (query.workCenter ? item.workCenterCode === query.workCenter : true))
      .filter(item => includesKeyword(query.keyword, [item.orderNo, item.materialCode, item.materialName, item.operationName, item.workCenterName]))
    const active = state.wip.filter(item => !['DONE'].includes(item.status))
    return {
      items: source,
      total: source.length,
      summary: {
        orders: state.wip.length,
        active: active.length,
        inputQty: state.wip.reduce((total, item) => total + item.inputQty, 0),
        goodQty: state.wip.reduce((total, item) => total + item.goodQty, 0),
        defectQty: state.wip.reduce((total, item) => total + item.defectQty, 0),
        avgProgress: active.length ? round(active.reduce((total, item) => total + item.progress, 0) / active.length, 4) : 0,
        delayed: state.wip.filter(item => item.planEnd < today() && item.progress < 1).length
      }
    }
  }

  function andonOf(id) {
    const item = state.andons.find(row => row.id === id)
    if (!item) {
      throw fail(404, 'FL404404', '安灯异常不存在')
    }
    return item
  }

  function listAndons(query) {
    const source = state.andons
      .filter(item => (query.status ? item.status === query.status : true))
      .filter(item => (query.type ? item.type === query.type : true))
      .filter(item => includesKeyword(query.keyword,
        [item.andonNo, item.workCenterName, item.equipmentName, item.orderNo, item.description, item.raisedBy]))
      .slice()
      .sort((left, right) => String(right.raisedAt).localeCompare(String(left.raisedAt)))
    const responded = state.andons.filter(item => Number.isFinite(item.responseMinutes))
    return {
      ...paginate(source, query),
      summary: {
        total: state.andons.length,
        open: state.andons.filter(item => item.status === 'OPEN').length,
        ack: state.andons.filter(item => item.status === 'ACK').length,
        closed: state.andons.filter(item => item.status === 'CLOSED').length,
        high: state.andons.filter(item => item.level === 'HIGH' && item.status !== 'CLOSED').length,
        avgResponseMinutes: responded.length
          ? round(responded.reduce((total, item) => total + item.responseMinutes, 0) / responded.length, 0)
          : 0
      }
    }
  }

  function createAndon(body, actor) {
    const type = requireText(body.type, '请选择异常类型')
    if (!['EQUIPMENT', 'MATERIAL', 'QUALITY', 'PROCESS', 'SAFETY'].includes(type)) {
      throw fail(400, 'FL400204', '异常类型不合法')
    }
    const day = today().replace(/-/g, '')
    const item = {
      id: nextId('andon'),
      andonNo: `ANDON-${day}-${String(state.andons.length + 1).padStart(2, '0')}`,
      type,
      level: body.level || 'MEDIUM',
      workCenterCode: String(body.workCenterCode || ''),
      workCenterName: String(body.workCenterName || body.workCenterCode || '未指定工作中心'),
      equipmentCode: String(body.equipmentCode || ''),
      equipmentName: String(body.equipmentName || ''),
      orderNo: String(body.orderNo || ''),
      description: requireText(body.description, '请填写异常描述'),
      status: 'OPEN',
      raisedBy: actor || '当前用户',
      raisedAt: nowText(),
      ackBy: '',
      ackAt: '',
      resolvedBy: '',
      resolvedAt: '',
      resolution: '',
      responseMinutes: null
    }
    state.andons.unshift(item)
    return item
  }

  function executionDashboard() {
    const planQty = state.dispatches.reduce((total, item) => total + item.planQty, 0)
    const goodQty = state.dispatches.reduce((total, item) => total + item.reportedGood, 0)
    const defectQty = state.dispatches.reduce((total, item) => total + item.reportedDefect, 0)
    const baseHours = [
      { hour: '08', goodQty: 720, defectQty: 12 },
      { hour: '09', goodQty: 860, defectQty: 16 },
      { hour: '10', goodQty: 940, defectQty: 11 },
      { hour: '11', goodQty: 880, defectQty: 14 },
      { hour: '12', goodQty: 420, defectQty: 6 },
      { hour: '13', goodQty: 760, defectQty: 10 },
      { hour: '14', goodQty: 920, defectQty: 13 },
      { hour: '15', goodQty: 980, defectQty: 9 },
      { hour: '16', goodQty: 870, defectQty: 12 },
      { hour: '17', goodQty: 640, defectQty: 8 },
      { hour: '18', goodQty: 380, defectQty: 5 },
      { hour: '19', goodQty: 210, defectQty: 3 }
    ]
    const centers = new Map()
    state.dispatches.forEach(item => {
      if (!centers.has(item.workCenterCode)) {
        centers.set(item.workCenterCode, {
          workCenterCode: item.workCenterCode,
          workCenterName: item.workCenterName,
          planQty: 0,
          goodQty: 0,
          defectQty: 0,
          orders: 0
        })
      }
      const center = centers.get(item.workCenterCode)
      center.planQty += item.planQty
      center.goodQty += item.reportedGood
      center.defectQty += item.reportedDefect
      center.orders += 1
    })
    const defects = new Map()
    state.reports.forEach(item => {
      const key = item.defectReason || 'OTHER'
      defects.set(key, (defects.get(key) || 0) + item.defectQty)
    })
    return {
      summary: {
        planQty,
        goodQty,
        defectQty,
        yieldRate: goodQty + defectQty ? round(goodQty / (goodQty + defectQty), 4) : 0,
        completionRate: planQty ? round(goodQty / planQty, 4) : 0,
        activeOrders: state.wip.filter(item => !['DONE'].includes(item.status)).length,
        openAndons: state.andons.filter(item => item.status !== 'CLOSED').length,
        highAndons: state.andons.filter(item => item.level === 'HIGH' && item.status !== 'CLOSED').length,
        operators: new Set(state.dispatches.map(item => item.operator).filter(Boolean)).size
      },
      hourly: baseHours,
      workCenters: [...centers.values()].map(item => ({
        ...item,
        progress: item.planQty ? round((item.goodQty + item.defectQty) / item.planQty, 4) : 0
      })),
      defects: [...defects.entries()]
        .map(([reason, qty]) => ({ reason, qty }))
        .sort((left, right) => right.qty - left.qty),
      andons: state.andons
        .filter(item => item.status !== 'CLOSED')
        .slice()
        .sort((left, right) => String(right.raisedAt).localeCompare(String(left.raisedAt)))
        .slice(0, 5)
    }
  }

  // ------------------------------------------------ 质量管理
  function inspectionOf(id) {
    const item = state.inspections.find(row => row.id === id)
    if (!item) {
      throw fail(404, 'FL404404', '检验单不存在')
    }
    return item
  }

  function listInspections(query) {
    const source = state.inspections
      .filter(item => (query.type ? item.type === query.type : true))
      .filter(item => (query.status ? item.status === query.status : true))
      .filter(item => includesKeyword(query.keyword,
        [item.inspectionNo, item.materialCode, item.materialName, item.batchNo, item.supplier, item.orderNo, item.inspector]))
      .slice()
      .sort((left, right) => String(right.createdAt).localeCompare(String(left.createdAt)))
    const decided = state.inspections.filter(item => item.status !== 'PENDING')
    const accepted = decided.filter(item => ['PASS', 'CONCESSION'].includes(item.status))
    return {
      ...paginate(source, query),
      summary: {
        total: state.inspections.length,
        pending: state.inspections.filter(item => item.status === 'PENDING').length,
        pass: state.inspections.filter(item => item.status === 'PASS').length,
        fail: state.inspections.filter(item => item.status === 'FAIL').length,
        concession: state.inspections.filter(item => item.status === 'CONCESSION').length,
        passRate: decided.length ? round(accepted.length / decided.length, 4) : 0,
        samples: state.inspections.reduce((total, item) => total + item.sampleSize, 0)
      }
    }
  }

  function judgeInspection(id, body, actor) {
    const item = inspectionOf(id)
    if (item.status !== 'PENDING') {
      throw fail(409, 'FL409301', '该检验单已完成判定')
    }
    const decision = String(body.decision || '').toUpperCase()
    if (!['PASS', 'FAIL', 'CONCESSION'].includes(decision)) {
      throw fail(400, 'FL400301', '请选择有效的判定结论')
    }
    const rejectQty = Number(body.rejectQty ?? item.rejectQty ?? 0)
    if (rejectQty < 0 || rejectQty > item.sampleSize) {
      throw fail(400, 'FL400302', '不良数需在 0 与抽样数之间')
    }
    item.status = decision
    item.rejectQty = rejectQty
    item.acceptQty = item.sampleSize - rejectQty
    item.decidedAt = nowText()
    item.comment = String(body.comment || '')
    item.inspector = actor || item.inspector
    return item
  }

  function ncrOf(id) {
    const item = state.ncrs.find(row => row.id === id)
    if (!item) {
      throw fail(404, 'FL404404', 'NCR 不存在')
    }
    return item
  }

  function listNcrs(query) {
    const source = state.ncrs
      .filter(item => (query.status ? item.status === query.status : true))
      .filter(item => (query.severity ? item.severity === query.severity : true))
      .filter(item => includesKeyword(query.keyword,
        [item.ncrNo, item.materialCode, item.materialName, item.batchNo, item.title, item.owner]))
      .slice()
      .sort((left, right) => String(right.createdAt).localeCompare(String(left.createdAt)))
    return {
      ...paginate(source, query),
      summary: {
        total: state.ncrs.length,
        open: state.ncrs.filter(item => item.status === 'OPEN').length,
        analysis: state.ncrs.filter(item => item.status === 'ANALYSIS').length,
        action: state.ncrs.filter(item => item.status === 'ACTION').length,
        closed: state.ncrs.filter(item => item.status === 'CLOSED').length,
        overdue: state.ncrs.filter(item => item.status !== 'CLOSED' && item.dueDate && item.dueDate < today()).length
      }
    }
  }

  function createNcr(body, actor) {
    const inspection = body.inspectionId
      ? state.inspections.find(item => item.id === body.inspectionId)
      : null
    const item = {
      id: nextId('ncr'),
      ncrNo: `NCR-2026-${String(42 + state.ncrs.length + 1).padStart(4, '0')}`,
      source: body.source || inspection?.type || 'IPQC',
      inspectionNo: inspection?.inspectionNo || String(body.inspectionNo || ''),
      materialCode: inspection?.materialCode || String(body.materialCode || ''),
      materialName: inspection?.materialName || String(body.materialName || ''),
      batchNo: inspection?.batchNo || String(body.batchNo || ''),
      defectQty: Number(body.defectQty || inspection?.rejectQty || 1),
      lotQty: Number(body.lotQty || inspection?.sampleSize || 1),
      severity: body.severity || 'MAJOR',
      status: 'OPEN',
      title: requireText(body.title, '请填写 NCR 标题'),
      owner: body.owner || actor || '当前用户',
      createdAt: nowText(),
      dueDate: body.dueDate || '',
      closedAt: '',
      containment: String(body.containment || ''),
      rootCause: '',
      corrective: '',
      preventive: '',
      eightD: [
        { stage: 'D1', title: '成立小组', content: '', owner: '', date: '', done: false },
        { stage: 'D2', title: '描述问题', content: '', owner: '', date: '', done: false },
        { stage: 'D3', title: '临时围堵', content: '', owner: '', date: '', done: false },
        { stage: 'D4', title: '根本原因', content: '', owner: '', date: '', done: false },
        { stage: 'D5', title: '纠正措施', content: '', owner: '', date: '', done: false },
        { stage: 'D6', title: '实施验证', content: '', owner: '', date: '', done: false },
        { stage: 'D7', title: '预防再发', content: '', owner: '', date: '', done: false },
        { stage: 'D8', title: '总结表彰', content: '', owner: '', date: '', done: false }
      ]
    }
    state.ncrs.unshift(item)
    return item
  }

  function advanceEightD(id, body, actor) {
    const item = ncrOf(id)
    if (item.status === 'CLOSED') {
      throw fail(409, 'FL409302', 'NCR 已关闭，不可继续推进 8D')
    }
    const stage = requireText(body.stage, '请选择 8D 阶段')
    const target = item.eightD.find(row => row.stage === stage)
    if (!target) {
      throw fail(400, 'FL400303', '8D 阶段不存在')
    }
    target.content = String(body.content ?? target.content ?? '')
    target.owner = String(body.owner ?? target.owner ?? actor ?? '')
    target.done = body.done !== false
    target.date = target.done ? (body.date || today()) : ''
    if (stage === 'D8' && target.done) {
      item.status = 'CLOSED'
      item.closedAt = nowText()
    } else if (['D5', 'D6', 'D7'].includes(stage)) {
      item.status = 'ACTION'
    } else if (['D2', 'D3', 'D4'].includes(stage)) {
      item.status = 'ANALYSIS'
    }
    return item
  }

  function traceOf(query) {
    const keyword = String(query.batchNo || query.keyword || '').trim()
    const batches = state.traceBatches
    if (!keyword) {
      return batches[0]
    }
    const item = batches.find(row => row.batchNo === keyword)
      || batches.find(row => includesKeyword(keyword, [row.batchNo, row.materialCode, row.materialName, row.orderNo]))
    if (!item) {
      throw fail(404, 'FL404404', `未找到批次 ${keyword} 的追溯记录`)
    }
    return item
  }

  function spcChartOf(key) {
    const chart = state.spcCharts.find(item => item.key === key)
    if (!chart) {
      throw fail(404, 'FL404404', 'SPC 控制图不存在')
    }
    return chart
  }

  // ------------------------------------------------ 设备与 TPM
  function listEquipment(query) {
    const source = state.equipmentAssets
      .filter(item => (query.status ? item.status === query.status : true))
      .filter(item => (query.criticality ? item.criticality === query.criticality : true))
      .filter(item => includesKeyword(query.keyword,
        [item.code, item.name, item.model, item.category, item.workCenterName, item.vendor]))
    return {
      items: source,
      total: source.length,
      summary: {
        total: state.equipmentAssets.length,
        running: state.equipmentAssets.filter(item => item.status === 'RUNNING').length,
        idle: state.equipmentAssets.filter(item => item.status === 'IDLE').length,
        maintenance: state.equipmentAssets.filter(item => item.status === 'MAINTENANCE').length,
        fault: state.equipmentAssets.filter(item => item.status === 'FAULT').length,
        critical: state.equipmentAssets.filter(item => item.criticality === 'A').length,
        avgOee: state.equipmentAssets.length
          ? round(state.equipmentAssets.reduce((total, item) => total + item.oee, 0) / state.equipmentAssets.length, 4)
          : 0
      }
    }
  }

  function listMaintenance(query) {
    const source = state.maintenancePlans
      .filter(item => (query.status ? item.status === query.status : true))
      .filter(item => (query.type ? item.type === query.type : true))
      .filter(item => includesKeyword(query.keyword,
        [item.planNo, item.equipmentCode, item.equipmentName, item.workCenterName, item.owner]))
      .slice()
      .sort((left, right) => String(left.nextDue).localeCompare(String(right.nextDue)))
    const total = state.maintenancePlans.length
    return {
      ...paginate(source, query),
      summary: {
        total,
        pending: state.maintenancePlans.filter(item => item.status === 'PENDING').length,
        overdue: state.maintenancePlans.filter(item => item.status === 'OVERDUE').length,
        done: state.maintenancePlans.filter(item => item.status === 'DONE').length,
        compliance: total
          ? round(state.maintenancePlans.filter(item => item.status === 'DONE').length / total, 4)
          : 0
      }
    }
  }

  function executeMaintenance(id, body, actor) {
    const plan = state.maintenancePlans.find(item => item.id === id)
    if (!plan) {
      throw fail(404, 'FL404404', '保养计划不存在')
    }
    if (plan.status === 'DONE') {
      throw fail(409, 'FL409401', '本期计划已完成')
    }
    const result = String(body.result || 'OK').toUpperCase()
    plan.status = 'DONE'
    plan.lastDoneAt = nowText()
    plan.nextDue = addDays(today(), plan.cycleDays)
    plan.lastResult = result
    plan.lastRemark = String(body.remark || '')
    plan.owner = body.operator || plan.owner || actor || '当前用户'
    if (result === 'NG') {
      const code = `RO-${today().replace(/-/g, '')}-${String(state.repairOrders.length + 1).padStart(2, '0')}`
      state.repairOrders.unshift({
        id: nextId('rp'),
        repairNo: code,
        equipmentCode: plan.equipmentCode,
        equipmentName: plan.equipmentName,
        workCenterName: plan.workCenterName,
        faultType: '点检异常',
        level: 'NORMAL',
        description: `点检发现异常：${body.remark || '请补充异常现象'}`,
        reportedBy: plan.owner,
        reportedAt: nowText(),
        status: 'OPEN',
        assignee: '设备维修组',
        downMinutes: 0,
        solution: '',
        closedAt: '',
        partsUsed: []
      })
    }
    return plan
  }

  function listRepairs(query) {
    const source = state.repairOrders
      .filter(item => (query.status ? item.status === query.status : true))
      .filter(item => (query.level ? item.level === query.level : true))
      .filter(item => includesKeyword(query.keyword,
        [item.repairNo, item.equipmentCode, item.equipmentName, item.faultType, item.description, item.reportedBy, item.assignee]))
      .slice()
      .sort((left, right) => String(right.reportedAt).localeCompare(String(left.reportedAt)))
    return {
      ...paginate(source, query),
      summary: {
        total: state.repairOrders.length,
        open: state.repairOrders.filter(item => item.status === 'OPEN').length,
        processing: state.repairOrders.filter(item => item.status === 'PROCESSING').length,
        waitingParts: state.repairOrders.filter(item => item.status === 'WAITING_PARTS').length,
        done: state.repairOrders.filter(item => item.status === 'DONE').length,
        downMinutes: state.repairOrders.reduce((total, item) => total + item.downMinutes, 0)
      }
    }
  }

  function createRepair(body, actor) {
    const equipment = state.equipmentAssets.find(item => item.code === body.equipmentCode)
    if (!equipment) {
      throw fail(404, 'FL404404', '设备不存在')
    }
    const item = {
      id: nextId('rp'),
      repairNo: `RO-${today().replace(/-/g, '')}-${String(state.repairOrders.length + 1).padStart(2, '0')}`,
      equipmentCode: equipment.code,
      equipmentName: equipment.name,
      workCenterName: equipment.workCenterName,
      faultType: body.faultType || '设备故障',
      level: body.level || 'NORMAL',
      description: requireText(body.description, '请填写故障描述'),
      reportedBy: actor || '当前用户',
      reportedAt: nowText(),
      status: 'OPEN',
      assignee: body.assignee || '设备维修组',
      downMinutes: 0,
      solution: '',
      closedAt: '',
      partsUsed: []
    }
    equipment.status = 'FAULT'
    state.repairOrders.unshift(item)
    return item
  }

  function closeRepair(id, body, actor) {
    const item = state.repairOrders.find(row => row.id === id)
    if (!item) {
      throw fail(404, 'FL404404', '维修工单不存在')
    }
    if (item.status === 'DONE') {
      throw fail(409, 'FL409402', '该维修工单已完工')
    }
    item.status = 'DONE'
    item.solution = requireText(body.solution, '请填写维修处理说明')
    item.downMinutes = Number(body.downMinutes ?? item.downMinutes ?? 0)
    item.closedAt = nowText()
    item.assignee = body.assignee || item.assignee || actor || '设备维修组'
    const equipment = state.equipmentAssets.find(row => row.code === item.equipmentCode)
    if (equipment) {
      equipment.status = 'RUNNING'
    }
    return item
  }

  function listSpares(query) {
    const source = state.spareParts
      .filter(item => includesKeyword(query.keyword, [item.partNo, item.name, item.spec, item.location]))
    return {
      items: source,
      total: source.length,
      summary: {
        total: state.spareParts.length,
        lowStock: state.spareParts.filter(item => item.stock < item.safetyStock).length,
        stockValue: Math.round(state.spareParts.reduce((total, item) => total + item.stock * item.unitPrice, 0)),
        issuedQty: state.spareIssues.reduce((total, item) => total + item.qty, 0)
      }
    }
  }

  function listSpareIssues() {
    return {
      items: state.spareIssues.slice().sort((left, right) => String(right.issuedAt).localeCompare(String(left.issuedAt))),
      total: state.spareIssues.length
    }
  }

  function issueSpare(body, actor) {
    const part = state.spareParts.find(item => item.partNo === body.partNo)
    if (!part) {
      throw fail(404, 'FL404404', '备件不存在')
    }
    const qty = Number(body.qty || 0)
    if (!(qty > 0)) {
      throw fail(400, 'FL400401', '领用数量必须大于 0')
    }
    if (qty > part.stock) {
      throw fail(409, 'FL409403', `备件库存不足，当前可用 ${part.stock} ${part.unit}`)
    }
    part.stock -= qty
    part.lastIssuedAt = nowText()
    const issue = {
      id: nextId('si'),
      issueNo: `SI-${today().replace(/-/g, '')}-${String(state.spareIssues.length + 1).padStart(2, '0')}`,
      partNo: part.partNo,
      partName: part.name,
      qty,
      equipmentCode: String(body.equipmentCode || ''),
      repairNo: String(body.repairNo || ''),
      applicant: body.applicant || actor || '当前用户',
      issuedAt: nowText(),
      status: 'ISSUED'
    }
    state.spareIssues.unshift(issue)
    return issue
  }

  function listDowntime(query) {
    const source = state.downtimeRecords
      .filter(item => (query.reasonType ? item.reasonType === query.reasonType : true))
      .filter(item => includesKeyword(query.keyword,
        [item.recordNo, item.equipmentCode, item.equipmentName, item.reason, item.orderNo]))
      .slice()
      .sort((left, right) => String(right.start).localeCompare(String(left.start)))
    const byReason = {}
    state.downtimeRecords.forEach(item => {
      byReason[item.reasonType] = (byReason[item.reasonType] || 0) + item.minutes
    })
    return {
      items: source,
      total: source.length,
      summary: {
        total: state.downtimeRecords.length,
        minutes: state.downtimeRecords.reduce((total, item) => total + item.minutes, 0),
        byReason
      }
    }
  }

  function oeePayload() {
    const rows = state.oeeRows
    const plannedMinutes = rows.reduce((total, item) => total + item.plannedMinutes, 0)
    const runMinutes = rows.reduce((total, item) => total + item.runMinutes, 0)
    const avg = key => (rows.length ? round(rows.reduce((total, item) => total + item[key], 0) / rows.length, 4) : 0)
    const worst = rows.slice().sort((left, right) => left.oee - right.oee)[0]
    return {
      rows,
      summary: {
        availability: avg('availability'),
        performance: avg('performance'),
        quality: avg('quality'),
        oee: avg('oee'),
        plannedMinutes,
        runMinutes,
        downtimeMinutes: rows.reduce((total, item) => total + item.downtimeMinutes, 0),
        setupMinutes: rows.reduce((total, item) => total + item.setupMinutes, 0),
        speedLossMinutes: rows.reduce((total, item) => total + item.speedLossMinutes, 0),
        worstEquipment: worst ? worst.equipmentName : ''
      }
    }
  }

  function capacityPayload() {
    const weeks = state.capacity.weeks
    const rows = state.capacity.rows.map(row => {
      const cells = weeks.map((week, index) => {
        const loadHours = row.loads[index] || 0
        const utilization = row.capacityHours ? loadHours / row.capacityHours : 0
        return {
          week: week.key,
          label: week.label,
          loadHours,
          capacityHours: row.capacityHours,
          utilization: round(utilization, 4),
          state: utilization > 1 ? 'OVER' : utilization >= 0.85 ? 'SATURATED' : 'IDLE'
        }
      })
      const totalLoad = cells.reduce((total, cell) => total + cell.loadHours, 0)
      const totalCapacity = row.capacityHours * weeks.length
      return {
        workCenterCode: row.workCenterCode,
        workCenterName: row.workCenterName,
        capacityHours: row.capacityHours,
        cells,
        totalLoad,
        totalCapacity,
        utilization: totalCapacity ? round(totalLoad / totalCapacity, 4) : 0
      }
    })
    const totalLoad = rows.reduce((total, row) => total + row.totalLoad, 0)
    const totalCapacity = rows.reduce((total, row) => total + row.totalCapacity, 0)
    const bottleneck = rows
      .slice()
      .sort((left, right) => right.utilization - left.utilization)[0]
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

  function nextMonday(value) {
    let date = String(value).slice(0, 10)
    while (isWeekend(date)) {
      date = addDays(date, 1)
    }
    return date
  }

  function apsPayload() {
    return {
      ...state.aps,
      summary: scheduleSummary(state.aps)
    }
  }

  function rescheduleAps() {
    const { from, to } = state.aps
    state.aps.rows = state.aps.rows.map(row => ({
      ...row,
      tasks: row.tasks.map(task => {
        const duration = daysBetween(task.start, task.end)
        if (!isWeekend(task.start) && !isWeekend(task.end)) {
          return task
        }
        let start = nextMonday(task.start)
        let end = addDays(start, duration)
        if (end > to) {
          // 窗口末端没有足够工作日时，向前回退到最近的工作日区间
          end = to
          while (isWeekend(end)) {
            end = addDays(end, -1)
          }
          start = addDays(end, -duration)
          while (isWeekend(start)) {
            start = addDays(start, -1)
          }
        }
        if (start < from) {
          start = from
        }
        return { ...task, start, end }
      })
    }))
    const suffix = String.fromCharCode(state.aps.version.charCodeAt(state.aps.version.length - 1) + 1)
    state.aps.version = `${state.aps.version.slice(0, -1)}${suffix}`
    state.aps.updatedAt = nowText()
    return apsPayload()
  }

  function createEcn(body, actor) {
    const bom = bomOf(requireText(body.bomId, '请选择关联 BOM'))
    const maxNo = state.ecns.reduce((max, item) => {
      const number = Number(String(item.ecnNo).replace(/\D/g, '').slice(-4))
      return Math.max(max, Number.isFinite(number) ? number : 0)
    }, 0)
    const item = {
      id: nextId('ecn'),
      ecnNo: `ECN-2026-${String(maxNo + 1).padStart(4, '0')}`,
      bomId: bom.id,
      bomNo: bom.bomNo,
      bomName: bom.name,
      type: body.type || 'BOM',
      title: requireText(body.title, '请填写变更标题'),
      reason: requireText(body.reason, '请填写变更原因'),
      applicant: actor || '当前用户',
      createdAt: nowText(),
      effectDate: body.effectDate || addDays(today(), 7),
      status: 'PENDING',
      approver: '',
      decidedAt: '',
      comment: '',
      impactLines: Number(body.impactLines || 0)
    }
    state.ecns.unshift(item)
    return item
  }

  async function routeRequest(pathname, query, method, body, actor) {
    // ---------------- 成本核算（MOM-V01）
    if (pathname === '/api/mom/plants' && method === 'GET') {
      return clone(state.costPlants)
    }
    if (pathname === '/api/mom/materials' && method === 'GET') {
      return clone(state.costMaterials
        .filter(item => includesKeyword(query.keyword, [item.code, item.name, item.spec])))
    }
    if (pathname === '/api/mom/production-orders' && method === 'GET') {
      return clone(state.workOrders.map(costOrderView))
    }
    if (pathname === '/api/mom/cost/bom-tree' && method === 'GET') {
      const payload = bomTreePayload(requireText(query.materialId, '请选择卷积物料'))
      if (!payload) {
        throw fail(404, 'FL404404', '该物料未维护生效 BOM')
      }
      return payload
    }
    if (pathname === '/api/mom/cost/standards' && method === 'GET') {
      return clone(costStandardRows()
        .filter(item => (query.materialId ? item.materialId === query.materialId : true))
        .filter(item => (query.plantId ? item.plantId === query.plantId : true))
        .filter(item => (query.period ? item.period === query.period : true))
        .filter(item => (query.status ? item.status === query.status : true)))
    }
    if (pathname === '/api/mom/cost/standards' && method === 'POST') {
      const material = costMaterial(requireText(body.materialId, '请选择标准成本物料'))
      const plantId = body.plantId || state.costPlants[0].id
      const period = requireText(body.period, '请选择标准成本期间')
      if (!body.lines?.length) {
        throw fail(400, 'FL400400', '标准成本至少需要一条成本行')
      }
      const lines = body.lines.map((line, index) => {
        const quantity = Number(line.quantity || 1)
        const amount = Number(line.amount || 0)
        return {
          lineNo: index + 1,
          element: line.element || 'MATERIAL',
          costObject: line.element === 'MATERIAL' ? 'COMPONENT' : 'OPERATION',
          componentMaterialId: line.componentMaterialId || null,
          componentMaterialCode: line.componentMaterialCode || '',
          operationSeq: line.operationSeq ?? null,
          operationCode: line.operationCode || '',
          workCenterId: line.workCenterId || '',
          quantity,
          rate: Number(line.rate || (quantity ? amount / quantity : 0)),
          amount,
          unit: line.unit || '',
          remark: line.remark || ''
        }
      })
      const standard = buildStandardRow({
        material,
        plantId,
        period,
        version: nextCostVersion(material.id, plantId, period),
        status: 'DRAFT',
        source: 'MANUAL',
        lines,
        description: body.description || '',
        createdBy: actor
      })
      state.costStandards.push(standard)
      return clone(standard)
    }
    if (pathname === '/api/mom/cost/standards/rollup' && method === 'POST') {
      const material = costMaterial(requireText(body.materialId, '请选择卷积物料'))
      const plantId = body.plantId || state.costPlants[0].id
      const period = requireText(body.period, '请选择卷积期间')
      let result
      try {
        result = rollupLines({
          boms: state.boms,
          routes: state.routes,
          standards: state.costStandards,
          materialCode: material.code,
          plantId,
          period,
          laborRate: Number(body.laborRate || 100),
          overheadRate: Number(body.overheadRate || 80)
        })
      } catch (error) {
        throw fail(422, 'FL422422', error.message)
      }
      const standard = buildStandardRow({
        material,
        plantId,
        period,
        version: nextCostVersion(material.id, plantId, period),
        status: 'DRAFT',
        source: 'ROLLUP',
        lines: result.lines,
        description: body.description || 'BOM 逐层卷积',
        createdBy: actor
      })
      state.costStandards.push(standard)
      return clone(standard)
    }
    const costStandardMatch = pathname.match(/^\/api\/mom\/cost\/standards\/([^/]+)$/)
    if (costStandardMatch && method === 'GET') {
      const standard = state.costStandards.find(item => item.id === costStandardMatch[1])
      if (!standard) {
        throw fail(404, 'FL404404', '标准成本不存在')
      }
      return clone(standard)
    }
    const costStandardRelease = pathname.match(/^\/api\/mom\/cost\/standards\/([^/]+)\/release$/)
    if (costStandardRelease && method === 'POST') {
      const standard = state.costStandards.find(item => item.id === costStandardRelease[1])
      if (!standard) {
        throw fail(404, 'FL404404', '标准成本不存在')
      }
      if (standard.status === 'RELEASED') {
        throw fail(409, 'FL409409', `标准成本已发布：${standard.standardNo}`)
      }
      state.costStandards
        .filter(item => item.materialId === standard.materialId
          && item.plantId === standard.plantId && item.period === standard.period
          && item.status === 'RELEASED')
        .forEach(item => {
          item.status = 'OBSOLETE'
          item.statusLabel = '已废止'
        })
      standard.status = 'RELEASED'
      standard.statusLabel = '已发布'
      standard.releasedBy = actor
      standard.releasedAt = nowText()
      return clone(standard)
    }
    if (pathname === '/api/mom/cost/collections' && method === 'GET') {
      return clone(state.costCollections
        .filter(item => (query.orderId ? item.orderId === query.orderId : true))
        .filter(item => (query.period ? item.period === query.period : true))
        .sort((left, right) => String(right.collectedAt).localeCompare(String(left.collectedAt))))
    }
    if (pathname === '/api/mom/cost/collect' && method === 'POST') {
      const order = state.workOrders.find(item => item.id === body.orderId)
      if (!order) {
        throw fail(404, 'FL404404', '工单不存在')
      }
      const element = requireText(body.element, '请选择成本要素')
      if (!['MATERIAL', 'LABOR', 'OVERHEAD'].includes(element)) {
        throw fail(400, 'FL400400', '成本要素仅支持材料 / 人工 / 制造费用')
      }
      const sourceType = body.sourceType || 'MANUAL'
      const sourceRef = String(body.sourceRef || `MANUAL-${Date.now()}`).trim()
      if (state.costCollections.some(item => item.orderId === order.id
        && item.element === element && item.sourceType === sourceType
        && item.sourceRef === sourceRef)) {
        throw fail(409, 'FL409409', '相同来源单据已归集，请勿重复提交')
      }
      const quantity = Number(body.quantity || 0)
      const amount = Number(body.amount || (quantity * Number(body.rate || 0)))
      if (!(amount > 0)) {
        throw fail(400, 'FL400400', '归集金额必须大于 0')
      }
      const material = costMaterial(order.materialCode)
      const item = {
        id: nextId('cc'),
        collectNo: `CC-${new Date().getFullYear()}-${String(state.costCollections.length + 1).padStart(4, '0')}`,
        orderId: order.id,
        orderNo: order.orderNo,
        materialId: material.id,
        materialCode: material.code,
        plantId: body.plantId || state.costPlants[0].id,
        period: requireText(body.period, '请选择归集期间'),
        element,
        sourceType,
        sourceRef,
        componentMaterialId: body.componentMaterialId || null,
        componentMaterialCode: body.componentMaterialCode
          || costMaterial(body.componentMaterialId || '')?.code || '',
        quantity: round4(quantity),
        unit: body.unit || (element === 'LABOR' || element === 'OVERHEAD' ? 'HOUR' : 'PCS'),
        rate: round4(quantity ? amount / quantity : Number(body.rate || 0)),
        amount: round2(amount),
        currency: body.currency || 'CNY',
        collectedBy: actor,
        collectedAt: nowText(),
        remark: body.remark || ''
      }
      state.costCollections.unshift(item)
      return clone(item)
    }
    if (pathname === '/api/mom/cost/runs' && method === 'GET') {
      return clone(state.costRuns
        .filter(item => (query.period ? item.period === query.period : true))
        .sort((left, right) => String(right.runAt).localeCompare(String(left.runAt)))
        .map(item => ({ ...item, settlements: [] })))
    }
    const costRunMatch = pathname.match(/^\/api\/mom\/cost\/runs\/([^/]+)$/)
    if (costRunMatch && method === 'GET') {
      return clone(costRunOf(costRunMatch[1]))
    }
    if (pathname === '/api/mom/cost/run' && method === 'POST') {
      const period = requireText(body.period, '请选择结算期间')
      const orders = Array.isArray(body.orders) ? body.orders : []
      if (!orders.length) {
        throw fail(400, 'FL400400', '请选择参与结算的工单')
      }
      const plantId = body.plantId || state.costPlants[0].id
      const opening = {}
      orders.forEach(item => {
        opening[item.orderId] = openingOf(item.orderId, period)
      })
      const seq = state.costRuns.filter(item => item.period === period).length + 1
      const run = buildCostRun({
        id: nextId('run'),
        runNo: `CR-${period.replace('-', '')}-${String(seq).padStart(2, '0')}`,
        period,
        plantId,
        orders,
        workOrders: state.workOrders,
        standards: state.costStandards,
        collections: state.costCollections,
        opening,
        actor,
        createdAt: nowText()
      })
      state.costRuns.unshift(run)
      run.settlements.forEach(settlement => {
        state.costWipBalances = state.costWipBalances.filter(item =>
          !(item.orderId === settlement.orderId && item.period === settlement.period))
        state.costWipBalances.push(settlementToWip(settlement))
      })
      return clone(run)
    }
    const costVarianceMatch = pathname.match(/^\/api\/mom\/cost\/orders\/([^/]+)\/variance$/)
    if (costVarianceMatch && method === 'GET') {
      const order = state.workOrders.find(item => item.id === costVarianceMatch[1])
      if (!order) {
        throw fail(404, 'FL404404', '工单不存在')
      }
      const period = query.period || today().slice(0, 7)
      const settlements = state.costRuns
        .filter(item => item.period === period)
        .flatMap(item => item.settlements || [])
        .filter(item => item.orderId === order.id)
      const settlement = settlements[0]
      return clone({
        orderId: order.id,
        orderNo: order.orderNo,
        period,
        actualTotal: settlement?.actualTotal || 0,
        standardTotal: settlement?.standardTotal || 0,
        varianceTotal: settlement?.varianceTotal || 0,
        variances: settlement?.variances || []
      })
    }
    const costRestorationMatch = pathname.match(/^\/api\/mom\/cost\/orders\/([^/]+)\/restoration$/)
    if (costRestorationMatch && method === 'GET') {
      const order = state.workOrders.find(item => item.id === costRestorationMatch[1])
      if (!order) {
        throw fail(404, 'FL404404', '工单不存在')
      }
      const period = query.period || today().slice(0, 7)
      try {
        return clone(restoreStandard({
          order: { ...order, plantId: state.costPlants[0].id },
          standards: state.costStandards,
          period,
          quantity: query.quantity
        }))
      } catch (error) {
        throw fail(422, 'FL422422', error.message)
      }
    }
    if (pathname === '/api/mom/cost/wip-balances' && method === 'GET') {
      return clone(state.costWipBalances
        .filter(item => (query.period ? item.period === query.period : true))
        .filter(item => (query.plantId ? item.plantId === query.plantId : true))
        .filter(item => (query.orderId ? item.orderId === query.orderId : true)))
    }

    // ---------------- BOM
    if (pathname === '/api/mom/boms' && method === 'GET') {
      return listBoms(query)
    }
    const bomMatch = pathname.match(/^\/api\/mom\/boms\/([^/]+)$/)
    if (bomMatch && method === 'GET') {
      return bomDetail(bomOf(bomMatch[1]))
    }
    const bomRelease = pathname.match(/^\/api\/mom\/boms\/([^/]+)\/release$/)
    if (bomRelease && method === 'POST') {
      const bom = bomOf(bomRelease[1])
      if (bom.status !== 'DRAFT') {
        throw fail(409, 'FL409101', '仅草稿 BOM 可发布')
      }
      bom.status = 'RELEASED'
      bom.effectDate = body?.effectDate || today()
      const version = bom.versions.find(item => item.version === bom.version)
      if (version) {
        version.status = 'RELEASED'
        version.effectDate = bom.effectDate
        version.releasedBy = actor || '当前用户'
      }
      return bomDetail(bom)
    }
    // ---------------- 工艺路线
    const routingMatch = pathname.match(/^\/api\/mom\/boms\/([^/]+)\/routing$/)
    if (routingMatch && method === 'GET') {
      const route = routeOfBom(routingMatch[1])
      if (!route) {
        throw fail(404, 'FL404404', '该 BOM 尚未维护工艺路线')
      }
      return routeDetail(route)
    }
    const operationMatch = pathname.match(/^\/api\/mom\/boms\/([^/]+)\/routing\/operations\/([^/]+)$/)
    if (operationMatch && method === 'PUT') {
      const route = routeOfBom(operationMatch[1])
      if (!route) {
        throw fail(404, 'FL404404', '该 BOM 尚未维护工艺路线')
      }
      if (route.status === 'INACTIVE') {
        throw fail(409, 'FL409102', '已停用工艺路线不可编辑')
      }
      const operation = route.operations.find(item => item.id === operationMatch[2])
      if (!operation) {
        throw fail(404, 'FL404404', '工序不存在')
      }
      if (body.setupMinutes !== undefined) {
        operation.setupMinutes = Number(body.setupMinutes)
      }
      if (body.runMinutes !== undefined) {
        operation.runMinutes = Number(body.runMinutes)
      }
      if (body.queueMinutes !== undefined) {
        operation.queueMinutes = Number(body.queueMinutes)
      }
      if (Array.isArray(body.parameters)) {
        operation.parameters = body.parameters
          .filter(item => String(item?.name || '').trim())
          .map(item => ({ name: String(item.name).trim(), value: String(item.value || '').trim() }))
      }
      return routeDetail(route)
    }
    const routeRelease = pathname.match(/^\/api\/mom\/boms\/([^/]+)\/routing\/release$/)
    if (routeRelease && method === 'POST') {
      const route = routeOfBom(routeRelease[1])
      if (!route) {
        throw fail(404, 'FL404404', '该 BOM 尚未维护工艺路线')
      }
      if (route.status !== 'DRAFT') {
        throw fail(409, 'FL409103', '仅草稿工艺路线可发布')
      }
      route.status = 'RELEASED'
      route.effectDate = body?.effectDate || today()
      return routeDetail(route)
    }
    // ---------------- ECN
    if (pathname === '/api/mom/ecns' && method === 'GET') {
      return listEcns(query)
    }
    if (pathname === '/api/mom/ecns' && method === 'POST') {
      return createEcn(body || {}, actor)
    }
    const ecnSubmit = pathname.match(/^\/api\/mom\/ecns\/([^/]+)\/submit$/)
    if (ecnSubmit && method === 'POST') {
      const item = ecnOf(ecnSubmit[1])
      if (item.status !== 'DRAFT') {
        throw fail(409, 'FL409104', '仅草稿 ECN 可提交审批')
      }
      item.status = 'PENDING'
      return item
    }
    const ecnDecision = pathname.match(/^\/api\/mom\/ecns\/([^/]+)\/(approve|reject)$/)
    if (ecnDecision && method === 'POST') {
      const item = ecnOf(ecnDecision[1])
      if (item.status !== 'PENDING') {
        throw fail(409, 'FL409105', '仅待审批 ECN 可执行审批')
      }
      item.status = ecnDecision[2] === 'approve' ? 'APPROVED' : 'REJECTED'
      item.approver = actor || '当前用户'
      item.decidedAt = nowText()
      item.comment = String(body?.comment || '')
      return item
    }
    const ecnApply = pathname.match(/^\/api\/mom\/ecns\/([^/]+)\/apply$/)
    if (ecnApply && method === 'POST') {
      const item = ecnOf(ecnApply[1])
      if (item.status !== 'APPROVED') {
        throw fail(409, 'FL409107', '仅审批通过的 ECN 可生效')
      }
      item.status = 'EFFECTIVE'
      item.effectiveAt = nowText()
      return item
    }
    // ---------------- MPS
    if (pathname === '/api/mom/mps' && method === 'GET') {
      return listMps(query)
    }
    if (pathname === '/api/mom/mps' && method === 'POST') {
      const period = requireText(body.period, '请选择计划期间')
      const sequence = state.mps.filter(item => item.period === period).length + 1
      const item = {
        id: nextId('mps'),
        mpsNo: `MPS-${period}-${String(sequence).padStart(2, '0')}`,
        materialCode: requireText(body.materialCode, '请填写物料编码'),
        materialName: requireText(body.materialName, '请填写物料名称'),
        unit: body.unit || '台',
        period,
        demandDate: requireText(body.demandDate, '请选择需求日期'),
        quantity: Number(body.quantity || 0),
        status: 'DRAFT',
        priority: body.priority || 'MEDIUM',
        planner: actor || body.planner || '当前用户',
        remark: String(body.remark || '')
      }
      if (!(item.quantity > 0)) {
        throw fail(400, 'FL400401', '计划数量必须大于 0')
      }
      state.mps.push(item)
      return item
    }
    const mpsMatch = pathname.match(/^\/api\/mom\/mps\/([^/]+)$/)
    if (mpsMatch && method === 'PUT') {
      const item = state.mps.find(mps => mps.id === mpsMatch[1])
      if (!item) {
        throw fail(404, 'FL404404', 'MPS 计划不存在')
      }
      if (item.status === 'CLOSED') {
        throw fail(409, 'FL409106', '已关闭计划不可编辑')
      }
      const allowed = ['quantity', 'demandDate', 'priority', 'remark', 'materialName', 'unit']
      allowed.forEach(key => {
        if (body[key] !== undefined) {
          item[key] = key === 'quantity' ? Number(body[key]) : body[key]
        }
      })
      if (!(Number(item.quantity) > 0)) {
        throw fail(400, 'FL400402', '计划数量必须大于 0')
      }
      return item
    }
    const mpsConfirm = pathname.match(/^\/api\/mom\/mps\/([^/]+)\/confirm$/)
    if (mpsConfirm && method === 'POST') {
      const item = state.mps.find(mps => mps.id === mpsConfirm[1])
      if (!item) {
        throw fail(404, 'FL404404', 'MPS 计划不存在')
      }
      if (item.status !== 'DRAFT') {
        throw fail(409, 'FL409107', '仅草稿计划可确认')
      }
      item.status = 'CONFIRMED'
      item.confirmedAt = nowText()
      return item
    }
    // ---------------- MRP
    if (pathname === '/api/mom/mrp/runs/latest' && method === 'GET') {
      return state.mrpRuns[state.mrpRuns.length - 1]
    }
    if (pathname === '/api/mom/mrp/runs' && method === 'POST') {
      const params = {
        demandDate: body?.demandDate || state.mrpParams.demandDate,
        horizonDays: Number(body?.horizonDays || state.mrpParams.horizonDays),
        lotPolicy: body?.lotPolicy || state.mrpParams.lotPolicy,
        includeInventory: body?.includeInventory !== false,
        safetyStockMode: body?.safetyStockMode || state.mrpParams.safetyStockMode,
        planScope: body?.planScope || state.mrpParams.planScope
      }
      const day = today().replace(/-/g, '')
      const sequence = state.mrpRuns.filter(item => item.runNo.includes(day)).length + 1
      const run = buildMrpRun(
        state,
        params,
        `MRP-${day}-${String(sequence).padStart(2, '0')}`,
        nowText(),
        620 + Math.floor(Math.random() * 900)
      )
      state.mrpRuns.push(run)
      return run
    }
    const mrpRun = pathname.match(/^\/api\/mom\/mrp\/runs\/([^/]+)$/)
    if (mrpRun && method === 'GET') {
      const run = state.mrpRuns.find(item => item.id === mrpRun[1])
      if (!run) {
        throw fail(404, 'FL404404', 'MRP 运行记录不存在')
      }
      return run
    }
    // ---------------- 产能 / APS
    if (pathname === '/api/mom/capacity/load' && method === 'GET') {
      return capacityPayload()
    }
    if (pathname === '/api/mom/aps/schedule' && method === 'GET') {
      return apsPayload()
    }
    if (pathname === '/api/mom/aps/reschedule' && method === 'POST') {
      return rescheduleAps()
    }
    // ---------------- 工单
    if (pathname === '/api/mom/work-orders' && method === 'GET') {
      return listWorkOrders(query)
    }
    const workOrderRelease = pathname.match(/^\/api\/mom\/work-orders\/([^/]+)\/release$/)
    if (workOrderRelease && method === 'POST') {
      const order = state.workOrders.find(item => item.id === workOrderRelease[1])
      if (!order) {
        throw fail(404, 'FL404404', '工单不存在')
      }
      if (order.status !== 'PLANNED') {
        throw fail(409, 'FL409108', '仅计划状态工单可下达')
      }
      order.status = 'RELEASED'
      order.releasedAt = nowText()
      order.releasedBy = actor || '当前用户'
      return order
    }

    // ---------------- 车间执行
    if (pathname === '/api/mom/execution/dispatches' && method === 'GET') {
      return listDispatches(query)
    }
    const dispatchAction = pathname.match(/^\/api\/mom\/execution\/dispatches\/([^/]+)\/dispatch$/)
    if (dispatchAction && method === 'POST') {
      const task = dispatchOf(dispatchAction[1])
      if (task.status !== 'PENDING') {
        throw fail(409, 'FL409203', '该任务已派工')
      }
      task.team = requireText(body?.team, '请选择班组')
      task.operator = requireText(body?.operator, '请选择操作工')
      task.shift = body?.shift || task.shift
      task.status = 'DISPATCHED'
      return task
    }
    if (pathname === '/api/mom/execution/reports' && method === 'GET') {
      return listReports(query)
    }
    if (pathname === '/api/mom/execution/reports' && method === 'POST') {
      return createReport(body || {}, actor)
    }
    if (pathname === '/api/mom/execution/barcodes' && method === 'GET') {
      return listBarcodes(query)
    }
    if (pathname === '/api/mom/execution/wip' && method === 'GET') {
      return listWip(query)
    }
    if (pathname === '/api/mom/execution/andons' && method === 'GET') {
      return listAndons(query)
    }
    if (pathname === '/api/mom/execution/andons' && method === 'POST') {
      return createAndon(body || {}, actor)
    }
    const andonAck = pathname.match(/^\/api\/mom\/execution\/andons\/([^/]+)\/ack$/)
    if (andonAck && method === 'POST') {
      const item = andonOf(andonAck[1])
      if (item.status !== 'OPEN') {
        throw fail(409, 'FL409204', '该异常已被响应')
      }
      item.status = 'ACK'
      item.ackBy = actor || '当前用户'
      item.ackAt = nowText()
      item.responseMinutes = 5
      return item
    }
    const andonResolve = pathname.match(/^\/api\/mom\/execution\/andons\/([^/]+)\/resolve$/)
    if (andonResolve && method === 'POST') {
      const item = andonOf(andonResolve[1])
      if (item.status === 'CLOSED') {
        throw fail(409, 'FL409205', '该异常已关闭')
      }
      item.status = 'CLOSED'
      item.resolvedBy = actor || '当前用户'
      item.resolvedAt = nowText()
      item.resolution = requireText(body?.resolution, '请填写处理结果')
      if (!Number.isFinite(item.responseMinutes)) {
        item.responseMinutes = 12
      }
      return item
    }
    if (pathname === '/api/mom/execution/dashboard' && method === 'GET') {
      return executionDashboard()
    }

    // ---------------- 质量管理
    if (pathname === '/api/mom/quality/inspections' && method === 'GET') {
      return listInspections(query)
    }
    const inspectionMatch = pathname.match(/^\/api\/mom\/quality\/inspections\/([^/]+)$/)
    if (inspectionMatch && method === 'GET') {
      return inspectionOf(inspectionMatch[1])
    }
    const inspectionJudge = pathname.match(/^\/api\/mom\/quality\/inspections\/([^/]+)\/judge$/)
    if (inspectionJudge && method === 'POST') {
      return judgeInspection(inspectionJudge[1], body || {}, actor)
    }
    if (pathname === '/api/mom/quality/sampling-plans' && method === 'GET') {
      return { items: state.samplingPlans, total: state.samplingPlans.length }
    }
    if (pathname === '/api/mom/quality/ncrs' && method === 'GET') {
      return listNcrs(query)
    }
    if (pathname === '/api/mom/quality/ncrs' && method === 'POST') {
      return createNcr(body || {}, actor)
    }
    const eightDMatch = pathname.match(/^\/api\/mom\/quality\/ncrs\/([^/]+)\/eightd$/)
    if (eightDMatch && method === 'POST') {
      return advanceEightD(eightDMatch[1], body || {}, actor)
    }
    if (pathname === '/api/mom/quality/trace/batches' && method === 'GET') {
      return {
        items: state.traceBatches.map(item => ({
          batchNo: item.batchNo,
          materialName: item.materialName,
          orderNo: item.orderNo,
          status: item.status
        })),
        total: state.traceBatches.length
      }
    }
    if (pathname === '/api/mom/quality/trace' && method === 'GET') {
      return traceOf(query)
    }
    if (pathname === '/api/mom/quality/spc' && method === 'GET') {
      return { items: state.spcCharts, total: state.spcCharts.length }
    }
    const spcMatch = pathname.match(/^\/api\/mom\/quality\/spc\/([^/]+)$/)
    if (spcMatch && method === 'GET') {
      return spcChartOf(decodeURIComponent(spcMatch[1]))
    }

    // ---------------- 设备与 TPM
    if (pathname === '/api/mom/equipment/assets' && method === 'GET') {
      return listEquipment(query)
    }
    if (pathname === '/api/mom/equipment/maintenance' && method === 'GET') {
      return listMaintenance(query)
    }
    const maintenanceExecute = pathname.match(/^\/api\/mom\/equipment\/maintenance\/([^/]+)\/execute$/)
    if (maintenanceExecute && method === 'POST') {
      return executeMaintenance(maintenanceExecute[1], body || {}, actor)
    }
    if (pathname === '/api/mom/equipment/repairs' && method === 'GET') {
      return listRepairs(query)
    }
    if (pathname === '/api/mom/equipment/repairs' && method === 'POST') {
      return createRepair(body || {}, actor)
    }
    const repairClose = pathname.match(/^\/api\/mom\/equipment\/repairs\/([^/]+)\/close$/)
    if (repairClose && method === 'POST') {
      return closeRepair(repairClose[1], body || {}, actor)
    }
    if (pathname === '/api/mom/equipment/spares' && method === 'GET') {
      return listSpares(query)
    }
    if (pathname === '/api/mom/equipment/spare-issues' && method === 'GET') {
      return listSpareIssues()
    }
    if (pathname === '/api/mom/equipment/spare-issues' && method === 'POST') {
      return issueSpare(body || {}, actor)
    }
    if (pathname === '/api/mom/equipment/downtime' && method === 'GET') {
      return listDowntime(query)
    }
    if (pathname === '/api/mom/equipment/oee' && method === 'GET') {
      return oeePayload()
    }
    throw fail(404, 'FL404404', `未实现的接口 ${method} ${pathname}`)
  }

  return {
    handles: path => String(path).startsWith('/api/mom'),
    async handle(path, { method = 'GET', body, actor = '当前用户' } = {}) {
      if (latency) {
        await delay(latency)
      }
      const { pathname, query } = splitPath(path)
      return routeRequest(pathname, query, String(method).toUpperCase(), body, actor)
    }
  }
}
