import { describe, expect, it } from 'vitest'
import { allocateAmount, allocateManualDiscount, calculatePrice } from './pricing'

const AT = '2026-12-20T10:00:00'

function promotion(overrides = {}) {
  return {
    id: 'promo_base',
    campaignNo: 'PM-0001',
    name: '测试活动',
    type: 'FULL_REDUCTION',
    status: 'ACTIVE',
    priority: 10,
    stackable: false,
    storeId: null,
    startAt: '2026-12-01T00:00:00',
    endAt: '2027-01-31T00:00:00',
    minAmount: 0,
    discountRate: null,
    reduceAmount: 0,
    rules: [],
    ...overrides
  }
}

function line(skuCode, unitPrice, quantity = 1) {
  return { skuCode, skuName: `商品 ${skuCode}`, unitPrice, quantity }
}

describe('allocateAmount · 比例分摊与末行吸收尾差', () => {
  it('按行金额比例分摊，尾差由最后一行吸收', () => {
    const result = allocateAmount(10, [10, 10, 10])
    expect(result).toEqual([3.33, 3.33, 3.34])
    expect(result.reduce((sum, value) => sum + value, 0)).toBeCloseTo(10, 2)
  })

  it('不超过各分项容量，容量不足时留给后续分项', () => {
    const result = allocateAmount(10, [2, 8])
    expect(result).toEqual([2, 8])
  })

  it('零金额与全零容量返回全零', () => {
    expect(allocateAmount(0, [10, 20])).toEqual([0, 0])
    expect(allocateAmount(10, [0, 0])).toEqual([0, 0])
  })

  it('手工优惠按行净额比例分摊', () => {
    expect(allocateManualDiscount(5, [10, 10])).toEqual([2.5, 2.5])
  })
})

describe('calculatePrice · 活动优先级与叠加', () => {
  it('折扣率 0.05 表示减免 5%，按行分摊且末行吸收尾差', () => {
    const result = calculatePrice({
      at: AT,
      storeId: 'store_sh01',
      lines: [line('A', 33.33), line('B', 33.33), line('C', 33.34)],
      promotions: [promotion({ id: 'p5', priority: 20, stackable: true, type: 'PERCENT_DISCOUNT', discountRate: 0.05 })]
    })
    expect(result.subtotalAmount).toBe(100)
    expect(result.discountAmount).toBe(5)
    expect(result.totalAmount).toBe(95)
    expect(result.lines[0].discountAmount).toBe(1.67)
    expect(result.lines[1].discountAmount).toBe(1.67)
    expect(result.lines[2].discountAmount).toBe(1.66)
  })

  it('优先执行高优先级活动，再按剩余金额计算低优先级活动', () => {
    const result = calculatePrice({
      at: AT,
      storeId: 'store_sh01',
      lines: [line('A', 100)],
      promotions: [
        promotion({ id: 'reduce', priority: 30, reduceAmount: 50 }),
        promotion({ id: 'percent', priority: 20, stackable: true, type: 'PERCENT_DISCOUNT', discountRate: 0.1 })
      ]
    })
    expect(result.discountAmount).toBe(55)
    expect(result.totalAmount).toBe(45)
  })

  it('非叠加活动命中后跳过后续非叠加活动，叠加活动继续执行', () => {
    const result = calculatePrice({
      at: AT,
      storeId: 'store_sh01',
      lines: [line('A', 100)],
      promotions: [
        promotion({ id: 'ns1', priority: 30, reduceAmount: 10 }),
        promotion({ id: 'ns2', priority: 20, reduceAmount: 5 }),
        promotion({ id: 'stack', priority: 10, stackable: true, reduceAmount: 3 })
      ]
    })
    expect(result.discountAmount).toBe(13)
    expect(result.appliedCampaignIds).toEqual(['ns1', 'stack'])
  })

  it('同优先级按活动编号稳定排序，避免重复试算结果漂移', () => {
    const result = calculatePrice({
      at: AT,
      storeId: 'store_sh01',
      lines: [line('A', 100)],
      promotions: [
        promotion({ id: 'b', campaignNo: 'PM-0002', priority: 10, stackable: true, reduceAmount: 5 }),
        promotion({ id: 'a', campaignNo: 'PM-0001', priority: 10, stackable: true, reduceAmount: 5 })
      ]
    })
    expect(result.appliedCampaignIds).toEqual(['a', 'b'])
    expect(result.discountAmount).toBe(10)
  })

  it('排除未生效、非本门店与未命中的活动', () => {
    const result = calculatePrice({
      at: AT,
      storeId: 'store_sh01',
      lines: [line('A', 100)],
      promotions: [
        promotion({ id: 'draft', status: 'DRAFT', reduceAmount: 50 }),
        promotion({ id: 'other-store', storeId: 'store_hz01', reduceAmount: 40 }),
        promotion({ id: 'expired', endAt: '2026-01-01T00:00:00', reduceAmount: 30 }),
        promotion({ id: 'threshold', minAmount: 200, reduceAmount: 20 })
      ]
    })
    expect(result.discountAmount).toBe(0)
    expect(result.appliedCampaignIds).toEqual([])
  })

  it('叠加活动可同时命中，跨活动分摊金额不超过行金额', () => {
    const result = calculatePrice({
      at: AT,
      storeId: 'store_sh01',
      lines: [line('A', 100), line('B', 50)],
      promotions: [
        promotion({ id: 'ten', priority: 20, stackable: true, type: 'PERCENT_DISCOUNT', discountRate: 0.1 }),
        promotion({ id: 'full', priority: 10, reduceAmount: 80 })
      ]
    })
    expect(result.discountAmount).toBe(95)
    expect(result.totalAmount).toBe(55)
    result.lines.forEach(item => {
      expect(item.netAmount).toBeGreaterThanOrEqual(0)
      expect(item.discountAmount).toBeLessThanOrEqual(item.lineAmount)
    })
  })
})

describe('calculatePrice · SKU 规则', () => {
  const rulePromotion = promotion({
    id: 'coffee',
    priority: 30,
    stackable: true,
    type: 'PERCENT_DISCOUNT',
    discountRate: null,
    rules: [{
      id: 'rule_1',
      skuCode: 'COFFEE',
      minQuantity: 2,
      minAmount: 0,
      discountRate: 0.1,
      reduceAmount: null
    }]
  })

  it('未达到规则门槛时不优惠', () => {
    const result = calculatePrice({
      at: AT,
      lines: [line('COFFEE', 128, 1)],
      promotions: [rulePromotion]
    })
    expect(result.discountAmount).toBe(0)
    expect(result.appliedCampaignIds).toEqual([])
  })

  it('达到件数门槛后按匹配行金额 10% 减免', () => {
    const result = calculatePrice({
      at: AT,
      lines: [line('COFFEE', 128, 2), line('CUP', 69, 1)],
      promotions: [rulePromotion]
    })
    expect(result.lines[0].discountAmount).toBe(25.6)
    expect(result.lines[1].discountAmount).toBe(0)
    expect(result.totalAmount).toBe(299.4)
  })

  it('立减金额不超过匹配行金额', () => {
    const result = calculatePrice({
      at: AT,
      lines: [line('COFFEE', 10, 1)],
      promotions: [promotion({
        id: 'cap',
        type: 'THRESHOLD_DISCOUNT',
        reduceAmount: null,
        rules: [{
          id: 'rule', skuCode: 'COFFEE', minQuantity: 0, minAmount: 0,
          discountRate: null, reduceAmount: 50
        }]
      })]
    })
    expect(result.discountAmount).toBe(10)
    expect(result.lines[0].netAmount).toBe(0)
  })

  it('多规则活动按规则顺序在剩余金额上继续分摊', () => {
    const result = calculatePrice({
      at: AT,
      lines: [line('A', 100)],
      promotions: [promotion({
        id: 'multi',
        stackable: true,
        rules: [
          { id: 'r1', skuCode: 'A', minQuantity: 0, minAmount: 0, discountRate: null, reduceAmount: 20 },
          { id: 'r2', skuCode: 'A', minQuantity: 0, minAmount: 0, discountRate: 0.1, reduceAmount: null }
        ]
      })]
    })
    expect(result.discountAmount).toBe(28)
    expect(result.totalAmount).toBe(72)
  })
})
