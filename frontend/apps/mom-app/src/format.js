// 制造域格式化：数量、工时、比例与日期统一口径，表格数字使用等宽字体
const INTEGER = new Intl.NumberFormat('zh-CN', { maximumFractionDigits: 0 })
const DECIMAL = new Intl.NumberFormat('zh-CN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2
})

export function integer(value) {
  const number = Number(value)
  return Number.isFinite(number) ? INTEGER.format(number) : '—'
}

export function decimal(value, digits = 2) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '—'
  }
  return Number(number.toFixed(digits)).toLocaleString('zh-CN', {
    minimumFractionDigits: 0,
    maximumFractionDigits: digits
  })
}

export function money(value) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '—'
  }
  return `¥${DECIMAL.format(number)}`
}

/** 比率（0-1 主体，允许超载 >1）转百分比，如 0.925 → 92.5%、1.06 → 106.0% */
export function percent(value, digits = 1) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '—'
  }
  return `${(number * 100).toFixed(digits)}%`
}

/** 已是百分点口径的数值，如损耗率 0.8 → 0.8%、成品率 98.5 → 98.5% */
export function percentPoint(value, digits = 1) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '—'
  }
  return `${number.toFixed(digits)}%`
}

export function hours(value) {
  const number = Number(value)
  return Number.isFinite(number) ? `${decimal(number, 1)}h` : '—'
}

export function dateText(value) {
  return value ? String(value).slice(0, 10) : '—'
}

export function shortDate(value) {
  const text = dateText(value)
  return text === '—' ? text : text.slice(5)
}

export function timeText(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}

export function today(now = new Date()) {
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
}

export function addDays(value, days) {
  const date = value ? new Date(`${String(value).slice(0, 10)}T00:00:00`) : new Date()
  date.setDate(date.getDate() + days)
  return today(date)
}

export function daysBetween(start, end) {
  if (!start || !end) {
    return 0
  }
  return Math.round((new Date(`${String(end).slice(0, 10)}T00:00:00`)
    - new Date(`${String(start).slice(0, 10)}T00:00:00`)) / 86400000)
}

export function daySpan(start, end) {
  return Math.max(1, daysBetween(start, end) + 1)
}

export function weekdayLabel(value) {
  const date = new Date(`${String(value).slice(0, 10)}T00:00:00`)
  return ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][date.getDay()]
}

export function isWeekend(value) {
  const day = new Date(`${String(value).slice(0, 10)}T00:00:00`).getDay()
  return day === 0 || day === 6
}

/** 生成含首尾的日期序列，供 APS 甘特表头使用 */
export function dateRange(start, end) {
  const total = daySpan(start, end)
  return Array.from({ length: total }, (_, index) => addDays(start, index))
}

export function round(value, digits = 2) {
  const factor = 10 ** digits
  return Math.round((Number(value) || 0) * factor) / factor
}
