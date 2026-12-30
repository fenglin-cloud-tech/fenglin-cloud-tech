// 金额、数量与日期格式化：合同金额统一两位小数与千分位
const CURRENCY = new Intl.NumberFormat('zh-CN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2
})

const INTEGER = new Intl.NumberFormat('zh-CN', { maximumFractionDigits: 0 })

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

export function integer(value) {
  const number = Number(value)
  return Number.isFinite(number) ? INTEGER.format(number) : '—'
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

export function timelineTime(value) {
  if (!value) {
    return '—'
  }
  return String(value).replace('T', ' ').slice(0, 16)
}

export function today(now = new Date()) {
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
}

export function currentPeriod(now = new Date()) {
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
}

export function addDays(value, days) {
  const date = value ? new Date(`${String(value).slice(0, 10)}T00:00:00`) : new Date()
  date.setDate(date.getDate() + Number(days || 0))
  return today(date)
}

export function daysUntil(value, base = today()) {
  if (!value) {
    return null
  }
  const start = new Date(`${base}T00:00:00`).getTime()
  const end = new Date(`${String(value).slice(0, 10)}T00:00:00`).getTime()
  if (!Number.isFinite(start) || !Number.isFinite(end)) {
    return null
  }
  return Math.round((end - start) / 86400000)
}

export function dayText(days) {
  if (days === null || days === undefined) {
    return '—'
  }
  if (days < 0) {
    return `已逾期 ${Math.abs(days)} 天`
  }
  if (days === 0) {
    return '今日到期'
  }
  return `剩余 ${days} 天`
}
