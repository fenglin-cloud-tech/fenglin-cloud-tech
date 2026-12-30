import { beforeEach, describe, expect, it } from 'vitest'
import { createSeed } from './data'
import { createMockTransport } from './service'

let transport

function call(path, method = 'GET', body) {
  return transport.handle(path, { method, body, actor: '测试店长' })
}

function stock(skuCode, storeId = 'store_sh01') {
  return transport.state.stocks.find(item => item.storeId === storeId && item.skuCode === skuCode)
}

const ORDER_LINES = [{ skuCode: 'SKU-1001', quantity: 2, unitPrice: 128 }]
// SKU-1001 ×2：咖啡豆第二件 9 折（25.60）→ 全场 95 折（11.52）→ 满 100 减 15（15.00）
const ORDER_TOTAL = 203.88

beforeEach(() => {
  transport = createMockTransport(createSeed(), { delay: 0 })
})

describe('POS 订单 · 创建与幂等', () => {
  it('离线单以 clientOrderNo 幂等，重复补传不重复扣库存', async () => {
    const body = {
      storeId: 'store_sh01',
      registerId: 'reg_store_sh01_1',
      shiftId: 'shift_sh01_1',
      autoPricing: true,
      offline: true,
      clientOrderNo: 'OFF-TEST-0001',
      lines: ORDER_LINES,
      payments: [{ method: 'WECHAT', amount: ORDER_TOTAL, transactionNo: 'WX-IDEMP-1' }]
    }
    const first = await call('/api/crm/pos/orders', 'POST', body)
    expect(first.status).toBe('PAID')
    expect(first.promotionDiscountAmount).toBe(52.12)
    expect(first.totalAmount).toBe(ORDER_TOTAL)
    expect(first.clientOrderNo).toBe('OFF-TEST-0001')
    expect(stock('SKU-1001').onHandQuantity).toBe(46)
    expect(stock('SKU-1001').reservedQuantity).toBe(4)
    expect(stock('SKU-1001').soldQuantity).toBe(134)

    const second = await call('/api/crm/pos/orders', 'POST', body)
    expect(second.id).toBe(first.id)
    expect(transport.state.orders).toHaveLength(6)
    expect(stock('SKU-1001').onHandQuantity).toBe(46)
  })

  it('离线单缺少 clientOrderNo 时返回 400', async () => {
    await expect(call('/api/crm/pos/orders', 'POST', {
      storeId: 'store_sh01',
      offline: true,
      lines: ORDER_LINES
    })).rejects.toMatchObject({ status: 400 })
  })

  it('挂单预留库存，收款校验合计并转为已售', async () => {
    const order = await call('/api/crm/pos/orders', 'POST', {
      storeId: 'store_sh01',
      registerId: 'reg_store_sh01_1',
      shiftId: 'shift_sh01_1',
      lines: ORDER_LINES
    })
    expect(order.status).toBe('PENDING_PAYMENT')
    expect(order.totalAmount).toBe(ORDER_TOTAL)
    expect(stock('SKU-1001').reservedQuantity).toBe(6)
    expect(stock('SKU-1001').onHandQuantity).toBe(48)

    await expect(call(`/api/crm/pos/orders/${order.id}/checkout`, 'POST', [
      { method: 'WECHAT', amount: 100 }
    ])).rejects.toMatchObject({ status: 400 })
    expect(stock('SKU-1001').reservedQuantity).toBe(6)

    const paid = await call(`/api/crm/pos/orders/${order.id}/checkout`, 'POST', [
      { method: 'WECHAT', amount: ORDER_TOTAL, transactionNo: 'WX-PAY-1' }
    ])
    expect(paid.status).toBe('PAID')
    expect(paid.paidAmount).toBe(ORDER_TOTAL)
    expect(stock('SKU-1001').onHandQuantity).toBe(46)
    expect(stock('SKU-1001').reservedQuantity).toBe(4)
  })

  it('重复渠道流水返回 409 且回滚预留库存', async () => {
    await call('/api/crm/pos/orders', 'POST', {
      storeId: 'store_sh01',
      lines: ORDER_LINES,
      payments: [{ method: 'WECHAT', amount: ORDER_TOTAL, transactionNo: 'WX-DUP-1' }]
    })
    await expect(call('/api/crm/pos/orders', 'POST', {
      storeId: 'store_sh01',
      lines: ORDER_LINES,
      payments: [{ method: 'WECHAT', amount: ORDER_TOTAL, transactionNo: 'WX-DUP-1' }]
    })).rejects.toMatchObject({ status: 409 })
    expect(stock('SKU-1001').onHandQuantity).toBe(46)
    expect(stock('SKU-1001').reservedQuantity).toBe(4)
  })

  it('可用库存不足时拒绝开单且不扣减库存', async () => {
    await expect(call('/api/crm/pos/orders', 'POST', {
      storeId: 'store_sh01',
      lines: [{ skuCode: 'SKU-1004', quantity: 7, unitPrice: 899 }]
    })).rejects.toMatchObject({ status: 409 })
    expect(stock('SKU-1004').reservedQuantity).toBe(3)
  })
})

describe('POS 退货 · 金额与库存冲正', () => {
  it('按行净额退款，累计退满后状态为已全额退货', async () => {
    const refund = await call('/api/crm/pos/orders/pos_order_2/refunds', 'POST', {
      reason: '顾客退货',
      lines: [{ orderLineId: 'pos_order_2_l1', quantity: 1 }]
    })
    expect(refund.refundedAmount).toBe(1005.1)
    expect(refund.status).toBe('REFUNDED')
    expect(refund.refunds.at(-1).amount).toBe(854.05)
    expect(refund.payments[0].refundedAmount).toBe(1005.1)
    expect(refund.payments[0].status).toBe('REFUNDED')
    expect(stock('SKU-1004').onHandQuantity).toBe(10)
    expect(stock('SKU-1004').soldQuantity).toBe(40)
  })

  it('退货数量超过可退数量返回 409', async () => {
    await expect(call('/api/crm/pos/orders/pos_order_1/refunds', 'POST', {
      reason: '超量退货',
      lines: [{ orderLineId: 'pos_order_1_l1', quantity: 3 }]
    })).rejects.toMatchObject({ status: 409 })
  })

  it('退款单号幂等，重复提交返回原订单', async () => {
    const body = {
      refundNo: 'RF-IDEMP-1',
      reason: '顾客退货',
      lines: [{ orderLineId: 'pos_order_1_l1', quantity: 1 }]
    }
    const first = await call('/api/crm/pos/orders/pos_order_1/refunds', 'POST', body)
    const second = await call('/api/crm/pos/orders/pos_order_1/refunds', 'POST', body)
    expect(second.refundedAmount).toBe(first.refundedAmount)
    expect(second.refunds).toHaveLength(1)
  })

  it('未支付订单不可退货', async () => {
    await expect(call('/api/crm/pos/orders/pos_order_3/refunds', 'POST', {
      reason: '未支付退货'
    })).rejects.toMatchObject({ status: 409 })
  })
})

describe('班次与日结', () => {
  it('交班按备用金 + 现金销售 − 现金退款计算长短款', async () => {
    const shift = await call('/api/crm/pos/shifts/close', 'POST', {
      shiftId: 'shift_sh01_1',
      countedCash: 1350
    })
    expect(shift.status).toBe('CLOSED')
    expect(shift.cashSales).toBe(1005.1)
    expect(shift.cashRefunds).toBe(151.05)
    expect(shift.expectedCash).toBe(1354.05)
    expect(shift.differenceAmount).toBe(-4.05)
  })

  it('同一收银台不可重复开班', async () => {
    await expect(call('/api/crm/retail/shifts', 'POST', {
      storeId: 'store_sh01',
      registerId: 'reg_store_sh01_1',
      openingCash: 300
    })).rejects.toMatchObject({ status: 409 })
  })

  it('日结汇总订单、优惠、退款与现金渠道，重复日结返回 409', async () => {
    const dayclose = await call('/api/crm/pos/dayclose', 'POST', {
      storeId: 'store_sh01',
      countedCash: 1400
    })
    expect(dayclose.orderCount).toBe(2)
    expect(dayclose.grossAmount).toBe(1452)
    expect(dayclose.discountAmount).toBe(87.6)
    expect(dayclose.refundAmount).toBe(151.05)
    expect(dayclose.netAmount).toBe(1213.35)
    expect(dayclose.cashAmount).toBe(854.05)
    expect(dayclose.nonCashAmount).toBe(359.3)
    expect(dayclose.openingCash).toBe(500)
    expect(dayclose.expectedCash).toBe(1354.05)
    expect(dayclose.differenceAmount).toBe(45.95)

    await expect(call('/api/crm/pos/dayclose', 'POST', {
      storeId: 'store_sh01',
      countedCash: 1400
    })).rejects.toMatchObject({ status: 409 })
  })
})

describe('促销发布', () => {
  it('同门店同优先级时间重叠时发布冲突', async () => {
    const draft = await call('/api/crm/promotions', 'POST', {
      name: '冲突活动',
      type: 'PERCENT_DISCOUNT',
      priority: 20,
      stackable: true,
      storeId: undefined,
      startAt: new Date(Date.now() - 3600000).toISOString().slice(0, 19),
      endAt: new Date(Date.now() + 86400000).toISOString().slice(0, 19),
      discountRate: 0.03
    })
    expect(draft.status).toBe('DRAFT')
    await expect(call(`/api/crm/promotions/${draft.id}/publish`, 'POST', {}))
      .rejects.toMatchObject({ status: 409 })
  })

  it('无冲突草稿可发布并参与价格试算', async () => {
    const draft = await call('/api/crm/promotions', 'POST', {
      name: '无冲突活动',
      type: 'FULL_REDUCTION',
      priority: 88,
      stackable: true,
      startAt: new Date(Date.now() - 3600000).toISOString().slice(0, 19),
      endAt: new Date(Date.now() + 86400000).toISOString().slice(0, 19),
      minAmount: 50,
      reduceAmount: 5
    })
    const published = await call(`/api/crm/promotions/${draft.id}/publish`, 'POST', {})
    expect(published.status).toBe('ACTIVE')

    const calc = await call('/api/crm/pricing/calculate', 'POST', {
      storeId: 'store_sh01',
      lines: [{ skuCode: 'SKU-1001', quantity: 1, unitPrice: 100 }]
    })
    expect(calc.discountAmount).toBe(9.75)
    expect(calc.appliedCampaignIds).toContain(draft.id)
  })
})

describe('全渠道履约', () => {
  it('外部订单幂等接入，自动路由锁库，自提核销后完成订单', async () => {
    const body = {
      externalOrderNo: 'MP-TEST-0001',
      channelCode: 'MINIAPP',
      pickupRequired: true,
      receiverName: '测试顾客',
      lines: [
        { skuCode: 'SKU-1004', quantity: 1, unitPrice: 899 },
        { skuCode: 'SKU-1002', quantity: 1, unitPrice: 69 }
      ]
    }
    const accepted = await call('/api/crm/omni/orders', 'POST', body)
    expect(accepted.status).toBe('ACCEPTED')
    expect(accepted.pickupCode).toMatch(/^PK-/)

    const repeated = await call('/api/crm/omni/orders', 'POST', body)
    expect(repeated.id).toBe(accepted.id)
    expect(transport.state.omniOrders).toHaveLength(5)

    const routed = await call(`/api/crm/omni/orders/${accepted.id}/route`, 'POST', {})
    expect(routed.status).toBe('ROUTED')
    expect(routed.splits).toHaveLength(1)
    expect(routed.splits[0].fulfillments[0].type).toBe('PICKUP')
    expect(stock('SKU-1004').reservedQuantity).toBe(4)

    const verified = await call(`/api/crm/omni/pickup/${routed.pickupCode}/verify`, 'POST', {})
    expect(verified.status).toBe('FULFILLED')
    expect(verified.pickup.status).toBe('VERIFIED')
    expect(stock('SKU-1004').onHandQuantity).toBe(8)
    expect(stock('SKU-1004').reservedQuantity).toBe(3)

    const again = await call(`/api/crm/omni/pickup/${routed.pickupCode}/verify`, 'POST', {})
    expect(again.status).toBe('FULFILLED')
  })

  it('拆单任一门店锁库失败时整单回滚', async () => {
    const accepted = await call('/api/crm/omni/orders', 'POST', {
      externalOrderNo: 'MP-TEST-0002',
      channelCode: 'MINIAPP',
      pickupRequired: false,
      lines: [
        { skuCode: 'SKU-1004', quantity: 1, unitPrice: 899 },
        { skuCode: 'SKU-1002', quantity: 1, unitPrice: 69 }
      ]
    })
    const [firstLine] = accepted.lines
    await expect(call(`/api/crm/omni/orders/${accepted.id}/split`, 'POST', {
      splits: [{ storeId: 'store_hz01', lines: [{ orderLineId: firstLine.id, quantity: 1 }] }]
    })).rejects.toMatchObject({ status: 409 })
    expect(stock('SKU-1004', 'store_hz01').reservedQuantity).toBe(0)

    const split = await call(`/api/crm/omni/orders/${accepted.id}/split`, 'POST', {
      splits: [
        { storeId: 'store_sh01', lines: [{ orderLineId: firstLine.id, quantity: 1 }] },
        { storeId: 'store_hz01', lines: [{ orderLineId: accepted.lines[1].id, quantity: 1 }] }
      ]
    })
    expect(split.status).toBe('SPLIT')
    expect(split.splits).toHaveLength(2)
    expect(stock('SKU-1004').reservedQuantity).toBe(4)
    expect(stock('SKU-1002', 'store_hz01').reservedQuantity).toBe(1)
  })

  it('发货后将预留库存转为已售并完成订单', async () => {
    const shipped = await call('/api/crm/omni/fulfillments/ful_1/ship', 'POST', {
      carrier: '顺丰速运',
      trackingNo: 'SF-TEST-1'
    })
    expect(shipped.status).toBe('FULFILLED')
    expect(shipped.lines[0].fulfilledQuantity).toBe(2)
    expect(stock('SKU-1001').onHandQuantity).toBe(46)
    expect(stock('SKU-1001').reservedQuantity).toBe(2)
    expect(stock('SKU-1001').soldQuantity).toBe(134)
  })

  it('自提履约先备货再凭自提码核销', async () => {
    const ready = await call('/api/crm/omni/fulfillments/ful_2a/ready-pickup', 'POST', {})
    expect(ready.status).toBe('FULFILLING')
    const fulfillment = ready.splits
      .flatMap(split => split.fulfillments)
      .find(item => item.id === 'ful_2a')
    expect(fulfillment.status).toBe('READY')

    const verified = await call('/api/crm/omni/pickup/PK-9017/verify', 'POST', {})
    expect(verified.status).toBe('FULFILLED')
    expect(stock('SKU-1003').onHandQuantity).toBe(21)
    expect(stock('SKU-1002', 'store_hz01').onHandQuantity).toBe(50)
  })
})

describe('门店库存与渠道对账', () => {
  it('在手数量低于预留数量返回 409', async () => {
    await expect(call('/api/crm/retail/inventory', 'POST', {
      storeId: 'store_sh01',
      skuCode: 'SKU-1001',
      onHandQuantity: 1,
      unitCost: 76
    })).rejects.toMatchObject({ status: 409 })
  })

  it('渠道数量低于预留时不可确认回写，确认后更新在手库存', async () => {
    const draft = await call('/api/crm/retail/inventory/reconcile', 'POST', {
      storeId: 'store_sh01',
      lines: [{ skuCode: 'SKU-1004', channelQuantity: 2, unitCost: 620, reason: '盘点差异' }]
    })
    expect(draft.status).toBe('DRAFT')
    expect(draft.diffQuantity).toBe(-7)
    await expect(call(`/api/crm/retail/inventory/reconciliations/${draft.id}/confirm`, 'POST', {}))
      .rejects.toMatchObject({ status: 409 })

    const valid = await call('/api/crm/retail/inventory/reconcile', 'POST', {
      storeId: 'store_sh01',
      lines: [{ skuCode: 'SKU-1004', channelQuantity: 12, unitCost: 620, reason: '补录入库' }]
    })
    const confirmed = await call(
      `/api/crm/retail/inventory/reconciliations/${valid.id}/confirm`,
      'POST',
      {}
    )
    expect(confirmed.status).toBe('CONFIRMED')
    expect(stock('SKU-1004').onHandQuantity).toBe(12)
    expect(stock('SKU-1004').availableQuantity).toBe(9)
  })

  it('创建即确认的对账单直接回写库存', async () => {
    const recon = await call('/api/crm/retail/inventory/reconcile', 'POST', {
      storeId: 'store_sh01',
      applyAdjustment: true,
      lines: [{ skuCode: 'SKU-1006', channelQuantity: 30, unitCost: 58 }]
    })
    expect(recon.status).toBe('CONFIRMED')
    expect(stock('SKU-1006').onHandQuantity).toBe(30)
  })
})
