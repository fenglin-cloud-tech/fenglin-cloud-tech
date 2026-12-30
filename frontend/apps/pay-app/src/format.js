// 金额、数字与日期格式化：薪酬场景统一两位小数与千分位，数字使用等宽字形
export function num(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

export function currency(value, { sign = false } = {}) {
  const number = num(value)
  const text = number.toLocaleString('zh-CN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  })
  return `${sign && number > 0 ? '+' : ''}¥${text}`
}

export function amount(value) {
  return num(value).toLocaleString('zh-CN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  })
}

export function integer(value) {
  return num(value).toLocaleString('zh-CN', { maximumFractionDigits: 0 })
}

export function percent(value, digits = 1) {
  return `${(num(value) * 100).toFixed(digits)}%`
}

export function rate(value) {
  return `${(num(value) * 100).toFixed(num(value) * 100 % 1 === 0 ? 0 : 1)}%`
}

export function monthLabel(period) {
  const text = String(period || '')
  const match = text.match(/^(\d{4})-(\d{1,2})$/)
  if (!match) {
    return text || '—'
  }
  return `${match[1]}年${Number(match[2])}月`
}

export function shortMonth(period) {
  const text = String(period || '')
  const match = text.match(/^(\d{4})-(\d{1,2})$/)
  if (!match) {
    return text || '—'
  }
  return `${match[1].slice(2)}.${String(match[2]).padStart(2, '0')}`
}

export function monthOf(period) {
  const match = String(period || '').match(/^(\d{4})-(\d{1,2})$/)
  return match ? Number(match[2]) : 0
}

export function today() {
  const now = new Date()
  const pad = value => String(value).padStart(2, '0')
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
}

export function dateTime(value) {
  const text = String(value || '')
  if (!text) {
    return '—'
  }
  return text.replace('T', ' ').replace(/\.\d+Z?$/, '').replace(/Z$/, '')
}

export function maskAccount(value) {
  const text = String(value || '').replace(/\s/g, '')
  if (!text) {
    return '—'
  }
  if (text.includes('*')) {
    return text
  }
  return text.length <= 8 ? text : `${text.slice(0, 4)}****${text.slice(-4)}`
}

export function pctWidth(value) {
  const number = num(value)
  return `${Math.max(0, Math.min(100, number * 100)).toFixed(1)}%`
}
