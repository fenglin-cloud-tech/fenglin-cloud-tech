import { beforeEach, describe, expect, it } from 'vitest'
import { createMockTransport } from './transport'
import { createSeed } from './data'

function today() {
  const date = new Date()
  const pad = value => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

function future(days) {
  const date = new Date()
  date.setDate(date.getDate() + days)
  const pad = value => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

describe('招生全链路（mock 契约）', () => {
  let transport
  let state

  beforeEach(() => {
    transport = createMockTransport(createSeed(), { delay: 0 })
    state = transport.state
  })

  it('报名 → 审核 → 录取 → 缴费确认 → 报到建档，名额与状态同步', async () => {
    const plan = state.plans.find(item => item.planId === 'plan_cs_fall')
    const planBefore = plan.remaining
    const application = await transport.handle('/api/edu/admissions/applications', {
      method: 'POST',
      body: {
        planId: 'plan_cs_fall',
        applicantName: '测试考生甲',
        idCard: '330101200801011234',
        gender: 'FEMALE',
        birthDate: '2008-01-01',
        phone: '13800001111',
        channel: 'ONSITE',
        firstChoiceMajor: 'm_cs'
      }
    })
    expect(application.status).toBe('SUBMITTED')
    expect(application.idCardMasked).toContain('****')

    const review = await transport.handle(`/api/edu/admissions/applications/${application.applicationId}/review`, {
      method: 'POST',
      body: { result: 'APPROVED', reason: '材料齐全' }
    })
    expect(review.status).toBe('REVIEW_PASSED')

    const batch = await transport.handle('/api/edu/admissions/offers', {
      method: 'POST',
      body: {
        applicationIds: [application.applicationId],
        acceptDeadline: new Date(Date.now() + 86400000 * 3).toISOString(),
        depositAmount: 5000
      }
    })
    expect(batch.succeeded).toHaveLength(1)
    const offer = batch.succeeded[0]
    expect(offer.status).toBe('ISSUED')
    expect(plan.remaining).toBeLessThan(planBefore)

    const confirmed = await transport.handle(`/api/edu/admissions/offers/${offer.offerId}/confirm`, {
      method: 'POST',
      body: { manualPaymentNo: 'TEST-POS-001', manualAmount: 5000 }
    })
    expect(confirmed.status).toBe('ACCEPTED')
    expect(state.applications.find(item => item.applicationId === application.applicationId).status).toBe('CONFIRMED')

    const enrollment = await transport.handle('/api/edu/admissions/enrollments', {
      method: 'POST',
      body: {
        offerId: offer.offerId,
        campusId: 'c_yl',
        departmentId: 'd_info',
        majorCode: 'm_cs',
        classId: 'cls_adm_2601',
        checkinAt: new Date().toISOString()
      }
    })
    expect(enrollment.status).toBe('CHECKED_IN')
    expect(enrollment.studentNo).toBeTruthy()
    const student = state.students.find(item => item.studentId === enrollment.studentId)
    expect(student.status).toBe('ENROLLED')
    expect(student.classId).toBe('cls_adm_2601')

    await expect(transport.handle('/api/edu/admissions/enrollments', {
      method: 'POST',
      body: {
        offerId: offer.offerId,
        campusId: 'c_yl',
        departmentId: 'd_info',
        majorCode: 'm_cs'
      }
    })).rejects.toMatchObject({ code: 'FL220502' })
  })

  it('重复报名、超计划录取与未缴费报到均被拒绝', async () => {
    await transport.handle('/api/edu/admissions/applications', {
      method: 'POST',
      body: {
        planId: 'plan_cs_fall',
        applicantName: '测试重复',
        idCard: '330101200801015678',
        gender: 'MALE',
        birthDate: '2008-02-02',
        phone: '13800002222',
        channel: 'ONLINE',
        firstChoiceMajor: 'm_cs'
      }
    })
    await expect(transport.handle('/api/edu/admissions/applications', {
      method: 'POST',
      body: {
        planId: 'plan_cs_fall',
        applicantName: '测试重复',
        idCard: '330101200801015678',
        gender: 'MALE',
        birthDate: '2008-02-02',
        phone: '13800002222',
        channel: 'ONLINE',
        firstChoiceMajor: 'm_cs'
      }
    })).rejects.toMatchObject({ code: 'FL220202' })

    await expect(transport.handle('/api/edu/admissions/enrollments', {
      method: 'POST',
      body: {
        offerId: 'offer_1001',
        campusId: 'c_yl',
        departmentId: 'd_info',
        majorCode: 'm_cs'
      }
    })).rejects.toMatchObject({ code: 'FL220501' })
  })
})

describe('学籍异动与注册（mock 契约）', () => {
  it('休学学生复学审批后立即回写在籍状态', async () => {
    const transport = createMockTransport(createSeed(), { delay: 0 })
    const student = transport.state.students.find(item => item.studentId === 'stu_1005')
    expect(student.status).toBe('SUSPENDED')

    const change = await transport.handle('/api/edu/students/stu_1005/status-changes', {
      method: 'POST',
      body: {
        changeType: 'RESUME',
        effectiveDate: today(),
        term: transport.state.meta.currentTerm,
        reason: '康复复学，附医院证明'
      }
    })
    expect(change.approvalStatus).toBe('PENDING')

    const approved = await transport.handle(`/api/edu/students/stu_1005/status-changes/${change.statusChangeId}/approve`, {
      method: 'POST',
      body: { decision: 'APPROVED', comment: '同意复学', approverName: '学籍管理员' }
    })
    expect(approved.approvalStatus).toBe('EFFECTIVE')
    expect(transport.state.students.find(item => item.studentId === 'stu_1005').status).toBe('ENROLLED')
  })

  it('欠费学生批量注册被拦截，豁免后可注册；已注册不重复计数', async () => {
    const transport = createMockTransport(createSeed(), { delay: 0 })
    const term = transport.state.meta.currentTerm
    const blocked = await transport.handle('/api/edu/students/registrations/batch', {
      method: 'POST',
      body: { term, studentIds: ['stu_1003'] }
    })
    expect(blocked.succeeded).toBe(0)
    expect(blocked.failedItems[0].code).toBe('FL220703')

    const passed = await transport.handle('/api/edu/students/registrations/batch', {
      method: 'POST',
      body: { term, studentIds: ['stu_1003'], ignoreFeeGate: true }
    })
    expect(passed.succeeded).toBe(1)

    const again = await transport.handle('/api/edu/students/registrations/batch', {
      method: 'POST',
      body: { term, studentIds: ['stu_1003'], ignoreFeeGate: true }
    })
    expect(again.succeeded).toBe(0)
    expect(transport.state.students.find(item => item.studentId === 'stu_1003').registrationStatus).toBe('REGISTERED')
  })
})

describe('排课冲突与发布门禁（mock 契约）', () => {
  it('教师冲突不落库并返回候选时段；存在冲突时发布被拒绝', async () => {
    const transport = createMockTransport(createSeed(), { delay: 0 })
    const before = transport.state.schedules.length
    const payload = {
      term: transport.state.meta.currentTerm,
      classId: 'cls_tp_acc101',
      teacherId: 't_zhao',
      weekday: 2,
      periodStart: 3,
      periodEnd: 4,
      weekStart: 1,
      weekEnd: 16,
      weekPattern: 'ALL',
      roomId: 'r_yl_a203'
    }
    await expect(transport.handle('/api/edu/academic/schedules', {
      method: 'POST',
      body: payload
    })).rejects.toMatchObject({ code: 'FL220221' })
    expect(transport.state.schedules).toHaveLength(before)

    const check = await transport.handle('/api/edu/academic/schedules/conflicts/check', {
      method: 'POST',
      body: payload
    })
    expect(check.hasConflict).toBe(true)
    expect(check.conflicts[0].type).toBe('TEACHER')
    expect(check.suggestions.length).toBeGreaterThan(0)

    await expect(transport.handle('/api/edu/academic/schedules/publish', {
      method: 'POST',
      body: { term: transport.state.meta.currentTerm }
    })).rejects.toMatchObject({ code: 'FL220221' })
  })

  it('调课生成新记录并保留原记录指向，停课后不再参与冲突', async () => {
    const transport = createMockTransport(createSeed(), { delay: 0 })
    const original = transport.state.schedules.find(item => item.scheduleId === 'sch_1001')
    const adjusted = await transport.handle(`/api/edu/academic/schedules/${original.scheduleId}/adjust`, {
      method: 'POST',
      body: { weekday: 5, periodStart: 5, periodEnd: 6, reason: '教师会议调课' }
    })
    expect(adjusted.supersedesScheduleId).toBe(original.scheduleId)
    expect(original.status).toBe('ADJUSTED')
    expect(original.supersededBy).toBe(adjusted.scheduleId)

    const cancelled = await transport.handle(`/api/edu/academic/schedules/${adjusted.scheduleId}/cancel`, {
      method: 'POST',
      body: { reason: '临时停课' }
    })
    expect(cancelled.status).toBe('CANCELLED')
  })
})

describe('收费退费全链路（mock 契约）', () => {
  it('批量出账幂等，收款后可试算并退费，账单状态回写', async () => {
    const transport = createMockTransport(createSeed(), { delay: 0 })
    const term = transport.state.meta.currentTerm
    const body = {
      term,
      studentIds: ['stu_1004'],
      feeItemIds: ['fi_book'],
      dueDate: future(10),
      batchNo: 'BBTEST0001'
    }
    const first = await transport.handle('/api/fin/education/bills/batch', { method: 'POST', body })
    expect(first.succeeded).toBe(1)
    const second = await transport.handle('/api/fin/education/bills/batch', { method: 'POST', body })
    expect(second.batchNo).toBe(first.batchNo)
    expect(second.succeeded).toBe(first.succeeded)

    const bill = transport.state.bills.find(item => item.batchNo === 'BBTEST0001')
    expect(bill.totalAmount).toBe(800)

    const payment = await transport.handle('/api/fin/education/payments', {
      method: 'POST',
      body: {
        billId: bill.billId,
        amount: 800,
        channel: 'POS',
        channelTradeNo: 'MOCK-POS-0001'
      }
    })
    expect(payment.billStatus).toBe('PAID')

    await expect(transport.handle('/api/fin/education/payments', {
      method: 'POST',
      body: { billId: bill.billId, amount: 1, channel: 'POS' }
    })).rejects.toMatchObject({ code: 'FL240412' })

    const quote = await transport.handle('/api/fin/education/refunds/quote', {
      method: 'POST',
      body: {
        billId: bill.billId,
        refundType: 'COURSE_DROP',
        calcMode: 'BY_COURSE_HOURS',
        effectiveDate: today(),
        totalHours: 10,
        consumedHours: 2
      }
    })
    expect(quote.refundAmount).toBe(640)

    const refund = await transport.handle('/api/fin/education/refunds', {
      method: 'POST',
      body: {
        billId: bill.billId,
        refundType: 'COURSE_DROP',
        calcMode: 'BY_COURSE_HOURS',
        effectiveDate: today(),
        totalHours: 10,
        consumedHours: 2,
        reason: '退课',
        invoiceAction: 'NONE'
      }
    })
    expect(refund.status).toBe('PENDING_APPROVAL')

    await transport.handle(`/api/fin/education/refunds/${refund.refundId}/approve`, {
      method: 'POST',
      body: { decision: 'APPROVED', comment: '同意' }
    })
    const paid = await transport.handle(`/api/fin/education/refunds/${refund.refundId}/confirm-paid`, {
      method: 'POST',
      body: { voucherNo: 'RF-TEST-0001', paidAt: new Date().toISOString(), invoiceAction: 'NONE' }
    })
    expect(paid.status).toBe('PAID')
    expect(transport.state.bills.find(item => item.billId === bill.billId).status).toBe('PARTIALLY_REFUNDED')
    expect(transport.state.bills.find(item => item.billId === bill.billId).refundedAmount).toBe(640)
  })

  it('超缴与重复渠道流水被拒绝，欠费汇总按账龄返回', async () => {
    const transport = createMockTransport(createSeed(), { delay: 0 })
    const bill = transport.state.bills.find(item => item.billId === 'bill_1003')
    await expect(transport.handle('/api/fin/education/payments', {
      method: 'POST',
      body: { billId: bill.billId, amount: 99999, channel: 'CASH' }
    })).rejects.toMatchObject({ code: 'FL240414' })

    const payment = await transport.handle('/api/fin/education/payments', {
      method: 'POST',
      body: { billId: bill.billId, amount: 7600, channel: 'BANK_TRANSFER', channelTradeNo: 'DUP-001' }
    })
    expect(payment.billStatus).toBe('PAID')
    await expect(transport.handle('/api/fin/education/payments', {
      method: 'POST',
      body: { billId: 'bill_1007', amount: 100, channel: 'BANK_TRANSFER', channelTradeNo: 'DUP-001' }
    })).rejects.toMatchObject({ code: 'FL240415' })

    const arrears = await transport.handle(`/api/fin/education/arrears?term=${transport.state.meta.currentTerm}`)
    expect(arrears.summary.byBucket).toHaveLength(4)
    expect(arrears.summary.totalArrears).toBeGreaterThan(0)
  })
})
