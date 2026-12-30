import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import PeriodsView from '../PeriodsView.vue'

const periods = [
  {
    id: '2026-11',
    name: '2026年11月',
    status: 'CLOSED',
    startDate: '2026-11-01',
    endDate: '2026-11-30',
    voucherCount: 2,
    pendingCount: 0,
    draftCount: 0,
    debitTotal: 1727602.4,
    creditTotal: 1727602.4,
    balanced: true,
    closedBy: '林清'
  },
  {
    id: '2026-12',
    name: '2026年12月',
    status: 'OPEN',
    startDate: '2026-12-01',
    endDate: '2026-12-31',
    voucherCount: 11,
    pendingCount: 2,
    draftCount: 2,
    debitTotal: 2008840,
    creditTotal: 2008840,
    balanced: true,
    closedBy: ''
  }
]

const trial = {
  balanced: true,
  totals: {
    openingDebit: 9387000,
    openingCredit: 9387000,
    periodDebit: 2008840,
    periodCredit: 2008840,
    closingDebit: 9949600,
    closingCredit: 9949600
  }
}

const closeStates = {
  '2026-11': {
    close: { visible: true, allowed: false, reason: '本期已关账' },
    reopen: { visible: true, allowed: true, reason: '' }
  },
  '2026-12': {
    close: { visible: true, allowed: false, reason: '存在 4 张未完成凭证（待审核或草稿），无法关账' },
    reopen: { visible: true, allowed: false, reason: '仅已关账期间可反关账' }
  }
}

describe('期间管理视图', () => {
  it('展示期间状态、发生额与试算平衡结果', () => {
    render(PeriodsView, {
      props: { periods, selectedPeriod: '2026-12', trial, closeStates, canClose: true }
    })

    expect(screen.getByText('2026年11月')).toBeInTheDocument()
    expect(screen.getAllByText('已关账').length).toBeGreaterThan(0)
    expect(screen.getAllByText('已开账').length).toBeGreaterThan(0)
    expect(screen.getAllByText('2,008,840.00').length).toBeGreaterThan(0)
    expect(screen.getByText('期初借方余额')).toBeInTheDocument()
    expect(screen.getAllByText('9,387,000.00').length).toBe(2)
    expect(screen.getAllByText('试算平衡').length).toBeGreaterThan(0)
  })

  it('未审核凭证导致关账按钮禁用并给出原因', () => {
    render(PeriodsView, {
      props: { periods, selectedPeriod: '2026-12', trial, closeStates, canClose: true }
    })

    const closeButtons = screen.getAllByRole('button', { name: '关账 2026年12月' })
    expect(closeButtons.length).toBeGreaterThan(0)
    closeButtons.forEach(button => {
      expect(button).toBeDisabled()
      expect(button).toHaveAttribute('title', '存在 4 张未完成凭证（待审核或草稿），无法关账')
    })
    expect(screen.getByText('2 张待审核')).toBeInTheDocument()
    expect(screen.getByText('2 张草稿')).toBeInTheDocument()
  })

  it('已关账期间提供反关账操作并回传期间标识', async () => {
    const onReopen = vi.fn()
    const onSelect = vi.fn()
    render(PeriodsView, {
      props: { periods, selectedPeriod: '2026-11', trial, closeStates, canClose: true, onReopen, onSelect }
    })

    await fireEvent.click(screen.getAllByRole('button', { name: '反关账 2026年11月' })[0])
    expect(onReopen).toHaveBeenCalledWith('2026-11')
    await fireEvent.click(screen.getByRole('button', { name: '2026年12月' }))
    expect(onSelect).toHaveBeenCalledWith('2026-12')
  })

  it('无关账权限时隐藏关账操作', () => {
    const denied = {
      '2026-11': {
        close: { visible: false, allowed: false, reason: '缺少关账权限 fin:period:close' },
        reopen: { visible: false, allowed: false, reason: '缺少关账权限 fin:period:close' }
      },
      '2026-12': {
        close: { visible: false, allowed: false, reason: '缺少关账权限 fin:period:close' },
        reopen: { visible: false, allowed: false, reason: '缺少关账权限 fin:period:close' }
      }
    }
    render(PeriodsView, {
      props: { periods, selectedPeriod: '2026-12', trial, closeStates: denied, canClose: false }
    })

    expect(screen.queryAllByRole('button', { name: '关账 2026年12月' })).toHaveLength(0)
    expect(screen.getByText(/缺少 fin:period:close 权限/)).toBeInTheDocument()
  })
})
