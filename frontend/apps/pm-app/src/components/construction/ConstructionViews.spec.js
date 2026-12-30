import { describe, expect, it, vi } from 'vitest'
import { render, screen, waitFor } from '@testing-library/vue'
import WbsProgressView from './WbsProgressView.vue'
import MeasurementView from './MeasurementView.vue'
import BoqView from './BoqView.vue'
import SubcontractView from './SubcontractView.vue'
import { createApi } from '../../api'
import { createMockTransport } from '../../mock/transport'
import { createSeed } from '../../mock/data'
import { createPermissionSet } from '../../permissions'
import { PM_PERMISSIONS } from '../../constants'

const project = {
  id: 'prj_1001',
  no: 'PRJ-2026-0101',
  name: '华东智造 · 丰麟云枢数字化中枢实施',
  customer: '华东智造集团有限公司',
  manager: '林清',
  contractAmount: 2860000
}

function setup(component, permissions, props = {}) {
  const transport = createMockTransport(createSeed(), { delay: 0 })
  const client = { value: createApi({ mock: true, transport, userName: '林清' }) }
  const permissionSet = createPermissionSet(permissions)
  render(component, {
    props: { project, permissionSet, ...props },
    global: {
      provide: {
        pm: { client, showToast: vi.fn(), permissionSet, userName: '林清' }
      }
    }
  })
}

describe('施工计量视图', () => {
  it('WBS 与形象进度按项目加载，只读角色不展示填报入口', async () => {
    setup(WbsProgressView, [PM_PERMISSIONS.PROJECT_READ, PM_PERMISSIONS.TASK_READ],
      { canWrite: false })
    await waitFor(() => {
      expect(screen.getAllByText(/费用与财务共享模块/).length).toBeGreaterThan(0)
    })
    expect(screen.getAllByText('待审批').length).toBeGreaterThan(0)
    expect(screen.getByText('进度填报与审批入口已按权限收起')).toBeInTheDocument()
    expect(screen.queryByText('+ 填报 WBS 进度')).not.toBeInTheDocument()
  })

  it('月度计量视图展示产值汇总与计量单状态', async () => {
    setup(MeasurementView, [PM_PERMISSIONS.PROJECT_READ, PM_PERMISSIONS.REVENUE_READ],
      { canWrite: false })
    await waitFor(() => {
      expect(screen.getAllByText('MS-202612-0101').length).toBeGreaterThan(0)
    })
    expect(screen.getAllByText('待审批').length).toBeGreaterThan(0)
    expect(screen.getByText('计量单维护入口已按权限收起')).toBeInTheDocument()
    expect(screen.queryByText('+ 新建月度计量单')).not.toBeInTheDocument()
  })

  it('BOQ 视图展示清单与变更签证', async () => {
    setup(BoqView, [PM_PERMISSIONS.PROJECT_READ, PM_PERMISSIONS.PROJECT_WRITE],
      { canWrite: true })
    await waitFor(() => {
      expect(screen.getAllByText('业务蓝图与需求规格').length).toBeGreaterThan(0)
    })
    expect(screen.getAllByText('CO-2026-0101').length).toBeGreaterThan(0)
    expect(screen.getByText('+ 新增清单项')).toBeInTheDocument()
  })

  it('分包视图展示合同、计量与结算', async () => {
    setup(SubcontractView, [PM_PERMISSIONS.PROJECT_READ, PM_PERMISSIONS.COST_READ,
      PM_PERMISSIONS.COST_WRITE], { canWrite: true })
    await waitFor(() => {
      expect(screen.getAllByText('SC-2026-0101').length).toBeGreaterThan(0)
    })
    expect(screen.getAllByText('SM-202611-01').length).toBeGreaterThan(0)
    expect(screen.getAllByText('SS-202611-01').length).toBeGreaterThan(0)
    expect(screen.getByText('+ 新增分包合同')).toBeInTheDocument()
  })
})
