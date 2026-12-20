// 金额、数量、日期与脱敏展示：医疗场景统一两位小数、业务日期 yyyy-MM-dd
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
  return Number.isFinite(number) ? CURRENCY.format(number) : '—'
}

export function integer(value) {
  const number = Number(value)
  return Number.isFinite(number) ? INTEGER.format(number) : '—'
}

export function percent(value, digits = 1) {
  const number = Number(value)
  return Number.isFinite(number) ? `${(number * 100).toFixed(digits)}%` : '—'
}

export function dateText(value) {
  if (!value) {
    return '—'
  }
  return String(value).slice(0, 10)
}

export function dateTimeText(value) {
  if (!value) {
    return '—'
  }
  return String(value).replace('T', ' ').slice(0, 16)
}

export function timeText(value) {
  if (!value) {
    return '—'
  }
  return String(value).replace('T', ' ').slice(11, 16)
}

export function today(now = new Date()) {
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(
    now.getDate()
  ).padStart(2, '0')}`
}

export function addDays(value, offset = 0) {
  const base = value ? new Date(`${value}T00:00:00`) : new Date()
  base.setDate(base.getDate() + offset)
  return today(base)
}

export function weekdayText(value) {
  if (!value) {
    return ''
  }
  const names = ['日', '一', '二', '三', '四', '五', '六']
  return `周${names[new Date(`${value}T00:00:00`).getDay()]}`
}

export function ageFrom(birthDate) {
  if (!birthDate) {
    return '—'
  }
  const birth = new Date(`${String(birthDate).slice(0, 10)}T00:00:00`)
  if (Number.isNaN(birth.getTime())) {
    return '—'
  }
  const now = new Date()
  let age = now.getFullYear() - birth.getFullYear()
  const passed =
    now.getMonth() > birth.getMonth() ||
    (now.getMonth() === birth.getMonth() && now.getDate() >= birth.getDate())
  if (!passed) {
    age -= 1
  }
  return age >= 0 ? `${age} 岁` : '—'
}

// 契约只返回脱敏证件号/手机号，展示层不做二次还原
export function masked(value, fallback = '—') {
  return value || fallback
}

export function money(value) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '0.00'
  }
  return number.toFixed(2)
}

export function nowIso() {
  return new Date().toISOString()
}

export function todayCompact(now = new Date()) {
  return today(now).replaceAll('-', '')
}
