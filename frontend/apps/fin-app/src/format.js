// 财务金额与期间格式化：全应用统一两位小数、千分位与等宽数字排版
const AMOUNT_FORMATTER = new Intl.NumberFormat('zh-CN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2
})

export function money(value) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '0.00'
  }
  return AMOUNT_FORMATTER.format(number)
}

/** 金额为零时显示占位符，避免表格里满是 0.00 干扰阅读 */
export function amountCell(value) {
  const number = Number(value)
  if (!Number.isFinite(number) || number === 0) {
    return '—'
  }
  return money(number)
}

export function signedMoney(value) {
  const number = Number(value)
  if (!Number.isFinite(number) || number === 0) {
    return '0.00'
  }
  return `${number > 0 ? '' : '-'}${money(Math.abs(number))}`
}

export function toNumber(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

/** 2026-12 → 2026年12月 */
export function periodLabel(period) {
  if (!period) {
    return '—'
  }
  const match = String(period).match(/^(\d{4})-(\d{1,2})$/)
  if (!match) {
    return String(period)
  }
  return `${match[1]}年${Number(match[2])}月`
}

export function currentPeriod() {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
}

/** 附件大小与数量展示，编辑器里仅保存元数据占位 */
export function fileSizeText(size) {
  const value = Number(size) || 0
  if (value < 1024) {
    return `${value} B`
  }
  if (value < 1024 * 1024) {
    return `${(value / 1024).toFixed(1)} KB`
  }
  return `${(value / 1024 / 1024).toFixed(1)} MB`
}

function csvCell(value) {
  const text = value === null || value === undefined ? '' : String(value)
  if (/[",\n]/.test(text)) {
    return `"${text.replace(/"/g, '""')}"`
  }
  return text
}

export function toCsv(rows = []) {
  return rows.map(row => row.map(csvCell).join(',')).join('\n')
}

/** 前端导出 CSV：带 BOM，Excel 打开中文不乱码 */
export function downloadCsv(filename, rows) {
  if (typeof document === 'undefined') {
    return false
  }
  const content = `\uFEFF${toCsv(rows)}`
  const blob = new Blob([content], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.style.display = 'none'
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
  return true
}
