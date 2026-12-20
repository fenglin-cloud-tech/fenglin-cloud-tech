const MONEY_FORMATTER = new Intl.NumberFormat('zh-CN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2
})

const QUANTITY_FORMATTER = new Intl.NumberFormat('zh-CN', {
  maximumFractionDigits: 2
})

export function formatMoney(value, currency = 'CNY') {
  if (value === null || value === undefined || value === '') {
    return '—'
  }
  const amount = Number(value)
  if (Number.isNaN(amount)) {
    return '—'
  }
  const symbol = currency === 'CNY' ? '¥' : `${currency} `
  return `${symbol}${MONEY_FORMATTER.format(amount)}`
}

export function formatMoneyFull(value, currency = 'CNY') {
  if (value === null || value === undefined || value === '') {
    return '—'
  }
  const amount = Number(value)
  if (Number.isNaN(amount)) {
    return '—'
  }
  const symbol = currency === 'CNY' ? '¥' : `${currency} `
  return `${symbol}${amount.toFixed(4)}`
}

export function formatQuantity(value) {
  if (value === null || value === undefined || value === '') {
    return '—'
  }
  const quantity = Number(value)
  return Number.isNaN(quantity) ? '—' : QUANTITY_FORMATTER.format(quantity)
}

export function formatDate(iso) {
  if (!iso) {
    return '—'
  }
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) {
    return '—'
  }
  return new Intl.DateTimeFormat('zh-CN', {
    timeZone: 'Asia/Shanghai',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit'
  })
    .format(date)
    .replace(/\//g, '-')
}

export function formatDateTime(iso) {
  if (!iso) {
    return '—'
  }
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) {
    return '—'
  }
  const text = new Intl.DateTimeFormat('zh-CN', {
    timeZone: 'Asia/Shanghai',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false
  }).format(date)
  return text.replace(/\//g, '-').replace(',', '')
}

export function formatPercent(part, total) {
  const numerator = Number(part)
  const denominator = Number(total)
  if (!denominator || Number.isNaN(numerator) || Number.isNaN(denominator)) {
    return 0
  }
  return Math.max(0, Math.min(100, Math.round((numerator / denominator) * 100)))
}

export function daysUntil(iso) {
  if (!iso) {
    return null
  }
  const target = new Date(iso).getTime()
  if (Number.isNaN(target)) {
    return null
  }
  return Math.ceil((target - Date.now()) / (24 * 60 * 60 * 1000))
}
