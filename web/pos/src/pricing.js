// 促销试算与优惠分摊（与 contract crm-retail.yaml#/components/schemas/PriceCalcResult 同形）
//
// 契约口径：
// - 按 priority 降序执行活动；非叠加活动命中后跳过后续非叠加活动，叠加活动继续执行；
// - 优惠按行金额比例分摊，末行吸收尾差；
// - 折扣率 discountRate 为小数，0.10 = 减免 10%；
// - 分摊金额不超过行剩余金额，避免负行净额。
import { round2, round4 } from './format'

function toNumber(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

function normalizeLine(line) {
  const quantityValue = round4(Math.max(0, toNumber(line?.quantity)))
  const unitPrice = round2(Math.max(0, toNumber(line?.unitPrice)))
  return {
    skuCode: String(line?.skuCode || ''),
    skuName: String(line?.skuName || ''),
    quantity: quantityValue,
    unitPrice,
    listPrice: round2(Math.max(0, toNumber(line?.listPrice ?? unitPrice))),
    lineAmount: round2(quantityValue * unitPrice)
  }
}

/**
 * 按权重比例分摊金额，每个分项不超过容量；比例分配后的尾差由最后一项吸收。
 * @param {number} amount 待分摊金额
 * @param {number[]} capacities 各项可分摊上限
 * @returns {number[]}
 */
export function allocateAmount(amount, capacities = []) {
  const caps = capacities.map(value => Math.max(0, round2(toNumber(value))))
  const total = round2(caps.reduce((sum, value) => sum + value, 0))
  const target = Math.min(round2(Math.max(0, toNumber(amount))), total)
  const result = caps.map(() => 0)
  if (target <= 0 || total <= 0) {
    return result
  }
  caps.forEach((cap, index) => {
    result[index] = Math.min(cap, round2(target * cap / total))
  })
  let diff = round2(target - result.reduce((sum, value) => sum + value, 0))
  // 先由后往前吸收尾差（末行优先），再处理容量不足产生的剩余
  for (let index = caps.length - 1; index >= 0 && Math.abs(diff) > 0.004; index -= 1) {
    if (diff > 0) {
      const extra = Math.min(diff, round2(caps[index] - result[index]))
      result[index] = round2(result[index] + extra)
      diff = round2(diff - extra)
    } else {
      const reduce = Math.min(-diff, result[index])
      result[index] = round2(result[index] - reduce)
      diff = round2(diff + reduce)
    }
  }
  for (let index = 0; index < caps.length && diff > 0.004; index += 1) {
    const extra = Math.min(diff, round2(caps[index] - result[index]))
    result[index] = round2(result[index] + extra)
    diff = round2(diff - extra)
  }
  return result
}

function isPromotionEligible(promotion, { storeId, at, promotionIds }) {
  if (!promotion || promotion.status !== 'ACTIVE') {
    return false
  }
  if (Array.isArray(promotionIds) && promotionIds.length && !promotionIds.includes(promotion.id)) {
    return false
  }
  if (promotion.storeId && storeId && promotion.storeId !== storeId) {
    return false
  }
  if (promotion.storeId && !storeId) {
    return false
  }
  const time = Date.parse(at)
  if (Number.isFinite(time)) {
    const start = Date.parse(promotion.startAt)
    const end = Date.parse(promotion.endAt)
    if (Number.isFinite(start) && time < start) {
      return false
    }
    if (Number.isFinite(end) && time > end) {
      return false
    }
  }
  return true
}

function matchesRule(rule, line) {
  return !rule.skuCode || rule.skuCode === line.skuCode
}

function discountByRule(rule, lines, remaining) {
  const matched = []
  lines.forEach((line, index) => {
    if (matchesRule(rule, line) && remaining[index] > 0) {
      matched.push(index)
    }
  })
  if (!matched.length) {
    return null
  }
  const quantitySum = round4(matched.reduce((sum, index) => sum + lines[index].quantity, 0))
  const amountSum = round2(matched.reduce((sum, index) => sum + remaining[index], 0))
  if (toNumber(rule.minQuantity) > 0 && quantitySum < toNumber(rule.minQuantity)) {
    return null
  }
  if (toNumber(rule.minAmount) > 0 && amountSum < toNumber(rule.minAmount)) {
    return null
  }
  let discount = 0
  if (toNumber(rule.reduceAmount) > 0) {
    discount = Math.min(toNumber(rule.reduceAmount), amountSum)
  } else if (toNumber(rule.discountRate) > 0) {
    discount = round2(amountSum * toNumber(rule.discountRate))
  }
  if (discount <= 0) {
    return null
  }
  const shares = allocateAmount(discount, matched.map(index => remaining[index]))
  return matched.map((index, order) => ({ index, amount: shares[order] }))
    .filter(item => item.amount > 0)
}

function discountByCampaign(promotion, lines, remaining) {
  const subtotal = round2(remaining.reduce((sum, value) => sum + value, 0))
  if (subtotal <= 0) {
    return []
  }
  if (toNumber(promotion.minAmount) > 0 && subtotal < toNumber(promotion.minAmount)) {
    return []
  }
  let discount = 0
  if (toNumber(promotion.reduceAmount) > 0) {
    discount = Math.min(toNumber(promotion.reduceAmount), subtotal)
  } else if (toNumber(promotion.discountRate) > 0) {
    discount = round2(subtotal * toNumber(promotion.discountRate))
  }
  if (discount <= 0) {
    return []
  }
  const shares = allocateAmount(discount, remaining)
  return shares.map((amount, index) => ({ index, amount })).filter(item => item.amount > 0)
}

/**
 * 促销试算：返回契约 PriceCalcResult，lines[].allocations 记录优惠来源。
 */
export function calculatePrice({
  lines = [],
  promotions = [],
  storeId = '',
  memberId = '',
  at = new Date().toISOString(),
  promotionIds = []
} = {}) {
  const normalized = lines
    .map(normalizeLine)
    .filter(line => line.skuCode && line.quantity > 0)
  const remaining = normalized.map(line => line.lineAmount)
  const allocations = normalized.map(() => [])
  const appliedCampaignIds = []

  const eligible = promotions
    .filter(promotion => isPromotionEligible(promotion, { storeId, at, promotionIds }))
    .slice()
    .sort((left, right) => {
      const byPriority = toNumber(right.priority) - toNumber(left.priority)
      if (byPriority !== 0) {
        return byPriority
      }
      return String(left.campaignNo || left.id || '').localeCompare(String(right.campaignNo || right.id || ''))
    })

  let nonStackableApplied = false
  eligible.forEach(promotion => {
    if (!promotion.stackable && nonStackableApplied) {
      return
    }
    const ruleList = Array.isArray(promotion.rules) && promotion.rules.length
      ? promotion.rules
      : [null]
    const applied = []

    ruleList.forEach(rule => {
      const result = rule
        ? discountByRule(rule, normalized, remaining)
        : discountByCampaign(promotion, normalized, remaining)
      if (!result || !result.length) {
        return
      }
      result.forEach(item => {
        remaining[item.index] = round2(remaining[item.index] - item.amount)
        allocations[item.index].push({
          campaignId: promotion.id,
          campaignName: promotion.name,
          ruleId: rule?.id || null,
          discountAmount: item.amount
        })
        applied.push(item)
      })
    })

    if (applied.length) {
      appliedCampaignIds.push(promotion.id)
      if (!promotion.stackable) {
        nonStackableApplied = true
      }
    }
  })

  const resultLines = normalized.map((line, index) => {
    const discountAmount = round2(allocations[index].reduce((sum, item) => sum + item.discountAmount, 0))
    return {
      skuCode: line.skuCode,
      skuName: line.skuName,
      quantity: line.quantity,
      unitPrice: line.unitPrice,
      lineAmount: line.lineAmount,
      discountAmount,
      netAmount: round2(line.lineAmount - discountAmount),
      allocations: allocations[index]
    }
  })

  const subtotalAmount = round2(resultLines.reduce((sum, line) => sum + line.lineAmount, 0))
  const discountAmount = round2(resultLines.reduce((sum, line) => sum + line.discountAmount, 0))

  return {
    storeId: storeId || null,
    memberId: memberId || null,
    subtotalAmount,
    discountAmount,
    totalAmount: round2(subtotalAmount - discountAmount),
    currency: 'CNY',
    appliedCampaignIds,
    lines: resultLines
  }
}

/** 手工优惠按行净额比例分摊（契约 PosOrderRequest.discountAmount 口径） */
export function allocateManualDiscount(amount, lineAmounts = []) {
  return allocateAmount(amount, lineAmounts)
}
