import { describe, expect, it } from 'vitest'
import { createMockTransport, runQuery } from './transport'
import { createSeed } from './data'

describe('数据域 mock 传输层', () => {
  it('驾驶舱列表支持状态与关键词筛选', async () => {
    const transport = createMockTransport()
    expect(transport.handles('/api/bi/dashboards')).toBe(true)

    const all = await transport.handle('/api/bi/dashboards?page=1&size=20')
    expect(all.total).toBeGreaterThanOrEqual(6)

    const draft = await transport.handle('/api/bi/dashboards?status=DRAFT')
    expect(draft.items.length).toBeGreaterThan(0)
    expect(draft.items.every(item => item.status === 'DRAFT')).toBe(true)

    const searched = await transport.handle('/api/bi/dashboards?keyword=收入')
    expect(searched.items.some(item => item.name.includes('收入'))).toBe(true)
  })

  it('驾驶舱详情按区域筛选缩放 KPI，并可发布草稿', async () => {
    const transport = createMockTransport()
    const base = await transport.handle('/api/bi/dashboards/dash_revenue?period=2026-12&org=集团&region=全部')
    const filtered = await transport.handle('/api/bi/dashboards/dash_revenue?period=2026-12&org=集团&region=华东')
    expect(filtered.kpis[0].value).toBeLessThan(base.kpis[0].value)
    expect(filtered.appliedFilters.region).toBe('华东')

    const draft = await transport.handle('/api/bi/dashboards/dash_supply')
    expect(draft.status).toBe('DRAFT')
    const published = await transport.handle('/api/bi/dashboards/dash_supply/publish', { method: 'POST' })
    expect(published.status).toBe('PUBLISHED')
    expect(published.publishedAt).toBeTruthy()
  })

  it('刷新驾驶舱更新刷新时间', async () => {
    const transport = createMockTransport()
    const before = await transport.handle('/api/bi/dashboards/dash_revenue')
    const refreshed = await transport.handle('/api/bi/dashboards/dash_revenue/refresh', { method: 'POST' })
    expect(refreshed.refreshAt).not.toBe(before.refreshAt)
  })

  it('查询引擎按维度分组并计算度量合计', () => {
    const state = createSeed()
    const result = runQuery(state, {
      datasetId: 'ds_order',
      dimensions: ['region'],
      measures: ['amount', 'profit'],
      filters: [],
      sorts: [{ field: 'amount', direction: 'desc' }],
      limit: 10
    })
    expect(result.rows).toHaveLength(4)
    expect(result.columns.map(item => item.key)).toEqual(['region', 'amount', 'profit'])
    expect(result.rows[0].amount).toBeGreaterThanOrEqual(result.rows[1].amount)
    expect(result.totals.amount).toBeGreaterThan(0)
    expect(result.sourceRows).toBeGreaterThan(100)
  })

  it('查询引擎支持筛选、缺少度量报错', () => {
    const state = createSeed()
    const result = runQuery(state, {
      datasetId: 'ds_order',
      dimensions: ['month'],
      measures: ['amount'],
      filters: [{ field: 'region', operator: 'EQ', value: '华东' }],
      sorts: [],
      limit: 100
    })
    expect(result.rows).toHaveLength(6)
    expect(() => runQuery(state, { datasetId: 'ds_order', dimensions: [], measures: [] }))
      .toThrow('请至少选择一个度量')
  })

  it('保存报表并创建订阅', async () => {
    const transport = createMockTransport()
    const report = await transport.handle('/api/bi/reports', {
      method: 'POST',
      body: {
        name: '单元测试报表',
        description: '由测试创建',
        datasetId: 'ds_order',
        query: { dimensions: ['region'], measures: ['amount'], filters: [], sorts: [], limit: 20 }
      }
    })
    expect(report.id).toContain('rep_')

    const subscription = await transport.handle(`/api/bi/reports/${report.id}/subscriptions`, {
      method: 'POST',
      body: { frequency: 'WEEKLY', time: '08:30', recipients: '经管会', format: 'CSV' }
    })
    expect(subscription.frequency).toBe('WEEKLY')

    const page = await transport.handle('/api/bi/reports?page=1&size=50')
    const saved = page.items.find(item => item.id === report.id)
    expect(saved.subscriptions).toHaveLength(1)
  })

  it('指标详情包含版本与血缘，资产质量术语可读取', async () => {
    const transport = createMockTransport()
    const metric = await transport.handle('/api/bi/metrics/m_revenue')
    expect(metric.versions.length).toBeGreaterThan(1)
    expect(metric.lineage.upstream.length).toBeGreaterThan(0)
    expect(metric.lineage.downstream.length).toBeGreaterThan(0)

    const assets = await transport.handle('/api/bi/assets?type=TABLE')
    expect(assets.items.length).toBeGreaterThan(0)
    expect(assets.items.every(item => item.type === 'TABLE')).toBe(true)

    const rules = await transport.handle('/api/bi/quality-rules?status=FAIL')
    expect(rules.items.every(item => item.status === 'FAIL')).toBe(true)

    const glossary = await transport.handle('/api/bi/glossary?keyword=收入')
    expect(glossary.items.length).toBeGreaterThan(0)
  })
})
