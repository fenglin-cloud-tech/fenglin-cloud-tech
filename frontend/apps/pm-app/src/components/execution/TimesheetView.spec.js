import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import TimesheetView from './TimesheetView.vue'
import { createPermissionSet } from '../../permissions'
import { PM_PERMISSIONS } from '../../constants'

const entries = [
  {
    id: 'ts_1', projectId: 'prj_1001', projectName: '华东智造数字化中枢', taskId: 'tsk_1',
    taskName: '统一网关联调', user: '沈珂', date: '2026-12-14', hours: 8,
    workType: 'NORMAL', note: '网关联调', status: 'SUBMITTED', approver: ''
  },
  {
    id: 'ts_2', projectId: 'prj_1001', projectName: '华东智造数字化中枢', taskId: 'tsk_2',
    taskName: '费用共享联调', user: '陈嘉禾', date: '2026-12-15', hours: 7.5,
    workType: 'NORMAL', note: '凭证联调', status: 'APPROVED', approver: '林清'
  }
]

function renderView({ canWrite = true, canApprove = true, permissionSet } = {}) {
  return render(TimesheetView, {
    props: {
      entries,
      weekStart: '2026-12-14',
      tasks: [{ id: 'tsk_1', wbs: '2.2', name: '统一网关联调' }],
      projectId: 'prj_1001',
      projectName: '华东智造数字化中枢',
      userName: '沈珂',
      loading: false,
      error: '',
      canWrite,
      canApprove,
      submitting: false,
      permissionSet: permissionSet || createPermissionSet(Object.values(PM_PERMISSIONS))
    }
  })
}

describe('TimesheetView 工时周视图与审批', () => {
  it('渲染周视图、合计工时与明细', () => {
    renderView()
    expect(screen.getByText('周视图')).toBeInTheDocument()
    expect(screen.getByText('15.5h')).toBeInTheDocument()
    expect(screen.getAllByText('沈珂').length).toBeGreaterThan(0)
    expect(screen.getByText('统一网关联调')).toBeInTheDocument()
    expect(screen.getAllByText('待审批').length).toBeGreaterThan(0)
  })

  it('待审批工时展示通过 / 驳回并发出审批事件', async () => {
    const { emitted } = renderView()
    await fireEvent.click(screen.getByText('通过'))
    expect(emitted().decide).toBeTruthy()
    expect(emitted().decide[0][0].id).toBe('ts_1')
    expect(emitted().decide[0][1]).toBe('APPROVE')
  })

  it('缺少审批权限时隐藏审批入口并说明原因', () => {
    renderView({
      canApprove: false,
      permissionSet: createPermissionSet([PM_PERMISSIONS.PROJECT_READ, PM_PERMISSIONS.TIMESHEET_READ, PM_PERMISSIONS.TIMESHEET_WRITE])
    })
    expect(screen.queryByText('通过')).toBeNull()
    expect(screen.getByText('工时操作已按权限收起')).toBeInTheDocument()
    expect(screen.getByText(/pm:timesheet:approve/)).toBeInTheDocument()
  })

  it('草稿工时向有填报权限的角色展示提交入口', async () => {
    const draft = { ...entries[0], id: 'ts_3', status: 'DRAFT', user: '林清', hours: 6 }
    const { emitted } = render(TimesheetView, {
      props: {
        entries: [draft],
        weekStart: '2026-12-14',
        tasks: [{ id: 'tsk_1', wbs: '2.2', name: '统一网关联调' }],
        projectId: 'prj_1001',
        projectName: '华东智造数字化中枢',
        userName: '林清',
        loading: false,
        error: '',
        canWrite: true,
        canApprove: false,
        submitting: false,
        permissionSet: createPermissionSet([PM_PERMISSIONS.TIMESHEET_READ, PM_PERMISSIONS.TIMESHEET_WRITE])
      }
    })
    await fireEvent.click(screen.getByText('提交'))
    expect(emitted().submit).toBeTruthy()
    expect(emitted().submit[0][0].id).toBe('ts_3')
  })

  it('空周展示空态说明', () => {
    render(TimesheetView, {
      props: {
        entries: [],
        weekStart: '2026-12-14',
        tasks: [],
        projectId: 'prj_1001',
        projectName: '华东智造数字化中枢',
        userName: '沈珂',
        loading: false,
        error: '',
        canWrite: true,
        canApprove: true,
        submitting: false,
        permissionSet: createPermissionSet(Object.values(PM_PERMISSIONS))
      }
    })
    expect(screen.getByText('本周暂无工时记录')).toBeInTheDocument()
    expect(screen.getByText('本周暂无工时记录，可切换周次查看历史。')).toBeInTheDocument()
  })
})
