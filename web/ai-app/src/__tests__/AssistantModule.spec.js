import { describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import AssistantModule from '../components/assistant/AssistantModule.vue'
import { AI_PERMISSIONS } from '../constants'
import { createProvide, settle } from './helpers'

function mountAssistant(props = {}) {
  const toast = vi.fn()
  const provide = createProvide([AI_PERMISSIONS.ASSISTANT_ASK], { toast })
  const wrapper = mount(AssistantModule, {
    props,
    global: { provide: { ai: provide } }
  })
  return { wrapper, toast }
}

describe('智能问答模块', () => {
  it('加载历史会话并打开首个会话消息', async () => {
    const { wrapper } = mountAssistant()
    await settle()

    expect(wrapper.findAll('.ai-session')).toHaveLength(4)
    expect(wrapper.find('.ai-session.active').text()).toContain('本月销售收入')
    expect(wrapper.findAll('.ai-message')).toHaveLength(4)
    expect(wrapper.find('.ai-answer').text()).toContain('数据来源与口径')
    expect(wrapper.find('.ai-answer').text()).toContain('销售收入')
    expect(wrapper.findAll('.ai-citation').length).toBeGreaterThan(0)
    expect(wrapper.findAll('.ai-followup').length).toBeGreaterThan(0)
  })

  it('新建对话、提问并返回带来源与口径的答案', async () => {
    const { wrapper, toast } = mountAssistant()
    await settle()

    await wrapper.find('[data-test="assistant-new"]').trigger('click')
    expect(wrapper.find('.ai-chat-empty').exists()).toBe(true)
    expect(wrapper.findAll('.ai-starter')).toHaveLength(4)

    await wrapper.find('[data-test="assistant-input"]').setValue('本月销售收入完成情况如何？')
    await wrapper.find('.ai-composer').trigger('submit')
    await settle(5)

    expect(wrapper.find('.ai-answer').text()).toContain('同比 +12.4%')
    expect(wrapper.find('.ai-answer').text()).toContain('数据来源与口径')
    expect(wrapper.findAll('.ai-citation').length).toBeGreaterThanOrEqual(3)
    expect(wrapper.find('.ai-answer-points').text()).toContain('本月销售收入')
    expect(wrapper.findAll('.ai-session')).toHaveLength(5)
    expect(toast).not.toHaveBeenCalledWith(expect.stringContaining('失败'))
  })

  it('点击推荐追问继续提问并标记追问关系', async () => {
    const { wrapper } = mountAssistant()
    await settle()

    const followUp = wrapper.findAll('.ai-followup')[0]
    const followText = followUp.text()
    await followUp.trigger('click')
    await settle(5)

    const messages = wrapper.findAll('.ai-message')
    const last = messages[messages.length - 1]
    expect(last.text()).toContain('追问')
    expect(wrapper.text()).toContain(followText)
  })

  it('点击起始问题直接发起提问', async () => {
    const { wrapper } = mountAssistant()
    await settle()

    await wrapper.find('[data-test="assistant-new"]').trigger('click')
    await wrapper.findAll('.ai-starter')[0].trigger('click')
    await settle(5)

    expect(wrapper.find('.ai-answer').text()).toContain('销售收入')
    expect(wrapper.find('.ai-chat-empty').exists()).toBe(false)
  })

  it('切换历史会话加载对应消息', async () => {
    const { wrapper } = mountAssistant()
    await settle()

    const sessions = wrapper.findAll('.ai-session')
    const secondTitle = sessions[1].find('.ai-session-title').text()
    await sessions[1].trigger('click')
    await settle()

    expect(wrapper.find('.ai-session.active').text()).toContain(secondTitle.trim())
    expect(wrapper.find('.ai-chat-head').text()).toContain(secondTitle.trim())
  })
})
