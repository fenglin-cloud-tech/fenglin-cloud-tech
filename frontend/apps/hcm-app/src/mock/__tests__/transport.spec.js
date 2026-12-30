import { beforeEach, describe, expect, it } from 'vitest'
import { createMockTransport } from '../transport'

let transport

beforeEach(() => {
  transport = createMockTransport(undefined, { delay: 0 })
})

describe('组织人事 mock 接口', () => {
  it('组织树按部门汇总在职人数与编制', async () => {
    const data = await transport.handle('/api/hcm/org/tree')
    expect(data.departments.length).toBeGreaterThan(0)
    const root = data.departments[0]
    expect(root.headcount).toBe(data.totals.headcount)
    expect(root.establishment).toBe(data.totals.establishment)
    expect(data.totals.headcount).toBeGreaterThan(0)
    const rd = root.children.find(item => item.id === 'd_rd')
    expect(rd.children.map(item => item.name)).toContain('平台研发部')
    const total = rd.children.reduce((sum, item) => sum + item.headcount, 0)
    expect(rd.headcount).toBeGreaterThanOrEqual(total)
    expect(rd.positions.length).toBeGreaterThan(0)
  })

  it('花名册支持关键词、部门、状态筛选与分页', async () => {
    const firstPage = await transport.handle('/api/hcm/employees?page=1&size=10')
    expect(firstPage.items).toHaveLength(10)
    expect(firstPage.total).toBeGreaterThan(10)

    const lastPage = await transport.handle('/api/hcm/employees?page=3&size=10')
    expect(lastPage.items.length).toBe(firstPage.total - 20)

    const department = await transport.handle('/api/hcm/employees?departmentId=d_rd_platform&size=50')
    expect(department.total).toBe(5)
    expect(department.items.every(item => item.departmentName === '平台研发部')).toBe(true)

    const probation = await transport.handle('/api/hcm/employees?status=PROBATION&size=50')
    expect(probation.items.every(item => item.status === 'PROBATION')).toBe(true)
    expect(probation.total).toBe(3)

    const keyword = await transport.handle('/api/hcm/employees?keyword=李思')
    expect(keyword.total).toBe(1)
    expect(keyword.items[0].employeeNo).toBe('FL2019009')
  })

  it('员工详情返回任职、合同、时间线与入转调离记录', async () => {
    const detail = await transport.handle('/api/hcm/employees/emp_1001')
    expect(detail.employee.name).toBe('张三')
    expect(detail.employment.departmentPath).toContain('平台研发部')
    expect(detail.contract.contractNo).toBeTruthy()
    expect(detail.timeline.length).toBeGreaterThanOrEqual(2)
    expect(detail.movements[0].type).toBe('REGULARIZE')
  })

  it('入职办理校验必填项并生成待入职员工', async () => {
    await expect(
      transport.handle('/api/hcm/employees', {
        method: 'POST',
        body: { name: '测试员工', phone: '123', email: 'bad-email' }
      })
    ).rejects.toMatchObject({ status: 400 })

    const created = await transport.handle('/api/hcm/employees', {
      method: 'POST',
      body: {
        name: '测试员工',
        phone: '13900000001',
        email: 'tester@fenglin.demo',
        departmentId: 'd_rd_platform',
        positionId: 'p_pf_be',
        hireDate: '2027-01-04',
        employmentType: '全职'
      }
    })
    expect(created.status).toBe('PENDING_ONBOARD')
    expect(created.employeeNo.startsWith('FL2027')).toBe(true)

    const list = await transport.handle('/api/hcm/employees?keyword=测试员工')
    expect(list.total).toBe(1)
  })

  it('转正、调岗、离职会更新员工状态并追加变更记录', async () => {
    const regularized = await transport.handle('/api/hcm/employees/emp_1016/regularize', {
      method: 'POST',
      body: { effectiveDate: '2026-12-20', result: '通过', comment: '试用期考核通过，同意转正' }
    })
    expect(regularized.employee.status).toBe('ACTIVE')
    expect(regularized.employee.regularDate).toBe('2026-12-20')
    expect(regularized.movements.some(item => item.type === 'REGULARIZE' && item.effectiveDate === '2026-12-20')).toBe(true)

    const transferred = await transport.handle('/api/hcm/employees/emp_1001/transfer', {
      method: 'POST',
      body: {
        toDepartmentId: 'd_sales_ka',
        toPositionId: 'p_ka_spec',
        effectiveDate: '2026-12-25',
        reason: '客户成功团队扩编，内部转岗支持'
      }
    })
    expect(transferred.employee.departmentId).toBe('d_sales_ka')
    expect(transferred.employee.positionName).toBe('客户成功专员')
    expect(transferred.movements.some(item => item.type === 'TRANSFER')).toBe(true)

    await expect(
      transport.handle('/api/hcm/employees/emp_1002/offboard', {
        method: 'POST',
        body: { leaveDate: '2026-12-31', reason: '个人原因离职' }
      })
    ).rejects.toMatchObject({ status: 400 })

    const offboarded = await transport.handle('/api/hcm/employees/emp_1002/offboard', {
      method: 'POST',
      body: {
        leaveDate: '2026-12-31',
        type: '主动离职',
        handoverTo: '陈晨',
        reason: '个人职业发展原因，已完成交接'
      }
    })
    expect(offboarded.employee.status).toBe('OFFBOARDED')
    expect(offboarded.movements.some(item => item.type === 'OFFBOARD')).toBe(true)
  })

  it('元数据接口提供表单选项与组织数据', async () => {
    const meta = await transport.handle('/api/hcm/meta/options')
    expect(meta.employeeStatuses.length).toBe(4)
    expect(meta.departments.length).toBeGreaterThan(10)
    expect(meta.positions.every(item => item.departmentId)).toBe(true)
  })
})
