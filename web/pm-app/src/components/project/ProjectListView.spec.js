import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import ProjectListView from './ProjectListView.vue'
import { PM_PERMISSIONS } from '../../constants'

const project = {
  id: 'prj_1001',
  no: 'PRJ-2026-0101',
  name: '华东智造 · 丰麟云枢数字化中枢实施',
  type: 'IMPLEMENTATION',
  customer: '华东智造集团有限公司',
  manager: '林清',
  department: '交付中心',
  status: 'ACTIVE',
  health: 'YELLOW',
  progress: 62,
  contractAmount: 2860000,
  costTotal: 1435400,
  grossMargin: 0.163,
  taskCount: 15,
  doneTaskCount: 4,
  startDate: '2026-09-19',
  endDate: '2027-03-14'
}

const summary = {
  total: 7,
  active: 3,
  pendingApproval: 1,
  atRisk: 2,
  contractAmount: 10540000,
  budgetAmount: 8780000,
  avgProgress: 35
}

function renderList({ canWrite = false, canApprove = false } = {}) {
  return render(ProjectListView, {
    props: {
      items: [project],
      total: 1,
      page: 1,
      size: 10,
      loading: false,
      error: '',
      filters: { keyword: '', status: 'ALL', type: 'ALL', manager: 'ALL' },
      summary,
      canWrite,
      canApprove,
      permissionNotes: canWrite
        ? []
        : [{ permission: PM_PERMISSIONS.PROJECT_WRITE, label: '维护项目与章程' }]
    }
  })
}

describe('ProjectListView 项目台账', () => {
  it('渲染项目、状态、进度与毛利指标', () => {
    renderList({ canWrite: true })
    expect(screen.getByText('华东智造 · 丰麟云枢数字化中枢实施')).toBeInTheDocument()
    expect(screen.getByText('PRJ-2026-0101')).toBeInTheDocument()
    expect(screen.getByText('62% · 完成 4 个任务')).toBeInTheDocument()
    expect(screen.getByText('毛利率 16.3%')).toBeInTheDocument()
    expect(screen.getByText('+ 新建项目')).toBeInTheDocument()
  })

  it('无写权限时隐藏新建入口并说明原因', () => {
    renderList({ canWrite: false })
    expect(screen.queryByText('+ 新建项目')).toBeNull()
    expect(screen.getByText('无新建权限 · 仅可查看')).toBeInTheDocument()
    expect(screen.getByText('立项与计划写操作已按权限收起')).toBeInTheDocument()
    expect(screen.getByText(/pm:project:write/)).toBeInTheDocument()
  })

  it('待审批项目向有审批权限的角色展示审批入口', () => {
    render(ProjectListView, {
      props: {
        items: [{ ...project, status: 'PENDING_APPROVAL' }],
        total: 1,
        page: 1,
        size: 10,
        loading: false,
        error: '',
        filters: { keyword: '', status: 'ALL', type: 'ALL', manager: 'ALL' },
        summary,
        canWrite: true,
        canApprove: true,
        permissionNotes: []
      }
    })
    expect(screen.getByText('审批')).toBeInTheDocument()
  })

  it('点击项目名称发出详情事件', async () => {
    const { emitted } = renderList({ canWrite: true })
    await fireEvent.click(screen.getByText('华东智造 · 丰麟云枢数字化中枢实施'))
    expect(emitted().view).toBeTruthy()
    expect(emitted().view[0][0].id).toBe('prj_1001')
  })

  it('空数据展示空态而不是表格', () => {
    render(ProjectListView, {
      props: {
        items: [],
        total: 0,
        page: 1,
        size: 10,
        loading: false,
        error: '',
        filters: { keyword: '', status: 'ALL', type: 'ALL', manager: 'ALL' },
        summary: null,
        canWrite: false,
        canApprove: false,
        permissionNotes: []
      }
    })
    expect(screen.getByText('没有符合条件的项目')).toBeInTheDocument()
    expect(screen.queryByRole('table')).toBeNull()
  })

  it('加载失败展示错误态并支持重试', async () => {
    const { emitted } = render(ProjectListView, {
      props: {
        items: [],
        total: 0,
        page: 1,
        size: 10,
        loading: false,
        error: '网关超时',
        filters: { keyword: '', status: 'ALL', type: 'ALL', manager: 'ALL' },
        summary: null,
        canWrite: false,
        canApprove: false,
        permissionNotes: []
      }
    })
    expect(screen.getByText('项目台账加载失败')).toBeInTheDocument()
    await fireEvent.click(screen.getByText('重新加载'))
    expect(emitted().retry).toBeTruthy()
  })
})
