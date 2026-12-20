import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import VehicleModule from '../admin/VehicleModule.vue'

const pending = {
  id: 'car_002',
  code: 'CAR-2026-0133',
  purpose: '机场接机',
  destination: '首都机场 T3 航站楼',
  passengerCount: 2,
  vehicleType: 'MPV',
  startAt: '2026-12-20T14:00:00',
  endAt: '2026-12-20T17:30:00',
  applicant: '许砚',
  department: '客户成功部',
  status: 'PENDING',
  vehicleName: '',
  plateNo: '',
  mileage: null,
  createdAt: '2026-12-19T08:05:00'
}

const vehicles = [
  { id: 'veh_a8', name: '丰麟 A8', plateNo: '京A·8F216', type: 'SEDAN', seats: 4, driverId: 'd_zhouli', driverName: '周立', status: 'AVAILABLE' },
  { id: 'veh_gl8', name: '别克 GL8', plateNo: '京A·6K903', type: 'MPV', seats: 7, driverId: 'd_liqiang', driverName: '李强', status: 'DISPATCHED' }
]

const filters = { status: 'ALL', keyword: '' }

describe('行政服务 · 用车模块', () => {
  it('展示用车申请、状态与统计', () => {
    render(VehicleModule, {
      props: { items: [pending], vehicles, filters, canApply: true, canDispatch: true }
    })

    expect(screen.getByText('CAR-2026-0133')).toBeInTheDocument()
    expect(screen.getByText('机场接机')).toBeInTheDocument()
    expect(screen.getAllByText('待派车').length).toBeGreaterThan(0)
    expect(screen.getByText('可派车辆')).toBeInTheDocument()
  })

  it('提交用车申请时按表单组装起止时间', async () => {
    const { emitted } = render(VehicleModule, {
      props: { items: [pending], vehicles, filters, canApply: true, canDispatch: true }
    })

    await fireEvent.click(screen.getByRole('button', { name: '申请用车' }))
    await fireEvent.update(screen.getByLabelText('用车事由'), '客户方案汇报')
    await fireEvent.update(screen.getByLabelText('目的地'), '中关村软件园')
    await fireEvent.update(screen.getByLabelText('用车日期'), '2026-12-22')
    await fireEvent.update(screen.getByLabelText('开始时间'), '09:00')
    await fireEvent.update(screen.getByLabelText('结束时间'), '12:00')
    await fireEvent.click(screen.getByRole('button', { name: '提交申请' }))

    expect(emitted().apply[0][0]).toMatchObject({
      purpose: '客户方案汇报',
      destination: '中关村软件园',
      startTime: '2026-12-22T09:00:00',
      endTime: '2026-12-22T12:00:00'
    })
  })

  it('派车时选择可用车辆并携带默认司机', async () => {
    const { emitted } = render(VehicleModule, {
      props: { items: [pending], vehicles, filters, canApply: true, canDispatch: true }
    })

    await fireEvent.click(screen.getByRole('button', { name: '派车' }))
    await fireEvent.click(screen.getByRole('button', { name: '确认派车' }))

    expect(emitted().dispatch[0][0]).toMatchObject({
      id: 'car_002',
      vehicleId: 'veh_a8',
      driverId: 'd_zhouli'
    })
  })

  it('缺少审批权限时派车按钮禁用并给出说明', () => {
    render(VehicleModule, {
      props: { items: [pending], vehicles, filters, canApply: false, canDispatch: false }
    })

    expect(screen.getByRole('button', { name: '派车' })).toBeDisabled()
    expect(screen.getByText('仅可查看，缺少 oac:admin:write')).toBeInTheDocument()
    expect(screen.getByText('oac:admin:approve')).toBeInTheDocument()
  })
})
