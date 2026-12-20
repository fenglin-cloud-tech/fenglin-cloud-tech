import { describe, expect, it } from 'vitest'
import { createMockState, createMockTransport } from '../transport'

function lifecycle() {
  const transport = createMockTransport(createMockState())
  const run = transport.handle('/api/pay/payroll/runs?period=2026-12').items[0]
  transport.handle(`/api/pay/payroll/runs/${run.id}/submit`, { method: 'POST', body: {} })
  transport.handle(`/api/pay/payroll/runs/${run.id}/approve`, {
    method: 'POST',
    body: { comment: '同意发放', approver: '周敏' }
  })
  transport.handle(`/api/pay/payroll/runs/${run.id}/lock`, { method: 'POST', body: {} })
  return transport
}

describe('薪酬演示数据服务', () => {
  it('看板与工资表口径一致', () => {
    const transport = createMockTransport(createMockState())
    const dashboard = transport.handle('/api/pay/dashboard?period=2026-12')
    const run = transport.handle('/api/pay/payroll/runs?period=2026-12').items[0]
    const rows = transport.handle(`/api/pay/payroll/runs/${run.id}/rows`).items

    expect(dashboard.totals.headcount).toBe(12)
    expect(dashboard.totals.gross).toBeCloseTo(rows.reduce((sum, row) => sum + row.gross, 0), 2)
    expect(dashboard.totals.net).toBeCloseTo(rows.reduce((sum, row) => sum + row.net, 0), 2)
    expect(dashboard.byDepartment.length).toBeGreaterThan(0)
  })

  it('支持薪资档案编辑并重算试算数据', () => {
    const transport = createMockTransport(createMockState())
    const updated = transport.handle('/api/pay/employees/E001/salary', {
      method: 'PUT',
      body: { baseSalary: 30000, specialAdditional: 3500 }
    })
    expect(updated.baseSalary).toBe(30000)
    expect(updated.specialAdditional).toBe(3500)

    const run = transport.handle('/api/pay/payroll/runs?period=2026-12').items[0]
    const rows = transport.handle(`/api/pay/payroll/runs/${run.id}/rows`).items
    expect(rows.find(row => row.employeeId === 'E001').baseSalary).toBe(30000)
  })

  it('完成提交、审批与锁定后工资条与代发文件可用', () => {
    const transport = lifecycle()
    const runs = transport.handle('/api/pay/payroll/runs?period=2026-12').items
    expect(runs[0].status).toBe('LOCKED')
    expect(runs[0].approver).toBe('周敏')

    const payslips = transport.handle('/api/pay/payslips?period=2026-12&employeeId=E001').items
    expect(payslips).toHaveLength(1)
    expect(payslips[0].employeeName).toBe('陈亦然')
    expect(payslips[0].status).toBe('ISSUED')

    const csv = transport.handle('/api/pay/payslips/export?period=2026-12')
    expect(csv.fileName).toContain('工资条_2026-12')
    expect(csv.content).toContain('员工编号')
    expect(csv.content).toContain('陈亦然')

    const batch = transport.handle('/api/pay/bank-files', {
      method: 'POST',
      body: { period: '2026-12', bank: '招商银行' }
    })
    expect(batch.status).toBe('GENERATED')
    expect(batch.accountCount).toBe(12)

    const file = transport.handle(`/api/pay/bank-files/${batch.id}/download`)
    expect(file.content).toContain('代发金额')
    expect(file.content).toContain('陈亦然')
  })

  it('员工只能按本人编号获取工资条', () => {
    const transport = lifecycle()
    const own = transport.handle('/api/pay/payslips?period=2026-12&employeeId=E001').items
    const others = transport.handle('/api/pay/payslips?period=2026-12&employeeId=E002').items
    expect(own[0].employeeId).toBe('E001')
    expect(others[0].employeeId).toBe('E002')
    expect(own.map(item => item.employeeId)).not.toContain('E002')
  })
})
