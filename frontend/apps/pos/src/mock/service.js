// 本地 mock 传输层：与 /api/crm/** 的 REST 约定同形，返回与真实适配层一致的视图模型。
// 覆盖门店、收银台、班次、POS 订单、聚合支付、退货、促销试算、全渠道履约与库存对账。
import { createSeed } from './data'
import { calculatePrice, allocateAmount } from '../pricing'
import { round2 } from '../format'
import {
  FULFILLMENT_STATUSES,
  FULFILLMENT_TYPES,
  OMNI_CHANNEL_TYPES,
  OMNI_ORDER_STATUSES,
  PAYMENT_METHODS,
  PAYMENT_STATUSES,
  PICKUP_STATUSES,
  POS_ORDER_STATUSES,
  PROMO_STATUSES,
  PROMO_TYPES,
  RECON_STATUSES,
  REGISTER_STATUSES,
  SALES_CHANNELS,
  SHIFT_STATUSES,
  STORE_STATUSES,
  metaOf
} from '../constants'

const delay = ms => new Promise(resolve => setTimeout(resolve, ms))

const PAYMENT_METHOD_VALUES = PAYMENT_METHODS.map(item => item.value)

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
  return `${prefix}_${Date.now().toString(36)}${Math.floor(Math.random() * 100000)}`
}

function nowText() {
  const date = new Date()
  const pad = value => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

function todayText() {
  return nowText().slice(0, 10)
}

function datePart(value) {
  return String(value || '').slice(0, 10)
}

function requireText(value, message) {
  if (!String(value || '').trim()) {
    throw fail(400, 'FL400400', message)
  }
  return String(value).trim()
}

function toNumber(value, fallback = 0) {
  const number = Number(value)
  return Number.isFinite(number) ? number : fallback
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

function labelOf(dictionary, value) {
  return metaOf(dictionary, value).label
}

function decorateStore(store) {
  return { ...store, statusLabel: labelOf(STORE_STATUSES, store.status) }
}

function decorateRegister(register) {
  return { ...register, statusLabel: labelOf(REGISTER_STATUSES, register.status) }
}

function decorateShift(shift) {
  return { ...shift, statusLabel: labelOf(SHIFT_STATUSES, shift.status) }
}

function decoratePromotion(promotion) {
  return {
    ...promotion,
    typeLabel: labelOf(PROMO_TYPES, promotion.type),
    statusLabel: labelOf(PROMO_STATUSES, promotion.status)
  }
}

function decoratePayment(payment) {
  return {
    ...payment,
    methodLabel: labelOf(PAYMENT_METHODS, payment.method),
    statusLabel: labelOf(PAYMENT_STATUSES, payment.status)
  }
}

function decorateOrder(order) {
  return {
    ...order,
    statusLabel: labelOf(POS_ORDER_STATUSES, order.status),
    salesChannelLabel: labelOf(SALES_CHANNELS, order.salesChannel),
    payments: (order.payments || []).map(decoratePayment)
  }
}

function decorateFulfillment(fulfillment) {
  return {
    ...fulfillment,
    typeLabel: labelOf(FULFILLMENT_TYPES, fulfillment.type),
    statusLabel: labelOf(FULFILLMENT_STATUSES, fulfillment.status)
  }
}

function decorateOmniOrder(order) {
  return {
    ...order,
    statusLabel: labelOf(OMNI_ORDER_STATUSES, order.status),
    channelTypeLabel: labelOf(OMNI_CHANNEL_TYPES, order.channelType),
    splits: (order.splits || []).map(split => ({
      ...split,
      fulfillments: (split.fulfillments || []).map(decorateFulfillment)
    })),
    pickup: order.pickup
      ? { ...order.pickup, statusLabel: labelOf(PICKUP_STATUSES, order.pickup.status) }
      : null
  }
}

function decorateRecon(recon) {
  return { ...recon, statusLabel: labelOf(RECON_STATUSES, recon.status) }
}

function sumBy(items, selector) {
  return round2((items || []).reduce((sum, item) => sum + toNumber(selector(item)), 0))
}

export function createMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 90
  const state = clone(seed)

  function storeOf(id) {
    return state.stores.find(item => item.id === id)
  }

  function registerOf(id) {
    return state.registers.find(item => item.id === id)
  }

  function stockOf(storeId, skuCode) {
    return state.stocks.find(item => item.storeId === storeId && item.skuCode === skuCode)
  }

  function catalogItemOf(skuCode) {
    return state.catalog.find(item => item.skuCode === skuCode || item.barcode === skuCode)
  }

  function syncStock(stock) {
    stock.availableQuantity = round2(toNumber(stock.onHandQuantity) - toNumber(stock.reservedQuantity))
    stock.updatedAt = nowText()
    return stock
  }

  function reserveStock(storeId, skuCode, quantity, reserved) {
    const stock = stockOf(storeId, skuCode)
    if (!stock) {
      throw fail(409, 'FL409409', `门店缺少 SKU ${skuCode} 的库存记录，无法开单`)
    }
    if (toNumber(stock.availableQuantity) < quantity) {
      throw fail(409, 'FL409409', `${stock.skuName || skuCode} 可用库存不足（可用 ${stock.availableQuantity}，需要 ${quantity}）`)
    }
    stock.reservedQuantity = round2(toNumber(stock.reservedQuantity) + quantity)
    syncStock(stock)
    reserved.push({ storeId, skuCode, quantity })
  }

  function releaseReserved(reserved) {
    reserved.forEach(item => {
      const stock = stockOf(item.storeId, item.skuCode)
      if (stock) {
        stock.reservedQuantity = round2(Math.max(0, toNumber(stock.reservedQuantity) - item.quantity))
        syncStock(stock)
      }
    })
  }

  function commitReserved(storeId, skuCode, quantity) {
    const stock = stockOf(storeId, skuCode)
    if (!stock) {
      return
    }
    stock.reservedQuantity = round2(Math.max(0, toNumber(stock.reservedQuantity) - quantity))
    stock.onHandQuantity = round2(Math.max(0, toNumber(stock.onHandQuantity) - quantity))
    stock.soldQuantity = round2(toNumber(stock.soldQuantity) + quantity)
    syncStock(stock)
  }

  function restoreSold(storeId, skuCode, quantity) {
    const stock = stockOf(storeId, skuCode)
    if (!stock) {
      return
    }
    stock.onHandQuantity = round2(toNumber(stock.onHandQuantity) + quantity)
    stock.soldQuantity = round2(Math.max(0, toNumber(stock.soldQuantity) - quantity))
    syncStock(stock)
  }

  function activePromotions() {
    return state.promotions.filter(item => item.status === 'ACTIVE')
  }

  function cashRefundOf(order) {
    return sumBy(order.refunds || [], refund => {
      const payment = (order.payments || []).find(item => item.id === refund.paymentId)
      return payment?.method === 'CASH' ? refund.amount : 0
    })
  }

  function orderById(id) {
    const order = state.orders.find(item => item.id === id)
    if (!order) {
      throw fail(404, 'FL404404', 'POS 订单不存在')
    }
    return order
  }

  function omniById(id) {
    const order = state.omniOrders.find(item => item.id === id)
    if (!order) {
      throw fail(404, 'FL404404', '全渠道订单不存在')
    }
    return order
  }

  // ---------------------------------------------------------------- 门店与收银台

  function listStores(query) {
    const items = state.stores
      .filter(store => !query.status || store.status === query.status)
      .filter(store => includesKeyword(query.keyword, [store.name, store.storeNo, store.region]))
      .map(store => decorateStore({
        ...store,
        registerCount: state.registers.filter(item => item.storeId === store.id).length
      }))
    return items
  }

  function createStore(body) {
    const name = requireText(body.name, '请填写门店名称')
    const storeNo = String(body.storeNo || '').trim()
      || `FL-${String(state.sequence.store + 1).padStart(3, '0')}`
    if (state.stores.some(item => item.storeNo === storeNo)) {
      throw fail(409, 'FL409409', `门店编号 ${storeNo} 已存在`)
    }
    state.sequence.store += 1
    const store = {
      id: nextId('store'),
      storeNo,
      name,
      region: body.region || '',
      address: body.address || '',
      contactName: body.contactName || '',
      contactPhone: body.contactPhone || '',
      status: body.status || 'ACTIVE',
      statusLabel: '',
      remark: body.remark || '',
      registerCount: 0,
      createdAt: nowText(),
      updatedAt: nowText()
    }
    state.stores.push(store)
    return decorateStore(store)
  }

  function listRegisters(storeId) {
    if (!storeOf(storeId)) {
      throw fail(404, 'FL404404', '门店不存在')
    }
    return state.registers
      .filter(item => item.storeId === storeId)
      .map(decorateRegister)
  }

  function createRegister(storeId, body) {
    const store = storeOf(storeId)
    if (!store) {
      throw fail(404, 'FL404404', '门店不存在')
    }
    const registerNo = requireText(body.registerNo, '请填写收银台编号')
    const name = requireText(body.name, '请填写收银台名称')
    if (state.registers.some(item => item.storeId === storeId && item.registerNo === registerNo)) {
      throw fail(409, 'FL409409', `收银台编号 ${registerNo} 已存在`)
    }
    const register = {
      id: nextId('reg'),
      storeId,
      registerNo,
      name,
      status: body.status || 'ACTIVE',
      statusLabel: '',
      remark: body.remark || '',
      createdAt: nowText()
    }
    state.registers.push(register)
    store.registerCount = state.registers.filter(item => item.storeId === storeId).length
    return decorateRegister(register)
  }

  // ---------------------------------------------------------------- 班次与日结

  function listShifts(query) {
    return state.shifts
      .filter(item => !query.storeId || item.storeId === query.storeId)
      .filter(item => !query.status || item.status === query.status)
      .sort((left, right) => String(right.openedAt).localeCompare(String(left.openedAt)))
      .map(decorateShift)
  }

  function openShift(body) {
    const store = storeOf(body.storeId)
    if (!store) {
      throw fail(404, 'FL404404', '门店不存在')
    }
    const register = registerOf(body.registerId)
    if (!register || register.storeId !== store.id) {
      throw fail(404, 'FL404404', '收银台不存在或不属于该门店')
    }
    if (register.status !== 'ACTIVE') {
      throw fail(409, 'FL409409', '收银台已停用，不可开班')
    }
    if (state.shifts.some(item => item.registerId === register.id && item.status === 'OPEN')) {
      throw fail(409, 'FL409409', '该收银台已有当班班次，请先交班')
    }
    state.sequence.shift += 1
    const shift = {
      id: nextId('shift'),
      shiftNo: `PS-${todayText().replace(/-/g, '')}-${String(state.sequence.shift).padStart(4, '0')}`,
      storeId: store.id,
      storeName: store.name,
      registerId: register.id,
      registerNo: register.registerNo,
      cashierId: body.cashierId || 'mock_user',
      cashierName: body.cashierName || '当前用户',
      status: 'OPEN',
      statusLabel: '',
      openingCash: round2(toNumber(body.openingCash)),
      cashSales: 0,
      cashRefunds: 0,
      expectedCash: round2(toNumber(body.openingCash)),
      countedCash: null,
      differenceAmount: null,
      orderCount: 0,
      openedAt: nowText(),
      closedAt: '',
      closedBy: '',
      remark: body.remark || ''
    }
    state.shifts.push(shift)
    return decorateShift(shift)
  }

  function closeShift(body) {
    const shift = state.shifts.find(item => item.id === body.shiftId)
    if (!shift) {
      throw fail(404, 'FL404404', '班次不存在')
    }
    if (shift.status !== 'OPEN') {
      throw fail(409, 'FL409409', '仅当班中的班次可交班')
    }
    const related = state.orders.filter(item => item.shiftId === shift.id
      && ['PAID', 'PARTIALLY_REFUNDED', 'REFUNDED'].includes(item.status))
    const cashSales = sumBy(related, order =>
      sumBy((order.payments || []).filter(payment => payment.method === 'CASH'), payment => payment.amount))
    const cashRefunds = sumBy(related, cashRefundOf)
    const countedCash = round2(toNumber(body.countedCash))
    shift.cashSales = cashSales
    shift.cashRefunds = cashRefunds
    shift.expectedCash = round2(toNumber(shift.openingCash) + cashSales - cashRefunds)
    shift.countedCash = countedCash
    shift.differenceAmount = round2(countedCash - shift.expectedCash)
    shift.orderCount = related.length
    shift.status = 'CLOSED'
    shift.closedAt = nowText()
    shift.closedBy = body.operatorName || '当前用户'
    shift.remark = body.remark || shift.remark
    return decorateShift(shift)
  }

  function createDayclose(body, actor) {
    const store = storeOf(body.storeId)
    if (!store) {
      throw fail(404, 'FL404404', '门店不存在')
    }
    const businessDate = body.businessDate || todayText()
    if (state.daycloses.some(item => item.storeId === store.id && item.businessDate === businessDate)) {
      throw fail(409, 'FL409409', `${store.name} ${businessDate} 已完成日结，不可重复日结`)
    }
    const related = state.orders.filter(item => item.storeId === store.id
      && datePart(item.occurredAt) === businessDate
      && ['PAID', 'PARTIALLY_REFUNDED', 'REFUNDED'].includes(item.status))
    const grossAmount = sumBy(related, order => order.subtotalAmount)
    const discountAmount = sumBy(related, order => toNumber(order.discountAmount) + toNumber(order.promotionDiscountAmount))
    const refundAmount = sumBy(related, order => order.refundedAmount)
    const cashPaid = sumBy(related, order =>
      sumBy((order.payments || []).filter(payment => payment.method === 'CASH'), payment => payment.amount))
    const cashRefund = sumBy(related, cashRefundOf)
    const cashAmount = round2(cashPaid - cashRefund)
    const nonCashAmount = round2(sumBy(related, order => order.paidAmount) - refundAmount - cashAmount)
    const openingCash = sumBy(
      state.shifts.filter(item => item.storeId === store.id && datePart(item.openedAt) === businessDate),
      item => item.openingCash
    )
    const countedCash = round2(toNumber(body.countedCash))
    const expectedCash = round2(openingCash + cashAmount)
    state.sequence.dayclose += 1
    const dayclose = {
      id: nextId('dayclose'),
      daycloseNo: `DC-${businessDate.replace(/-/g, '')}-${String(state.sequence.dayclose).padStart(3, '0')}`,
      storeId: store.id,
      storeName: store.name,
      businessDate,
      orderCount: related.length,
      grossAmount,
      discountAmount,
      refundAmount,
      netAmount: round2(grossAmount - discountAmount - refundAmount),
      cashAmount,
      nonCashAmount,
      openingCash,
      expectedCash,
      countedCash,
      differenceAmount: round2(countedCash - expectedCash),
      status: 'CLOSED',
      closedBy: actor || '当前用户',
      closedAt: nowText(),
      remark: body.remark || ''
    }
    state.daycloses.push(dayclose)
    return dayclose
  }

  // ---------------------------------------------------------------- POS 订单

  function listOrders(query) {
    const base = state.orders
      .filter(order => !query.storeId || order.storeId === query.storeId)
      .filter(order => !query.status || order.status === query.status)
      .filter(order => includesKeyword(query.keyword, [
        order.orderNo, order.clientOrderNo, order.memberName, order.storeName
      ]))
      .sort((left, right) => String(right.occurredAt).localeCompare(String(left.occurredAt)))
    const statusCounts = {}
    state.orders
      .filter(order => !query.storeId || order.storeId === query.storeId)
      .filter(order => includesKeyword(query.keyword, [
        order.orderNo, order.clientOrderNo, order.memberName, order.storeName
      ]))
      .forEach(order => {
        statusCounts[order.status] = (statusCounts[order.status] || 0) + 1
      })
    const page = paginate(base, query)
    return {
      ...page,
      items: page.items.map(order => decorateOrder(clone(order))),
      statusCounts
    }
  }

  function buildPricedLines(body, storeId) {
    const sourceLines = (body.lines || []).map(line => {
      const skuCode = requireText(line.skuCode, '商品编码不能为空')
      const catalogItem = catalogItemOf(skuCode)
      const quantity = toNumber(line.quantity)
      if (quantity <= 0) {
        throw fail(400, 'FL400400', `商品 ${skuCode} 数量必须大于 0`)
      }
      const unitPrice = round2(toNumber(line.unitPrice, catalogItem?.unitPrice))
      if (unitPrice < 0) {
        throw fail(400, 'FL400400', `商品 ${skuCode} 单价不能为负数`)
      }
      return {
        skuCode,
        skuName: line.skuName || catalogItem?.skuName || skuCode,
        unit: line.unit || catalogItem?.unit || '件',
        quantity,
        listPrice: round2(toNumber(line.listPrice, catalogItem?.listPrice ?? unitPrice)),
        unitPrice,
        remark: line.remark || ''
      }
    })
    if (!sourceLines.length) {
      throw fail(400, 'FL400400', '订单至少需要一行商品')
    }
    let pricing = null
    if (body.autoPricing !== false) {
      pricing = calculatePrice({
        lines: sourceLines,
        promotions: activePromotions(),
        storeId,
        memberId: body.memberId,
        at: body.occurredAt || nowText(),
        promotionIds: body.promotionIds
      })
    }
    const manualAmount = round2(Math.max(0, toNumber(body.discountAmount)))
    const lineAmounts = sourceLines.map(line => round2(line.quantity * line.unitPrice))
    const promoDiscounts = pricing
      ? pricing.lines.map(line => line.discountAmount)
      : sourceLines.map(() => 0)
    const manualBase = sourceLines.map((line, index) => round2(lineAmounts[index] - promoDiscounts[index]))
    const manualShares = manualAmount > 0 ? allocateAmount(manualAmount, manualBase) : sourceLines.map(() => 0)
    const lines = sourceLines.map((line, index) => {
      const lineAmount = lineAmounts[index]
      const promotionDiscountAmount = round2(promoDiscounts[index])
      const discountAmount = round2(manualShares[index])
      return {
        id: nextId('line'),
        lineNo: index + 1,
        skuCode: line.skuCode,
        skuName: line.skuName,
        unit: line.unit,
        quantity: line.quantity,
        listPrice: line.listPrice,
        unitPrice: line.unitPrice,
        lineAmount,
        discountAmount,
        promotionDiscountAmount,
        netAmount: round2(lineAmount - discountAmount - promotionDiscountAmount),
        refundedQuantity: 0,
        refundedAmount: 0,
        remark: line.remark,
        allocations: pricing ? (pricing.lines[index]?.allocations || []) : []
      }
    })
    return { lines, pricing }
  }

  function validatePayments(payments, totalAmount) {
    if (!Array.isArray(payments) || !payments.length) {
      throw fail(400, 'FL400400', '请至少选择一种支付方式')
    }
    const normalized = payments.map(payment => {
      if (!PAYMENT_METHOD_VALUES.includes(payment.method)) {
        throw fail(400, 'FL400400', `不支持的支付方式 ${payment.method}`)
      }
      const amount = round2(toNumber(payment.amount))
      if (amount <= 0) {
        throw fail(400, 'FL400400', '支付金额必须大于 0')
      }
      return { ...payment, amount }
    })
    const sum = round2(normalized.reduce((total, payment) => total + payment.amount, 0))
    if (Math.abs(sum - totalAmount) > 0.011) {
      throw fail(400, 'FL400400', `支付总额 ${sum.toFixed(2)} 与订单应收 ${totalAmount.toFixed(2)} 不一致`)
    }
    return normalized
  }

  function applyPayments(order, payments) {
    const normalized = validatePayments(payments, order.totalAmount)
    const created = []
    normalized.forEach((payment, index) => {
      const paymentNo = payment.paymentNo || `PAY-${todayText().replace(/-/g, '')}-${String(state.sequence.payment + index + 1).padStart(4, '0')}`
      const duplicate = state.orders
        .flatMap(item => item.payments || [])
        .find(item => item.paymentNo === paymentNo)
      if (duplicate) {
        throw fail(409, 'FL409409', `支付单号 ${paymentNo} 已存在`)
      }
      if (payment.transactionNo) {
        const duplicated = state.orders
          .flatMap(item => item.payments || [])
          .find(item => item.method === payment.method && item.transactionNo === payment.transactionNo)
        if (duplicated) {
          throw fail(409, 'FL409409', `渠道流水 ${payment.transactionNo} 已登记，禁止重复收款`)
        }
      }
      created.push({
        id: nextId('pay'),
        paymentNo,
        method: payment.method,
        methodLabel: '',
        amount: payment.amount,
        status: 'SUCCESS',
        statusLabel: '',
        transactionNo: payment.transactionNo || '',
        paidAt: payment.paidAt || nowText(),
        refundedAmount: 0,
        remark: payment.remark || ''
      })
    })
    state.sequence.payment += created.length
    order.payments = created
    order.paidAmount = sumBy(created, item => item.amount)
    order.paidAt = created[0].paidAt
    order.updatedAt = order.paidAt
    order.status = 'PAID'
    order.lines.forEach(line => {
      commitReserved(order.storeId, line.skuCode, line.quantity)
    })
    return order
  }

  function createOrder(body) {
    const store = storeOf(body.storeId)
    if (!store) {
      throw fail(404, 'FL404404', '门店不存在')
    }
    const offline = Boolean(body.offline)
    const clientOrderNo = String(body.clientOrderNo || '').trim()
    if (offline && !clientOrderNo) {
      throw fail(400, 'FL400400', '离线订单必须提供 clientOrderNo 作为幂等键')
    }
    if (clientOrderNo) {
      const existing = state.orders.find(item => item.clientOrderNo === clientOrderNo)
      if (existing) {
        return decorateOrder(clone(existing))
      }
    }
    // 支付单号幂等：命中已有支付记录时返回原订单，不重复扣库存
    const paymentNumbers = (body.payments || []).map(item => item.paymentNo).filter(Boolean)
    if (paymentNumbers.length) {
      const paidOrder = state.orders.find(order =>
        (order.payments || []).some(payment => paymentNumbers.includes(payment.paymentNo)))
      if (paidOrder) {
        return decorateOrder(clone(paidOrder))
      }
    }

    let register = null
    if (body.registerId) {
      register = registerOf(body.registerId)
      if (!register || register.storeId !== store.id) {
        throw fail(404, 'FL404404', '收银台不存在或不属于该门店')
      }
    }
    let shift = null
    if (body.shiftId) {
      shift = state.shifts.find(item => item.id === body.shiftId)
      if (!shift || shift.storeId !== store.id) {
        throw fail(404, 'FL404404', '班次不存在或不属于该门店')
      }
      if (shift.status !== 'OPEN') {
        throw fail(409, 'FL409409', '班次已交班，不可继续开单')
      }
    } else if (register) {
      shift = state.shifts.find(item => item.registerId === register.id && item.status === 'OPEN') || null
    }

    const reserved = []
    const orderId = nextId('order')
    try {
      const { lines } = buildPricedLines({ ...body, occurredAt: body.occurredAt }, store.id)
      lines.forEach(line => {
        reserveStock(store.id, line.skuCode, line.quantity, reserved)
      })
      const subtotalAmount = sumBy(lines, line => line.lineAmount)
      const promotionDiscountAmount = sumBy(lines, line => line.promotionDiscountAmount)
      const discountAmount = sumBy(lines, line => line.discountAmount)
      state.sequence.order += 1
      const order = {
        id: orderId,
        orderNo: `SO-${todayText().replace(/-/g, '')}-${String(state.sequence.order).padStart(4, '0')}`,
        clientOrderNo,
        storeId: store.id,
        storeName: store.name,
        registerId: register ? register.id : '',
        shiftId: shift ? shift.id : '',
        memberId: body.memberId || '',
        memberName: body.memberName || '',
        status: 'PENDING_PAYMENT',
        statusLabel: '',
        salesChannel: body.salesChannel || 'STORE',
        salesChannelLabel: '',
        offline,
        subtotalAmount,
        discountAmount,
        promotionDiscountAmount,
        totalAmount: round2(subtotalAmount - discountAmount - promotionDiscountAmount),
        paidAmount: 0,
        refundedAmount: 0,
        currency: 'CNY',
        occurredAt: body.occurredAt || nowText(),
        paidAt: '',
        syncedAt: offline ? nowText() : '',
        remark: body.remark || '',
        lines,
        payments: [],
        refunds: [],
        createdAt: nowText(),
        updatedAt: nowText()
      }
      if (Array.isArray(body.payments) && body.payments.length) {
        applyPayments(order, body.payments)
      }
      state.orders.push(order)
      return decorateOrder(clone(order))
    } catch (error) {
      releaseReserved(reserved)
      throw error
    }
  }

  function checkoutOrder(orderId, payments) {
    const order = orderById(orderId)
    if (order.status !== 'PENDING_PAYMENT') {
      const numbers = new Set((payments || []).map(item => item.paymentNo).filter(Boolean))
      const known = (order.payments || []).some(item => numbers.has(item.paymentNo))
      if (known || ['PAID', 'PARTIALLY_REFUNDED', 'REFUNDED'].includes(order.status)) {
        return decorateOrder(clone(order))
      }
      throw fail(409, 'FL409409', `订单当前状态 ${order.status} 不可收款`)
    }
    applyPayments(order, payments)
    return decorateOrder(clone(order))
  }

  function refundOrder(orderId, body) {
    const order = orderById(orderId)
    const refundNo = String(body.refundNo || '').trim()
    if (refundNo) {
      const existing = (order.refunds || []).find(item => item.refundNo === refundNo)
      if (existing) {
        return decorateOrder(clone(order))
      }
    }
    if (!['PAID', 'PARTIALLY_REFUNDED'].includes(order.status)) {
      throw fail(409, 'FL409409', '仅已支付或部分退货订单可发起退货')
    }
    const reason = requireText(body.reason, '请填写退货原因')
    const requested = Array.isArray(body.lines) && body.lines.length
      ? body.lines
      : order.lines
        .filter(line => line.quantity - line.refundedQuantity > 0)
        .map(line => ({ orderLineId: line.id, quantity: round2(line.quantity - line.refundedQuantity) }))
    if (!requested.length) {
      throw fail(409, 'FL409409', '该订单已无可退商品')
    }

    const refundLines = []
    requested.forEach(item => {
      const line = order.lines.find(entry => entry.id === item.orderLineId)
      if (!line) {
        throw fail(400, 'FL400400', '退货行不存在')
      }
      const quantity = toNumber(item.quantity)
      const refundable = round2(line.quantity - line.refundedQuantity)
      if (quantity <= 0) {
        throw fail(400, 'FL400400', '退货数量必须大于 0')
      }
      if (quantity > refundable + 0.0001) {
        throw fail(409, 'FL409409', `${line.skuName} 可退数量不足（可退 ${refundable}）`)
      }
      const remainingAmount = round2(line.netAmount - line.refundedAmount)
      const amount = Math.abs(quantity - refundable) < 0.0001
        ? remainingAmount
        : round2(remainingAmount * quantity / refundable)
      refundLines.push({ line, quantity, amount })
    })

    const refundAmount = sumBy(refundLines, item => item.amount)
    if (refundAmount <= 0) {
      throw fail(400, 'FL400400', '退货金额必须大于 0')
    }
    if (round2(order.refundedAmount + refundAmount) > round2(order.paidAmount) + 0.011) {
      throw fail(409, 'FL409409', '累计退款金额不能超过已支付金额')
    }

    // 退款冲减支付记录：指定 paymentId 优先，否则按支付顺序冲减
    let remaining = refundAmount
    const payments = body.paymentId
      ? (order.payments || []).filter(item => item.id === body.paymentId)
      : (order.payments || [])
    payments.forEach(payment => {
      if (remaining <= 0) {
        return
      }
      const refundable = round2(payment.amount - toNumber(payment.refundedAmount))
      if (refundable <= 0) {
        return
      }
      const amount = Math.min(remaining, refundable)
      payment.refundedAmount = round2(toNumber(payment.refundedAmount) + amount)
      payment.status = payment.refundedAmount >= payment.amount ? 'REFUNDED' : 'PARTIALLY_REFUNDED'
      remaining = round2(remaining - amount)
    })
    if (remaining > 0.011) {
      throw fail(409, 'FL409409', '可冲减的支付记录金额不足')
    }

    const primaryPayment = payments[0] || (order.payments || [])[0]
    state.sequence.refund += 1
    const refund = {
      id: nextId('refund'),
      refundNo: refundNo || `RF-${todayText().replace(/-/g, '')}-${String(state.sequence.refund).padStart(4, '0')}`,
      orderId: order.id,
      paymentId: primaryPayment ? primaryPayment.id : null,
      amount: refundAmount,
      reason,
      status: 'COMPLETED',
      operatorId: 'mock_user',
      operatorName: body.operatorName || '当前用户',
      refundedAt: nowText(),
      lines: refundLines.map((item, index) => ({
        id: `${refundNo || 'rf'}_l${index + 1}`,
        orderLineId: item.line.id,
        skuCode: item.line.skuCode,
        skuName: item.line.skuName,
        quantity: item.quantity,
        amount: item.amount
      }))
    }
    refundLines.forEach(item => {
      item.line.refundedQuantity = round2(item.line.refundedQuantity + item.quantity)
      item.line.refundedAmount = round2(item.line.refundedAmount + item.amount)
      restoreSold(order.storeId, item.line.skuCode, item.quantity)
    })
    order.refunds = [...(order.refunds || []), refund]
    order.refundedAmount = round2(order.refundedAmount + refundAmount)
    order.status = order.refundedAmount >= round2(order.totalAmount) - 0.011
      ? 'REFUNDED'
      : 'PARTIALLY_REFUNDED'
    order.updatedAt = nowText()
    return decorateOrder(clone(order))
  }

  // ---------------------------------------------------------------- 促销与试算

  function listPromotions(query) {
    return state.promotions
      .filter(item => !query.status || item.status === query.status)
      .filter(item => !query.storeId || !item.storeId || item.storeId === query.storeId)
      .map(item => decoratePromotion(clone(item)))
  }

  function createPromotion(body) {
    const name = requireText(body.name, '请填写活动名称')
    if (!PROMO_TYPES.some(item => item.value === body.type)) {
      throw fail(400, 'FL400400', '促销类型不合法')
    }
    state.sequence.promotion += 1
    const promotion = {
      id: nextId('promo'),
      campaignNo: body.campaignNo || `PM-${todayText().replace(/-/g, '')}-${String(state.sequence.promotion).padStart(3, '0')}`,
      name,
      type: body.type,
      typeLabel: '',
      status: 'DRAFT',
      statusLabel: '',
      priority: toNumber(body.priority),
      stackable: Boolean(body.stackable),
      storeId: body.storeId || null,
      startAt: body.startAt || nowText(),
      endAt: body.endAt || '',
      minAmount: round2(toNumber(body.minAmount)),
      discountRate: body.discountRate === null || body.discountRate === undefined ? null : toNumber(body.discountRate),
      reduceAmount: body.reduceAmount === null || body.reduceAmount === undefined ? null : round2(toNumber(body.reduceAmount)),
      description: body.description || '',
      rules: (body.rules || []).map(rule => ({
        id: nextId('rule'),
        skuCode: rule.skuCode || null,
        minQuantity: toNumber(rule.minQuantity),
        minAmount: round2(toNumber(rule.minAmount)),
        discountRate: rule.discountRate === null || rule.discountRate === undefined ? null : toNumber(rule.discountRate),
        reduceAmount: rule.reduceAmount === null || rule.reduceAmount === undefined ? null : round2(toNumber(rule.reduceAmount))
      })),
      createdAt: nowText(),
      updatedAt: nowText()
    }
    state.promotions.push(promotion)
    return decoratePromotion(clone(promotion))
  }

  function publishPromotion(id) {
    const promotion = state.promotions.find(item => item.id === id)
    if (!promotion) {
      throw fail(404, 'FL404404', '促销活动不存在')
    }
    if (promotion.status === 'ACTIVE') {
      return decoratePromotion(clone(promotion))
    }
    if (!['DRAFT', 'EXPIRED'].includes(promotion.status)) {
      throw fail(409, 'FL409409', '当前活动状态不可发布')
    }
    const start = Date.parse(promotion.startAt)
    const end = Date.parse(promotion.endAt)
    const conflict = state.promotions.some(item => {
      if (item.id === promotion.id || item.status !== 'ACTIVE') {
        return false
      }
      if (toNumber(item.priority) !== toNumber(promotion.priority)) {
        return false
      }
      if ((item.storeId || null) !== (promotion.storeId || null)) {
        return false
      }
      const itemStart = Date.parse(item.startAt)
      const itemEnd = Date.parse(item.endAt)
      if (!Number.isFinite(start) || !Number.isFinite(itemStart)) {
        return true
      }
      const endA = Number.isFinite(end) ? end : Number.POSITIVE_INFINITY
      const endB = Number.isFinite(itemEnd) ? itemEnd : Number.POSITIVE_INFINITY
      return start <= endB && itemStart <= endA
    })
    if (conflict) {
      throw fail(409, 'FL409409', '同门店、同优先级且时间重叠的活动已发布，发布冲突')
    }
    promotion.status = 'ACTIVE'
    promotion.updatedAt = nowText()
    return decoratePromotion(clone(promotion))
  }

  function priceCalculate(body) {
    const lines = (body.lines || []).map(line => {
      if (!String(line.skuCode || '').trim()) {
        throw fail(400, 'FL400400', '商品编码不能为空')
      }
      if (toNumber(line.quantity) <= 0) {
        throw fail(400, 'FL400400', '商品数量必须大于 0')
      }
      return line
    })
    if (!lines.length) {
      throw fail(400, 'FL400400', '价格试算至少需要一行商品')
    }
    return calculatePrice({
      lines,
      promotions: activePromotions(),
      storeId: body.storeId,
      memberId: body.memberId,
      at: body.at || nowText()
    })
  }

  // ---------------------------------------------------------------- 全渠道

  function listChannels() {
    return state.channels.map(item => ({
      ...item,
      channelTypeLabel: labelOf(OMNI_CHANNEL_TYPES, item.channelType),
      statusLabel: item.status === 'INACTIVE' ? '已停用' : '启用'
    }))
  }

  function createChannel(body) {
    const channelCode = requireText(body.channelCode, '请填写渠道编码').toUpperCase()
    if (state.channels.some(item => item.channelCode === channelCode)) {
      throw fail(409, 'FL409409', `渠道编码 ${channelCode} 已存在`)
    }
    if (!OMNI_CHANNEL_TYPES.some(item => item.value === body.channelType)) {
      throw fail(400, 'FL400400', '渠道类型不合法')
    }
    const channel = {
      id: nextId('ch'),
      channelCode,
      channelName: requireText(body.channelName, '请填写渠道名称'),
      channelType: body.channelType,
      channelTypeLabel: '',
      status: body.status || 'ACTIVE',
      statusLabel: '',
      remark: body.remark || '',
      createdAt: nowText()
    }
    state.channels.push(channel)
    return listChannels().find(item => item.id === channel.id)
  }

  function listOmniOrders(query) {
    return state.omniOrders
      .filter(item => !query.status || item.status === query.status)
      .filter(item => includesKeyword(query.keyword, [
        item.omniNo, item.externalOrderNo, item.memberName, item.receiverName, item.pickupCode
      ]))
      .sort((left, right) => String(right.createdAt).localeCompare(String(left.createdAt)))
      .map(item => decorateOmniOrder(clone(item)))
  }

  function acceptOmniOrder(body) {
    const externalOrderNo = requireText(body.externalOrderNo, '请填写外部订单号')
    const channel = state.channels.find(item => item.channelCode === body.channelCode)
    if (!channel) {
      throw fail(404, 'FL404404', '渠道不存在')
    }
    const existing = state.omniOrders.find(item =>
      item.channelCode === channel.channelCode && item.externalOrderNo === externalOrderNo)
    if (existing) {
      return decorateOmniOrder(clone(existing))
    }
    if (!Array.isArray(body.lines) || !body.lines.length) {
      throw fail(400, 'FL400400', '全渠道订单至少需要一行商品')
    }
    if (body.storeId && !storeOf(body.storeId)) {
      throw fail(404, 'FL404404', '指定履约门店不存在')
    }
    state.sequence.omni += 1
    const id = nextId('omni')
    const lines = body.lines.map((line, index) => {
      const quantity = toNumber(line.quantity)
      if (quantity <= 0) {
        throw fail(400, 'FL400400', '商品数量必须大于 0')
      }
      const catalogItem = catalogItemOf(line.skuCode)
      return {
        id: `${id}_l${index + 1}`,
        lineNo: index + 1,
        skuCode: line.skuCode,
        skuName: line.skuName || catalogItem?.skuName || line.skuCode,
        quantity,
        unitPrice: round2(toNumber(line.unitPrice, catalogItem?.unitPrice)),
        amount: round2(quantity * toNumber(line.unitPrice, catalogItem?.unitPrice)),
        fulfilledQuantity: 0,
        remark: line.remark || ''
      }
    })
    const subtotal = sumBy(lines, line => line.amount)
    const order = {
      id,
      omniNo: `OM-${todayText().replace(/-/g, '')}-${String(state.sequence.omni).padStart(4, '0')}`,
      externalOrderNo,
      channelId: channel.id,
      channelCode: channel.channelCode,
      channelType: channel.channelType,
      channelTypeLabel: '',
      storeId: body.storeId || '',
      status: 'ACCEPTED',
      statusLabel: '',
      memberId: body.memberId || '',
      memberName: body.memberName || '',
      receiverName: body.receiverName || '',
      receiverPhone: body.receiverPhone || '',
      receiverAddress: body.receiverAddress || '',
      subtotalAmount: subtotal,
      discountAmount: 0,
      totalAmount: subtotal,
      currency: 'CNY',
      pickupRequired: Boolean(body.pickupRequired),
      pickupCode: '',
      remark: body.remark || '',
      lines,
      splits: [],
      pickup: body.pickupRequired
        ? {
            id: nextId('pickup'),
            pickupCode: `PK-${Math.floor(1000 + Math.random() * 9000)}`,
            status: 'PENDING',
            statusLabel: '',
            verifiedAt: '',
            verifiedBy: '',
            remark: ''
          }
        : null,
      createdAt: nowText(),
      updatedAt: nowText()
    }
    if (order.pickup) {
      order.pickupCode = order.pickup.pickupCode
    }
    state.omniOrders.push(order)
    return decorateOmniOrder(clone(order))
  }

  function buildFulfillmentLines(order, orderLineIds) {
    return orderLineIds.map(id => {
      const line = order.lines.find(item => item.id === id)
      if (!line) {
        throw fail(400, 'FL400400', '履约明细引用的订单行不存在')
      }
      return line
    })
  }

  function createSplit(order, store, group, reserved) {
    const splitId = nextId('split')
    state.sequence.omni += 1
    const lines = []
    group.lines.forEach(item => {
      const line = order.lines.find(entry => entry.id === item.orderLineId)
      if (!line) {
        throw fail(400, 'FL400400', '拆单引用的订单行不存在')
      }
      const quantity = toNumber(item.quantity)
      if (quantity <= 0) {
        throw fail(400, 'FL400400', '拆单数量必须大于 0')
      }
      reserveStock(store.id, line.skuCode, quantity, reserved)
      lines.push({
        id: nextId('ful_line'),
        orderLineId: line.id,
        skuCode: line.skuCode,
        quantity
      })
    })
    const fulfillmentId = nextId('ful')
    const fulfillment = {
      id: fulfillmentId,
      fulfillmentNo: `FF-${todayText().replace(/-/g, '')}-${String(state.sequence.omni).padStart(4, '0')}`,
      orderId: order.id,
      splitId,
      storeId: store.id,
      storeName: store.name,
      type: order.pickupRequired ? 'PICKUP' : 'SHIP',
      typeLabel: '',
      status: 'RESERVED',
      statusLabel: '',
      carrier: '',
      trackingNo: '',
      fulfilledAt: '',
      lines
    }
    const totalAmount = sumBy(lines, item => {
      const line = order.lines.find(entry => entry.id === item.orderLineId)
      return line ? line.unitPrice * item.quantity : 0
    })
    const split = {
      id: splitId,
      splitNo: `SP-${todayText().replace(/-/g, '')}-${String(state.sequence.omni).padStart(4, '0')}`,
      orderId: order.id,
      storeId: store.id,
      storeName: store.name,
      status: 'FULFILLING',
      statusLabel: '履约中',
      totalAmount,
      fulfillments: [fulfillment]
    }
    return split
  }

  function routeOmniOrder(id, body = {}) {
    const order = omniById(id)
    if (order.status !== 'ACCEPTED') {
      throw fail(409, 'FL409409', '仅已接单订单可路由锁库')
    }
    let target = null
    if (body.storeId) {
      target = storeOf(body.storeId)
      if (!target) {
        throw fail(404, 'FL404404', '指定门店不存在')
      }
      const shortage = order.lines.find(line => {
        const stock = stockOf(target.id, line.skuCode)
        return !stock || toNumber(stock.availableQuantity) < line.quantity
      })
      if (shortage) {
        throw fail(409, 'FL409409', `${target.name} 无法满足 ${shortage.skuName} 的可用库存，锁库失败`)
      }
    } else {
      const candidates = state.stores
        .filter(store => store.status === 'ACTIVE')
        .map(store => {
          const availableSum = order.lines.reduce((sum, line) => {
            const stock = stockOf(store.id, line.skuCode)
            return sum + (stock ? toNumber(stock.availableQuantity) : 0)
          }, 0)
          const enough = order.lines.every(line => {
            const stock = stockOf(store.id, line.skuCode)
            return stock && toNumber(stock.availableQuantity) >= line.quantity
          })
          return { store, availableSum, enough }
        })
        .filter(item => item.enough)
        .sort((left, right) => right.availableSum - left.availableSum)
      target = candidates.length ? candidates[0].store : null
      if (!target) {
        throw fail(409, 'FL409409', '没有门店可满足全部 SKU 的可用库存，路由失败')
      }
    }
    const reserved = []
    try {
      const split = createSplit(order, target, {
        lines: order.lines.map(line => ({ orderLineId: line.id, quantity: line.quantity }))
      }, reserved)
      order.splits = [split]
      order.storeId = target.id
      order.status = 'ROUTED'
      order.updatedAt = nowText()
    } catch (error) {
      releaseReserved(reserved)
      throw error
    }
    return decorateOmniOrder(clone(order))
  }

  function splitOmniOrder(id, body) {
    const order = omniById(id)
    if (order.status !== 'ACCEPTED') {
      throw fail(409, 'FL409409', '仅已接单订单可拆单')
    }
    const splits = Array.isArray(body.splits) ? body.splits : []
    if (!splits.length) {
      throw fail(400, 'FL400400', '请至少配置一个拆单分组')
    }
    const quota = new Map(order.lines.map(line => [line.id, line.quantity]))
    splits.forEach(group => {
      if (!storeOf(group.storeId)) {
        throw fail(404, 'FL404404', '拆单门店不存在')
      }
      group.lines.forEach(item => {
        const left = quota.get(item.orderLineId)
        if (left === undefined) {
          throw fail(400, 'FL400400', '拆单引用的订单行不存在')
        }
        const quantity = toNumber(item.quantity)
        if (quantity > left + 0.0001) {
          throw fail(409, 'FL409409', '各分组数量合计不得超过订单行数量')
        }
        quota.set(item.orderLineId, round2(left - quantity))
      })
    })
    const reserved = []
    const created = []
    try {
      splits.forEach(group => {
        created.push(createSplit(order, storeOf(group.storeId), group, reserved))
      })
      order.splits = created
      order.status = 'SPLIT'
      order.storeId = created[0]?.storeId || order.storeId
      order.updatedAt = nowText()
    } catch (error) {
      releaseReserved(reserved)
      throw error
    }
    return decorateOmniOrder(clone(order))
  }

  function findFulfillment(fulfillmentId) {
    for (const order of state.omniOrders) {
      for (const split of order.splits || []) {
        const fulfillment = (split.fulfillments || []).find(item => item.id === fulfillmentId)
        if (fulfillment) {
          return { order, split, fulfillment }
        }
      }
    }
    return null
  }

  function refreshOmniStatus(order) {
    const fulfillments = (order.splits || []).flatMap(split => split.fulfillments || [])
    const fulfilled = fulfillments.length > 0 && fulfillments.every(item =>
      ['SHIPPED', 'PICKED_UP', 'FULFILLED'].includes(item.status))
    const orderFulfilled = order.lines.every(line => line.fulfilledQuantity >= line.quantity - 0.0001)
    if (fulfilled && orderFulfilled) {
      order.status = 'FULFILLED'
    } else if (fulfillments.some(item => ['SHIPPED', 'PICKED_UP', 'FULFILLED', 'READY'].includes(item.status))) {
      order.status = 'FULFILLING'
    }
    order.updatedAt = nowText()
  }

  function shipFulfillment(fulfillmentId, body = {}) {
    const found = findFulfillment(fulfillmentId)
    if (!found) {
      throw fail(404, 'FL404404', '履约单不存在')
    }
    const { order, fulfillment } = found
    if (fulfillment.type === 'PICKUP') {
      throw fail(409, 'FL409409', '自提履约单请使用备货完成与核销流程')
    }
    if (!['RESERVED', 'READY'].includes(fulfillment.status)) {
      throw fail(409, 'FL409409', '仅已锁库的履约单可发货')
    }
    fulfillment.lines.forEach(item => {
      const line = order.lines.find(entry => entry.id === item.orderLineId)
      commitReserved(fulfillment.storeId, item.skuCode, item.quantity)
      if (line) {
        line.fulfilledQuantity = round2(line.fulfilledQuantity + item.quantity)
      }
    })
    fulfillment.status = 'SHIPPED'
    fulfillment.carrier = body.carrier || fulfillment.carrier || '顺丰速运'
    fulfillment.trackingNo = body.trackingNo || fulfillment.trackingNo || `SF${Date.now()}`
    fulfillment.fulfilledAt = nowText()
    const split = (order.splits || []).find(item => item.id === fulfillment.splitId)
    if (split) {
      split.status = 'FULFILLED'
      split.statusLabel = '已完成'
    }
    refreshOmniStatus(order)
    return decorateOmniOrder(clone(order))
  }

  function readyPickup(fulfillmentId) {
    const found = findFulfillment(fulfillmentId)
    if (!found) {
      throw fail(404, 'FL404404', '履约单不存在')
    }
    const { order, fulfillment } = found
    if (fulfillment.type !== 'PICKUP') {
      throw fail(409, 'FL409409', '仅自提履约单可备货完成')
    }
    if (!['RESERVED', 'READY'].includes(fulfillment.status)) {
      throw fail(409, 'FL409409', '当前履约单状态不可备货')
    }
    fulfillment.status = 'READY'
    refreshOmniStatus(order)
    return decorateOmniOrder(clone(order))
  }

  function verifyPickup(code) {
    const order = state.omniOrders.find(item => item.pickup && item.pickup.pickupCode === code)
    if (!order) {
      throw fail(404, 'FL404404', '自提码不存在')
    }
    if (order.pickup.status === 'VERIFIED') {
      return decorateOmniOrder(clone(order))
    }
    order.pickup.status = 'VERIFIED'
    order.pickup.verifiedAt = nowText()
    order.pickup.verifiedBy = '当前用户'
    ;(order.splits || []).forEach(split => {
      (split.fulfillments || [])
        .filter(item => item.type === 'PICKUP' && ['RESERVED', 'READY'].includes(item.status))
        .forEach(fulfillment => {
          fulfillment.lines.forEach(item => {
            const line = order.lines.find(entry => entry.id === item.orderLineId)
            commitReserved(fulfillment.storeId, item.skuCode, item.quantity)
            if (line) {
              line.fulfilledQuantity = round2(line.fulfilledQuantity + item.quantity)
            }
          })
          fulfillment.status = 'PICKED_UP'
          fulfillment.fulfilledAt = nowText()
        })
      split.status = 'FULFILLED'
      split.statusLabel = '已完成'
    })
    refreshOmniStatus(order)
    return decorateOmniOrder(clone(order))
  }

  // ---------------------------------------------------------------- 库存与对账

  function listStocks(query) {
    return state.stocks
      .filter(item => !query.storeId || item.storeId === query.storeId)
      .filter(item => !query.skuCode || item.skuCode === query.skuCode)
      .map(item => ({ ...item }))
  }

  function upsertStock(body) {
    const store = storeOf(body.storeId)
    if (!store) {
      throw fail(404, 'FL404404', '门店不存在')
    }
    const skuCode = requireText(body.skuCode, '请填写 SKU 编码')
    const onHand = round2(Math.max(0, toNumber(body.onHandQuantity)))
    const existing = stockOf(store.id, skuCode)
    const reserved = existing ? toNumber(existing.reservedQuantity) : 0
    if (onHand < reserved) {
      throw fail(409, 'FL409409', `在手数量 ${onHand} 不得低于已预留数量 ${reserved}`)
    }
    if (existing) {
      existing.onHandQuantity = onHand
      existing.skuName = body.skuName || existing.skuName
      existing.unitCost = round2(toNumber(body.unitCost, existing.unitCost))
      syncStock(existing)
      return { ...existing }
    }
    const catalogItem = catalogItemOf(skuCode)
    const stock = {
      id: nextId('stock'),
      storeId: store.id,
      storeName: store.name,
      skuCode,
      skuName: body.skuName || catalogItem?.skuName || skuCode,
      onHandQuantity: onHand,
      reservedQuantity: 0,
      availableQuantity: onHand,
      soldQuantity: 0,
      unitCost: round2(toNumber(body.unitCost)),
      updatedAt: nowText()
    }
    state.stocks.push(stock)
    return { ...stock }
  }

  function listRecons(query) {
    return state.recons
      .filter(item => !query.storeId || item.storeId === query.storeId)
      .sort((left, right) => String(right.createdAt).localeCompare(String(left.createdAt)))
      .map(item => decorateRecon(clone(item)))
  }

  function findRecon(id) {
    const recon = state.recons.find(item => item.id === id)
    if (!recon) {
      throw fail(404, 'FL404404', '库存对账单不存在')
    }
    return recon
  }

  function createRecon(body, actor) {
    const store = storeOf(body.storeId)
    if (!store) {
      throw fail(404, 'FL404404', '门店不存在')
    }
    const lines = Array.isArray(body.lines) ? body.lines : []
    if (!lines.length) {
      throw fail(400, 'FL400400', '库存对账至少需要一行 SKU')
    }
    const seen = new Set()
    const prepared = lines.map((line, index) => {
      const skuCode = requireText(line.skuCode, '请填写 SKU 编码')
      if (seen.has(skuCode)) {
        throw fail(400, 'FL400400', `SKU ${skuCode} 重复出现`)
      }
      seen.add(skuCode)
      const stock = stockOf(store.id, skuCode)
      const systemQuantity = stock ? toNumber(stock.onHandQuantity) : 0
      const channelQuantity = round2(Math.max(0, toNumber(line.channelQuantity)))
      const unitCost = round2(toNumber(line.unitCost, stock?.unitCost))
      const diffQuantity = round2(channelQuantity - systemQuantity)
      return {
        id: index + 1,
        skuCode,
        skuName: line.skuName || stock?.skuName || catalogItemOf(skuCode)?.skuName || skuCode,
        systemQuantity,
        channelQuantity,
        diffQuantity,
        unitCost,
        diffAmount: round2(diffQuantity * unitCost),
        reason: line.reason || ''
      }
    })
    if (body.applyAdjustment) {
      prepared.forEach(line => {
        const stock = stockOf(store.id, line.skuCode)
        if (stock && line.channelQuantity < toNumber(stock.reservedQuantity)) {
          throw fail(409, 'FL409409', `${line.skuName} 渠道数量低于已预留数量，不能回写`)
        }
      })
      prepared.forEach(line => {
        const stock = stockOf(store.id, line.skuCode)
        if (stock) {
          stock.onHandQuantity = line.channelQuantity
          syncStock(stock)
        } else {
          state.stocks.push({
            id: nextId('stock'),
            storeId: store.id,
            storeName: store.name,
            skuCode: line.skuCode,
            skuName: line.skuName,
            onHandQuantity: line.channelQuantity,
            reservedQuantity: 0,
            availableQuantity: line.channelQuantity,
            soldQuantity: 0,
            unitCost: line.unitCost,
            updatedAt: nowText()
          })
        }
      })
    }
    state.sequence.recon += 1
    const recon = {
      id: nextId('recon'),
      reconNo: `RC-${todayText().replace(/-/g, '')}-${String(state.sequence.recon).padStart(4, '0')}`,
      storeId: store.id,
      storeName: store.name,
      businessDate: body.businessDate || todayText(),
      status: body.applyAdjustment ? 'CONFIRMED' : 'DRAFT',
      statusLabel: '',
      lineCount: prepared.length,
      systemQuantity: sumBy(prepared, line => line.systemQuantity),
      channelQuantity: sumBy(prepared, line => line.channelQuantity),
      diffQuantity: sumBy(prepared, line => line.diffQuantity),
      diffAmount: sumBy(prepared, line => line.diffAmount),
      remark: body.remark || '',
      createdBy: actor || '当前用户',
      createdAt: nowText(),
      confirmedAt: body.applyAdjustment ? nowText() : '',
      confirmedBy: body.applyAdjustment ? (actor || '当前用户') : '',
      lines: prepared
    }
    state.recons.push(recon)
    return decorateRecon(clone(recon))
  }

  function confirmRecon(id, actor) {
    const recon = findRecon(id)
    if (recon.status !== 'DRAFT') {
      throw fail(409, 'FL409409', '该对账单已确认，不可重复确认')
    }
    recon.lines.forEach(line => {
      const stock = stockOf(recon.storeId, line.skuCode)
      if (stock && line.channelQuantity < toNumber(stock.reservedQuantity)) {
        throw fail(409, 'FL409409', `${line.skuName} 渠道数量低于已预留数量，不能回写`)
      }
    })
    recon.lines.forEach(line => {
      const stock = stockOf(recon.storeId, line.skuCode)
      if (stock) {
        stock.onHandQuantity = line.channelQuantity
        syncStock(stock)
      }
    })
    recon.status = 'CONFIRMED'
    recon.confirmedAt = nowText()
    recon.confirmedBy = actor || '当前用户'
    return decorateRecon(clone(recon))
  }

  // ---------------------------------------------------------------- 路由

  function handle(path, { method = 'GET', body = {}, actor = '当前用户' } = {}) {
    const { pathname, query } = splitPath(path)
    const verb = String(method || 'GET').toUpperCase()

    // 门店与收银台
    if (pathname === '/api/crm/retail/stores') {
      if (verb === 'GET') {
        return listStores(query)
      }
      if (verb === 'POST') {
        return createStore(body || {})
      }
    }
    const registerMatch = pathname.match(/^\/api\/crm\/retail\/stores\/([^/]+)\/registers$/)
    if (registerMatch) {
      if (verb === 'GET') {
        return listRegisters(registerMatch[1])
      }
      if (verb === 'POST') {
        return createRegister(registerMatch[1], body || {})
      }
    }

    // 商品目录（mock 专用：契约无商品主数据接口）
    if (pathname === '/api/crm/retail/catalog' && verb === 'GET') {
      const keyword = String(query.keyword || '').trim().toLowerCase()
      return state.catalog
        .filter(item => !keyword
          || `${item.skuCode}${item.barcode}${item.skuName}${item.category}`.toLowerCase().includes(keyword))
        .map(item => {
          const stock = query.storeId ? stockOf(query.storeId, item.skuCode) : null
          return {
            ...item,
            unitPrice: item.listPrice,
            onHandQuantity: stock ? stock.onHandQuantity : 0,
            availableQuantity: stock ? stock.availableQuantity : 0
          }
        })
    }

    // 班次
    if (pathname === '/api/crm/retail/shifts') {
      if (verb === 'GET') {
        return listShifts(query)
      }
      if (verb === 'POST') {
        return openShift(body || {})
      }
    }
    if (pathname === '/api/crm/pos/shifts/close' && verb === 'POST') {
      return closeShift({ ...(body || {}), operatorName: actor })
    }
    if (pathname === '/api/crm/pos/dayclose' && verb === 'POST') {
      return createDayclose(body || {}, actor)
    }

    // POS 订单
    if (pathname === '/api/crm/pos/orders') {
      if (verb === 'GET') {
        return listOrders(query)
      }
      if (verb === 'POST') {
        return createOrder(body || {})
      }
    }
    const orderDetail = pathname.match(/^\/api\/crm\/pos\/orders\/([^/]+)$/)
    if (orderDetail && verb === 'GET') {
      return decorateOrder(clone(orderById(orderDetail[1])))
    }
    const checkoutMatch = pathname.match(/^\/api\/crm\/pos\/orders\/([^/]+)\/checkout$/)
    if (checkoutMatch && verb === 'POST') {
      return checkoutOrder(checkoutMatch[1], body)
    }
    const refundMatch = pathname.match(/^\/api\/crm\/pos\/orders\/([^/]+)\/refunds$/)
    if (refundMatch && verb === 'POST') {
      return refundOrder(refundMatch[1], { ...(body || {}), operatorName: actor })
    }

    // 促销与价格
    if (pathname === '/api/crm/promotions') {
      if (verb === 'GET') {
        return listPromotions(query)
      }
      if (verb === 'POST') {
        return createPromotion(body || {})
      }
    }
    const promotionDetail = pathname.match(/^\/api\/crm\/promotions\/([^/]+)$/)
    if (promotionDetail && verb === 'GET') {
      const promotion = state.promotions.find(item => item.id === promotionDetail[1])
      if (!promotion) {
        throw fail(404, 'FL404404', '促销活动不存在')
      }
      return decoratePromotion(clone(promotion))
    }
    const publishMatch = pathname.match(/^\/api\/crm\/promotions\/([^/]+)\/publish$/)
    if (publishMatch && verb === 'POST') {
      return publishPromotion(publishMatch[1])
    }
    if (pathname === '/api/crm/pricing/calculate' && verb === 'POST') {
      return priceCalculate(body || {})
    }

    // 全渠道
    if (pathname === '/api/crm/omni/channels') {
      if (verb === 'GET') {
        return listChannels()
      }
      if (verb === 'POST') {
        return createChannel(body || {})
      }
    }
    if (pathname === '/api/crm/omni/orders') {
      if (verb === 'GET') {
        return listOmniOrders(query)
      }
      if (verb === 'POST') {
        return acceptOmniOrder(body || {})
      }
    }
    const omniDetail = pathname.match(/^\/api\/crm\/omni\/orders\/([^/]+)$/)
    if (omniDetail && verb === 'GET') {
      return decorateOmniOrder(clone(omniById(omniDetail[1])))
    }
    const routeMatch = pathname.match(/^\/api\/crm\/omni\/orders\/([^/]+)\/route$/)
    if (routeMatch && verb === 'POST') {
      return routeOmniOrder(routeMatch[1], body || {})
    }
    const splitMatch = pathname.match(/^\/api\/crm\/omni\/orders\/([^/]+)\/split$/)
    if (splitMatch && verb === 'POST') {
      return splitOmniOrder(splitMatch[1], body || {})
    }
    const shipMatch = pathname.match(/^\/api\/crm\/omni\/fulfillments\/([^/]+)\/ship$/)
    if (shipMatch && verb === 'POST') {
      return shipFulfillment(shipMatch[1], body || {})
    }
    const readyMatch = pathname.match(/^\/api\/crm\/omni\/fulfillments\/([^/]+)\/ready-pickup$/)
    if (readyMatch && verb === 'POST') {
      return readyPickup(readyMatch[1])
    }
    const verifyMatch = pathname.match(/^\/api\/crm\/omni\/pickup\/([^/]+)\/verify$/)
    if (verifyMatch && verb === 'POST') {
      return verifyPickup(decodeURIComponent(verifyMatch[1]))
    }

    // 库存与对账
    if (pathname === '/api/crm/retail/inventory') {
      if (verb === 'GET') {
        return listStocks(query)
      }
      if (verb === 'POST') {
        return upsertStock(body || {})
      }
    }
    if (pathname === '/api/crm/retail/inventory/reconcile' && verb === 'POST') {
      return createRecon(body || {}, actor)
    }
    if (pathname === '/api/crm/retail/inventory/reconciliations' && verb === 'GET') {
      return listRecons(query)
    }
    const reconDetail = pathname.match(/^\/api\/crm\/retail\/inventory\/reconciliations\/([^/]+)$/)
    if (reconDetail && verb === 'GET') {
      return decorateRecon(clone(findRecon(reconDetail[1])))
    }
    const reconConfirm = pathname.match(/^\/api\/crm\/retail\/inventory\/reconciliations\/([^/]+)\/confirm$/)
    if (reconConfirm && verb === 'POST') {
      return confirmRecon(reconConfirm[1], actor)
    }
    const stockDetail = pathname.match(/^\/api\/crm\/retail\/inventory\/([^/]+)\/([^/]+)$/)
    if (stockDetail && verb === 'GET') {
      const stock = stockOf(stockDetail[1], decodeURIComponent(stockDetail[2]))
      if (!stock) {
        throw fail(404, 'FL404404', '门店库存记录不存在')
      }
      return { ...stock }
    }

    throw fail(404, 'FL404404', `mock 未实现的接口：${verb} ${pathname}`)
  }

  return {
    handles: path => String(path).startsWith('/api/crm/'),
    handle: async (path, options = {}) => {
      if (latency > 0) {
        await delay(latency)
      }
      return clone(handle(path, options))
    },
    // 测试用：直接读取内存状态，避免异步延迟
    state
  }
}
