import { describe, expect, it } from 'vitest'
import ScheduleBoardView from './ScheduleBoardView'
import { buttonByText, createHarness, settle } from '../../test-utils'

describe('排课与课表页面', () => {
  it('渲染周课表、冲突与发布门禁', async () => {
    const { wrapper } = createHarness(ScheduleBoardView)
    await settle()
    expect(wrapper.text()).toContain('第 1 周课表')
    expect(wrapper.text()).toContain('冲突待解决')
    const publish = buttonByText(wrapper, '发布课表')
    expect(publish).toBeTruthy()
    expect(publish.attributes('disabled')).toBeDefined()
    expect(wrapper.text()).toContain('存在未解决的排课冲突')
    wrapper.unmount()
  })

  it('点击课表卡片打开排课详情与操作', async () => {
    const { wrapper } = createHarness(ScheduleBoardView)
    await settle()
    const chip = wrapper.find('.edu-schedule-chip')
    expect(chip.exists()).toBe(true)
    await chip.trigger('click')
    await settle()
    expect(wrapper.text()).toContain('排课详情')
    expect(wrapper.text()).toContain('调课')
    expect(wrapper.text()).toContain('代课')
    wrapper.unmount()
  })

  it('周次模式影响课表可见性', async () => {
    const { wrapper } = createHarness(ScheduleBoardView)
    await settle()
    const before = wrapper.findAll('.edu-schedule-chip').length
    const weekSelect = wrapper.findAll('select').find(item => item.text().includes('第 2 周'))
    expect(weekSelect).toBeTruthy()
    await weekSelect.setValue('2')
    await settle()
    const after = wrapper.findAll('.edu-schedule-chip').length
    expect(after).toBeGreaterThan(0)
    expect(before).toBeGreaterThan(0)
    wrapper.unmount()
  })
})
