// 协同办公日期与文案格式化：全部按浏览器本地时区解析无时区 ISO 文本
const WEEKDAYS = ['周日', '周一', '周二', '周三', '周四', '周五', '周六']

function pad(value) {
  return String(value).padStart(2, '0')
}

export function todayISO() {
  const now = new Date()
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
}

export function addDays(dateStr, days) {
  const date = new Date(`${dateStr}T00:00:00`)
  date.setDate(date.getDate() + days)
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

export function weekdayOf(dateStr) {
  const date = new Date(`${dateStr}T00:00:00`)
  return WEEKDAYS[date.getDay()]
}

export function weekdayLabel(dateStr) {
  return WEEKDAYS[new Date(`${dateStr}T00:00:00`).getDay()]
}

export function isoAt(dateStr, time) {
  return `${dateStr}T${time}:00`
}

export function fmtDate(iso) {
  if (!iso) {
    return ''
  }
  return String(iso).slice(5, 10)
}

export function fmtFullDate(iso) {
  if (!iso) {
    return ''
  }
  return String(iso).slice(0, 10)
}

export function fmtTime(iso) {
  if (!iso) {
    return ''
  }
  return String(iso).slice(11, 16)
}

export function fmtDateTime(iso) {
  if (!iso) {
    return ''
  }
  return `${fmtDate(iso)} ${fmtTime(iso)}`
}

export function fmtRange(startAt, endAt) {
  return `${fmtTime(startAt)}–${fmtTime(endAt)}`
}

export function monthLabel(year, month) {
  return `${year}年${month}月`
}

// 以周一为起始的周区间
export function weekDates(anchor) {
  const date = new Date(`${anchor}T00:00:00`)
  const day = date.getDay() === 0 ? 7 : date.getDay()
  const monday = addDays(anchor, 1 - day)
  return Array.from({ length: 7 }, (_, index) => addDays(monday, index))
}

// 月历网格：返回 6 行 × 7 列，保留上下月补位
export function monthMatrix(year, month) {
  const first = `${year}-${pad(month)}-01`
  const firstDate = new Date(`${first}T00:00:00`)
  const offset = firstDate.getDay() === 0 ? 6 : firstDate.getDay() - 1
  const start = addDays(first, -offset)
  return Array.from({ length: 6 }, (_, row) =>
    Array.from({ length: 7 }, (_, col) => {
      const date = addDays(start, row * 7 + col)
      return {
        date,
        day: Number(date.slice(8, 10)),
        inMonth: date.slice(0, 7) === `${year}-${pad(month)}`,
        isToday: date === todayISO()
      }
    })
  )
}

export function relativeDay(dateStr) {
  const today = todayISO()
  if (dateStr === today) {
    return '今天'
  }
  if (dateStr === addDays(today, 1)) {
    return '明天'
  }
  if (dateStr === addDays(today, -1)) {
    return '昨天'
  }
  return weekdayLabel(dateStr)
}

export function relativeTime(iso) {
  if (!iso) {
    return ''
  }
  const target = new Date(String(iso).replace(' ', 'T')).getTime()
  const diff = Date.now() - target
  if (Number.isNaN(target)) {
    return fmtDateTime(iso)
  }
  if (diff < 0) {
    return fmtDateTime(iso)
  }
  const minutes = Math.floor(diff / 60000)
  if (minutes < 1) {
    return '刚刚'
  }
  if (minutes < 60) {
    return `${minutes} 分钟前`
  }
  const hours = Math.floor(minutes / 60)
  if (hours < 24) {
    return `${hours} 小时前`
  }
  const days = Math.floor(hours / 24)
  if (days < 7) {
    return `${days} 天前`
  }
  return fmtDateTime(iso)
}

export function dueLabel(iso) {
  if (!iso) {
    return '未设置'
  }
  const date = String(iso).slice(0, 10)
  const time = fmtTime(iso)
  return `${relativeDay(date)} ${time}`
}

export function isOverdue(iso) {
  if (!iso) {
    return false
  }
  return new Date(String(iso).replace(' ', 'T')).getTime() < Date.now()
}

export function fileSize(bytes) {
  const value = Number(bytes) || 0
  if (value >= 1024 * 1024) {
    return `${(value / 1024 / 1024).toFixed(1)} MB`
  }
  if (value >= 1024) {
    return `${Math.round(value / 1024)} KB`
  }
  return `${value} B`
}

export function initials(name = '') {
  const text = String(name).trim()
  return text.length > 2 ? text.slice(-2) : text
}

export function dateLabelOf(iso) {
  return `${fmtFullDate(iso)} ${weekdayLabel(fmtFullDate(iso))}`
}
