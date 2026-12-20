import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/vue'
import ContractDetail from '../ContractDetail.vue'
import { GRC_PERMISSIONS } from '../../constants'
import { addDays, today } from '../../format'

const contract = {
  id: 'ctr_001',
  contractNo: 'CR-2026-001',
  name: '智能制造产线升级项目销售合同',
  type: 'SALES',
  typeLabel: '销售合同',
  status: 'ACTIVE',
  owner: '陈涛',
  department: '智能制造事业部',
  counterpartyName: '华东智造股份有限公司',
  amount: 3860000,
  signDate: addDays(today(), -168),
  effectiveDate: addDays(today(), -160),
  expireDate: addDays(today(), 12),
  autoRenew: false,
  templateName: '标准销售合同（设备类）',
  updatedAt: `${today()}T10:00:00`,
  remark: '战略客户年度合同',
  clauses: [
    {
      id: 'cl_001',
      code: 'CL-001',
      title: '合同标的与交付',
      risk: 'MEDIUM',
      riskLabel: '中风险',
      content: '乙方应按照附件交付清单完成交付。'
    }
  ],
  approvals: [
    { id: 'ap_1', node: '商务初审', approver: '陈涛', status: 'APPROVED', comment: '同意', at: `${today()}T09:00:00` }
  ],
  signatures: [
    { id: 'sg_1', party: '丰麟云创科技有限公司', signer: '周敏', method: 'ESIGN', status: 'SIGNED', signedAt: `${today()}T10:00:00` },
    { id: 'sg_2', party: '华东智造股份有限公司', signer: '王海峰', method: 'ESIGN', status: 'SIGNED', signedAt: `${today()}T11:00:00` }
  ],
  milestones: [
    { id: 'ms_1', name: '合同签署与生效', plannedDate: addDays(today(), -90), actualDate: addDays(today(), -88), status: 'DONE', owner: '陈涛', amount: 0, remark: '双方完成电子签章' }
  ],
  changes: [
    { id: 'chg_1', type: 'CHANGE', summary: '追加视觉检测工位', oldAmount: 3560000, newAmount: 3860000, oldExpireDate: '', newExpireDate: '', operator: '陈涛', at: `${today()}T12:00:00`, remark: '' }
  ],
  attachments: [
    { id: 'att_1', name: 'CR-2026-001-合同正文.pdf', size: '1.2 MB', type: 'pdf' }
  ],
  timeline: [
    { id: 'tl_1', at: `${today()}T12:00:00`, type: 'CHANGE', title: '合同变更', operator: '陈涛', detail: '追加视觉检测工位' },
    { id: 'tl_2', at: `${today()}T10:00:00`, type: 'SIGN', title: '双方签署完成', operator: '周敏', detail: '电子签章完成' }
  ]
}

const FULL = [
  GRC_PERMISSIONS.READ,
  GRC_PERMISSIONS.CONTRACT_WRITE,
  GRC_PERMISSIONS.CONTRACT_APPROVE,
  GRC_PERMISSIONS.CONTRACT_SIGN,
  GRC_PERMISSIONS.CONTRACT_ARCHIVE
]

describe('合同详情', () => {
  it('展示基本信息、条款、审批、签署、里程碑、时间线与附件', () => {
    render(ContractDetail, {
      props: { contract, loading: false, error: '', can: permission => FULL.includes(permission) }
    })

    expect(screen.getByRole('heading', { name: '基本信息' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '合同条款' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '审批记录' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '签署记录' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '履约里程碑' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '变更 / 续签 / 终止' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '附件' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '全生命周期时间线' })).toBeInTheDocument()

    expect(screen.getByText('CR-2026-001-合同正文.pdf')).toBeInTheDocument()
    expect(screen.getAllByText('追加视觉检测工位').length).toBeGreaterThan(0)
    expect(screen.getAllByText(/¥3,860,000.00/).length).toBeGreaterThan(0)
  })

  it('有写权限时可发起变更、续签与归档，越权动作按状态禁用', () => {
    render(ContractDetail, {
      props: { contract, loading: false, error: '', can: permission => FULL.includes(permission) }
    })

    expect(screen.getByRole('button', { name: '变更' })).toBeEnabled()
    expect(screen.getByRole('button', { name: '续签' })).toBeEnabled()
    expect(screen.getByRole('button', { name: '编辑合同' })).toBeDisabled()
    expect(screen.getByRole('button', { name: '归档' })).toBeEnabled()
    expect(screen.getByRole('button', { name: '签署' })).toBeDisabled()
  })

  it('只读角色隐藏全部业务动作', () => {
    render(ContractDetail, {
      props: {
        contract,
        loading: false,
        error: '',
        can: permission => permission === GRC_PERMISSIONS.READ
      }
    })

    expect(screen.queryByRole('button', { name: '变更' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '编辑合同' })).not.toBeInTheDocument()
    expect(screen.getByText('当前角色仅可查看合同档案')).toBeInTheDocument()
  })
})
