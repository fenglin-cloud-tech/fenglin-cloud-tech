import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import FacilityEnergyView from '../FacilityEnergyView.vue'

const meters = [
  {
    id: 'm1',
    meterNo: 'ELEC-ZJ-001',
    type: 'ELECTRICITY',
    name: '张江总部总电表',
    buildingName: '上海张江总部大厦',
    scope: '整栋',
    unit: 'kWh',
    multiplier: 80,
    previousReading: 15280,
    lastReading: 15846,
    periodUsage: 45280,
    status: 'NORMAL'
  },
  {
    id: 'm2',
    meterNo: 'ELEC-HQ-002',
    type: 'ELECTRICITY',
    name: '虹桥办公区总电表',
    buildingName: '上海虹桥办公区',
    scope: '整栋',
    unit: 'kWh',
    multiplier: 60,
    previousReading: 9840,
    lastReading: 10132,
    periodUsage: 17520,
    status: 'PENDING'
  }
]

const allocations = {
  period: '2026-12',
  totalAmount: 141900,
  totalUsage: 165000,
  items: [
    {
      id: 'a1',
      department: '平台研发部',
      scope: '上海张江总部 · 11F-13F',
      usage: 46200,
      ratio: 0.28,
      amount: 39732,
      method: '按面积 + 人数',
      status: 'POSTED'
    },
    {
      id: 'a2',
      department: '产品设计部',
      scope: '上海张江总部 · 11F',
      usage: 23100,
      ratio: 0.14,
      amount: 19866,
      method: '按面积 + 人数',
      status: 'POSTED'
    }
  ]
}

const allowed = { visible: true, allowed: true, reason: '' }

describe('能耗抄表与分摊视图', () => {
  it('展示表计、待抄表状态、分摊明细与合计', () => {
    render(FacilityEnergyView, {
      props: { meters, allocations, period: '2026-12', writeState: allowed }
    })

    expect(screen.getByText('张江总部总电表')).toBeInTheDocument()
    expect(screen.getByText('虹桥办公区总电表')).toBeInTheDocument()
    expect(screen.getByText('待抄表')).toBeInTheDocument()
    expect(screen.getByText('平台研发部')).toBeInTheDocument()
    expect(screen.getAllByText('¥59,598.00').length).toBeGreaterThan(0)
    expect(screen.getByText('28%')).toBeInTheDocument()
  })

  it('抄表按钮回传表计并按权限禁用', async () => {
    const result = render(FacilityEnergyView, {
      props: { meters, allocations, period: '2026-12', writeState: allowed }
    })

    const readButtons = screen.getAllByRole('button', { name: '抄表' })
    await fireEvent.click(readButtons[0])
    expect(result.emitted().read[0][0]).toMatchObject({ id: 'm1' })

    await fireEvent.click(screen.getByRole('button', { name: '执行分摊' }))
    expect(result.emitted().allocate).toBeTruthy()
  })

  it('无写权限时抄表与执行分摊禁用并说明原因', () => {
    render(FacilityEnergyView, {
      props: {
        meters,
        allocations,
        period: '2026-12',
        writeState: { visible: false, allowed: false, reason: '缺少权限 eam:facility:write' }
      }
    })

    screen.getAllByRole('button', { name: '抄表' }).forEach(button => {
      expect(button).toBeDisabled()
      expect(button).toHaveAttribute('title', '缺少权限 eam:facility:write')
    })
    expect(screen.getByRole('button', { name: '执行分摊' })).toBeDisabled()
  })
})
