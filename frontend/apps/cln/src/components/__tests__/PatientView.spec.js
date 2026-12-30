import { flushPromises, mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import PatientView from '../PatientView.vue'
import { createApi } from '../../api'
import { createSeed } from '../../mock/data'
import { createMockTransport } from '../../mock/transport'

function mountPatientView() {
  const transport = createMockTransport(createSeed(), { delay: 0 })
  const client = createApi({ mock: true, transport })
  return mount(PatientView, {
    props: {
      client,
      can: () => true,
      org: {
        campuses: [{ id: 'c_main', name: '中心院区' }],
        departments: [],
        doctors: []
      },
      focus: {}
    }
  })
}

describe('患者主索引视图', () => {
  it('加载主索引列表并可查看患者时间线', async () => {
    const wrapper = mountPatientView()
    await flushPromises()
    expect(wrapper.text()).toContain('P202600001')
    expect(wrapper.text()).toContain('张伟')

    const rows = wrapper.findAll('tbody tr')
    expect(rows.length).toBeGreaterThan(1)
    await rows[0].trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('患者详情')
    expect(wrapper.text()).toContain('就诊时间线')
    expect(wrapper.text()).toContain('合并')
    expect(wrapper.text()).toContain('追加标识')
  })

  it('关键字检索提交后仍展示命中主索引', async () => {
    const wrapper = mountPatientView()
    await flushPromises()
    const input = wrapper.find('input[aria-label="患者关键字"]')
    await input.setValue('李娜')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('李娜')
    expect(wrapper.text()).toContain('P202600002')
    expect(wrapper.text()).not.toContain('P202600001')
  })

  it('无建档权限时不展示新建入口', async () => {
    const transport = createMockTransport(createSeed(), { delay: 0 })
    const wrapper = mount(PatientView, {
      props: {
        client: createApi({ mock: true, transport }),
        can: permission => permission === 'cln:patient:read',
        org: { campuses: [], departments: [], doctors: [] },
        focus: {}
      }
    })
    await flushPromises()
    expect(wrapper.text()).not.toContain('新建建档')
  })
})
