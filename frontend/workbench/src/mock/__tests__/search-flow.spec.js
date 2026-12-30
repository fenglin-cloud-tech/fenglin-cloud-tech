import { describe, expect, it } from 'vitest'
import { createMockTransport } from '../index'
import { createSeed } from '../fixtures'

function transport() {
  return createMockTransport(createSeed(), { delay: 0 })
}

describe('工作台全局搜索 mock（与 P7 搜索契约同形）', () => {
  it('关键词命中标题并生成 <em> 高亮', async () => {
    const api = transport()
    const result = await api.handle('/api/search?q=华东')
    expect(result.total).toBeGreaterThanOrEqual(1)
    const hit = result.items.find(item => item.docId === 'cus_10001')
    expect(hit.titleHighlight).toContain('<em>华东</em>')
    expect(hit.appId).toBe('fl-crm')
    expect(result.page.size).toBe(20)
  })

  it('类型与应用过滤生效，分页结构符合契约', async () => {
    const api = transport()
    const filtered = await api.handle('/api/search?q=报销&types=fin.voucher')
    expect(filtered.items.every(item => item.type === 'fin.voucher')).toBe(true)

    const byApp = await api.handle('/api/search?q=采购&appId=fl-scm&page=1&size=1')
    expect(byApp.page).toEqual({ page: 1, size: 1, total: 1 })
  })

  it('联想按前缀优先并限制条数', async () => {
    const api = transport()
    const data = await api.handle('/api/search/suggest?q=zhang&limit=5')
    expect(data.items.length).toBeGreaterThan(0)
    expect(data.items.map(item => item.text)).toContain('zhangwei')
    expect(data.items.length).toBeLessThanOrEqual(5)
  })

  it('聚合返回类型与应用计数', async () => {
    const api = transport()
    const facets = await api.handle('/api/search/facets?q=报销&facetFields=type,appId')
    expect(facets.total).toBeGreaterThan(0)
    expect(facets.facets.type.some(item => item.value === 'expense.report')).toBe(true)
    expect(facets.facets.appId.some(item => item.value === 'fl-exp')).toBe(true)
  })

  it('待办统计、批量已读与通用动作', async () => {
    const api = transport()
    const stats = await api.handle('/api/workbench/todos/stats')
    expect(stats.pending).toBeGreaterThan(0)
    expect(stats.unread).toBeGreaterThan(0)
    expect(Array.isArray(stats.byApp)).toBe(true)

    const todoId = api.state.todos.find(todo => todo.unread).id
    const read = await api.handle('/api/workbench/todos/read', {
      method: 'POST',
      body: { todoIds: [todoId] }
    })
    expect(read.updated).toBe(1)

    const claimed = await api.handle(`/api/workbench/todos/${todoId}/actions`, {
      method: 'POST',
      body: { action: 'CLAIM' }
    })
    expect(claimed.claimedBy).toBeTruthy()
  })

  it('消息详情即已读，归档与偏好可保存', async () => {
    const api = transport()
    const messageId = api.state.messages.find(message => !message.read).id
    const detail = await api.handle(`/api/workbench/messages/${messageId}`)
    expect(detail.read).toBe(true)
    expect(detail.readAt).toBeTruthy()

    const archived = await api.handle(`/api/workbench/messages/${messageId}/archive`, {
      method: 'POST'
    })
    expect(archived.archived).toBe(true)

    const prefs = await api.handle('/api/workbench/messages/preferences')
    expect(prefs.channels.EMAIL).toBe(true)
    const saved = await api.handle('/api/workbench/messages/preferences', {
      method: 'PUT',
      body: { ...prefs, channels: { ...prefs.channels, SMS: true } }
    })
    expect(saved.channels.SMS).toBe(true)
  })
})
