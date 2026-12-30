import { describe, expect, it } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import App from './App.vue'
import { TMS_PERMISSIONS } from './constants'

function wait(ms) {
  return new Promise(resolve => setTimeout(resolve, ms))
}

describe('物流工作台外壳', () => {
  it('演示模式渲染四个模块入口与控制塔指标', async () => {
    const wrapper = mount(App, {
      props: {
        mock: true,
        permissions: Object.values(TMS_PERMISSIONS),
        tenantName: '丰麟云创示范集团',
        userName: '林清'
      }
    })
    await wait(120)
    await flushPromises()

    const text = wrapper.text()
    expect(text).toContain('物流运输控制塔')
    expect(text).toContain('TMS 订单')
    expect(text).toContain('调度派车')
    expect(text).toContain('轨迹与温控')
    expect(text).toContain('计费对账')
    expect(text).toContain('执行中派车')
    expect(text).toContain('SCM-04 唯一运单 SoR')
    wrapper.unmount()
  })

  it('无物流权限时展示权限拒绝面板而非空白工作区', async () => {
    const wrapper = mount(App, {
      props: {
        mock: false,
        permissions: ['crm:customer:read'],
        userName: '受限用户'
      }
    })
    await flushPromises()
    expect(wrapper.text()).toContain('无物流运输工作台权限')
    expect(wrapper.text()).toContain('scm:tms:read')
    wrapper.unmount()
  })
})
