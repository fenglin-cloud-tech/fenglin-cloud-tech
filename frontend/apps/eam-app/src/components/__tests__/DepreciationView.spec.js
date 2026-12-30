import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import DepreciationView from '../DepreciationView.vue'

const preview = {
  period: '2026-12',
  alreadyRun: false,
  assetCount: 2,
  skippedCount: 1,
  amount: 4200.5,
  items: [
    {
      assetId: 'ast_0001',
      assetNo: 'FA-2023-0001',
      name: '研发图形工作站',
      categoryName: '电子设备',
      method: 'STRAIGHT_LINE',
      amount: 4433.33,
      accumulatedBefore: 132999.9,
      accumulatedAfter: 137433.23,
      netValueAfter: 30566.77,
      status: 'NORMAL',
      reason: ''
    },
    {
      assetId: 'ast_0020',
      assetNo: 'FA-2018-0020',
      name: '早期台式机批次',
      categoryName: '电子设备',
      method: 'STRAIGHT_LINE',
      amount: 0,
      accumulatedBefore: 142500,
      accumulatedAfter: 142500,
      netValueAfter: 7500,
      status: 'SKIPPED',
      reason: '已达预计净残值'
    }
  ]
}

const runs = [
  {
    id: 'dep_run_202611',
    period: '2026-11',
    runAt: '2026-11-28T20:30:00',
    operator: '财务共享中心 · 王会计',
    assetCount: 21,
    amount: 78234.12,
    status: 'POSTED'
  }
]

const allowed = { visible: true, allowed: true, reason: '' }

describe('折旧计提视图', () => {
  it('展示计提汇总、逐项明细与跳过原因', () => {
    render(DepreciationView, {
      props: { period: '2026-12', preview, runs, runState: allowed }
    })

    expect(screen.getByText('应计提资产')).toBeInTheDocument()
    expect(screen.getByText('本期计提金额')).toBeInTheDocument()
    expect(screen.getByText('¥4,200.50')).toBeInTheDocument()
    expect(screen.getByText('研发图形工作站')).toBeInTheDocument()
    expect(screen.getByText('已达预计净残值')).toBeInTheDocument()
    expect(screen.getAllByText('跳过').length).toBeGreaterThan(0)
    expect(screen.getByText('2026 年 11 月')).toBeInTheDocument()
  })

  it('有权限且未计提时可执行计提', async () => {
    const onRun = vi.fn()
    render(DepreciationView, {
      props: { period: '2026-12', preview, runs, runState: allowed, onRun }
    })

    const button = screen.getByRole('button', { name: '执行计提' })
    expect(button).toBeEnabled()
    await fireEvent.click(button)
    expect(onRun).toHaveBeenCalled()
  })

  it('已计提时禁用执行并说明原因', () => {
    render(DepreciationView, {
      props: {
        period: '2026-12',
        preview: { ...preview, alreadyRun: true },
        runs,
        runState: { visible: true, allowed: false, reason: '本期已完成计提，可在明细中查看结果' }
      }
    })

    const button = screen.getByRole('button', { name: '执行计提' })
    expect(button).toBeDisabled()
    expect(button).toHaveAttribute('title', '本期已完成计提，可在明细中查看结果')
    expect(screen.getByText(/已完成计提/)).toBeInTheDocument()
  })

  it('无权限时不渲染执行入口', () => {
    render(DepreciationView, {
      props: {
        period: '2026-12',
        preview,
        runs,
        runState: { visible: false, allowed: false, reason: '缺少权限 eam:depreciation:run' }
      }
    })

    expect(screen.queryByRole('button', { name: '执行计提' })).toBeNull()
  })

  it('切换期间与查看批次明细回传标识', async () => {
    const onChangePeriod = vi.fn()
    const onViewRun = vi.fn()
    render(DepreciationView, {
      props: {
        period: '2026-12',
        preview,
        runs,
        runState: allowed,
        onChangePeriod,
        onViewRun
      }
    })

    await fireEvent.click(screen.getByRole('button', { name: '上一月' }))
    expect(onChangePeriod).toHaveBeenCalledWith('2026-11')

    await fireEvent.click(screen.getByRole('button', { name: '明细' }))
    expect(onViewRun).toHaveBeenCalledWith('dep_run_202611')
  })
})
