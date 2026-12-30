import { describe, expect, it } from 'vitest'
import {
  bookingCalendarStyle,
  buildingOccupancy,
  conflictBookingsFor,
  countVisitors,
  facilityOccupancy,
  findBookingConflicts,
  occupancyTone,
  rangesOverlap,
  roomOccupancy,
  shiftDate,
  timeToMinutes,
  workOrderOverdue
} from '../facility'

const bookings = [
  {
    id: 'b1',
    roomId: 'r1',
    roomName: '张江 1201',
    date: '2026-12-19',
    startTime: '09:00',
    endTime: '10:30',
    title: '产品评审',
    status: 'CONFIRMED'
  },
  {
    id: 'b2',
    roomId: 'r1',
    roomName: '张江 1201',
    date: '2026-12-19',
    startTime: '10:00',
    endTime: '11:00',
    title: '架构讨论',
    status: 'PENDING'
  },
  {
    id: 'b3',
    roomId: 'r1',
    roomName: '张江 1201',
    date: '2026-12-19',
    startTime: '10:45',
    endTime: '12:00',
    title: '评审收尾',
    status: 'CONFIRMED'
  },
  {
    id: 'b4',
    roomId: 'r1',
    roomName: '张江 1201',
    date: '2026-12-19',
    startTime: '11:00',
    endTime: '12:00',
    title: '已取消会议',
    status: 'CANCELLED'
  }
]

describe('设施与空间派生逻辑', () => {
  it('时间段重叠判断与冲突检测忽略已取消预约', () => {
    expect(rangesOverlap('09:00', '10:00', '09:30', '10:30')).toBe(true)
    expect(rangesOverlap('09:00', '10:00', '10:00', '11:00')).toBe(false)
    expect(timeToMinutes('10:30')).toBe(630)

    const conflicts = findBookingConflicts(bookings)
    expect(conflicts).toHaveLength(2)
    const keys = conflicts.map(item => item.items.map(booking => booking.id).sort().join('|'))
    expect(keys).toContain('b1|b2')
    expect(keys).toContain('b2|b3')
    expect(keys).not.toContain('b1|b4')
  })

  it('新建预约即时冲突检测只匹配同会议室同日期', () => {
    const conflicts = conflictBookingsFor(
      { roomId: 'r1', date: '2026-12-19', startTime: '10:15', endTime: '10:45' },
      bookings
    )
    expect(conflicts.map(item => item.id)).toEqual(['b1', 'b2'])

    const otherRoom = conflictBookingsFor(
      { roomId: 'r2', date: '2026-12-19', startTime: '10:15', endTime: '10:45' },
      bookings
    )
    expect(otherRoom).toHaveLength(0)
  })

  it('日历块按 08:00–20:00 定位并限制最小宽度', () => {
    const style = bookingCalendarStyle({ startTime: '09:00', endTime: '10:30' })
    expect(style.left).toBe('8.333333333333332%')
    expect(style.width).toBe('12.5%')

    const narrow = bookingCalendarStyle({ startTime: '09:00', endTime: '09:05' })
    expect(parseFloat(narrow.width)).toBeGreaterThan(0)
  })

  it('楼宇、楼层与整体占用率按工位加权', () => {
    const buildings = [
      {
        id: 'b1',
        floors: [
          {
            id: 'f1',
            rooms: [
              { id: 'r1', seatTotal: 10, seatOccupied: 8 },
              { id: 'r2', seatTotal: 10, seatOccupied: 10 }
            ]
          },
          { id: 'f2', rooms: [{ id: 'r3', seatTotal: 10, seatOccupied: 6 }] }
        ]
      }
    ]
    expect(roomOccupancy({ seatTotal: 10, seatOccupied: 8 })).toBe(0.8)
    expect(buildingOccupancy(buildings[0]).rate).toBeCloseTo(24 / 30, 5)
    expect(facilityOccupancy(buildings).rate).toBeCloseTo(24 / 30, 5)
    expect(occupancyTone(0.95)).toBe('danger')
    expect(occupancyTone(0.8)).toBe('warn')
    expect(occupancyTone(0.6)).toBe('ok')
  })

  it('访客统计、工单超时与日期偏移可用', () => {
    const stats = countVisitors([
      { status: 'PENDING' },
      { status: 'APPROVED' },
      { status: 'CHECKED_IN' },
      { status: 'CHECKED_IN' },
      { status: 'CHECKED_OUT' }
    ])
    expect(stats).toEqual({ total: 5, pending: 1, approved: 1, onSite: 2, finished: 1 })

    const overdue = workOrderOverdue(
      { status: 'PENDING', createdAt: '2026-12-19 08:00:00', slaHours: 4 },
      new Date('2026-12-19T13:00:00')
    )
    expect(overdue).toBe(true)
    expect(
      workOrderOverdue(
        { status: 'COMPLETED', createdAt: '2026-12-19 08:00:00', slaHours: 4 },
        new Date('2026-12-19T13:00:00')
      )
    ).toBe(false)

    expect(shiftDate('2026-12-31', 1)).toBe('2027-01-01')
  })
})
