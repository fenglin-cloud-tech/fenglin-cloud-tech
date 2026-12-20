import { describe, expect, it } from 'vitest'
import { createApi } from './api'

describe('api 客户端（mock 模式）', () => {
  it('主数据来自 meta 接口而非前端硬编码', async () => {
    const api = createApi({ mock: true, latency: 0 })
    const meta = await api.meta()
    expect(meta.sites.map(item => item.id)).toContain('site_sh')
    expect(meta.carriers.length).toBeGreaterThan(0)
    expect(meta.lanes.length).toBeGreaterThan(0)
    expect(meta.vehicles.length).toBeGreaterThan(0)
  })

  it('订单、概览、运价规则与试算接口可用', async () => {
    const api = createApi({ mock: true, latency: 0 })
    const orders = await api.orders.list({ status: 'CONFIRMED', page: 1, size: 20 })
    expect(orders.items.length).toBeGreaterThan(0)
    expect(orders.statusCounts.CONFIRMED).toBeGreaterThan(0)

    const overview = await api.overview()
    expect(overview.activeDispatches).toBeGreaterThan(0)
    expect(overview.openAlerts).toBeGreaterThan(0)

    const rules = await api.freight.rules.list({})
    expect(Array.isArray(rules)).toBe(true)
    expect(rules[0].ruleCode).toBeTruthy()

    const quote = await api.freight.calculate({
      shipmentId: 'sp_03',
      direction: 'CUSTOMER',
      billDate: '2026-12-20',
      dryRun: true
    })
    expect(quote.calc.totalAmount).toBeGreaterThan(0)
    expect(quote.lines.length).toBeGreaterThan(0)
  })

  it('轨迹和温度接口返回契约字段', async () => {
    const api = createApi({ mock: true, latency: 0 })
    const track = await api.tracking.track('sp_03')
    expect(track.points.length).toBeGreaterThan(0)
    expect(track.summary.excursionCount).toBe(1)

    const temperature = await api.tracking.temperatures('sp_03')
    expect(temperature.points.some(point => point.isExcursion)).toBe(true)
  })
})
