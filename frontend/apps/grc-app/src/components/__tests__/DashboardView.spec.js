import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/vue'
import DashboardView from '../DashboardView.vue'

const overview = {
  totals: {
    count: 18,
    activeCount: 7,
    pendingApprovalCount: 2,
    expiringCount: 3,
    amount: 26860000,
    signPendingCount: 1,
    archivedCount: 1
  },
  byType: [
    { type: 'SALES', name: '销售合同', count: 7, amount: 16010000, ratio: 0.39 },
    { type: 'SERVICE', name: '服务合同', count: 5, amount: 2940000, ratio: 0.28 }
  ],
  byStatus: [
    { status: 'ACTIVE', name: '执行中', count: 7, ratio: 0.39 },
    { status: 'PENDING_APPROVAL', name: '待审批', count: 2, ratio: 0.11 }
  ],
  expiringContracts: [
    {
      contractId: 'ctr_001',
      contractNo: 'CR-2026-001',
      name: '智能制造产线升级项目销售合同',
      counterpartyName: '华东智造股份有限公司',
      owner: '陈涛',
      amount: 3860000,
      expireDate: '2026-12-30',
      daysRemaining: 12,
      status: 'ACTIVE'
    }
  ],
  recentActivities: [
    {
      id: 'tl_1',
      contractId: 'ctr_001',
      contractNo: 'CR-2026-001',
      contractName: '智能制造产线升级项目销售合同',
      at: '2026-12-18T10:00:00',
      type: 'CHANGE',
      title: '合同变更',
      operator: '陈涛',
      detail: '追加视觉检测工位'
    }
  ]
}

describe('合同看板', () => {
  it('展示五项核心指标与到期合同', () => {
    render(DashboardView, { props: { overview, loading: false, error: '' } })

    expect(screen.getByText('合同总数')).toBeInTheDocument()
    expect(screen.getAllByText('执行中').length).toBeGreaterThan(0)
    expect(screen.getAllByText('待审批').length).toBeGreaterThan(0)
    expect(screen.getByText('即将到期')).toBeInTheDocument()
    expect(screen.getByText('在管合同金额')).toBeInTheDocument()
    expect(screen.getByText('智能制造产线升级项目销售合同')).toBeInTheDocument()
    expect(screen.getByText('剩余 12 天')).toBeInTheDocument()
    expect(screen.getByText('合同类型分布')).toBeInTheDocument()
    expect(screen.getByText('最近合同动态')).toBeInTheDocument()
  })
})
