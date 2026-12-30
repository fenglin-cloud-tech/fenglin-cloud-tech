import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import EmployeeDetail from '../EmployeeDetail.vue'

const detail = {
  employee: {
    id: 'emp_1004',
    name: '刘洋',
    employeeNo: 'FL2026014',
    gender: '男',
    phone: '13800138004',
    email: 'liuyang@fenglin.demo',
    workLocation: '上海',
    status: 'PROBATION',
    positionName: '测试工程师'
  },
  employment: {
    departmentName: '质量保障部',
    departmentPath: '丰麟云创示范集团 / 研发中心 / 质量保障部',
    positionName: '测试工程师',
    level: 'P5',
    managerName: '陈立',
    hireDate: '2026-10-08',
    regularDate: '—',
    employmentType: '全职',
    workLocation: '上海',
    tenureMonths: 2
  },
  contract: {
    contractNo: 'HT-2026-0142',
    type: '固定期限',
    startDate: '2026-10-08',
    endDate: '2029-10-07',
    signCount: 1,
    status: '履行中'
  },
  timeline: [
    {
      id: 'tl_1',
      at: '2026-10-08',
      title: '入职报到',
      detail: '入职 质量保障部 · 测试工程师',
      operator: '人力资源部'
    }
  ],
  movements: [
    {
      id: 'mv_1',
      type: 'ONBOARD',
      effectiveDate: '2026-10-08',
      fromDepartment: '—',
      toDepartment: '质量保障部',
      fromPosition: '—',
      toPosition: '测试工程师',
      operator: '人力资源部',
      remark: '新员工入职'
    }
  ]
}

describe('员工详情', () => {
  it('展示基本信息、任职、合同、时间线与入转调离记录', () => {
    render(EmployeeDetail, { props: { detail, canWrite: true, canOffboard: false } })

    expect(screen.getByRole('heading', { name: '基本信息' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '任职信息' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '合同信息' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '员工时间线' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '入转调离记录' })).toBeInTheDocument()
    expect(screen.getByText('HT-2026-0142')).toBeInTheDocument()
    expect(screen.getByText('试用期')).toBeInTheDocument()
    expect(screen.getByText('入职')).toBeInTheDocument()
    expect(screen.getByText('新员工入职')).toBeInTheDocument()
  })

  it('按权限控制转正、调岗与离职按钮', async () => {
    const { emitted } = render(EmployeeDetail, {
      props: { detail, canWrite: true, canOffboard: false }
    })
    expect(screen.getByRole('button', { name: '办理转正' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '办理调岗' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '办理离职' })).not.toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: '办理转正' }))
    expect(emitted().action[0]).toEqual(['regularize'])
  })

  it('具备离职权限时展示离职入口，员工自助视图隐藏返回按钮', () => {
    render(EmployeeDetail, {
      props: { detail, canWrite: false, canOffboard: true, selfMode: true }
    })
    expect(screen.getByRole('button', { name: '办理离职' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '办理调岗' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '返回花名册' })).not.toBeInTheDocument()
  })

  it('加载失败展示错误态并支持重试', async () => {
    const { emitted } = render(EmployeeDetail, {
      props: { detail: null, error: '员工档案服务不可用' }
    })
    expect(screen.getByText('员工档案加载失败')).toBeInTheDocument()
    expect(screen.getByText('员工档案服务不可用')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '重新加载' }))
    expect(emitted().retry).toHaveLength(1)
  })
})
