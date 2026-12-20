import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/vue'
import MetricDetailView from './MetricDetailView.vue'

const metric = {
  id: 'm_revenue',
  code: 'M_REV_001',
  name: '营业收入',
  english: 'Operating Revenue',
  domain: '财务',
  type: 'ATOMIC',
  status: 'CERTIFIED',
  owner: '周衡',
  ownerDept: '经营管理部',
  steward: '数据智能部 / 指标治理组',
  version: 'v2.4',
  updatedAt: '2026-12-15T14:20:00+08:00',
  freshness: 'T+1',
  qualityScore: 98.6,
  definition: '企业正常经营活动中形成的经济利益总流入。',
  caliber: '合并口径，剔除内部交易。',
  formula: 'SUM(fct_order.paid_amount) - SUM(fct_order.refund_amount)',
  dimensions: ['期间', '区域'],
  sourceTables: ['dwd_order_fact'],
  tags: ['核心指标'],
  versions: [
    { version: 'v2.4', date: '2026-12-15', author: '周衡', change: '新增退款扣减口径', status: 'CURRENT' },
    { version: 'v2.3', date: '2026-09-01', author: '沈岚', change: '统一含税换算', status: 'HISTORY' }
  ],
  lineage: {
    upstream: [{ id: 'dwd_order_fact', name: 'dwd_order_fact', type: 'TABLE', domain: '交易' }],
    downstream: [{ id: 'dash_revenue', name: '集团经营收入驾驶舱', type: 'DASHBOARD', domain: '经营分析' }]
  },
  related: ['m_gross_margin']
}

describe('MetricDetailView', () => {
  it('渲染指标口径、负责人、版本与血缘', () => {
    render(MetricDetailView, {
      props: {
        metric,
        actions: { edit: { visible: true, allowed: false, reason: '缺少指标维护权限 bi:metric:write' } },
        permissionNotes: [{ permission: 'bi:metric:write', label: '维护指标版本与负责人' }]
      }
    })

    expect(screen.getByRole('heading', { name: '营业收入' })).toBeInTheDocument()
    expect(screen.getByText('企业正常经营活动中形成的经济利益总流入。')).toBeInTheDocument()
    expect(screen.getByText(metric.formula)).toBeInTheDocument()
    expect(screen.getByText('数据智能部 / 指标治理组')).toBeInTheDocument()
    expect(screen.getByText('v2.4')).toBeInTheDocument()
    expect(screen.getByText('新增退款扣减口径')).toBeInTheDocument()
    expect(screen.getAllByText('dwd_order_fact').length).toBeGreaterThan(0)
    expect(screen.getByText('集团经营收入驾驶舱')).toBeInTheDocument()
    expect(screen.getByText('当前版本')).toBeInTheDocument()
  })

  it('无维护权限时登记新版本按钮禁用并展示权限说明', () => {
    render(MetricDetailView, {
      props: {
        metric,
        actions: { edit: { visible: true, allowed: false, reason: '缺少指标维护权限 bi:metric:write' } },
        permissionNotes: [{ permission: 'bi:metric:write', label: '维护指标版本与负责人' }]
      }
    })

    expect(screen.getByRole('button', { name: '登记新版本' })).toBeDisabled()
    expect(screen.getByText('指标维护受限')).toBeInTheDocument()
    expect(screen.getByText('bi:metric:write')).toBeInTheDocument()
  })

  it('返回按钮触发 back 事件', async () => {
    const { emitted } = render(MetricDetailView, {
      props: { metric, actions: {}, permissionNotes: [] }
    })
    screen.getByRole('button', { name: '← 返回指标目录' }).click()
    expect(emitted().back).toHaveLength(1)
  })
})
