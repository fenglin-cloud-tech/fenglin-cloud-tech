// 真实接口与演示数据共用的出参规范化工具
// 后端 oac.yaml 由后端维护；档案与知识库接口尚未发布时，本层按 REST 约定集中适配

export function listOf(value) {
  return Array.isArray(value) ? value : []
}

export function localIso(value) {
  if (!value) {
    return ''
  }
  const date = new Date(String(value).replace(' ', 'T'))
  if (Number.isNaN(date.getTime())) {
    return String(value)
  }
  const pad = item => String(item).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
    + `T${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

export function dateOnly(value) {
  return value ? String(localIso(value)).slice(0, 10) : ''
}

export function toParagraphs(text) {
  if (Array.isArray(text)) {
    return text.map(item => String(item).trim()).filter(Boolean)
  }
  return String(text || '')
    .split(/\r?\n/)
    .map(line => line.trim())
    .filter(Boolean)
}

export function daysUntil(dateStr) {
  if (!dateStr) {
    return null
  }
  const target = new Date(`${String(dateStr).slice(0, 10)}T00:00:00`).getTime()
  if (Number.isNaN(target)) {
    return null
  }
  const now = new Date()
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime()
  return Math.round((target - today) / 86400000)
}

export function retentionStatusOf(days) {
  if (days === null) {
    return 'NORMAL'
  }
  if (days < 0) {
    return 'EXPIRED'
  }
  return days <= 30 ? 'DUE_SOON' : 'NORMAL'
}
