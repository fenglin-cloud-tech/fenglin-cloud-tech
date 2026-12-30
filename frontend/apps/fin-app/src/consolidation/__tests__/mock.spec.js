import { describe, expect, it } from 'vitest'
import { createConsolidationMockTransport } from '../mock'
import { eliminationActionState, intercompanyActionState } from '../actions'
import { CONSOLIDATION_PERMISSIONS } from '../constants'

function canFrom(permissions) {
  return permission => permissions.includes(permission)
}

describe('集团合并 mock 传输层', () => {
  it('合并架构返回主体层级、持股与合并方法汇总', async () => {
    const transport = createConsolidationMockTransport(undefined, { delay: 0 })
    const data = await transport.handle('/api/fin/consolidation/structure')

    expect(data.group.name).toContain('丰麟')
    expect(data.entities.length).toBeGreaterThan(0)
    expect(data.summary.consolidated).toBeGreaterThan(0)
    expect(data.summary.equityMethod).toBeGreaterThan(0)
    expect(data.entities.some(item => item.method === 'FULL')).toBe(true)
  })

  it('内部交易对账支持部分确认并保留差异', async () => {
    const transport = createConsolidationMockTransport(undefined, { delay: 0 })
    const list = await transport.handle('/api/fin/consolidation/intercompany?status=UNMATCHED')
    const target = list.items[0]

    const matched = await transport.handle(`/api/fin/consolidation/intercompany/${target.id}/match`, {
      method: 'POST',
      body: { matchedAmount: target.amount - 50000, comment: '运费归属差异' }
    })
    expect(matched.status).toBe('DIFF')
    expect(matched.difference).toBe(50000)

    await expect(transport.handle(`/api/fin/consolidation/intercompany/${target.id}/match`, {
      method: 'POST',
      body: { matchedAmount: target.amount }
    })).resolves.toBeTruthy()
  })

  it('抵消分录编制后可过账，编制人不可过账本人分录', async () => {
    const transport = createConsolidationMockTransport(undefined, { delay: 0 })
    const created = await transport.handle('/api/fin/consolidation/eliminations', {
      method: 'POST',
      body: {
        type: 'INTERCOMPANY_AR_AP',
        debitAccount: '应付账款',
        creditAccount: '应收账款',
        amount: 860000,
        entity: '华南销售 / 华东制造',
        memo: '内部购销往来抵销',
        actor: '林清'
      }
    })
    expect(created.status).toBe('DRAFT')
    expect(created.createdBy).toBe('林清')

    await expect(transport.handle(`/api/fin/consolidation/eliminations/${created.id}/post`, {
      method: 'POST',
      body: { actor: '林清' }
    })).rejects.toThrow(/审批分离/)

    const posted = await transport.handle(`/api/fin/consolidation/eliminations/${created.id}/post`, {
      method: 'POST',
      body: { actor: '赵敏' }
    })
    expect(posted.status).toBe('POSTED')
    expect(posted.postedBy).toBe('赵敏')
  })

  it('合并三表勾稽平衡且包含抵消列', async () => {
    const transport = createConsolidationMockTransport(undefined, { delay: 0 })
    const data = await transport.handle('/api/fin/consolidation/statements?period=2026-12&standard=CAS')

    expect(data.statements).toHaveLength(3)
    const balance = data.statements.find(item => item.key === 'balance-sheet')
    expect(balance.check.balanced).toBe(true)
    expect(balance.check.difference).toBe(0)
    expect(balance.rows.some(row => row.elimination > 0)).toBe(true)

    const income = data.statements.find(item => item.key === 'income-statement')
    expect(income.rows.find(row => row.label === '净利润').net).toBeGreaterThan(0)
  })

  it('多口径披露返回准则差异与分部数据', async () => {
    const transport = createConsolidationMockTransport(undefined, { delay: 0 })
    const data = await transport.handle('/api/fin/consolidation/disclosure?period=2026-12&scope=IFRS')

    expect(data.items.length).toBeGreaterThan(0)
    expect(data.items[0]).toHaveProperty('cas')
    expect(data.items[0]).toHaveProperty('ifrs')
    expect(data.items[0]).toHaveProperty('mgmt')
    expect(data.segments.length).toBe(4)
    expect(data.summary.assets).toBeGreaterThan(0)
  })
})

describe('集团合并操作可用性', () => {
  it('缺少编制权限时内部交易对账入口隐藏', () => {
    const state = intercompanyActionState(
      { status: 'UNMATCHED' },
      { can: canFrom([CONSOLIDATION_PERMISSIONS.READ]) }
    )
    expect(state.match.visible).toBe(false)
  })

  it('缺少过账权限时过账入口隐藏，已过账分录不可重复过账', () => {
    const hidden = eliminationActionState(
      { status: 'DRAFT', createdBy: '林清' },
      { can: canFrom([CONSOLIDATION_PERMISSIONS.READ, CONSOLIDATION_PERMISSIONS.WRITE]), userName: '赵敏' }
    )
    expect(hidden.post.visible).toBe(false)

    const posted = eliminationActionState(
      { status: 'POSTED', createdBy: '林清' },
      { can: canFrom([CONSOLIDATION_PERMISSIONS.APPROVE]), userName: '赵敏' }
    )
    expect(posted.post.allowed).toBe(false)
    expect(posted.post.reason).toContain('已过账')
  })
})
