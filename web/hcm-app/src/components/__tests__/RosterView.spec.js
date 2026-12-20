import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, within } from '@testing-library/vue'
import RosterView from '../RosterView.vue'

const employees = [
  {
    id: 'emp_1001',
    name: '张三',
    employeeNo: 'FL2021001',
    departmentName: '平台研发部',
    positionName: '高级前端工程师',
    status: 'ACTIVE',
    hireDate: '2021-03-15'
  },
  {
    id: 'emp_1016',
    name: '林悦',
    employeeNo: 'FL2026016',
    departmentName: '平台研发部',
    positionName: '后端工程师',
    status: 'PROBATION',
    hireDate: '2026-11-03'
  }
]

const departments = [
  { id: 'd_rd_platform', name: '平台研发部', depth: 0 },
  { id: 'd_hr', name: '人力资源部', depth: 0 }
]

const filters = { keyword: '', departmentId: '', status: 'ALL' }

describe('员工花名册', () => {
  it('渲染员工列表、状态与分页信息', () => {
    render(RosterView, {
      props: {
        items: employees,
        total: 26,
        page: 1,
        size: 10,
        departments,
        filters,
        canWrite: true
      }
    })

    expect(screen.getByText('张三')).toBeInTheDocument()
    expect(screen.getByText('FL2021001')).toBeInTheDocument()
    const table = within(screen.getByRole('table'))
    expect(table.getByText('在职')).toBeInTheDocument()
    expect(table.getByText('试用期')).toBeInTheDocument()
    expect(screen.getAllByText('第 1-10 条 / 共 26 条').length).toBeGreaterThan(0)
    expect(screen.getByRole('button', { name: '入职办理' })).toBeInTheDocument()
  })

  it('查询条件回传给父组件并做去空格处理', async () => {
    const onSearch = vi.fn()
    render(RosterView, {
      props: { items: employees, total: 2, page: 1, size: 10, departments, filters, onSearch }
    })

    await fireEvent.update(screen.getByLabelText('搜索员工'), '  张三  ')
    await fireEvent.update(screen.getByLabelText('按部门筛选'), 'd_rd_platform')
    await fireEvent.update(screen.getByLabelText('按状态筛选'), 'ACTIVE')
    await fireEvent.click(screen.getByRole('button', { name: '查询' }))

    expect(onSearch).toHaveBeenCalledWith({
      keyword: '张三',
      departmentId: 'd_rd_platform',
      status: 'ACTIVE'
    })
  })

  it('翻页与空态操作触发对应事件', async () => {
    const onPageChange = vi.fn()
    const onReset = vi.fn()
    const { unmount } = render(RosterView, {
      props: { items: employees, total: 26, page: 2, size: 10, departments, filters, onPageChange }
    })
    await fireEvent.click(screen.getByRole('button', { name: '下一页' }))
    expect(onPageChange).toHaveBeenCalledWith(3)
    unmount()

    render(RosterView, {
      props: { items: [], total: 0, page: 1, size: 10, departments, filters, onReset }
    })
    expect(screen.getByText('没有符合条件的员工')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '清空筛选' }))
    expect(onReset).toHaveBeenCalledTimes(1)
  })

  it('无员工写权限时隐藏入职入口并展示经理范围提示', () => {
    render(RosterView, {
      props: {
        items: employees,
        total: 2,
        page: 1,
        size: 10,
        departments,
        filters: { ...filters, departmentId: 'd_rd_platform' },
        canWrite: false,
        lockedDepartmentId: 'd_rd_platform',
        scopeLabel: '部门经理视角：仅展示「平台研发部」员工'
      }
    })
    expect(screen.queryByRole('button', { name: '入职办理' })).not.toBeInTheDocument()
    expect(screen.getByText('部门经理视角：仅展示「平台研发部」员工')).toBeInTheDocument()
    expect(screen.getByLabelText('按部门筛选')).toBeDisabled()
  })
})
