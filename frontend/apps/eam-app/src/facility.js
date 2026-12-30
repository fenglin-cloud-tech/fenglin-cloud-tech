// 设施与空间派生逻辑：占用率、会议室冲突检测、日历定位与工单超时
// 组件只负责展示，口径统一收敛在此，便于单测与后续对接真实接口。
import { BOOKING_END_HOUR, BOOKING_START_HOUR, WORK_ORDER_SLA_HOURS } from './constants'

export function timeToMinutes(value) {
  const [hour, minute] = String(value || '0:0').split(':').map(Number)
  if (!Number.isFinite(hour) || !Number.isFinite(minute)) {
    return 0
  }
  return hour * 60 + minute
}

export function minutesToTime(minutes) {
  const total = Math.max(0, Math.min(24 * 60, Math.round(Number(minutes) || 0)))
  const hour = Math.floor(total / 60)
  const minute = total % 60
  return `${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}`
}

export function rangesOverlap(startA, endA, startB, endB) {
  const a1 = timeToMinutes(startA)
  const a2 = timeToMinutes(endA)
  const b1 = timeToMinutes(startB)
  const b2 = timeToMinutes(endB)
  return a1 < b2 && b1 < a2
}

const ACTIVE_BOOKING_STATUSES = ['CONFIRMED', 'PENDING']

export function isActiveBooking(booking) {
  return Boolean(booking) && ACTIVE_BOOKING_STATUSES.includes(booking.status)
}

/**
 * 冲突检测：同会议室、同日期、时间段重叠且均未取消。
 * 返回去重后的冲突对，页面据此给出冲突提示与日历高亮。
 */
export function findBookingConflicts(bookings = []) {
  const active = (Array.isArray(bookings) ? bookings : []).filter(isActiveBooking)
  const groups = new Map()
  active.forEach(item => {
    const key = `${item.roomId || item.roomName}|${item.date}`
    if (!groups.has(key)) {
      groups.set(key, [])
    }
    groups.get(key).push(item)
  })

  const conflicts = []
  const seen = new Set()
  groups.forEach(items => {
    for (let i = 0; i < items.length; i += 1) {
      for (let j = i + 1; j < items.length; j += 1) {
        const a = items[i]
        const b = items[j]
        if (!rangesOverlap(a.startTime, a.endTime, b.startTime, b.endTime)) {
          continue
        }
        const pairKey = [a.id, b.id].sort().join('|')
        if (seen.has(pairKey)) {
          continue
        }
        seen.add(pairKey)
        conflicts.push({
          key: pairKey,
          roomId: a.roomId || b.roomId,
          roomName: a.roomName || b.roomName,
          buildingName: a.buildingName || b.buildingName,
          date: a.date,
          startTime: minutesToTime(Math.max(timeToMinutes(a.startTime), timeToMinutes(b.startTime))),
          endTime: minutesToTime(Math.min(timeToMinutes(a.endTime), timeToMinutes(b.endTime))),
          items: [a, b]
        })
      }
    }
  })
  return conflicts
}

/** 新建预约时的即时冲突检测：返回与之重叠的已存在预约 */
export function conflictBookingsFor(candidate, bookings = []) {
  return (Array.isArray(bookings) ? bookings : []).filter(
    item =>
      isActiveBooking(item) &&
      item.roomId === candidate.roomId &&
      item.date === candidate.date &&
      rangesOverlap(item.startTime, item.endTime, candidate.startTime, candidate.endTime)
  )
}

export function bookingCalendarStyle(booking) {
  const dayStart = BOOKING_START_HOUR * 60
  const dayEnd = BOOKING_END_HOUR * 60
  const total = dayEnd - dayStart
  const start = Math.max(dayStart, Math.min(dayEnd, timeToMinutes(booking?.startTime)))
  const end = Math.max(start + 15, Math.min(dayEnd, timeToMinutes(booking?.endTime)))
  return {
    left: `${((start - dayStart) / total) * 100}%`,
    width: `${((end - start) / total) * 100}%`
  }
}

export function roomOccupancy(room) {
  const total = Number(room?.seatTotal) || 0
  if (!total) {
    return 0
  }
  return Math.min(1, (Number(room?.seatOccupied) || 0) / total)
}

export function occupancyTone(rate) {
  if (rate >= 0.9) {
    return 'danger'
  }
  if (rate >= 0.75) {
    return 'warn'
  }
  return 'ok'
}

/** 楼宇 / 楼层占用率汇总：按工位数量加权 */
export function floorOccupancy(floor) {
  const rooms = floor?.rooms || []
  const total = rooms.reduce((sum, room) => sum + (Number(room.seatTotal) || 0), 0)
  const occupied = rooms.reduce((sum, room) => sum + (Number(room.seatOccupied) || 0), 0)
  return { total, occupied, vacant: Math.max(0, total - occupied), rate: total ? occupied / total : 0 }
}

export function buildingOccupancy(building) {
  const floors = building?.floors || []
  const total = floors.reduce((sum, floor) => sum + floorOccupancy(floor).total, 0)
  const occupied = floors.reduce((sum, floor) => sum + floorOccupancy(floor).occupied, 0)
  return { total, occupied, vacant: Math.max(0, total - occupied), rate: total ? occupied / total : 0 }
}

export function facilityOccupancy(buildings = []) {
  const total = buildings.reduce((sum, building) => sum + buildingOccupancy(building).total, 0)
  const occupied = buildings.reduce((sum, building) => sum + buildingOccupancy(building).occupied, 0)
  return { total, occupied, vacant: Math.max(0, total - occupied), rate: total ? occupied / total : 0 }
}

export function allocationTotals(allocations = []) {
  return (Array.isArray(allocations) ? allocations : []).reduce(
    (result, item) => ({
      usage: result.usage + (Number(item.usage) || 0),
      amount: result.amount + (Number(item.amount) || 0)
    }),
    { usage: 0, amount: 0 }
  )
}

/** 工单是否超出响应时限（未完成且创建时间 + SLA 已过期） */
export function workOrderOverdue(order, now = new Date()) {
  if (!order || ['COMPLETED'].includes(order.status)) {
    return false
  }
  const createdAt = new Date(String(order.createdAt || '').replace(' ', 'T'))
  if (Number.isNaN(createdAt.getTime())) {
    return false
  }
  const hours = Number(order.slaHours) || WORK_ORDER_SLA_HOURS[order.priority] || 24
  return now.getTime() - createdAt.getTime() > hours * 3600 * 1000
}

export function countVisitors(visitors = []) {
  const list = Array.isArray(visitors) ? visitors : []
  return {
    total: list.length,
    pending: list.filter(item => item.status === 'PENDING').length,
    approved: list.filter(item => item.status === 'APPROVED').length,
    onSite: list.filter(item => item.status === 'CHECKED_IN').length,
    finished: list.filter(item => item.status === 'CHECKED_OUT').length
  }
}

export function shiftDate(date, offset) {
  const target = new Date(`${date || new Date().toISOString().slice(0, 10)}T00:00:00`)
  if (Number.isNaN(target.getTime())) {
    return date || ''
  }
  target.setDate(target.getDate() + offset)
  return `${target.getFullYear()}-${String(target.getMonth() + 1).padStart(2, '0')}-${String(
    target.getDate()
  ).padStart(2, '0')}`
}

export function weekLabel(date) {
  const target = new Date(`${date}T00:00:00`)
  if (Number.isNaN(target.getTime())) {
    return ''
  }
  return ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][target.getDay()]
}
