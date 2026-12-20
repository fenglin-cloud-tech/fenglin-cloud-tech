import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import DashboardListView from './DashboardListView.vue'

const dashboards = [
  {
    id: 'dash_revenue',
    code: 'DB-REV-001',
    name: '集团经营收入驾驶舱',
    description: '集团合并口径收入与毛利。',
    status: 'PUBLISHED',
    domain: '经营分析',
    owner: '周衡',
    ownerDept: '经营管理部',
    kpiCount: 6,
    chartCount: 3,
    refreshAt: '2026-12-18T08:40:00+08:00'
  },
  {
    id: 'dash_supply',
    code: 'DB-SCM-003',
    name: '供应链交付驾驶舱',
    description: '交付、库存与供应商履约。',
    status: 'DRAFT',
    domain: '供应链',
    owner: '顾言',
    ownerDept: '供应链中心',
    kpiCount: 4,
    chartCount: 3,
    refreshAt: '2026-12-17T18:10:00+08:00'
  }
]

describe('DashboardListView', () => {
  it('渲染驾驶舱卡片与状态，点击后触发打开事件', async () => {
    const { emitted } = render(DashboardListView, {
      props: { dashboards, total: 2 }
    })

    expect(screen.getByText('集团经营收入驾驶舱')).toBeInTheDocument()
    expect(screen.getAllByText('已发布').length).toBeGreaterThan(0)
    expect(screen.getAllByText('草稿').length).toBeGreaterThan(0)
    expect(screen.getByText(/周衡/)).toBeInTheDocument()

    await fireEvent.click(screen.getByText('集团经营收入驾驶舱'))
    expect(emitted().open[0][0].id).toBe('dash_revenue')
  })

  it('空结果时展示空态与清空入口', async () => {
    const { emitted } = render(DashboardListView, {
      props: { dashboards: [], loading: false }
    })

    expect(screen.getByText('没有匹配的驾驶舱')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '清空筛选' }))
    expect(emitted().reset).toHaveLength(1)
  })

  it('加载与错误状态可重试', async () => {
    const { emitted, rerender } = render(DashboardListView, {
      props: { dashboards: [], loading: true }
    })
    expect(screen.getByText('正在加载驾驶舱清单…')).toBeInTheDocument()

    await rerender({ dashboards: [], loading: false, error: '网关超时' })
    expect(screen.getByText('驾驶舱清单加载失败')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '重新加载' }))
    expect(emitted().retry).toHaveLength(1)
  })
})
