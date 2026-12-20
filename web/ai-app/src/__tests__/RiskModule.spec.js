import { describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import RiskModule from '../components/risk/RiskModule.vue'
import ChurnView from '../components/risk/ChurnView.vue'
import { AI_PERMISSIONS } from '../constants'
import { createProvide, settle } from './helpers'

function mountRisk(props = {}) {
  const toast = vi.fn()
  const provide = createProvide([AI_PERMISSIONS.RISK_READ], { toast })
  const wrapper = mount(RiskModule, {
    props,
    global: { provide: { ai: provide } }
  })
  return { wrapper, toast }
}

function mountChurn() {
  const toast = vi.fn()
  const provide = createProvide([AI_PERMISSIONS.RISK_READ], { toast })
  const wrapper = mount(ChurnView, {
    global: { provide: { ai: provide } }
  })
  return { wrapper, toast }
}

describe('风险预警模块', () => {
  it('客户流失分层看板与特征贡献', async () => {
    const { wrapper } = mountRisk()
    await settle()

    expect(wrapper.findAll('.ai-board-card')).toHaveLength(3)
    const boardText = wrapper.find('.ai-board').text()
    expect(boardText).toContain('高风险')
    expect(boardText).toContain('中风险')
    expect(boardText).toContain('低风险')
    expect(wrapper.find('.ai-driver-list').text()).toContain('近 30 天登录频次')
    expect(wrapper.findAll('.ai-customer-table tbody tr')).toHaveLength(20)
  })

  it('按风险分层筛选名单并在详情中记录跟进', async () => {
    const { wrapper, toast } = mountChurn()
    await settle()

    const highCard = wrapper.findAll('.ai-board-card').find(item => item.text().includes('高风险'))
    await highCard.trigger('click')
    await settle()
    expect(wrapper.findAll('.ai-customer-table tbody tr')).toHaveLength(6)

    const firstName = wrapper.find('.ai-customer-table tbody tr .ai-cell-main').text()
    await wrapper.find('[data-test="risk-view"]').trigger('click')
    await settle()
    const drawer = wrapper.find('.ai-risk-drawer')
    expect(drawer.exists()).toBe(true)
    expect(drawer.text()).toContain(firstName)
    expect(drawer.text()).toContain('特征贡献明细')
    expect(drawer.text()).toContain('建议动作')

    await wrapper.find('[data-test="risk-followup"]').trigger('click')
    await wrapper.find('[data-test="risk-followup-note"]').setValue('完成高层回访，客户关注权限治理')
    await wrapper.find('.ai-followup-form').trigger('submit')
    await settle()

    expect(toast).toHaveBeenCalledWith(expect.stringContaining('跟进记录已写入风险台账'))
    expect(drawer.text()).toContain('完成高层回访')
  })

  it('风险名单支持负责人与关键词筛选', async () => {
    const { wrapper } = mountChurn()
    await settle()

    await wrapper.find('select[aria-label="按负责人筛选"]').setValue('陈涛')
    await settle()
    const rows = wrapper.findAll('.ai-customer-table tbody tr')
    expect(rows.length).toBeGreaterThan(0)
    expect(rows.every(row => row.text().includes('陈涛'))).toBe(true)

    await wrapper.find('select[aria-label="按负责人筛选"]').setValue('')
    await settle()
    await wrapper.find('input[aria-label="搜索客户"]').setValue('恒远')
    await new Promise(resolve => setTimeout(resolve, 360))
    await settle()
    expect(wrapper.findAll('.ai-customer-table tbody tr')).toHaveLength(1)
    expect(wrapper.text()).toContain('恒远医药')
  })

  it('经营异常列表与序列对比图', async () => {
    const { wrapper } = mountRisk({ sub: 'anomaly' })
    await settle()

    expect(wrapper.text()).toContain('检测事件')
    expect(wrapper.findAll('.ai-anomaly-item')).toHaveLength(6)
    expect(wrapper.find('.ai-anomaly-detail').text()).toContain('归因分析')
    expect(wrapper.find('.ai-anomaly-detail').text()).toContain('预期基线')
    expect(wrapper.find('.ai-anomaly-detail .ai-line.is-actual').exists()).toBe(true)
    expect(wrapper.find('.ai-anomaly-detail .ai-band.is-baseline-band').exists()).toBe(true)

    await wrapper.findAll('.ai-anomaly-item')[1].trigger('click')
    await settle()
    expect(wrapper.find('.ai-anomaly-detail').text()).toContain('毛利率')
  })

  it('切换风险子页签', async () => {
    const { wrapper } = mountRisk({ sub: 'churn' })
    await settle()
    expect(wrapper.find('.ai-customer-table').exists()).toBe(true)

    const anomalyTab = wrapper.findAll('.ai-subtab').find(item => item.text().includes('经营异常'))
    await anomalyTab.trigger('click')
    await settle()
    expect(wrapper.find('.ai-anomaly-grid').exists()).toBe(true)
  })
})
