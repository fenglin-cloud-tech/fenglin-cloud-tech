import { describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { ref } from 'vue'
import DispatchModule from './DispatchModule.vue'
import TrackingModule from './TrackingModule.vue'
import FreightModule from './FreightModule.vue'
import { createApi } from '../api'

async function mountModule(Component, sub) {
  const api = createApi({ mock: true, latency: 0 })
  const meta = await api.meta()
  const wrapper = mount(Component, {
    props: { sub, meta },
    global: {
      provide: {
        tms: {
          client: ref(api),
          can: () => true,
          showToast: vi.fn(),
          refreshOverview: vi.fn(async () => {}),
          go: vi.fn(),
          meta,
          reloadMeta: vi.fn(async () => {})
        }
      }
    }
  })
  await flushPromises()
  return wrapper
}

describe('调度、轨迹与计费模块关键视图', () => {
  it('调度池渲染已确认订单', async () => {
    const wrapper = await mountModule(DispatchModule, 'pool')
    expect(wrapper.text()).toContain('已确认订单')
    expect(wrapper.text()).toContain('TMS202612200003')
    wrapper.unmount()
  })

  it('派车单列表渲染运输中车辆与 SCM 运单引用', async () => {
    const wrapper = await mountModule(DispatchModule, 'dispatches')
    expect(wrapper.text()).toContain('DSP20261220000002')
    expect(wrapper.text()).toContain('苏E·T5088')
    wrapper.unmount()
  })

  it('车辆与班次视图来自主数据', async () => {
    const wrapper = await mountModule(DispatchModule, 'fleet')
    expect(wrapper.text()).toContain('沪B·T7712')
    expect(wrapper.text()).toContain('今日司机班次')
    wrapper.unmount()
  })

  it('轨迹监控渲染 GPS 点位与温控摘要', async () => {
    const wrapper = await mountModule(TrackingModule, 'monitor')
    expect(wrapper.text()).toContain('SHP20261220003')
    expect(wrapper.text()).toContain('GPS 点位')
    wrapper.unmount()
  })

  it('温控曲线渲染越界窗口与导出入口', async () => {
    const wrapper = await mountModule(TrackingModule, 'temperature')
    expect(wrapper.text()).toContain('温度越界窗口')
    expect(wrapper.text()).toContain('导出温度 CSV')
    wrapper.unmount()
  })

  it('围栏与告警视图渲染生效围栏与告警类型', async () => {
    const wrapper = await mountModule(TrackingModule, 'geofence')
    expect(wrapper.text()).toContain('上海总仓月台围栏')
    expect(wrapper.text()).toContain('温度越界')
    wrapper.unmount()
  })

  it('计费单列表渲染金额与状态', async () => {
    const wrapper = await mountModule(FreightModule, 'calcs')
    expect(wrapper.text()).toContain('FRC202612200001')
    expect(wrapper.text()).toContain('1,169.50')
    wrapper.unmount()
  })

  it('运价规则列表渲染阶梯规则与发布状态', async () => {
    const wrapper = await mountModule(FreightModule, 'rules')
    expect(wrapper.text()).toContain('华东医药 沪杭冷链客户价')
    expect(wrapper.text()).toContain('已发布')
    wrapper.unmount()
  })

  it('对账单列表渲染差异与抛账状态', async () => {
    const wrapper = await mountModule(FreightModule, 'recons')
    expect(wrapper.text()).toContain('FRC20261201000001')
    expect(wrapper.text()).toContain('匹配中')
    wrapper.unmount()
  })
})
