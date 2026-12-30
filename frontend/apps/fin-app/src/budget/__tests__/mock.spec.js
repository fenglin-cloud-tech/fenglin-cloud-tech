import { describe, expect, it } from 'vitest'
import { createBudgetMockTransport } from '../mock'
import { budgetVersionActionState } from '../actions'
import { BUDGET_PERMISSIONS } from '../constants'

function canFrom(permissions) {
  return permission => permissions.includes(permission)
}

async function draftVersion(transport) {
  const result = await transport.handle('/api/fin/budget/versions?status=DRAFT')
  return result.items[0]
}

describe('全面预算 mock 传输层', () => {
  it('看板返回预算 KPI、执行预警与检查结果', async () => {
    const transport = createBudgetMockTransport(undefined, { delay: 0 })
    const data = await transport.handle('/api/fin/budget/dashboard')

    expect(data.kpis.totalBudget).toBeGreaterThan(0)
    expect(data.kpis.executionRate).toBeGreaterThan(0)
    expect(data.models.length).toBeGreaterThan(0)
    expect(data.alerts.length).toBeGreaterThan(0)
    expect(data.alerts.some(item => item.level === 'exceeded')).toBe(true)
    expect(data.checks.length).toBeGreaterThan(0)
  })

  it('草稿版本可保存编制、提交、审批并锁定为执行基线', async () => {
    const transport = createBudgetMockTransport(undefined, { delay: 0 })
    const draft = await draftVersion(transport)
    expect(draft.status).toBe('DRAFT')

    const saved = await transport.handle(`/api/fin/budget/versions/${draft.id}/lines`, {
      method: 'PUT',
      body: { lines: [{ templateId: 'opex_01', budget: 1900000 }] }
    })
    expect(saved.version.totals.budget).toBeGreaterThan(0)
    expect(saved.lines.find(line => line.templateId === 'opex_01').budget).toBe(1900000)

    const submitted = await transport.handle(`/api/fin/budget/versions/${draft.id}/submit`, {
      method: 'POST',
      actor: '林清'
    })
    expect(submitted.version.status).toBe('SUBMITTED')

    await expect(transport.handle(`/api/fin/budget/versions/${draft.id}/lines`, {
      method: 'PUT',
      body: { lines: [{ templateId: 'opex_01', budget: 100 }] }
    })).rejects.toThrow(/仅编制中或已驳回版本可修改预算/)

    await expect(transport.handle(`/api/fin/budget/versions/${draft.id}/approve`, {
      method: 'POST',
      actor: '林清'
    })).rejects.toThrow(/审批分离/)

    const approved = await transport.handle(`/api/fin/budget/versions/${draft.id}/approve`, {
      method: 'POST',
      actor: '赵敏'
    })
    expect(approved.version.status).toBe('APPROVED')

    const locked = await transport.handle(`/api/fin/budget/versions/${draft.id}/lock`, {
      method: 'POST',
      actor: '赵敏'
    })
    expect(locked.version.status).toBe('LOCKED')
    expect(locked.version.isCurrent).toBe(true)
  })

  it('已锁定版本拒绝修改编制数据', async () => {
    const transport = createBudgetMockTransport(undefined, { delay: 0 })
    const locked = (await transport.handle('/api/fin/budget/versions')).items
      .find(item => item.status === 'LOCKED')

    await expect(transport.handle(`/api/fin/budget/versions/${locked.id}/lines`, {
      method: 'PUT',
      body: { lines: [{ templateId: 'opex_01', budget: 1 }] }
    })).rejects.toThrow(/仅编制中或已驳回版本可修改预算/)
  })

  it('版本详情包含执行数、维度差异与检查项', async () => {
    const transport = createBudgetMockTransport(undefined, { delay: 0 })
    const versions = (await transport.handle('/api/fin/budget/versions')).items
    const current = versions.find(item => item.isCurrent && item.status === 'LOCKED')
    const detail = await transport.handle(`/api/fin/budget/versions/${current.id}`)

    expect(detail.lines.length).toBeGreaterThan(0)
    expect(detail.lines[0]).toHaveProperty('occupied')
    expect(detail.lines[0]).toHaveProperty('actual')
    expect(detail.variance.byDimension.length).toBeGreaterThan(0)
    expect(detail.variance.alerts.length).toBeGreaterThan(0)
    expect(detail.checks.length).toBeGreaterThan(0)
    expect(detail.timeline.length).toBeGreaterThan(0)
  })
})

describe('全面预算操作可用性', () => {
  it('缺少审批权限时审批入口隐藏', () => {
    const state = budgetVersionActionState(
      { status: 'SUBMITTED', createdBy: '王倩', submittedBy: '王倩' },
      { can: canFrom([BUDGET_PERMISSIONS.READ]), userName: '林清' }
    )
    expect(state.approve.visible).toBe(false)
    expect(state.lock.visible).toBe(false)
    expect(state.submit.visible).toBe(false)
  })

  it('编制人不可审批本人版本，仅待审批版本可审批', () => {
    const owner = budgetVersionActionState(
      { status: 'SUBMITTED', createdBy: '林清', submittedBy: '林清' },
      { can: canFrom([BUDGET_PERMISSIONS.APPROVE]), userName: '林清' }
    )
    expect(owner.approve.allowed).toBe(false)
    expect(owner.approve.reason).toContain('审批分离')

    const draft = budgetVersionActionState(
      { status: 'DRAFT', createdBy: '王倩' },
      { can: canFrom([BUDGET_PERMISSIONS.APPROVE]), userName: '林清' }
    )
    expect(draft.approve.allowed).toBe(false)
    expect(draft.approve.reason).toContain('仅待审批版本')
  })

  it('存在阻断级预算检查时提交按钮禁用并说明原因', () => {
    const state = budgetVersionActionState(
      { status: 'DRAFT', createdBy: '林清' },
      {
        can: canFrom([BUDGET_PERMISSIONS.WRITE]),
        userName: '林清',
        checks: [{ level: 'BLOCK', title: '执行率预警', detail: '市场部预算已超支' }]
      }
    )
    expect(state.submit.allowed).toBe(false)
    expect(state.submit.reason).toContain('预算检查存在 1 项阻断')
  })
})
