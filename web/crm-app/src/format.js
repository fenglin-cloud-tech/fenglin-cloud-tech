// 客户域金额、日期与百分比格式化：与财务/合同口径一致，金额两位小数 + 千分位
const CURRENCY = new Intl.NumberFormat('zh-CN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2
})

const QUANTITY = new Intl.NumberFormat('zh-CN', {
  minimumFractionDigits: 0,
  maximumFractionDigits: 2
})

export function currency(value) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '—'
  }
  return `¥${CURRENCY.format(number)}`
}

export function amount(value) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '—'
  }
  return CURRENCY.format(number)
}

export function quantity(value) {
  const number = Number(value)
  return Number.isFinite(number) ? QUANTITY.format(number) : '—'
}

export function compactCurrency(value) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '—'
  }
  if (Math.abs(number) >= 100000000) {
    return `¥${(number / 100000000).toFixed(2)} 亿`
  }
  if (Math.abs(number) >= 10000) {
    return `¥${(number / 10000).toFixed(2)} 万`
  }
  return currency(number)
}

/** 概率既支持 0-1 小数也支持 0-100 整数，统一按 0-1 主体渲染 */
export function percent(value, digits = 0) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '—'
  }
  const ratio = number > 1 ? number / 100 : number
  return `${(ratio * 100).toFixed(digits)}%`
}

/** 明确按 0-1 比率渲染，用于 ROI 等可能大于 100% 的指标 */
export function ratioPercent(value, digits = 0) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '—'
  }
  return `${(number * 100).toFixed(digits)}%`
}

export function dateText(value) {
  if (!value) {
    return '—'
  }
  return String(value).slice(0, 10)
}

export function timeText(value) {
  if (!value) {
    return '—'
  }
  return String(value).replace('T', ' ').slice(0, 16)
}

export function today(now = new Date()) {
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
}

export function addDays(value, days) {
  const date = value ? new Date(`${String(value).slice(0, 10)}T00:00:00`) : new Date()
  date.setDate(date.getDate() + days)
  return today(date)
}

export function round2(value) {
  return Math.round((Number(value) || 0) * 100) / 100
}

export function pageSizeText(total, page, size) {
  if (!total) {
    return '共 0 条'
  }
  const start = (page - 1) * size + 1
  const end = Math.min(total, page * size)
  return `第 ${start}-${end} 条 / 共 ${total} 条`
}

/** 商机加权预测金额：金额 × 概率 */
export function weightedAmount(opportunity) {
  const amountValue = Number(opportunity?.amount || 0)
  const probability = Number(opportunity?.probability || 0)
  const ratio = probability > 1 ? probability / 100 : probability
  return round2(amountValue * ratio)
}
