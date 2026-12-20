import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import PayslipView from '../PayslipView.vue'

const periods = [
  { period: '2026-12', label: '2026年12月', status: 'OPEN' },
  { period: '2026-11', label: '2026年11月', status: 'LOCKED' }
]

const selected = {
  id: 'ps_2026-12_E001',
  period: '2026-12',
  employeeId: 'E001',
  employeeNo: 'FL-2019-0012',
  employeeName: '陈亦然',
  department: '平台研发部',
  position: '高级前端工程师',
  status: 'ISSUED',
  sentAt: '2026-12-09T09:00:00',
  gross: 40300,
  net: 28338.15,
  tax: 6352.6,
  socialPersonal: 2617.65,
  fundPersonal: 2991.6,
  otherDeduction: 0,
  bankName: '招商银行',
  bankAccount: '6214835200198821',
  specialAdditional: 36000,
  rateLabel: '25%',
  earnings: [
    { name: '基本工资', amount: 28000 },
    { name: '岗位津贴', amount: 4500 },
    { name: '绩效奖金', amount: 6000 },
    { name: '加班费', amount: 1200 },
    { name: '综合补贴', amount: 600 }
  ],
  deductions: [
    { name: '养老保险（个人）', amount: 1994.4 },
    { name: '医疗保险（个人）', amount: 498.6 },
    { name: '失业保险（个人）', amount: 124.65 },
    { name: '住房公积金（个人）', amount: 2991.6 },
    { name: '个人所得税', amount: 6352.6 },
    { name: '其他扣款', amount: 0 }
  ]
}

const payslips = [selected]

describe('工资条', () => {
  it('展示收入项、扣款项与实发工资', () => {
    render(PayslipView, {
      props: {
        payslips,
        selected,
        period: '2026-12',
        periods,
        canExport: true
      }
    })

    expect(screen.getByText('丰麟云创科技有限公司')).toBeInTheDocument()
    expect(screen.getByText('收入项')).toBeInTheDocument()
    expect(screen.getByText('扣款项')).toBeInTheDocument()
    expect(screen.getByText('基本工资')).toBeInTheDocument()
    expect(screen.getByText('个人所得税')).toBeInTheDocument()
    expect(screen.getByText('实发工资')).toBeInTheDocument()
    expect(screen.getAllByText('¥28,338.15').length).toBeGreaterThan(0)
    expect(screen.getByText('招商银行')).toBeInTheDocument()
  })

  it('员工自助模式不展示员工筛选，且仅导出本人工资条', async () => {
    const { emitted } = render(PayslipView, {
      props: {
        payslips,
        selected,
        period: '2026-12',
        periods,
        isSelfService: true,
        canExport: true
      }
    })

    expect(screen.queryByLabelText('选择员工')).not.toBeInTheDocument()
    expect(screen.getByText('员工自助 · 仅本人工资条')).toBeInTheDocument()

    await fireEvent.click(screen.getByText('导出本条'))
    expect(emitted().export[0]).toEqual(['E001'])
  })

  it('HR 模式按员工筛选并触发查询事件', async () => {
    const { emitted } = render(PayslipView, {
      props: {
        payslips,
        selected,
        period: '2026-12',
        periods,
        employeeId: 'E001',
        employeeOptions: [
          { id: 'E001', name: '陈亦然', department: '平台研发部' },
          { id: 'E002', name: '林知夏', department: '财务中心' }
        ]
      }
    })

    await fireEvent.update(screen.getByLabelText('选择员工'), 'E002')
    expect(emitted()['employee-change'][0]).toEqual(['E002'])
  })
})
