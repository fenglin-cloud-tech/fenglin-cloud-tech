// 账龄区间计算：应收 / 应付共用，按业务日期与到期日归集未结金额
export const AGING_BUCKETS = [
  { key: 'CURRENT', label: '未到期' },
  { key: 'D1_30', label: '逾期 1-30 天' },
  { key: 'D31_60', label: '逾期 31-60 天' },
  { key: 'D61_90', label: '逾期 61-90 天' },
  { key: 'D90_PLUS', label: '逾期 90 天以上' }
]

function toDate(value) {
  const date = new Date(`${value || ''}T00:00:00`)
  return Number.isNaN(date.getTime()) ? null : date
}

export function dayDiff(from, to) {
  const start = toDate(from)
  const end = toDate(to)
  if (!start || !end) {
    return 0
  }
  return Math.round((end - start) / 86400000)
}

export function agingBucket(dueDate, asOfDate) {
  const overdueDays = dayDiff(dueDate, asOfDate)
  if (overdueDays <= 0) {
    return 'CURRENT'
  }
  if (overdueDays <= 30) {
    return 'D1_30'
  }
  if (overdueDays <= 60) {
    return 'D31_60'
  }
  if (overdueDays <= 90) {
    return 'D61_90'
  }
  return 'D90_PLUS'
}

/** 把单据按到期日归入账龄桶，返回每个桶的金额、笔数与占比 */
export function buildAging(invoices = [], asOfDate) {
  const buckets = AGING_BUCKETS.map(item => ({ ...item, amount: 0, count: 0, ratio: 0 }))
  const map = new Map(buckets.map(item => [item.key, item]))
  invoices.forEach(invoice => {
    const outstanding = Number(invoice.outstanding) || 0
    if (outstanding <= 0) {
      return
    }
    const bucket = map.get(agingBucket(invoice.dueDate, asOfDate))
    if (bucket) {
      bucket.amount = Math.round((bucket.amount + outstanding) * 100) / 100
      bucket.count += 1
    }
  })
  const total = buckets.reduce((sum, item) => sum + item.amount, 0)
  buckets.forEach(item => {
    item.ratio = total > 0 ? Math.round((item.amount / total) * 1000) / 10 : 0
  })
  return { total, buckets }
}
