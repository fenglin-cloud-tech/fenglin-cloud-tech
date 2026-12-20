import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import App from '../App.vue'
import { AI_PERMISSIONS } from '../constants'
import { settle } from './helpers'

async function mountApp(props = {}) {
  const wrapper = mount(App, {
    props: {
      tenantName: '丰麟云创示范集团',
      userName: '测试员',
      ...props
    }
  })
  await settle()
  return wrapper
}

describe('智能域微应用壳层', () => {
  it('按 ai:risk:read 只展示风险预警页签', async () => {
    const wrapper = await mountApp({
      permissions: [AI_PERMISSIONS.RISK_READ],
      mock: true
    })
    await new Promise(resolve => setTimeout(resolve, 320))
    await settle()

    const tabs = wrapper.findAll('.ai-tab')
    expect(tabs).toHaveLength(1)
    expect(tabs[0].text()).toContain('风险预警')
    expect(tabs.some(tab => tab.text().includes('智能审单'))).toBe(false)
    expect(tabs.some(tab => tab.text().includes('智能问答'))).toBe(false)
    expect(wrapper.find('.ai-persona-field').exists()).toBe(false)
    expect(wrapper.find('.ai-customer-table').exists()).toBe(true)
  })

  it('只有 ai:forecast:run 时无页签可访问并说明权限点', async () => {
    const wrapper = await mountApp({
      permissions: [AI_PERMISSIONS.FORECAST_RUN],
      mock: true
    })

    expect(wrapper.findAll('.ai-tab')).toHaveLength(0)
    expect(wrapper.text()).toContain('当前账号没有可访问的智能域页签')
    expect(wrapper.text()).toContain('ai:forecast:read')
  })

  it('缺少 ai:forecast:run 时预测页签只读并禁用手动重算', async () => {
    const wrapper = await mountApp({
      permissions: [AI_PERMISSIONS.FORECAST_READ],
      mock: true
    })
    await new Promise(resolve => setTimeout(resolve, 320))
    await settle()

    expect(wrapper.findAll('.ai-tab')).toHaveLength(1)
    expect(wrapper.findAll('.ai-tab')[0].text()).toContain('经营预测')
    const runButton = wrapper.find('[data-test="forecast-run"]')
    expect(runButton.attributes('disabled')).toBeDefined()
    expect(runButton.attributes('title')).toContain('ai:forecast:run')
  })

  it('无任何 ai 权限时展示 403 权限说明', async () => {
    const wrapper = await mountApp({
      permissions: [],
      mock: false
    })

    expect(wrapper.text()).toContain('当前账号没有智能域访问权限')
    expect(wrapper.text()).toContain('ai:assistant:ask')
    expect(wrapper.find('.ai-tabs').exists()).toBe(false)
  })
})
