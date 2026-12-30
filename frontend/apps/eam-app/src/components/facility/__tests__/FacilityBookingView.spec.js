import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import FacilityBookingView from '../FacilityBookingView.vue'

const rooms = [
  {
    id: 'r1',
    name: '张江 1201 董事会议室',
    buildingName: '上海张江总部大厦',
    floorName: '12F',
    capacity: 16
  }
]

const bookings = [
  {
    id: 'b1',
    roomId: 'r1',
    roomName: '张江 1201 董事会议室',
    date: '2026-12-19',
    startTime: '09:00',
    endTime: '10:30',
    title: '产品月度评审',
    organizer: '林清',
    department: '产品设计部',
    attendees: 12,
    status: 'CONFIRMED'
  },
  {
    id: 'b2',
    roomId: 'r1',
    roomName: '张江 1201 董事会议室',
    date: '2026-12-19',
    startTime: '10:00',
    endTime: '11:00',
    title: '研发架构讨论',
    organizer: '陈涛',
    department: '平台研发部',
    attendees: 6,
    status: 'PENDING'
  }
]

const allowed = { visible: true, allowed: true, reason: '' }

describe('会议室预约日历', () => {
  it('渲染日历块、冲突提示与统计口径', () => {
    render(FacilityBookingView, {
      props: { rooms, bookings, date: '2026-12-19', writeState: allowed }
    })

    expect(screen.getByText('发现 1 处时段冲突')).toBeInTheDocument()
    expect(screen.getByText(/产品月度评审 \/ 研发架构讨论/)).toBeInTheDocument()
    expect(screen.getAllByText('产品月度评审').length).toBeGreaterThan(0)
    expect(screen.getAllByText('研发架构讨论').length).toBeGreaterThan(0)
    expect(screen.getByText(/12 月 19 日|2026-12-19/)).toBeInTheDocument()
  })

  it('点击预约块展开详情并支持取消', async () => {
    const result = render(FacilityBookingView, {
      props: { rooms, bookings, date: '2026-12-19', writeState: allowed }
    })

    const block = screen.getByTitle('产品月度评审 09:00-10:30')
    await fireEvent.click(block)
    expect(screen.getByText('组织人')).toBeInTheDocument()
    expect(screen.getByText('林清 · 产品设计部')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: '取消预约' }))
    expect(result.emitted().cancel).toBeTruthy()
    expect(result.emitted().cancel[0][0]).toMatchObject({ id: 'b1' })
  })

  it('无写权限时预约与取消按钮不可用并给出原因', () => {
    render(FacilityBookingView, {
      props: {
        rooms,
        bookings,
        date: '2026-12-19',
        writeState: { visible: false, allowed: false, reason: '缺少权限 eam:facility:write' }
      }
    })

    expect(screen.getByRole('button', { name: '预约会议室' })).toBeDisabled()
    expect(screen.getByRole('button', { name: '预约会议室' })).toHaveAttribute(
      'title',
      '缺少权限 eam:facility:write'
    )
  })

  it('切换日期回传目标日期', async () => {
    const result = render(FacilityBookingView, {
      props: { rooms, bookings, date: '2026-12-19', writeState: allowed }
    })

    await fireEvent.click(screen.getByRole('button', { name: '后一天' }))
    expect(result.emitted()['change-date'][0][0]).toBe('2026-12-20')
    await fireEvent.click(screen.getByRole('button', { name: '前一天' }))
    expect(result.emitted()['change-date'][1][0]).toBe('2026-12-18')
  })
})
