import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import PayrollWizardView from '../PayrollWizardView.vue'

const periods = [
  { period: '2026-12', label: '2026年12月', status: 'OPEN', payDate: '2026-12-25', attendanceClosed: true },
  { period: '2026-11', label: '2026年11月', status: 'LOCKED', payDate: '2026-11-25', attendanceClosed: true }
]

const rows = [
  { id: 'pr_1', employeeId: 'E001', employeeNo: 'FL-2019-0012', name: '陈亦然', department: '平台研发部', gross: 40300, socialPersonal: 2617.65, fundPersonal: 2991.6, tax: 6352.6, net: 28338.15 },
  { id: 'pr_2', employeeId: 'E002', employeeNo: 'FL-2018-0007', name: '林知夏', department: '财务中心', gross: 30500, socialPersonal: 2310, fundPersonal: 2640, tax: 3710, net: 21840 }
]

const checks = [
  { key: 'headcount', label: '人员范围', detail: '12 名计薪员工', status: 'ok' },
  { key: 'bank', label: '银行卡信息', detail: '12 张工资卡有效', status: 'ok' },
  { key: 'tax', label: '专项附加扣除', detail: '1 人未确认专项附加扣除', status: 'warn' }
]

function run(status = 'DRAFT') {
  return {
    id: 'run_2026_12',
    period: '2026-12',
    status,
    headcount: 12,
    gross: 295200,
    net: 219176.4,
    tax: 30286.85,
    operator: '林知夏',
    approver: status === 'APPROVED' || status === 'LOCKED' ? '周敏' : '',
    calculatedAt: '2026-12-05T16:20:00',
    approvedAt: status === 'APPROVED' || status === 'LOCKED' ? '2026-12-08T10:05:00' : '',
    lockedAt: status === 'LOCKED' ? '2026-12-09T14:30:00' : ''
  }
}

describe('算薪向导', () => {
  it('展示批次概览、步骤与试算预览，并可提交审批', async () => {
    const { emitted } = render(PayrollWizardView, {
      props: {
        periods,
        period: '2026-12',
        run: run('DRAFT'),
        rows,
        checks,
        canRun: true,
        canApprove: true,
        approverName: '周敏'
      }
    })

    expect(screen.getByText('2026年12月 薪酬核算')).toBeInTheDocument()
    expect(screen.getByText('批次概览')).toBeInTheDocument()
    expect(screen.getByText('应发合计')).toBeInTheDocument()
    expect(screen.getByText('陈亦然')).toBeInTheDocument()
    expect(screen.getByText('专项附加扣除')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: '提交审批' }))
    expect(emitted().action[0][0]).toBe('submit')
    expect(emitted().action[0][1]).toMatchObject({ approver: '周敏' })
  })

  it('待审批批次允许审批通过', async () => {
    const { emitted } = render(PayrollWizardView, {
      props: {
        periods,
        period: '2026-12',
        run: run('PENDING_APPROVAL'),
        rows,
        checks,
        canRun: true,
        canApprove: true,
        approverName: '周敏'
      }
    })

    expect(screen.getByText('审批意见')).toBeInTheDocument()
    await fireEvent.click(screen.getByText('审批通过'))
    expect(emitted().action[0][0]).toBe('approve')
  })

  it('锁定后不再展示主操作并提示不可修改', () => {
    render(PayrollWizardView, {
      props: {
        periods,
        period: '2026-12',
        run: run('LOCKED'),
        rows,
        checks,
        canRun: true,
        canApprove: true
      }
    })

    expect(screen.getByText('本期已锁定')).toBeInTheDocument()
    expect(screen.getByText(/不可再修改/)).toBeInTheDocument()
  })

  it('无操作权限时禁用主按钮', () => {
    render(PayrollWizardView, {
      props: {
        periods,
        period: '2026-12',
        run: run('PENDING_APPROVAL'),
        rows,
        checks,
        canRun: true,
        canApprove: false
      }
    })

    expect(screen.getByText('审批通过').closest('button')).toBeDisabled()
    expect(screen.getByText('当前角色无此步骤操作权限')).toBeInTheDocument()
  })
})
