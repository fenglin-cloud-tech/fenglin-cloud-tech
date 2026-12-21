// 金额、重量、里程、日期与百分比格式化：控制塔统一 tabular 数字口径
const MONEY = new Intl.NumberFormat('zh-CN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2
})

const AMOUNT4 = new Intl.NumberFormat('zh-CN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 4
})

const NUMBER = new Intl.NumberFormat('zh-CN', {
  minimumFractionDigits: 0,
  maximumFractionDigits: 2
})

function numeric(value) {
  if (value === null || value === undefined || value === '') {
    return null
  }
  const number = Number(value)
  return Number.isFinite(number) ? number : null
}

export function currency(value) {
  const number = numeric(value)
  return number === null ? '—' : `¥${MONEY.format(number)}`
}

export function amount(value) {
  const number = numeric(value)
  return number === null ? '—' : MONEY.format(number)
}

export function amount4(value) {
  const number = numeric(value)
  return number === null ? '—' : AMOUNT4.format(number)
}

export function quantity(value) {
  const number = numeric(value)
  return number === null ? '—' : NUMBER.format(number)
}

export function weight(value) {
  const number = numeric(value)
  return number === null ? '—' : `${NUMBER.format(number)} kg`
}

export function volume(value) {
  const number = numeric(value)
  return number === null ? '—' : `${NUMBER.format(number)} m³`
}

export function km(value) {
  const number = numeric(value)
  return number === null ? '—' : `${NUMBER.format(number)} km`
}

export function percent(value, digits = 1, ratio = true) {
  const number = numeric(value)
  if (number === null) {
    return '—'
  }
  return `${(ratio ? number * 100 : number).toFixed(digits)}%`
}

export function dateText(value) {
  if (!value) {
    return '—'
  }
  return String(value).slice(0, 10)
}

/**
 * 详情/列表展示时间：后端统一返回 UTC ISO（如 2026-12-22T01:00:00Z），
 * 展示时按浏览器本地时区还原，避免「本地 08:00 显示成 00:00」（DEF-07）。
 * 仅日期（2026-12-22）或无法解析的值按原样降级展示。
 */
export function timeText(value) {
  if (!value) {
    return '—'
  }
  const raw = String(value)
  if (!raw.includes('T') && !raw.includes(' ') && !raw.includes(':')) {
    return raw.slice(0, 10)
  }
  const date = new Date(raw.includes('T') ? raw : raw.replace(' ', 'T'))
  if (Number.isNaN(date.getTime())) {
    return raw.replace('T', ' ').slice(0, 16)
  }
  return `${today(date)} ${pad2(date.getHours())}:${pad2(date.getMinutes())}`
}

/** UTC ISO → 本地时区 HH:mm，用于班次下拉等紧凑展示（DEF-09，与详情口径一致） */
export function timeOfDay(value) {
  const text = timeText(value)
  return text.includes(' ') ? text.slice(11) : text
}

/** UTC ISO → datetime-local 输入值（本地时区），用于详情回填后可编辑 */
export function toLocalInput(value) {
  if (!value) {
    return ''
  }
  const date = new Date(String(value).includes('T') ? String(value) : String(value).replace(' ', 'T'))
  if (Number.isNaN(date.getTime())) {
    return ''
  }
  return `${today(date)}T${pad2(date.getHours())}:${pad2(date.getMinutes())}`
}

function pad2(value) {
  return String(value).padStart(2, '0')
}

export function clockText(value = new Date()) {
  const date = value instanceof Date ? value : new Date(value)
  return `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}:${String(date.getSeconds()).padStart(2, '0')}`
}

export function today(now = new Date()) {
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
}

export function nowText(now = new Date()) {
  return `${today(now)}T${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}:${String(now.getSeconds()).padStart(2, '0')}`
}

/**
 * datetime-local 取到的是无时区的本地时间；契约要求带时区的 UTC ISO（如 2026-12-22T01:00:00Z）。
 * 这里按浏览器本地时区解析后转 UTC，避免直接把「2026-12-22T09:00:00」当作 UTC 提交。
 */
export function toUtcIso(localValue) {
  if (!localValue) {
    return null
  }
  const date = new Date(localValue)
  if (Number.isNaN(date.getTime())) {
    return null
  }
  return date.toISOString().replace(/\.\d{3}Z$/, 'Z')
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

export function round6(value) {
  return Math.round((Number(value) || 0) * 1000000) / 1000000
}

export function pageSizeText(total, page, size) {
  if (!total) {
    return '共 0 条'
  }
  const start = (page - 1) * size + 1
  const end = Math.min(total, page * size)
  return `第 ${start}-${end} 条 / 共 ${total} 条`
}

export function durationText(minutes) {
  const number = Number(minutes)
  if (!Number.isFinite(number) || number <= 0) {
    return '—'
  }
  const hours = Math.floor(number / 60)
  const rest = Math.round(number % 60)
  return hours ? `${hours}h ${rest}m` : `${rest}m`
}

/** 预警剩余时效：负数表示已超时 */
export function slaText(deadline, now = new Date()) {
  if (!deadline) {
    return { text: '—', tone: 'muted', minutes: null }
  }
  const time = new Date(String(deadline).replace(' ', 'T')).getTime()
  if (!Number.isFinite(time)) {
    return { text: '—', tone: 'muted', minutes: null }
  }
  const minutes = Math.round((time - now.getTime()) / 60000)
  if (minutes < 0) {
    return { text: `超时 ${durationText(Math.abs(minutes))}`, tone: 'danger', minutes }
  }
  if (minutes <= 120) {
    return { text: `剩 ${durationText(minutes)}`, tone: 'warn', minutes }
  }
  return { text: `剩 ${durationText(minutes)}`, tone: 'ok', minutes }
}
