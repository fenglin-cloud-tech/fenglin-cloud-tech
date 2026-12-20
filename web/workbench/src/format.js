const DATE_TIME = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  hour12: false
})

const TIME_ONLY = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai',
  hour: '2-digit',
  minute: '2-digit',
  hour12: false
})

export function formatDateTime(iso) {
  if (!iso) {
    return '—'
  }
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) {
    return '—'
  }
  return DATE_TIME.format(date).replace(/\//g, '-')
}

export function formatRelative(iso) {
  if (!iso) {
    return '—'
  }
  const time = new Date(iso).getTime()
  if (Number.isNaN(time)) {
    return '—'
  }
  const diff = Date.now() - time
  if (diff < 0) {
    return formatDateTime(iso)
  }
  const minute = 60 * 1000
  if (diff < minute) {
    return '刚刚'
  }
  if (diff < 60 * minute) {
    return `${Math.floor(diff / minute)} 分钟前`
  }
  if (diff < 24 * 60 * minute) {
    return `${Math.floor(diff / (60 * minute))} 小时前`
  }
  if (diff < 8 * 24 * 60 * minute) {
    return `${Math.floor(diff / (24 * 60 * minute))} 天前`
  }
  return formatDateTime(iso)
}

export function formatAmount(amount, currency = 'CNY') {
  if (amount === null || amount === undefined) {
    return '—'
  }
  const symbol = currency === 'CNY' ? '¥' : `${currency} `
  return `${symbol}${Number(amount).toLocaleString('zh-CN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  })}`
}

export function formatTime(iso) {
  if (!iso) {
    return '—'
  }
  const date = new Date(iso)
  return Number.isNaN(date.getTime()) ? '—' : TIME_ONLY.format(date)
}
