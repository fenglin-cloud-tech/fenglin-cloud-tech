import { describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import AuditModule from '../components/audit/AuditModule.vue'
import { AI_PERMISSIONS } from '../constants'
import { createProvide, settle } from './helpers'

function mountAudit(permissions = Object.values(AI_PERMISSIONS), props = {}) {
  const toast = vi.fn()
  const provide = createProvide(permissions, { toast })
  const wrapper = mount(AuditModule, {
    props,
    global: { provide: { ai: provide } }
  })
  return { wrapper, toast }
}

describe('智能审单模块', () => {
  it('加载待审队列、风险分与审计留痕', async () => {
    const { wrapper } = mountAudit()
    await settle()

    expect(wrapper.text()).toContain('待审队列')
    expect(wrapper.findAll('.ai-audit-table tbody tr')).toHaveLength(11)
    expect(wrapper.find('.ai-trail-panel').text()).toContain('审计留痕')
    expect(wrapper.findAll('.ai-trail-list li').length).toBeGreaterThan(0)
    expect(wrapper.text()).toContain('命中规则')
  })

  it('打开单据详情并执行通过，写入留痕', async () => {
    const { wrapper, toast } = mountAudit()
    await settle()

    await wrapper.find('[data-test="audit-view"]').trigger('click')
    await settle()
    const drawer = wrapper.find('.ai-audit-drawer')
    expect(drawer.exists()).toBe(true)
    expect(drawer.text()).toContain('命中规则明细')
    expect(drawer.text()).toContain('AI 建议动作')
    expect(drawer.text()).toContain('审计留痕')

    await wrapper.find('[data-test="audit-action-approve"]').trigger('click')
    await settle()

    expect(toast).toHaveBeenCalledWith(expect.stringContaining('审计留痕已记录'))
    expect(wrapper.find('.ai-audit-drawer').text()).toContain('已通过')
  })

  it('支持勾选与批量处理', async () => {
    const { wrapper, toast } = mountAudit()
    await settle()

    const checkboxes = wrapper.findAll('.ai-audit-table tbody input[type="checkbox"]')
    await checkboxes[0].setValue(true)
    await checkboxes[1].setValue(true)
    expect(wrapper.find('.ai-batch-bar').text()).toContain('已选 2 单')

    const batchApprove = wrapper.find('[data-test="audit-batch-approve"]')
    expect(batchApprove.attributes('disabled')).toBeUndefined()
    await batchApprove.trigger('click')
    expect(wrapper.find('.ai-modal').exists()).toBe(true)

    await wrapper.find('[data-test="audit-batch-confirm"]').trigger('click')
    await settle()
    expect(toast).toHaveBeenCalledWith(expect.stringContaining('批量通过 2 单'))
    expect(wrapper.findAll('.ai-audit-table tbody tr')).toHaveLength(9)
  })

  it('缺少 ai:audit:review 时禁用复核与批量按钮并说明权限点', async () => {
    const { wrapper, toast } = mountAudit([AI_PERMISSIONS.AUDIT_READ])
    await settle()

    expect(wrapper.text()).toContain('当前角色仅可查看审单队列')
    const batchButton = wrapper.find('[data-test="audit-batch-approve"]')
    expect(batchButton.attributes('disabled')).toBeDefined()

    await wrapper.find('[data-test="audit-view"]').trigger('click')
    await settle()
    const approve = wrapper.find('[data-test="audit-action-approve"]')
    expect(approve.attributes('disabled')).toBeDefined()
    expect(approve.attributes('title')).toContain('ai:audit:review')

    await approve.trigger('click')
    expect(toast).not.toHaveBeenCalledWith(expect.stringContaining('审计留痕已记录'))
  })

  it('筛选待审状态与全部状态', async () => {
    const { wrapper } = mountAudit()
    await settle()

    await wrapper.find('select[aria-label="按状态筛选"]').setValue('ALL')
    await settle()
    expect(wrapper.findAll('.ai-audit-table tbody tr')).toHaveLength(16)

    await wrapper.find('select[aria-label="按风险筛选"]').setValue('HIGH')
    await settle()
    const rows = wrapper.findAll('.ai-audit-table tbody tr')
    expect(rows.length).toBeGreaterThan(0)
    expect(rows.every(row => row.text().includes('高风险'))).toBe(true)
  })
})
