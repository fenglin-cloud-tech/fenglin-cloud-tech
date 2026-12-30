// 制造域应用数据访问：mock 开关、真实接口调用与集中适配层
// mock 默认开启；显式切换：VITE_MOM_MOCK=0、?momMock=0、界面右上角开关（localStorage fl.mom.mock）
// 真实模式路径与请求体严格对齐契约 ecosystem/contracts/openapi/mom.yaml（/api/mom/**）；
// 字段、枚举、百分比口径与聚合结构差异集中在 ./backend.js，组件与视图模型不变。
import { createMockTransport } from './mock/transport'
import {
  toAndon,
  toAndonPage,
  toApsView,
  toBarcodePage,
  toBom,
  toBomPage,
  toCapacityView,
  toCostCollectRequest,
  toCostCollection,
  toCostCollectionPage,
  toCostRestoration,
  toCostRollupRequest,
  toCostRun,
  toCostRunPage,
  toCostStandard,
  toCostStandardPage,
  toCostStandardRequest,
  toCostVarianceReport,
  toDispatch,
  toDispatchPage,
  toDowntimeRecord,
  toDowntimeView,
  toEcn,
  toEcnPage,
  toEcnRequest,
  toEquipmentPage,
  toExecutionDashboard,
  toInspection,
  toInspectionPage,
  toMaintenancePage,
  toMaintenancePlan,
  toMps,
  toMpsListPage,
  toMpsRequest,
  toMrpRequest,
  toMrpRunDetail,
  toNcr,
  toNcrPage,
  toOeeView,
  toOperationUpdateRequest,
  toRepairOrder,
  toRepairPage,
  toReport,
  toReportPage,
  toRouting,
  toSamplingPage,
  toScheduleRequest,
  toSpareIssue,
  toSpareIssuePage,
  toSparePage,
  toSpcChart,
  toSpcList,
  toMaterialOption,
  toPlantOption,
  toProductionOrderOption,
  toWipBalance,
  toTrace,
  toTraceBatches,
  toWipView,
  toWorkOrder,
  toWorkOrderPage
} from './backend'

// URL 版本化：对外统一使用 /api/v1 前缀；网关与服务端保留 /api 兼容别名，存量调用不受影响
function withApiVersion(path) {
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/v1/')) {
    return path
  }
  return `/api/v1${path.slice(4)}`
}

const BASE = import.meta.env.VITE_API_BASE || ''
const MOCK_STORAGE_KEY = 'fl.mom.mock'

// 视图枚举 → 契约枚举
const BOM_STATUS_PARAM = { DRAFT: 'DRAFT', RELEASED: 'RELEASED', INACTIVE: 'OBSOLETE' }
const MPS_STATUS_PARAM = { DRAFT: 'DRAFT', CONFIRMED: 'RELEASED', CLOSED: 'CLOSED' }
const WORK_ORDER_STATUS_PARAM = { PLANNED: 'DRAFT', RELEASED: 'RELEASED', IN_PROGRESS: 'IN_PROGRESS', DONE: '' }

// 车间执行 / 质量 / 设备：视图枚举 ↔ 契约枚举（mom.yaml）
const DISPATCH_STATUS_PARAM = {
  PENDING: '', DISPATCHED: 'DISPATCHED', IN_PROGRESS: 'IN_PROGRESS', DONE: ''
}
const ANDON_STATUS_PARAM = { OPEN: 'OPEN', ACK: 'RESPONDED', CLOSED: 'RESOLVED' }
const ANDON_LEVEL_PARAM = { HIGH: 'L1', MEDIUM: 'L2', LOW: 'L3' }
const INSPECTION_STATUS_PARAM = {
  PENDING: 'DRAFT', PASS: 'COMPLETED', FAIL: 'COMPLETED', CONCESSION: 'COMPLETED'
}
const INSPECTION_TYPE_CODE = {
  来料检验: 'IQC', 过程检验: 'IPQC', 出货检验: 'OQC', IQC: 'IQC', IPQC: 'IPQC', OQC: 'OQC'
}
const NCR_STATUS_PARAM = { OPEN: 'OPEN', ANALYSIS: 'DISPOSED', ACTION: 'DISPOSED', CLOSED: 'CLOSED' }
const PLAN_TYPE_PARAM = { DAILY: 'CHECK', WEEKLY: 'MAINTENANCE', MONTHLY: 'MAINTENANCE' }
const REPAIR_STATUS_PARAM = {
  OPEN: 'OPEN', PROCESSING: 'IN_PROGRESS', WAITING_PARTS: 'IN_PROGRESS', DONE: 'COMPLETED'
}
const REPAIR_LEVEL_PARAM = { URGENT: 'HIGH', NORMAL: 'MEDIUM', PLAN: 'LOW' }
const DOWNTIME_TYPE_PARAM = {
  FAULT: 'UNPLANNED', MAINTENANCE: 'PLANNED', SETUP: 'SETUP', MATERIAL: 'UNPLANNED', NO_ORDER: 'IDLE'
}

function toBarcodeStatus(value) {
  return { ACTIVE: 'CREATED', VOID: 'HOLD' }[String(value || '').toUpperCase()] || 'CREATED'
}

function toNcrStatusLabel(value) {
  return { OPEN: 'OPEN', DISPOSED: 'ACTION', CLOSED: 'CLOSED' }[String(value || '').toUpperCase()] || 'OPEN'
}

/** 契约 8D 报告（d1~d8）→ 视图八阶段步骤 */
function toEightDSteps(report) {
  if (!report) {
    return []
  }
  return ['d1', 'd2', 'd3', 'd4', 'd5', 'd6', 'd7', 'd8'].map((key, index) => ({
    stage: `D${index + 1}`,
    title: `D${index + 1}`,
    content: report[key] || '',
    owner: report.teamLeader || '',
    date: String(report.closedAt || report.openedAt || '').slice(0, 10),
    done: Boolean(report[key])
  }))
}

function versionLabel(value) {
  const number = Number(value)
  return Number.isFinite(number) && number > 0 ? `V${number}.0` : String(value || '')
}

/** 契约 Bom 只有直接组件行，结构层级需从多级树推导 */
function treeDepth(children = []) {
  if (!children.length) {
    return 0
  }
  return 1 + Math.max(...children.map(node => treeDepth(node.children)))
}

export function isMockEnabled() {
  const env = import.meta.env.VITE_MOM_MOCK
  if (env === '0' || env === 'false') {
    return false
  }
  if (env === '1' || env === 'true') {
    return true
  }
  if (typeof window === 'undefined') {
    return true
  }
  try {
    const search = new URLSearchParams(window.location.search)
    const flag = search.get('momMock') ?? search.get('mock')
    if (flag === '0' || flag === 'false') {
      return false
    }
    if (flag === '1' || flag === 'true') {
      return true
    }
    const stored = window.localStorage.getItem(MOCK_STORAGE_KEY)
    if (stored === '0') {
      return false
    }
    if (stored === '1') {
      return true
    }
  } catch {
    return true
  }
  // 默认演示数据；工作台以显式 mock 属性覆盖
  return true
}

export function persistMockEnabled(enabled) {
  try {
    window.localStorage.setItem(MOCK_STORAGE_KEY, enabled ? '1' : '0')
  } catch {
    // 隐私模式下忽略
  }
}

function withQuery(path, params = {}) {
  const search = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '' && value !== 'ALL') {
      search.append(key, value)
    }
  })
  const text = search.toString()
  return text ? `${path}?${text}` : path
}

function unwrap(payload) {
  if (payload && typeof payload === 'object' && 'data' in payload) {
    return payload.data
  }
  return payload
}

function mapList(payload, mapper) {
  const items = Array.isArray(payload) ? payload : (payload?.items || payload?.records || payload?.list || [])
  return (items || []).map(mapper)
}

export function createApi({
  token,
  tenantId,
  userName = '',
  apiBase = BASE,
  mock = isMockEnabled(),
  transport
} = {}) {
  const mockTransport = mock ? (transport || createMockTransport()) : null
  const cache = {
    plantId: '',
    materials: new Map(),
    plants: null,
    materialOptions: null,
    productionOrders: null
  }

  async function request(path, { method = 'GET', body } = {}) {
    if (mockTransport && mockTransport.handles(path)) {
      return mockTransport.handle(path, { method, body, actor: userName })
    }
    const headers = { 'Content-Type': 'application/json' }
    if (token) {
      headers.Authorization = `Bearer ${token}`
    }
    if (tenantId) {
      headers['X-FL-Tenant-Id'] = tenantId
    }
    const response = await fetch(`${apiBase}${withApiVersion(path)}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body)
    })
    const raw = await response.text()
    let payload = null
    try {
      payload = raw ? JSON.parse(raw) : null
    } catch {
      payload = null
    }
    if (!response.ok) {
      const error = new Error(payload?.message || `请求失败（HTTP ${response.status}）`)
      error.code = payload?.code
      error.status = response.status
      throw error
    }
    if (payload === null && raw) {
      throw new Error('制造域接口返回非 JSON 数据，请确认网关与 /api/mom 服务已就绪')
    }
    return unwrap(payload)
  }

  // mock 传输层直接返回视图模型；真实模式统一经 backend.js 适配
  async function call(path, options, adapter) {
    const data = await request(path, options)
    return mock ? data : (adapter ? adapter(data) : data)
  }

  // ------------------------------------------------ 真实模式公共解析
  async function firstPlantId() {
    if (cache.plantId) {
      return cache.plantId
    }
    const plants = await request('/api/mom/plants')
    const plant = (plants || [])[0]
    if (!plant) {
      throw new Error('制造域未维护工厂主数据，无法创建主生产计划')
    }
    cache.plantId = plant.id
    return cache.plantId
  }

  async function plantOptions() {
    if (!cache.plants) {
      cache.plants = (await request('/api/mom/plants') || []).map(toPlantOption)
    }
    return cache.plants
  }

  async function materialOptions(keyword = '') {
    const text = String(keyword || '').trim()
    if (!text && cache.materialOptions) {
      return cache.materialOptions
    }
    const list = await request(withQuery('/api/mom/materials', { keyword: text }))
    const options = (Array.isArray(list) ? list : []).map(toMaterialOption)
    if (!text) {
      cache.materialOptions = options
    }
    return options
  }

  /** 成本归集 / 结算 / 差异 / 还原的工单口径：统一取制造工单，避免页面写死单号 */
  async function productionOrderOptions() {
    if (!cache.productionOrders) {
      const list = await request('/api/mom/production-orders')
      cache.productionOrders = (Array.isArray(list) ? list : []).map(toProductionOrderOption)
        .filter(item => item.id && item.orderNo)
    }
    return cache.productionOrders
  }

  async function materialByCode(code) {
    const keyword = String(code || '').trim()
    if (!keyword) {
      throw new Error('请填写物料编码')
    }
    if (cache.materials.has(keyword)) {
      return cache.materials.get(keyword)
    }
    const list = await request(withQuery('/api/mom/materials', { keyword }))
    const material = (list || []).find(item => item.code === keyword)
    if (!material) {
      throw new Error(`物料编码 ${keyword} 不存在，请先在制造主数据中维护`)
    }
    cache.materials.set(keyword, material)
    return material
  }

  /** 工艺路线按物料维护（契约无 /boms/{id}/routing 子资源） */
  async function routingRawOfBom(bomId) {
    const bom = await request(`/api/mom/boms/${bomId}`)
    const list = await request(withQuery('/api/mom/routings', { materialId: bom.materialId }))
    const rows = Array.isArray(list) ? list : []
    return {
      bom,
      routing: rows.find(item => item.status === 'DRAFT') || rows[0] || null
    }
  }

  async function latestRunId() {
    const runs = await request('/api/mom/mrp/runs')
    return (Array.isArray(runs) ? runs : [])[0]?.id || ''
  }

  async function bomDetail(id) {
    if (mock) {
      return call(`/api/mom/boms/${id}`, {}, toBom)
    }
    const detail = await request(`/api/mom/boms/${id}`)
    const [tree, versions, routingList, ecnList] = await Promise.all([
      request(`/api/mom/boms/${id}/tree`).catch(() => null),
      request(withQuery('/api/mom/boms', { materialId: detail?.materialId })).catch(() => null),
      request(withQuery('/api/mom/routings', { materialId: detail?.materialId })).catch(() => null),
      request('/api/mom/ecns').catch(() => null)
    ])
    const route = (routingList || []).find(item => item.status === 'RELEASED')
      || (routingList || [])[0] || null
    const detailLines = Array.isArray(detail?.lines) ? detail.lines : []
    const lineByCode = new Map(detailLines.map(line => [line.componentCode, line]))
    const groups = new Map()
    detailLines.forEach(line => {
      if (!line?.substituteGroup) {
        return
      }
      if (!groups.has(line.substituteGroup)) {
        groups.set(line.substituteGroup, [])
      }
      if (line.substitute) {
        groups.get(line.substituteGroup).push({
          materialCode: line.componentCode,
          materialName: line.componentName,
          priority: line.substituteRank,
          ratio: 100,
          remark: line.remark
        })
      }
    })
    // 多级树把替代料也当作组件行返回，视图按「主料 + 替代料标签」展示
    const attach = (node, level) => {
      const line = lineByCode.get(node.materialCode)
      return {
        ...node,
        id: `${level}-${node.materialCode}`,
        seq: String(level),
        substitutes: line?.substituteGroup && !line.substitute
          ? (groups.get(line.substituteGroup) || [])
          : [],
        children: (node.children || [])
          .filter(child => !lineByCode.get(child.materialCode)?.substitute)
          .map(child => attach(child, level + 1))
      }
    }
    const treeLines = (tree?.children || [])
      .filter(node => !lineByCode.get(node.materialCode)?.substitute)
      .map(node => attach(node, 1))
    return toBom({
      ...detail,
      name: detail?.materialName,
      version: versionLabel(detail?.version),
      lines: treeLines.length ? treeLines : detailLines,
      lineCount: detail?.lineCount,
      substituteCount: detailLines.filter(line => line.substitute).length,
      versions: (versions || []).map(item => ({
        version: versionLabel(item.version),
        status: item.status,
        effectiveFrom: item.effectiveFrom,
        releasedBy: item.releasedBy,
        description: item.description
      })),
      route: route ? { ...route, version: versionLabel(route.version) } : null,
      ecns: (ecnList || []).filter(item => item.targetBomId === id)
    })
  }

  // ------------------------------------------------ 契约辅助（车间执行 / 质量 / 设备）
  const aux = { routings: new Map(), workstations: new Map(), teams: null, equipment: null }

  /** 工序工艺路线：按物料取已发布版本（否则取最新版本） */
  async function routingOfMaterial(materialId) {
    if (!materialId) {
      return null
    }
    if (!aux.routings.has(materialId)) {
      const list = await request(withQuery('/api/mom/routings', { materialId }))
      const rows = Array.isArray(list) ? list : []
      aux.routings.set(materialId, rows.find(item => item.status === 'RELEASED') || rows[0] || null)
    }
    return aux.routings.get(materialId)
  }

  /** 契约派工必须落到工位；按工序工作中心取首个工位 */
  async function firstWorkstation(workCenterId) {
    if (!workCenterId) {
      return null
    }
    if (!aux.workstations.has(workCenterId)) {
      const list = await request(withQuery('/api/mom/workstations', { workCenterId }))
      aux.workstations.set(workCenterId, (Array.isArray(list) ? list : [])[0] || null)
    }
    return aux.workstations.get(workCenterId)
  }

  async function teamOf(name) {
    const keyword = String(name || '').trim()
    if (!keyword) {
      return null
    }
    if (!aux.teams) {
      aux.teams = await request('/api/mom/teams').catch(() => [])
    }
    return (aux.teams || []).find(item => item.name === keyword || item.code === keyword) || null
  }

  async function equipmentList() {
    if (!aux.equipment) {
      const list = await request('/api/mom/equipment')
      aux.equipment = Array.isArray(list) ? list : []
    }
    return aux.equipment
  }

  async function equipmentByCode(code) {
    const keyword = String(code || '').trim()
    if (!keyword) {
      throw new Error('请选择设备')
    }
    const found = (await equipmentList()).find(item => item.equipmentNo === keyword || item.name === keyword)
    if (!found) {
      throw new Error(`设备 ${keyword} 不存在，请先在设备台账维护`)
    }
    return found
  }

  /** 契约无「待派工」单据：由已下达/执行中工单的工艺工序推导，id 为 `orderId:operationSeq` */
  async function pendingDispatches() {
    const [orders, dispatches] = await Promise.all([
      request('/api/mom/production-orders').catch(() => []),
      request('/api/mom/dispatches').catch(() => [])
    ])
    const taken = new Set((dispatches || []).map(item => `${item.orderId}:${item.operationSeq}`))
    const rows = []
    for (const order of (orders || []).filter(item => ['RELEASED', 'IN_PROGRESS'].includes(item.status))) {
      const routing = await routingOfMaterial(order.materialId).catch(() => null)
      for (const operation of routing?.operations || []) {
        const key = `${order.id}:${operation.seqNo}`
        if (taken.has(key)) {
          continue
        }
        const station = await firstWorkstation(operation.workCenterId).catch(() => null)
        if (!station) {
          continue
        }
        rows.push({
          id: key,
          orderNo: order.orderNo,
          materialCode: order.materialCode,
          materialName: order.materialName,
          operationSeq: operation.seqNo,
          operationName: operation.name,
          workCenterCode: operation.workCenterCode,
          workCenterName: operation.workCenterName,
          workstationCode: station.code,
          planQty: Number(order.quantity || 0),
          reportedGood: 0,
          reportedDefect: 0,
          planStart: order.plannedStartDate,
          planEnd: order.plannedEndDate,
          status: 'PENDING'
        })
      }
    }
    return rows
  }

  function dayOffset(days) {
    const date = new Date()
    date.setDate(date.getDate() + days)
    return date.toISOString().slice(0, 10)
  }

  function filterByKeyword(rows, keyword, keys) {
    const text = String(keyword || '').trim().toLowerCase()
    if (!text) {
      return rows
    }
    return rows.filter(row => keys.some(key => String(row[key] || '').toLowerCase().includes(text)))
  }

  return {
    mock,

    // BOM 清单与详情
    boms: async params => {
      if (mock) {
        return call(withQuery('/api/mom/boms', params), {}, toBomPage)
      }
      const list = await request(withQuery('/api/mom/boms', {
        keyword: params.keyword,
        materialId: params.materialId,
        status: BOM_STATUS_PARAM[params.status] || ''
      }))
      // 清单里的结构层级/替代料来自多级树与替代料行，最多补齐 12 条，避免逐条 N+1
      const items = await Promise.all((list || []).map(async (item, index) => {
        const substituteCount = (item.lines || []).filter(line => line.substitute).length
        if (index >= 12 || !(item.lines || []).length) {
          return { ...item, substituteCount }
        }
        const tree = await request(`/api/mom/boms/${item.id}/tree`).catch(() => null)
        return {
          ...item,
          substituteCount,
          levelCount: treeDepth(tree?.children || []) || undefined
        }
      }))
      return toBomPage(items)
    },
    bom: id => bomDetail(id),
    releaseBom: async (id, body = {}) => {
      if (mock) {
        return call(`/api/mom/boms/${id}/release`, { method: 'POST', body }, toBom)
      }
      await request(`/api/mom/boms/${id}/release`, { method: 'POST' })
      return bomDetail(id)
    },

    // 工艺路线与工序参数
    routing: async bomId => {
      if (mock) {
        return call(`/api/mom/boms/${bomId}/routing`, {}, toRouting)
      }
      const { routing } = await routingRawOfBom(bomId)
      if (!routing) {
        const error = new Error('该物料未维护工艺路线')
        error.status = 404
        throw error
      }
      return toRouting({ ...routing, bomId, version: versionLabel(routing.version) })
    },
    updateOperation: async (bomId, operationId, body) => {
      if (mock) {
        return call(`/api/mom/boms/${bomId}/routing/operations/${operationId}`,
          { method: 'PUT', body }, toRouting)
      }
      const { routing } = await routingRawOfBom(bomId)
      if (!routing) {
        throw new Error('该物料未维护工艺路线')
      }
      if (!(routing.operations || []).some(item => item.id === operationId)) {
        throw new Error('工序不存在或已被覆盖，请刷新后重试')
      }
      const updated = await request(`/api/mom/routings/${routing.id}`, {
        method: 'PUT',
        body: toOperationUpdateRequest(routing, operationId, body)
      })
      return toRouting({ ...updated, bomId, version: versionLabel(updated.version) })
    },
    releaseRoute: async (bomId, body = {}) => {
      if (mock) {
        return call(`/api/mom/boms/${bomId}/routing/release`, { method: 'POST', body }, toRouting)
      }
      const { routing } = await routingRawOfBom(bomId)
      if (!routing) {
        throw new Error('该物料未维护工艺路线')
      }
      const released = await request(`/api/mom/routings/${routing.id}/release`, { method: 'POST' })
      return toRouting({ ...released, bomId, version: versionLabel(released.version) })
    },

    // ECN 变更
    ecns: async params => {
      if (mock) {
        return call(withQuery('/api/mom/ecns', params), {}, toEcnPage)
      }
      const list = await request(withQuery('/api/mom/ecns', {
        keyword: params.keyword,
        status: params.status
      }))
      const items = params.type
        ? (list || []).filter(item => (item.changeType || 'BOM') === params.type)
        : (list || [])
      return toEcnPage(items)
    },
    createEcn: async body => {
      if (mock) {
        return call('/api/mom/ecns', { method: 'POST', body }, toEcn)
      }
      const bom = await request(`/api/mom/boms/${body.bomId}`)
      const created = await request('/api/mom/ecns', {
        method: 'POST',
        body: toEcnRequest(body, bom)
      })
      return toEcn(created)
    },
    submitEcn: id => call(
      `/api/mom/ecns/${id}/submit`,
      { method: 'POST', body: {} },
      toEcn
    ),
    decideEcn: (id, body = {}) => {
      const rejected = String(body.decision || 'APPROVE').toUpperCase().startsWith('REJECT')
      return call(
        `/api/mom/ecns/${id}/${rejected ? 'reject' : 'approve'}`,
        { method: 'POST', body: { comment: body.comment || '' } },
        toEcn
      )
    },
    applyEcn: id => call(
      `/api/mom/ecns/${id}/apply`,
      { method: 'POST', body: {} },
      toEcn
    ),

    // MPS 主计划
    mpsList: async params => {
      if (mock) {
        return call(withQuery('/api/mom/mps', params), {}, toMpsListPage)
      }
      const list = await request(withQuery('/api/mom/mps', {
        keyword: params.keyword,
        status: MPS_STATUS_PARAM[params.status] || '',
        plantId: params.plantId
      }))
      const page = toMpsListPage(list)
      if (!params.period) {
        return page
      }
      const items = page.items.filter(item => item.period === params.period)
      return { ...page, items, total: items.length }
    },
    createMps: async body => {
      if (mock) {
        return call('/api/mom/mps', { method: 'POST', body }, toMps)
      }
      const [material, plantId] = await Promise.all([materialByCode(body.materialCode), firstPlantId()])
      const created = await request('/api/mom/mps', {
        method: 'POST',
        body: toMpsRequest(body, material, plantId)
      })
      return toMps({ ...created, ...(created.lines || [])[0] })
    },
    updateMps: async (id, body) => {
      if (mock) {
        return call(`/api/mom/mps/${id}`, { method: 'PUT', body }, toMps)
      }
      // 契约只提供追加需求行 / 发布 / 关闭，没有需求行修改接口
      throw new Error('真实接口未提供 MPS 需求行修改（仅支持追加需求行、发布与关闭）')
    },
    confirmMps: async id => {
      if (mock) {
        return call(`/api/mom/mps/${id}/confirm`, { method: 'POST', body: {} }, toMps)
      }
      const released = await request(`/api/mom/mps/${id}/release`, { method: 'POST' })
      return toMps({ ...released, ...(released.lines || [])[0] })
    },

    // MRP 运算
    latestMrpRun: async () => {
      if (mock) {
        return call('/api/mom/mrp/runs/latest', {}, toMrpRunDetail)
      }
      const runs = await request('/api/mom/mrp/runs')
      const run = (Array.isArray(runs) ? runs : [])[0]
      if (!run) {
        const error = new Error('尚无 MRP 运行记录')
        error.status = 404
        throw error
      }
      return toMrpRunDetail(await request(`/api/mom/mrp/runs/${run.id}`))
    },
    runMrp: async params => {
      if (mock) {
        return call('/api/mom/mrp/runs', { method: 'POST', body: params }, toMrpRunDetail)
      }
      const released = await request(withQuery('/api/mom/mps', { status: 'RELEASED' }))
      const mps = (released || [])[0]
      if (!mps) {
        throw new Error('没有已发布的主生产计划，请先在 MPS 主计划确认计划')
      }
      return toMrpRunDetail(await request('/api/mom/mrp/runs', {
        method: 'POST',
        body: toMrpRequest(mps.id)
      }))
    },

    // 产能负荷
    capacity: async () => {
      if (mock) {
        return call('/api/mom/capacity/load', {}, toCapacityView)
      }
      return toCapacityView(await request('/api/mom/capacity/loads'))
    },

    // APS 排程
    apsSchedule: async () => {
      if (mock) {
        return call('/api/mom/aps/schedule', {}, toApsView)
      }
      const [schedules, orders] = await Promise.all([
        request('/api/mom/schedules'),
        request('/api/mom/production-orders').catch(() => [])
      ])
      return toApsView(schedules, orders)
    },
    rescheduleAps: async () => {
      if (mock) {
        return call('/api/mom/aps/reschedule', { method: 'POST', body: {} }, toApsView)
      }
      const runId = await latestRunId()
      if (!runId) {
        throw new Error('请先执行 MRP 运算，再按计划订单排程')
      }
      const [result, orders] = await Promise.all([
        request('/api/mom/schedules', { method: 'POST', body: toScheduleRequest(runId) }),
        request('/api/mom/production-orders').catch(() => [])
      ])
      return toApsView(result, orders)
    },

    // 工单下达
    workOrders: params => {
      if (mock) {
        return call(withQuery('/api/mom/work-orders', params), {}, toWorkOrderPage)
      }
      return call(withQuery('/api/mom/production-orders', {
        keyword: params.keyword,
        status: WORK_ORDER_STATUS_PARAM[params.status] || ''
      }), {}, toWorkOrderPage)
    },
    releaseWorkOrder: async id => {
      if (mock) {
        return call(`/api/mom/work-orders/${id}/release`, { method: 'POST', body: {} }, toWorkOrder)
      }
      return toWorkOrder(await request(`/api/mom/production-orders/${id}/release`, { method: 'POST' }))
    },

    // ------------------------------------------------ 车间执行（真实路径 /api/mom/dispatches 等）
    executionDispatches: async params => {
      if (mock) {
        return call(withQuery('/api/mom/execution/dispatches', {
          keyword: params.keyword,
          status: params.status,
          workCenter: params.workCenter,
          page: params.page || 1,
          size: params.size || 100
        }), {}, toDispatchPage)
      }
      const [dispatches, pending] = await Promise.all([
        request(withQuery('/api/mom/dispatches', {
          status: DISPATCH_STATUS_PARAM[params.status] || ''
        })),
        pendingDispatches().catch(() => [])
      ])
      let rows = [...(pending || []), ...(dispatches || []).map(toDispatch)]
      if (params.workCenter) {
        rows = rows.filter(row => row.workCenterCode === params.workCenter)
      }
      if (params.status) {
        rows = rows.filter(row => row.status === params.status)
      }
      rows = filterByKeyword(rows, params.keyword,
        ['orderNo', 'materialCode', 'materialName', 'operationName', 'workCenterName'])
      return toDispatchPage(rows)
    },
    dispatchTask: async (id, body = {}) => {
      if (mock) {
        return call(`/api/mom/execution/dispatches/${id}/dispatch`,
          { method: 'POST', body: { team: body.team, operator: body.operator, shift: body.shift } },
          toDispatch)
      }
      const [orderId, seq] = String(id).split(':')
      if (!orderId || !seq) {
        throw new Error('该派工单已由后端创建，真实接口不支持重复派工')
      }
      const order = await request(`/api/mom/production-orders/${orderId}`)
      const routing = await routingOfMaterial(order.materialId)
      const operation = (routing?.operations || []).find(item => Number(item.seqNo) === Number(seq))
      if (!operation) {
        throw new Error('工单物料未维护对应工序，请先发布工艺路线')
      }
      const [station, team] = await Promise.all([firstWorkstation(operation.workCenterId), teamOf(body.team)])
      if (!station) {
        throw new Error(`工作中心 ${operation.workCenterCode || operation.workCenterId} 未维护工位`)
      }
      return toDispatch(await request('/api/mom/dispatches', {
        method: 'POST',
        body: {
          orderId,
          operationSeq: Number(seq),
          workstationId: station.id,
          teamId: team?.id || null,
          assignedTo: body.operator || null,
          remark: body.shift ? `班次 ${body.shift}` : null
        }
      }))
    },
    executionReports: async params => {
      if (mock) {
        return call(withQuery('/api/mom/execution/reports', {
          keyword: params.keyword,
          page: params.page || 1,
          size: params.size || 50
        }), {}, toReportPage)
      }
      const list = await request(withQuery('/api/mom/production-reports', {
        dispatchId: params.dispatchId || ''
      }))
      return toReportPage(filterByKeyword(list || [], params.keyword,
        ['reportNo', 'orderNo', 'operationName']))
    },
    submitReport: body => (mock
      ? call('/api/mom/execution/reports', {
        method: 'POST',
        body: {
          dispatchId: body.dispatchId,
          orderNo: body.orderNo,
          goodQty: Number(body.goodQty || 0),
          defectQty: Number(body.defectQty || 0),
          workHours: Number(body.workHours || 0),
          defectReason: body.defectReason || '',
          operator: body.operator || ''
        }
      }, toReport)
      : call('/api/mom/production-reports', {
        method: 'POST',
        // 契约按分钟记录工时，界面按小时填写
        body: {
          dispatchId: body.dispatchId,
          goodQty: Number(body.goodQty || 0),
          defectQty: Number(body.defectQty || 0),
          laborMinutes: Math.round(Number(body.workHours || 0) * 60),
          defectReason: body.defectReason || null
        }
      }, toReport)),
    barcodes: async params => {
      if (mock) {
        return call(withQuery('/api/mom/execution/barcodes', {
          keyword: params.keyword,
          status: params.status,
          page: params.page || 1,
          size: params.size || 100
        }), {}, toBarcodePage)
      }
      const list = await request('/api/mom/barcodes')
      let rows = list || []
      if (params.status) {
        rows = rows.filter(row => toBarcodeStatus(row.status) === params.status)
      }
      rows = filterByKeyword(rows, params.keyword, ['barcode', 'orderNo', 'batchNo', 'materialCode'])
      return toBarcodePage(rows)
    },
    wipRows: async params => {
      if (mock) {
        return call(withQuery('/api/mom/execution/wip', {
          keyword: params.keyword,
          status: params.status,
          workCenter: params.workCenter
        }), {}, toWipView)
      }
      const view = toWipView(await request('/api/mom/wip'))
      let items = view.items
      if (params.status) {
        items = items.filter(item => item.status === params.status)
      }
      if (params.workCenter) {
        items = items.filter(item => item.workCenterCode === params.workCenter)
      }
      items = filterByKeyword(items, params.keyword, ['orderNo', 'materialCode', 'materialName', 'operationName'])
      return {
        ...view,
        items,
        total: items.length,
        summary: {
          ...view.summary,
          orders: items.length,
          active: items.filter(item => item.status !== 'DONE').length,
          inputQty: items.reduce((total, item) => total + item.inputQty, 0),
          goodQty: items.reduce((total, item) => total + item.goodQty, 0),
          defectQty: items.reduce((total, item) => total + item.defectQty, 0)
        }
      }
    },
    andons: async params => {
      if (mock) {
        return call(withQuery('/api/mom/execution/andons', {
          keyword: params.keyword,
          status: params.status,
          type: params.type,
          page: params.page || 1,
          size: params.size || 100
        }), {}, toAndonPage)
      }
      const list = await request(withQuery('/api/mom/andon-calls', {
        status: ANDON_STATUS_PARAM[params.status] || ''
      }))
      let rows = (list || []).map(toAndon)
      if (params.type) {
        rows = rows.filter(row => row.type === params.type)
      }
      rows = filterByKeyword(rows, params.keyword, ['andonNo', 'orderNo', 'description', 'workCenterCode'])
      return toAndonPage(rows)
    },
    raiseAndon: async body => (mock
      ? call('/api/mom/execution/andons', {
        method: 'POST',
        body: {
          type: body.type,
          level: body.level,
          workCenterCode: body.workCenterCode,
          workCenterName: body.workCenterName,
          equipmentCode: body.equipmentCode || '',
          equipmentName: body.equipmentName || '',
          orderNo: body.orderNo || '',
          description: body.description
        }
      }, toAndon)
      : call('/api/mom/andon-calls', {
        method: 'POST',
        body: {
          callType: body.type,
          callLevel: ANDON_LEVEL_PARAM[body.level] || 'L2',
          description: body.description
        }
      }, toAndon)),
    ackAndon: id => (mock
      ? call(`/api/mom/execution/andons/${id}/ack`, { method: 'POST', body: {} }, toAndon)
      : call(`/api/mom/andon-calls/${id}/respond`, { method: 'POST', body: {} }, toAndon)),
    resolveAndon: (id, body = {}) => (mock
      ? call(`/api/mom/execution/andons/${id}/resolve`,
        { method: 'POST', body: { resolution: body.resolution || '' } }, toAndon)
      : call(`/api/mom/andon-calls/${id}/resolve`,
        { method: 'POST', body: { reason: body.resolution || '' } }, toAndon)),
    executionDashboard: () => (mock
      ? call('/api/mom/execution/dashboard', {}, toExecutionDashboard)
      : call('/api/mom/execution/dashboard', {}, toExecutionDashboard)),

    // ------------------------------------------------ 质量管理
    qualityInspections: async params => {
      if (mock) {
        return call(withQuery('/api/mom/quality/inspections', {
          keyword: params.keyword,
          type: params.type,
          status: params.status,
          page: params.page || 1,
          size: params.size || 100
        }), {}, toInspectionPage)
      }
      const list = await request(withQuery('/api/mom/inspections', {
        inspectionType: params.type || '',
        status: INSPECTION_STATUS_PARAM[params.status] || ''
      }))
      let rows = (list || []).map(toInspection)
      if (params.status) {
        rows = rows.filter(row => row.status === params.status)
      }
      rows = filterByKeyword(rows, params.keyword, ['inspectionNo', 'materialCode', 'materialName', 'batchNo'])
      return toInspectionPage(rows)
    },
    qualityInspection: id => (mock
      ? call(`/api/mom/quality/inspections/${id}`, {}, toInspection)
      : call(`/api/mom/inspections/${id}`, {}, toInspection)),
    // 契约检验单为「创建即判定」；判定动作按原检验单要素新建一张已完成检验单
    judgeInspection: async (id, body = {}) => {
      if (mock) {
        return call(`/api/mom/quality/inspections/${id}/judge`, {
          method: 'POST',
          body: {
            decision: body.decision,
            acceptQty: Number(body.acceptQty || 0),
            rejectQty: Number(body.rejectQty || 0),
            comment: body.comment || ''
          }
        }, toInspection)
      }
      const source = await request(`/api/mom/inspections/${id}`)
      const rejectQty = Number(body.rejectQty || 0)
      const sampleQty = Number(body.acceptQty || 0) + rejectQty || Number(source.sampleQty || 0)
      return toInspection(await request('/api/mom/inspections', {
        method: 'POST',
        body: {
          inspectionType: INSPECTION_TYPE_CODE[source.inspectionType] || 'IPQC',
          materialId: source.materialId,
          orderId: source.orderId || null,
          batchNo: source.batchNo || null,
          samplingPlanId: source.samplingPlanId || null,
          lotQty: Number(source.lotQty || 0),
          sampleQty,
          inspector: body.operator || null,
          remark: body.comment || null,
          items: [{
            itemName: '抽样判定',
            itemType: 'ATTRIBUTE',
            sampleQty,
            defectQty: rejectQty,
            remark: body.comment || null
          }]
        }
      }))
    },
    samplingPlans: async () => {
      if (mock) {
        return call('/api/mom/quality/sampling-plans', {}, toSamplingPage)
      }
      return toSamplingPage(await request('/api/mom/sampling-plans'))
    },
    ncrs: async params => {
      if (mock) {
        return call(withQuery('/api/mom/quality/ncrs', {
          keyword: params.keyword,
          status: params.status,
          severity: params.severity,
          page: params.page || 1,
          size: params.size || 100
        }), {}, toNcrPage)
      }
      const [list, reports] = await Promise.all([
        request(withQuery('/api/mom/ncrs', { status: NCR_STATUS_PARAM[params.status] || '' })),
        request('/api/mom/8d-reports').catch(() => [])
      ])
      const byNcr = new Map()
      ;(reports || []).forEach(report => {
        if (!byNcr.has(report.ncrId)) {
          byNcr.set(report.ncrId, report)
        }
      })
      let rows = (list || []).map(item => {
        const status = toNcrStatusLabel(item.status)
        return toNcr({
          ...item,
          status,
          // 8D 报告已在独立接口维护，按 NCR 关联映射为 D1~D8
          eightD: toEightDSteps(byNcr.get(item.id))
        })
      })
      if (params.status) {
        rows = rows.filter(row => row.status === params.status)
      }
      if (params.severity) {
        rows = rows.filter(row => row.severity === params.severity)
      }
      rows = filterByKeyword(rows, params.keyword, ['ncrNo', 'title', 'materialCode', 'batchNo'])
      return toNcrPage(rows)
    },
    createNcr: async body => {
      if (mock) {
        return call('/api/mom/quality/ncrs', {
          method: 'POST',
          body: {
            inspectionId: body.inspectionId || '',
            inspectionNo: body.inspectionNo || '',
            source: body.source || '',
            materialCode: body.materialCode || '',
            materialName: body.materialName || '',
            batchNo: body.batchNo || '',
            defectQty: Number(body.defectQty || 0),
            lotQty: Number(body.lotQty || 0),
            severity: body.severity || 'MAJOR',
            title: body.title,
            owner: body.owner || '',
            dueDate: body.dueDate || '',
            containment: body.containment || ''
          }
        }, toNcr)
      }
      const material = body.materialCode ? await materialByCode(body.materialCode) : null
      return toNcr(await request('/api/mom/ncrs', {
        method: 'POST',
        body: {
          inspectionId: body.inspectionId || null,
          materialId: material?.id || null,
          batchNo: body.batchNo || null,
          defectQty: Number(body.defectQty || 1),
          defectType: 'PROCESS',
          defectDesc: body.title,
          severity: body.severity || 'MAJOR',
          owner: body.owner || null,
          remark: body.containment || null
        }
      }))
    },
    // 契约 8D 仅提供创建与关闭：首次推进创建报告，D8 收尾调用关闭
    advanceEightD: async (id, body = {}) => {
      if (mock) {
        return call(`/api/mom/quality/ncrs/${id}/eightd`, {
          method: 'POST',
          body: {
            stage: body.stage,
            content: body.content || '',
            owner: body.owner || '',
            done: body.done !== false,
            date: body.date || ''
          }
        }, toNcr)
      }
      const reports = await request(withQuery('/api/mom/8d-reports', { ncrId: id }))
      const report = (reports || [])[0]
      if (!report) {
        const ncr = (await request(withQuery('/api/mom/ncrs', {})) || []).find(item => item.id === id)
        if (!ncr) {
          throw new Error('NCR 不存在')
        }
        const created = await request('/api/mom/8d-reports', {
          method: 'POST',
          body: {
            ncrId: id,
            title: `${ncr.ncrNo} ${body.stage || 'D1'} 8D 分析`,
            teamLeader: body.owner || null,
            [String(body.stage || 'D1').toLowerCase()]: body.content
          }
        })
        return toNcr({ ...ncr, status: toNcrStatusLabel(ncr.status), eightD: toEightDSteps(created) })
      }
      if (report.status === 'CLOSED') {
        throw new Error('8D 报告已关闭')
      }
      if (String(body.stage || '').toUpperCase() !== 'D8') {
        throw new Error('真实接口 8D 仅支持创建（一次提交阶段内容）与关闭；阶段增量更新暂无契约')
      }
      const closed = await request(`/api/mom/8d-reports/${report.id}/close`, { method: 'POST' })
      const ncr = (await request(withQuery('/api/mom/ncrs', {})) || []).find(item => item.id === id)
      return toNcr({
        ...(ncr || {}),
        status: toNcrStatusLabel(ncr?.status),
        eightD: toEightDSteps(closed)
      })
    },
    batchTrace: async batchNo => {
      if (mock) {
        return call(withQuery('/api/mom/quality/trace', { batchNo }), {}, toTrace)
      }
      const keyword = String(batchNo || '').trim()
      const list = await request(withQuery('/api/mom/traceability', keyword ? { batchNo: keyword } : {}))
      return toTrace(list || [])
    },
    traceBatches: async () => {
      if (mock) {
        const data = await request('/api/mom/quality/trace/batches')
        const items = Array.isArray(data) ? data : (data?.items || [])
        return items.map(item => ({
          batchNo: item.batchNo || item.lotNo || '',
          materialName: item.materialName || item.productName || '',
          orderNo: item.orderNo || item.workOrderNo || '',
          status: item.status || item.state || ''
        }))
      }
      return toTraceBatches(await request('/api/mom/traceability'))
    },
    spcCharts: async () => {
      if (mock) {
        return call('/api/mom/quality/spc', {}, toSpcList)
      }
      return toSpcList(await request('/api/mom/spc/samples'))
    },
    spcChart: async key => {
      if (mock) {
        return call(`/api/mom/quality/spc/${encodeURIComponent(key)}`, {}, toSpcChart)
      }
      const list = await request(withQuery('/api/mom/spc/samples', { itemName: key }))
      const rows = (list || []).filter(item => item.itemName === key)
      return toSpcChart(rows.length ? rows : (list || []))
    },

    // ------------------------------------------------ 设备与 TPM
    equipmentAssets: async params => {
      if (mock) {
        return call(withQuery('/api/mom/equipment/assets', {
          keyword: params.keyword,
          status: params.status,
          criticality: params.criticality
        }), {}, toEquipmentPage)
      }
      const list = await request(withQuery('/api/mom/equipment', {
        keyword: params.keyword,
        status: params.status || ''
      }))
      const page = toEquipmentPage(list || [])
      if (!params.criticality) {
        return page
      }
      // 契约设备台账无关键度字段，按视图分类过滤后返回空集
      const items = page.items.filter(item => item.criticality === params.criticality)
      return { ...page, items, total: items.length }
    },
    maintenancePlans: async params => {
      if (mock) {
        return call(withQuery('/api/mom/equipment/maintenance', {
          keyword: params.keyword,
          status: params.status,
          type: params.type,
          page: params.page || 1,
          size: params.size || 100
        }), {}, toMaintenancePage)
      }
      const list = await request(withQuery('/api/mom/equipment-check-plans', {
        planType: PLAN_TYPE_PARAM[params.type] || ''
      }))
      let rows = (list || []).map(toMaintenancePlan)
      if (params.status) {
        rows = rows.filter(row => row.status === params.status)
      }
      rows = filterByKeyword(rows, params.keyword, ['planNo', 'equipmentCode', 'equipmentName', 'planType'])
      return toMaintenancePage(rows)
    },
    // 契约点检保养按「任务」回填；执行时取该计划待执行任务，无任务则先生成
    executeMaintenance: async (id, body = {}) => {
      if (mock) {
        return call(`/api/mom/equipment/maintenance/${id}/execute`, {
          method: 'POST',
          body: {
            result: body.result || 'OK',
            remark: body.remark || '',
            operator: body.operator || ''
          }
        }, toMaintenancePlan)
      }
      const tasks = await request(withQuery('/api/mom/equipment-check-tasks', {
        planId: id,
        status: 'PENDING'
      }))
      let task = (tasks || [])[0]
      if (!task) {
        const pending = await request(withQuery('/api/mom/equipment-check-tasks', { planId: id }))
        task = (pending || []).find(item => item.status !== 'DONE')
      }
      if (!task) {
        task = await request('/api/mom/equipment-check-tasks', {
          method: 'POST',
          body: { planId: id }
        })
      }
      await request(`/api/mom/equipment-check-tasks/${task.id}/execute`, {
        method: 'POST',
        body: {
          result: body.result || 'OK',
          consumedMinutes: body.consumedMinutes || null,
          remark: body.remark || null
        }
      })
      const plans = await request(withQuery('/api/mom/equipment-check-plans', {}))
      return toMaintenancePlan((plans || []).find(item => item.id === id) || {})
    },
    repairOrders: async params => {
      if (mock) {
        return call(withQuery('/api/mom/equipment/repairs', {
          keyword: params.keyword,
          status: params.status,
          level: params.level,
          page: params.page || 1,
          size: params.size || 100
        }), {}, toRepairPage)
      }
      const list = await request(withQuery('/api/mom/maintenance-orders', {
        status: REPAIR_STATUS_PARAM[params.status] || ''
      }))
      const rows = (list || []).map(toRepairOrder)
      const keyword = String(params.keyword || '').trim()
      const filtered = keyword
        ? rows.filter(row => [row.equipmentCode, row.repairNo, row.description]
          .some(value => String(value || '').toLowerCase().includes(keyword.toLowerCase())))
        : rows
      return toRepairPage(filtered.filter(row => !params.level || row.level === params.level))
    },
    createRepair: async body => {
      if (mock) {
        return call('/api/mom/equipment/repairs', {
          method: 'POST',
          body: {
            equipmentCode: body.equipmentCode,
            faultType: body.faultType || '',
            level: body.level || 'NORMAL',
            description: body.description,
            assignee: body.assignee || ''
          }
        }, toRepairOrder)
      }
      const equipment = await equipmentByCode(body.equipmentCode)
      return toRepairOrder(await request('/api/mom/maintenance-orders', {
        method: 'POST',
        body: {
          equipmentId: equipment.id,
          maintenanceType: 'REPAIR',
          priority: REPAIR_LEVEL_PARAM[body.level] || 'MEDIUM',
          faultDesc: body.description,
          assignedTo: body.assignee || null
        }
      }))
    },
    // 契约完工需先开工：OPEN → IN_PROGRESS → COMPLETED，并回填停机分钟
    closeRepair: async (id, body = {}) => {
      if (mock) {
        return call(`/api/mom/equipment/repairs/${id}/close`, {
          method: 'POST',
          body: {
            solution: body.solution || '',
            downMinutes: Number(body.downMinutes || 0),
            assignee: body.assignee || ''
          }
        }, toRepairOrder)
      }
      const order = await request(`/api/mom/maintenance-orders/${id}`)
      let current = order
      if (order.status === 'OPEN') {
        current = await request(`/api/mom/maintenance-orders/${id}/start`, { method: 'POST' })
      }
      return toRepairOrder(await request(`/api/mom/maintenance-orders/${current.id}/complete`, {
        method: 'POST',
        body: {
          downtimeMinutes: Number(body.downMinutes || 0),
          remark: body.solution || null
        }
      }))
    },
    // 备件主数据在 SCM，制造域只维护领用记录；真实模式备件台账留空（见 README 已知缺口）
    spareParts: async params => {
      if (mock) {
        return call(withQuery('/api/mom/equipment/spares', { keyword: params.keyword }), {}, toSparePage)
      }
      return toSparePage([])
    },
    spareIssues: async () => {
      if (mock) {
        return call('/api/mom/equipment/spare-issues', {}, toSpareIssuePage)
      }
      return toSpareIssuePage(await request('/api/mom/spare-part-issues'))
    },
    issueSpare: async body => {
      if (mock) {
        return call('/api/mom/equipment/spare-issues', {
          method: 'POST',
          body: {
            partNo: body.partNo,
            qty: Number(body.qty || 0),
            equipmentCode: body.equipmentCode || '',
            repairNo: body.repairNo || '',
            applicant: body.applicant || ''
          }
        }, toSpareIssue)
      }
      const equipment = await equipmentByCode(body.equipmentCode)
      return toSpareIssue(await request('/api/mom/spare-part-issues', {
        method: 'POST',
        body: {
          equipmentId: equipment.id,
          scmMaterialId: body.scmMaterialId || `scm_${body.partNo}`,
          materialCode: body.partNo,
          materialName: body.partName || null,
          quantity: Number(body.qty || 0),
          unit: body.unit || null,
          remark: body.applicant ? `领用人 ${body.applicant}` : null
        }
      }))
    },
    downtimeRecords: async params => {
      if (mock) {
        return call(withQuery('/api/mom/equipment/downtime', {
          keyword: params.keyword,
          reasonType: params.reasonType
        }), {}, toDowntimeView)
      }
      const list = await request(withQuery('/api/mom/equipment-downtimes', {
        equipmentId: params.equipmentId || ''
      }))
      const view = toDowntimeView(list || [])
      let items = view.items
      if (params.reasonType) {
        items = items.filter(item => item.reasonType === params.reasonType)
      }
      items = filterByKeyword(items, params.keyword, ['equipmentCode', 'reason', 'reasonCode'])
      return {
        ...view,
        items,
        total: items.length,
        summary: {
          total: items.length,
          minutes: items.reduce((total, item) => total + item.minutes, 0),
          byReason: items.reduce((result, item) => {
            result[item.reasonType] = (result[item.reasonType] || 0) + item.minutes
            return result
          }, {})
        }
      }
    },
    /** 停机登记：契约按起止时间落库并投递 fl.mom.equipment.downtime.v1 */
    recordDowntime: async body => {
      if (mock) {
        return { ok: true }
      }
      const equipment = await equipmentByCode(body.equipmentCode)
      const minutes = Number(body.minutes || 0)
      const end = new Date()
      const start = new Date(end.getTime() - Math.max(1, minutes) * 60000)
      // 契约按本地时间（无时区）落库，避免 UTC 偏移导致界面时间错位
      const pad = value => String(value).padStart(2, '0')
      const localTime = date => `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} `
        + `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
      return toDowntimeRecord(await request('/api/mom/equipment-downtimes', {
        method: 'POST',
        body: {
          equipmentId: equipment.id,
          downtimeType: DOWNTIME_TYPE_PARAM[body.reasonType] || 'UNPLANNED',
          reasonCode: body.reasonType || 'FAULT',
          reason: body.reason || null,
          startAt: localTime(start),
          endAt: localTime(end),
          remark: body.remark || null
        }
      }))
    },
    oee: async params => {
      if (mock) {
        return call('/api/mom/equipment/oee', {}, toOeeView)
      }
      const equipment = await equipmentList()
      const from = params?.from || dayOffset(-6)
      const to = params?.to || dayOffset(0)
      const rows = await Promise.all(equipment.map(async item => {
        const value = await request(withQuery('/api/mom/equipment/oee', {
          equipmentId: item.id,
          from,
          to
        })).catch(() => null)
        return value ? { ...value, equipmentName: item.name, workCenterName: item.workCenterCode } : null
      }))
      return toOeeView(rows.filter(Boolean))
    },

    // ------------------------------------------------ MOM-V01 制造成本核算
    costOptions: async () => {
      const [plants, materials, orders] = await Promise.all([
        plantOptions().catch(() => []),
        materialOptions().catch(() => []),
        productionOrderOptions().catch(() => [])
      ])
      return { plants, materials, orders }
    },
    costMaterials: keyword => materialOptions(keyword),
    costBomTree: async materialId => {
      if (mock) {
        return call(withQuery('/api/mom/cost/bom-tree', { materialId }), {}, payload => payload)
      }
      const list = await request(withQuery('/api/mom/boms', { materialId, status: 'RELEASED' }))
      const bom = (Array.isArray(list) ? list : [])[0]
      if (!bom) {
        return null
      }
      const tree = await request(`/api/mom/boms/${bom.id}/tree`).catch(() => null)
      return {
        bom: toBom(bom),
        lines: tree?.children || []
      }
    },
    costStandardList: async params => {
      const list = await request(withQuery('/api/mom/cost/standards', {
        materialId: params.materialId,
        plantId: params.plantId,
        period: params.period,
        status: params.status
      }))
      const page = toCostStandardPage(list)
      const keyword = String(params.keyword || '').trim().toLowerCase()
      if (!keyword) {
        return page
      }
      const items = page.items.filter(item => [item.standardNo, item.materialCode, item.materialName]
        .some(value => String(value || '').toLowerCase().includes(keyword)))
      return { ...page, items, total: items.length }
    },
    costStandard: async id => toCostStandard(await request(`/api/mom/cost/standards/${id}`)),
    costStandardVersions: async (materialId, plantId, period) => toCostStandardPage(
      await request(withQuery('/api/mom/cost/standards', { materialId, plantId, period }))
    ),
    createCostStandard: async body => {
      if (mock) {
        return toCostStandard(await request('/api/mom/cost/standards', { method: 'POST', body }))
      }
      return toCostStandard(await request('/api/mom/cost/standards', {
        method: 'POST',
        body: toCostStandardRequest(body)
      }))
    },
    rollupCostStandard: async body => {
      if (mock) {
        return toCostStandard(await request('/api/mom/cost/standards/rollup', {
          method: 'POST',
          body
        }))
      }
      return toCostStandard(await request('/api/mom/cost/standards/rollup', {
        method: 'POST',
        body: toCostRollupRequest(body)
      }))
    },
    releaseCostStandard: async id => toCostStandard(await request(
      `/api/mom/cost/standards/${id}/release`,
      { method: 'POST', body: {} }
    )),
    costCollections: async params => {
      const page = toCostCollectionPage(await request(withQuery('/api/mom/cost/collections', {
        orderId: params.orderId,
        period: params.period
      })))
      if (mock) {
        return page
      }
      const keyword = String(params.keyword || '').trim().toLowerCase()
      if (!keyword) {
        return page
      }
      const items = page.items.filter(item => [item.collectNo, item.orderNo, item.materialCode,
        item.componentMaterialCode, item.sourceRef].some(value =>
        String(value || '').toLowerCase().includes(keyword)))
      return { ...page, items, total: items.length }
    },
    collectCost: async body => {
      if (mock) {
        return toCostCollection(await request('/api/mom/cost/collect', { method: 'POST', body }))
      }
      const order = (await productionOrderOptions()).find(item => item.id === body.orderId)
      return toCostCollection(await request('/api/mom/cost/collect', {
        method: 'POST',
        body: toCostCollectRequest(body, order)
      }))
    },
    costRuns: async params => toCostRunPage(await request(
      withQuery('/api/mom/cost/runs', { period: params.period })
    )),
    costRun: async id => toCostRun(await request(`/api/mom/cost/runs/${id}`)),
    runCostSettlement: async body => {
      if (mock) {
        return toCostRun(await request('/api/mom/cost/run', { method: 'POST', body }))
      }
      return toCostRun(await request('/api/mom/cost/run', {
        method: 'POST',
        body: {
          period: body.period,
          plantId: body.plantId || null,
          orders: (body.orders || []).map(item => ({
            orderId: item.orderId,
            completedQty: Number(item.completedQty || 0)
          })),
          remark: body.remark || null
        }
      }))
    },
    costVariance: async (orderId, period) => toCostVarianceReport(await request(
      withQuery(`/api/mom/cost/orders/${orderId}/variance`, { period })
    )),
    costRestoration: async (orderId, period, quantity) => toCostRestoration(await request(
      withQuery(`/api/mom/cost/orders/${orderId}/restoration`, { period, quantity })
    )),
    wipBalances: async params => {
      const list = await request(withQuery('/api/mom/cost/wip-balances', {
        period: params.period,
        plantId: params.plantId,
        orderId: params.orderId
      }))
      return {
        items: (Array.isArray(list) ? list : []).map(toWipBalance),
        total: (Array.isArray(list) ? list : []).length
      }
    },

    // 兼容旧视图的通用列表映射（保留给未来子资源）
    mapList
  }
}
