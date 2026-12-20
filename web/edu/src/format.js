// 展示层格式化：金额、日期、学期编码与业务口径
// 学期编码遵循契约 {yyyy}-{yyyy}-{1|2}，不在组件中写死具体学年。

export function money(value, digits = 4) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '—'
  }
  return number.toLocaleString('zh-CN', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits
  })
}

export function moneyShort(value) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '—'
  }
  if (Math.abs(number) >= 10000) {
    return `${(number / 10000).toFixed(2)} 万`
  }
  return money(number, 2)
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

export function dateTimeText(value) {
  if (!value) {
    return '—'
  }
  return String(value).replace('T', ' ').slice(0, 16)
}

export function todayText(date = new Date()) {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

export function nowText(date = new Date()) {
  const hours = String(date.getHours()).padStart(2, '0')
  const minutes = String(date.getMinutes()).padStart(2, '0')
  const seconds = String(date.getSeconds()).padStart(2, '0')
  return `${todayText(date)}T${hours}:${minutes}:${seconds}`
}

/** 按自然月推导当前学年学期：9-1 月为第 1 学期，2-8 月为第 2 学期 */
export function termOfDate(date = new Date()) {
  const year = date.getFullYear()
  const month = date.getMonth() + 1
  if (month >= 9) {
    return `${year}-${year + 1}-1`
  }
  if (month === 1) {
    return `${year - 1}-${year}-1`
  }
  return `${year - 1}-${year}-2`
}

export function schoolYearOfTerm(term) {
  const text = String(term || '')
  const match = text.match(/^(\d{4})-(\d{4})-[12]$/)
  return match ? `${match[1]}-${match[2]}` : ''
}

export function termIndex(term) {
  const match = String(term || '').match(/^(\d{4})-(\d{4})-([12])$/)
  if (!match) {
    return null
  }
  return Number(match[1]) * 2 + (Number(match[3]) - 1)
}

export function termFromIndex(index) {
  const startYear = Math.floor(index / 2)
  const half = (index % 2) + 1
  return `${startYear}-${startYear + 1}-${half}`
}

/** 以当前学期为锚点生成前后学期，数量可配置，不预置具体年份 */
export function termRange(anchor = termOfDate(), before = 3, after = 2) {
  const index = termIndex(anchor)
  if (index === null) {
    return [anchor]
  }
  const result = []
  for (let offset = -before; offset <= after; offset += 1) {
    result.push(termFromIndex(index + offset))
  }
  return result
}

export function termLabel(term) {
  const match = String(term || '').match(/^(\d{4})-(\d{4})-([12])$/)
  if (!match) {
    return term || '—'
  }
  return `${match[1]}-${match[2]} 学年 第 ${match[3]} 学期`
}

export function termShortLabel(term) {
  const match = String(term || '').match(/^(\d{4})-(\d{4})-([12])$/)
  if (!match) {
    return term || '—'
  }
  return `${match[1]}-${match[3]} 学期`
}

/** 年级取入学年份，允许由学生数据的 enrollmentDate 推导 */
export function gradeOfEnrollment(enrollmentDate) {
  const text = String(enrollmentDate || '')
  return /^\d{4}/.test(text) ? text.slice(0, 4) : ''
}

export function weekdayText(weekday) {
  return ['周一', '周二', '周三', '周四', '周五', '周六', '周日'][Number(weekday) - 1] || '—'
}

export function periodText(start, end) {
  if (!start) {
    return '—'
  }
  return end && end !== start ? `${start}-${end} 节` : `${start} 节`
}

export function weekText(weekPattern, weekStart, weekEnd) {
  const pattern = { ALL: '全周', ODD: '单周', EVEN: '双周', CUSTOM: '自定义' }[weekPattern] || weekPattern
  const range = weekStart && weekEnd ? `${weekStart}-${weekEnd} 周` : '—'
  return `${range} · ${pattern}`
}

export function naturalCompare(a, b) {
  return String(a || '').localeCompare(String(b || ''), 'zh-CN', { numeric: true })
}
