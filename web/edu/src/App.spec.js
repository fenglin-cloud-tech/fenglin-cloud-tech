import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import App from './App'
import { settle } from './test-utils'

describe('教育工作台外壳', () => {
  it('按四域组织导航并默认进入招生漏斗', async () => {
    const wrapper = mount(App, {
      props: { mock: true, currentTerm: '2026-2027-1', userName: '测试用户' }
    })
    await settle(6)
    expect(wrapper.text()).toContain('丰麟云教育')
    expect(wrapper.text()).toContain('招生录取')
    expect(wrapper.text()).toContain('学籍异动')
    expect(wrapper.text()).toContain('教务考务')
    expect(wrapper.text()).toContain('收费退费')
    expect(wrapper.text()).toContain('招生漏斗')
    expect(wrapper.text()).toContain('演示数据')
    wrapper.unmount()
  })

  it('切换演示视角后按权限收敛导航与页面', async () => {
    const wrapper = mount(App, {
      props: { mock: true, currentTerm: '2026-2027-1' }
    })
    await settle(6)
    const persona = wrapper.find('#edu-persona')
    expect(persona.exists()).toBe(true)
    await persona.setValue('teacher')
    await settle(5)
    expect(wrapper.text()).not.toContain('收费退费')
    expect(wrapper.text()).not.toContain('招生录取')
    expect(wrapper.text()).toContain('学籍花名册')
    wrapper.unmount()
  })
})
