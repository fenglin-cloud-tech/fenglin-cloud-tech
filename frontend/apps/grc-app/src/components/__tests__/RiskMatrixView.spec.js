import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import RiskMatrixView from '../audit/RiskMatrixView.vue'
import { createPermissionSet } from '../../permissions'
import { GRC_PERMISSIONS } from '../../constants'

const risks = [
  {
    code: 'AR-01',
    name: '采购付款审批绕过',
    process: '采购到付款',
    department: '采购中心',
    likelihood: 4,
    impact: 5,
    inherentScore: 20,
    residualScore: 12,
    level: 'HIGH',
    levelLabel: '高风险',
    owner: '陈国栋',
    controlCount: 4
  },
  {
    code: 'AR-02',
    name: '收入确认跨期',
    process: '收入与应收',
    department: '财务共享中心',
    likelihood: 3,
    impact: 5,
    inherentScore: 15,
    residualScore: 8,
    level: 'MEDIUM',
    levelLabel: '中风险',
    owner: '李思',
    controlCount: 5
  }
]

function setup() {
  const permissionSet = createPermissionSet([GRC_PERMISSIONS.AUDIT_READ])
  const client = { auditRisks: vi.fn().mockResolvedValue(risks) }
  render(RiskMatrixView, {
    global: {
      provide: { grc: { client, permissionSet, showToast: vi.fn(), userName: '张审计' } }
    }
  })
  return { client }
}

describe('审计风险矩阵', () => {
  it('按可能性与影响渲染 5×5 矩阵与风险明细', async () => {
    setup()
    expect(await screen.findByLabelText('风险矩阵')).toBeInTheDocument()
    expect(screen.getByLabelText('可能性 4 影响 5，1 项风险')).toBeInTheDocument()
    expect(screen.getByLabelText('可能性 1 影响 1，0 项风险')).toBeInTheDocument()
    expect(screen.getByText('采购付款审批绕过')).toBeInTheDocument()
    expect(screen.getAllByText('收入与应收').length).toBeGreaterThan(0)
  })

  it('点击矩阵单元格按区间筛选风险明细', async () => {
    setup()
    await screen.findByText('采购付款审批绕过')
    await fireEvent.click(screen.getByLabelText('可能性 4 影响 5，1 项风险'))
    expect(screen.getByText('清除矩阵筛选（4 × 5）')).toBeInTheDocument()
    expect(screen.getByText('采购付款审批绕过')).toBeInTheDocument()
    expect(screen.queryByText('收入确认跨期')).not.toBeInTheDocument()
  })
})
