import { describe, expect, it } from 'vitest'
import { createTravelMockTransport } from '../mock'
import { travelBookingActionState, travelReconActionState, travelRequestActionState } from '../actions'
import { TRAVEL_PERMISSIONS } from '../constants'

function canFrom(permissions) {
  return permission => permissions.includes(permission)
}

describe('商旅与差旅 mock 传输层', () => {
  it('看板返回待审批、在途、月度支出与趋势', async () => {
    const transport = createTravelMockTransport(undefined, { delay: 0 })
    const data = await transport.handle('/api/fin/travel/dashboard')

    expect(data.kpis.pending).toBeGreaterThan(0)
    expect(data.kpis.traveling).toBeGreaterThan(0)
    expect(data.kpis.monthAmount).toBeGreaterThan(0)
    expect(data.kpis.overStandard).toBeGreaterThan(0)
    expect(data.trend.length).toBe(6)
    expect(data.pending.length).toBeGreaterThan(0)
  })

  it('草稿申请可提交，申请人不可审批本人申请', async () => {
    const transport = createTravelMockTransport(undefined, { delay: 0 })
    const draft = (await transport.handle('/api/fin/travel/requests?status=DRAFT')).items[0]

    const submitted = await transport.handle(`/api/fin/travel/requests/${draft.id}/submit`, {
      method: 'POST',
      body: {}
    })
    expect(submitted.status).toBe('SUBMITTED')

    await expect(transport.handle(`/api/fin/travel/requests/${draft.id}/approve`, {
      method: 'POST',
      body: { actor: draft.applicant }
    })).rejects.toThrow(/审批分离/)

    const approved = await transport.handle(`/api/fin/travel/requests/${draft.id}/approve`, {
      method: 'POST',
      body: { actor: '赵敏', comment: '同意' }
    })
    expect(approved.status).toBe('APPROVED')
    expect(approved.approvedBy).toBe('赵敏')
  })

  it('新建申请按提交标记落为草稿或待审批', async () => {
    const transport = createTravelMockTransport(undefined, { delay: 0 })
    const created = await transport.handle('/api/fin/travel/requests', {
      method: 'POST',
      body: {
        applicant: '林清',
        destination: '武汉',
        startDate: '2026-12-23',
        endDate: '2026-12-25',
        budget: 4600,
        level: 'P4',
        submit: true
      }
    })
    expect(created.status).toBe('SUBMITTED')
    expect(created.days).toBe(3)
    expect(created.no).toMatch(/^BT-2026-12-/)
  })

  it('预订可改签与取消，已取消不可再次变更', async () => {
    const transport = createTravelMockTransport(undefined, { delay: 0 })
    const bookings = await transport.handle('/api/fin/travel/bookings?status=BOOKED')
    const target = bookings.items[0]
    const originalAmount = target.amount

    const changed = await transport.handle(`/api/fin/travel/bookings/${target.id}/change`, {
      method: 'POST',
      body: { departDate: '2026-12-20', returnDate: '2026-12-21', changeFee: 300, reason: '会议延期' }
    })
    expect(changed.status).toBe('CHANGED')
    expect(changed.changeFee).toBe(300)
    expect(changed.amount).toBe(originalAmount + 300)

    const cancelled = await transport.handle(`/api/fin/travel/bookings/${target.id}/cancel`, {
      method: 'POST',
      body: { reason: '行程取消' }
    })
    expect(cancelled.status).toBe('CANCELLED')

    await expect(transport.handle(`/api/fin/travel/bookings/${target.id}/change`, {
      method: 'POST',
      body: { reason: '再次改签' }
    })).rejects.toThrow(/已出行或已取消/)
  })

  it('对账单待确认不可回写，已确认回写后记录报销单号', async () => {
    const transport = createTravelMockTransport(undefined, { delay: 0 })
    const list = await transport.handle('/api/fin/travel/reconciliations')
    const confirmed = list.items.find(item => item.status === 'CONFIRMED')

    const written = await transport.handle(`/api/fin/travel/reconciliations/${confirmed.id}/write-back`, {
      method: 'POST',
      body: { expenseReportNo: 'EXP-2026-12-0201' }
    })
    expect(written.status).toBe('WRITTEN_BACK')
    expect(written.expenseReportNo).toBe('EXP-2026-12-0201')

    await expect(transport.handle(`/api/fin/travel/reconciliations/${confirmed.id}/write-back`, {
      method: 'POST',
      body: { expenseReportNo: 'EXP-2026-12-0202' }
    })).rejects.toThrow(/不可重复回写/)
  })
})

describe('商旅与差旅操作可用性', () => {
  it('缺少审批权限时审批入口隐藏', () => {
    const state = travelRequestActionState(
      { status: 'SUBMITTED', applicant: '王倩' },
      { can: canFrom([TRAVEL_PERMISSIONS.READ, TRAVEL_PERMISSIONS.WRITE]), userName: '林清' }
    )
    expect(state.approve.visible).toBe(false)
    expect(state.reject.visible).toBe(false)
    expect(state.submit.visible).toBe(true)
  })

  it('审批人不可审批本人申请，已出行预订不可变更', () => {
    const self = travelRequestActionState(
      { status: 'SUBMITTED', applicant: '林清' },
      { can: canFrom([TRAVEL_PERMISSIONS.APPROVE]), userName: '林清' }
    )
    expect(self.approve.allowed).toBe(false)
    expect(self.approve.reason).toContain('审批分离')

    const used = travelBookingActionState(
      { status: 'USED' },
      { can: canFrom([TRAVEL_PERMISSIONS.WRITE]) }
    )
    expect(used.change.allowed).toBe(false)
    expect(used.cancel.allowed).toBe(false)
  })

  it('对账回写受状态与权限约束', () => {
    const denied = travelReconActionState(
      { status: 'CONFIRMED' },
      { can: canFrom([TRAVEL_PERMISSIONS.READ]) }
    )
    expect(denied.writeBack.visible).toBe(false)

    const pending = travelReconActionState(
      { status: 'PENDING' },
      { can: canFrom([TRAVEL_PERMISSIONS.WRITE]) }
    )
    expect(pending.writeBack.allowed).toBe(false)
    expect(pending.writeBack.reason).toContain('待确认')
  })
})
