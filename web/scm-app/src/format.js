// 金额、数量、日期与评级格式化：供应链单据统一两位小数与千分位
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

export function percent(value, digits = 1) {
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
  date.setDate(date.getDate() + Number(days || 0))
  return today(date)
}

export function round2(value) {
  return Math.round((Number(value) || 0) * 100) / 100
}

export function round4(value) {
  return Math.round((Number(value) || 0) * 10000) / 10000
}

export function pageSizeText(total, page, size) {
  if (!total) {
    return '共 0 条'
  }
  const start = (page - 1) * size + 1
  const end = Math.min(total, page * size)
  return `第 ${start}-${end} 条 / 共 ${total} 条`
}

/** 评估总分 → 评级（与后端评级口径一致：≥90 A，≥80 B，≥70 C，其余 D） */
export function evaluationLevel(score) {
  const number = Number(score)
  if (!Number.isFinite(number)) {
    return 'D'
  }
  if (number >= 90) {
    return 'A_PLUS'
  }
  if (number >= 80) {
    return 'A'
  }
  if (number >= 70) {
    return 'B'
  }
  if (number >= 60) {
    return 'C'
  }
  return 'D'
}
