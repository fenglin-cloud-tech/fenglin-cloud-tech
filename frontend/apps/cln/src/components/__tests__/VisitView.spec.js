import { flushPromises, mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import VisitView from '../VisitView.vue'
import { createApi } from '../../api'
import { createSeed } from '../../mock/data'
import { createMockTransport } from '../../mock/transport'
import { CLN_PERMISSIONS } from '../../permissions'

const permissions = [
  CLN_PERMISSIONS.VISIT_READ,
  CLN_PERMISSIONS.VISIT_TRIAGE,
  CLN_PERMISSIONS.QUEUE_CALL,
  CLN_PERMISSIONS.VISIT_START
]

function mountVisitView() {
  const transport = createMockTransport(createSeed(), { delay: 0 })
  const client = createApi({ mock: true, transport })
  return mount(VisitView, {
    props: {
      client,
      can: permission => permissions.includes(permission),
      org: { departments: [{ id: 'd_int', name: '内科' }], campuses: [], doctors: [] },
      focus: {}
    }
  })
}

describe('就诊队列视图', () => {
  it('按科室加载候诊队列并展示排队号', async () => {
    const wrapper = mountVisitView()
    await flushPromises()

    expect(wrapper.text()).toContain('候诊与叫号')
    expect(wrapper.text()).toContain('张伟')
    expect(wrapper.text()).toContain('001')
    expect(wrapper.text()).toContain('30 秒自动刷新')
  })

  it('叫号后发出通知并刷新队列', async () => {
    const wrapper = mountVisitView()
    await flushPromises()

    const callButton = wrapper.findAll('button').find(button => button.text() === '叫号')
    expect(callButton).toBeTruthy()
    await callButton.trigger('click')
    await flushPromises()

    const notices = wrapper.emitted('notify')
    expect(notices).toBeTruthy()
    expect(notices[0][0]).toContain('已叫号')
  })

  it('无叫号权限时不渲染叫号按钮', async () => {
    const transport = createMockTransport(createSeed(), { delay: 0 })
    const wrapper = mount(VisitView, {
      props: {
        client: createApi({ mock: true, transport }),
        can: permission => permission === CLN_PERMISSIONS.VISIT_READ,
        org: { departments: [{ id: 'd_int', name: '内科' }], campuses: [], doctors: [] },
        focus: {}
      }
    })
    await flushPromises()
    expect(wrapper.findAll('button').some(button => button.text() === '叫号')).toBe(false)
  })
})
