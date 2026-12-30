// 考勤日期与展示工具：月历构建、月份切换、时长格式化

export function pad2(value) {
  return String(value).padStart(2, '0')
}

export function dateKey(date = new Date()) {
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}`
}

export function todayKey() {
  return dateKey(new Date())
}

export function monthKey(date = new Date()) {
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}`
}

export function monthLabel(month) {
  if (!month) {
    return ''
  }
  const [year, value] = month.split('-')
  return `${year} 年 ${Number(value)} 月`
}

export function shiftMonth(month, delta) {
  const [year, value] = month.split('-').map(Number)
  const date = new Date(year, value - 1 + delta, 1)
  return monthKey(date)
}

export const WEEKDAY_LABELS = ['一', '二', '三', '四', '五', '六', '日']

export function weekdayLabel(dateStr) {
  const date = new Date(`${dateStr}T00:00:00`)
  if (Number.isNaN(date.getTime())) {
    return ''
  }
  const index = (date.getDay() + 6) % 7
  return `周${WEEKDAY_LABELS[index]}`
}

/**
 * 月历网格：周一为首列，前后补空单元格，按周返回二维数组
 */
export function buildCalendarWeeks(days = [], month = '') {
  if (!month || !days.length) {
    return []
  }
  const first = new Date(`${month}-01T00:00:00`)
  const offset = (first.getDay() + 6) % 7
  const cells = []
  for (let i = 0; i < offset; i += 1) {
    cells.push(null)
  }
  days.forEach(day => cells.push(day))
  while (cells.length % 7 !== 0) {
    cells.push(null)
  }
  const weeks = []
  for (let i = 0; i < cells.length; i += 7) {
    weeks.push(cells.slice(i, i + 7))
  }
  return weeks
}

export function formatMinutes(minutes) {
  const value = Math.max(0, Number(minutes) || 0)
  const hours = Math.floor(value / 60)
  const rest = value % 60
  if (!hours) {
    return `${rest} 分钟`
  }
  return rest ? `${hours} 小时 ${rest} 分钟` : `${hours} 小时`
}

export function formatHours(hours) {
  const value = Number(hours)
  if (!Number.isFinite(value) || value === 0) {
    return '0 小时'
  }
  return `${value} 小时`
}

export function percentText(value) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '—'
  }
  return `${number.toFixed(1)}%`
}
