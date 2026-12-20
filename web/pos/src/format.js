// 零售 POS 金额、数量与时间格式化：金额两位小数 + 千分位，数量最多四位小数
const CURRENCY = new Intl.NumberFormat('zh-CN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2
})

const QUANTITY = new Intl.NumberFormat('zh-CN', {
  minimumFractionDigits: 0,
  maximumFractionDigits: 4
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

export function quantity(value) {
  const number = Number(value)
  return Number.isFinite(number) ? QUANTITY.format(number) : '—'
}

/** 明确按 0-1 比率渲染，用于折扣率 */
export function ratePercent(value, digits = 0) {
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

export function nowText(now = new Date()) {
  const pad = value => String(value).padStart(2, '0')
  return `${today(now)}T${pad(now.getHours())}:${pad(now.getMinutes())}:${pad(now.getSeconds())}`
}

export function round2(value) {
  const number = Number(value) || 0
  const sign = number < 0 ? -1 : 1
  return sign * Math.round(Math.abs(number) * 100 + 1e-7) / 100
}

export function round4(value) {
  const number = Number(value) || 0
  const sign = number < 0 ? -1 : 1
  return sign * Math.round(Math.abs(number) * 10000 + 1e-7) / 10000
}

export function pageSizeText(total, page, size) {
  if (!total) {
    return '共 0 条'
  }
  const start = (page - 1) * size + 1
  const end = Math.min(total, page * size)
  return `第 ${start}-${end} 条 / 共 ${total} 条`
}
