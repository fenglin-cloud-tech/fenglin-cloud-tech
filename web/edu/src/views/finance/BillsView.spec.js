import { describe, expect, it } from 'vitest'
import BillsView from './BillsView'
import { buttonByText, createHarness, settle } from '../../test-utils'

describe('账单管理页面', () => {
  it('金额按四位小数展示并计算欠费', async () => {
    const { wrapper } = createHarness(BillsView)
    await settle()
    expect(wrapper.text()).toContain('账单台账')
    expect(wrapper.text()).toContain('8,000.0000')
    expect(wrapper.text()).toContain('已缴清')
    wrapper.unmount()
  })

  it('打开账单明细并展示缴费与退费分区', async () => {
    const { wrapper } = createHarness(BillsView)
    await settle()
    const rows = wrapper.findAll('tbody tr')
    expect(rows.length).toBeGreaterThan(0)
    await rows[0].trigger('click')
    await settle()
    expect(wrapper.text()).toContain('账单明细')
    expect(wrapper.text()).toContain('缴费流水')
    expect(wrapper.text()).toContain('减免与退费')
    wrapper.unmount()
  })

  it('已缴清账单不展示收款按钮', async () => {
    const { wrapper } = createHarness(BillsView)
    await settle()
    const firstRow = wrapper.findAll('tbody tr')[0]
    expect(firstRow.text()).toContain('已缴清')
    expect(firstRow.text()).not.toContain('收款')
    wrapper.unmount()
  })
})
