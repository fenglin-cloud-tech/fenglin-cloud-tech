import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import WaybillView from './WaybillView.vue'
import { createPermissionSet } from '../../permissions'
import { SCM_PERMISSIONS } from '../../constants'

const detail = {
  id: 'wb_003',
  no: 'WB-2026-1217-02',
  planNo: 'PL-2026-1217-02',
  carrierName: '中远海运集运',
  mode: 'RAIL',
  laneCode: 'SH-BJ-RAIL',
  status: 'IN_TRANSIT',
  sender: '上海原料仓',
  receiver: '北京中转仓',
  consignee: '马旭',
  consigneePhone: '136-1108-5521',
  pieces: 168,
  weight: 22400,
  volume: 71.2,
  freight: 4200,
  insured: true,
  insuranceFee: 105,
  signedAt: '',
  signer: '',
  estimatedArrival: '2026-12-22T06:00:00',
  createdAt: '2026-12-17T05:00:00',
  remark: '班列运输',
  progress: 0.6,
  nodeCount: 2,
  latestNode: { at: '2026-12-17T09:30:00', code: 'IN_TRANSIT', node: '运输中' },
  tracking: [
    { at: '2026-12-17T06:15:00', code: 'PICKED_UP', node: '已装车', location: '上海闵行铁路货场', operator: '中远 周海峰', description: '168 件加固完成' },
    { at: '2026-12-17T09:30:00', code: 'IN_TRANSIT', node: '运输中', location: '南京东编组站', operator: '班列调度', description: '途经南京东，运行正常' }
  ]
}

const row = {
  ...detail,
  id: 'wb_003',
  latestNode: detail.latestNode
}

const summary = { total: 1, inTransit: 1, signed: 0, exception: 0, freight: 4200 }

function renderView(permissionSet, { selected = detail, items = [row] } = {}) {
  return render(WaybillView, {
    props: {
      waybills: {
        items,
        total: items.length,
        page: 1,
        size: 10,
        loading: false,
        error: '',
        summary,
        filters: { keyword: '', status: 'ALL' },
        selected
      },
      permissionSet,
      permissionNotes: []
    }
  })
}

describe('WaybillView 运单与轨迹', () => {
  it('渲染运单详情与轨迹时间线', () => {
    renderView(createPermissionSet([SCM_PERMISSIONS.LOGISTICS_READ, SCM_PERMISSIONS.LOGISTICS_WRITE]))
    expect(screen.getByText('WB-2026-1217-02')).toBeInTheDocument()
    expect(screen.getByText('运输进度 60.0%')).toBeInTheDocument()
    expect(screen.getByText('已装车')).toBeInTheDocument()
    expect(screen.getByText('途经南京东，运行正常')).toBeInTheDocument()
    expect(screen.getByText('南京东编组站 · 班列调度')).toBeInTheDocument()
  })

  it('缺少物流作业权限时禁用节点推进与签收并说明权限点', () => {
    renderView(createPermissionSet([SCM_PERMISSIONS.LOGISTICS_READ]))
    const advance = screen.getByRole('button', { name: '推进轨迹节点' })
    const sign = screen.getByRole('button', { name: '确认签收' })
    expect(advance).toBeDisabled()
    expect(sign).toBeDisabled()
    expect(advance.getAttribute('title')).toContain('scm:logistics:write')
    expect(sign.getAttribute('title')).toContain('scm:logistics:write')
  })

  it('有权限时可推进节点并发出事件', async () => {
    const { emitted } = renderView(createPermissionSet([
      SCM_PERMISSIONS.LOGISTICS_READ,
      SCM_PERMISSIONS.LOGISTICS_WRITE
    ]))
    const advance = screen.getByRole('button', { name: '推进轨迹节点' })
    expect(advance).toBeEnabled()
    await fireEvent.click(advance)
    expect(emitted().advance[0][0].id).toBe('wb_003')
  })

  it('列表为空且无选中运单时展示空状态', () => {
    renderView(createPermissionSet([SCM_PERMISSIONS.LOGISTICS_READ]), { items: [], selected: null })
    expect(screen.getByText('暂无运单')).toBeInTheDocument()
    expect(screen.getByText('运输计划发运后自动生成运单，或调整筛选条件。')).toBeInTheDocument()
  })
})
