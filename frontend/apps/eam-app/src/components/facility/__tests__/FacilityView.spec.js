import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import FacilityView from '../FacilityView.vue'

const overview = {
  updatedAt: '2026-12-19 10:00:00',
  seats: { total: 100, occupied: 82, vacant: 14, reserved: 3, maintenance: 1, occupancyRate: 0.82 },
  meeting: { roomCount: 6, todayBookingCount: 6, conflictCount: 2 },
  access: { permissionCount: 6, todayRecordCount: 14, deniedCount: 2 },
  visitors: { total: 10, pending: 2, approved: 3, onSite: 2, finished: 2 },
  energy: { period: '2026-12', meterCount: 6, pendingMeterCount: 1, usage: 1000, amount: 141900 },
  workOrders: { total: 8, pending: 2, active: 4, completed: 4, overdue: 1 }
}

const buildings = [
  {
    id: 'b1',
    name: '上海张江总部大厦',
    city: '上海',
    area: 18000,
    floors: [
      {
        id: 'f1',
        name: '12F',
        area: 2100,
        rooms: [
          {
            id: 'r1',
            code: '12F-01',
            name: '研发核心工位区',
            type: 'OFFICE',
            area: 660,
            seatTotal: 1,
            seatOccupied: 0,
            seatVacant: 1,
            seatReserved: 0,
            seatMaintenance: 0
          }
        ]
      }
    ]
  }
]

const seats = [
  {
    id: 's1',
    code: '12F-01-01',
    buildingId: 'b1',
    buildingName: '上海张江总部大厦',
    floorId: 'f1',
    floorName: '12F',
    roomId: 'r1',
    roomName: '研发核心工位区',
    zone: 'A 区',
    status: 'VACANT',
    assignee: '',
    department: ''
  }
]

const visitor = {
  id: 'v1',
  name: '徐宁',
  company: '普华永道咨询',
  phone: '139****8821',
  host: '王会计',
  hostDept: '财务部',
  purpose: '年度审计沟通',
  visitDate: '2026-12-19',
  visitTime: '14:30',
  gate: '张江 1F 访客通道',
  badgeNo: '',
  status: 'PENDING'
}

function createClient() {
  return {
    facilityOverview: vi.fn(async () => overview),
    facilityBuildings: vi.fn(async () => buildings),
    facilitySeats: vi.fn(async () => ({ items: seats, total: seats.length, summary: null })),
    meetingRooms: vi.fn(async () => []),
    bookings: vi.fn(async () => ({ items: [], total: 0, date: '2026-12-19' })),
    accessPermissions: vi.fn(async () => []),
    accessRecords: vi.fn(async () => []),
    visitors: vi.fn(async () => [visitor]),
    energyMeters: vi.fn(async () => []),
    energyAllocations: vi.fn(async () => ({ period: '2026-12', items: [], totalAmount: 0, totalUsage: 0 })),
    workOrders: vi.fn(async () => []),
    assignSeat: vi.fn(),
    releaseSeat: vi.fn(),
    createBooking: vi.fn(),
    cancelBooking: vi.fn(),
    createVisitor: vi.fn(),
    visitorAction: vi.fn(),
    recordMeterReading: vi.fn(),
    runAllocation: vi.fn(),
    createWorkOrder: vi.fn(),
    workOrderAction: vi.fn()
  }
}

const ALL = [
  'eam:read',
  'eam:facility:read',
  'eam:facility:write',
  'eam:visitor:read',
  'eam:visitor:write',
  'eam:visitor:write'
]

function renderView(permissions = ALL) {
  const client = createClient()
  const result = render(FacilityView, {
    props: {
      client,
      permissions,
      can: permission => permissions.includes(permission)
    }
  })
  return { ...result, client }
}

describe('设施与空间总视图', () => {
  it('加载总览并渲染六个子页签与关键指标', async () => {
    const { client } = renderView()

    await waitFor(() => expect(client.facilityOverview).toHaveBeenCalledTimes(1))
    expect(await screen.findByText('工位占用率')).toBeInTheDocument()
    expect(screen.getByText('82.0%')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /空间与工位/ })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /会议室预约/ })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /访客管理/ })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /物业工单/ })).toBeInTheDocument()
    expect(screen.getByText('12F-01-01')).toBeInTheDocument()
  })

  it('无访客读权限时隐藏访客页签并说明缺失权限', async () => {
    const { client } = renderView(['eam:read', 'eam:facility:read'])

    await waitFor(() => expect(client.facilityOverview).toHaveBeenCalledTimes(1))
    expect(screen.queryByRole('button', { name: /访客管理/ })).toBeNull()
    expect(screen.getByText(/缺少权限 eam:visitor:read/)).toBeInTheDocument()
    expect(client.visitors).not.toHaveBeenCalled()
  })

  it('无设施写权限时提示操作禁用', async () => {
    const { client } = renderView(['eam:read', 'eam:facility:read', 'eam:visitor:read'])

    await waitFor(() => expect(client.facilityOverview).toHaveBeenCalledTimes(1))
    expect(screen.getByText(/缺少权限 eam:facility:write/)).toBeInTheDocument()
  })

  it('切换到访客管理后渲染访客列表', async () => {
    renderView()

    await waitFor(() => expect(screen.getByText('工位占用率')).toBeInTheDocument())
    await fireEvent.click(screen.getByRole('button', { name: /访客管理/ }))
    expect(await screen.findByText('徐宁')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '访客登记' })).toBeEnabled()
  })
})
