// 真实接口适配层：契约 camelCase 与后端实现细节（扁平地址、detail 包装）之间的归一化
// 组件只消费本文件输出的视图模型；mock 数据与真实接口共用同一套归一化函数。

function pick(source, ...keys) {
  for (const key of keys) {
    const value = source?.[key]
    if (value !== undefined && value !== null && value !== '') {
      return value
    }
  }
  return undefined
}

function num(value, fallback = 0) {
  const number = Number(value)
  return Number.isFinite(number) ? number : fallback
}

function text(value, fallback = '') {
  return value === undefined || value === null ? fallback : String(value)
}

function asArray(payload, keys = ['items', 'records', 'list', 'rows', 'content']) {
  if (Array.isArray(payload)) {
    return payload
  }
  if (!payload || typeof payload !== 'object') {
    return []
  }
  for (const key of keys) {
    if (Array.isArray(payload[key])) {
      return payload[key]
    }
  }
  return []
}

function pageOf(payload, defaults = {}) {
  const items = asArray(payload).map(defaults.map || (item => item))
  return {
    items,
    total: num(pick(payload, 'total', 'totalElements', 'count'), items.length),
    page: num(pick(payload, 'page', 'pageNo', 'current'), 1),
    size: num(pick(payload, 'size', 'pageSize'), items.length || 20),
    pages: num(pick(payload, 'pages', 'totalPages'), 1),
    statusCounts: payload?.statusCounts || {}
  }
}

function addressOf(source, prefix, fallback = {}) {
  const nested = source?.[prefix]
  if (nested && typeof nested === 'object') {
    return {
      siteId: pick(nested, 'siteId', 'site_id') || '',
      address: text(pick(nested, 'address')),
      city: text(pick(nested, 'city')),
      lat: num(pick(nested, 'lat'), 0),
      lng: num(pick(nested, 'lng'), 0),
      contact: text(pick(nested, 'contact')),
      phone: text(pick(nested, 'phone'))
    }
  }
  // 后端 DTO 使用 originAddress/destAddress；契约使用 origin/destination 嵌套
  const names = prefix === 'origin' ? ['origin'] : ['dest', 'destination']
  const field = suffix => pick(source, ...names.map(name => `${name}${suffix}`))
  return {
    siteId: text(field('SiteId') || field('_site_id')),
    address: text(field('Address') || field('_address')),
    city: text(field('City') || field('_city')),
    lat: num(field('Lat') || field('_lat'), fallback.lat || 0),
    lng: num(field('Lng') || field('_lng'), fallback.lng || 0),
    contact: text(field('Contact') || field('_contact')),
    phone: text(field('Phone') || field('_phone'))
  }
}

export function normalizeMeta(payload = {}) {
  return {
    sites: asArray(payload.sites).map(item => ({
      id: text(item.id),
      code: text(pick(item, 'code')),
      name: text(pick(item, 'name', 'siteName')),
      city: text(pick(item, 'city')),
      address: text(pick(item, 'address')),
      lat: num(pick(item, 'lat'), 0),
      lng: num(pick(item, 'lng'), 0)
    })),
    customers: asArray(payload.customers, ['customers', 'items']).map(item => ({
      id: text(item.id),
      code: text(pick(item, 'code')),
      name: text(pick(item, 'name', 'customerName')),
      contactName: text(pick(item, 'contactName')),
      contactPhone: text(pick(item, 'contactPhone', 'phone')),
      city: text(pick(item, 'city'))
    })),
    carriers: asArray(payload.carriers).map(normalizeCarrier),
    lanes: asArray(payload.lanes).map(normalizeLane),
    vehicles: asArray(payload.vehicles).map(normalizeVehicle),
    drivers: asArray(payload.drivers).map(item => ({
      id: text(item.id),
      name: text(pick(item, 'name', 'driverName')),
      phone: text(pick(item, 'phone')),
      licenseType: text(pick(item, 'licenseType', 'driverLicenseType', 'licenseClass')),
      // DEF-05：准驾车型与驾驶证有效期用于班次默认带出，归一化时不能丢弃
      licenseClass: text(pick(item, 'licenseClass', 'licenseType', 'driverLicenseType')),
      licenseValidTo: text(pick(item, 'licenseValidTo')),
      qualificationValidTo: text(pick(item, 'qualificationValidTo')),
      siteId: text(pick(item, 'siteId')),
      carrierId: text(pick(item, 'carrierId'))
    })),
    shifts: asArray(payload.shifts).map(normalizeShift)
  }
}

export function normalizeCarrier(item = {}) {
  return {
    id: text(item.id),
    code: text(pick(item, 'code')),
    name: text(pick(item, 'name', 'carrierName')),
    carrierType: text(pick(item, 'carrierType'), 'EXTERNAL'),
    serviceLevel: text(pick(item, 'serviceLevel')),
    settlementCycle: text(pick(item, 'settlementCycle')),
    currency: text(pick(item, 'currency'), 'CNY'),
    status: text(pick(item, 'status'), 'ACTIVE'),
    contactName: text(pick(item, 'contactName')),
    contactPhone: text(pick(item, 'contactPhone'))
  }
}

export function normalizeLane(item = {}) {
  const code = text(pick(item, 'laneCode', 'code'))
  return {
    id: text(item.id),
    carrierId: text(pick(item, 'carrierId')),
    code,
    laneCode: code,
    originCity: text(pick(item, 'originCity')),
    destinationCity: text(pick(item, 'destinationCity')),
    transportMode: text(pick(item, 'transportMode'), 'TRUCK'),
    distanceKm: num(pick(item, 'distanceKm')),
    transitHours: num(pick(item, 'transitHours')),
    baseFreight: num(pick(item, 'baseFreight')),
    pricePerKg: num(pick(item, 'pricePerKg')),
    pricePerKm: num(pick(item, 'pricePerKm')),
    minCharge: num(pick(item, 'minCharge')),
    status: text(pick(item, 'status'), 'ACTIVE')
  }
}

export function normalizeOrder(item = {}) {
  const origin = addressOf(item, 'origin')
  const destination = addressOf(item, 'destination')
  return {
    ...item,
    id: text(item.id),
    orderNo: text(pick(item, 'orderNo')),
    sourceType: text(pick(item, 'sourceType'), 'MANUAL'),
    siteId: text(pick(item, 'siteId')),
    customerId: text(pick(item, 'customerId')),
    customerName: text(pick(item, 'customerName')),
    origin,
    destination,
    originCity: origin.city,
    destCity: destination.city,
    requiredPickupAt: text(pick(item, 'requiredPickupAt')),
    requiredDeliveryAt: text(pick(item, 'requiredDeliveryAt')),
    isTempControlled: Boolean(item.isTempControlled),
    tempMinC: item.tempMinC === null || item.tempMinC === undefined ? null : num(item.tempMinC),
    tempMaxC: item.tempMaxC === null || item.tempMaxC === undefined ? null : num(item.tempMaxC),
    freightMode: text(pick(item, 'freightMode'), 'BY_WEIGHT'),
    totalQuantity: num(item.totalQuantity),
    totalWeight: num(item.totalWeight),
    totalVolume: num(item.totalVolume),
    packageCount: num(item.packageCount),
    chargeableWeight: item.chargeableWeight === null || item.chargeableWeight === undefined
      ? null : num(item.chargeableWeight),
    freightEstimateAmount: item.freightEstimateAmount === null || item.freightEstimateAmount === undefined
      ? null : num(item.freightEstimateAmount),
    planId: text(pick(item, 'planId')),
    planNo: text(pick(item, 'planNo')),
    shipmentId: text(pick(item, 'shipmentId')),
    shipmentNo: text(pick(item, 'shipmentNo')),
    laneId: text(pick(item, 'laneId')),
    carrierId: text(pick(item, 'carrierId')),
    carrierName: text(pick(item, 'carrierName')),
    status: text(pick(item, 'status'), 'DRAFT'),
    statusLabel: text(pick(item, 'statusLabel')),
    version: num(pick(item, 'version'), 0),
    createdAt: text(pick(item, 'createdAt')),
    updatedAt: text(pick(item, 'updatedAt'))
  }
}

export function normalizeOrderDetail(payload = {}) {
  const order = normalizeOrder(payload.order || payload)
  return {
    order,
    lines: asArray(payload.lines).map((line, index) => ({
      ...line,
      id: text(line.id),
      lineNo: num(pick(line, 'lineNo'), index + 1),
      quantity: num(line.quantity),
      weight: num(line.weight),
      volume: num(line.volume),
      packageCount: num(line.packageCount),
      unitWeight: num(line.unitWeight),
      unitVolume: num(line.unitVolume)
    })),
    plan: payload.plan || null,
    shipment: payload.shipment || null,
    quote: payload.quote || null,
    timeline: asArray(payload.timeline).map(node => ({
      status: text(node.status),
      at: text(pick(node, 'at', 'nodeTime')),
      operator: text(node.operator),
      note: text(node.note)
    }))
  }
}

export function normalizeOrderPage(payload = {}) {
  const page = pageOf(payload, { map: normalizeOrder })
  return { ...page, statusCounts: payload?.statusCounts || countOrders(page.items) }
}

function countOrders(items = []) {
  return items.reduce((counts, item) => {
    counts[item.status] = (counts[item.status] || 0) + 1
    return counts
  }, {})
}

export function normalizeVehicle(item = {}) {
  return {
    ...item,
    id: text(item.id),
    vehicleNo: text(pick(item, 'vehicleNo')),
    vehicleType: text(pick(item, 'vehicleType'), 'VAN'),
    isRefrigerated: Boolean(item.isRefrigerated),
    tempMinC: item.tempMinC === null || item.tempMinC === undefined ? null : num(item.tempMinC),
    tempMaxC: item.tempMaxC === null || item.tempMaxC === undefined ? null : num(item.tempMaxC),
    ratedWeightKg: num(item.ratedWeightKg),
    ratedVolumeM3: num(item.ratedVolumeM3),
    maxLoadRate: num(pick(item, 'maxLoadRate'), 95),
    ownerType: text(pick(item, 'ownerType'), 'SELF'),
    carrierId: text(pick(item, 'carrierId')),
    deviceId: text(pick(item, 'deviceId')),
    siteId: text(pick(item, 'siteId')),
    status: text(pick(item, 'status'), 'AVAILABLE'),
    version: num(pick(item, 'version'), 0)
  }
}

export function normalizeShift(item = {}) {
  return {
    ...item,
    id: text(item.id),
    driverId: text(pick(item, 'driverId')),
    driverName: text(pick(item, 'driverName')),
    shiftDate: text(pick(item, 'shiftDate')),
    startAt: text(pick(item, 'startAt')),
    endAt: text(pick(item, 'endAt')),
    shiftType: text(pick(item, 'shiftType'), 'DAY'),
    vehicleId: text(pick(item, 'vehicleId')),
    maxDrivingMinutes: num(pick(item, 'maxDrivingMinutes'), 480),
    maxContinuousMinutes: num(pick(item, 'maxContinuousMinutes'), 240),
    status: text(pick(item, 'status'), 'PLANNED'),
    version: num(pick(item, 'version'), 0)
  }
}

export function normalizeDispatch(item = {}) {
  return {
    ...item,
    id: text(item.id),
    dispatchNo: text(pick(item, 'dispatchNo')),
    siteId: text(pick(item, 'siteId')),
    dispatchDate: text(pick(item, 'dispatchDate')),
    routeMode: text(pick(item, 'routeMode'), 'SINGLE'),
    vehicleId: text(pick(item, 'vehicleId')),
    vehicleNo: text(pick(item, 'vehicleNo')),
    driverId: text(pick(item, 'driverId')),
    driverName: text(pick(item, 'driverName')),
    driverShiftId: text(pick(item, 'driverShiftId')),
    carrierId: text(pick(item, 'carrierId')),
    isOutsourced: Boolean(item.isOutsourced),
    windowStart: text(pick(item, 'windowStart')),
    windowEnd: text(pick(item, 'windowEnd')),
    plannedDistanceKm: num(pick(item, 'plannedDistanceKm')),
    actualDistanceKm: num(pick(item, 'actualDistanceKm')),
    plannedMinutes: num(pick(item, 'plannedMinutes')),
    drivingMinutes: num(pick(item, 'drivingMinutes')),
    idleMinutes: num(pick(item, 'idleMinutes')),
    waitingMinutes: num(pick(item, 'waitingMinutes')),
    loadWeight: num(item.loadWeight),
    loadVolume: num(item.loadVolume),
    loadRate: num(item.loadRate),
    status: text(pick(item, 'status'), 'DRAFT'),
    statusLabel: text(pick(item, 'statusLabel')),
    reassignCount: num(pick(item, 'reassignCount')),
    version: num(pick(item, 'version'), 0),
    createdAt: text(pick(item, 'createdAt')),
    updatedAt: text(pick(item, 'updatedAt'))
  }
}

export function normalizeDispatchDetail(payload = {}) {
  const dispatch = normalizeDispatch(payload.dispatch || payload)
  const route = payload.route || null
  const stops = asArray(route?.stops || payload.stops).map(stop => ({
    ...stop,
    seq: num(stop.seq),
    lat: num(stop.lat),
    lng: num(stop.lng)
  }))
  return {
    dispatch,
    lines: asArray(payload.lines).map(line => ({
      ...line,
      id: text(line.id),
      orderId: text(line.orderId),
      orderNo: text(line.orderNo),
      shipmentId: text(line.shipmentId),
      shipmentNo: text(line.shipmentNo),
      weight: num(line.weight),
      volume: num(line.volume),
      packageCount: num(line.packageCount),
      // DEF-10：后端派车明细直接返回回写状态时保留布尔原值，缺失则回退 shipments 投影
      assignmentSynced: typeof line.assignmentSynced === 'boolean' ? line.assignmentSynced : undefined
    })),
    route: route ? { ...route, stops } : (stops.length
      ? {
          id: '',
          dispatchId: dispatch.id,
          routeMode: dispatch.routeMode,
          totalDistanceKm: num(dispatch.plannedDistanceKm),
          totalDurationMin: num(dispatch.plannedMinutes),
          stops
        }
      : null),
    segments: asArray(payload.segments),
    shipments: asArray(payload.shipments).map(item => ({
      ...item,
      orderId: text(item.orderId),
      shipmentId: text(item.shipmentId),
      shipmentNo: text(item.shipmentNo),
      status: text(item.status),
      assignmentSynced: Boolean(item.assignmentSynced)
    })),
    reassignLog: asArray(payload.reassignLog)
  }
}

export function normalizeDispatchPage(payload = {}) {
  return pageOf(payload, { map: normalizeDispatch })
}

export function normalizeOptimizeResult(payload = {}) {
  return {
    candidates: asArray(payload.candidates).map(item => ({
      ...item,
      vehicleId: text(item.vehicleId),
      vehicleNo: text(item.vehicleNo),
      driverId: text(item.driverId),
      driverName: text(item.driverName),
      score: num(item.score),
      plannedDistanceKm: num(item.plannedDistanceKm),
      plannedMinutes: num(item.plannedMinutes),
      estimatedCost: num(item.estimatedCost),
      loadRate: num(item.loadRate),
      warnings: asArray(item.warnings),
      stopSequence: asArray(item.stopSequence)
    })),
    rejected: asArray(payload.rejected),
    cacheTtlSeconds: num(payload.cacheTtlSeconds)
  }
}

export function normalizeTrack(payload = {}) {
  const nodes = asArray(payload.nodes).map(node => ({
    nodeType: text(node.nodeType),
    nodeTypeLabel: text(node.nodeTypeLabel),
    location: text(node.location),
    description: text(node.description),
    operator: text(node.operator),
    nodeTime: text(node.nodeTime)
  }))
  const points = asArray(payload.points).map(point => ({
    eventTime: text(point.eventTime),
    lat: num(point.lat),
    lng: num(point.lng),
    speedKph: num(point.speedKph),
    temperatureC: point.temperatureC === null || point.temperatureC === undefined
      ? null : num(point.temperatureC),
    source: text(point.source, 'JT808'),
    isBackfill: Boolean(point.isBackfill)
  }))
  const summary = payload.summary || {}
  return {
    shipmentId: text(payload.shipmentId),
    shipmentNo: text(payload.shipmentNo),
    vehicleNo: text(payload.vehicleNo),
    driverName: text(payload.driverName),
    nodes,
    points,
    summary: {
      distanceKm: num(summary.distanceKm),
      durationMinutes: num(summary.durationMinutes),
      maxSpeedKph: num(summary.maxSpeedKph),
      stopCount: num(summary.stopCount),
      stopMinutes: num(summary.stopMinutes),
      gpsLostWindows: asArray(summary.gpsLostWindows),
      excursionCount: num(summary.excursionCount)
    },
    truncated: Boolean(payload.truncated),
    detailUrl: text(payload.detailUrl)
  }
}

export function normalizeTemperature(payload = {}) {
  return {
    shipmentId: text(payload.shipmentId),
    shipmentNo: text(payload.shipmentNo),
    tempMinC: num(payload.tempMinC),
    tempMaxC: num(payload.tempMaxC),
    minC: payload.minC === null || payload.minC === undefined ? null : num(payload.minC),
    maxC: payload.maxC === null || payload.maxC === undefined ? null : num(payload.maxC),
    avgC: payload.avgC === null || payload.avgC === undefined ? null : num(payload.avgC),
    excursionCount: num(payload.excursionCount),
    excursionWindows: asArray(payload.excursionWindows).map(item => ({
      startedAt: text(pick(item, 'startedAt', 'from')),
      endedAt: text(pick(item, 'endedAt', 'to')),
      minC: num(item.minC),
      maxC: num(item.maxC),
      durationMinutes: num(item.durationMinutes)
    })),
    points: asArray(payload.points).map(item => ({
      eventTime: text(item.eventTime),
      temperatureC: num(item.temperatureC),
      humidityPct: item.humidityPct === null || item.humidityPct === undefined
        ? null : num(item.humidityPct),
      isExcursion: Boolean(item.isExcursion),
      isSampled: Boolean(item.isSampled)
    })),
    hasSensorData: payload.hasSensorData !== false
  }
}

export function normalizeGeofence(item = {}) {
  return {
    ...item,
    id: text(item.id),
    code: text(item.code),
    name: text(item.name),
    siteId: text(item.siteId),
    fenceType: text(item.fenceType, 'CIRCLE'),
    purpose: text(item.purpose),
    centerLat: num(item.centerLat),
    centerLng: num(item.centerLng),
    radiusM: num(item.radiusM),
    polygon: Array.isArray(item.polygon) ? item.polygon : [],
    priority: num(pick(item, 'priority'), 100),
    alertOnEnter: item.alertOnEnter !== false,
    alertOnExit: item.alertOnExit !== false,
    debounceMinutes: num(pick(item, 'debounceMinutes'), 5),
    status: text(pick(item, 'status'), 'ACTIVE'),
    areaSqm: num(item.areaSqm),
    version: num(pick(item, 'version'), 0)
  }
}

export function normalizeAlert(item = {}) {
  return {
    ...item,
    id: text(item.id),
    shipmentId: text(pick(item, 'shipmentId')),
    shipmentNo: text(pick(item, 'shipmentNo')),
    dispatchId: text(pick(item, 'dispatchId')),
    vehicleNo: text(pick(item, 'vehicleNo')),
    driverName: text(pick(item, 'driverName')),
    alertType: text(item.alertType),
    alertTypeLabel: text(pick(item, 'alertTypeLabel')),
    severity: text(pick(item, 'severity'), 'MEDIUM'),
    geofenceId: text(pick(item, 'geofenceId')),
    geofenceName: text(pick(item, 'geofenceName')),
    occurredAt: text(pick(item, 'occurredAt')),
    lat: item.lat === null || item.lat === undefined ? null : num(item.lat),
    lng: item.lng === null || item.lng === undefined ? null : num(item.lng),
    thresholdValue: item.thresholdValue === null || item.thresholdValue === undefined
      ? null : num(item.thresholdValue),
    actualValue: item.actualValue === null || item.actualValue === undefined
      ? null : num(item.actualValue),
    status: text(pick(item, 'status'), 'OPEN'),
    ackedBy: text(pick(item, 'ackedBy')),
    ackedAt: text(pick(item, 'ackedAt')),
    closedAt: text(pick(item, 'closedAt')),
    version: num(pick(item, 'version'), 0)
  }
}

export function normalizeAlertPage(payload = {}) {
  return pageOf(payload, { map: normalizeAlert })
}

export function normalizeRule(item = {}) {
  return {
    ...item,
    id: text(item.id),
    ruleCode: text(item.ruleCode),
    ruleName: text(item.ruleName),
    ruleVersion: num(pick(item, 'ruleVersion'), 1),
    direction: text(pick(item, 'direction'), 'CUSTOMER'),
    partyId: text(pick(item, 'partyId')),
    partyName: text(pick(item, 'partyName')),
    laneId: text(pick(item, 'laneId')),
    freightMode: text(pick(item, 'freightMode'), 'BY_WEIGHT'),
    stairMode: text(pick(item, 'stairMode')),
    volumeWeightRatio: num(pick(item, 'volumeWeightRatio'), 167),
    minCharge: num(pick(item, 'minCharge')),
    currency: text(pick(item, 'currency'), 'CNY'),
    taxRate: num(pick(item, 'taxRate')),
    effectiveFrom: text(pick(item, 'effectiveFrom')),
    effectiveTo: text(pick(item, 'effectiveTo')),
    priority: num(pick(item, 'priority'), 100),
    status: text(pick(item, 'status'), 'DRAFT'),
    version: num(pick(item, 'version'), 0)
  }
}

export function normalizeRate(item = {}) {
  return {
    ...item,
    id: text(item.id),
    seq: num(item.seq),
    lowerBound: num(item.lowerBound),
    upperBound: item.upperBound === null || item.upperBound === undefined ? null : num(item.upperBound),
    unitPrice: num(item.unitPrice),
    baseCharge: num(item.baseCharge),
    rateUnit: text(item.rateUnit, 'KG')
  }
}

export function normalizeSurcharge(item = {}) {
  return {
    ...item,
    id: text(item.id),
    seq: num(item.seq),
    surchargeType: text(item.surchargeType),
    calcMethod: text(item.calcMethod),
    rate: num(item.rate),
    freeMinutes: item.freeMinutes === null || item.freeMinutes === undefined ? null : num(item.freeMinutes),
    freeStops: item.freeStops === null || item.freeStops === undefined ? null : num(item.freeStops),
    minAmount: item.minAmount === null || item.minAmount === undefined ? null : num(item.minAmount),
    maxAmount: item.maxAmount === null || item.maxAmount === undefined ? null : num(item.maxAmount),
    isTaxable: item.isTaxable !== false
  }
}

export function normalizeRuleDetail(payload = {}) {
  return {
    rule: normalizeRule(payload.rule || payload),
    rates: asArray(payload.rates).map(normalizeRate),
    surcharges: asArray(payload.surcharges).map(normalizeSurcharge)
  }
}

export function normalizeCalc(item = {}) {
  return {
    ...item,
    id: text(item.id),
    calcNo: text(item.calcNo),
    direction: text(pick(item, 'direction'), 'CUSTOMER'),
    orderId: text(pick(item, 'orderId')),
    shipmentId: text(pick(item, 'shipmentId')),
    shipmentNo: text(pick(item, 'shipmentNo')),
    partyId: text(pick(item, 'partyId')),
    partyName: text(pick(item, 'partyName')),
    ruleId: text(pick(item, 'ruleId')),
    ruleVersion: num(pick(item, 'ruleVersion'), 1),
    billDate: text(pick(item, 'billDate')),
    actualWeightKg: num(item.actualWeightKg),
    volumeM3: num(item.volumeM3),
    chargeableWeightKg: num(item.chargeableWeightKg),
    distanceKm: num(pick(item, 'distanceKm')),
    baseAmount: num(item.baseAmount),
    minChargeAdjust: num(item.minChargeAdjust),
    surchargeAmount: num(item.surchargeAmount),
    discountAmount: num(item.discountAmount),
    untaxedAmount: num(item.untaxedAmount),
    taxRate: num(item.taxRate),
    taxAmount: num(item.taxAmount),
    totalAmount: num(item.totalAmount),
    currency: text(pick(item, 'currency'), 'CNY'),
    status: text(pick(item, 'status'), 'DRAFT'),
    calcSource: text(pick(item, 'calcSource')),
    version: num(pick(item, 'version'), 0),
    createdAt: text(pick(item, 'createdAt'))
  }
}

export function normalizeCalcLine(item = {}) {
  return {
    seq: num(item.seq),
    lineType: text(item.lineType),
    description: text(item.description),
    quantity: item.quantity === null || item.quantity === undefined ? null : num(item.quantity),
    unit: text(item.unit),
    unitPrice: item.unitPrice === null || item.unitPrice === undefined ? null : num(item.unitPrice),
    rate: item.rate === null || item.rate === undefined ? null : num(item.rate),
    amount: num(item.amount),
    formula: text(item.formula),
    isTaxable: item.isTaxable !== false
  }
}

export function normalizeCalcDetail(payload = {}) {
  const isFlatResult = Boolean(payload.amounts || payload.input)
    || (payload.calcId !== undefined && !payload.calc)
  if (!isFlatResult) {
    return {
      calc: normalizeCalc(payload.calc || payload),
      lines: asArray(payload.lines).map(normalizeCalcLine),
      balanced: payload.balanced !== false,
      linesSum: num(payload.linesSum)
    }
  }
  const result = payload
  const input = result.input || {}
  const amounts = result.amounts || {}
  return {
    calc: normalizeCalc({
      id: result.calcId,
      calcNo: result.calcNo,
      status: result.status || 'DRAFT',
      direction: result.direction,
      ruleId: result.ruleId,
      ruleVersion: result.ruleVersion,
      actualWeightKg: input.actualWeightKg,
      volumeM3: input.volumeM3,
      chargeableWeightKg: input.chargeableWeightKg,
      distanceKm: input.distanceKm,
      baseAmount: amounts.baseAmount,
      minChargeAdjust: amounts.minChargeAdjust,
      surchargeAmount: amounts.surchargeAmount,
      discountAmount: amounts.discountAmount,
      untaxedAmount: amounts.untaxedAmount,
      taxRate: amounts.taxRate,
      taxAmount: amounts.taxAmount,
      totalAmount: amounts.totalAmount,
      currency: amounts.currency
    }),
    lines: asArray(result.lines).map(normalizeCalcLine),
    balanced: true,
    linesSum: num(amounts.untaxedAmount)
  }
}

export function normalizeCalcPage(payload = {}) {
  return pageOf(payload, { map: normalizeCalc })
}

export function normalizeRecon(item = {}) {
  return {
    ...item,
    id: text(item.id),
    reconNo: text(item.reconNo),
    direction: text(pick(item, 'direction'), 'CUSTOMER'),
    partyId: text(pick(item, 'partyId')),
    partyName: text(pick(item, 'partyName')),
    periodStart: text(pick(item, 'periodStart')),
    periodEnd: text(pick(item, 'periodEnd')),
    currency: text(pick(item, 'currency'), 'CNY'),
    lineCount: num(item.lineCount),
    matchedCount: num(item.matchedCount),
    diffCount: num(item.diffCount),
    ourAmount: num(item.ourAmount),
    partyAmount: num(item.partyAmount),
    varianceAmount: num(item.varianceAmount),
    varianceRate: num(item.varianceRate),
    writeOffAmount: num(item.writeOffAmount),
    status: text(pick(item, 'status'), 'DRAFT'),
    postStatus: text(pick(item, 'postStatus'), 'NOT_POSTED'),
    arRef: text(pick(item, 'arRef')),
    apRef: text(pick(item, 'apRef')),
    settlementId: text(pick(item, 'settlementId')),
    version: num(pick(item, 'version'), 0),
    createdAt: text(pick(item, 'createdAt'))
  }
}

export function normalizeReconLine(item = {}) {
  return {
    ...item,
    id: text(item.id),
    calcId: text(pick(item, 'calcId')),
    shipmentId: text(pick(item, 'shipmentId')),
    shipmentNo: text(pick(item, 'shipmentNo')),
    externalWaybillNo: text(pick(item, 'externalWaybillNo')),
    shipDate: text(pick(item, 'shipDate')),
    ourAmount: num(item.ourAmount),
    partyAmount: num(item.partyAmount),
    diffAmount: num(item.diffAmount),
    diffType: text(pick(item, 'diffType')),
    resolution: text(item.resolution),
    resolutionNote: text(pick(item, 'resolutionNote')),
    resolvedBy: text(pick(item, 'resolvedBy')),
    resolvedAt: text(pick(item, 'resolvedAt'))
  }
}

export function normalizeReconDetail(payload = {}) {
  return {
    recon: normalizeRecon(payload.recon || payload),
    lines: asArray(payload.lines).map(normalizeReconLine),
    diffSummary: payload.diffSummary || {}
  }
}

export function normalizeReconPage(payload = {}) {
  return pageOf(payload, { map: normalizeRecon })
}

export { normalizeOrderPage as normalizePage }
