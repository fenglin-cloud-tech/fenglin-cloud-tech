// 项目域金额、日期、工时与百分比格式化：与财务口径一致，金额两位小数 + 千分位
const CURRENCY = new Intl.NumberFormat('zh-CN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2
})

const INTEGER = new Intl.NumberFormat('zh-CN', {
  minimumFractionDigits: 0,
  maximumFractionDigits: 0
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

/** 比例既支持 0-1 小数也支持 0-100 整数，统一按 0-1 主体渲染 */
export function percent(value, digits = 0) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '—'
  }
  const ratio = number > 1 ? number / 100 : number
  return `${(ratio * 100).toFixed(digits)}%`
}

export function hours(value) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '—'
  }
  return `${Number.isInteger(number) ? number : number.toFixed(1)}h`
}

export function dateText(value) {
  if (!value) {
    return '—'
  }
  return String(value).slice(0, 10)
}

export function shortDate(value) {
  if (!value) {
    return '—'
  }
  const text = String(value).slice(0, 10)
  return text.slice(5)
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

/** 周一作为一周起点，返回 YYYY-MM-DD */
export function weekStartOf(value = today()) {
  const date = new Date(`${String(value).slice(0, 10)}T00:00:00`)
  const weekday = date.getDay() || 7
  date.setDate(date.getDate() - (weekday - 1))
  return today(date)
}

export const WEEKDAY_LABELS = ['周一', '周二', '周三', '周四', '周五', '周六', '周日']

/** 周视图 7 天，含周六周日 */
export function weekDays(weekStart) {
  const start = weekStartOf(weekStart)
  return WEEKDAY_LABELS.map((label, index) => {
    const date = addDays(start, index)
    return { label, date, day: date.slice(8) }
  })
}

export function weekLabel(weekStart) {
  const start = weekStartOf(weekStart)
  return `${start} ~ ${addDays(start, 6)}`
}

export function monthOf(value = today()) {
  return String(value).slice(0, 7)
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

/** 进度：兼容 0-1 与 0-100 */
export function progressPercent(value) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return 0
  }
  const ratio = number > 1 ? number / 100 : number
  return Math.max(0, Math.min(100, Math.round(ratio * 100)))
}

/** 两个日期之间的天数（含首尾），用于甘特条宽度 */
export function daySpan(start, end) {
  if (!start || !end) {
    return 1
  }
  const diff = (new Date(`${String(end).slice(0, 10)}T00:00:00`)
    - new Date(`${String(start).slice(0, 10)}T00:00:00`)) / 86400000
  return Math.max(1, Math.round(diff) + 1)
}

export function daysBetween(start, end) {
  if (!start || !end) {
    return 0
  }
  return Math.round((new Date(`${String(end).slice(0, 10)}T00:00:00`)
    - new Date(`${String(start).slice(0, 10)}T00:00:00`)) / 86400000)
}
