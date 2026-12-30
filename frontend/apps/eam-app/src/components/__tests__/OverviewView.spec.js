import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import OverviewView from '../OverviewView.vue'

const overview = {
  period: '2026-12',
  totals: {
    count: 21,
    originalValue: 4476797,
    netValue: 3186420.55,
    accumulatedDepreciation: 1290376.45,
    monthlyDepreciation: 78234.12,
    idleCount: 3,
    repairingCount: 1,
    borrowedCount: 1,
    lostCount: 1,
    disposedCount: 1
  },
  byCategory: [
    { categoryId: 'cat_it', name: '电子设备', count: 12, originalValue: 2680000, netValue: 1900000, ratio: 0.5987 },
    { categoryId: 'cat_machine', name: '生产设备', count: 4, originalValue: 1200000, netValue: 900000, ratio: 0.2681 }
  ],
  byDepartment: [
    { departmentId: 'd_rd', name: '平台研发部', count: 6, netValue: 1680000, originalValue: 2100000 }
  ],
  byStatus: [
    { status: 'IN_USE', name: '在用', count: 14, ratio: 0.6364 },
    { status: 'IDLE', name: '在库', count: 3, ratio: 0.1364 }
  ],
  recentMovements: [
    {
      id: 'tl_1',
      assetId: 'ast_0008',
      assetNo: 'FA-2024-0008',
      assetName: '工业级 3D 打印机',
      at: '2026-12-16T11:00:00',
      type: 'REPAIR',
      title: '送修登记',
      operator: '资产管理员',
      detail: '上海联讯网络服务有限公司'
    }
  ],
  depreciation: { posted: false },
  inventory: { activePlanCount: 1, pendingTaskCount: 3 }
}

describe('资产总览视图', () => {
  it('展示在册资产、原值净值与本月折旧', () => {
    render(OverviewView, { props: { overview, period: '2026-12' } })

    expect(screen.getByText('在册资产')).toBeInTheDocument()
    expect(screen.getByText('21')).toBeInTheDocument()
    expect(screen.getAllByText('资产原值').length).toBeGreaterThan(0)
    expect(screen.getByText('账面净值')).toBeInTheDocument()
    expect(screen.getByText('2026-12 折旧')).toBeInTheDocument()
    expect(screen.getByText('¥78,234.12')).toBeInTheDocument()
    expect(screen.getByText('本期待计提')).toBeInTheDocument()
  })

  it('展示分类占比、状态分布与最近变更', () => {
    render(OverviewView, { props: { overview, period: '2026-12' } })

    expect(screen.getByText('分类占比')).toBeInTheDocument()
    expect(screen.getByText('电子设备')).toBeInTheDocument()
    expect(screen.getByText('59.9%')).toBeInTheDocument()
    expect(screen.getAllByText('在用').length).toBeGreaterThan(0)
    expect(screen.getByText('送修登记')).toBeInTheDocument()
    expect(screen.getByText(/1 个盘点计划进行中/)).toBeInTheDocument()
  })

  it('点击资产跳转并支持导航到折旧', async () => {
    const onOpenAsset = vi.fn()
    const onNavigate = vi.fn()
    render(OverviewView, {
      props: { overview, period: '2026-12', onOpenAsset, onNavigate }
    })

    await fireEvent.click(screen.getByRole('button', { name: /FA-2024-0008/ }))
    expect(onOpenAsset).toHaveBeenCalledWith('ast_0008')

    await fireEvent.click(screen.getByRole('button', { name: '前往折旧' }))
    expect(onNavigate).toHaveBeenCalledWith('depreciation')
  })

  it('错误态提供重试入口', async () => {
    const onRetry = vi.fn()
    render(OverviewView, {
      props: { overview: null, loading: false, error: '网关不可达', onRetry }
    })

    expect(screen.getByText('资产总览加载失败')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '重新加载' }))
    expect(onRetry).toHaveBeenCalled()
  })
})
