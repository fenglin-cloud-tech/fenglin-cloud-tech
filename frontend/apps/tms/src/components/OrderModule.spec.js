import { describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { ref } from 'vue'
import OrderModule from './OrderModule.vue'
import { createApi } from '../api'

async function mountOrderModule() {
  const api = createApi({ mock: true, latency: 0 })
  const meta = await api.meta()
  const wrapper = mount(OrderModule, {
    props: { sub: 'orders', meta },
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

describe('OrderModule', () => {
  it('渲染运输订单列表与状态计数，数据来自 mock 接口', async () => {
    const wrapper = await mountOrderModule()
    expect(wrapper.text()).toContain('TMS202612200005')
    expect(wrapper.text()).toContain('SHP20261220003')
    expect(wrapper.findAll('.tms-status-chip').length).toBeGreaterThan(5)
    expect(wrapper.findAll('tbody tr.clickable').length).toBeGreaterThan(0)
  })

  it('点击订单打开详情，并展示 SCM-04 运单引用而非自造运单', async () => {
    const wrapper = await mountOrderModule()
    const firstRow = wrapper.find('tbody tr.clickable')
    await firstRow.trigger('click')
    await flushPromises()
    expect(wrapper.find('.tms-modal').exists()).toBe(true)
    
    const text = wrapper.text()
    expect(text).toContain('SCM-04')
    expect(text).toContain('shipmentId')
    expect(text).toContain('货物明细')
  })
})
