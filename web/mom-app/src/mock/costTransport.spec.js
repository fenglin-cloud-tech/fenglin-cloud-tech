import { describe, expect, it } from 'vitest'
import { createMockTransport } from './transport'
import { createSeed } from './data'

function transport() {
  return createMockTransport(createSeed(), { delay: 0 })
}

describe('制造域成本核算 mock 传输层', () => {
  it('标准成本包含料工费与版本，已发布版本可用于组件卷积', async () => {
    const api = transport()
    const rows = await api.handle('/api/mom/cost/standards', { method: 'GET' })
    const released = rows.find(item => item.materialCode === 'FG-FLM-200'
      && item.status === 'RELEASED' && item.period === '2026-12')
    expect(released).toBeTruthy()
    expect(released.totalCost).toBeGreaterThan(0)
    expect(released.materialCost).toBeGreaterThan(0)
    expect(released.laborCost).toBeGreaterThan(0)
    expect(released.overheadCost).toBeGreaterThan(0)
    expect(released.lines.length).toBeGreaterThan(0)
  })

  it('BOM 逐层卷积生成新草稿版本，并引用组件已发布标准成本', async () => {
    const api = transport()
    const standard = await api.handle('/api/mom/cost/standards/rollup', {
      method: 'POST',
      body: {
        materialId: 'mat_fg_flm200',
        plantId: 'plant_sz',
        period: '2026-12',
        laborRate: 45,
        overheadRate: 30
      }
    })
    expect(standard.status).toBe('DRAFT')
    expect(standard.source).toBe('ROLLUP')
    expect(standard.version).toBeGreaterThan(1)
    const materialLines = standard.lines.filter(line => line.element === 'MATERIAL')
    expect(materialLines.length).toBeGreaterThan(0)
    expect(materialLines.every(line => line.rate > 0 && line.amount > 0)).toBe(true)

    const bom = await api.handle('/api/mom/cost/bom-tree?materialId=mat_fg_flm200', {
      method: 'GET'
    })
    expect(bom.bom.bomNo).toBe('BOM-2026-0001')
    expect(bom.lines.length).toBeGreaterThan(0)
  })

  it('发布标准成本时同期间旧版本自动废止', async () => {
    const api = transport()
    const standards = await api.handle('/api/mom/cost/standards', { method: 'GET' })
    const current = standards.find(item => item.materialCode === 'FG-FLM-200'
      && item.period === '2026-12' && item.status === 'RELEASED')
    const draft = standards.find(item => item.materialCode === 'FG-FLM-200'
      && item.period === '2026-12' && item.status === 'DRAFT')
    const released = await api.handle(`/api/mom/cost/standards/${draft.id}/release`, {
      method: 'POST',
      actor: '成本会计'
    })
    expect(released.status).toBe('RELEASED')
    const after = await api.handle('/api/mom/cost/standards', { method: 'GET' })
    expect(after.find(item => item.id === current.id).status).toBe('OBSOLETE')
  })

  it('料工费归集按来源单据幂等，期间结算生成在制与差异', async () => {
    const api = transport()
    const created = await api.handle('/api/mom/cost/collect', {
      method: 'POST',
      body: {
        orderId: 'wo_6004',
        element: 'LABOR',
        sourceType: 'LABOR_REPORT',
        sourceRef: 'LR-202612-099',
        quantity: 120,
        rate: 46,
        period: '2026-12'
      },
      actor: '成本会计'
    })
    expect(created.amount).toBe(5520)
    await expect(api.handle('/api/mom/cost/collect', {
      method: 'POST',
      body: {
        orderId: 'wo_6004',
        element: 'LABOR',
        sourceType: 'LABOR_REPORT',
        sourceRef: 'LR-202612-099',
        quantity: 120,
        rate: 46,
        period: '2026-12'
      }
    })).rejects.toThrow('已归集')

    const run = await api.handle('/api/mom/cost/run', {
      method: 'POST',
      body: {
        period: '2026-12',
        plantId: 'plant_sz',
        orders: [{ orderId: 'wo_6004', completedQty: 400 }]
      },
      actor: '成本会计'
    })
    expect(run.status).toBe('COMPLETED')
    expect(run.orderCount).toBe(1)
    expect(run.totalActual).toBeGreaterThan(0)
    expect(run.settlements[0].transferredCost).toBeGreaterThan(0)
    expect(run.settlements[0].closingWip).toBe(0)
    expect(run.settlements[0].status).toBe('SETTLED')
    expect(run.settlements[0].variances.length).toBe(6)

    const wip = await api.handle('/api/mom/cost/wip-balances?period=2026-12', { method: 'GET' })
    expect(wip.find(item => item.orderId === 'wo_6004').status).toBe('SETTLED')
  })

  it('价差量差与成本还原按工单与期间查询', async () => {
    const api = transport()
    const variance = await api.handle('/api/mom/cost/orders/wo_6004/variance?period=2026-12', {
      method: 'GET'
    })
    expect(variance.orderNo).toBe('WO-2026-1184')
    expect(variance.variances.length).toBe(6)
    expect(variance.variances.some(item => item.varianceType === 'PRICE')).toBe(true)
    expect(variance.variances.some(item => item.varianceType === 'QUANTITY')).toBe(true)

    const restoration = await api.handle(
      '/api/mom/cost/orders/wo_6004/restoration?period=2026-12&quantity=400',
      { method: 'GET' }
    )
    expect(restoration.materialCode).toBe('FG-FLM-200')
    expect(restoration.quantity).toBe(400)
    expect(restoration.lines.length).toBeGreaterThan(0)
    expect(Math.max(...restoration.lines.map(line => line.level))).toBeGreaterThan(0)
    const restored = restoration.materialCost + restoration.laborCost
      + restoration.overheadCost
    expect(Math.abs(restored - restoration.totalCost)).toBeLessThan(restoration.totalCost * 0.001)
  })
})
