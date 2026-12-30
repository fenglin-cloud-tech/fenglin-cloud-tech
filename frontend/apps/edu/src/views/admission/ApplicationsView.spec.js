import { describe, expect, it } from 'vitest'
import ApplicationsView from './ApplicationsView'
import { buttonByText, createHarness, settle } from '../../test-utils'
import { EDU_PERMISSIONS } from '../../constants'

describe('报名与审核页面', () => {
  it('加载契约数据并渲染报名台账', async () => {
    const { wrapper } = createHarness(ApplicationsView)
    await settle()
    expect(wrapper.text()).toContain('报名受理与审核')
    expect(wrapper.text()).toContain('顾青禾')
    expect(wrapper.text()).toContain('已提交')
    expect(wrapper.text()).toContain('审核通过')
    wrapper.unmount()
  })

  it('打开报名详情并显示审核留痕与成绩', async () => {
    const { wrapper } = createHarness(ApplicationsView)
    await settle()
    const rows = wrapper.findAll('tbody tr')
    expect(rows.length).toBeGreaterThan(0)
    await rows[0].trigger('click')
    await settle()
    expect(wrapper.text()).toContain('报名详情')
    expect(wrapper.text()).toContain('证件号')
    expect(wrapper.text()).toContain('审核留痕')
    wrapper.unmount()
  })

  it('代录报名按钮按权限隐藏', async () => {
    const { wrapper } = createHarness(ApplicationsView, {
      permissions: [EDU_PERMISSIONS.ADMISSION_READ]
    })
    await settle()
    expect(buttonByText(wrapper, '代录报名')).toBeUndefined()
    expect(wrapper.text()).toContain('顾青禾')
    wrapper.unmount()
  })
})
