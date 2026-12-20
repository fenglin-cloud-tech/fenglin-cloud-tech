import { describe, expect, it } from 'vitest'
import { toPage, toPlan, toBill, toQuote, toArrearsPage, toSchedulePage } from './backend'

describe('契约响应归一化', () => {
  it('分页缺省值兜底', () => {
    expect(toPage(null)).toEqual({ items: [], total: 0, page: 1, size: 20, pages: 1 })
    expect(toPage({ items: [1, 2], total: 2, page: 1, size: 20 })).toMatchObject({
      items: [1, 2], total: 2, pages: 1
    })
  })

  it('计划计算占用率与剩余名额，保留契约字段', () => {
    const plan = toPlan({ planId: 'p1', planCount: 100, issuedCount: 30, acceptedCount: 20 })
    expect(plan.remaining).toBe(50)
    expect(plan.occupancy).toBe(0.5)
    expect(plan.planCount).toBe(100)
  })

  it('账单金额数值化并计算欠费，明细行号兜底', () => {
    const bill = toBill({
      billId: 'b1',
      totalAmount: '1000',
      reductionAmount: '100',
      payableAmount: '900',
      paidAmount: '400',
      lines: [{ amount: '900' }]
    })
    expect(bill.arrearsAmount).toBe(500)
    expect(bill.lines[0]).toMatchObject({ lineNo: 1, quantity: 1, amount: 900 })
  })

  it('退费试算数值化且保留明细', () => {
    const quote = toQuote({
      paidNetAmount: '8000', baseAmount: '8000', refundAmount: '3000',
      deductedAmount: '5000', refundRatio: '0.375', breakdown: [{ lineNo: 1 }]
    })
    expect(quote.refundAmount).toBe(3000)
    expect(quote.refundRatio).toBe(0.375)
    expect(quote.breakdown).toHaveLength(1)
  })

  it('欠费汇总与排课分页', () => {
    const arrears = toArrearsPage({ items: [{ arrearsAmount: '100' }], total: 1, summary: { totalArrears: 100 } })
    expect(arrears.items[0].arrearsAmount).toBe(100)
    expect(arrears.summary.totalArrears).toBe(100)
    const schedules = toSchedulePage({ items: [{ weekday: '2', periodStart: '3' }], total: 1, size: 50 })
    expect(schedules.items[0]).toMatchObject({ weekday: 2, periodStart: 3 })
  })
})
