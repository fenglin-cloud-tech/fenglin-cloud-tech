import { beforeEach, describe, expect, it } from 'vitest'
import { createMockTransport } from './transport'
import { createSeed } from './data'

let transport

beforeEach(() => {
  transport = createMockTransport(createSeed(), { delay: 0 })
})

const call = (path, method = 'GET', body) => transport.handle(path, { method, body, actor: '测试用户' })

describe('供应链 mock 传输层 /api/scm/**', () => {
  it('供应商准入审核通过后状态与等级同步更新', async () => {
    const before = await call('/api/scm/suppliers/sup_007')
    expect(before.status).toBe('PENDING_REVIEW')

    const reviewed = await call('/api/scm/suppliers/sup_007/review', 'POST', {
      decision: 'APPROVE',
      grade: 'B',
      category: 'MACHINING',
      comment: '资质齐全，同意准入'
    })
    expect(reviewed.status).toBe('ACTIVE')
    expect(reviewed.grade).toBe('B')
    expect(reviewed.admission.reviewer).toBe('测试用户')
    expect(reviewed.admission.comment).toBe('资质齐全，同意准入')
  })

  it('供应商冻结、解冻与黑名单校验状态', async () => {
    const frozen = await call('/api/scm/suppliers/sup_001/freeze', 'POST', { reason: '质量整改期间暂停下单' })
    expect(frozen.status).toBe('FROZEN')
    const unfrozen = await call('/api/scm/suppliers/sup_001/unfreeze', 'POST')
    expect(unfrozen.status).toBe('ACTIVE')
    await expect(call('/api/scm/suppliers/sup_009/blacklist', 'POST', { reason: '重复列入黑名单' }))
      .rejects.toThrow('仅合格在册或已冻结的供应商可加入黑名单')
  })

  it('绩效评分按权重计算总分并回写评级', async () => {
    const evaluation = await call('/api/scm/suppliers/sup_001/evaluations', 'POST', {
      period: '2027-Q1',
      quality: 96,
      delivery: 92,
      price: 88,
      service: 94,
      comment: '表现稳定'
    })
    expect(evaluation.score).toBe(92.8)
    expect(evaluation.level).toBe('A_PLUS')
    const detail = await call('/api/scm/suppliers/sup_001')
    expect(detail.performance.period).toBe('2027-Q1')
    expect(detail.performance.score).toBe(92.8)
    expect(detail.grade).toBe('A_PLUS')
    expect(detail.evaluations[0].comment).toBe('表现稳定')
  })

  it('采购收货更新库存并按移动加权平均重算成本，退货回写出库', async () => {
    const stockBefore = await call('/api/scm/inventory/stock?materialId=mat_006&warehouseId=wh_001')
    const rowBefore = stockBefore.items[0]
    expect(rowBefore.onHand).toBe(96)
    expect(rowBefore.movingAvgCost).toBe(57.2)

    const received = await call('/api/scm/purchase/orders/po_001/receipts', 'POST', {
      date: '2026-12-18',
      remark: '首批全检合格',
      lines: [{ lineId: 'pol_0011', quantity: 100 }]
    })
    expect(received.status).toBe('RECEIVED')
    expect(received.receivedQuantity).toBe(100)
    expect(received.receipts).toHaveLength(1)

    const stockAfter = await call('/api/scm/inventory/stock?materialId=mat_006&warehouseId=wh_001')
    expect(stockAfter.items[0].onHand).toBe(196)
    expect(stockAfter.items[0].movingAvgCost).toBeCloseTo(57.6082, 3)

    const returned = await call('/api/scm/purchase/orders/po_001/returns', 'POST', {
      lines: [{ lineId: 'pol_0011', quantity: 10 }]
    })
    expect(returned.receipts).toHaveLength(2)
    expect(returned.receipts[1].type).toBe('RETURN')
    const stockAfterReturn = await call('/api/scm/inventory/stock?materialId=mat_006&warehouseId=wh_001')
    expect(stockAfterReturn.items[0].onHand).toBe(186)
  })

  it('未批准订单不可收货，超量收货被拒绝', async () => {
    await expect(call('/api/scm/purchase/orders/po_004/receipts', 'POST', {
      lines: [{ lineId: 'pol_0041', quantity: 1 }]
    })).rejects.toThrow('仅已批准或部分收货的采购订单可办理收货')

    await expect(call('/api/scm/purchase/orders/po_001/receipts', 'POST', {
      lines: [{ lineId: 'pol_0011', quantity: 101 }]
    })).rejects.toThrow('收货数量超过未收数量')
  })

  it('出入库与调拨生成流水并校验可用库存', async () => {
    const inbound = await call('/api/scm/inventory/movements', 'POST', {
      type: 'INBOUND',
      warehouseId: 'wh_001',
      materialId: 'mat_009',
      quantity: 100,
      unitCost: 10
    })
    expect(inbound.type).toBe('INBOUND')

    const stockAfterIn = await call('/api/scm/inventory/stock?materialId=mat_009&warehouseId=wh_001')
    expect(stockAfterIn.items[0].onHand).toBe(720)
    expect(stockAfterIn.items[0].movingAvgCost).toBeCloseTo(9.6986, 3)

    await expect(call('/api/scm/inventory/movements', 'POST', {
      type: 'OUTBOUND',
      warehouseId: 'wh_001',
      materialId: 'mat_009',
      quantity: 9999
    })).rejects.toThrow('可用库存不足')

    const transfer = await call('/api/scm/inventory/movements', 'POST', {
      type: 'TRANSFER',
      warehouseId: 'wh_001',
      targetWarehouseId: 'wh_004',
      materialId: 'mat_005',
      quantity: 12
    })
    expect(transfer.type).toBe('TRANSFER')
    const target = await call('/api/scm/inventory/stock?materialId=mat_005&warehouseId=wh_004')
    expect(target.items[0].onHand).toBe(100)
  })

  it('安全库存预警与移动加权平均估值返回视图', async () => {
    const alerts = await call('/api/scm/inventory/alerts')
    expect(alerts.items.length).toBeGreaterThan(0)
    expect(alerts.items.some(item => item.materialCode === 'PT-MOTOR-010')).toBe(true)
    expect(alerts.summary.total).toBe(alerts.items.length)

    const valuation = await call('/api/scm/inventory/valuation')
    expect(valuation.items.length).toBeGreaterThan(5)
    expect(valuation.summary.totalValue).toBeGreaterThan(0)
    const motor = valuation.items.find(item => item.materialCode === 'PT-MOTOR-010')
    expect(motor.movingAvgCost).toBeGreaterThan(0)
    expect(motor.stockValue).toBeGreaterThan(0)
  })

  it('盘点录入差异后关闭会调整库存并生成盈亏流水', async () => {
    const plan = await call('/api/scm/inventory/stocktakes', 'POST', {
      warehouseId: 'wh_001',
      plannedAt: '2026-12-18'
    })
    const line = plan.lines.find(item => item.materialCode === 'PT-BEARING-032')
    const counted = await call(`/api/scm/inventory/stocktakes/${plan.id}/count`, 'POST', {
      lines: [{ lineId: line.id, countedQty: Number(line.bookQty) + 5 }]
    })
    expect(counted.status).toBe('DIFFERENCE')
    expect(counted.diffCount).toBeGreaterThan(0)

    const closed = await call(`/api/scm/inventory/stocktakes/${plan.id}/close`, 'POST')
    expect(closed.status).toBe('CLOSED')
    const stockAfter = await call('/api/scm/inventory/stock?materialId=mat_005&warehouseId=wh_001')
    expect(stockAfter.items[0].onHand).toBe(517)
    const movements = await call('/api/scm/inventory/movements?type=ADJUST')
    expect(movements.items[0].sourceNo).toBe(plan.no)
  })

  it('预留占用可用库存并可释放', async () => {
    const reservation = await call('/api/scm/inventory/reservations', 'POST', {
      materialId: 'mat_007',
      warehouseId: 'wh_003',
      quantity: 100,
      sourceType: '销售订单',
      sourceNo: 'SO-TEST-001',
      requiredAt: '2026-12-25'
    })
    expect(reservation.status).toBe('ACTIVE')
    const stockAfter = await call('/api/scm/inventory/stock?materialId=mat_007&warehouseId=wh_003')
    expect(stockAfter.items[0].reserved).toBe(420)

    await call(`/api/scm/inventory/reservations/${reservation.id}/release`, 'POST')
    const released = await call('/api/scm/inventory/stock?materialId=mat_007&warehouseId=wh_003')
    expect(released.items[0].reserved).toBe(320)
  })

  it('供应商列表支持关键词、状态筛选与分页', async () => {
    const page = await call('/api/scm/suppliers?status=ACTIVE&page=1&size=3')
    expect(page.items).toHaveLength(3)
    expect(page.items.every(item => item.status === 'ACTIVE')).toBe(true)
    expect(page.total).toBeGreaterThan(3)
    const keyword = await call('/api/scm/suppliers?keyword=华芯')
    expect(keyword.items).toHaveLength(1)
    expect(keyword.items[0].name).toContain('华芯')
  })

  it('询价报价仅允许合格供应商，定标写入理由', async () => {
    await expect(call('/api/scm/purchase/rfqs/rfq_002/quotes', 'POST', {
      supplierId: 'sup_008',
      unitPrice: 280
    })).rejects.toThrow('非合格在册状态')

    const quote = await call('/api/scm/purchase/rfqs/rfq_001/quotes', 'POST', {
      supplierId: 'sup_003',
      unitPrice: 1655,
      totalPrice: 66200,
      leadTimeDays: 10
    })
    const awarded = await call('/api/scm/purchase/rfqs/rfq_001/award', 'POST', {
      quoteId: quote.id,
      reason: '综合评分与交付周期最优'
    })
    expect(awarded.status).toBe('AWARDED')
    expect(awarded.awardSupplierId).toBe('sup_003')
    expect(awarded.quotes.find(item => item.id === quote.id).selected).toBe(true)
  })
})
