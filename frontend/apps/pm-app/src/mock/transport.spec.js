import { describe, expect, it } from 'vitest'
import { createMockTransport } from './transport'
import { createSeed } from './data'

function transport() {
  return createMockTransport(createSeed(), { delay: 0 })
}

describe('项目域 mock 传输层', () => {
  it('项目台账返回摘要与分页结构', async () => {
    const api = transport()
    const data = await api.handle('/api/pm/projects?page=1&size=10', { method: 'GET' })
    expect(data.items.length).toBeGreaterThan(0)
    expect(data.total).toBe(7)
    expect(data.summary.total).toBe(7)
    expect(data.summary.pendingApproval).toBe(1)
    const project = data.items.find(item => item.id === 'prj_1001')
    expect(project.budgetTotal).toBe(1980000)
    expect(project.costTotal).toBeGreaterThan(0)
  })

  it('草稿项目可提交并完成立项审批', async () => {
    const api = transport()
    const submitted = await api.handle('/api/pm/projects/prj_1007/submit', { method: 'POST', actor: '许诺' })
    expect(submitted.status).toBe('PENDING_APPROVAL')

    const approved = await api.handle('/api/pm/projects/prj_1007/approve', {
      method: 'POST',
      body: { decision: 'APPROVE', comment: '试点范围与预算合理' },
      actor: '赵一诺'
    })
    expect(approved.status).toBe('APPROVED')
    expect(approved.approver).toBe('赵一诺')
    expect(approved.approval.comment).toContain('试点范围')
  })

  it('非待审批项目不可重复审批', async () => {
    const api = transport()
    await expect(api.handle('/api/pm/projects/prj_1001/approve', {
      method: 'POST',
      body: { decision: 'APPROVE' }
    })).rejects.toThrow('仅待立项审批项目可执行审批')
  })

  it('任务完成时自动将进度置为 100%', async () => {
    const api = transport()
    const task = await api.handle('/api/pm/tasks/tsk_1001_6', {
      method: 'PUT',
      body: { status: 'DONE' }
    })
    expect(task.status).toBe('DONE')
    expect(task.progress).toBe(100)
  })

  it('工时填报、提交与审批形成闭环', async () => {
    const api = transport()
    const created = await api.handle('/api/pm/timesheets', {
      method: 'POST',
      body: { projectId: 'prj_1001', taskId: 'tsk_1001_6', date: '2026-12-18', hours: 8, note: '联调' },
      actor: '沈珂'
    })
    expect(created.status).toBe('DRAFT')
    const submitted = await api.handle(`/api/pm/timesheets/${created.id}/submit`, {
      method: 'POST',
      actor: '沈珂'
    })
    expect(submitted.status).toBe('SUBMITTED')
    const approved = await api.handle(`/api/pm/timesheets/${created.id}/approve`, {
      method: 'POST',
      body: { decision: 'APPROVE' },
      actor: '林清'
    })
    expect(approved.status).toBe('APPROVED')
    expect(approved.approver).toBe('林清')
  })

  it('项目损益汇总收入、成本结构与毛利率', async () => {
    const api = transport()
    const finance = await api.handle('/api/pm/projects/prj_1001/finance', { method: 'GET' })
    expect(finance.contractAmount).toBe(2860000)
    expect(finance.recognizedRevenue).toBe(1716000)
    expect(finance.costByType).toHaveLength(3)
    expect(finance.grossProfit).toBeGreaterThan(0)
    expect(finance.grossMargin).toBeGreaterThan(0)
    expect(finance.billing.invoiced).toBeGreaterThan(0)
  })

  it('开票计划可推进为已开票与已收款', async () => {
    const api = transport()
    const invoiced = await api.handle('/api/pm/billing-plans/bil_1001_3', {
      method: 'PUT',
      body: { status: 'INVOICED' }
    })
    expect(invoiced.status).toBe('INVOICED')
    expect(invoiced.invoiceNo).toBeTruthy()
    const received = await api.handle('/api/pm/billing-plans/bil_1001_3', {
      method: 'PUT',
      body: { status: 'RECEIVED' }
    })
    expect(received.status).toBe('RECEIVED')
    expect(received.receivedDate).toBeTruthy()
  })

  it('登记成本与收入后损益同步变化', async () => {
    const api = transport()
    const before = await api.handle('/api/pm/projects/prj_1001/finance', { method: 'GET' })
    await api.handle('/api/pm/projects/prj_1001/costs', {
      method: 'POST',
      body: { type: 'EXPENSE', category: '会议费', description: '验收评审会', amount: 20000, date: '2026-12-18' }
    })
    const afterCost = await api.handle('/api/pm/projects/prj_1001/finance', { method: 'GET' })
    expect(afterCost.totalCost).toBe(before.totalCost + 20000)
    expect(afterCost.grossProfit).toBe(before.grossProfit - 20000)

    await api.handle('/api/pm/projects/prj_1001/revenues', {
      method: 'POST',
      body: { method: 'PERCENTAGE', period: '2026-12', percent: 5, note: '完工进度补提' }
    })
    const afterRevenue = await api.handle('/api/pm/projects/prj_1001/finance', { method: 'GET' })
    expect(afterRevenue.recognizedRevenue).toBeGreaterThan(before.recognizedRevenue)
  })
})
