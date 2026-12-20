import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import FacilitySpaceView from '../FacilitySpaceView.vue'

const buildings = [
  {
    id: 'b1',
    code: 'BLD-SH-ZJ',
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
            seatTotal: 3,
            seatOccupied: 1,
            seatVacant: 1,
            seatReserved: 0,
            seatMaintenance: 1
          },
          {
            id: 'r2',
            code: '12F-02',
            name: '客户成功工位区',
            type: 'OFFICE',
            area: 420,
            seatTotal: 2,
            seatOccupied: 2,
            seatVacant: 0,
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
    status: 'OCCUPIED',
    assignee: '陈涛',
    employeeNo: 'FL20210018',
    department: '平台研发部',
    assignedAt: '2026-01-15'
  },
  {
    id: 's2',
    code: '12F-01-02',
    buildingId: 'b1',
    buildingName: '上海张江总部大厦',
    floorId: 'f1',
    floorName: '12F',
    roomId: 'r1',
    roomName: '研发核心工位区',
    zone: 'A 区',
    status: 'VACANT',
    assignee: '',
    employeeNo: '',
    department: '',
    assignedAt: ''
  },
  {
    id: 's3',
    code: '12F-01-03',
    buildingId: 'b1',
    buildingName: '上海张江总部大厦',
    floorId: 'f1',
    floorName: '12F',
    roomId: 'r1',
    roomName: '研发核心工位区',
    zone: 'B 区',
    status: 'MAINTENANCE',
    assignee: '',
    employeeNo: '',
    department: '',
    assignedAt: ''
  },
  {
    id: 's4',
    code: '12F-02-01',
    buildingId: 'b1',
    buildingName: '上海张江总部大厦',
    floorId: 'f1',
    floorName: '12F',
    roomId: 'r2',
    roomName: '客户成功工位区',
    zone: 'A 区',
    status: 'OCCUPIED',
    assignee: '赵芊',
    employeeNo: 'FL20230112',
    department: '客户成功部',
    assignedAt: '2026-02-01'
  }
]

const writable = permission => permission === 'eam:facility:write'

describe('设施空间与工位视图', () => {
  it('展示楼宇、楼层、房间与占用率', () => {
    render(FacilitySpaceView, {
      props: { buildings, seats, can: writable }
    })

    expect(screen.getAllByText('上海张江总部大厦').length).toBeGreaterThan(0)
    expect(screen.getAllByText('12F').length).toBeGreaterThan(0)
    expect(screen.getAllByText('研发核心工位区').length).toBeGreaterThan(0)
    expect(screen.getAllByText('客户成功工位区').length).toBeGreaterThan(0)
    expect(screen.getByText('33.3%')).toBeInTheDocument()
  })

  it('工位表按状态禁用分配与释放并说明原因', () => {
    render(FacilitySpaceView, {
      props: { buildings, seats, can: writable }
    })

    expect(screen.getAllByText('12F-01-02').length).toBeGreaterThan(0)
    const assignButtons = screen.getAllByRole('button', { name: '分配' })
    expect(assignButtons).toHaveLength(4)
    const enabled = assignButtons.filter(button => !button.disabled)
    expect(enabled).toHaveLength(1)
    expect(enabled[0]).toHaveAttribute('title', '分配工位')

    const occupiedRow = screen.getByText('12F-01-01').closest('tr')
    expect(occupiedRow).toHaveTextContent('陈涛')
    const occupiedAssign = occupiedRow.querySelector('button')
    expect(occupiedAssign).toBeDisabled()
    expect(occupiedAssign).toHaveAttribute('title', '工位已分配，请先释放后再分配')
  })

  it('无设施写权限时分配与释放全部禁用', () => {
    render(FacilitySpaceView, {
      props: { buildings, seats, can: () => false }
    })

    screen.getAllByRole('button', { name: '分配' }).forEach(button => {
      expect(button).toBeDisabled()
      expect(button).toHaveAttribute('title', '缺少权限 eam:facility:write')
    })
  })

  it('点击房间卡片筛选工位并回传分配事件', async () => {
    const renderResult = render(FacilitySpaceView, {
      props: { buildings, seats, can: writable }
    })

    const enabled = screen.getAllByRole('button', { name: '分配' }).find(button => !button.disabled)
    await fireEvent.click(enabled)
    expect(renderResult.emitted().assign).toBeTruthy()
    expect(renderResult.emitted().assign[0][0]).toMatchObject({ id: 's2' })

    const roomCard = screen.getByRole('button', { name: /客户成功工位区/ })
    await fireEvent.click(roomCard)
    expect(screen.getByText(/当前楼宇筛选 1 个工位/)).toBeInTheDocument()
  })
})
