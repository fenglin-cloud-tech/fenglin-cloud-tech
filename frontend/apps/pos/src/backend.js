// 真实接口适配层：/api/crm/** 响应 → POS 视图模型，组件层只消费本文件输出的结构。
// 契约文件 ecosystem/contracts/openapi/crm-retail.yaml 字段为 camelCase，
// 此处仅做数值归一、标签兜底与数组保护，并集中收敛请求体字段（剔除视图层临时字段）。
import { round2, round4 } from './format'
import {
  FULFILLMENT_STATUSES,
  FULFILLMENT_TYPES,
  OMNI_CHANNEL_TYPES,
  OMNI_ORDER_STATUSES,
  PAYMENT_METHODS,
  PAYMENT_STATUSES,
  POS_ORDER_STATUSES,
  PROMO_STATUSES,
  PROMO_TYPES,
  PICKUP_STATUSES,
  RECON_STATUSES,
  REGISTER_STATUSES,
  SALES_CHANNELS,
  SHIFT_STATUSES,
  STORE_STATUSES,
  metaOf
} from './constants'

function text(value, fallback = '') {
  return value === undefined || value === null ? fallback : String(value)
}

function num(value, fallback = 0) {
  const number = Number(value)
  return Number.isFinite(number) ? number : fallback
}

function money(value) {
  return round2(num(value))
}

function qty(value) {
  return round4(num(value))
}

function list(value) {
  return Array.isArray(value) ? value : []
}

function labelOf(dictionary, status, fallback) {
  return text(fallback) || metaOf(dictionary, status).label
}

// ---------------------------------------------------------------- 响应适配

export function toStore(raw = {}) {
  return {
    id: text(raw.id),
    storeNo: text(raw.storeNo),
    name: text(raw.name, '未命名门店'),
    region: text(raw.region),
    address: text(raw.address),
    contactName: text(raw.contactName),
    contactPhone: text(raw.contactPhone),
    status: text(raw.status, 'ACTIVE'),
    statusLabel: labelOf(STORE_STATUSES, raw.status, raw.statusLabel),
    remark: text(raw.remark),
    registerCount: num(raw.registerCount),
    createdAt: text(raw.createdAt),
    updatedAt: text(raw.updatedAt)
  }
}

export function toRegister(raw = {}) {
  return {
    id: text(raw.id),
    storeId: text(raw.storeId),
    registerNo: text(raw.registerNo),
    name: text(raw.name, '收银台'),
    status: text(raw.status, 'ACTIVE'),
    statusLabel: labelOf(REGISTER_STATUSES, raw.status, raw.statusLabel),
    remark: text(raw.remark),
    createdAt: text(raw.createdAt)
  }
}

export function toShift(raw = {}) {
  return {
    id: text(raw.id),
    shiftNo: text(raw.shiftNo),
    storeId: text(raw.storeId),
    storeName: text(raw.storeName),
    registerId: text(raw.registerId),
    registerNo: text(raw.registerNo),
    cashierId: text(raw.cashierId),
    cashierName: text(raw.cashierName),
    status: text(raw.status, 'OPEN'),
    statusLabel: labelOf(SHIFT_STATUSES, raw.status, raw.statusLabel),
    openingCash: money(raw.openingCash),
    cashSales: money(raw.cashSales),
    cashRefunds: money(raw.cashRefunds),
    expectedCash: money(raw.expectedCash),
    countedCash: raw.countedCash === null || raw.countedCash === undefined ? null : money(raw.countedCash),
    differenceAmount: raw.differenceAmount === null || raw.differenceAmount === undefined
      ? null : money(raw.differenceAmount),
    orderCount: num(raw.orderCount),
    openedAt: text(raw.openedAt),
    closedAt: text(raw.closedAt),
    closedBy: text(raw.closedBy),
    remark: text(raw.remark)
  }
}

export function toDayclose(raw = {}) {
  return {
    id: text(raw.id),
    daycloseNo: text(raw.daycloseNo),
    storeId: text(raw.storeId),
    storeName: text(raw.storeName),
    businessDate: text(raw.businessDate),
    orderCount: num(raw.orderCount),
    grossAmount: money(raw.grossAmount),
    discountAmount: money(raw.discountAmount),
    refundAmount: money(raw.refundAmount),
    netAmount: money(raw.netAmount),
    cashAmount: money(raw.cashAmount),
    nonCashAmount: money(raw.nonCashAmount),
    openingCash: money(raw.openingCash),
    expectedCash: money(raw.expectedCash),
    countedCash: money(raw.countedCash),
    differenceAmount: money(raw.differenceAmount),
    status: text(raw.status, 'CLOSED'),
    closedBy: text(raw.closedBy),
    closedAt: text(raw.closedAt),
    remark: text(raw.remark)
  }
}

export function toPayment(raw = {}) {
  return {
    id: text(raw.id),
    paymentNo: text(raw.paymentNo),
    method: text(raw.method),
    methodLabel: labelOf(PAYMENT_METHODS, raw.method, raw.methodLabel),
    amount: money(raw.amount),
    status: text(raw.status, 'SUCCESS'),
    statusLabel: labelOf(PAYMENT_STATUSES, raw.status, raw.statusLabel),
    transactionNo: text(raw.transactionNo),
    paidAt: text(raw.paidAt),
    refundedAmount: money(raw.refundedAmount),
    remark: text(raw.remark)
  }
}

export function toRefund(raw = {}) {
  return {
    id: text(raw.id),
    refundNo: text(raw.refundNo),
    orderId: text(raw.orderId),
    paymentId: text(raw.paymentId),
    amount: money(raw.amount),
    reason: text(raw.reason),
    status: text(raw.status, 'COMPLETED'),
    operatorId: text(raw.operatorId),
    operatorName: text(raw.operatorName),
    refundedAt: text(raw.refundedAt),
    lines: list(raw.lines).map(line => ({
      id: text(line.id),
      orderLineId: text(line.orderLineId),
      skuCode: text(line.skuCode),
      skuName: text(line.skuName),
      quantity: qty(line.quantity),
      amount: money(line.amount)
    }))
  }
}

export function toOrderLine(raw = {}, index = 0) {
  return {
    id: text(raw.id),
    lineNo: num(raw.lineNo, index + 1),
    skuCode: text(raw.skuCode),
    skuName: text(raw.skuName),
    unit: text(raw.unit),
    quantity: qty(raw.quantity),
    listPrice: money(raw.listPrice),
    unitPrice: money(raw.unitPrice),
    lineAmount: money(raw.lineAmount),
    discountAmount: money(raw.discountAmount),
    promotionDiscountAmount: money(raw.promotionDiscountAmount),
    netAmount: money(raw.netAmount),
    refundedQuantity: qty(raw.refundedQuantity),
    refundedAmount: money(raw.refundedAmount),
    remark: text(raw.remark),
    allocations: list(raw.allocations).map(item => ({
      campaignId: text(item.campaignId),
      campaignName: text(item.campaignName),
      ruleId: text(item.ruleId),
      discountAmount: money(item.discountAmount)
    }))
  }
}

export function toPosOrder(raw = {}) {
  const status = text(raw.status, 'PENDING_PAYMENT')
  const salesChannel = text(raw.salesChannel, 'STORE')
  return {
    id: text(raw.id),
    orderNo: text(raw.orderNo),
    clientOrderNo: text(raw.clientOrderNo),
    storeId: text(raw.storeId),
    storeName: text(raw.storeName),
    registerId: text(raw.registerId),
    shiftId: text(raw.shiftId),
    memberId: text(raw.memberId),
    memberName: text(raw.memberName),
    status,
    statusLabel: labelOf(POS_ORDER_STATUSES, status, raw.statusLabel),
    salesChannel,
    salesChannelLabel: labelOf(SALES_CHANNELS, salesChannel, raw.salesChannelLabel),
    offline: Boolean(raw.offline),
    subtotalAmount: money(raw.subtotalAmount),
    discountAmount: money(raw.discountAmount),
    promotionDiscountAmount: money(raw.promotionDiscountAmount),
    totalAmount: money(raw.totalAmount),
    paidAmount: money(raw.paidAmount),
    refundedAmount: money(raw.refundedAmount),
    currency: text(raw.currency, 'CNY'),
    occurredAt: text(raw.occurredAt),
    paidAt: text(raw.paidAt),
    syncedAt: text(raw.syncedAt),
    remark: text(raw.remark),
    lines: list(raw.lines).map(toOrderLine),
    payments: list(raw.payments).map(toPayment),
    refunds: list(raw.refunds).map(toRefund),
    createdAt: text(raw.createdAt),
    updatedAt: text(raw.updatedAt)
  }
}

export function toPosOrderPage(raw = {}) {
  const items = list(raw.items).map(toPosOrder)
  return {
    items,
    total: num(raw.total, items.length),
    page: num(raw.page, 1),
    size: num(raw.size, items.length || 10),
    statusCounts: raw.statusCounts && typeof raw.statusCounts === 'object' ? raw.statusCounts : {}
  }
}

export function toPromotion(raw = {}) {
  const type = text(raw.type)
  const status = text(raw.status, 'DRAFT')
  return {
    id: text(raw.id),
    campaignNo: text(raw.campaignNo),
    name: text(raw.name),
    type,
    typeLabel: labelOf(PROMO_TYPES, type, raw.typeLabel),
    status,
    statusLabel: labelOf(PROMO_STATUSES, status, raw.statusLabel),
    priority: num(raw.priority),
    stackable: Boolean(raw.stackable),
    storeId: text(raw.storeId),
    startAt: text(raw.startAt),
    endAt: text(raw.endAt),
    minAmount: money(raw.minAmount),
    discountRate: raw.discountRate === null || raw.discountRate === undefined ? null : num(raw.discountRate),
    reduceAmount: raw.reduceAmount === null || raw.reduceAmount === undefined ? null : money(raw.reduceAmount),
    description: text(raw.description),
    rules: list(raw.rules).map(rule => ({
      id: text(rule.id),
      skuCode: text(rule.skuCode),
      minQuantity: qty(rule.minQuantity),
      minAmount: money(rule.minAmount),
      discountRate: rule.discountRate === null || rule.discountRate === undefined ? null : num(rule.discountRate),
      reduceAmount: rule.reduceAmount === null || rule.reduceAmount === undefined ? null : money(rule.reduceAmount)
    })),
    createdAt: text(raw.createdAt),
    updatedAt: text(raw.updatedAt)
  }
}

export function toOmniChannel(raw = {}) {
  const type = text(raw.channelType)
  return {
    id: text(raw.id),
    channelCode: text(raw.channelCode),
    channelName: text(raw.channelName),
    channelType: type,
    channelTypeLabel: labelOf(OMNI_CHANNEL_TYPES, type, raw.channelTypeLabel),
    status: text(raw.status, 'ACTIVE'),
    statusLabel: raw.status === 'INACTIVE' ? '已停用' : '启用',
    remark: text(raw.remark),
    createdAt: text(raw.createdAt)
  }
}

export function toOmniFulfillment(raw = {}) {
  const type = text(raw.type)
  const status = text(raw.status)
  return {
    id: text(raw.id),
    fulfillmentNo: text(raw.fulfillmentNo),
    orderId: text(raw.orderId),
    splitId: text(raw.splitId),
    storeId: text(raw.storeId),
    storeName: text(raw.storeName),
    type,
    typeLabel: labelOf(FULFILLMENT_TYPES, type, raw.typeLabel),
    status,
    statusLabel: labelOf(FULFILLMENT_STATUSES, status, raw.statusLabel),
    carrier: text(raw.carrier),
    trackingNo: text(raw.trackingNo),
    fulfilledAt: text(raw.fulfilledAt),
    lines: list(raw.lines).map(line => ({
      id: text(line.id),
      orderLineId: text(line.orderLineId),
      skuCode: text(line.skuCode),
      quantity: qty(line.quantity)
    }))
  }
}

export function toOmniSplit(raw = {}) {
  return {
    id: text(raw.id),
    splitNo: text(raw.splitNo),
    orderId: text(raw.orderId),
    storeId: text(raw.storeId),
    storeName: text(raw.storeName),
    status: text(raw.status),
    statusLabel: text(raw.statusLabel),
    totalAmount: money(raw.totalAmount),
    fulfillments: list(raw.fulfillments).map(toOmniFulfillment)
  }
}

export function toOmniOrder(raw = {}) {
  const status = text(raw.status, 'ACCEPTED')
  const channelType = text(raw.channelType)
  const pickup = raw.pickup
    ? {
        id: text(raw.pickup.id),
        pickupCode: text(raw.pickup.pickupCode),
        status: text(raw.pickup.status, 'PENDING'),
        statusLabel: labelOf(PICKUP_STATUSES, raw.pickup.status, raw.pickup.statusLabel),
        verifiedAt: text(raw.pickup.verifiedAt),
        verifiedBy: text(raw.pickup.verifiedBy),
        remark: text(raw.pickup.remark)
      }
    : null
  return {
    id: text(raw.id),
    omniNo: text(raw.omniNo),
    externalOrderNo: text(raw.externalOrderNo),
    channelId: text(raw.channelId),
    channelCode: text(raw.channelCode),
    channelType,
    channelTypeLabel: labelOf(OMNI_CHANNEL_TYPES, channelType, raw.channelTypeLabel),
    storeId: text(raw.storeId),
    status,
    statusLabel: labelOf(OMNI_ORDER_STATUSES, status, raw.statusLabel),
    memberId: text(raw.memberId),
    memberName: text(raw.memberName),
    receiverName: text(raw.receiverName),
    receiverPhone: text(raw.receiverPhone),
    receiverAddress: text(raw.receiverAddress),
    subtotalAmount: money(raw.subtotalAmount),
    discountAmount: money(raw.discountAmount),
    totalAmount: money(raw.totalAmount),
    currency: text(raw.currency, 'CNY'),
    pickupRequired: Boolean(raw.pickupRequired),
    pickupCode: text(raw.pickupCode),
    remark: text(raw.remark),
    lines: list(raw.lines).map((line, index) => ({
      id: text(line.id),
      lineNo: num(line.lineNo, index + 1),
      skuCode: text(line.skuCode),
      skuName: text(line.skuName),
      quantity: qty(line.quantity),
      unitPrice: money(line.unitPrice),
      amount: money(line.amount),
      fulfilledQuantity: qty(line.fulfilledQuantity),
      remark: text(line.remark)
    })),
    splits: list(raw.splits).map(toOmniSplit),
    pickup,
    createdAt: text(raw.createdAt),
    updatedAt: text(raw.updatedAt)
  }
}

export function toRetailStock(raw = {}) {
  return {
    id: text(raw.id),
    storeId: text(raw.storeId),
    storeName: text(raw.storeName),
    skuCode: text(raw.skuCode),
    skuName: text(raw.skuName),
    onHandQuantity: qty(raw.onHandQuantity),
    reservedQuantity: qty(raw.reservedQuantity),
    availableQuantity: qty(raw.availableQuantity),
    soldQuantity: qty(raw.soldQuantity),
    unitCost: money(raw.unitCost),
    updatedAt: text(raw.updatedAt)
  }
}

export function toInventoryRecon(raw = {}) {
  const status = text(raw.status, 'DRAFT')
  return {
    id: text(raw.id),
    reconNo: text(raw.reconNo),
    storeId: text(raw.storeId),
    storeName: text(raw.storeName),
    businessDate: text(raw.businessDate),
    status,
    statusLabel: labelOf(RECON_STATUSES, status, raw.statusLabel),
    lineCount: num(raw.lineCount),
    systemQuantity: qty(raw.systemQuantity),
    channelQuantity: qty(raw.channelQuantity),
    diffQuantity: qty(raw.diffQuantity),
    diffAmount: money(raw.diffAmount),
    remark: text(raw.remark),
    createdBy: text(raw.createdBy),
    createdAt: text(raw.createdAt),
    confirmedAt: text(raw.confirmedAt),
    confirmedBy: text(raw.confirmedBy),
    lines: list(raw.lines).map(line => ({
      id: text(line.id),
      skuCode: text(line.skuCode),
      skuName: text(line.skuName),
      systemQuantity: qty(line.systemQuantity),
      channelQuantity: qty(line.channelQuantity),
      diffQuantity: qty(line.diffQuantity),
      unitCost: money(line.unitCost),
      diffAmount: money(line.diffAmount),
      reason: text(line.reason)
    }))
  }
}

export function toCatalogItem(raw = {}) {
  const price = raw.salePrice ?? raw.retailPrice ?? raw.unitPrice ?? raw.price
  return {
    skuCode: text(raw.skuCode || raw.productCode || raw.code),
    skuName: text(raw.skuName || raw.productName || raw.name),
    unit: text(raw.unit, '件'),
    category: text(raw.category || raw.categoryName, '未分类'),
    barcode: text(raw.barcode || raw.skuCode || raw.productCode),
    listPrice: price === undefined || price === null ? null : money(price),
    unitPrice: price === undefined || price === null ? null : money(price)
  }
}

// ---------------------------------------------------------------- 请求适配

export function toStoreRequest(body = {}) {
  return {
    storeNo: body.storeNo || undefined,
    name: body.name,
    region: body.region || undefined,
    address: body.address || undefined,
    contactName: body.contactName || undefined,
    contactPhone: body.contactPhone || undefined,
    status: body.status || 'ACTIVE',
    remark: body.remark || undefined
  }
}

export function toRegisterRequest(body = {}) {
  return {
    registerNo: body.registerNo,
    name: body.name,
    status: body.status || 'ACTIVE',
    remark: body.remark || undefined
  }
}

export function toShiftRequest(body = {}) {
  return {
    storeId: body.storeId,
    registerId: body.registerId,
    cashierId: body.cashierId || undefined,
    cashierName: body.cashierName || undefined,
    openingCash: money(body.openingCash),
    remark: body.remark || undefined
  }
}

export function toShiftCloseRequest(body = {}) {
  return {
    shiftId: body.shiftId,
    countedCash: money(body.countedCash),
    remark: body.remark || undefined
  }
}

export function toDaycloseRequest(body = {}) {
  return {
    storeId: body.storeId,
    businessDate: body.businessDate || undefined,
    countedCash: money(body.countedCash),
    remark: body.remark || undefined
  }
}

export function toPaymentInput(body = {}) {
  return {
    paymentNo: body.paymentNo || undefined,
    method: body.method,
    amount: money(body.amount),
    transactionNo: body.transactionNo || undefined,
    paidAt: body.paidAt || undefined,
    remark: body.remark || undefined
  }
}

export function toPosOrderRequest(body = {}) {
  return {
    clientOrderNo: body.clientOrderNo || undefined,
    storeId: body.storeId,
    registerId: body.registerId || undefined,
    shiftId: body.shiftId || undefined,
    memberId: body.memberId || undefined,
    memberName: body.memberName || undefined,
    salesChannel: body.salesChannel || 'STORE',
    offline: Boolean(body.offline),
    occurredAt: body.occurredAt || undefined,
    discountAmount: body.discountAmount === undefined || body.discountAmount === null
      ? undefined : money(body.discountAmount),
    autoPricing: body.autoPricing !== false,
    promotionIds: Array.isArray(body.promotionIds) && body.promotionIds.length
      ? body.promotionIds.slice() : undefined,
    remark: body.remark || undefined,
    lines: list(body.lines).map(line => ({
      skuCode: line.skuCode,
      skuName: line.skuName || undefined,
      unit: line.unit || undefined,
      quantity: qty(line.quantity),
      listPrice: line.listPrice === undefined || line.listPrice === null ? undefined : money(line.listPrice),
      unitPrice: money(line.unitPrice),
      remark: line.remark || undefined
    })),
    payments: Array.isArray(body.payments) && body.payments.length
      ? body.payments.map(toPaymentInput) : undefined
  }
}

export function toRefundRequest(body = {}) {
  return {
    refundNo: body.refundNo || undefined,
    paymentId: body.paymentId || undefined,
    reason: body.reason,
    lines: Array.isArray(body.lines) && body.lines.length
      ? body.lines.map(line => ({
          orderLineId: line.orderLineId,
          quantity: qty(line.quantity)
        }))
      : undefined
  }
}

export function toPromotionRequest(body = {}) {
  return {
    campaignNo: body.campaignNo || undefined,
    name: body.name,
    type: body.type,
    priority: num(body.priority),
    stackable: Boolean(body.stackable),
    storeId: body.storeId || undefined,
    startAt: body.startAt || undefined,
    endAt: body.endAt || undefined,
    minAmount: money(body.minAmount),
    discountRate: body.discountRate === undefined || body.discountRate === null
      ? undefined : num(body.discountRate),
    reduceAmount: body.reduceAmount === undefined || body.reduceAmount === null
      ? undefined : money(body.reduceAmount),
    description: body.description || undefined,
    rules: list(body.rules).map(rule => ({
      skuCode: rule.skuCode || undefined,
      minQuantity: qty(rule.minQuantity),
      minAmount: money(rule.minAmount),
      discountRate: rule.discountRate === undefined || rule.discountRate === null
        ? undefined : num(rule.discountRate),
      reduceAmount: rule.reduceAmount === undefined || rule.reduceAmount === null
        ? undefined : money(rule.reduceAmount)
    }))
  }
}

export function toOmniChannelRequest(body = {}) {
  return {
    channelCode: body.channelCode,
    channelName: body.channelName,
    channelType: body.channelType,
    status: body.status || 'ACTIVE',
    remark: body.remark || undefined
  }
}

export function toOmniOrderRequest(body = {}) {
  return {
    externalOrderNo: body.externalOrderNo,
    channelCode: body.channelCode,
    memberId: body.memberId || undefined,
    memberName: body.memberName || undefined,
    receiverName: body.receiverName || undefined,
    receiverPhone: body.receiverPhone || undefined,
    receiverAddress: body.receiverAddress || undefined,
    pickupRequired: Boolean(body.pickupRequired),
    storeId: body.storeId || undefined,
    remark: body.remark || undefined,
    lines: list(body.lines).map(line => ({
      skuCode: line.skuCode,
      skuName: line.skuName || undefined,
      quantity: qty(line.quantity),
      unitPrice: money(line.unitPrice),
      remark: line.remark || undefined
    }))
  }
}

export function toOmniRouteRequest(body = {}) {
  return {
    storeId: body.storeId || undefined,
    strategy: body.strategy || (body.storeId ? 'STORE' : 'AUTO')
  }
}

export function toOmniSplitRequest(body = {}) {
  return {
    splits: list(body.splits).map(group => ({
      storeId: group.storeId,
      lines: list(group.lines).map(line => ({
        orderLineId: line.orderLineId,
        quantity: qty(line.quantity)
      }))
    }))
  }
}

export function toShipRequest(body = {}) {
  return {
    carrier: body.carrier || undefined,
    trackingNo: body.trackingNo || undefined
  }
}

export function toStockRequest(body = {}) {
  return {
    storeId: body.storeId,
    skuCode: body.skuCode,
    skuName: body.skuName || undefined,
    onHandQuantity: qty(body.onHandQuantity),
    unitCost: money(body.unitCost)
  }
}

export function toReconRequest(body = {}) {
  return {
    storeId: body.storeId,
    businessDate: body.businessDate || undefined,
    remark: body.remark || undefined,
    applyAdjustment: Boolean(body.applyAdjustment),
    lines: list(body.lines).map(line => ({
      skuCode: line.skuCode,
      skuName: line.skuName || undefined,
      channelQuantity: qty(line.channelQuantity),
      unitCost: line.unitCost === undefined || line.unitCost === null ? undefined : money(line.unitCost),
      reason: line.reason || undefined
    }))
  }
}
