// 本地 mock 传输层：与 logistics.openapi.yaml 的 REST 路径、字段和状态机同形。
// SCM-04 运单在 state.shipments 中仅作只读镜像；所有 TMS 写入只新增/修改引用与执行状态，
// 不创建第二套运单模型。切换真实接口只需关闭 mock，api.js 的适配层保持同一视图模型。
import { round2, round4, round6, today } from '../format'

const delay = ms => new Promise(resolve => setTimeout(resolve, ms))

function fail(status, code, message) {
  const error = new Error(message)
  error.status = status
  error.code = code
  return error
}

function clone(value) {
  return value === undefined ? undefined : JSON.parse(JSON.stringify(value))
}

function nowText() {
  const date = new Date()
  return `${today(date)}T${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}:${String(date.getSeconds()).padStart(2, '0')}`
}

function nextNo(prefix, date = today()) {
  const stamp = date.replace(/-/g, '')
  const seq = String(Math.floor(Math.random() * 9000) + 1000)
  return `${prefix}${stamp}${seq}`
}

function nextId(prefix) {
  return `${prefix}_${Date.now().toString(36)}${Math.floor(Math.random() * 1000)}`
}

function paginate(items, query = {}, defaultSize = 20) {
  const page = Math.max(1, Number(query.page) || 1)
  const size = Math.min(100, Math.max(1, Number(query.size) || defaultSize))
  const start = (page - 1) * size
  return {
    items: clone(items.slice(start, start + size)),
    total: items.length,
    page,
    size,
    pages: Math.max(1, Math.ceil(items.length / size))
  }
}

function includesKeyword(keyword, values) {
  if (!keyword) {
    return true
  }
  const text = String(keyword).trim().toLowerCase()
  return values.some(value => String(value || '').toLowerCase().includes(text))
}

function requireText(value, message, status = 400, code = 'FL230101') {
  if (!String(value || '').trim()) {
    throw fail(status, code, message)
  }
  return String(value).trim()
}

function findOrFail(list, id, message, code = 'FL230105') {
  const item = list.find(entry => entry.id === id)
  if (!item) {
    throw fail(404, code, message)
  }
  return item
}

function lineAmount(value) {
  return round2(value)
}

export function createMockTransport(seed, options = {}) {
  const latency = options.delay ?? 60
  const operator = options.userName || '林清'
  const state = clone(seed)
  const sequences = state.sequences

  function meta() {
    return state.meta
  }

  function customerOf(id) {
    return state.meta.customers.find(item => item.id === id)
  }

  function carrierOf(id) {
    return state.meta.carriers.find(item => item.id === id)
  }

  function laneOf(id) {
    return state.meta.lanes.find(item => item.id === id)
  }

  function siteOf(id) {
    return state.meta.sites.find(item => item.id === id)
  }

  function vehicleOf(id) {
    return state.meta.vehicles.find(item => item.id === id)
  }

  function driverOf(id) {
    return state.meta.drivers.find(item => item.id === id)
  }

  function orderOf(id) {
    return state.orders.find(item => item.id === id)
  }

  function shipmentOf(id) {
    return state.shipments.find(item => item.id === id)
  }

  function dispatchOf(id) {
    return state.dispatches.find(item => item.base.id === id)
  }

  function findDispatchOrFail(id) {
    const dispatch = dispatchOf(id)
    if (!dispatch) {
      throw fail(404, 'FL230115', '派车单不存在')
    }
    return dispatch
  }

  function orderLines(id) {
    return state.orderLines[id] || []
  }

  function orderDetail(order) {
    const lines = orderLines(order.id)
    const plan = state.plans.find(item => item.id === order.planId) || null
    const shipment = state.shipments.find(item => item.id === order.shipmentId) || null
    const timeline = []
    if (order.createdAt) {
      timeline.push({ status: 'DRAFT', at: order.createdAt, operator, note: '创建运输订单' })
    }
    if (order.submittedAt) {
      timeline.push({ status: 'SUBMITTED', at: order.submittedAt, operator, note: '提交订单确认' })
    }
    if (order.confirmedAt) {
      timeline.push({
        status: 'CONFIRMED',
        at: order.confirmedAt,
        operator,
        note: plan ? `已关联运输计划 ${plan.planNo}` : '订单确认'
      })
    }
    if (order.dispatchedAt) {
      timeline.push({ status: 'DISPATCHED', at: order.dispatchedAt, operator, note: '调度派车，车辆/司机快照回写 SCM 运单' })
    }
    if (order.deliveredAt) {
      timeline.push({ status: 'DELIVERED', at: order.deliveredAt, operator: order.receiver || '', note: 'SCM-04 运单签收' })
    }
    if (order.cancelledAt) {
      timeline.push({ status: 'CANCELLED', at: order.cancelledAt, operator, note: order.cancelReason })
    }
    return {
      order: clone(order),
      lines: clone(lines),
      plan: plan ? clone(plan) : null,
      shipment: shipment ? {
        shipmentId: shipment.id,
        shipmentNo: shipment.shipmentNo,
        status: shipment.status,
        driver: shipment.driver,
        vehicleNo: shipment.vehicleNo
      } : null,
      quote: null,
      timeline
    }
  }

  function findOrderByShipment(shipmentId) {
    return state.orders.find(item => item.shipmentId === shipmentId)
  }

  function recalcOrder(order) {
    const lines = orderLines(order.id).filter(item => !item.isSplitOut)
    order.totalQuantity = round4(lines.reduce((sum, item) => sum + Number(item.quantity || 0), 0))
    order.totalWeight = round4(lines.reduce((sum, item) => sum + Number(item.weight || 0), 0))
    order.totalVolume = round4(lines.reduce((sum, item) => sum + Number(item.volume || 0), 0))
    order.packageCount = lines.reduce((sum, item) => sum + Number(item.packageCount || 0), 0)
    order.chargeableWeight = order.freightMode === 'BY_VOLUME_WEIGHT'
      ? round4(Math.max(order.totalWeight, order.totalVolume * 167))
      : order.totalWeight
  }

  function statusCounts(baseOrders) {
    return baseOrders.reduce((counts, order) => {
      counts[order.status] = (counts[order.status] || 0) + 1
      return counts
    }, {})
  }

  // ---------------------------------------------------------------- 订单

  function listOrders(query = {}) {
    let items = state.orders.slice()
    if (query.keyword) {
      items = items.filter(order => includesKeyword(query.keyword, [
        order.orderNo, order.customerName, order.sourceRef, order.shipmentNo,
        order.origin?.city, order.destination?.city, order.remark
      ]))
    }
    if (query.siteId) {
      items = items.filter(order => order.siteId === query.siteId)
    }
    if (query.customerId) {
      items = items.filter(order => order.customerId === query.customerId)
    }
    if (query.sourceType) {
      items = items.filter(order => order.sourceType === query.sourceType)
    }
    const counts = statusCounts(items)
    if (query.status) {
      items = items.filter(order => order.status === query.status)
    }
    items.sort((a, b) => String(b.updatedAt).localeCompare(String(a.updatedAt)))
    return { ...paginate(items, query), statusCounts: counts }
  }

  function createOrder(body = {}) {
    requireText(body.sourceType, '来源类型必填')
    requireText(body.siteId, '接单网点必填')
    requireText(body.customerId, '客户必填')
    requireText(body.origin?.address, '发货地址必填')
    requireText(body.destination?.address, '收货地址必填')
    requireText(body.requiredPickupAt, '要求提货时间必填')
    requireText(body.requiredDeliveryAt, '要求送达时间必填')
    requireText(body.freightMode, '计费方式必填')
    if (!Array.isArray(body.lines) || !body.lines.length) {
      throw fail(400, 'FL230101', '至少需要一条货物明细')
    }
    if (body.isTempControlled) {
      if (body.tempMinC === null || body.tempMinC === undefined
        || body.tempMaxC === null || body.tempMaxC === undefined
        || Number(body.tempMinC) >= Number(body.tempMaxC)) {
        throw fail(422, 'FL230601', '温控订单必须填写有效温度区间')
      }
    }
    sequences.order += 1
    const id = nextId('tms')
    const lines = body.lines.map((input, index) => {
      const quantity = Number(input.quantity)
      const packageCount = Number(input.packageCount)
      if (!(quantity > 0) || !(packageCount >= 1)) {
        throw fail(400, 'FL230101', `第 ${index + 1} 行数量与件数必须大于 0`)
      }
      const unitWeight = Number(input.unitWeight || 0)
      const unitVolume = Number(input.unitVolume || 0)
      return {
        id: nextId('line'),
        orderId: id,
        lineNo: index + 1,
        sourceType: input.sourceType || 'MANUAL',
        sourceRef: input.sourceRef || '',
        materialId: input.materialId || '',
        materialCode: requireText(input.materialCode, `第 ${index + 1} 行物料编码必填`),
        materialName: requireText(input.materialName, `第 ${index + 1} 行物料名称必填`),
        unit: requireText(input.unit, `第 ${index + 1} 行单位必填`),
        quantity,
        unitWeight,
        unitVolume,
        packageCount,
        weight: round4(input.weight !== undefined ? Number(input.weight) : quantity * unitWeight),
        volume: round4(input.volume !== undefined ? Number(input.volume) : quantity * unitVolume),
        goodsNote: input.goodsNote || '',
        tempRequired: Boolean(input.tempRequired),
        isSplitOut: false
      }
    })
    const customer = customerOf(body.customerId)
    const order = {
      id,
      orderNo: nextNo('TMS'),
      sourceType: body.sourceType,
      sourceRef: body.sourceRef || '',
      legalEntityId: 'le_sh',
      regionId: 'rg_east',
      siteId: body.siteId,
      customerId: body.customerId,
      customerName: customer?.name || body.customerName || body.customerId,
      contractId: body.contractId || '',
      customerContactName: body.customerContactName || customer?.contactName || '',
      customerContactPhone: body.customerContactPhone || customer?.contactPhone || '',
      origin: clone(body.origin),
      destination: clone(body.destination),
      requiredPickupAt: body.requiredPickupAt,
      requiredDeliveryAt: body.requiredDeliveryAt,
      isTimeoutAccepted: Boolean(body.isTimeoutAccepted),
      isTempControlled: Boolean(body.isTempControlled),
      tempMinC: body.isTempControlled ? Number(body.tempMinC) : null,
      tempMaxC: body.isTempControlled ? Number(body.tempMaxC) : null,
      freightMode: body.freightMode,
      freightRuleId: body.freightRuleId || '',
      carrierId: body.carrierId || '',
      carrierName: body.carrierId ? carrierOf(body.carrierId)?.name || '' : '',
      laneId: '',
      podRequired: body.podRequired !== false,
      totalQuantity: 0,
      totalWeight: 0,
      totalVolume: 0,
      packageCount: 0,
      chargeableWeight: 0,
      freightEstimateAmount: null,
      planId: '',
      planNo: '',
      shipmentId: '',
      shipmentNo: '',
      parentOrderId: '',
      status: 'DRAFT',
      statusLabel: '',
      submittedAt: '',
      confirmedAt: '',
      dispatchedAt: '',
      deliveredAt: '',
      receiver: '',
      cancelledAt: '',
      cancelReason: '',
      remark: body.remark || '',
      version: 1,
      createdAt: nowText(),
      updatedAt: nowText()
    }
    state.orders.unshift(order)
    state.orderLines[id] = lines
    recalcOrder(order)
    return orderDetail(order)
  }

  function assertVersion(entity, version) {
    if (version !== undefined && version !== null && Number(version) !== Number(entity.version)) {
      throw fail(409, 'FL230203', '数据已被其他用户更新，请刷新后重试')
    }
  }

  function submitOrder(id, body = {}) {
    const order = findOrFail(state.orders, id, '运输订单不存在')
    assertVersion(order, body.version)
    if (order.status !== 'DRAFT') {
      throw fail(409, 'FL230102', '仅草稿订单可提交')
    }
    order.status = 'SUBMITTED'
    order.submittedAt = nowText()
    order.updatedAt = order.submittedAt
    order.version += 1
    return orderDetail(order)
  }

  function confirmOrder(id, body = {}) {
    const order = findOrFail(state.orders, id, '运输订单不存在')
    assertVersion(order, body.version)
    if (!['DRAFT', 'SUBMITTED'].includes(order.status)) {
      throw fail(409, 'FL230102', '当前状态不可确认')
    }
    const carrierId = requireText(body.carrierId, '确认必须选择承运商')
    const laneId = requireText(body.laneId, '确认必须选择线路')
    const planDate = requireText(body.planDate, '确认必须填写计划日期')
    const carrier = findOrFail(state.meta.carriers, carrierId, '承运商不存在')
    const lane = findOrFail(state.meta.lanes, laneId, '线路不存在')
    if (lane.carrierId !== carrier.id) {
      throw fail(422, 'FL230603', '所选线路不属于该承运商')
    }
    sequences.plan += 1
    sequences.shipment += 1
    const planId = `plan_${String(sequences.plan).padStart(2, '0')}`
    const planNo = nextNo('PL')
    const plan = {
      id: planId,
      planNo,
      carrierId: carrier.id,
      carrierName: carrier.name,
      laneId: lane.id,
      planDate,
      expectedArrival: body.expectedArrival || planDate,
      status: 'PLANNED',
      totalWeight: order.totalWeight,
      totalVolume: order.totalVolume,
      vehicleCapacity: body.vehicleCapacity || null
    }
    state.plans.unshift(plan)
    const shipmentId = `sp_${String(sequences.shipment).padStart(2, '0')}`
    const shipmentNo = nextNo('SHP')
    const shipment = {
      id: shipmentId,
      shipmentNo,
      planId,
      planNo,
      carrierId: carrier.id,
      carrierName: carrier.name,
      laneId: lane.id,
      laneCode: lane.laneCode,
      originName: order.origin.address,
      destinationName: order.destination.address,
      transportMode: 'TRUCK',
      status: 'PLANNED',
      shipDate: planDate,
      expectedArrival: body.expectedArrival || planDate,
      departedAt: null,
      deliveredAt: null,
      receiver: '',
      driver: '',
      vehicleNo: '',
      totalQuantity: order.totalQuantity,
      totalWeight: order.totalWeight,
      totalVolume: order.totalVolume,
      freightAmount: 0,
      deductibleAmount: 0,
      payableAmount: 0,
      settlementId: '',
      settled: false
    }
    state.shipments.unshift(shipment)
    order.carrierId = carrier.id
    order.carrierName = carrier.name
    order.laneId = lane.id
    order.planId = planId
    order.planNo = planNo
    order.shipmentId = shipmentId
    order.shipmentNo = shipmentNo
    order.status = 'CONFIRMED'
    order.confirmedAt = nowText()
    order.updatedAt = order.confirmedAt
    order.version += 1
    return orderDetail(order)
  }

  function cancelOrder(id, body = {}) {
    const order = findOrFail(state.orders, id, '运输订单不存在')
    assertVersion(order, body.version)
    const reason = requireText(body.reason, '取消原因必填')
    if (!['DRAFT', 'SUBMITTED', 'CONFIRMED'].includes(order.status)) {
      throw fail(409, 'FL230102', '已派车及之后的订单不可取消')
    }
    if (body.cancelPlan !== false && order.planId) {
      const plan = state.plans.find(item => item.id === order.planId)
      if (plan) {
        plan.status = 'CANCELLED'
      }
      const shipment = state.shipments.find(item => item.id === order.shipmentId)
      if (shipment) {
        shipment.status = 'CANCELLED'
      }
    }
    order.status = 'CANCELLED'
    order.cancelledAt = nowText()
    order.cancelReason = reason
    order.updatedAt = order.cancelledAt
    order.version += 1
    return orderDetail(order)
  }

  function splitOrder(id, body = {}) {
    const order = findOrFail(state.orders, id, '运输订单不存在')
    assertVersion(order, body.version)
    if (!['DRAFT', 'SUBMITTED', 'CONFIRMED'].includes(order.status)) {
      throw fail(409, 'FL230102', '当前状态不可拆单')
    }
    const lineIds = Array.isArray(body.lineIds) ? body.lineIds : []
    if (!lineIds.length) {
      throw fail(400, 'FL230101', '请选择需要拆出的明细')
    }
    const reason = requireText(body.splitReason, '拆单原因必填')
    const sourceLines = orderLines(order.id)
    const selected = sourceLines.filter(item => lineIds.includes(item.id))
    if (!selected.length) {
      throw fail(404, 'FL230105', '拆单明细不存在')
    }
    sequences.order += 1
    const childId = nextId('tms')
    const childLines = selected.map((item, index) => ({
      ...clone(item),
      id: nextId('line'),
      orderId: childId,
      lineNo: index + 1,
      isSplitOut: false
    }))
    const child = {
      ...clone(order),
      id: childId,
      orderNo: nextNo('TMS'),
      parentOrderId: order.id,
      planId: '',
      planNo: '',
      shipmentId: '',
      shipmentNo: '',
      carrierId: '',
      carrierName: '',
      laneId: '',
      status: 'DRAFT',
      statusLabel: '',
      submittedAt: '',
      confirmedAt: '',
      dispatchedAt: '',
      deliveredAt: '',
      receiver: '',
      cancelledAt: '',
      cancelReason: '',
      remark: `拆单自 ${order.orderNo}：${reason}`,
      version: 1,
      createdAt: nowText(),
      updatedAt: nowText()
    }
    selected.forEach(item => {
      item.isSplitOut = true
    })
    state.orders.unshift(child)
    state.orderLines[childId] = childLines
    recalcOrder(child)
    recalcOrder(order)
    order.updatedAt = nowText()
    order.version += 1
    return orderDetail(order)
  }

  function resyncOrder(id) {
    const order = findOrFail(state.orders, id, '运输订单不存在')
    const shipment = shipmentOf(order.shipmentId)
    if (!shipment) {
      throw fail(422, 'FL230602', '订单尚未关联 SCM 运单')
    }
    order.shipmentNo = shipment.shipmentNo
    order.carrierId = shipment.carrierId
    order.carrierName = shipment.carrierName
    if (shipment.status === 'DELIVERED' && order.status !== 'CLOSED') {
      order.status = 'DELIVERED'
      order.deliveredAt = shipment.deliveredAt || order.deliveredAt
      order.receiver = shipment.receiver || order.receiver
    }
    order.updatedAt = nowText()
    order.version += 1
    return orderDetail(order)
  }

  // ---------------------------------------------------------------- 调度

  function dispatchDetail(dispatch) {
    return {
      dispatch: clone(dispatch.base),
      lines: clone(dispatch.lines),
      route: clone(dispatch.route),
      segments: clone(dispatch.segments),
      shipments: clone(dispatch.shipments),
      reassignLog: clone(dispatch.reassignLog)
    }
  }

  function listDispatches(query = {}) {
    let items = state.dispatches.map(item => item.base)
    if (query.dispatchDate) {
      items = items.filter(item => item.dispatchDate === query.dispatchDate)
    }
    if (query.siteId) {
      items = items.filter(item => item.siteId === query.siteId)
    }
    if (query.vehicleId) {
      items = items.filter(item => item.vehicleId === query.vehicleId)
    }
    if (query.driverId) {
      items = items.filter(item => item.driverId === query.driverId)
    }
    if (query.status) {
      items = items.filter(item => item.status === query.status)
    }
    items.sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)))
    return paginate(items, query)
  }

  function buildRouteStops(order, startSeq) {
    const stops = []
    stops.push({
      id: nextId('stop'),
      seq: startSeq,
      stopType: 'PICKUP',
      orderId: order.id,
      address: order.origin.address,
      city: order.origin.city,
      lat: order.origin.lat,
      lng: order.origin.lng,
      plannedArriveAt: order.requiredPickupAt,
      plannedLeaveAt: order.requiredPickupAt,
      actualArriveAt: null,
      actualLeaveAt: null
    })
    stops.push({
      id: nextId('stop'),
      seq: startSeq + 1,
      stopType: 'DELIVERY',
      orderId: order.id,
      address: order.destination.address,
      city: order.destination.city,
      lat: order.destination.lat,
      lng: order.destination.lng,
      plannedArriveAt: order.requiredDeliveryAt,
      plannedLeaveAt: order.requiredDeliveryAt,
      actualArriveAt: null,
      actualLeaveAt: null
    })
    return stops
  }

  function createDispatch(body = {}) {
    const orderIds = Array.isArray(body.orderIds) ? body.orderIds : []
    if (!orderIds.length) {
      throw fail(400, 'FL230111', '请选择需要派车的订单')
    }
    if (orderIds.length > 20) {
      throw fail(400, 'FL230111', '单次最多 20 个订单')
    }
    const dispatchDate = requireText(body.dispatchDate, '派车日期必填')
    requireText(body.windowStart, '运输开始时间必填')
    requireText(body.windowEnd, '运输结束时间必填')
    const orders = orderIds.map(id => {
      const order = findOrFail(state.orders, id, `订单 ${id} 不存在`, 'FL230115')
      if (order.status !== 'CONFIRMED') {
        throw fail(409, 'FL230112', `订单 ${order.orderNo} 未确认，不能进入派车`)
      }
      return order
    })
    sequences.dispatch += 1
    const id = `dsp_${String(sequences.dispatch).padStart(2, '0')}`
    const stops = []
    orders.forEach((order, index) => {
      stops.push(...buildRouteStops(order, index * 2 + 1))
    })
    const lines = orders.map((order, index) => ({
      id: nextId('dl'),
      orderId: order.id,
      orderNo: order.orderNo,
      lineNo: index + 1,
      planId: order.planId,
      shipmentId: order.shipmentId,
      shipmentNo: order.shipmentNo,
      pickupSeq: index * 2 + 1,
      deliverySeq: index * 2 + 2,
      weight: order.totalWeight,
      volume: order.totalVolume,
      packageCount: order.packageCount,
      status: 'PENDING'
    }))
    const totalDistance = stops.length > 1
      ? round2(orders.reduce((sum, order) => {
          const lane = laneOf(order.laneId)
          return sum + Number(lane?.distanceKm || 0)
        }, 0))
      : 0
    const totalWeight = round4(orders.reduce((sum, order) => sum + order.totalWeight, 0))
    const totalVolume = round4(orders.reduce((sum, order) => sum + order.totalVolume, 0))
    const base = {
      id,
      dispatchNo: nextNo('DSP', dispatchDate),
      legalEntityId: 'le_sh',
      regionId: 'rg_east',
      siteId: body.siteId || orders[0].siteId,
      fleetId: 'fleet_self',
      dispatchDate,
      routeMode: body.routeMode || (orders.length > 1 ? 'MULTI_STOP' : 'SINGLE'),
      vehicleId: body.vehicleId || '',
      vehicleNo: body.vehicleId ? vehicleOf(body.vehicleId)?.vehicleNo || '' : '',
      driverId: body.driverId || '',
      driverName: body.driverId ? driverOf(body.driverId)?.name || '' : '',
      driverShiftId: '',
      carrierId: body.carrierId || orders[0].carrierId || '',
      isOutsourced: Boolean(body.isOutsourced || carrierOf(orders[0].carrierId)),
      windowStart: body.windowStart,
      windowEnd: body.windowEnd,
      plannedDistanceKm: totalDistance,
      actualDistanceKm: null,
      plannedMinutes: Math.round(totalDistance / 60 * 60),
      drivingMinutes: null,
      idleMinutes: null,
      waitingMinutes: null,
      loadWeight: totalWeight,
      loadVolume: totalVolume,
      loadRate: body.vehicleId
        ? Math.round(totalWeight / Math.max(1, vehicleOf(body.vehicleId)?.ratedWeightKg || 1) * 100)
        : 0,
      tripStartedAt: null,
      tripCompletedAt: null,
      startOdometerKm: null,
      endOdometerKm: null,
      status: 'DRAFT',
      statusLabel: '',
      reassignCount: 0,
      overrideBy: '',
      overrideReason: '',
      cancelledAt: '',
      cancelReason: '',
      remark: body.remark || '',
      version: 1,
      createdAt: nowText(),
      updatedAt: nowText()
    }
    const dispatch = {
      base,
      lines,
      route: {
        id: nextId('route'),
        dispatchId: id,
        routeMode: base.routeMode,
        totalDistanceKm: totalDistance,
        totalDurationMin: base.plannedMinutes,
        optimizeStrategy: body.vehicleId ? 'MANUAL' : 'GREEDY_SCORE',
        optimizeScore: null,
        thresholdDeviationKm: 3,
        stops
      },
      segments: [{
        id: nextId('seg'),
        dispatchId: id,
        seq: 1,
        segmentType: 'LINEHAUL',
        transportMode: 'TRUCK',
        carrierId: base.carrierId,
        vehicleId: '',
        driverId: '',
        fromStopSeq: stops[0]?.seq || 1,
        toStopSeq: stops[stops.length - 1]?.seq || 2,
        distanceKm: totalDistance,
        status: 'PLANNED'
      }],
      shipments: orders.map(order => ({
        orderId: order.id,
        shipmentId: order.shipmentId,
        shipmentNo: order.shipmentNo,
        status: 'PLANNED',
        assignmentSynced: false
      })),
      reassignLog: []
    }
    state.dispatches.unshift(dispatch)
    orders.forEach(order => {
      order.status = 'DISPATCHED'
      order.dispatchedAt = nowText()
      order.updatedAt = order.dispatchedAt
      order.version += 1
    })
    return dispatchDetail(dispatch)
  }

  function syncShipmentAssignment(dispatch) {
    dispatch.shipments.forEach(item => {
      const shipment = shipmentOf(item.shipmentId)
      if (shipment) {
        shipment.driver = dispatch.base.driverName
        shipment.vehicleNo = dispatch.base.vehicleNo
        item.assignmentSynced = true
        item.status = shipment.status
      }
    })
  }

  function assignDispatch(id, body = {}) {
    const dispatch = findDispatchOrFail(id)
    const base = dispatch.base
    assertVersion(base, body.version)
    if (!['DRAFT', 'ASSIGNED'].includes(base.status)) {
      throw fail(409, 'FL230113', '当前状态不可派车')
    }
    const vehicleId = requireText(body.vehicleId, '请选择车辆')
    const driverId = requireText(body.driverId, '请选择司机')
    const vehicle = findOrFail(state.meta.vehicles, vehicleId, '车辆不存在')
    const driver = findOrFail(state.meta.drivers, driverId, '司机不存在')
    if (['RETIRED', 'MAINTENANCE'].includes(vehicle.status)) {
      throw fail(422, 'FL230614', '车辆维保或停用，不可派车')
    }
    const orders = dispatch.lines.map(item => orderOf(item.orderId)).filter(Boolean)
    if (orders.some(order => order.isTempControlled) && !vehicle.isRefrigerated) {
      throw fail(422, 'FL230614', '温控订单必须使用冷藏车')
    }
    if (body.driverShiftId) {
      const shift = state.meta.shifts.find(item => item.id === body.driverShiftId)
      if (!shift) {
        throw fail(422, 'FL230614', '司机班次不存在')
      }
    }
    base.vehicleId = vehicle.id
    base.vehicleNo = vehicle.vehicleNo
    base.driverId = driver.id
    base.driverName = driver.name
    base.driverShiftId = body.driverShiftId || base.driverShiftId || ''
    base.windowStart = body.windowStart || base.windowStart
    base.windowEnd = body.windowEnd || base.windowEnd
    base.status = 'ASSIGNED'
    base.updatedAt = nowText()
    base.version += 1
    base.overrideBy = body.override ? operator : base.overrideBy
    base.overrideReason = body.overrideReason || base.overrideReason
    const segment = dispatch.segments[0]
    if (segment) {
      segment.vehicleId = vehicle.id
      segment.driverId = driver.id
      segment.carrierId = vehicle.carrierId || segment.carrierId
    }
    vehicle.status = 'IN_USE'
    syncShipmentAssignment(dispatch)
    return dispatchDetail(dispatch)
  }

  function reassignDispatch(id, body = {}) {
    const dispatch = findDispatchOrFail(id)
    const base = dispatch.base
    assertVersion(base, body.version)
    if (!['DRAFT', 'ASSIGNED', 'IN_PROGRESS'].includes(base.status)) {
      throw fail(409, 'FL230113', '当前状态不可改派')
    }
    const reason = requireText(body.reason, '改派原因必填')
    const newVehicle = body.newVehicleId
      ? findOrFail(state.meta.vehicles, body.newVehicleId, '新车辆不存在')
      : state.meta.vehicles.find(item => item.id === base.vehicleId)
    const newDriver = body.newDriverId
      ? findOrFail(state.meta.drivers, body.newDriverId, '新司机不存在')
      : state.meta.drivers.find(item => item.id === base.driverId)
    if (!newVehicle || !newDriver) {
      throw fail(422, 'FL230614', '改派必须指定新车辆与新司机')
    }
    if (['RETIRED', 'MAINTENANCE'].includes(newVehicle.status)) {
      throw fail(422, 'FL230614', '新车辆维保或停用，不可改派')
    }
    const orders = dispatch.lines.map(item => orderOf(item.orderId)).filter(Boolean)
    if (orders.some(order => order.isTempControlled) && !newVehicle.isRefrigerated) {
      throw fail(422, 'FL230614', '温控订单必须使用冷藏车')
    }
    dispatch.reassignLog.unshift({
      at: nowText(),
      fromVehicleNo: base.vehicleNo,
      toVehicleNo: newVehicle.vehicleNo,
      fromDriverName: base.driverName,
      toDriverName: newDriver.name,
      reason,
      operator
    })
    const oldVehicle = state.meta.vehicles.find(item => item.id === base.vehicleId)
    if (oldVehicle && oldVehicle.id !== newVehicle.id) {
      oldVehicle.status = 'AVAILABLE'
    }
    base.vehicleId = newVehicle.id
    base.vehicleNo = newVehicle.vehicleNo
    base.driverId = newDriver.id
    base.driverName = newDriver.name
    base.driverShiftId = body.newDriverShiftId || base.driverShiftId
    base.reassignCount += 1
    base.status = base.status === 'DRAFT' ? 'ASSIGNED' : base.status
    base.updatedAt = nowText()
    base.version += 1
    newVehicle.status = 'IN_USE'
    const segment = dispatch.segments[0]
    if (segment) {
      segment.vehicleId = newVehicle.id
      segment.driverId = newDriver.id
    }
    syncShipmentAssignment(dispatch)
    return dispatchDetail(dispatch)
  }

  function startDispatch(id, body = {}) {
    const dispatch = findDispatchOrFail(id)
    const base = dispatch.base
    assertVersion(base, body.version)
    if (base.status !== 'ASSIGNED') {
      throw fail(409, 'FL230116', '仅已派车状态可出车')
    }
    base.status = 'IN_PROGRESS'
    base.tripStartedAt = body.startedAt || nowText()
    base.startOdometerKm = body.startOdometerKm !== undefined ? Number(body.startOdometerKm) : null
    base.updatedAt = base.tripStartedAt
    base.version += 1
    dispatch.lines.forEach(item => {
      item.status = 'LOADED'
      const order = orderOf(item.orderId)
      if (order) {
        order.status = 'IN_TRANSIT'
        order.updatedAt = base.tripStartedAt
      }
      const shipment = shipmentOf(item.shipmentId)
      if (shipment) {
        shipment.status = 'DEPARTED'
        shipment.departedAt = base.tripStartedAt
        item.status = 'LOADED'
        item.shipmentStatus = shipment.status
      }
    })
    const segment = dispatch.segments[0]
    if (segment) {
      segment.status = 'IN_PROGRESS'
    }
    const pickup = dispatch.route.stops[0]
    if (pickup) {
      pickup.actualLeaveAt = base.tripStartedAt
    }
    return dispatchDetail(dispatch)
  }

  function completeDispatch(id, body = {}) {
    const dispatch = findDispatchOrFail(id)
    const base = dispatch.base
    assertVersion(base, body.version)
    if (base.status !== 'IN_PROGRESS') {
      throw fail(409, 'FL230117', '仅运输中派车单可完结')
    }
    const endOdometer = Number(body.endOdometerKm)
    if (!Number.isFinite(endOdometer)) {
      throw fail(400, 'FL230118', '回场里程必填')
    }
    base.status = 'COMPLETED'
    base.tripCompletedAt = body.completedAt || nowText()
    base.endOdometerKm = endOdometer
    base.actualDistanceKm = base.startOdometerKm !== null
      ? round2(Math.max(0, endOdometer - Number(base.startOdometerKm)))
      : round2(base.plannedDistanceKm)
    base.drivingMinutes = Math.max(1, Math.round(base.actualDistanceKm / 65 * 60))
    base.idleMinutes = Math.max(1, Math.round(base.drivingMinutes * 0.12))
    base.waitingMinutes = body.waitingMinutes !== undefined ? Number(body.waitingMinutes) : 0
    base.updatedAt = base.tripCompletedAt
    base.version += 1
    dispatch.lines.forEach(item => {
      item.status = 'DELIVERED'
      const order = orderOf(item.orderId)
      if (order) {
        order.status = 'DELIVERED'
        order.deliveredAt = base.tripCompletedAt
        order.receiver = order.receiver || '收货人'
        order.updatedAt = base.tripCompletedAt
      }
      const shipment = shipmentOf(item.shipmentId)
      if (shipment) {
        shipment.status = 'DELIVERED'
        shipment.deliveredAt = base.tripCompletedAt
        shipment.receiver = shipment.receiver || '收货人'
        item.status = 'DELIVERED'
      }
    })
    const segment = dispatch.segments[0]
    if (segment) {
      segment.status = 'DONE'
    }
    const drop = dispatch.route.stops[dispatch.route.stops.length - 1]
    if (drop) {
      drop.actualArriveAt = base.tripCompletedAt
      drop.actualLeaveAt = base.tripCompletedAt
    }
    const vehicle = state.meta.vehicles.find(item => item.id === base.vehicleId)
    if (vehicle) {
      vehicle.status = 'AVAILABLE'
    }
    return dispatchDetail(dispatch)
  }

  function adjustDispatch(id, body = {}) {
    const dispatch = findDispatchOrFail(id)
    const base = dispatch.base
    assertVersion(base, body.version)
    const reason = requireText(body.reason, '调整原因必填')
    if (body.actualDistanceKm !== undefined) {
      base.actualDistanceKm = round2(body.actualDistanceKm)
    }
    if (body.drivingMinutes !== undefined) {
      base.drivingMinutes = Number(body.drivingMinutes)
    }
    if (body.waitingMinutes !== undefined) {
      base.waitingMinutes = Number(body.waitingMinutes)
    }
    base.overrideBy = operator
    base.overrideReason = reason
    base.updatedAt = nowText()
    base.version += 1
    return dispatchDetail(dispatch)
  }

  function cancelDispatch(id, body = {}) {
    const dispatch = findDispatchOrFail(id)
    const base = dispatch.base
    assertVersion(base, body.version)
    if (!['DRAFT', 'ASSIGNED'].includes(base.status)) {
      throw fail(409, 'FL230113', '运输中及之后状态不可取消派车')
    }
    const reason = requireText(body.reason, '取消原因必填')
    base.status = 'CANCELLED'
    base.cancelledAt = nowText()
    base.cancelReason = reason
    base.updatedAt = base.cancelledAt
    base.version += 1
    dispatch.lines.forEach(item => {
      const order = orderOf(item.orderId)
      if (order && order.status === 'DISPATCHED') {
        order.status = 'CONFIRMED'
        order.dispatchedAt = ''
        order.updatedAt = base.cancelledAt
      }
      const shipment = shipmentOf(item.shipmentId)
      if (shipment) {
        shipment.driver = ''
        shipment.vehicleNo = ''
      }
    })
    const vehicle = state.meta.vehicles.find(item => item.id === base.vehicleId)
    if (vehicle) {
      vehicle.status = 'AVAILABLE'
    }
    return dispatchDetail(dispatch)
  }

  function optimizeRoutes(body = {}) {
    const orderIds = Array.isArray(body.orderIds) ? body.orderIds : []
    if (!orderIds.length) {
      throw fail(400, 'FL230111', '请选择需要优化的订单')
    }
    const orders = orderIds.map(id => findOrFail(state.orders, id, `订单 ${id} 不存在`, 'FL230115'))
    const totalWeight = round4(orders.reduce((sum, order) => sum + order.totalWeight, 0))
    const totalVolume = round4(orders.reduce((sum, order) => sum + order.totalVolume, 0))
    const needCold = orders.some(order => order.isTempControlled)
    const candidates = []
    const rejected = []
    state.meta.vehicles.forEach(vehicle => {
      if (['RETIRED', 'MAINTENANCE'].includes(vehicle.status)) {
        rejected.push({
          vehicleId: vehicle.id,
          vehicleNo: vehicle.vehicleNo,
          reasonCode: 'VEHICLE_UNAVAILABLE',
          reason: vehicle.status === 'MAINTENANCE' ? '车辆维保中' : '车辆已停用'
        })
        return
      }
      if (needCold && !vehicle.isRefrigerated) {
        rejected.push({
          vehicleId: vehicle.id,
          vehicleNo: vehicle.vehicleNo,
          reasonCode: 'REFRIGERATION_REQUIRED',
          reason: '温控订单需冷藏车'
        })
        return
      }
      const capacityRate = Math.max(
        totalWeight / Math.max(1, vehicle.ratedWeightKg),
        totalVolume / Math.max(1, vehicle.ratedVolumeM3)
      )
      if (capacityRate > 1) {
        rejected.push({
          vehicleId: vehicle.id,
          vehicleNo: vehicle.vehicleNo,
          reasonCode: 'CAPACITY_EXCEEDED',
          reason: `载重/容积不足（需要 ${Math.round(capacityRate * 100)}%）`
        })
        return
      }
      const shift = state.meta.shifts.find(item =>
        item.vehicleId === vehicle.id && ['PLANNED', 'ACTIVE'].includes(item.status))
      const driver = shift ? driverOf(shift.driverId) : state.meta.drivers.find(item => item.siteId === vehicle.siteId)
      if (!driver) {
        rejected.push({
          vehicleId: vehicle.id,
          vehicleNo: vehicle.vehicleNo,
          reasonCode: 'DRIVER_UNAVAILABLE',
          reason: '无可用司机班次'
        })
        return
      }
      const laneDistance = orders.reduce((sum, order) => sum + Number(laneOf(order.laneId)?.distanceKm || 0), 0)
      const distance = Math.max(20, laneDistance)
      const loadRate = Math.round(capacityRate * 100)
      const score = Math.round(Math.max(0, 100
        - Math.abs(78 - loadRate) * 0.45
        - distance * 0.02
        + (vehicle.ownerType === 'SELF' ? 8 : 0)
        + (vehicle.isRefrigerated === needCold ? 5 : 0)))
      candidates.push({
        vehicleId: vehicle.id,
        vehicleNo: vehicle.vehicleNo,
        vehicleType: vehicle.vehicleType,
        driverId: driver.id,
        driverName: driver.name,
        driverShiftId: shift?.id || null,
        score,
        plannedDistanceKm: round2(distance),
        plannedMinutes: Math.round(distance / 60 * 60),
        estimatedCost: round2(distance * 3.6 + totalWeight * 0.08),
        loadRate,
        warnings: [
          ...(vehicle.status === 'IN_USE' ? ['VEHICLE_CURRENTLY_IN_USE'] : []),
          ...(loadRate > 88 ? ['HIGH_LOAD_RATE'] : [])
        ],
        stopSequence: orders.flatMap((order, index) => [
          { seq: index * 2 + 1, stopType: 'PICKUP', orderId: order.id, city: order.origin.city },
          { seq: index * 2 + 2, stopType: 'DELIVERY', orderId: order.id, city: order.destination.city }
        ])
      })
    })
    candidates.sort((a, b) => b.score - a.score)
    const max = Math.min(10, Number(body.maxCandidates) || 3)
    return {
      candidates: candidates.slice(0, max),
      rejected,
      cacheTtlSeconds: 300
    }
  }

  function listVehicles(query = {}) {
    let items = state.meta.vehicles.slice()
    if (query.keyword) {
      items = items.filter(item => includesKeyword(query.keyword, [item.vehicleNo, item.deviceId, item.vehicleType]))
    }
    if (query.siteId) {
      items = items.filter(item => item.siteId === query.siteId)
    }
    if (query.status) {
      items = items.filter(item => item.status === query.status)
    }
    return clone(items)
  }

  function createVehicle(body = {}) {
    requireText(body.vehicleNo, '车牌号必填')
    requireText(body.vehicleType, '车型必填')
    requireText(body.siteId, '所属网点必填')
    if (!(Number(body.ratedWeightKg) > 0) || !(Number(body.ratedVolumeM3) > 0)) {
      throw fail(400, 'FL230101', '额定载重与容积必须大于 0')
    }
    const vehicle = {
      id: nextId('veh'),
      vehicleNo: body.vehicleNo,
      assetId: body.assetId || '',
      vehicleType: body.vehicleType,
      isRefrigerated: Boolean(body.isRefrigerated),
      tempMinC: body.isRefrigerated ? Number(body.tempMinC) : null,
      tempMaxC: body.isRefrigerated ? Number(body.tempMaxC) : null,
      ratedWeightKg: Number(body.ratedWeightKg),
      ratedVolumeM3: Number(body.ratedVolumeM3),
      maxLoadRate: Number(body.maxLoadRate) || 95,
      ownerType: body.ownerType || 'SELF',
      carrierId: body.carrierId || '',
      deviceId: body.deviceId || '',
      siteId: body.siteId,
      status: body.status || 'AVAILABLE',
      nextMaintenanceAt: body.nextMaintenanceAt || null,
      version: 1,
      createdAt: nowText(),
      updatedAt: nowText()
    }
    state.meta.vehicles.push(vehicle)
    return clone(vehicle)
  }

  function updateVehicle(id, body = {}) {
    const vehicle = findOrFail(state.meta.vehicles, id, '车辆不存在')
    assertVersion(vehicle, body.version)
    Object.assign(vehicle, {
      ...body,
      id: vehicle.id,
      version: vehicle.version + 1,
      updatedAt: nowText()
    })
    return clone(vehicle)
  }

  function listShifts(query = {}) {
    let items = state.meta.shifts.slice()
    if (query.driverId) {
      items = items.filter(item => item.driverId === query.driverId)
    }
    if (query.shiftDate) {
      items = items.filter(item => item.shiftDate === query.shiftDate)
    }
    return clone(items)
  }

  function createShift(body = {}) {
    requireText(body.driverId, '司机必填')
    requireText(body.shiftDate, '班次日期必填')
    requireText(body.startAt, '开始时间必填')
    requireText(body.endAt, '结束时间必填')
    const driver = findOrFail(state.meta.drivers, body.driverId, '司机不存在')
    const shift = {
      id: nextId('shift'),
      driverId: driver.id,
      driverName: driver.name,
      shiftDate: body.shiftDate,
      startAt: body.startAt,
      endAt: body.endAt,
      shiftType: body.shiftType || 'DAY',
      vehicleId: body.vehicleId || '',
      driverLicenseType: driver.licenseType,
      qualificationValidTo: driver.qualificationValidTo,
      maxDrivingMinutes: Number(body.maxDrivingMinutes) || 480,
      maxContinuousMinutes: Number(body.maxContinuousMinutes) || 240,
      status: 'PLANNED',
      version: 1
    }
    state.meta.shifts.push(shift)
    return clone(shift)
  }

  function closeShift(id, body = {}) {
    const shift = findOrFail(state.meta.shifts, id, '司机班次不存在')
    assertVersion(shift, body.version)
    shift.status = 'CLOSED'
    shift.version += 1
    return clone(shift)
  }

  // ---------------------------------------------------------------- 轨迹与温控

  function trackOf(shipmentId) {
    const shipment = findOrFail(state.shipments, shipmentId, 'SCM 运单不存在')
    const track = state.tracks[shipmentId]
    if (!track) {
      return {
        shipmentId: shipment.id,
        shipmentNo: shipment.shipmentNo,
        vehicleNo: shipment.vehicleNo,
        driverName: shipment.driver,
        nodes: [],
        points: [],
        summary: {
          distanceKm: 0, durationMinutes: 0, maxSpeedKph: null, stopCount: 0,
          stopMinutes: 0, gpsLostWindows: [], excursionCount: 0
        },
        truncated: false,
        detailUrl: ''
      }
    }
    return {
      ...clone(track),
      vehicleNo: shipment.vehicleNo || track.vehicleNo,
      driverName: shipment.driver || track.driverName
    }
  }

  function temperatureOf(shipmentId) {
    const shipment = findOrFail(state.shipments, shipmentId, 'SCM 运单不存在')
    const order = findOrderByShipment(shipmentId)
    const vehicle = state.meta.vehicles.find(item => item.vehicleNo === shipment.vehicleNo)
    const tempMin = order?.tempMinC ?? vehicle?.tempMinC ?? null
    const tempMax = order?.tempMaxC ?? vehicle?.tempMaxC ?? null
    const track = state.tracks[shipmentId]
    const rawPoints = (track?.points || []).filter(point =>
      point.temperatureC !== null && point.temperatureC !== undefined)
    if (!rawPoints.length || tempMin === null || tempMax === null) {
      return {
        shipmentId,
        shipmentNo: shipment.shipmentNo,
        tempMinC: tempMin ?? 0,
        tempMaxC: tempMax ?? 0,
        minC: null,
        maxC: null,
        avgC: null,
        excursionCount: 0,
        excursionWindows: [],
        points: [],
        hasSensorData: rawPoints.length > 0
      }
    }
    const points = rawPoints.map(point => ({
      eventTime: point.eventTime,
      temperatureC: point.temperatureC,
      humidityPct: null,
      isExcursion: point.temperatureC < tempMin || point.temperatureC > tempMax,
      isSampled: false
    }))
    const values = points.map(point => Number(point.temperatureC))
    const excursionWindows = []
    let open = null
    points.forEach(point => {
      if (point.isExcursion) {
        if (!open) {
          open = {
            startedAt: point.eventTime,
            endedAt: null,
            minC: point.temperatureC,
            maxC: point.temperatureC,
            durationMinutes: 0
          }
        } else {
          open.minC = Math.min(open.minC, point.temperatureC)
          open.maxC = Math.max(open.maxC, point.temperatureC)
        }
      } else if (open) {
        open.endedAt = point.eventTime
        open.durationMinutes = Math.max(1, Math.round(
          (new Date(open.endedAt).getTime() - new Date(open.startedAt).getTime()) / 60000))
        excursionWindows.push(open)
        open = null
      }
    })
    if (open) {
      open.durationMinutes = Math.max(1, Math.round(
        (new Date(points[points.length - 1].eventTime).getTime() - new Date(open.startedAt).getTime()) / 60000))
      excursionWindows.push(open)
    }
    return {
      shipmentId,
      shipmentNo: shipment.shipmentNo,
      tempMinC: tempMin,
      tempMaxC: tempMax,
      minC: round2(Math.min(...values)),
      maxC: round2(Math.max(...values)),
      avgC: round2(values.reduce((sum, value) => sum + value, 0) / values.length),
      excursionCount: excursionWindows.length,
      excursionWindows,
      points,
      hasSensorData: true
    }
  }

  function exportTemperatures(shipmentId) {
    const curve = temperatureOf(shipmentId)
    const rows = ['事件时间,温度(℃),是否越界']
    curve.points.forEach(point => {
      rows.push(`${point.eventTime},${point.temperatureC},${point.isExcursion ? '是' : '否'}`)
    })
    return rows.join('\n')
  }

  function listGeofences(query = {}) {
    let items = state.geofences.slice()
    if (query.siteId) {
      items = items.filter(item => item.siteId === query.siteId)
    }
    if (query.purpose) {
      items = items.filter(item => item.purpose === query.purpose)
    }
    if (query.status) {
      items = items.filter(item => item.status === query.status)
    }
    return clone(items)
  }

  function createGeofence(body = {}) {
    const code = requireText(body.code, '围栏编码必填')
    requireText(body.name, '围栏名称必填')
    requireText(body.siteId, '所属网点必填')
    if (!['CIRCLE', 'POLYGON'].includes(body.fenceType)) {
      throw fail(400, 'FL230101', '围栏类型必须为 CIRCLE 或 POLYGON')
    }
    if (state.geofences.some(item => item.code === code)) {
      throw fail(409, 'FL230203', '围栏编码已存在')
    }
    if (body.fenceType === 'CIRCLE') {
      if (body.centerLat === undefined || body.centerLng === undefined
        || !(Number(body.radiusM) > 0)) {
        throw fail(422, 'FL230601', '圆形围栏必须填写中心点与半径')
      }
    } else if (!Array.isArray(body.polygon) || body.polygon.length < 3) {
      throw fail(422, 'FL230601', '多边形围栏至少需要 3 个顶点')
    }
    sequences.geofence += 1
    const geofence = {
      id: `gf_${String(sequences.geofence).padStart(2, '0')}`,
      code,
      name: body.name,
      siteId: body.siteId,
      fenceType: body.fenceType,
      purpose: body.purpose,
      centerLat: body.centerLat !== undefined ? Number(body.centerLat) : null,
      centerLng: body.centerLng !== undefined ? Number(body.centerLng) : null,
      radiusM: body.radiusM !== undefined ? Number(body.radiusM) : null,
      polygon: body.polygon || [],
      priority: Number(body.priority) || 100,
      alertOnEnter: body.alertOnEnter !== false,
      alertOnExit: body.alertOnExit !== false,
      debounceMinutes: Number(body.debounceMinutes) || 5,
      status: body.status || 'ACTIVE',
      areaSqm: body.fenceType === 'CIRCLE'
        ? Math.round(Math.PI * Number(body.radiusM) * Number(body.radiusM))
        : null,
      version: 1,
      createdAt: nowText(),
      updatedAt: nowText()
    }
    state.geofences.push(geofence)
    return clone(geofence)
  }

  function updateGeofence(id, body = {}) {
    const geofence = findOrFail(state.geofences, id, '围栏不存在')
    assertVersion(geofence, body.version)
    Object.assign(geofence, {
      ...body,
      id: geofence.id,
      version: geofence.version + 1,
      updatedAt: nowText()
    })
    return clone(geofence)
  }

  function disableGeofence(id, body = {}) {
    const geofence = findOrFail(state.geofences, id, '围栏不存在')
    assertVersion(geofence, body.version)
    geofence.status = 'DISABLED'
    geofence.version += 1
    geofence.updatedAt = nowText()
    return clone(geofence)
  }

  function enrichAlert(alert) {
    const shipment = shipmentOf(alert.shipmentId)
    const dispatch = dispatchOf(alert.dispatchId)
    const geofence = state.geofences.find(item => item.id === alert.geofenceId)
    return {
      ...alert,
      shipmentNo: shipment?.shipmentNo || alert.shipmentNo || '',
      vehicleNo: shipment?.vehicleNo || dispatch?.base.vehicleNo || alert.vehicleNo || '',
      driverName: shipment?.driver || dispatch?.base.driverName || alert.driverName || '',
      geofenceName: geofence?.name || alert.geofenceName || ''
    }
  }

  function listAlerts(query = {}) {
    let items = state.alerts.map(enrichAlert)
    if (query.alertType) {
      items = items.filter(item => item.alertType === query.alertType)
    }
    if (query.status) {
      items = items.filter(item => item.status === query.status)
    }
    if (query.shipmentId) {
      items = items.filter(item => item.shipmentId === query.shipmentId)
    }
    items.sort((a, b) => String(b.occurredAt).localeCompare(String(a.occurredAt)))
    return paginate(items, query)
  }

  function alertAction(id, action, body = {}) {
    const alert = findOrFail(state.alerts, id, '告警不存在')
    assertVersion(alert, body.version)
    if (action === 'ack') {
      if (alert.status !== 'OPEN') {
        throw fail(409, 'FL230213', '仅待处理告警可响应')
      }
      alert.status = 'ACKED'
      alert.ackedBy = operator
      alert.ackedAt = nowText()
      alert.remark = body.note || body.remark || alert.remark
    } else if (action === 'close') {
      alert.status = 'CLOSED'
      alert.closedAt = nowText()
      alert.remark = body.note || body.remark || alert.remark
    } else {
      requireText(body.exceptionType, '升级必须选择异常类型')
      requireText(body.description, '升级必须填写异常描述')
      sequences.alert += 1
      alert.exceptionId = `EXC${today().replace(/-/g, '')}${String(sequences.alert).padStart(3, '0')}`
      alert.status = 'ACKED'
      alert.ackedBy = operator
      alert.ackedAt = nowText()
      alert.remark = body.description
    }
    alert.version += 1
    return enrichAlert(alert)
  }

  // ---------------------------------------------------------------- 计费

  function ruleDetail(rule) {
    return {
      rule: clone(rule),
      rates: clone(rule.rates || []),
      surcharges: clone(rule.surcharges || [])
    }
  }

  function listRules(query = {}) {
    let items = state.rules.slice()
    if (query.direction) {
      items = items.filter(item => item.direction === query.direction)
    }
    if (query.partyId) {
      items = items.filter(item => item.partyId === query.partyId)
    }
    if (query.status) {
      items = items.filter(item => item.status === query.status)
    }
    items.sort((a, b) => Number(b.priority) - Number(a.priority))
    return clone(items)
  }

  function createRule(body = {}) {
    const ruleCode = requireText(body.ruleCode, '规则编码必填')
    if (state.rules.some(item => item.ruleCode === ruleCode)) {
      throw fail(409, 'FL230303', '规则编码已存在')
    }
    const rule = {
      id: nextId('rule'),
      ruleCode,
      ruleName: requireText(body.ruleName, '规则名称必填'),
      ruleVersion: 1,
      direction: body.direction || 'CUSTOMER',
      partyId: body.partyId,
      partyName: body.partyName || customerOf(body.partyId)?.name || carrierOf(body.partyId)?.name || '',
      contractId: body.contractId || '',
      legalEntityId: 'le_sh',
      laneId: body.laneId || '',
      transportMode: 'TRUCK',
      vehicleType: body.vehicleType || '',
      goodsCategory: body.goodsCategory || '',
      freightMode: body.freightMode || 'BY_WEIGHT',
      stairMode: body.stairMode || null,
      volumeWeightRatio: Number(body.volumeWeightRatio) || 167,
      minCharge: Number(body.minCharge) || 0,
      currency: body.currency || 'CNY',
      taxCode: body.taxCode || 'TAX9',
      taxRate: Number(body.taxRate) || 0,
      effectiveFrom: body.effectiveFrom || today(),
      effectiveTo: body.effectiveTo || null,
      priority: Number(body.priority) || 100,
      status: 'DRAFT',
      publishedAt: '',
      publishedBy: '',
      replacedByRuleId: '',
      version: 1,
      createdAt: nowText(),
      updatedAt: nowText(),
      rates: (body.rates || []).map((item, index) => ({ ...item, id: nextId('rate'), seq: index + 1 })),
      surcharges: (body.surcharges || []).map((item, index) => ({ ...item, id: nextId('surcharge'), seq: index + 1 }))
    }
    state.rules.unshift(rule)
    return ruleDetail(rule)
  }

  function updateRule(id, body = {}) {
    const rule = findOrFail(state.rules, id, '运价规则不存在')
    assertVersion(rule, body.version)
    Object.assign(rule, {
      ...body,
      id: rule.id,
      rates: rule.rates,
      surcharges: rule.surcharges,
      version: rule.version + 1,
      updatedAt: nowText()
    })
    return ruleDetail(rule)
  }

  function replaceRates(id, body = {}) {
    const rule = findOrFail(state.rules, id, '运价规则不存在')
    const rates = Array.isArray(body) ? body : body.rates
    if (!Array.isArray(rates) || !rates.length) {
      throw fail(400, 'FL230301', '至少需要一档运价')
    }
    rule.rates = rates.map((item, index) => ({ ...item, id: item.id || nextId('rate'), seq: index + 1 }))
    rule.version += 1
    rule.updatedAt = nowText()
    return clone(rule.rates)
  }

  function replaceSurcharges(id, body = {}) {
    const rule = findOrFail(state.rules, id, '运价规则不存在')
    const surcharges = Array.isArray(body) ? body : body.surcharges
    rule.surcharges = (surcharges || []).map((item, index) => ({
      ...item,
      id: item.id || nextId('surcharge'),
      seq: index + 1
    }))
    rule.version += 1
    rule.updatedAt = nowText()
    return clone(rule.surcharges)
  }

  function publishRule(id) {
    const rule = findOrFail(state.rules, id, '运价规则不存在')
    if (rule.status !== 'DRAFT') {
      throw fail(409, 'FL230302', '仅草稿规则可发布')
    }
    rule.status = 'PUBLISHED'
    rule.publishedAt = nowText()
    rule.publishedBy = operator
    rule.version += 1
    return ruleDetail(rule)
  }

  function supersedeRule(id, body = {}) {
    const rule = findOrFail(state.rules, id, '运价规则不存在')
    rule.status = 'SUPERSEDED'
    rule.replacedByRuleId = body.replacedByRuleId || ''
    rule.version += 1
    rule.updatedAt = nowText()
    return ruleDetail(rule)
  }

  function pickRule({ direction, partyId, laneId, ruleId, billDate }) {
    if (ruleId) {
      return findOrFail(state.rules, ruleId, '运价规则不存在')
    }
    const effective = state.rules.filter(rule =>
      rule.status === 'PUBLISHED'
      && rule.direction === direction
      && (!partyId || rule.partyId === partyId)
      && (!rule.effectiveFrom || rule.effectiveFrom <= (billDate || today()))
      && (!rule.effectiveTo || rule.effectiveTo >= (billDate || today())))
    // 线路价优先，其次该计费对象的通用价，最后回退到同方向规则
    const laneCandidates = effective.filter(rule => rule.laneId && rule.laneId === laneId)
    const genericCandidates = effective.filter(rule => !rule.laneId)
    const candidates = laneCandidates.length
      ? laneCandidates
      : (genericCandidates.length ? genericCandidates : effective)
    if (!candidates.length) {
      throw fail(422, 'FL230602', '未命中可用运价规则')
    }
    candidates.sort((a, b) => Number(a.priority) - Number(b.priority))
    return candidates[0]
  }

  function calculateFreight(body = {}) {
    const direction = requireText(body.direction, '计费方向必填')
    const order = body.orderId ? findOrFail(state.orders, body.orderId, '订单不存在') : null
    const shipment = body.shipmentId ? findOrFail(state.shipments, body.shipmentId, 'SCM 运单不存在') : null
    if (!order && !shipment && body.weightKg === undefined && body.volumeM3 === undefined) {
      throw fail(422, 'FL230601', '请提供订单/运单或计费重量与体积')
    }
    const partyId = body.partyId
      || (direction === 'CUSTOMER'
        ? (order?.customerId || findOrderByShipment(shipment?.id)?.customerId)
        : (order?.carrierId || shipment?.carrierId || findOrderByShipment(shipment?.id)?.carrierId))
    const laneId = order?.laneId || shipment?.laneId || body.laneId || ''
    const billDate = body.billDate || today()
    const rule = pickRule({ direction, partyId, laneId, ruleId: body.ruleId, billDate })
    const actualWeight = Number(body.weightKg ?? order?.totalWeight ?? shipment?.totalWeight ?? 0)
    const volumeM3 = Number(body.volumeM3 ?? order?.totalVolume ?? shipment?.totalVolume ?? 0)
    const distanceKm = Number(body.distanceKm ?? laneOf(laneId)?.distanceKm ?? 0)
    const waitingMinutes = Number(body.waitingMinutes || 0)
    const loadingStops = Number(body.loadingStops || 0)
    const tempControlled = Boolean(body.tempControlled ?? order?.isTempControlled ?? false)
    const ratio = Number(rule.volumeWeightRatio) || 167
    const volumeWeight = round4(volumeM3 * ratio)
    let chargeableWeight = actualWeight
    let billQuantity = actualWeight
    if (rule.freightMode === 'BY_VOLUME_WEIGHT') {
      chargeableWeight = round4(Math.max(actualWeight, volumeWeight))
      billQuantity = chargeableWeight
    } else if (rule.freightMode === 'BY_VOLUME') {
      chargeableWeight = volumeWeight
      billQuantity = volumeWeight
    } else if (rule.freightMode === 'BY_KM') {
      billQuantity = distanceKm
    } else if (rule.freightMode === 'BY_TRIP') {
      billQuantity = 1
    }
    const rates = (rule.rates || []).slice().sort((a, b) => Number(a.seq) - Number(b.seq))
    let baseAmount = 0
    const rateLines = []
    if (rule.freightMode === 'STAIR') {
      if (rule.stairMode === 'PROGRESSIVE') {
        let lower = 0
        rates.forEach((tier, index) => {
          const upper = tier.upperBound === null || tier.upperBound === undefined
            ? billQuantity : Number(tier.upperBound)
          const span = Math.max(0, Math.min(billQuantity, upper) - lower)
          if (span > 0) {
            const amountValue = round2(span * Number(tier.unitPrice))
            baseAmount = round2(baseAmount + amountValue)
            rateLines.push({
              seq: index + 1,
              lineType: 'BASE',
              description: `阶梯 ${lower}-${tier.upperBound ?? '∞'}kg × ${Number(tier.unitPrice).toFixed(6)}`,
              quantity: round4(span),
              unit: 'kg',
              unitPrice: Number(tier.unitPrice),
              rate: null,
              amount: amountValue,
              formula: `${round4(span)}kg × ${Number(tier.unitPrice).toFixed(6)} = ${amountValue.toFixed(2)}`,
              isTaxable: true
            })
          }
          lower = upper
        })
      } else {
        const tier = rates.find(item =>
          billQuantity >= Number(item.lowerBound)
          && (item.upperBound === null || item.upperBound === undefined || billQuantity < Number(item.upperBound)))
          || rates[rates.length - 1]
        if (tier) {
          baseAmount = round2(billQuantity * Number(tier.unitPrice) + Number(tier.baseCharge || 0))
          rateLines.push({
            seq: 1,
            lineType: 'BASE',
            description: `阶梯 ${tier.lowerBound}-${tier.upperBound ?? '∞'}kg × ${Number(tier.unitPrice).toFixed(6)}`,
            quantity: round4(billQuantity),
            unit: 'kg',
            unitPrice: Number(tier.unitPrice),
            rate: null,
            amount: baseAmount,
            formula: `${round4(billQuantity)}kg × ${Number(tier.unitPrice).toFixed(6)} + 起步 ${Number(tier.baseCharge || 0)} = ${baseAmount.toFixed(2)}`,
            isTaxable: true
          })
        }
      }
    } else {
      const tier = rates.find(item =>
        billQuantity >= Number(item.lowerBound)
        && (item.upperBound === null || item.upperBound === undefined || billQuantity < Number(item.upperBound)))
        || rates[rates.length - 1]
      if (tier) {
        baseAmount = round2(billQuantity * Number(tier.unitPrice) + Number(tier.baseCharge || 0))
        rateLines.push({
          seq: 1,
          lineType: 'BASE',
          description: `计费量 ${round4(billQuantity)}${rule.freightMode === 'BY_TRIP' ? ' 趟' : 'kg'} × ${Number(tier.unitPrice).toFixed(6)}`,
          quantity: round4(billQuantity),
          unit: rule.freightMode === 'BY_TRIP' ? 'trip' : 'kg',
          unitPrice: Number(tier.unitPrice),
          rate: null,
          amount: baseAmount,
          formula: `${round4(billQuantity)} × ${Number(tier.unitPrice).toFixed(6)} = ${baseAmount.toFixed(2)}`,
          isTaxable: true
        })
      }
    }
    const minChargeAdjust = round2(Math.max(0, Number(rule.minCharge || 0) - baseAmount))
    const surchargeLines = []
    let surchargeAmount = 0
    ;(rule.surcharges || []).forEach((item, index) => {
      if (item.surchargeType === 'TEMP_CONTROL' && !tempControlled) {
        return
      }
      let amountValue = 0
      if (item.calcMethod === 'PERCENT_OF_BASE') {
        amountValue = baseAmount * Number(item.rate)
      } else if (item.calcMethod === 'PER_KM') {
        amountValue = distanceKm * Number(item.rate)
      } else if (item.calcMethod === 'PER_HOUR') {
        const billable = Math.max(0, waitingMinutes - Number(item.freeMinutes || 0))
        amountValue = billable / 60 * Number(item.rate)
      } else if (item.calcMethod === 'PER_STOP') {
        const billable = Math.max(0, loadingStops - Number(item.freeStops || 0))
        amountValue = billable * Number(item.rate)
      } else {
        amountValue = Number(item.rate)
      }
      if (item.minAmount !== null && item.minAmount !== undefined) {
        amountValue = Math.max(amountValue, Number(item.minAmount))
      }
      if (item.maxAmount !== null && item.maxAmount !== undefined) {
        amountValue = Math.min(amountValue, Number(item.maxAmount))
      }
      amountValue = round2(amountValue)
      if (!amountValue) {
        return
      }
      surchargeAmount = round2(surchargeAmount + amountValue)
      surchargeLines.push({
        seq: surchargeLines.length + 2,
        lineType: 'SURCHARGE',
        description: `${item.surchargeType} ${item.calcMethod}`,
        quantity: item.calcMethod === 'PER_HOUR' ? round2(waitingMinutes / 60) : null,
        unit: item.calcMethod === 'PER_HOUR' ? 'h' : null,
        unitPrice: item.calcMethod === 'FIXED' ? Number(item.rate) : null,
        rate: item.calcMethod === 'FIXED' ? null : Number(item.rate),
        amount: amountValue,
        formula: `${item.surchargeType} ${item.calcMethod} = ${amountValue.toFixed(2)}`,
        isTaxable: item.isTaxable !== false
      })
    })
    const lines = [...rateLines]
    if (minChargeAdjust > 0) {
      lines.push({
        seq: lines.length + 1,
        lineType: 'MIN_CHARGE',
        description: '最低收费补差',
        quantity: null,
        unit: null,
        unitPrice: null,
        rate: null,
        amount: minChargeAdjust,
        formula: `最低收费 ${Number(rule.minCharge)} - 基础 ${baseAmount} = ${minChargeAdjust.toFixed(2)}`,
        isTaxable: true
      })
    }
    lines.push(...surchargeLines)
    const untaxedAmount = round2(baseAmount + minChargeAdjust + surchargeAmount)
    const taxAmount = round2(untaxedAmount * Number(rule.taxRate || 0))
    const totalAmount = round2(untaxedAmount + taxAmount)
    const calc = {
      id: '',
      calcNo: '',
      direction,
      orderId: order?.id || '',
      shipmentId: shipment?.id || '',
      shipmentNo: shipment?.shipmentNo || order?.shipmentNo || '',
      dispatchId: '',
      partyId: partyId || '',
      partyName: customerOf(partyId)?.name || carrierOf(partyId)?.name || '',
      legalEntityId: 'le_sh',
      ruleId: rule.id,
      ruleVersion: rule.ruleVersion,
      billDate,
      actualWeightKg: round4(actualWeight),
      volumeM3: round4(volumeM3),
      chargeableWeightKg: round4(chargeableWeight),
      distanceKm: round2(distanceKm),
      baseAmount,
      minChargeAdjust,
      surchargeAmount,
      discountAmount: 0,
      untaxedAmount,
      taxRate: Number(rule.taxRate || 0),
      taxAmount,
      totalAmount,
      currency: rule.currency,
      status: 'DRAFT',
      calcSource: body.dryRun ? 'MANUAL' : 'MANUAL',
      confirmedAt: '',
      confirmedBy: '',
      voidReason: '',
      version: 0,
      createdAt: nowText(),
      lines
    }
    if (!body.dryRun) {
      sequences.calc += 1
      calc.id = `fc_${String(sequences.calc).padStart(2, '0')}`
      calc.calcNo = nextNo('FRC', billDate)
      calc.version = 1
      state.calcs.unshift(calc)
    }
    const linesSum = round2(lines.reduce((sum, item) => sum + Number(item.amount || 0), 0))
    return {
      calc: clone(calc),
      lines: clone(lines),
      balanced: Math.abs(linesSum - untaxedAmount) < 0.01,
      linesSum
    }
  }

  function listCalcs(query = {}) {
    let items = state.calcs.slice()
    if (query.billFrom) {
      items = items.filter(item => item.billDate >= query.billFrom)
    }
    if (query.billTo) {
      items = items.filter(item => item.billDate <= query.billTo)
    }
    if (query.partyId) {
      items = items.filter(item => item.partyId === query.partyId)
    }
    if (query.status) {
      items = items.filter(item => item.status === query.status)
    }
    items.sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)))
    return paginate(items.map(item => ({ ...item, lines: undefined })), query)
  }

  function calcDetail(id) {
    const calc = findOrFail(state.calcs, id, '计费单不存在')
    return {
      calc: clone({ ...calc, lines: undefined }),
      lines: clone(calc.lines || []),
      balanced: Math.abs((calc.lines || []).reduce((sum, item) => sum + Number(item.amount || 0), 0) - calc.untaxedAmount) < 0.01,
      linesSum: round2((calc.lines || []).reduce((sum, item) => sum + Number(item.amount || 0), 0))
    }
  }

  function confirmCalc(id) {
    const calc = findOrFail(state.calcs, id, '计费单不存在')
    if (calc.status === 'VOID') {
      throw fail(409, 'FL230313', '已作废计费单不可确认')
    }
    calc.status = 'CONFIRMED'
    calc.confirmedAt = nowText()
    calc.confirmedBy = operator
    calc.version += 1
    return calcDetail(id)
  }

  function adjustCalc(id, body = {}) {
    const calc = findOrFail(state.calcs, id, '计费单不存在')
    if (calc.status === 'VOID') {
      throw fail(409, 'FL230313', '已作废计费单不可调整')
    }
    const reason = requireText(body.reason, '调整原因必填')
    const adjustAmount = Number(body.adjustAmount)
    if (!Number.isFinite(adjustAmount) || adjustAmount === 0) {
      throw fail(400, 'FL230301', '调整金额必须非 0')
    }
    calc.lines = calc.lines || []
    calc.lines.push({
      seq: calc.lines.length + 1,
      lineType: 'ADJUST',
      description: `人工调整：${reason}`,
      quantity: null,
      unit: null,
      unitPrice: null,
      rate: null,
      amount: round2(adjustAmount),
      formula: `调整 ${adjustAmount.toFixed(2)}`,
      isTaxable: true
    })
    calc.untaxedAmount = round2(calc.untaxedAmount + adjustAmount)
    calc.taxAmount = round2(calc.untaxedAmount * calc.taxRate)
    calc.totalAmount = round2(calc.untaxedAmount + calc.taxAmount)
    calc.version += 1
    return calcDetail(id)
  }

  function voidCalc(id, body = {}) {
    const calc = findOrFail(state.calcs, id, '计费单不存在')
    const reason = requireText(body.reason, '作废原因必填')
    calc.status = 'VOID'
    calc.voidReason = reason
    calc.version += 1
    return calcDetail(id)
  }

  // ---------------------------------------------------------------- 对账

  function reconSummary(recon) {
    const lines = recon.lines || []
    recon.lineCount = lines.length
    recon.matchedCount = lines.filter(item => Math.abs(item.diffAmount) < 0.01).length
    recon.diffCount = lines.filter(item => Math.abs(item.diffAmount) >= 0.01).length
    recon.ourAmount = round2(lines.reduce((sum, item) => sum + Number(item.ourAmount || 0), 0))
    recon.partyAmount = round2(lines.reduce((sum, item) => sum + Number(item.partyAmount || 0), 0))
    recon.varianceAmount = round2(recon.partyAmount - recon.ourAmount)
    recon.varianceRate = recon.ourAmount ? round6(recon.varianceAmount / recon.ourAmount) : 0
  }

  function reconDetail(recon) {
    reconSummary(recon)
    const diffSummary = {}
    ;(recon.lines || []).forEach(line => {
      if (Math.abs(line.diffAmount) >= 0.01) {
        diffSummary[line.diffType] = (diffSummary[line.diffType] || 0) + 1
      }
    })
    return {
      recon: clone({ ...recon, lines: undefined }),
      lines: clone(recon.lines || []),
      diffSummary
    }
  }

  function listRecons(query = {}) {
    let items = state.recons.slice()
    if (query.direction) {
      items = items.filter(item => item.direction === query.direction)
    }
    if (query.partyId) {
      items = items.filter(item => item.partyId === query.partyId)
    }
    if (query.status) {
      items = items.filter(item => item.status === query.status)
    }
    items.sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)))
    return paginate(items.map(item => ({ ...item, lines: undefined })), query)
  }

  function createRecon(body = {}) {
    const direction = requireText(body.direction, '对账方向必填')
    const partyId = requireText(body.partyId, '对账对象必填')
    const periodStart = requireText(body.periodStart, '账期开始日必填')
    const periodEnd = requireText(body.periodEnd, '账期结束日必填')
    if (periodStart > periodEnd) {
      throw fail(422, 'FL230601', '账期开始日不能晚于结束日')
    }
    const inputLines = Array.isArray(body.partyLines)
      ? body.partyLines
      : (Array.isArray(body.lines) ? body.lines : [])
    const partyLineMap = new Map()
    inputLines.forEach(item => {
      const key = item.shipmentNo || item.externalWaybillNo
      if (key) {
        partyLineMap.set(key, item)
      }
    })
    const systemCalcs = state.calcs.filter(calc =>
      calc.direction === direction
      && calc.partyId === partyId
      && calc.billDate >= periodStart
      && calc.billDate <= periodEnd
      && calc.status !== 'VOID')
    const lines = []
    const used = new Set()
    systemCalcs.forEach(calc => {
      const key = calc.shipmentNo || calc.calcNo
      const party = partyLineMap.get(key)
      const partyAmount = party ? Number(party.partyAmount) : 0
      used.add(key)
      lines.push({
        id: nextId('rl'),
        calcId: calc.id,
        shipmentId: calc.shipmentId,
        shipmentNo: calc.shipmentNo,
        externalWaybillNo: party?.externalWaybillNo || calc.shipmentNo,
        shipDate: calc.billDate,
        ourAmount: calc.totalAmount,
        partyAmount,
        diffAmount: round2(partyAmount - calc.totalAmount),
        diffType: party ? 'AMOUNT_DIFF' : 'MISSING_IN_PARTY',
        resolution: party && Math.abs(partyAmount - calc.totalAmount) < 0.01 ? '' : 'OPEN',
        resolutionNote: '',
        attachmentRefs: [],
        resolvedBy: '',
        resolvedAt: ''
      })
    })
    partyLineMap.forEach((party, key) => {
      if (used.has(key)) {
        return
      }
      lines.push({
        id: nextId('rl'),
        calcId: '',
        shipmentId: '',
        shipmentNo: party.shipmentNo || '',
        externalWaybillNo: party.externalWaybillNo || key,
        shipDate: party.shipDate || periodEnd,
        ourAmount: 0,
        partyAmount: Number(party.partyAmount || 0),
        diffAmount: round2(Number(party.partyAmount || 0)),
        diffType: 'MISSING_IN_SYSTEM',
        resolution: 'OPEN',
        resolutionNote: '',
        attachmentRefs: [],
        resolvedBy: '',
        resolvedAt: ''
      })
    })
    if (!lines.length && inputLines.length) {
      lines.push(...inputLines.map(item => ({
        id: nextId('rl'),
        calcId: '',
        shipmentId: '',
        shipmentNo: item.shipmentNo || '',
        externalWaybillNo: item.externalWaybillNo || item.shipmentNo || '',
        shipDate: item.shipDate || periodEnd,
        ourAmount: 0,
        partyAmount: Number(item.partyAmount || 0),
        diffAmount: round2(Number(item.partyAmount || 0)),
        diffType: 'MISSING_IN_SYSTEM',
        resolution: 'OPEN',
        resolutionNote: '',
        attachmentRefs: [],
        resolvedBy: '',
        resolvedAt: ''
      })))
    }
    sequences.recon += 1
    const recon = {
      id: `rc_${String(sequences.recon).padStart(2, '0')}`,
      reconNo: nextNo('FRC'),
      direction,
      partyId,
      partyName: body.partyName || customerOf(partyId)?.name || carrierOf(partyId)?.name || '',
      legalEntityId: 'le_sh',
      periodStart,
      periodEnd,
      currency: body.currency || 'CNY',
      lineCount: 0,
      matchedCount: 0,
      diffCount: 0,
      ourAmount: 0,
      partyAmount: 0,
      varianceAmount: 0,
      varianceRate: 0,
      writeOffAmount: 0,
      status: 'MATCHING',
      postStatus: 'NOT_POSTED',
      arRef: '',
      apRef: '',
      settlementId: '',
      confirmedAt: '',
      confirmedBy: '',
      disputeReason: '',
      version: 1,
      createdAt: nowText(),
      lines
    }
    reconSummary(recon)
    state.recons.unshift(recon)
    return reconDetail(recon)
  }

  const RESOLUTION_MAP = {
    ACCEPT_PARTY: 'ACCEPTED_PARTY',
    ADJUST_PARTY: 'ADJUSTED_PARTY',
    WRITE_OFF: 'WRITTEN_OFF',
    REJECT: 'REJECTED',
    HOLD: 'HOLD'
  }

  function resolveReconLine(reconId, lineId, body = {}) {
    const recon = findOrFail(state.recons, reconId, '对账单不存在')
    const line = (recon.lines || []).find(item => item.id === lineId)
    if (!line) {
      throw fail(404, 'FL230305', '对账明细不存在')
    }
    const resolution = RESOLUTION_MAP[body.resolution] || body.resolution
    const allowed = ['ACCEPTED_PARTY', 'ADJUSTED_PARTY', 'WRITTEN_OFF', 'REJECTED', 'HOLD']
    if (!allowed.includes(resolution)) {
      throw fail(400, 'FL230301', '差异处理方式无效')
    }
    requireText(body.note, '处理说明必填')
    line.resolution = resolution
    line.resolutionNote = body.note
    line.attachmentRefs = body.attachmentRefs || []
    line.resolvedBy = operator
    line.resolvedAt = nowText()
    reconSummary(recon)
    recon.version += 1
    const openCount = (recon.lines || []).filter(item => !item.resolution || item.resolution === 'OPEN').length
    if (openCount === 0) {
      recon.status = 'CONFIRMING'
    }
    return reconDetail(recon)
  }

  function confirmRecon(reconId, body = {}) {
    const recon = findOrFail(state.recons, reconId, '对账单不存在')
    requireText(body.confirmNote, '确认说明必填')
    if (recon.status === 'CONFIRMED') {
      throw fail(409, 'FL230303', '对账单已确认')
    }
    const openLines = (recon.lines || []).filter(item =>
      Math.abs(item.diffAmount) >= 0.01
      && (!item.resolution || item.resolution === 'OPEN' || item.resolution === 'HOLD'))
    if (openLines.length) {
      throw fail(422, 'FL230303', `仍有 ${openLines.length} 条差异未处理`)
    }
    recon.status = 'CONFIRMED'
    recon.postStatus = body.postToFinance === false ? 'PENDING' : 'POSTED'
    recon.writeOffAmount = round2((recon.lines || [])
      .filter(item => ['WRITTEN_OFF', 'ACCEPTED_PARTY', 'ADJUSTED_PARTY'].includes(item.resolution))
      .reduce((sum, item) => sum + Math.abs(item.diffAmount), 0))
    if (recon.partyId.startsWith('cus_')) {
      recon.arRef = recon.arRef || nextNo('AR')
    } else {
      recon.apRef = recon.apRef || nextNo('AP')
    }
    recon.settlementId = recon.settlementId || `stl_${String(sequences.recon).padStart(2, '0')}`
    recon.confirmedAt = nowText()
    recon.confirmedBy = operator
    recon.version += 1
    return reconDetail(recon)
  }

  // ---------------------------------------------------------------- 路由

  async function handle({ method, path, query = {}, body }) {
    const pathname = String(path || '').split('?')[0].replace(/\/+$/, '')
    const parts = pathname.replace(/^\/api\/scm/, '').split('/').filter(Boolean)
    const [root, resource, id, action, subAction, subId, subAction2] = parts

    if (root === 'tms' && resource === 'meta' && method === 'GET') {
      return clone(meta())
    }
    if (root === 'tms' && resource === 'drivers' && method === 'GET') {
      return clone(state.meta.drivers)
    }
    if (root === 'tms' && resource === 'orders') {
      if (!id && method === 'GET') {
        return listOrders(query)
      }
      if (!id && method === 'POST') {
        return createOrder(body)
      }
      if (id && method === 'GET') {
        return orderDetail(findOrFail(state.orders, id, '运输订单不存在'))
      }
      if (id && method === 'PUT') {
        const order = findOrFail(state.orders, id, '运输订单不存在')
        assertVersion(order, body?.version)
        Object.assign(order, body, { id: order.id, version: order.version + 1, updatedAt: nowText() })
        return orderDetail(order)
      }
      if (id && action === 'submit' && method === 'POST') {
        return submitOrder(id, body)
      }
      if (id && action === 'confirm' && method === 'POST') {
        return confirmOrder(id, body)
      }
      if (id && action === 'cancel' && method === 'POST') {
        return cancelOrder(id, body)
      }
      if (id && action === 'split' && method === 'POST') {
        return splitOrder(id, body)
      }
      if (id && action === 'resync' && method === 'POST') {
        return resyncOrder(id)
      }
    }
    if (root === 'tms' && resource === 'dispatches') {
      if (!id && method === 'GET') {
        return listDispatches(query)
      }
      if (!id && method === 'POST') {
        return createDispatch(body)
      }
      if (id && !action && method === 'GET') {
        return dispatchDetail(findDispatchOrFail(id))
      }
      if (id && action === 'assign' && method === 'POST') {
        return assignDispatch(id, body)
      }
      if (id && action === 'reassign' && method === 'POST') {
        return reassignDispatch(id, body)
      }
      if (id && action === 'start' && method === 'POST') {
        return startDispatch(id, body)
      }
      if (id && action === 'complete' && method === 'POST') {
        return completeDispatch(id, body)
      }
      if (id && action === 'adjust' && method === 'POST') {
        return adjustDispatch(id, body)
      }
      if (id && action === 'cancel' && method === 'POST') {
        return cancelDispatch(id, body)
      }
    }
    if (root === 'tms' && resource === 'routes' && id === 'optimize' && method === 'POST') {
      return optimizeRoutes(body)
    }
    if (root === 'tms' && resource === 'dispatch' && id === 'routes' && action === 'optimize' && method === 'POST') {
      return optimizeRoutes(body)
    }
    if (root === 'tms' && resource === 'vehicles') {
      if (!id && method === 'GET') {
        return listVehicles(query)
      }
      if (!id && method === 'POST') {
        return createVehicle(body)
      }
      if (id && method === 'PUT') {
        return updateVehicle(id, body)
      }
    }
    if (root === 'tms' && resource === 'driver-shifts') {
      if (!id && method === 'GET') {
        return listShifts(query)
      }
      if (!id && method === 'POST') {
        return createShift(body)
      }
      if (id && action === 'close' && method === 'POST') {
        return closeShift(id, body)
      }
    }
    if (root === 'tms' && resource === 'shipments' && id) {
      if (action === 'track' && method === 'GET') {
        return trackOf(id)
      }
      if (action === 'temperatures' && !subAction && method === 'GET') {
        return temperatureOf(id)
      }
      if (action === 'temperatures' && subAction === 'export' && method === 'GET') {
        return exportTemperatures(id)
      }
    }
    if (root === 'tms' && resource === 'geofences') {
      if (!id && method === 'GET') {
        return listGeofences(query)
      }
      if (!id && method === 'POST') {
        return createGeofence(body)
      }
      if (id && action === 'disable' && method === 'POST') {
        return disableGeofence(id, body)
      }
      if (id && method === 'PUT') {
        return updateGeofence(id, body)
      }
    }
    if (root === 'tms' && resource === 'alerts') {
      if (!id && method === 'GET') {
        return listAlerts(query)
      }
      if (id && ['ack', 'close', 'escalate'].includes(action) && method === 'POST') {
        return alertAction(id, action, body)
      }
    }
    if (root === 'freight' && resource === 'rules') {
      if (!id && method === 'GET') {
        return listRules(query)
      }
      if (!id && method === 'POST') {
        return createRule(body)
      }
      if (id && !action && method === 'GET') {
        return ruleDetail(findOrFail(state.rules, id, '运价规则不存在'))
      }
      if (id && !action && method === 'PUT') {
        return updateRule(id, body)
      }
      if (id && action === 'rates' && method === 'PUT') {
        return replaceRates(id, body)
      }
      if (id && action === 'surcharges' && method === 'PUT') {
        return replaceSurcharges(id, body)
      }
      if (id && action === 'publish' && method === 'POST') {
        return publishRule(id)
      }
      if (id && action === 'supersede' && method === 'POST') {
        return supersedeRule(id, body)
      }
    }
    if (root === 'freight' && resource === 'calculate' && method === 'POST') {
      return calculateFreight(body)
    }
    if (root === 'freight' && resource === 'calcs') {
      if (!id && method === 'GET') {
        return listCalcs(query)
      }
      if (id && !action && method === 'GET') {
        return calcDetail(id)
      }
      if (id && action === 'confirm' && method === 'POST') {
        return confirmCalc(id)
      }
      if (id && action === 'adjust' && method === 'POST') {
        return adjustCalc(id, body)
      }
      if (id && action === 'void' && method === 'POST') {
        return voidCalc(id, body)
      }
    }
    if (root === 'freight' && resource === 'reconciliations') {
      if (!id && method === 'GET') {
        return listRecons(query)
      }
      if (!id && method === 'POST') {
        return createRecon(body)
      }
      if (id && !action && method === 'GET') {
        return reconDetail(findOrFail(state.recons, id, '对账单不存在'))
      }
      if (id && action === 'lines' && subAction && subId === 'resolve' && method === 'POST') {
        return resolveReconLine(id, subAction, body)
      }
      if (id && action === 'confirm' && method === 'POST') {
        return confirmRecon(id, body)
      }
    }
    throw fail(404, 'FL404404', `未实现的 mock 接口：${method} ${pathname}`)
  }

  return {
    state,
    async request({ method = 'GET', path, query, body }) {
      if (latency > 0) {
        await delay(latency)
      }
      return handle({ method, path, query, body })
    }
  }
}
