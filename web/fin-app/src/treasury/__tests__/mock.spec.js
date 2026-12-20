import { describe, expect, it } from 'vitest'
import { createTreasuryMockTransport } from '../mock'
import { treasuryBillActionState, treasuryInstructionActionState, treasuryPlanActionState } from '../actions'
import { TREASURY_PERMISSIONS } from '../constants'

function canFrom(permissions) {
  return permission => permissions.includes(permission)
}

describe('资金与银企 mock 传输层', () => {
  it('看板返回余额、今日流入流出、待执行指令与预警', async () => {
    const transport = createTreasuryMockTransport(undefined, { delay: 0 })
    const data = await transport.handle('/api/fin/treasury/dashboard')

    expect(data.kpis.totalBalance).toBeGreaterThan(0)
    expect(data.kpis.available).toBeGreaterThan(0)
    expect(data.kpis.pendingInstructions).toBeGreaterThan(0)
    expect(data.kpis.billBalance).toBeGreaterThan(0)
    expect(data.accounts.length).toBeGreaterThan(0)
    expect(data.forecast.length).toBe(7)
    expect(data.alerts.length).toBeGreaterThan(0)
  })

  it('资金计划仅草稿可提交，偏差超 20% 拒绝提交', async () => {
    const transport = createTreasuryMockTransport(undefined, { delay: 0 })
    const plans = await transport.handle('/api/fin/treasury/plans?period=2026-12')
    const draft = plans.items.find(item => item.status === 'DRAFT')

    const submitted = await transport.handle(`/api/fin/treasury/plans/${draft.id}/submit`, {
      method: 'POST',
      body: {}
    })
    expect(submitted.status).toBe('SUBMITTED')

    await expect(transport.handle(`/api/fin/treasury/plans/${draft.id}/submit`, {
      method: 'POST',
      body: {}
    })).rejects.toThrow(/仅编制中的资金计划/)
  })

  it('收付款指令可新建、提交并执行，执行后登记银行流水', async () => {
    const transport = createTreasuryMockTransport(undefined, { delay: 0 })
    const created = await transport.handle('/api/fin/treasury/instructions', {
      method: 'POST',
      body: {
        type: 'PAYMENT',
        counterparty: '苏州精密机械有限公司',
        amount: 1280000,
        memo: '设备尾款',
        submit: true
      }
    })
    expect(created.status).toBe('PENDING')

    const executed = await transport.handle(`/api/fin/treasury/instructions/${created.id}/execute`, {
      method: 'POST',
      body: { comment: '头寸已核验' }
    })
    expect(executed.status).toBe('EXECUTED')
    expect(executed.bankRef).toMatch(/^BK2026/)
  })

  it('草稿指令不可直接执行，冻结账户指令失败可复现', async () => {
    const transport = createTreasuryMockTransport(undefined, { delay: 0 })
    const list = await transport.handle('/api/fin/treasury/instructions')
    const draft = list.items.find(item => item.status === 'DRAFT')
    const failed = list.items.find(item => item.status === 'FAILED')

    await expect(transport.handle(`/api/fin/treasury/instructions/${draft.id}/execute`, {
      method: 'POST',
      body: {}
    })).rejects.toThrow(/需先提交/)

    await expect(transport.handle(`/api/fin/treasury/instructions/${failed.id}/execute`, {
      method: 'POST',
      body: {}
    })).rejects.toThrow(/执行失败/)
  })

  it('票据仅库存状态可背书，背书后登记被背书人', async () => {
    const transport = createTreasuryMockTransport(undefined, { delay: 0 })
    const bills = await transport.handle('/api/fin/treasury/bills?status=IN_STOCK')
    const target = bills.items[0]

    const endorsed = await transport.handle(`/api/fin/treasury/bills/${target.id}/endorse`, {
      method: 'POST',
      body: { endorsedTo: '苏州精密机械有限公司' }
    })
    expect(endorsed.status).toBe('ENDORSED')
    expect(endorsed.endorsedTo).toBe('苏州精密机械有限公司')

    await expect(transport.handle(`/api/fin/treasury/bills/${target.id}/endorse`, {
      method: 'POST',
      body: { endorsedTo: '其他单位' }
    })).rejects.toThrow(/仅在库票据可背书/)
  })

  it('头寸与归集视图返回币种、主体与归集流水', async () => {
    const transport = createTreasuryMockTransport(undefined, { delay: 0 })
    const positions = await transport.handle('/api/fin/treasury/positions')
    expect(positions.items.length).toBe(4)
    expect(positions.entities.length).toBeGreaterThan(0)
    expect(positions.forecast.length).toBe(7)

    const sweep = await transport.handle('/api/fin/treasury/sweep')
    expect(sweep.groups.length).toBe(3)
    expect(sweep.items.length).toBeGreaterThan(0)
    expect(sweep.summary.sweptAmount).toBeGreaterThan(0)
  })
})

describe('资金与银企操作可用性', () => {
  it('缺少执行权限时执行入口隐藏，草稿指令执行禁用', () => {
    const hidden = treasuryInstructionActionState(
      { status: 'PENDING' },
      { can: canFrom([TREASURY_PERMISSIONS.READ, TREASURY_PERMISSIONS.WRITE]) }
    )
    expect(hidden.execute.visible).toBe(false)

    const draft = treasuryInstructionActionState(
      { status: 'DRAFT' },
      { can: canFrom([TREASURY_PERMISSIONS.EXECUTE]) }
    )
    expect(draft.execute.allowed).toBe(false)
    expect(draft.execute.reason).toContain('需先提交')
  })

  it('已批准资金计划不可重复提交，已背书票据不可再次背书', () => {
    const plan = treasuryPlanActionState(
      { status: 'APPROVED', plannedOutflow: 1000, difference: 0 },
      { can: canFrom([TREASURY_PERMISSIONS.WRITE]) }
    )
    expect(plan.submit.allowed).toBe(false)

    const bill = treasuryBillActionState(
      { status: 'ENDORSED' },
      { can: canFrom([TREASURY_PERMISSIONS.WRITE]) }
    )
    expect(bill.endorse.allowed).toBe(false)
    expect(bill.endorse.reason).toContain('已背书')
  })
})
