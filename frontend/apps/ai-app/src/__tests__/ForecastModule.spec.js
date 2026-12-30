import { describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import ForecastModule from '../components/forecast/ForecastModule.vue'
import { AI_PERMISSIONS } from '../constants'
import { createProvide, settle } from './helpers'

function mountForecast(permissions = Object.values(AI_PERMISSIONS)) {
  const toast = vi.fn()
  const provide = createProvide(permissions, { toast })
  const wrapper = mount(ForecastModule, {
    global: { provide: { ai: provide } }
  })
  return { wrapper, toast }
}

describe('经营预测模块', () => {
  it('加载预测总览并渲染曲线、模型与回测', async () => {
    const { wrapper } = mountForecast()
    await settle()

    expect(wrapper.text()).toContain('实际 vs 预测')
    expect(wrapper.text()).toContain('Fusion 集成加权')
    expect(wrapper.text()).toContain('回测表现')
    expect(wrapper.text()).toContain('MAPE')
    expect(wrapper.findAll('.ai-model')).toHaveLength(4)
    expect(wrapper.findAll('.ai-kpi')).toHaveLength(4)
    expect(wrapper.find('.ai-line.is-actual').exists()).toBe(true)
    expect(wrapper.find('.ai-line.is-forecast').exists()).toBe(true)
    expect(wrapper.find('.ai-band').exists()).toBe(true)
    expect(wrapper.find('.ai-now-text').exists()).toBe(true)
    expect(wrapper.findAll('.ai-table tbody tr').length).toBeGreaterThan(10)
  })

  it('切换指标、维度与期间后重新加载', async () => {
    const { wrapper } = mountForecast()
    await settle()

    const cashButton = wrapper.findAll('.ai-segment').find(item => item.text() === '经营现金流')
    await cashButton.trigger('click')
    await settle()
    expect(wrapper.text()).toContain('经营现金流')
    expect(wrapper.text()).toContain('下期预测')

    await wrapper.find('select[aria-label="预测维度"]').setValue('region:EAST')
    await settle()
    expect(wrapper.text()).toContain('华东大区')

    await wrapper.find('select[aria-label="预测期间"]').setValue('9')
    await settle()
    expect(wrapper.text()).toContain('未来 9 个月')

    await wrapper.find('select[aria-label="预测模型"]').setValue('arima')
    await settle()
    expect(wrapper.find('.ai-model.active').text()).toContain('ARIMA')
    expect(wrapper.text()).toContain('88.7')
  })

  it('手动重算调用模型并刷新运行记录', async () => {
    const { wrapper, toast } = mountForecast()
    await settle()

    const runButton = wrapper.find('[data-test="forecast-run"]')
    expect(runButton.attributes('disabled')).toBeUndefined()
    await runButton.trigger('click')
    await settle()

    expect(toast).toHaveBeenCalledWith(expect.stringContaining('重算预测'))
    expect(wrapper.text()).toContain('LAST RUN')
    expect(wrapper.text()).toContain('测试员')
  })

  it('缺少 ai:forecast:run 时禁用手动重算并说明权限点', async () => {
    const { wrapper } = mountForecast([AI_PERMISSIONS.FORECAST_READ])
    await settle()

    const runButton = wrapper.find('[data-test="forecast-run"]')
    expect(runButton.attributes('disabled')).toBeDefined()
    expect(runButton.attributes('title')).toContain('ai:forecast:run')
    expect(wrapper.text()).toContain('当前角色为只读预测视图')
    expect(wrapper.find('[data-test="forecast-run"]').text()).toContain('手动重算')
  })
})
