// 服务 SLA 计算：响应 / 解决时限、剩余时间、升级提示与达标判定
// 仅依赖工单自身时间字段，mock 与真实接口共用同一口径

const MINUTE = 60 * 1000

export const SLA_RISK_RATIO = 0.2
export const SLA_RISK_MINUTES = 60

export function toTimestamp(value) {
  if (value instanceof Date) {
    return Number.isFinite(value.getTime()) ? value.getTime() : 0
  }
  if (typeof value === 'number') {
    return Number.isFinite(value) && value > 0 ? value : 0
  }
  if (!value) {
    return 0
  }
  const text = String(value).replace(' ', 'T')
  const time = new Date(text).getTime()
  return Number.isFinite(time) ? time : 0
}

/** 剩余分钟数：正数为剩余，负数为超时 */
export function remainingMinutes(dueAt, now = Date.now()) {
  const due = toTimestamp(dueAt)
  if (!due) {
    return null
  }
  return Math.round((due - toTimestamp(now)) / MINUTE)
}

/** 倒计时文案：3 小时 20 分 / 已超时 45 分 */
export function countdownText(minutes) {
  if (minutes === null || minutes === undefined || !Number.isFinite(Number(minutes))) {
    return '—'
  }
  const value = Math.round(Number(minutes))
  const prefix = value < 0 ? '已超时 ' : ''
  const abs = Math.abs(value)
  const days = Math.floor(abs / 1440)
  const hours = Math.floor((abs % 1440) / 60)
  const mins = abs % 60
  const parts = []
  if (days) {
    parts.push(`${days} 天`)
  }
  if (hours) {
    parts.push(`${hours} 小时`)
  }
  if (!days && mins) {
    parts.push(`${mins} 分`)
  }
  if (!parts.length) {
    return `${prefix}0 分`
  }
  return `${prefix}${parts.join(' ')}`
}

/**
 * 工单 SLA 快照
 * state：ON_TRACK 正常 / AT_RISK 即将超时 / BREACHED 已超时 / MET 已达标 / PAUSED 暂停
 */
export function slaSnapshot(request = {}, now = Date.now()) {
  const current = toTimestamp(now) || Date.now()
  const reported = toTimestamp(request.reportedAt)
  const responseDue = toTimestamp(request.responseDueAt)
    || (reported + Number(request.responseMinutes || 0) * MINUTE)
  const resolveDue = toTimestamp(request.resolveDueAt)
    || (reported + Number(request.resolveMinutes || 0) * MINUTE)
  const respondedAt = toTimestamp(request.respondedAt)
  const resolvedAt = toTimestamp(request.resolvedAt) || toTimestamp(request.closedAt)

  const total = Math.max(resolveDue - reported, MINUTE)
  const status = String(request.status || 'PENDING').toUpperCase()

  if (request.slaPaused || status === 'CANCELLED') {
    return {
      state: 'PAUSED',
      remainingMinutes: remainingMinutes(resolveDue, current),
      responseRemainingMinutes: remainingMinutes(responseDue, current),
      responseOverdue: false,
      resolveDueAt: resolveDue,
      responseDueAt: responseDue,
      overdue: false,
      escalate: false,
      hint: status === 'CANCELLED' ? '工单已取消，SLA 计时终止' : 'SLA 计时已暂停'
    }
  }

  if (resolvedAt) {
    const met = resolvedAt <= resolveDue
    return {
      state: met ? 'MET' : 'BREACHED',
      remainingMinutes: Math.round((resolveDue - resolvedAt) / MINUTE),
      responseRemainingMinutes: respondedAt ? Math.round((responseDue - respondedAt) / MINUTE) : null,
      responseOverdue: !respondedAt && resolvedAt > responseDue,
      resolveDueAt: resolveDue,
      responseDueAt: responseDue,
      overdue: !met,
      escalate: !met,
      hint: met ? '在 SLA 时限内完成解决' : '解决时间已超出 SLA 时限，需复盘升级'
    }
  }

  const left = Math.round((resolveDue - current) / MINUTE)
  const ratio = (resolveDue - current) / total
  const responseLeft = Math.round((responseDue - current) / MINUTE)
  const responseOverdue = !respondedAt && current > responseDue
  let state = 'ON_TRACK'
  if (left <= 0) {
    state = 'BREACHED'
  } else if (ratio <= SLA_RISK_RATIO || left <= SLA_RISK_MINUTES) {
    state = 'AT_RISK'
  }

  const hint = state === 'BREACHED'
    ? '已超出解决时限，请立即升级并同步客户'
    : state === 'AT_RISK'
      ? '剩余时间不足 20%，建议提前升级或增派工程师'
      : left <= 240
        ? 'SLA 计时中，请关注响应时限'
        : 'SLA 计时中'

  return {
    state,
    remainingMinutes: left,
    responseRemainingMinutes: responseLeft,
    responseOverdue,
    resolveDueAt: resolveDue,
    responseDueAt: responseDue,
    overdue: left <= 0,
    escalate: state !== 'ON_TRACK' || responseOverdue,
    hint
  }
}
