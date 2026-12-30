import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import PayrollTableView from '../PayrollTableView.vue'

const departments = [
  { id: 'd_rd', name: '平台研发部' },
  { id: 'd_fin', name: '财务中心' }
]

const rows = [
  { id: 'pr_1', employeeId: 'E001', employeeNo: 'FL-2019-0012', name: '陈亦然', departmentId: 'd_rd', department: '平台研发部', position: '高级前端工程师', gross: 40300, socialPersonal: 2617.65, fundPersonal: 2991.6, tax: 6352.6, otherDeduction: 0, net: 28338.15, bankName: '招商银行', bankAccount: '6214835200198821', accountStatus: 'VALID' },
  { id: 'pr_2', employeeId: 'E002', employeeNo: 'FL-2018-0007', name: '林知夏', departmentId: 'd_fin', department: '财务中心', position: '薪酬绩效主管', gross: 30500, socialPersonal: 2310, fundPersonal: 2640, tax: 3710, otherDeduction: 120, net: 21720, bankName: '中国工商银行', bankAccount: '6222021200097745', accountStatus: 'VALID' }
]

const run = { id: 'run_2026_12', period: '2026-12', status: 'DRAFT' }

describe('工资表', () => {
  it('展示汇总、逐人应发扣款实发与合计行', () => {
    render(PayrollTableView, {
      props: {
        rows,
        run,
        period: '2026-12',
        departments,
        filters: { department: 'ALL', keyword: '' }
      }
    })

    expect(screen.getByText('计薪人数')).toBeInTheDocument()
    expect(screen.getByText('应发合计')).toBeInTheDocument()
    expect(screen.getByText('实发合计')).toBeInTheDocument()
    expect(screen.getByText('陈亦然')).toBeInTheDocument()
    expect(screen.getByText('林知夏')).toBeInTheDocument()
    expect(screen.getByText('40,300.00')).toBeInTheDocument()
    expect(screen.getByText('28,338.15')).toBeInTheDocument()
    expect(screen.getByText('合计 · 2 人')).toBeInTheDocument()
    expect(screen.getByText('草稿')).toBeInTheDocument()
  })

  it('按部门筛选时向上抛出查询条件', async () => {
    const { emitted } = render(PayrollTableView, {
      props: {
        rows,
        run,
        period: '2026-12',
        departments,
        filters: { department: 'ALL', keyword: '' }
      }
    })

    await fireEvent.click(screen.getByRole('button', { name: /平台研发部/ }))
    expect(emitted().search[0][0]).toEqual({ department: 'd_rd', keyword: '' })
  })
})
