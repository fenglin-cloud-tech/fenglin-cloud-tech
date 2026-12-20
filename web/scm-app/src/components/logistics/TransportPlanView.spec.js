import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import TransportPlanView from './TransportPlanView.vue'
import { createPermissionSet } from '../../permissions'
import { SCM_PERMISSIONS } from '../../constants'

const planRow = {
  id: 'tp_001',
  no: 'PL-2026-1218-01',
  carrierName: '顺丰供应链（华东）',
  carrierId: 'car_001',
  laneCode: 'SH-SZ',
  from: '上海原料仓',
  to: '苏州电子仓',
  mode: 'FTL',
  status: 'LOADING',
  planDate: '2026-12-18',
  vehicleNo: '沪B·8F221',
  driver: '李强',
  loadRate: 0.8,
  weightRate: 0.8,
  volumeRate: 0.81,
  freight: 1860,
  lineCount: 2,
  waybillCount: 1,
  packages: 42
}

const planDetail = {
  ...planRow,
  loadedWeight: 9.6,
  capacityTon: 12,
  loadedVolume: 32.4,
  capacityVolume: 40,
  departAt: '2026-12-18T14:00:00',
  arriveAt: '2026-12-18T20:00:00',
  driverPhone: '139-1822-6710',
  remark: '电子元件恒温要求',
  lines: [
    { id: 'tpl_001', sourceNo: 'PO-2026-0091', materialCode: 'PT-MOTOR-010', materialName: '伺服电机', quantity: 30, unit: '台', weight: 4800, volume: 12.6, toWarehouse: '苏州电子仓' },
    { id: 'tpl_002', sourceNo: 'PO-2026-0092', materialCode: 'PT-SENSOR-021', materialName: '光电传感器', quantity: 100, unit: '只', weight: 3200, volume: 15.2, toWarehouse: '苏州电子仓' }
  ]
}

const carriers = [{
  id: 'car_001',
  name: '顺丰供应链（华东）',
  code: 'CAR-2026-001',
  lanes: [{ code: 'SH-SZ' }]
}]

const summary = { total: 1, pending: 1, inTransit: 0, delivered: 0, loadRate: 0.8, freight: 1860 }

function renderView(permissionSet, { selected = null } = {}) {
  return render(TransportPlanView, {
    props: {
      plans: {
        items: [planRow],
        total: 1,
        page: 1,
        size: 10,
        loading: false,
        error: '',
        summary,
        filters: { keyword: '', status: 'ALL', carrierId: 'ALL' },
        selected
      },
      carriers,
      permissionSet,
      permissionNotes: permissionSet?.has('scm:logistics:write')
        ? []
        : [{ permission: 'scm:logistics:write', label: '承运商、运输计划与运单作业' }]
    }
  })
}

describe('TransportPlanView 运输计划与配载', () => {
  it('渲染计划列表与装载率', () => {
    renderView(createPermissionSet([SCM_PERMISSIONS.LOGISTICS_READ, SCM_PERMISSIONS.LOGISTICS_WRITE]))
    expect(screen.getByText('PL-2026-1218-01')).toBeInTheDocument()
    expect(screen.getByText('上海原料仓 → 苏州电子仓')).toBeInTheDocument()
    expect(screen.getAllByText('80.0%').length).toBeGreaterThan(0)
    expect(screen.getByText('1,860.00')).toBeInTheDocument()
  })

  it('缺少物流作业权限时禁用新建与发运', () => {
    renderView(createPermissionSet([SCM_PERMISSIONS.LOGISTICS_READ]))
    const create = screen.getByRole('button', { name: '新建运输计划' })
    const dispatch = screen.getAllByRole('button', { name: '发运' })[0]
    expect(create).toBeDisabled()
    expect(dispatch).toBeDisabled()
    expect(create.getAttribute('title')).toContain('scm:logistics:write')
    expect(screen.getByText('运输计划操作已按权限收起')).toBeInTheDocument()
  })

  it('详情展示配载明细，已发运计划不可重复发运', () => {
    renderView(createPermissionSet([SCM_PERMISSIONS.LOGISTICS_READ, SCM_PERMISSIONS.LOGISTICS_WRITE]), {
      selected: { ...planDetail, status: 'DISPATCHED' }
    })
    expect(screen.getByText('配载明细')).toBeInTheDocument()
    expect(screen.getByText('PT-MOTOR-010')).toBeInTheDocument()
    expect(screen.getByText('伺服电机')).toBeInTheDocument()
    const dispatch = screen.getByRole('button', { name: '发运计划' })
    expect(dispatch).toBeDisabled()
    expect(dispatch.getAttribute('title')).toContain('仅待配载或配载中的计划可发运')
  })

  it('新建计划校验必填并提交表单', async () => {
    const { emitted } = renderView(createPermissionSet([
      SCM_PERMISSIONS.LOGISTICS_READ,
      SCM_PERMISSIONS.LOGISTICS_WRITE
    ]))
    await fireEvent.click(screen.getByRole('button', { name: '新建运输计划' }))
    await fireEvent.click(screen.getByRole('button', { name: '创建计划' }))
    expect(screen.getByText('请选择计划日期')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('计划日期'), '2026-12-20')
    await fireEvent.click(screen.getByRole('button', { name: '创建计划' }))
    expect(emitted().create[0][0]).toMatchObject({
      carrierId: 'car_001',
      laneCode: 'SH-SZ',
      planDate: '2026-12-20'
    })
  })
})
