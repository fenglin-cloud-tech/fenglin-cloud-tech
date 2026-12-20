// 格式化工具：金额按万 / 亿压缩，保持数据看板的可读性与等宽数字对齐
export function toNumber(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

export function formatNumber(value, digits = 0) {
  return toNumber(value).toLocaleString('zh-CN', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits
  })
}

export function formatCompact(value, digits = 2) {
  const number = toNumber(value)
  const abs = Math.abs(number)
  if (abs >= 100000000) {
    return `${(number / 100000000).toFixed(digits)} 亿`
  }
  if (abs >= 10000) {
    return `${(number / 10000).toFixed(abs >= 1000000 ? 1 : 2)} 万`
  }
  return formatNumber(number, abs >= 100 ? 0 : digits)
}

export function formatCurrency(value, { compact = true, symbol = '¥' } = {}) {
  const number = toNumber(value)
  const sign = number < 0 ? '-' : ''
  if (compact) {
    return `${sign}${symbol}${formatCompact(Math.abs(number))}`
  }
  return `${sign}${symbol}${formatNumber(Math.abs(number), 2)}`
}

export function formatPercent(value, digits = 1) {
  return `${toNumber(value).toFixed(digits)}%`
}

export function formatMetricValue(value, format = 'number') {
  if (format === 'currency') {
    return formatCurrency(value)
  }
  if (format === 'percent') {
    return formatPercent(value)
  }
  if (format === 'number') {
    return formatCompact(value)
  }
  return String(value ?? '')
}

export function formatDelta(value, digits = 1) {
  const number = toNumber(value)
  const sign = number > 0 ? '+' : ''
  return `${sign}${number.toFixed(digits)}%`
}

export function formatDateTime(value) {
  if (!value) {
    return '—'
  }
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return String(value)
  }
  const pad = item => String(item).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

export function formatDate(value) {
  const text = formatDateTime(value)
  return text === '—' ? text : text.slice(0, 10)
}

export function formatRelative(value) {
  if (!value) {
    return '—'
  }
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return String(value)
  }
  const diff = Date.now() - date.getTime()
  const minute = 60 * 1000
  const hour = 60 * minute
  const day = 24 * hour
  if (diff < minute) {
    return '刚刚'
  }
  if (diff < hour) {
    return `${Math.floor(diff / minute)} 分钟前`
  }
  if (diff < day) {
    return `${Math.floor(diff / hour)} 小时前`
  }
  if (diff < day * 7) {
    return `${Math.floor(diff / day)} 天前`
  }
  return formatDate(value)
}

export function today() {
  const date = new Date()
  const pad = item => String(item).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

export function csvEscape(value) {
  if (value === null || value === undefined) {
    return ''
  }
  const text = String(value)
  if (/[",\n]/.test(text)) {
    return `"${text.replace(/"/g, '""')}"`
  }
  return text
}

export function toCsv(columns = [], rows = []) {
  const header = columns.map(column => csvEscape(column.label || column.key)).join(',')
  const lines = rows.map(row => columns.map(column => csvEscape(row[column.key])).join(','))
  return [header, ...lines].join('\n')
}

export function downloadTextFile(filename, content, mime = 'text/csv;charset=utf-8') {
  if (typeof document === 'undefined') {
    return
  }
  const blob = new Blob([`\uFEFF${content}`], { type: mime })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.style.display = 'none'
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}

export function clamp(value, min, max) {
  return Math.min(max, Math.max(min, value))
}
