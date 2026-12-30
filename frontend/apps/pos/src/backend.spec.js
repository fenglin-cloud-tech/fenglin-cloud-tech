import { describe, expect, it } from 'vitest'
import {
  toCatalogItem,
  toDayclose,
  toOmniSplitRequest,
  toPaymentInput,
  toPosOrder,
  toPosOrderPage,
  toPosOrderRequest,
  toPromotionRequest,
  toReconRequest,
  toRegisterRequest,
  toRetailStock,
  toStoreRequest
} from './backend'

describe('请求适配 · 只提交契约字段', () => {
  it('门店请求剔除视图层临时字段', () => {
    const request = toStoreRequest({
      name: '测试门店',
      storeNo: 'T-001',
      registerCount: 9,
      statusLabel: '营业中',
      unknown: 'x'
    })
    expect(request).toMatchObject({ name: '测试门店', storeNo: 'T-001', status: 'ACTIVE' })
    expect('registerCount' in request).toBe(false)
    expect('statusLabel' in request).toBe(false)
    expect('unknown' in request).toBe(false)
  })

  it('收银台请求保留编号、名称与状态', () => {
    expect(toRegisterRequest({ registerNo: 'T-001-01', name: '1 号台', status: 'INACTIVE' }))
      .toEqual({ registerNo: 'T-001-01', name: '1 号台', status: 'INACTIVE', remark: undefined })
  })

  it('POS 订单请求归一数量金额并剔除本地库存字段', () => {
    const request = toPosOrderRequest({
      storeId: 'store_1',
      registerId: 'reg_1',
      offline: true,
      clientOrderNo: 'OFF-1',
      autoPricing: true,
      manualDiscountView: 10,
      lines: [{
        skuCode: 'SKU-1',
        skuName: '商品 1',
        quantity: 2.00001,
        unitPrice: 12.345,
        listPrice: 15,
        availableQuantity: 99
      }],
      payments: [{ method: 'WECHAT', amount: 20.005, transactionNo: 'WX-1', extra: true }]
    })
    expect(request.clientOrderNo).toBe('OFF-1')
    expect(request.offline).toBe(true)
    expect(request.lines).toEqual([{
      skuCode: 'SKU-1',
      skuName: '商品 1',
      unit: undefined,
      quantity: 2,
      listPrice: 15,
      unitPrice: 12.35,
      remark: undefined
    }])
    expect(request.payments[0]).toEqual({
      paymentNo: undefined,
      method: 'WECHAT',
      amount: 20.01,
      transactionNo: 'WX-1',
      paidAt: undefined,
      remark: undefined
    })
    expect('manualDiscountView' in request).toBe(false)
    expect('availableQuantity' in request.lines[0]).toBe(false)
  })

  it('订单请求可省略空优惠与空支付', () => {
    const request = toPosOrderRequest({
      storeId: 'store_1',
      lines: [{ skuCode: 'SKU-1', quantity: 1, unitPrice: 10 }]
    })
    expect(request.discountAmount).toBeUndefined()
    expect(request.payments).toBeUndefined()
    expect(request.promotionIds).toBeUndefined()
    expect(request.autoPricing).toBe(true)
  })

  it('促销请求转换折扣率并映射规则', () => {
    const request = toPromotionRequest({
      name: '满减',
      type: 'FULL_REDUCTION',
      priority: 10,
      stackable: false,
      storeId: undefined,
      minAmount: 100,
      reduceAmount: 15,
      discountRate: null,
      rules: [{ skuCode: 'SKU-1', minQuantity: 2, minAmount: 0, discountRate: 0.1, reduceAmount: null }]
    })
    expect(request.storeId).toBeUndefined()
    expect(request.discountRate).toBeUndefined()
    expect(request.rules).toEqual([{
      skuCode: 'SKU-1',
      minQuantity: 2,
      minAmount: 0,
      discountRate: 0.1,
      reduceAmount: undefined
    }])
  })

  it('全渠道拆单请求按分组映射订单行数量', () => {
    expect(toOmniSplitRequest({
      splits: [
        { storeId: 'store_1', lines: [{ orderLineId: 'line_1', quantity: 2, skuName: 'x' }] },
        { storeId: 'store_2', lines: [{ orderLineId: 'line_2', quantity: 1 }] }
      ]
    })).toEqual({
      splits: [
        { storeId: 'store_1', lines: [{ orderLineId: 'line_1', quantity: 2 }] },
        { storeId: 'store_2', lines: [{ orderLineId: 'line_2', quantity: 1 }] }
      ]
    })
  })

  it('支付输入归一金额并剔除视图字段', () => {
    expect(toPaymentInput({ method: 'CASH', amount: 100.005, methodLabel: '现金', status: 'SUCCESS' }))
      .toEqual({
        paymentNo: undefined,
        method: 'CASH',
        amount: 100.01,
        transactionNo: undefined,
        paidAt: undefined,
        remark: undefined
      })
  })

  it('对账请求保留盘点数量与差异原因', () => {
    const request = toReconRequest({
      storeId: 'store_1',
      applyAdjustment: true,
      lines: [{ skuCode: 'SKU-1', channelQuantity: 10, unitCost: 2, reason: '盘点', systemQuantity: 99 }]
    })
    expect(request.applyAdjustment).toBe(true)
    expect(request.lines[0]).toEqual({
      skuCode: 'SKU-1',
      skuName: undefined,
      channelQuantity: 10,
      unitCost: 2,
      reason: '盘点'
    })
  })
})

describe('响应适配 · 契约字段与标签兜底', () => {
  it('空订单返回安全默认值', () => {
    const order = toPosOrder({})
    expect(order.status).toBe('PENDING_PAYMENT')
    expect(order.statusLabel).toBe('待支付')
    expect(order.salesChannelLabel).toBe('门店购')
    expect(order.lines).toEqual([])
    expect(order.payments).toEqual([])
    expect(order.refunds).toEqual([])
    expect(order.totalAmount).toBe(0)
  })

  it('订单行与支付金额归一、标签兜底', () => {
    const order = toPosOrder({
      id: 'o1',
      status: 'PAID',
      lines: [{ id: 'l1', skuCode: 'SKU-1', quantity: 2.55555, unitPrice: '12.345', lineAmount: '24.69' }],
      payments: [{ id: 'p1', method: 'WECHAT', amount: '20.005', refundedAmount: '0.10' }]
    })
    expect(order.statusLabel).toBe('已支付')
    expect(order.lines[0].quantity).toBe(2.5556)
    expect(order.lines[0].unitPrice).toBe(12.35)
    expect(order.lines[0].lineAmount).toBe(24.69)
    expect(order.payments[0].methodLabel).toBe('微信支付')
    expect(order.payments[0].amount).toBe(20.01)
    expect(order.payments[0].refundedAmount).toBe(0.1)
  })

  it('订单分页在缺少 total 时回退到条目数', () => {
    const page = toPosOrderPage({ items: [{ id: 'o1' }, { id: 'o2' }] })
    expect(page.total).toBe(2)
    expect(page.items).toHaveLength(2)
    expect(page.page).toBe(1)
  })

  it('商品目录优先取售价并保留空价格', () => {
    expect(toCatalogItem({ skuCode: 'SKU-1', productName: '商品 1', salePrice: 12.345 }))
      .toMatchObject({ skuCode: 'SKU-1', skuName: '商品 1', listPrice: 12.35, unitPrice: 12.35 })
    expect(toCatalogItem({ skuCode: 'SKU-2', productName: '商品 2' }).unitPrice).toBeNull()
  })

  it('库存与日结金额归一', () => {
    const stock = toRetailStock({
      storeId: 'store_1',
      skuCode: 'SKU-1',
      onHandQuantity: '10.005',
      reservedQuantity: 2,
      availableQuantity: 8.005,
      unitCost: '3.335'
    })
    expect(stock.onHandQuantity).toBe(10.005)
    expect(stock.availableQuantity).toBe(8.005)
    expect(stock.unitCost).toBe(3.34)

    const dayclose = toDayclose({ grossAmount: '100.005', netAmount: 90, differenceAmount: -1.005 })
    expect(dayclose.grossAmount).toBe(100.01)
    expect(dayclose.netAmount).toBe(90)
    expect(dayclose.differenceAmount).toBe(-1.01)
  })
})
