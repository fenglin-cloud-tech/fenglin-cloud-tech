// 本地 mock 传输层：与 /api/scm/** 的 REST 约定同形，返回与真实适配层一致的视图模型
// 通过 VITE_SCM_MOCK、?scmMock=、localStorage fl.scm.mock 或界面开关显式切换
import { createSeed } from './data'
import { evaluationLevel, round2, round4, today } from '../format'

const delay = ms => new Promise(resolve => setTimeout(resolve, ms))

function fail(status, code, message) {
  const error = new Error(message)
  error.status = status
  error.code = code
  return error
}

function splitPath(path) {
  const [rawPath, rawQuery = ''] = path.split('?')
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

function paginate(items, query, defaultSize = 10) {
  const page = Math.max(1, Number(query.page) || 1)
  const size = Math.max(1, Number(query.size) || defaultSize)
  const start = (page - 1) * size
  return {
    items: items.slice(start, start + size),
    total: items.length,
    page,
    size
  }
}

function includesKeyword(keyword, values) {
  if (!keyword) {
    return true
  }
  const text = String(keyword).trim().toLowerCase()
  return values.some(value => String(value || '').toLowerCase().includes(text))
}

export function createMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 90
  const state = clone(seed)

  function supplierOf(id) {
    return state.suppliers.find(item => item.id === id)
  }

  function materialOf(id) {
    return state.materials.find(item => item.id === id)
  }

  function warehouseOf(id) {
    return state.warehouses.find(item => item.id === id)
  }

  function locationOf(id) {
    return state.warehouses.flatMap(item => item.locations || []).find(item => item.id === id)
  }

  function stockOf(materialId, warehouseId) {
    return state.stock.find(item => item.materialId === materialId && item.warehouseId === warehouseId)
  }

  function stockRowView(row) {
    const material = materialOf(row.materialId) || {}
    const warehouse = warehouseOf(row.warehouseId) || {}
    const location = locationOf(row.locationId) || {}
    const available = round2(Number(row.onHand || 0) - Number(row.reserved || 0))
    const safetyStock = Number(row.safetyStock ?? material.safetyStock ?? 0)
    return {
      ...row,
      materialCode: material.code || '',
      materialName: material.name || '',
      spec: material.spec || '',
      unit: material.unit || '',
      category: material.category || '',
      abcClass: material.abcClass || '',
      warehouseName: warehouse.name || '',
      locationCode: location.code || '',
      safetyStock,
      available,
      stockStatus: available <= 0 ? 'OUT_OF_STOCK' : available < safetyStock ? 'BELOW_SAFETY' : 'NORMAL',
      stockValue: round2(Number(row.onHand || 0) * Number(row.movingAvgCost || 0))
    }
  }

  function totalOnHand(materialId) {
    return round2(state.stock
      .filter(item => item.materialId === materialId)
      .reduce((total, item) => total + Number(item.onHand || 0), 0))
  }

  function totalReserved(materialId) {
    return round2(state.stock
      .filter(item => item.materialId === materialId)
      .reduce((total, item) => total + Number(item.reserved || 0), 0))
  }

  function materialView(material) {
    const rows = state.stock.filter(item => item.materialId === material.id)
    const onHand = round2(rows.reduce((total, row) => total + Number(row.onHand || 0), 0))
    const reserved = round2(rows.reduce((total, row) => total + Number(row.reserved || 0), 0))
    const value = rows.reduce((total, row) => total + Number(row.onHand || 0) * Number(row.movingAvgCost || 0), 0)
    const warehouse = warehouseOf(material.defaultWarehouseId)
    return {
      ...material,
      onHand,
      reserved,
      available: round2(onHand - reserved),
      stockValue: round2(value),
      movingAvgCost: onHand > 0 ? round4(value / onHand) : Number(rows[0]?.movingAvgCost || material.standardCost || 0),
      warehouseName: warehouse?.name || '',
      belowSafety: onHand - reserved < Number(material.safetyStock || 0)
    }
  }

  function ensureStock(materialId, warehouseId, locationId) {
    let row = stockOf(materialId, warehouseId)
    if (!row) {
      const material = materialOf(materialId)
      if (!material) {
        throw fail(404, 'FL400404', '物料不存在')
      }
      row = {
        id: nextId('st'),
        materialId,
        warehouseId,
        locationId: locationId || '',
        onHand: 0,
        reserved: 0,
        inTransit: 0,
        movingAvgCost: Number(material.standardCost || 0),
        lastInCost: Number(material.standardCost || 0),
        safetyStock: Number(material.safetyStock || 0),
        updatedAt: nowText()
      }
      state.stock.push(row)
    }
    return row
  }

  function applyInbound({ materialId, warehouseId, locationId, quantity, unitCost, sourceNo, remark }) {
    const qty = Number(quantity)
    if (!(qty > 0)) {
      throw fail(400, 'FL400400', '入库数量必须大于 0')
    }
    const row = ensureStock(materialId, warehouseId, locationId)
    const cost = Number(unitCost) || Number(row.movingAvgCost) || 0
    const beforeQty = Number(row.onHand)
    const beforeValue = beforeQty * Number(row.movingAvgCost || 0)
    row.onHand = round2(beforeQty + qty)
    row.movingAvgCost = round4((beforeValue + qty * cost) / (beforeQty + qty))
    row.lastInCost = round2(cost)
    if (locationId) {
      row.locationId = locationId
    }
    row.updatedAt = nowText()
    const material = materialOf(materialId)
    const movement = {
      id: nextId('mv'),
      no: `MV-${today().replace(/-/g, '')}-${String(state.movements.length + 1).padStart(3, '0')}`,
      type: 'INBOUND',
      date: today(),
      warehouseId,
      materialId,
      quantity: qty,
      unit: material?.unit || '',
      unitCost: cost,
      amount: round2(qty * cost),
      operator: '当前用户',
      sourceNo: sourceNo || '',
      remark: remark || '手工入库',
      status: 'DONE'
    }
    state.movements.unshift(movement)
    return movement
  }

  function applyOutbound({ materialId, warehouseId, quantity, type = 'OUTBOUND', sourceNo, remark }) {
    const qty = Number(quantity)
    if (!(qty > 0)) {
      throw fail(400, 'FL400400', '出库数量必须大于 0')
    }
    const row = stockOf(materialId, warehouseId)
    if (!row) {
      throw fail(400, 'FL400400', '该仓库无此物料库存')
    }
    const available = Number(row.onHand) - Number(row.reserved || 0)
    if (qty > available) {
      throw fail(400, 'FL400001', `可用库存不足，当前可用 ${round2(available)}`)
    }
    row.onHand = round2(Number(row.onHand) - qty)
    row.updatedAt = nowText()
    const material = materialOf(materialId)
    const movement = {
      id: nextId('mv'),
      no: `MV-${today().replace(/-/g, '')}-${String(state.movements.length + 1).padStart(3, '0')}`,
      type,
      date: today(),
      warehouseId,
      materialId,
      quantity: -qty,
      unit: material?.unit || '',
      unitCost: Number(row.movingAvgCost || 0),
      amount: round2(-qty * Number(row.movingAvgCost || 0)),
      operator: '当前用户',
      sourceNo: sourceNo || '',
      remark: remark || '手工出库',
      status: 'DONE'
    }
    state.movements.unshift(movement)
    return movement
  }

  function applyTransfer({ materialId, warehouseId, targetWarehouseId, locationId, quantity, sourceNo, remark }) {
    const qty = Number(quantity)
    if (!(qty > 0)) {
      throw fail(400, 'FL400400', '调拨数量必须大于 0')
    }
    if (warehouseId === targetWarehouseId) {
      throw fail(400, 'FL400400', '调出与调入仓库不能相同')
    }
    const source = stockOf(materialId, warehouseId)
    if (!source) {
      throw fail(400, 'FL400400', '调出仓库无此物料库存')
    }
    const available = Number(source.onHand) - Number(source.reserved || 0)
    if (qty > available) {
      throw fail(400, 'FL400001', `可用库存不足，当前可用 ${round2(available)}`)
    }
    const cost = Number(source.movingAvgCost || 0)
    source.onHand = round2(Number(source.onHand) - qty)
    source.updatedAt = nowText()
    const target = ensureStock(materialId, targetWarehouseId, locationId)
    const beforeValue = Number(target.onHand) * Number(target.movingAvgCost || 0)
    target.onHand = round2(Number(target.onHand) + qty)
    target.movingAvgCost = round4((beforeValue + qty * cost) / Number(target.onHand))
    target.lastInCost = round2(cost)
    target.updatedAt = nowText()
    const material = materialOf(materialId)
    const movement = {
      id: nextId('mv'),
      no: `MV-${today().replace(/-/g, '')}-${String(state.movements.length + 1).padStart(3, '0')}`,
      type: 'TRANSFER',
      date: today(),
      warehouseId,
      targetWarehouseId,
      targetWarehouseName: warehouseOf(targetWarehouseId)?.name || '',
      materialId,
      quantity: qty,
      unit: material?.unit || '',
      unitCost: cost,
      amount: round2(qty * cost),
      operator: '当前用户',
      sourceNo: sourceNo || '',
      remark: remark || '仓库调拨',
      status: 'DONE'
    }
    state.movements.unshift(movement)
    return movement
  }

  function supplierSummary(supplier) {
    const pendingQualifications = (supplier.qualifications || [])
      .filter(item => item.status === 'EXPIRING' || item.status === 'EXPIRED').length
    return {
      id: supplier.id,
      code: supplier.code,
      name: supplier.name,
      shortName: supplier.shortName,
      category: supplier.category,
      grade: supplier.grade,
      status: supplier.status,
      buyer: supplier.buyer,
      paymentTerm: supplier.paymentTerm,
      contactName: supplier.contact?.name || '',
      contactPhone: supplier.contact?.phone || '',
      taxNo: supplier.taxNo,
      performanceScore: supplier.performance?.score || 0,
      performanceLevel: supplier.performance?.level || '',
      performancePeriod: supplier.performance?.period || '',
      onTimeRate: supplier.metrics?.onTimeRate || 0,
      orderCount: supplier.metrics?.orderCount || 0,
      amountYtd: supplier.metrics?.amountYtd || 0,
      pendingQualifications,
      updatedAt: supplier.updatedAt,
      tags: supplier.tags || []
    }
  }

  function orderView(order) {
    const received = (order.lines || []).reduce((total, line) => total + Number(line.receivedQty || 0), 0)
    const ordered = (order.lines || []).reduce((total, line) => total + Number(line.quantity || 0), 0)
    return {
      ...order,
      receivedQuantity: received,
      orderedQuantity: ordered,
      receivedRate: ordered ? received / ordered : 0,
      lineCount: (order.lines || []).length,
      receiptCount: (order.receipts || []).length
    }
  }

  function stocktakeView(plan) {
    const lines = (plan.lines || []).map(line => ({
      ...line,
      diffQty: round2(Number(line.countedQty || 0) - Number(line.bookQty || 0)),
      diffAmount: round2((Number(line.countedQty || 0) - Number(line.bookQty || 0)) * Number(line.cost || 0))
    }))
    const counted = lines.filter(line => plan.status === 'CLOSED' || line.countedQty !== line.bookQty)
    return {
      ...plan,
      lines,
      diffCount: lines.filter(line => line.diffQty !== 0).length,
      diffAmount: round2(lines.reduce((total, line) => total + line.diffAmount, 0)),
      countedLines: counted.length,
      lineCount: lines.length
    }
  }

  function kittingView(order) {
    const warehouse = state.warehouses.find(item => item.name === order.warehouseName)
    const lines = (order.lines || []).map(line => ({
      ...line,
      materialId: state.materials.find(item => item.code === line.materialCode)?.id || '',
      shortageQty: round2(Math.max(0, Number(line.requiredQty || 0) - Number(line.availableQty || 0))),
      shortageRate: Number(line.requiredQty || 0)
        ? round4(Math.max(0, Number(line.requiredQty || 0) - Number(line.availableQty || 0)) / Number(line.requiredQty))
        : 0
    }))
    const shortageLines = lines.filter(line => Number(line.shortageQty) > 0)
    return {
      ...order,
      warehouseId: warehouse?.id || '',
      lines,
      shortageLines,
      lineCount: lines.length,
      shortageCount: shortageLines.length,
      shortageQty: round2(shortageLines.reduce((total, line) => total + line.shortageQty, 0)),
      readiness: lines.length
        ? round4(lines.filter(line => Number(line.shortageQty) === 0).length / lines.length)
        : Number(order.readiness || 0)
    }
  }

  // ---------- 物流与补货视图模型 ----------
  function carrierView(carrier) {
    const lanes = carrier.lanes || []
    return {
      ...carrier,
      laneCount: lanes.length,
      activeLaneCount: lanes.filter(lane => lane.status === 'ACTIVE').length,
      laneSummary: lanes.slice(0, 2).map(lane => `${lane.from} → ${lane.to}`).join('、')
    }
  }

  function planView(plan) {
    const weightRate = Number(plan.capacityTon) ? Number(plan.loadedWeight || 0) / Number(plan.capacityTon) : 0
    const volumeRate = Number(plan.capacityVolume) ? Number(plan.loadedVolume || 0) / Number(plan.capacityVolume) : 0
    const lines = plan.lines || []
    return {
      ...plan,
      lines,
      weightRate: round4(weightRate),
      volumeRate: round4(volumeRate),
      loadRate: round4(Math.max(weightRate, volumeRate)),
      lineCount: lines.length,
      waybillCount: (plan.waybillNos || []).length,
      packages: Number(plan.packages || 0),
      quantityTotal: lines.reduce((total, line) => total + Number(line.quantity || 0), 0)
    }
  }

  const WAYBILL_PROGRESS = {
    CREATED: 0.1,
    PICKED_UP: 0.35,
    IN_TRANSIT: 0.6,
    OUT_FOR_DELIVERY: 0.85,
    SIGNED: 1,
    EXCEPTION: 0.5,
    RETURNED: 1
  }

  function waybillView(waybill) {
    const tracking = (waybill.tracking || []).slice().sort((a, b) => String(a.at).localeCompare(String(b.at)))
    return {
      ...waybill,
      tracking,
      nodeCount: tracking.length,
      latestNode: tracking[tracking.length - 1] || null,
      progress: WAYBILL_PROGRESS[waybill.status] ?? 0
    }
  }

  function freightView(statement) {
    const amount = Number(statement.amount || 0)
    const taxRate = Number(statement.taxRate || 0)
    return {
      ...statement,
      taxAmount: round2(amount * taxRate),
      payable: round2(amount + amount * taxRate),
      diffRate: amount ? round4(Number(statement.diffAmount || 0) / amount) : 0
    }
  }

  function exceptionView(exception) {
    const claimAmount = Number(exception.claimAmount || 0)
    const approvedAmount = Number(exception.approvedAmount || 0)
    return {
      ...exception,
      claimRate: claimAmount ? round4(approvedAmount / claimAmount) : 0,
      nodeCount: (exception.timeline || []).length
    }
  }

  function forecastView(forecast) {
    const history = forecast.history || []
    const rows = forecast.forecast || []
    const historyQty = history.reduce((total, item) => total + Number(item.qty || 0), 0)
    return {
      ...forecast,
      history,
      forecast: rows,
      historyAvg: history.length ? round2(historyQty / history.length) : 0,
      nextQty: rows[0]?.qty || 0,
      nextPeriod: rows[0]?.period || '',
      totalForecast: round2(rows.reduce((total, item) => total + Number(item.qty || 0), 0)),
      accuracyLevel: Number(forecast.accuracy) >= 0.92 ? 'GOOD' : Number(forecast.accuracy) >= 0.85 ? 'WATCH' : 'POOR'
    }
  }

  function policyView(policy) {
    const available = Number(policy.available ?? 0)
    const reorderPoint = Number(policy.reorderPoint || 0)
    const safetyStock = Number(policy.safetyStock || 0)
    const gap = round2(available - reorderPoint)
    const coverageDays = Number(policy.avgDailyDemand) ? round2(available / Number(policy.avgDailyDemand)) : 0
    const risk = available < safetyStock ? 'CRITICAL' : gap < 0 ? 'HIGH' : coverageDays < 14 ? 'MEDIUM' : 'NORMAL'
    return {
      ...policy,
      gap,
      coverageDays,
      risk,
      suggestedSafetyStock: round2(Number(policy.avgDailyDemand || 0) * Number(policy.leadDays || 1)
        * (1 + Number(policy.serviceLevel || 0.95)) * 0.5 + Number(policy.demandStdDev || 0) * 1.65)
    }
  }

  function suggestionView(suggestion) {
    const quantity = Number(suggestion.quantity || 0)
    return {
      ...suggestion,
      quantity,
      coverageDays: Number(suggestion.available || 0) > 0 ? round2(Number(suggestion.available) / Math.max(1, quantity / 30)) : 0,
      gapToReorder: round2(Number(suggestion.reorderPoint || 0) - Number(suggestion.available || 0))
    }
  }

  async function handle(path, { method = 'GET', body, actor = '' } = {}) {
    await delay(latency)
    const { pathname, query } = splitPath(path)
    const verb = String(method || 'GET').toUpperCase()
    const payload = body || {}
    const operator = actor || '当前用户'

    // ---------- 元数据 ----------
    if (pathname === '/api/scm/meta' && verb === 'GET') {
      return clone(state.meta)
    }

    // ---------- 供应商 ----------
    if (pathname === '/api/scm/suppliers' && verb === 'GET') {
      let items = state.suppliers.slice()
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.code, item.name, item.shortName, item.contact?.name, item.taxNo]))
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.category && query.category !== 'ALL') {
        items = items.filter(item => item.category === query.category)
      }
      if (query.grade && query.grade !== 'ALL') {
        items = items.filter(item => item.grade === query.grade)
      }
      items.sort((a, b) => String(b.updatedAt).localeCompare(String(a.updatedAt)))
      const page = paginate(items.map(supplierSummary), query)
      return { ...page, summary: {
        total: state.suppliers.length,
        active: state.suppliers.filter(item => item.status === 'ACTIVE').length,
        pendingReview: state.suppliers.filter(item => item.status === 'PENDING_REVIEW').length,
        frozen: state.suppliers.filter(item => item.status === 'FROZEN').length,
        blacklist: state.suppliers.filter(item => item.status === 'BLACKLIST').length,
        amountYtd: round2(state.suppliers.reduce((total, item) => total + Number(item.metrics?.amountYtd || 0), 0))
      } }
    }

    if (pathname === '/api/scm/suppliers' && verb === 'POST') {
      const name = requireText(payload.name, '供应商名称不能为空')
      const code = payload.code || `SUP-2026-${String(state.suppliers.length + 1).padStart(3, '0')}`
      const supplier = {
        id: nextId('sup'),
        code,
        name,
        shortName: payload.shortName || name.slice(0, 4),
        category: payload.category || 'RAW',
        grade: payload.grade || 'C',
        status: 'DRAFT',
        buyer: payload.buyer || operator,
        paymentTerm: payload.paymentTerm || 'NET_30',
        currency: 'CNY',
        taxNo: payload.taxNo || '',
        address: payload.address || '',
        website: payload.website || '',
        establishedAt: payload.establishedAt || '',
        registeredCapital: Number(payload.registeredCapital || 0),
        contact: {
          name: payload.contactName || '',
          title: payload.contactTitle || '',
          phone: payload.contactPhone || '',
          email: payload.contactEmail || ''
        },
        bank: {
          accountName: payload.bankAccountName || name,
          bankName: payload.bankName || '',
          accountNo: payload.bankAccountNo || ''
        },
        qualifications: (payload.qualifications || []).map((item, index) => ({
          id: `q_new_${index}`,
          name: item.name,
          type: item.type || 'LICENSE',
          issuedAt: item.issuedAt || '',
          expireAt: item.expireAt || '',
          fileName: item.fileName || '',
          fileSize: item.fileSize || '',
          fileType: item.fileType || 'pdf',
          status: item.status || 'VALID',
          uploadedAt: nowText(),
          uploadedBy: operator
        })),
        admission: { submittedAt: '', reviewer: '', reviewedAt: '', comment: '', round: 1 },
        performance: { period: '—', score: 0, level: '', dimensions: { quality: 0, delivery: 0, price: 0, service: 0 }, evaluatedAt: '', evaluator: '', trend: 'FLAT' },
        metrics: { orderCount: 0, amountYtd: 0, onTimeRate: 0, defectRate: 0, avgLeadTimeDays: 0, lastOrderAt: '' },
        tags: ['新建'],
        remark: payload.remark || '',
        createdAt: nowText(),
        updatedAt: nowText()
      }
      state.suppliers.unshift(supplier)
      return clone(supplier)
    }

    const supplierMatch = pathname.match(/^\/api\/scm\/suppliers\/([^/]+)(?:\/(.+))?$/)
    if (supplierMatch) {
      const supplier = supplierOf(supplierMatch[1])
      if (!supplier) {
        if (pathname.endsWith('/evaluations') && verb === 'GET') {
          let items = state.evaluations.slice()
          if (query.level && query.level !== 'ALL') {
            items = items.filter(item => item.level === query.level)
          }
          if (query.keyword) {
            items = items.filter(item => includesKeyword(query.keyword, [item.supplierName, item.period, item.evaluator]))
          }
          return paginate(items, query)
        }
        throw fail(404, 'FL400404', '供应商不存在或已删除')
      }
      const action = supplierMatch[2] || ''

      if (!action && verb === 'GET') {
        return clone({
          ...supplier,
          evaluations: state.evaluations.filter(item => item.supplierId === supplier.id),
          pendingQualificationCount: (supplier.qualifications || [])
            .filter(item => item.status === 'EXPIRING' || item.status === 'EXPIRED').length
        })
      }
      if (!action && verb === 'PUT') {
        Object.assign(supplier, {
          name: payload.name ?? supplier.name,
          shortName: payload.shortName ?? supplier.shortName,
          category: payload.category ?? supplier.category,
          grade: payload.grade ?? supplier.grade,
          buyer: payload.buyer ?? supplier.buyer,
          paymentTerm: payload.paymentTerm ?? supplier.paymentTerm,
          taxNo: payload.taxNo ?? supplier.taxNo,
          address: payload.address ?? supplier.address,
          website: payload.website ?? supplier.website,
          remark: payload.remark ?? supplier.remark,
          contact: {
            name: payload.contactName ?? supplier.contact.name,
            title: payload.contactTitle ?? supplier.contact.title,
            phone: payload.contactPhone ?? supplier.contact.phone,
            email: payload.contactEmail ?? supplier.contact.email
          },
          bank: {
            accountName: payload.bankAccountName ?? supplier.bank.accountName,
            bankName: payload.bankName ?? supplier.bank.bankName,
            accountNo: payload.bankAccountNo ?? supplier.bank.accountNo
          },
          updatedAt: nowText()
        })
        return clone(supplier)
      }
      if (action === 'submit' && verb === 'POST') {
        if (!['DRAFT', 'REJECTED'].includes(supplier.status)) {
          throw fail(409, 'FL400409', '仅草稿或已驳回的供应商可提交准入审核')
        }
        if (!(supplier.qualifications || []).length) {
          throw fail(400, 'FL400402', '请先登记营业执照等资质附件元数据')
        }
        supplier.status = 'PENDING_REVIEW'
        supplier.admission = { ...supplier.admission, submittedAt: nowText(), comment: payload.comment || supplier.admission.comment }
        supplier.updatedAt = nowText()
        return clone(supplier)
      }
      if (action === 'review' && verb === 'POST') {
        if (supplier.status !== 'PENDING_REVIEW') {
          throw fail(409, 'FL400409', '仅待准入审核的供应商可办理审核')
        }
        if (payload.decision === 'APPROVE') {
          supplier.status = 'ACTIVE'
          supplier.grade = payload.grade || supplier.grade
          supplier.category = payload.category || supplier.category
          supplier.admission = {
            ...supplier.admission,
            reviewer: operator,
            reviewedAt: nowText(),
            comment: payload.comment || '准入审核通过'
          }
          if (!supplier.tags?.includes('准入通过')) {
            supplier.tags = [...(supplier.tags || []), '准入通过']
          }
        } else {
          supplier.status = 'REJECTED'
          supplier.admission = {
            ...supplier.admission,
            reviewer: operator,
            reviewedAt: nowText(),
            comment: payload.comment || '准入审核驳回'
          }
        }
        supplier.updatedAt = nowText()
        return clone(supplier)
      }
      if (action === 'freeze' && verb === 'POST') {
        if (supplier.status !== 'ACTIVE') {
          throw fail(409, 'FL400409', '仅合格在册的供应商可冻结')
        }
        supplier.status = 'FROZEN'
        supplier.frozen = { reason: requireText(payload.reason, '请填写冻结原因'), operator, at: nowText() }
        supplier.updatedAt = nowText()
        return clone(supplier)
      }
      if (action === 'unfreeze' && verb === 'POST') {
        if (supplier.status !== 'FROZEN') {
          throw fail(409, 'FL400409', '仅已冻结的供应商可解冻')
        }
        supplier.status = 'ACTIVE'
        supplier.frozen = null
        supplier.updatedAt = nowText()
        return clone(supplier)
      }
      if (action === 'blacklist' && verb === 'POST') {
        if (!['ACTIVE', 'FROZEN'].includes(supplier.status)) {
          throw fail(409, 'FL400409', '仅合格在册或已冻结的供应商可加入黑名单')
        }
        supplier.status = 'BLACKLIST'
        supplier.blacklist = { reason: requireText(payload.reason, '请填写黑名单原因'), operator, at: nowText() }
        supplier.updatedAt = nowText()
        return clone(supplier)
      }
      if (action === 'evaluations' && verb === 'GET') {
        return paginate(state.evaluations.filter(item => item.supplierId === supplier.id), query)
      }
      if (action === 'evaluations' && verb === 'POST') {
        if (supplier.status !== 'ACTIVE') {
          throw fail(409, 'FL400409', '仅合格在册的供应商可发起绩效评估')
        }
        const quality = Number(payload.quality)
        const delivery = Number(payload.delivery)
        const price = Number(payload.price)
        const service = Number(payload.service)
        ;[quality, delivery, price, service].forEach(value => {
          if (!(value >= 0 && value <= 100)) {
            throw fail(400, 'FL400400', '评分维度需在 0-100 之间')
          }
        })
        const score = round2(quality * 0.3 + delivery * 0.3 + price * 0.2 + service * 0.2)
        const level = evaluationLevel(score)
        const evaluation = {
          id: nextId('ev'),
          supplierId: supplier.id,
          supplierName: supplier.name,
          period: requireText(payload.period, '请填写评估周期'),
          quality,
          delivery,
          price,
          service,
          score,
          level,
          evaluator: operator,
          evaluatedAt: nowText(),
          comment: payload.comment || ''
        }
        state.evaluations.unshift(evaluation)
        supplier.performance = {
          period: evaluation.period,
          score,
          level,
          dimensions: { quality, delivery, price, service },
          evaluatedAt: evaluation.evaluatedAt,
          evaluator: operator,
          trend: score > Number(supplier.performance?.score || 0) ? 'UP' : score < Number(supplier.performance?.score || 0) ? 'DOWN' : 'FLAT'
        }
        supplier.grade = level
        supplier.updatedAt = nowText()
        return clone(evaluation)
      }
      throw fail(404, 'FL400404', '供应商接口不存在')
    }

    if (pathname === '/api/scm/suppliers/evaluations' && verb === 'GET') {
      let items = state.evaluations.slice()
      if (query.supplierId) {
        items = items.filter(item => item.supplierId === query.supplierId)
      }
      if (query.level && query.level !== 'ALL') {
        items = items.filter(item => item.level === query.level)
      }
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.supplierName, item.period, item.evaluator]))
      }
      return paginate(items, query)
    }

    // ---------- 采购：请购单 ----------
    if (pathname === '/api/scm/purchase/requisitions' && verb === 'GET') {
      let items = state.requisitions.slice()
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.no, item.department, item.requester, item.purpose]))
      }
      if (query.department && query.department !== 'ALL') {
        items = items.filter(item => item.department === query.department)
      }
      items.sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)))
      const page = paginate(items, query)
      return { ...page, summary: {
        total: state.requisitions.length,
        pending: state.requisitions.filter(item => item.status === 'PENDING_APPROVAL').length,
        approved: state.requisitions.filter(item => item.status === 'APPROVED').length,
        draft: state.requisitions.filter(item => item.status === 'DRAFT').length,
        amount: round2(state.requisitions.reduce((total, item) => total + (item.lines || []).reduce((sum, line) => sum + Number(line.amount || 0), 0), 0))
      } }
    }

    if (pathname === '/api/scm/purchase/requisitions' && verb === 'POST') {
      const lines = (payload.lines || []).map((line, index) => ({
        id: `prl_new_${index}`,
        materialId: line.materialId,
        materialCode: line.materialCode || materialOf(line.materialId)?.code || '',
        materialName: line.materialName || materialOf(line.materialId)?.name || '',
        spec: line.spec || materialOf(line.materialId)?.spec || '',
        unit: line.unit || materialOf(line.materialId)?.unit || '',
        quantity: Number(line.quantity || 0),
        estimatedPrice: Number(line.estimatedPrice || 0),
        amount: round2(Number(line.quantity || 0) * Number(line.estimatedPrice || 0))
      })).filter(line => line.materialId && line.quantity > 0)
      if (!lines.length) {
        throw fail(400, 'FL400400', '请至少填写一行有效请购明细')
      }
      const requisition = {
        id: nextId('pr'),
        no: `PR-2026-${String(state.requisitions.length + 122).padStart(4, '0')}`,
        department: payload.department || state.meta.departments[0],
        requester: payload.requester || operator,
        priority: payload.priority || 'MEDIUM',
        status: 'DRAFT',
        needByDate: payload.needByDate || '',
        createdAt: nowText(),
        submittedAt: '',
        purpose: payload.purpose || '',
        budget: round2(lines.reduce((total, line) => total + line.amount, 0)),
        currency: 'CNY',
        approver: '',
        approvedAt: '',
        comment: payload.comment || '',
        lines
      }
      state.requisitions.unshift(requisition)
      return clone(requisition)
    }

    const requisitionMatch = pathname.match(/^\/api\/scm\/purchase\/requisitions\/([^/]+)(?:\/(.+))?$/)
    if (requisitionMatch) {
      const requisition = state.requisitions.find(item => item.id === requisitionMatch[1])
      if (!requisition) {
        throw fail(404, 'FL400404', '请购单不存在')
      }
      const action = requisitionMatch[2] || ''
      if (!action && verb === 'GET') {
        return clone(requisition)
      }
      if (action === 'submit' && verb === 'POST') {
        if (requisition.status !== 'DRAFT') {
          throw fail(409, 'FL400409', '仅草稿请购单可提交审批')
        }
        requisition.status = 'PENDING_APPROVAL'
        requisition.submittedAt = nowText()
        return clone(requisition)
      }
      if (action === 'approve' && verb === 'POST') {
        if (requisition.status !== 'PENDING_APPROVAL') {
          throw fail(409, 'FL400409', '仅待审批请购单可审批')
        }
        if (payload.decision === 'APPROVE') {
          requisition.status = 'APPROVED'
          requisition.approver = operator
          requisition.approvedAt = nowText()
          requisition.comment = payload.comment || requisition.comment
        } else {
          requisition.status = 'REJECTED'
          requisition.approver = operator
          requisition.approvedAt = nowText()
          requisition.comment = payload.comment || '审批驳回'
        }
        return clone(requisition)
      }
      if (action === 'convert' && verb === 'POST') {
        if (requisition.status !== 'APPROVED') {
          throw fail(409, 'FL400409', '仅已批准请购单可转采购订单')
        }
        requisition.status = 'CONVERTED'
        return clone(requisition)
      }
      throw fail(404, 'FL400404', '请购单接口不存在')
    }

    // ---------- 采购：询价比价 ----------
    if (pathname === '/api/scm/purchase/rfqs' && verb === 'GET') {
      let items = state.rfqs.slice()
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.no, item.title, item.materialSummary, item.buyer]))
      }
      return paginate(items.map(item => ({
        ...item,
        quoteCount: (item.quotes || []).length,
        bestQuote: [...(item.quotes || [])].sort((a, b) => Number(b.score) - Number(a.score))[0] || null
      })), query)
    }

    if (pathname === '/api/scm/purchase/rfqs' && verb === 'POST') {
      const rfq = {
        id: nextId('rfq'),
        no: `RFQ-2026-${String(state.rfqs.length + 43).padStart(4, '0')}`,
        title: requireText(payload.title, '请填写询价主题'),
        materialSummary: payload.materialSummary || '',
        buyer: payload.buyer || operator,
        status: 'DRAFT',
        deadline: payload.deadline || '',
        createdAt: nowText(),
        remark: payload.remark || '',
        awardSupplierId: '',
        awardReason: '',
        quotes: []
      }
      state.rfqs.unshift(rfq)
      return clone(rfq)
    }

    const rfqMatch = pathname.match(/^\/api\/scm\/purchase\/rfqs\/([^/]+)(?:\/(.+))?$/)
    if (rfqMatch) {
      const rfq = state.rfqs.find(item => item.id === rfqMatch[1])
      if (!rfq) {
        throw fail(404, 'FL400404', '询价单不存在')
      }
      const action = rfqMatch[2] || ''
      if (!action && verb === 'GET') {
        return clone({ ...rfq, bestQuote: [...(rfq.quotes || [])].sort((a, b) => Number(b.score) - Number(a.score))[0] || null })
      }
      if (action === 'quotes' && verb === 'POST') {
        const supplier = supplierOf(payload.supplierId)
        if (!supplier) {
          throw fail(400, 'FL400400', '请选择有效供应商')
        }
        if (supplier.status !== 'ACTIVE') {
          throw fail(400, 'FL400403', '该供应商非合格在册状态，不可参与报价')
        }
        const quote = {
          id: nextId('rq'),
          supplierId: supplier.id,
          supplierName: supplier.name,
          unitPrice: Number(payload.unitPrice || 0),
          totalPrice: Number(payload.totalPrice || 0),
          leadTimeDays: Number(payload.leadTimeDays || 0),
          paymentTerm: payload.paymentTerm || supplier.paymentTerm,
          taxRate: Number(payload.taxRate || 0.13),
          validUntil: payload.validUntil || '',
          score: Number(payload.score || supplier.performance?.score || 0),
          remark: payload.remark || '',
          selected: false
        }
        rfq.quotes = [...(rfq.quotes || []), quote]
        if (rfq.status === 'DRAFT') {
          rfq.status = 'OPEN'
        }
        return clone(quote)
      }
      if (action === 'compare' && verb === 'POST') {
        rfq.status = 'COMPARING'
        return clone(rfq)
      }
      if (action === 'award' && verb === 'POST') {
        if (rfq.status === 'AWARDED') {
          throw fail(409, 'FL400409', '该询价单已定标')
        }
        const quote = (rfq.quotes || []).find(item => item.id === payload.quoteId)
        if (!quote) {
          throw fail(400, 'FL400400', '请选择有效报价')
        }
        rfq.quotes = rfq.quotes.map(item => ({ ...item, selected: item.id === quote.id }))
        rfq.status = 'AWARDED'
        rfq.awardSupplierId = quote.supplierId
        rfq.awardReason = requireText(payload.reason, '请填写定标理由')
        return clone(rfq)
      }
      throw fail(404, 'FL400404', '询价接口不存在')
    }

    // ---------- 采购：订单 ----------
    if (pathname === '/api/scm/purchase/orders' && verb === 'GET') {
      let items = state.purchaseOrders.slice()
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.supplierId) {
        items = items.filter(item => item.supplierId === query.supplierId)
      }
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.no, item.supplierName, item.buyer, item.sourceRequisitionNo]))
      }
      items.sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)))
      const page = paginate(items.map(orderView), query)
      return { ...page, summary: {
        total: state.purchaseOrders.length,
        pendingApproval: state.purchaseOrders.filter(item => item.status === 'PENDING_APPROVAL').length,
        approved: state.purchaseOrders.filter(item => item.status === 'APPROVED').length,
        inReceipt: state.purchaseOrders.filter(item => ['APPROVED', 'PARTIAL_RECEIVED'].includes(item.status)).length,
        amount: round2(state.purchaseOrders.reduce((total, item) => total + Number(item.totalAmount || 0), 0))
      } }
    }

    if (pathname === '/api/scm/purchase/orders' && verb === 'POST') {
      const supplier = supplierOf(payload.supplierId)
      if (!supplier) {
        throw fail(400, 'FL400400', '请选择有效供应商')
      }
      if (!['ACTIVE', 'FROZEN'].includes(supplier.status)) {
        throw fail(400, 'FL400403', '供应商未通过准入审核，不可下单')
      }
      const lines = (payload.lines || []).map((line, index) => ({
        id: `pol_new_${index}`,
        materialId: line.materialId,
        materialCode: line.materialCode || materialOf(line.materialId)?.code || '',
        materialName: line.materialName || materialOf(line.materialId)?.name || '',
        spec: line.spec || materialOf(line.materialId)?.spec || '',
        unit: line.unit || materialOf(line.materialId)?.unit || '',
        quantity: Number(line.quantity || 0),
        receivedQty: 0,
        returnedQty: 0,
        unitPrice: Number(line.unitPrice || 0),
        amount: round2(Number(line.quantity || 0) * Number(line.unitPrice || 0)),
        priceSource: line.priceSource || '手工录入'
      })).filter(line => line.materialId && line.quantity > 0)
      if (!lines.length) {
        throw fail(400, 'FL400400', '请至少填写一行有效采购明细')
      }
      const totalAmount = round2(lines.reduce((total, line) => total + line.amount, 0))
      const taxRate = Number(payload.taxRate ?? 0.13)
      const order = {
        id: nextId('po'),
        no: `PO-2026-${String(state.purchaseOrders.length + 89).padStart(4, '0')}`,
        supplierId: supplier.id,
        supplierName: supplier.name,
        status: 'DRAFT',
        orderDate: payload.orderDate || today(),
        expectedDate: payload.expectedDate || '',
        buyer: payload.buyer || operator,
        department: payload.department || state.meta.departments[0],
        warehouseId: payload.warehouseId || 'wh_001',
        warehouseName: warehouseOf(payload.warehouseId || 'wh_001')?.name || '',
        currency: 'CNY',
        taxRate,
        paymentTerm: payload.paymentTerm || supplier.paymentTerm,
        sourceRequisitionNo: payload.sourceRequisitionNo || '',
        totalAmount,
        taxAmount: round2(totalAmount * taxRate),
        amountWithTax: round2(totalAmount * (1 + taxRate)),
        receivedQuantity: 0,
        remark: payload.remark || '',
        createdAt: nowText(),
        lines,
        approvals: [],
        receipts: []
      }
      state.purchaseOrders.unshift(order)
      return clone(orderView(order))
    }

    const orderMatch = pathname.match(/^\/api\/scm\/purchase\/orders\/([^/]+)(?:\/(.+))?$/)
    if (orderMatch) {
      const order = state.purchaseOrders.find(item => item.id === orderMatch[1])
      if (!order) {
        throw fail(404, 'FL400404', '采购订单不存在')
      }
      const action = orderMatch[2] || ''
      if (!action && verb === 'GET') {
        return clone(orderView(order))
      }
      if (action === 'submit' && verb === 'POST') {
        if (order.status !== 'DRAFT') {
          throw fail(409, 'FL400409', '仅草稿采购订单可提交审批')
        }
        order.status = 'PENDING_APPROVAL'
        order.approvals = [
          { node: '采购经理审批', approver: '林清', status: 'PENDING', at: '', comment: '' }
        ]
        return clone(orderView(order))
      }
      if (action === 'approve' && verb === 'POST') {
        if (order.status !== 'PENDING_APPROVAL') {
          throw fail(409, 'FL400409', '仅待审批采购订单可审批')
        }
        if (payload.decision === 'APPROVE') {
          order.status = 'APPROVED'
          order.approvals = (order.approvals || []).map(item => ({
            ...item,
            status: 'APPROVED',
            approver: operator,
            at: nowText(),
            comment: payload.comment || '审批通过'
          }))
        } else {
          order.status = 'REJECTED'
          order.approvals = (order.approvals || []).map(item => ({
            ...item,
            status: 'REJECTED',
            approver: operator,
            at: nowText(),
            comment: payload.comment || '审批驳回'
          }))
        }
        return clone(orderView(order))
      }
      if (action === 'receipts' && verb === 'POST') {
        if (!['APPROVED', 'PARTIAL_RECEIVED'].includes(order.status)) {
          throw fail(409, 'FL400409', '仅已批准或部分收货的采购订单可办理收货')
        }
        const receiptLines = []
        ;(payload.lines || []).forEach(line => {
          const orderLine = (order.lines || []).find(item => item.id === line.lineId || item.materialId === line.materialId)
          const qty = Number(line.quantity || 0)
          if (!orderLine || qty <= 0) {
            return
          }
          const remaining = Number(orderLine.quantity) - Number(orderLine.receivedQty || 0)
          if (qty > remaining) {
            throw fail(400, 'FL400400', `${orderLine.materialName} 收货数量超过未收数量 ${remaining}`)
          }
          applyInbound({
            materialId: orderLine.materialId,
            warehouseId: order.warehouseId,
            locationId: payload.locationId,
            quantity: qty,
            unitCost: orderLine.unitPrice,
            sourceNo: order.no,
            remark: '采购收货入库'
          })
          orderLine.receivedQty = round2(Number(orderLine.receivedQty || 0) + qty)
          receiptLines.push({ materialCode: orderLine.materialCode, materialName: orderLine.materialName, quantity: qty, unit: orderLine.unit })
        })
        if (!receiptLines.length) {
          throw fail(400, 'FL400400', '请填写有效收货数量')
        }
        const receipt = {
          id: nextId('rc'),
          no: `RC-2026-${String(state.purchaseOrders.reduce((total, item) => total + (item.receipts || []).length, 0) + 143).padStart(4, '0')}`,
          type: 'RECEIPT',
          date: payload.date || today(),
          warehouseName: order.warehouseName,
          operator,
          remark: payload.remark || '采购收货',
          lines: receiptLines
        }
        order.receipts = [...(order.receipts || []), receipt]
        const allReceived = (order.lines || []).every(item => Number(item.receivedQty || 0) >= Number(item.quantity))
        order.status = allReceived ? 'RECEIVED' : 'PARTIAL_RECEIVED'
        return clone({ ...orderView(order), receipt })
      }
      if (action === 'returns' && verb === 'POST') {
        if (!(order.receipts || []).length) {
          throw fail(409, 'FL400409', '该采购订单尚无收货记录，无法退货')
        }
        const returnLines = []
        ;(payload.lines || []).forEach(line => {
          const orderLine = (order.lines || []).find(item => item.id === line.lineId || item.materialId === line.materialId)
          const qty = Number(line.quantity || 0)
          if (!orderLine || qty <= 0) {
            return
          }
          const returnable = Number(orderLine.receivedQty || 0) - Number(orderLine.returnedQty || 0)
          if (qty > returnable) {
            throw fail(400, 'FL400400', `${orderLine.materialName} 退货数量超过可退数量 ${returnable}`)
          }
          applyOutbound({
            materialId: orderLine.materialId,
            warehouseId: order.warehouseId,
            quantity: qty,
            type: 'RETURN',
            sourceNo: order.no,
            remark: '采购退货出库'
          })
          orderLine.returnedQty = round2(Number(orderLine.returnedQty || 0) + qty)
          returnLines.push({ materialCode: orderLine.materialCode, materialName: orderLine.materialName, quantity: qty, unit: orderLine.unit })
        })
        if (!returnLines.length) {
          throw fail(400, 'FL400400', '请填写有效退货数量')
        }
        const receipt = {
          id: nextId('rc'),
          no: `RC-2026-${String(state.purchaseOrders.reduce((total, item) => total + (item.receipts || []).length, 0) + 143).padStart(4, '0')}`,
          type: 'RETURN',
          date: payload.date || today(),
          warehouseName: order.warehouseName,
          operator,
          remark: payload.remark || '采购退货',
          lines: returnLines
        }
        order.receipts = [...(order.receipts || []), receipt]
        return clone({ ...orderView(order), receipt })
      }
      throw fail(404, 'FL400404', '采购订单接口不存在')
    }

    if (pathname === '/api/scm/purchase/receipts' && verb === 'GET') {
      const rows = []
      state.purchaseOrders.forEach(order => {
        ;(order.receipts || []).forEach(receipt => {
          rows.push({
            ...receipt,
            orderId: order.id,
            orderNo: order.no,
            supplierName: order.supplierName,
            status: 'CONFIRMED'
          })
        })
      })
      let items = rows
      if (query.type && query.type !== 'ALL') {
        items = items.filter(item => item.type === query.type)
      }
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.no, item.orderNo, item.supplierName, item.operator]))
      }
      items.sort((a, b) => String(b.date).localeCompare(String(a.date)))
      return { ...paginate(items, query), summary: {
        receiptCount: rows.filter(item => item.type === 'RECEIPT').length,
        returnCount: rows.filter(item => item.type === 'RETURN').length,
        pendingOrders: state.purchaseOrders.filter(item => ['APPROVED', 'PARTIAL_RECEIVED'].includes(item.status)).length
      } }
    }

    // ---------- 采购：价格库与历史价 ----------
    if (pathname === '/api/scm/purchase/price-library' && verb === 'GET') {
      let items = state.priceLibrary.slice()
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.materialCode, item.materialName, item.supplierName]))
      }
      if (query.materialId) {
        items = items.filter(item => item.materialId === query.materialId)
      }
      items.sort((a, b) => String(b.updatedAt).localeCompare(String(a.updatedAt)))
      return paginate(items, query, 20)
    }

    if (pathname === '/api/scm/purchase/price-history' && verb === 'GET') {
      const materialId = query.materialId
      const history = state.priceHistory[materialId] || []
      return { materialId, items: clone(history) }
    }

    // ---------- 库存：仓库与库位 ----------
    if (pathname === '/api/scm/inventory/warehouses' && verb === 'GET') {
      return state.warehouses.map(item => {
        const rows = state.stock.filter(row => row.warehouseId === item.id)
        return {
          ...item,
          materialKinds: rows.length,
          stockQty: round2(rows.reduce((total, row) => total + Number(row.onHand || 0), 0)),
          stockValue: round2(rows.reduce((total, row) => total + Number(row.onHand || 0) * Number(row.movingAvgCost || 0), 0)),
          usageRate: item.capacity ? Number(item.used || 0) / Number(item.capacity) : 0
        }
      })
    }

    if (pathname === '/api/scm/inventory/warehouses' && verb === 'POST') {
      const warehouse = {
        id: nextId('wh'),
        code: requireText(payload.code, '请填写仓库编码'),
        name: requireText(payload.name, '请填写仓库名称'),
        type: payload.type || 'RAW',
        manager: payload.manager || operator,
        phone: payload.phone || '',
        address: payload.address || '',
        status: 'ACTIVE',
        capacity: Number(payload.capacity || 0),
        used: 0,
        remark: payload.remark || '',
        locations: []
      }
      state.warehouses.push(warehouse)
      return clone(warehouse)
    }

    const locationMatch = pathname.match(/^\/api\/scm\/inventory\/warehouses\/([^/]+)\/locations$/)
    if (locationMatch && verb === 'POST') {
      const warehouse = warehouseOf(locationMatch[1])
      if (!warehouse) {
        throw fail(404, 'FL400404', '仓库不存在')
      }
      const location = {
        id: nextId('loc'),
        code: requireText(payload.code, '请填写库位编码'),
        name: payload.name || payload.code,
        zone: payload.zone || String(payload.code).slice(0, 1),
        type: payload.type || '货架',
        capacity: Number(payload.capacity || 0),
        used: 0,
        status: 'ACTIVE'
      }
      warehouse.locations = [...(warehouse.locations || []), location]
      return clone(location)
    }

    // ---------- 库存：物料 ----------
    if (pathname === '/api/scm/inventory/materials' && verb === 'GET') {
      let items = state.materials.slice()
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.code, item.name, item.spec, item.supplierName]))
      }
      if (query.category && query.category !== 'ALL') {
        items = items.filter(item => item.category === query.category)
      }
      if (query.abcClass && query.abcClass !== 'ALL') {
        items = items.filter(item => item.abcClass === query.abcClass)
      }
      items.sort((a, b) => String(a.code).localeCompare(String(b.code)))
      return paginate(items.map(materialView), query, 20)
    }

    if (pathname === '/api/scm/inventory/materials' && verb === 'POST') {
      const material = {
        id: nextId('mat'),
        code: requireText(payload.code, '请填写物料编码'),
        name: requireText(payload.name, '请填写物料名称'),
        spec: payload.spec || '',
        category: payload.category || 'RAW',
        unit: payload.unit || '个',
        abcClass: payload.abcClass || 'C',
        safetyStock: Number(payload.safetyStock || 0),
        minOrderQty: Number(payload.minOrderQty || 0),
        leadTimeDays: Number(payload.leadTimeDays || 0),
        standardCost: Number(payload.standardCost || 0),
        status: 'ACTIVE',
        defaultWarehouseId: payload.defaultWarehouseId || 'wh_001',
        supplierId: payload.supplierId || '',
        supplierName: supplierOf(payload.supplierId)?.name || '',
        barcode: payload.barcode || '',
        createdAt: today()
      }
      state.materials.push(material)
      if (Number(payload.initialQuantity || 0) > 0) {
        applyInbound({
          materialId: material.id,
          warehouseId: material.defaultWarehouseId,
          quantity: Number(payload.initialQuantity),
          unitCost: material.standardCost,
          sourceNo: '期初导入',
          remark: '物料期初库存'
        })
      }
      return clone(materialView(material))
    }

    // ---------- 库存：库存与流水 ----------
    if (pathname === '/api/scm/inventory/stock' && verb === 'GET') {
      let rows = state.stock.slice()
      if (query.warehouseId && query.warehouseId !== 'ALL') {
        rows = rows.filter(item => item.warehouseId === query.warehouseId)
      }
      if (query.materialId) {
        rows = rows.filter(item => item.materialId === query.materialId)
      }
      if (query.keyword) {
        rows = rows.filter(item => {
          const material = materialOf(item.materialId) || {}
          return includesKeyword(query.keyword, [material.code, material.name])
        })
      }
      let items = rows.map(stockRowView)
      if (query.stockStatus && query.stockStatus !== 'ALL') {
        items = items.filter(item => item.stockStatus === query.stockStatus)
      }
      items.sort((a, b) => Number(a.available) - Number(b.available))
      const page = paginate(items, query, 20)
      return {
        ...page,
        summary: {
          materialKinds: new Set(state.stock.map(item => item.materialId)).size,
          onHand: round2(state.stock.reduce((total, item) => total + Number(item.onHand || 0), 0)),
          reserved: round2(state.stock.reduce((total, item) => total + Number(item.reserved || 0), 0)),
          stockValue: round2(state.stock.reduce((total, item) => total + Number(item.onHand || 0) * Number(item.movingAvgCost || 0), 0)),
          belowSafety: state.stock.filter(item => {
            const material = materialOf(item.materialId)
            return Number(item.onHand) - Number(item.reserved || 0) < Number(item.safetyStock ?? material?.safetyStock ?? 0)
          }).length
        }
      }
    }

    if (pathname === '/api/scm/inventory/movements' && verb === 'GET') {
      let items = state.movements.slice()
      if (query.type && query.type !== 'ALL') {
        items = items.filter(item => item.type === query.type)
      }
      if (query.warehouseId && query.warehouseId !== 'ALL') {
        items = items.filter(item => item.warehouseId === query.warehouseId || item.targetWarehouseId === query.warehouseId)
      }
      if (query.keyword) {
        items = items.filter(item => {
          const material = materialOf(item.materialId) || {}
          return includesKeyword(query.keyword, [item.no, item.sourceNo, material.code, material.name, item.operator])
        })
      }
      items.sort((a, b) => String(b.date).localeCompare(String(a.date)) || String(b.no).localeCompare(String(a.no)))
      return paginate(items.map(item => {
        const material = materialOf(item.materialId) || {}
        return {
          ...item,
          materialCode: material.code || '',
          materialName: material.name || '',
          spec: material.spec || '',
          warehouseName: warehouseOf(item.warehouseId)?.name || '',
          targetWarehouseName: item.targetWarehouseId ? warehouseOf(item.targetWarehouseId)?.name || '' : ''
        }
      }), query, 20)
    }

    if (pathname === '/api/scm/inventory/movements' && verb === 'POST') {
      const type = payload.type || 'INBOUND'
      if (type === 'INBOUND') {
        return applyInbound({ ...payload, sourceNo: payload.sourceNo })
      }
      if (type === 'OUTBOUND') {
        return applyOutbound({ ...payload })
      }
      if (type === 'TRANSFER') {
        return applyTransfer({ ...payload })
      }
      throw fail(400, 'FL400400', '不支持的库存作业类型')
    }

    // ---------- 库存：盘点 ----------
    if (pathname === '/api/scm/inventory/stocktakes' && verb === 'GET') {
      let items = state.stocktakes.slice()
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.warehouseId && query.warehouseId !== 'ALL') {
        items = items.filter(item => item.warehouseId === query.warehouseId)
      }
      return paginate(items.map(stocktakeView), query)
    }

    if (pathname === '/api/scm/inventory/stocktakes' && verb === 'POST') {
      const warehouse = warehouseOf(payload.warehouseId)
      if (!warehouse) {
        throw fail(400, 'FL400400', '请选择盘点仓库')
      }
      const lines = state.stock
        .filter(item => item.warehouseId === warehouse.id)
        .map((row, index) => {
          const material = materialOf(row.materialId) || {}
          return {
            id: `stl_new_${index}`,
            materialId: row.materialId,
            materialCode: material.code || '',
            materialName: material.name || '',
            unit: material.unit || '',
            bookQty: Number(row.onHand || 0),
            countedQty: 0,
            cost: Number(row.movingAvgCost || 0)
          }
        })
      if (!lines.length) {
        throw fail(400, 'FL400400', '该仓库暂无库存，无法创建盘点单')
      }
      const plan = {
        id: nextId('stk'),
        no: `ST-2026-${String(state.stocktakes.length + 9).padStart(4, '0')}`,
        warehouseId: warehouse.id,
        warehouseName: warehouse.name,
        status: 'DRAFT',
        plannedAt: payload.plannedAt || today(),
        countedAt: '',
        owner: payload.owner || operator,
        remark: payload.remark || '',
        lines
      }
      state.stocktakes.unshift(plan)
      return clone(stocktakeView(plan))
    }

    const stocktakeMatch = pathname.match(/^\/api\/scm\/inventory\/stocktakes\/([^/]+)(?:\/(.+))?$/)
    if (stocktakeMatch) {
      const plan = state.stocktakes.find(item => item.id === stocktakeMatch[1])
      if (!plan) {
        throw fail(404, 'FL400404', '盘点单不存在')
      }
      const action = stocktakeMatch[2] || ''
      if (!action && verb === 'GET') {
        return clone(stocktakeView(plan))
      }
      if (action === 'count' && verb === 'POST') {
        if (plan.status === 'CLOSED') {
          throw fail(409, 'FL400409', '已关闭的盘点单不可修改')
        }
        const entries = payload.lines || []
        entries.forEach(entry => {
          const line = (plan.lines || []).find(item => item.id === entry.lineId || item.materialId === entry.materialId)
          if (line) {
            line.countedQty = Number(entry.countedQty || 0)
          }
        })
        const hasDiff = (plan.lines || []).some(line => Number(line.countedQty || 0) !== Number(line.bookQty || 0))
        plan.status = hasDiff ? 'DIFFERENCE' : 'COUNTING'
        return clone(stocktakeView(plan))
      }
      if (action === 'close' && verb === 'POST') {
        if (plan.status === 'CLOSED') {
          throw fail(409, 'FL400409', '盘点单已关闭')
        }
        ;(plan.lines || []).forEach(line => {
          const diff = round2(Number(line.countedQty || 0) - Number(line.bookQty || 0))
          if (diff === 0) {
            return
          }
          const row = stockOf(line.materialId, plan.warehouseId)
          if (!row) {
            return
          }
          row.onHand = round2(Number(row.onHand) + diff)
          row.updatedAt = nowText()
          const material = materialOf(line.materialId)
          state.movements.unshift({
            id: nextId('mv'),
            no: `MV-${today().replace(/-/g, '')}-${String(state.movements.length + 1).padStart(3, '0')}`,
            type: 'ADJUST',
            date: today(),
            warehouseId: plan.warehouseId,
            materialId: line.materialId,
            quantity: diff,
            unit: material?.unit || line.unit,
            unitCost: Number(line.cost || 0),
            amount: round2(diff * Number(line.cost || 0)),
            operator,
            sourceNo: plan.no,
            remark: '盘点差异调整',
            status: 'DONE'
          })
        })
        plan.status = 'CLOSED'
        plan.countedAt = today()
        return clone(stocktakeView(plan))
      }
      throw fail(404, 'FL400404', '盘点接口不存在')
    }

    // ---------- 库存：预留与预警 ----------
    if (pathname === '/api/scm/inventory/reservations' && verb === 'GET') {
      let items = state.reservations.slice()
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.no, item.materialCode, item.materialName, item.sourceNo, item.requester]))
      }
      items.sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)))
      return paginate(items, query)
    }

    if (pathname === '/api/scm/inventory/reservations' && verb === 'POST') {
      const material = materialOf(payload.materialId)
      if (!material) {
        throw fail(400, 'FL400400', '请选择物料')
      }
      const warehouseId = payload.warehouseId || material.defaultWarehouseId
      const row = stockOf(material.id, warehouseId)
      if (!row) {
        throw fail(400, 'FL400400', '该仓库无此物料库存')
      }
      const qty = Number(payload.quantity || 0)
      const available = Number(row.onHand) - Number(row.reserved || 0)
      if (!(qty > 0)) {
        throw fail(400, 'FL400400', '预留数量必须大于 0')
      }
      if (qty > available) {
        throw fail(400, 'FL400001', `可用库存不足，当前可用 ${round2(available)}`)
      }
      row.reserved = round2(Number(row.reserved || 0) + qty)
      row.updatedAt = nowText()
      const reservation = {
        id: nextId('rs'),
        no: `RS-2026-${String(state.reservations.length + 52).padStart(4, '0')}`,
        materialId: material.id,
        materialCode: material.code,
        materialName: material.name,
        warehouseId,
        warehouseName: warehouseOf(warehouseId)?.name || '',
        quantity: qty,
        sourceType: payload.sourceType || '生产工单',
        sourceNo: payload.sourceNo || '',
        status: 'ACTIVE',
        requester: payload.requester || operator,
        createdAt: nowText(),
        requiredAt: payload.requiredAt || ''
      }
      state.reservations.unshift(reservation)
      return clone(reservation)
    }

    const reservationMatch = pathname.match(/^\/api\/scm\/inventory\/reservations\/([^/]+)\/release$/)
    if (reservationMatch && verb === 'POST') {
      const reservation = state.reservations.find(item => item.id === reservationMatch[1])
      if (!reservation) {
        throw fail(404, 'FL400404', '预留记录不存在')
      }
      if (reservation.status !== 'ACTIVE') {
        throw fail(409, 'FL400409', '仅占用中的预留可释放')
      }
      const row = stockOf(reservation.materialId, reservation.warehouseId)
      if (row) {
        row.reserved = round2(Math.max(0, Number(row.reserved || 0) - Number(reservation.quantity || 0)))
        row.updatedAt = nowText()
      }
      reservation.status = 'RELEASED'
      return clone(reservation)
    }

    if (pathname === '/api/scm/inventory/alerts' && verb === 'GET') {
      const items = state.stock.map(stockRowView)
        .filter(row => row.available < row.safetyStock)
        .map(row => ({
          ...row,
          shortage: round2(Math.max(0, row.safetyStock - row.available)),
          level: row.available <= 0 ? 'CRITICAL' : row.available < row.safetyStock * 0.5 ? 'HIGH' : 'MEDIUM'
        }))
        .sort((a, b) => Number(b.shortage) - Number(a.shortage))
      return {
        items,
        summary: {
          total: items.length,
          critical: items.filter(item => item.level === 'CRITICAL').length,
          high: items.filter(item => item.level === 'HIGH').length,
          shortageValue: round2(items.reduce((total, item) => total + Number(item.shortage) * Number(item.movingAvgCost || 0), 0))
        }
      }
    }

    if (pathname === '/api/scm/inventory/valuation' && verb === 'GET') {
      const rows = state.materials.map(material => {
        const stockRows = state.stock.filter(item => item.materialId === material.id)
        const quantity = round2(stockRows.reduce((total, row) => total + Number(row.onHand || 0), 0))
        const value = stockRows.reduce((total, row) => total + Number(row.onHand || 0) * Number(row.movingAvgCost || 0), 0)
        return {
          materialId: material.id,
          materialCode: material.code,
          materialName: material.name,
          spec: material.spec,
          unit: material.unit,
          quantity,
          stockValue: round2(value),
          movingAvgCost: quantity > 0 ? round4(value / quantity) : Number(material.standardCost || 0),
          lastInCost: Number(stockRows[0]?.lastInCost || material.standardCost || 0),
          standardCost: Number(material.standardCost || 0),
          varianceRate: material.standardCost
            ? round4((quantity > 0 ? value / quantity : 0) - Number(material.standardCost)) / Number(material.standardCost)
            : 0
        }
      })
      return { items: rows, summary: {
        totalValue: round2(rows.reduce((total, row) => total + row.stockValue, 0)),
        materialCount: rows.length,
        aboveStandard: rows.filter(row => row.movingAvgCost > row.standardCost).length
      } }
    }

    // ---------- 物流与运输：承运商与线路 ----------
    if (pathname === '/api/scm/logistics/carriers' && verb === 'GET') {
      let items = state.carriers.slice()
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.mode && query.mode !== 'ALL') {
        items = items.filter(item => (item.modes || []).includes(query.mode))
      }
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.code, item.name, item.shortName, item.contact]))
      }
      items.sort((a, b) => Number(b.monthAmount || 0) - Number(a.monthAmount || 0))
      const page = paginate(items.map(carrierView), query)
      return { ...page, summary: {
        total: state.carriers.length,
        active: state.carriers.filter(item => item.status === 'ACTIVE').length,
        trial: state.carriers.filter(item => item.status === 'TRIAL').length,
        laneCount: state.carriers.reduce((total, item) => total + (item.lanes || []).length, 0),
        monthAmount: round2(state.carriers.reduce((total, item) => total + Number(item.monthAmount || 0), 0)),
        avgOnTimeRate: state.carriers.length
          ? round4(state.carriers.reduce((total, item) => total + Number(item.onTimeRate || 0), 0) / state.carriers.length)
          : 0
      } }
    }

    const carrierMatch = pathname.match(/^\/api\/scm\/logistics\/carriers\/([^/]+)(?:\/(.+))?$/)
    if (carrierMatch) {
      const carrier = state.carriers.find(item => item.id === carrierMatch[1])
      if (!carrier) {
        throw fail(404, 'FL400404', '承运商不存在')
      }
      const action = carrierMatch[2] || ''
      if (!action && verb === 'GET') {
        return clone(carrierView(carrier))
      }
      if (action === 'lanes' && verb === 'GET') {
        return clone(carrier.lanes || [])
      }
      if (action === 'lanes' && verb === 'POST') {
        if (carrier.status === 'SUSPENDED') {
          throw fail(409, 'FL400409', '已停用的承运商不可新增线路')
        }
        const code = requireText(payload.code, '请填写线路编码')
        if ((carrier.lanes || []).some(item => item.code === code)) {
          throw fail(409, 'FL400409', `线路编码 ${code} 已存在`)
        }
        const lane = {
          id: nextId('ln'),
          code,
          from: requireText(payload.from, '请填写起运地'),
          to: requireText(payload.to, '请填写目的地'),
          mode: payload.mode || 'FTL',
          distanceKm: Number(payload.distanceKm || 0),
          transitHours: Number(payload.transitHours || 0),
          basePrice: Number(payload.basePrice || 0),
          pricePerKg: Number(payload.pricePerKg || 0),
          minCharge: Number(payload.minCharge || 0),
          capacityTon: Number(payload.capacityTon || 0),
          tempControl: Boolean(payload.tempControl),
          status: 'ACTIVE'
        }
        carrier.lanes = [...(carrier.lanes || []), lane]
        return clone(lane)
      }
      if (action === 'status' && verb === 'PUT') {
        const next = String(payload.status || '').toUpperCase()
        if (!['ACTIVE', 'TRIAL', 'SUSPENDED'].includes(next)) {
          throw fail(400, 'FL400400', '承运商状态仅支持 ACTIVE / TRIAL / SUSPENDED')
        }
        carrier.status = next
        return clone(carrierView(carrier))
      }
      throw fail(404, 'FL400404', '承运商接口不存在')
    }

    // ---------- 物流与运输：运输计划与配载 ----------
    if (pathname === '/api/scm/logistics/plans' && verb === 'GET') {
      let items = state.transportPlans.slice()
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.carrierId && query.carrierId !== 'ALL') {
        items = items.filter(item => item.carrierId === query.carrierId)
      }
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.no, item.carrierName, item.from, item.to, item.vehicleNo, item.driver]))
      }
      items.sort((a, b) => String(b.planDate).localeCompare(String(a.planDate)) || String(b.no).localeCompare(String(a.no)))
      const page = paginate(items.map(planView), query)
      const views = state.transportPlans.map(planView)
      return { ...page, summary: {
        total: views.length,
        pending: views.filter(item => ['DRAFT', 'LOADING'].includes(item.status)).length,
        inTransit: views.filter(item => ['DISPATCHED', 'IN_TRANSIT'].includes(item.status)).length,
        delivered: views.filter(item => item.status === 'DELIVERED').length,
        loadRate: views.length ? round4(views.reduce((total, item) => total + item.loadRate, 0) / views.length) : 0,
        freight: round2(views.reduce((total, item) => total + Number(item.freight || 0), 0))
      } }
    }

    if (pathname === '/api/scm/logistics/plans' && verb === 'POST') {
      const carrier = state.carriers.find(item => item.id === payload.carrierId)
      if (!carrier) {
        throw fail(400, 'FL400400', '请选择有效承运商')
      }
      const lane = (carrier.lanes || []).find(item => item.code === payload.laneCode)
      if (!lane) {
        throw fail(400, 'FL400400', '请选择该承运商下的有效线路')
      }
      const planDate = requireText(payload.planDate, '请填写计划日期')
      const plan = {
        id: nextId('tp'),
        no: `PL-${planDate.replace(/-/g, '')}-${String(state.transportPlans.length + 1).padStart(2, '0')}`,
        carrierId: carrier.id,
        carrierName: carrier.name,
        laneCode: lane.code,
        from: payload.from || lane.from,
        to: payload.to || lane.to,
        mode: lane.mode,
        status: 'DRAFT',
        planDate,
        departAt: payload.departAt || '',
        arriveAt: payload.arriveAt || '',
        vehicleNo: payload.vehicleNo || '',
        driver: payload.driver || '',
        driverPhone: payload.driverPhone || '',
        capacityTon: Number(payload.capacityTon || lane.capacityTon || 0),
        loadedWeight: 0,
        capacityVolume: 0,
        loadedVolume: 0,
        packages: 0,
        freight: 0,
        waybillNos: [],
        remark: payload.remark || '',
        lines: (payload.lines || []).map((line, index) => ({
          id: `tpl_new_${index}`,
          sourceNo: line.sourceNo || '',
          materialCode: line.materialCode || '',
          materialName: line.materialName || '',
          quantity: Number(line.quantity || 0),
          unit: line.unit || '',
          weight: Number(line.weight || 0),
          volume: Number(line.volume || 0),
          toWarehouse: line.toWarehouse || payload.to || lane.to
        }))
      }
      plan.loadedWeight = plan.lines.reduce((total, line) => total + Number(line.weight || 0), 0)
      plan.loadedVolume = plan.lines.reduce((total, line) => total + Number(line.volume || 0), 0)
      state.transportPlans.unshift(plan)
      return clone(planView(plan))
    }

    const planMatch = pathname.match(/^\/api\/scm\/logistics\/plans\/([^/]+)(?:\/(.+))?$/)
    if (planMatch) {
      const plan = state.transportPlans.find(item => item.id === planMatch[1])
      if (!plan) {
        throw fail(404, 'FL400404', '运输计划不存在')
      }
      const action = planMatch[2] || ''
      if (!action && verb === 'GET') {
        return clone(planView(plan))
      }
      if (action === 'dispatch' && verb === 'POST') {
        if (!['DRAFT', 'LOADING'].includes(plan.status)) {
          throw fail(409, 'FL400409', '仅待配载或配载中的运输计划可发运')
        }
        plan.status = 'DISPATCHED'
        const related = state.waybills.filter(item => item.planId === plan.id)
        if (related.length) {
          related.forEach(waybill => {
            if (waybill.status === 'CREATED') {
              waybill.status = 'PICKED_UP'
              waybill.tracking = [...(waybill.tracking || []), {
                at: nowText(),
                code: 'PICKED_UP',
                node: '已揽收',
                location: plan.from,
                operator: `${plan.carrierName} ${plan.driver || '调度'}`,
                description: `运输计划 ${plan.no} 已发运，车辆 ${plan.vehicleNo || '待定'} 完成装车`
              }]
            }
          })
          plan.waybillNos = related.map(item => item.no)
        } else {
          const no = `WB-${String(plan.planDate).replace(/-/g, '')}-${String(state.waybills.length + 1).padStart(2, '0')}`
          state.waybills.unshift({
            id: nextId('wb'),
            no,
            planId: plan.id,
            planNo: plan.no,
            carrierId: plan.carrierId,
            carrierName: plan.carrierName,
            laneCode: plan.laneCode,
            mode: plan.mode,
            status: 'PICKED_UP',
            sender: plan.from,
            senderContact: '',
            receiver: plan.to,
            consignee: '',
            consigneePhone: '',
            pieces: plan.lines.length,
            weight: plan.loadedWeight,
            volume: plan.loadedVolume,
            freight: plan.freight,
            insured: false,
            insuranceFee: 0,
            signedAt: '',
            signer: '',
            estimatedArrival: plan.arriveAt,
            createdAt: nowText(),
            remark: '由运输计划发运自动生成',
            tracking: [{ at: nowText(), code: 'PICKED_UP', node: '已揽收', location: plan.from, operator: '系统', description: `运输计划 ${plan.no} 发运` }]
          })
          plan.waybillNos = [no]
        }
        return clone(planView(plan))
      }
      throw fail(404, 'FL400404', '运输计划接口不存在')
    }

    // ---------- 物流与运输：运单与轨迹 ----------
    if (pathname === '/api/scm/logistics/waybills' && verb === 'GET') {
      let items = state.waybills.slice()
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.carrierId && query.carrierId !== 'ALL') {
        items = items.filter(item => item.carrierId === query.carrierId)
      }
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.no, item.planNo, item.carrierName, item.sender, item.receiver, item.consignee]))
      }
      items.sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)))
      const page = paginate(items.map(waybillView), query)
      const views = state.waybills.map(waybillView)
      return { ...page, summary: {
        total: views.length,
        inTransit: views.filter(item => ['PICKED_UP', 'IN_TRANSIT', 'OUT_FOR_DELIVERY'].includes(item.status)).length,
        signed: views.filter(item => item.status === 'SIGNED').length,
        exception: views.filter(item => item.status === 'EXCEPTION').length,
        freight: round2(views.reduce((total, item) => total + Number(item.freight || 0), 0))
      } }
    }

    const waybillMatch = pathname.match(/^\/api\/scm\/logistics\/waybills\/([^/]+)(?:\/(.+))?$/)
    if (waybillMatch) {
      const waybill = state.waybills.find(item => item.id === waybillMatch[1])
      if (!waybill) {
        throw fail(404, 'FL400404', '运单不存在')
      }
      const action = waybillMatch[2] || ''
      if (!action && verb === 'GET') {
        return clone(waybillView(waybill))
      }
      if (action === 'advance' && verb === 'POST') {
        const next = {
          CREATED: { code: 'PICKED_UP', node: '已揽收', description: '承运商完成揽收，货物离开发货仓' },
          PICKED_UP: { code: 'IN_TRANSIT', node: '运输中', description: '货物已进入干线运输' },
          IN_TRANSIT: { code: 'OUT_FOR_DELIVERY', node: '派送中', description: '到达目的地网点，开始派送' },
          OUT_FOR_DELIVERY: { code: 'SIGNED', node: '已签收', description: '收货方确认签收' }
        }[waybill.status]
        if (!next) {
          throw fail(409, 'FL400409', '运单已签收、异常或退回，无法继续推进节点')
        }
        waybill.tracking = [...(waybill.tracking || []), {
          at: nowText(),
          code: next.code,
          node: next.node,
          location: next.code === 'SIGNED' ? waybill.receiver : waybill.receiver,
          operator: payload.operator || operator,
          description: payload.description || next.description
        }]
        waybill.status = next.code
        if (next.code === 'SIGNED') {
          waybill.signedAt = nowText()
          waybill.signer = payload.signer || waybill.consignee || '收货人'
        }
        return clone(waybillView(waybill))
      }
      if (action === 'sign' && verb === 'POST') {
        if (!['PICKED_UP', 'IN_TRANSIT', 'OUT_FOR_DELIVERY'].includes(waybill.status)) {
          throw fail(409, 'FL400409', '仅已揽收、运输中或派送中的运单可签收')
        }
        waybill.status = 'SIGNED'
        waybill.signedAt = nowText()
        waybill.signer = payload.signer || waybill.consignee || '收货人'
        waybill.tracking = [...(waybill.tracking || []), {
          at: nowText(),
          code: 'SIGNED',
          node: '已签收',
          location: waybill.receiver,
          operator: waybill.signer,
          description: payload.remark || '收货方确认签收，回单已上传'
        }]
        return clone(waybillView(waybill))
      }
      throw fail(404, 'FL400404', '运单接口不存在')
    }

    // ---------- 物流与运输：运费与结算对账 ----------
    if (pathname === '/api/scm/logistics/freight-statements' && verb === 'GET') {
      let items = state.freightStatements.slice()
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.carrierId && query.carrierId !== 'ALL') {
        items = items.filter(item => item.carrierId === query.carrierId)
      }
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.no, item.carrierName, item.period]))
      }
      items.sort((a, b) => String(b.period).localeCompare(String(a.period)) || String(b.no).localeCompare(String(a.no)))
      const page = paginate(items.map(freightView), query)
      const views = state.freightStatements.map(freightView)
      return { ...page, summary: {
        total: views.length,
        pending: views.filter(item => ['PENDING', 'MATCHED'].includes(item.status)).length,
        disputed: views.filter(item => item.status === 'DISPUTED').length,
        amount: round2(views.reduce((total, item) => total + Number(item.amount || 0), 0)),
        diffAmount: round2(views.reduce((total, item) => total + Number(item.diffAmount || 0), 0)),
        paidAmount: round2(views.reduce((total, item) => total + Number(item.paidAmount || 0), 0))
      } }
    }

    const freightMatch = pathname.match(/^\/api\/scm\/logistics\/freight-statements\/([^/]+)\/(confirm|dispute)$/)
    if (freightMatch && verb === 'POST') {
      const statement = state.freightStatements.find(item => item.id === freightMatch[1])
      if (!statement) {
        throw fail(404, 'FL400404', '运费账单不存在')
      }
      if (freightMatch[2] === 'confirm') {
        if (statement.status === 'SETTLED') {
          throw fail(409, 'FL400409', '该账单已结算，无需重复确认')
        }
        statement.status = 'CONFIRMED'
        statement.confirmedBy = operator
        statement.confirmedAt = nowText()
        statement.diffAmount = 0
        return clone(freightView(statement))
      }
      if (!['PENDING', 'MATCHED', 'CONFIRMED'].includes(statement.status)) {
        throw fail(409, 'FL400409', '仅待对账、已匹配或已确认的账单可提出差异')
      }
      statement.status = 'DISPUTED'
      statement.remark = `${statement.remark}${statement.remark ? '；' : ''}差异申诉：${payload.reason || '计费重量与系统不符'}（${operator}）`
      return clone(freightView(statement))
    }

    // ---------- 物流与运输：异常与赔付 ----------
    if (pathname === '/api/scm/logistics/exceptions' && verb === 'GET') {
      let items = state.logisticsExceptions.slice()
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.type && query.type !== 'ALL') {
        items = items.filter(item => item.type === query.type)
      }
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.no, item.waybillNo, item.carrierName, item.description, item.owner]))
      }
      items.sort((a, b) => String(b.occurredAt).localeCompare(String(a.occurredAt)))
      const page = paginate(items.map(exceptionView), query)
      const views = state.logisticsExceptions.map(exceptionView)
      return { ...page, summary: {
        total: views.length,
        open: views.filter(item => item.status === 'OPEN').length,
        processing: views.filter(item => ['PROCESSING', 'CLAIMING'].includes(item.status)).length,
        closed: views.filter(item => item.status === 'CLOSED').length,
        claimAmount: round2(views.reduce((total, item) => total + Number(item.claimAmount || 0), 0)),
        approvedAmount: round2(views.reduce((total, item) => total + Number(item.approvedAmount || 0), 0))
      } }
    }

    if (pathname === '/api/scm/logistics/exceptions' && verb === 'POST') {
      const waybillNo = requireText(payload.waybillNo, '请填写关联运单号')
      const waybill = state.waybills.find(item => item.no === waybillNo)
      const exception = {
        id: nextId('ex'),
        no: `LX-2026-${String(state.logisticsExceptions.length + 32).padStart(4, '0')}`,
        waybillNo,
        carrierName: waybill?.carrierName || payload.carrierName || '',
        type: payload.type || 'DELAY',
        level: payload.level || 'MEDIUM',
        status: 'OPEN',
        occurredAt: payload.occurredAt || nowText(),
        location: payload.location || '',
        description: requireText(payload.description, '请填写异常描述'),
        cargoValue: Number(payload.cargoValue || 0),
        claimAmount: Number(payload.claimAmount || 0),
        approvedAmount: 0,
        owner: payload.owner || operator,
        handledAt: '',
        resolution: '',
        timeline: [{ at: nowText(), node: '异常上报', operator, description: payload.description }]
      }
      state.logisticsExceptions.unshift(exception)
      if (waybill) {
        waybill.status = 'EXCEPTION'
        waybill.tracking = [...(waybill.tracking || []), {
          at: nowText(),
          code: 'EXCEPTION',
          node: '运输异常',
          location: exception.location,
          operator,
          description: exception.description
        }]
      }
      return clone(exceptionView(exception))
    }

    const exceptionMatch = pathname.match(/^\/api\/scm\/logistics\/exceptions\/([^/]+)\/(handle|claim)$/)
    if (exceptionMatch && verb === 'POST') {
      const exception = state.logisticsExceptions.find(item => item.id === exceptionMatch[1])
      if (!exception) {
        throw fail(404, 'FL400404', '异常单不存在')
      }
      if (exception.status === 'CLOSED') {
        throw fail(409, 'FL400409', '该异常已结案，无法继续处理')
      }
      if (exceptionMatch[2] === 'handle') {
        exception.status = payload.close ? 'CLOSED' : 'PROCESSING'
        exception.resolution = payload.resolution || exception.resolution
        exception.handledAt = nowText()
        exception.timeline = [...(exception.timeline || []), {
          at: nowText(),
          node: payload.close ? '结案' : '处理中',
          operator,
          description: payload.resolution || '承运商已受理并安排处理'
        }]
        return clone(exceptionView(exception))
      }
      const approvedAmount = Number(payload.approvedAmount || 0)
      exception.approvedAmount = approvedAmount
      exception.status = payload.close || approvedAmount > 0 ? 'CLAIMING' : 'PROCESSING'
      exception.resolution = payload.resolution || exception.resolution
      exception.handledAt = nowText()
      exception.timeline = [...(exception.timeline || []), {
        at: nowText(),
        node: '赔付核定',
        operator,
        description: `核定赔付 ${approvedAmount} 元${payload.resolution ? `：${payload.resolution}` : ''}`
      }]
      if (payload.close) {
        exception.status = 'CLOSED'
      }
      return clone(exceptionView(exception))
    }

    // ---------- 需求计划与补货：需求预测 ----------
    if (pathname === '/api/scm/replenishment/forecast' && verb === 'GET') {
      let items = state.demandForecasts.slice()
      if (query.abcClass && query.abcClass !== 'ALL') {
        items = items.filter(item => item.abcClass === query.abcClass)
      }
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.materialCode, item.materialName, item.warehouseName]))
      }
      items.sort((a, b) => Number(a.accuracy) - Number(b.accuracy))
      const page = paginate(items.map(forecastView), query)
      const views = state.demandForecasts.map(forecastView)
      return { ...page, summary: {
        total: views.length,
        avgAccuracy: views.length
          ? round4(views.reduce((total, item) => total + Number(item.accuracy || 0), 0) / views.length)
          : 0,
        belowTarget: views.filter(item => Number(item.accuracy) < 0.9).length,
        good: views.filter(item => item.accuracyLevel === 'GOOD').length,
        nextPeriodQty: round2(views.reduce((total, item) => total + Number(item.nextQty || 0), 0))
      } }
    }

    // ---------- 需求计划与补货：安全库存与服务水平 ----------
    if (pathname === '/api/scm/replenishment/policies' && verb === 'GET') {
      let items = state.replenishPolicies.slice()
      if (query.abcClass && query.abcClass !== 'ALL') {
        items = items.filter(item => item.abcClass === query.abcClass)
      }
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.materialCode, item.materialName, item.warehouseName]))
      }
      items.sort((a, b) => Number(b.serviceLevel) - Number(a.serviceLevel) || String(a.materialCode).localeCompare(String(b.materialCode)))
      const page = paginate(items.map(policyView), query)
      const views = state.replenishPolicies.map(policyView)
      return { ...page, summary: {
        total: views.length,
        critical: views.filter(item => item.risk === 'CRITICAL').length,
        high: views.filter(item => item.risk === 'HIGH').length,
        avgServiceLevel: views.length
          ? round4(views.reduce((total, item) => total + Number(item.serviceLevel || 0), 0) / views.length)
          : 0,
        safetyStockValue: round2(views.reduce((total, item) => total + Number(item.safetyStock || 0), 0))
      } }
    }

    const policyMatch = pathname.match(/^\/api\/scm\/replenishment\/policies\/([^/]+)$/)
    if (policyMatch && verb === 'PUT') {
      const policy = state.replenishPolicies.find(item => item.id === policyMatch[1])
      if (!policy) {
        throw fail(404, 'FL400404', '库存策略不存在')
      }
      const serviceLevel = Number(payload.serviceLevel ?? policy.serviceLevel)
      if (!(serviceLevel > 0 && serviceLevel < 1)) {
        throw fail(400, 'FL400400', '服务水平需在 0 与 1 之间')
      }
      Object.assign(policy, {
        policy: payload.policy || policy.policy,
        safetyStock: Number(payload.safetyStock ?? policy.safetyStock),
        serviceLevel,
        leadDays: Number(payload.leadDays ?? policy.leadDays),
        maxStock: Number(payload.maxStock ?? policy.maxStock),
        reviewCycleDays: Number(payload.reviewCycleDays ?? policy.reviewCycleDays),
        updatedAt: nowText(),
        updatedBy: operator
      })
      policy.reorderPoint = round2(Number(policy.avgDailyDemand || 0) * Number(policy.leadDays || 0) + Number(policy.safetyStock || 0))
      return clone(policyView(policy))
    }

    // ---------- 需求计划与补货：补货与调拨建议 ----------
    if (pathname === '/api/scm/replenishment/suggestions' && verb === 'GET') {
      let items = state.replenishSuggestions.slice()
      if (query.type && query.type !== 'ALL') {
        items = items.filter(item => item.type === query.type)
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.no, item.materialCode, item.materialName, item.warehouseName, item.reason]))
      }
      items.sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)))
      const page = paginate(items.map(suggestionView), query)
      const views = state.replenishSuggestions.map(suggestionView)
      return { ...page, summary: {
        total: views.length,
        pending: views.filter(item => item.status === 'PENDING').length,
        approved: views.filter(item => item.status === 'APPROVED').length,
        executed: views.filter(item => item.status === 'EXECUTED').length,
        amount: round2(views.reduce((total, item) => total + Number(item.estimatedAmount || 0), 0))
      } }
    }

    if (pathname === '/api/scm/replenishment/suggestions' && verb === 'POST') {
      const material = state.materials.find(item => item.id === payload.materialId)
      if (!material) {
        throw fail(400, 'FL400400', '请选择有效物料')
      }
      const warehouse = state.warehouses.find(item => item.id === (payload.warehouseId || material.defaultWarehouseId))
      const fromWarehouse = state.warehouses.find(item => item.id === payload.fromWarehouseId)
      const stockRows = state.stock.filter(item => item.materialId === material.id
        && (!warehouse || item.warehouseId === warehouse.id))
      const available = round2(stockRows.reduce((total, row) => total
        + Number(row.onHand || 0) - Number(row.reserved || 0), 0))
      const type = payload.type || 'REPLENISH'
      const suggestion = {
        id: nextId('sg'),
        no: `RP-2026-${String(state.replenishSuggestions.length + 82).padStart(4, '0')}`,
        type,
        materialId: material.id,
        materialCode: material.code,
        materialName: material.name,
        unit: material.unit,
        warehouseId: warehouse?.id || '',
        warehouseName: warehouse?.name || '',
        fromWarehouseId: fromWarehouse?.id || '',
        fromWarehouseName: fromWarehouse?.name || '',
        quantity: Number(payload.quantity || 0),
        available,
        safetyStock: Number(material.safetyStock || 0),
        reorderPoint: Number(material.safetyStock || 0) * 2,
        urgency: payload.urgency || 'MEDIUM',
        status: 'PENDING',
        requiredAt: payload.requiredAt || '',
        estimatedAmount: round2(Number(payload.quantity || 0) * Number(material.standardCost || 0)),
        reason: payload.reason || '由缺料与齐套预警生成',
        sourceRef: payload.sourceRef || '',
        createdAt: nowText()
      }
      if (!(suggestion.quantity > 0)) {
        throw fail(400, 'FL400400', '建议数量必须大于 0')
      }
      state.replenishSuggestions.unshift(suggestion)
      return clone(suggestionView(suggestion))
    }

    const suggestionMatch = pathname.match(/^\/api\/scm\/replenishment\/suggestions\/([^/]+)\/(approve|execute|dismiss)$/)
    if (suggestionMatch && verb === 'POST') {
      const suggestion = state.replenishSuggestions.find(item => item.id === suggestionMatch[1])
      if (!suggestion) {
        throw fail(404, 'FL400404', '补货建议不存在')
      }
      const action = suggestionMatch[2]
      if (action === 'approve') {
        if (suggestion.status !== 'PENDING') {
          throw fail(409, 'FL400409', '仅待处理建议可审批')
        }
        suggestion.status = 'APPROVED'
        suggestion.approvedBy = operator
        suggestion.approvedAt = nowText()
        return clone(suggestionView(suggestion))
      }
      if (action === 'execute') {
        if (!['PENDING', 'APPROVED'].includes(suggestion.status)) {
          throw fail(409, 'FL400409', '仅待处理或已批准建议可执行')
        }
        suggestion.status = 'EXECUTED'
        suggestion.executedBy = operator
        suggestion.executedAt = nowText()
        return clone(suggestionView(suggestion))
      }
      if (suggestion.status !== 'PENDING') {
        throw fail(409, 'FL400409', '仅待处理建议可忽略')
      }
      suggestion.status = 'DISMISSED'
      suggestion.dismissedReason = payload.reason || '按计划调整暂不补货'
      return clone(suggestionView(suggestion))
    }

    // ---------- 需求计划与补货：缺料与齐套 ----------
    if (pathname === '/api/scm/replenishment/shortages' && verb === 'GET') {
      let items = state.kittingOrders.slice()
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.keyword) {
        items = items.filter(item => includesKeyword(query.keyword, [item.no, item.productCode, item.productName, item.warehouseName]))
      }
      items.sort((a, b) => String(a.planDate).localeCompare(String(b.planDate)))
      const page = paginate(items.map(kittingView), query)
      const views = state.kittingOrders.map(kittingView)
      const alerts = []
      views.forEach(order => order.shortageLines.forEach(line => {
        const ratio = Number(line.requiredQty) ? Number(line.shortageQty) / Number(line.requiredQty) : 0
        alerts.push({
          orderNo: order.no,
          planDate: order.planDate,
          materialCode: line.materialCode,
          materialName: line.materialName,
          unit: line.unit,
          requiredQty: line.requiredQty,
          availableQty: line.availableQty,
          shortageQty: line.shortageQty,
          requiredAt: line.requiredAt,
          substitute: line.substitute || '—',
          level: ratio >= 0.15 ? 'CRITICAL' : ratio >= 0.05 ? 'HIGH' : 'MEDIUM'
        })
      }))
      alerts.sort((a, b) => Number(b.shortageQty) - Number(a.shortageQty))
      return { ...page, alerts, summary: {
        total: views.length,
        shortageOrders: views.filter(item => item.status !== 'READY').length,
        readyOrders: views.filter(item => item.status === 'READY').length,
        shortageLines: alerts.length,
        criticalLines: alerts.filter(item => item.level === 'CRITICAL').length,
        readiness: views.length
          ? round4(views.reduce((total, item) => total + Number(item.readiness || 0), 0) / views.length)
          : 0
      } }
    }

    throw fail(404, 'FL400404', `接口不存在：${verb} ${pathname}`)
  }

  return {
    handles: path => String(path).startsWith('/api/scm/'),
    handle,
    state
  }
}
