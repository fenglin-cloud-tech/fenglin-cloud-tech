import { beforeEach, describe, expect, it } from 'vitest'
import { createMockTransport } from '../index'

let transport

async function loginAndSelectTenant() {
  await transport.handle('/api/auth/login', {
    method: 'POST',
    body: { username: 'zhangsan', password: 'Mock-Fixture@2026' }
  })
  await transport.handle('/api/auth/switch-tenant', {
    method: 'POST',
    body: { tenantId: 'tnt_demo' }
  })
}

beforeEach(async () => {
  transport = createMockTransport(undefined, { delay: 0 })
  await loginAndSelectTenant()
})

describe('工作台 mock 接口', () => {
  it('登录后可按租户聚合待办统计', async () => {
    const summary = await transport.handle('/api/workbench/summary')
    expect(summary.tenantId).toBe('tnt_demo')
    expect(summary.pendingTodoCount).toBeGreaterThan(0)
    expect(summary.unreadMessageCount).toBeGreaterThan(0)
    expect(summary.subscribedAppCount).toBe(11)
    expect(summary.todoByType.EXPENSE_APPROVAL + summary.todoByType.SYSTEM_TASK)
      .toBe(summary.pendingTodoCount)
  })

  it('待办支持类型、状态、优先级与关键词筛选', async () => {
    const expense = await transport.handle('/api/workbench/todos?type=EXPENSE_APPROVAL', {})
    expect(expense.items.length).toBeGreaterThan(0)
    expect(expense.items.every(item => item.type === 'EXPENSE_APPROVAL')).toBe(true)

    const pendingHigh = await transport.handle(
      '/api/workbench/todos?status=PENDING&priority=HIGH'
    )
    expect(pendingHigh.items.every(item => item.status === 'PENDING' && item.priority === 'HIGH'))
      .toBe(true)

    const keyword = await transport.handle('/api/workbench/todos?keyword=EXP202612010001')
    expect(keyword.items).toHaveLength(1)
    expect(keyword.items[0].id).toBe('td_20261217001')

    const joined = await transport.handle(
      '/api/workbench/todos?type=SYSTEM_TASK&status=APPROVED'
    )
    expect(joined.items.every(item => item.type === 'SYSTEM_TASK' && item.status === 'APPROVED'))
      .toBe(true)
  })

  it('通过待办后状态与统计同步更新', async () => {
    const before = await transport.handle('/api/workbench/todos?status=PENDING')
    const target = before.items[0]

    const updated = await transport.handle(`/api/workbench/todos/${target.id}/approve`, {
      method: 'POST',
      body: { comment: '同意，费用符合预算' }
    })
    expect(updated.status).toBe('APPROVED')
    expect(updated.resolution.operator).toBe('张三')
    expect(updated.resolution.comment).toBe('同意，费用符合预算')

    const after = await transport.handle('/api/workbench/todos?status=PENDING')
    expect(after.total).toBe(before.total - 1)
    expect(after.counts.pending).toBe(before.counts.pending - 1)
  })

  it('驳回必须填写原因，且重复处理返回 409', async () => {
    await expect(
      transport.handle('/api/workbench/todos/td_20261217001/reject', {
        method: 'POST',
        body: { reason: '   ' }
      })
    ).rejects.toMatchObject({ status: 400, message: '驳回原因不能为空' })

    const rejected = await transport.handle('/api/workbench/todos/td_20261217001/reject', {
      method: 'POST',
      body: { reason: '缺少发票原件' }
    })
    expect(rejected.status).toBe('REJECTED')
    expect(rejected.resolution.comment).toBe('缺少发票原件')

    await expect(
      transport.handle('/api/workbench/todos/td_20261217001/approve', { method: 'POST' })
    ).rejects.toMatchObject({ status: 409 })
  })

  it('阅读待办与消息会减少未读角标', async () => {
    const before = await transport.handle('/api/workbench/summary')
    await transport.handle('/api/workbench/todos/td_20261217001/read', { method: 'POST' })
    const afterTodo = await transport.handle('/api/workbench/summary')
    expect(afterTodo.unreadTodoCount).toBe(before.unreadTodoCount - 1)

    const messages = await transport.handle('/api/workbench/messages?status=UNREAD')
    expect(messages.items.length).toBe(messages.counts.unread)
    await transport.handle('/api/workbench/messages/read-all', {
      method: 'POST',
      body: { category: 'ALL' }
    })
    const afterRead = await transport.handle('/api/workbench/messages?status=UNREAD')
    expect(afterRead.items).toHaveLength(0)
    expect(afterRead.counts.unread).toBe(0)
  })

  it('应用中心支持搜索、订阅与启动校验', async () => {
    const all = await transport.handle('/api/workbench/apps')
    expect(all.subscribed).toHaveLength(11)
    expect(all.available).toHaveLength(3)
    expect(all.recent[0].appId).toBe('fl-exp')

    const searched = await transport.handle('/api/workbench/apps?keyword=人力')
    expect(searched.subscribed.map(app => app.appId)).toContain('fl-hcm')

    await expect(
      transport.handle('/api/workbench/apps/fl-asset/launch', { method: 'POST' })
    ).rejects.toMatchObject({ status: 403 })

    const subscribed = await transport.handle('/api/workbench/apps/fl-asset/subscribe', {
      method: 'POST'
    })
    expect(subscribed.subscription).toBe('SUBSCRIBED')

    const after = await transport.handle('/api/workbench/summary')
    expect(after.subscribedAppCount).toBe(12)
    expect(after.availableAppCount).toBe(2)

    const launched = await transport.handle('/api/workbench/apps/fl-exp/launch', { method: 'POST' })
    expect(launched.entryPath).toBe('/apps/expense')
  })
})
