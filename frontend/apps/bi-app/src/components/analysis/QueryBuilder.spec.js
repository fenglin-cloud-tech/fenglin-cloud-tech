import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import QueryBuilder from './QueryBuilder.vue'

const dataset = {
  id: 'ds_order',
  name: '销售订单明细',
  domain: '客户 / 交易',
  owner: '数据智能部',
  rowCount: 288,
  updatedAt: '2026-12-18T06:00:00+08:00',
  description: '订单粒度明细',
  dimensions: [
    { key: 'region', label: '区域' },
    { key: 'product', label: '产品线' }
  ],
  measures: [
    { key: 'amount', label: '订单金额', aggregation: 'SUM' },
    { key: 'profit', label: '毛利额', aggregation: 'SUM' }
  ]
}

const datasets = [dataset]

function baseQuery(overrides = {}) {
  return {
    dimensions: ['region'],
    measures: ['amount'],
    filters: [],
    sorts: [{ field: 'amount', direction: 'desc' }],
    limit: 100,
    ...overrides
  }
}

describe('QueryBuilder', () => {
  it('运行查询触发 run 事件', async () => {
    const { emitted } = render(QueryBuilder, {
      props: { datasets, dataset, query: baseQuery() }
    })

    await fireEvent.click(screen.getByRole('button', { name: '运行查询' }))
    expect(emitted().run).toHaveLength(1)
  })

  it('切换维度与度量时发出新的查询条件', async () => {
    const { emitted } = render(QueryBuilder, {
      props: { datasets, dataset, query: baseQuery() }
    })

    await fireEvent.click(screen.getByRole('button', { name: '产品线' }))
    const dimensionUpdate = emitted()['update:query'].at(-1)[0]
    expect(dimensionUpdate.dimensions).toEqual(['region', 'product'])

    await fireEvent.click(screen.getByRole('button', { name: /毛利额/ }))
    const measureUpdate = emitted()['update:query'].at(-1)[0]
    expect(measureUpdate.measures).toEqual(['amount', 'profit'])
  })

  it('未选择度量时禁用运行并提示', async () => {
    render(QueryBuilder, {
      props: { datasets, dataset, query: baseQuery({ measures: [] }) }
    })

    expect(screen.getByRole('button', { name: '运行查询' })).toBeDisabled()
    expect(screen.getByText('请至少选择一个度量')).toBeInTheDocument()
  })

  it('可新增与删除筛选条件', async () => {
    const { emitted, rerender } = render(QueryBuilder, {
      props: { datasets, dataset, query: baseQuery() }
    })

    await fireEvent.click(screen.getByRole('button', { name: '+ 筛选条件' }))
    const withFilter = emitted()['update:query'].at(-1)[0]
    expect(withFilter.filters).toHaveLength(1)

    await rerender({ datasets, dataset, query: withFilter })
    await fireEvent.click(screen.getByRole('button', { name: '删除条件' }))
    const withoutFilter = emitted()['update:query'].at(-1)[0]
    expect(withoutFilter.filters).toHaveLength(0)
  })
})
