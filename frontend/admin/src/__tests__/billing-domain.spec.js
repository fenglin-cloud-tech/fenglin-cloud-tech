import { describe, expect, it } from 'vitest'
import {
  planRank,
  isDowngrade,
  resolveChangeMode,
  subscriptionActions,
  SUBSCRIPTION_FLOW
} from '../billing/subscriptionFlow'
import { statusLabel, statusTone, meterLabel, invoiceStatusLabel } from '../billing/labels'
import { formatMoney, formatPercent } from '../billing/format'

describe('订阅生命周期规则', () => {
  it('按状态机开放动作：试用可转正，停用仅可恢复', () => {
    expect(subscriptionActions('TRIAL')).toMatchObject({
      activate: true,
      change: true,
      seats: true,
      addItem: false,
      renew: false,
      resume: false
    })
    expect(subscriptionActions('ACTIVE')).toMatchObject({
      addItem: true,
      renew: true,
      suspend: true,
      cancel: true
    })
    expect(subscriptionActions('SUSPENDED')).toMatchObject({
      resume: true,
      activate: false,
      addItem: false,
      renew: false
    })
    expect(subscriptionActions('EXPIRED').activate).toBe(false)
  })

  it('降级强制下期生效，升级按请求方式生效', () => {
    expect(planRank('BASIC')).toBeLessThan(planRank('PRO'))
    expect(isDowngrade('PRO', 'BASIC')).toBe(true)
    expect(isDowngrade('BASIC', 'ULTIMATE')).toBe(false)
    expect(resolveChangeMode({ fromEdition: 'PRO', toEdition: 'BASIC' })).toEqual({
      downgraded: true,
      effectiveMode: 'NEXT_PERIOD'
    })
    expect(resolveChangeMode({ fromEdition: 'BASIC', toEdition: 'PRO', requestedMode: 'IMMEDIATE' })).toEqual({
      downgraded: false,
      effectiveMode: 'IMMEDIATE'
    })
  })

  it('状态机覆盖设计文档的六个订阅状态', () => {
    expect(SUBSCRIPTION_FLOW.map(item => item.status)).toEqual([
      'TRIAL',
      'ACTIVE',
      'PAST_DUE',
      'SUSPENDED',
      'CANCELLED',
      'EXPIRED'
    ])
  })
})

describe('枚举与金额展示', () => {
  it('状态与计量项映射为中文且带语义色', () => {
    expect(statusLabel('PARTIALLY_PAID')).toBe('部分收款')
    expect(invoiceStatusLabel('ISSUED')).toBe('已开具')
    expect(statusLabel('ISSUED')).toBe('已出账')
    expect(statusTone('PAST_DUE')).toBe('warn')
    expect(statusTone('SUSPENDED')).toBe('danger')
    expect(meterLabel('seat_active')).toBe('活跃席位')
    expect(meterLabel('unit_subscribed')).toBe('已订阅单元')
  })

  it('金额按字符串输入格式化为两位小数，比例安全截断', () => {
    expect(formatMoney('43778.0000')).toBe('¥43,778.00')
    expect(formatMoney(null)).toBe('—')
    expect(formatPercent(137, 800)).toBe(17)
    expect(formatPercent(10, 0)).toBe(0)
    expect(formatPercent(900, 800)).toBe(100)
  })
})
