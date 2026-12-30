import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import ContractListView from '../ContractListView.vue'

const items = [
  {
    id: 'ctr_001',
    contractNo: 'CR-2026-001',
    name: '智能制造产线升级项目销售合同',
    type: 'SALES',
    typeLabel: '销售合同',
    status: 'ACTIVE',
    counterpartyId: 'cp_001',
    counterpartyName: '华东智造股份有限公司',
    owner: '陈涛',
    department: '智能制造事业部',
    amount: 3860000,
    expireDate: '2026-12-30',
    templateName: '标准销售合同（设备类）'
  },
  {
    id: 'ctr_002',
    contractNo: 'CR-2026-002',
    name: '云平台年度运维服务合同',
    type: 'SERVICE',
    typeLabel: '服务合同',
    status: 'PENDING_APPROVAL',
    counterpartyId: 'cp_002',
    counterpartyName: '云启数科（杭州）有限公司',
    owner: '李思',
    department: '信息技术中心',
    amount: 1280000,
    expireDate: '2027-06-30',
    templateName: '服务采购合同（运维类）'
  }
]

const props = {
  items,
  total: 18,
  page: 1,
  size: 10,
  loading: false,
  error: '',
  filters: {},
  counterparties: [
    { id: 'cp_001', name: '华东智造股份有限公司' },
    { id: 'cp_002', name: '云启数科（杭州）有限公司' }
  ],
  summary: { count: 18, amount: 26860000 },
  canWrite: true
}

describe('合同列表', () => {
  it('展示合同行、金额与分页信息', () => {
    render(ContractListView, { props })

    expect(screen.getByLabelText('合同列表')).toBeInTheDocument()
    expect(screen.getByText('CR-2026-001')).toBeInTheDocument()
    expect(screen.getByText('智能制造产线升级项目销售合同')).toBeInTheDocument()
    expect(screen.getAllByText('华东智造股份有限公司').length).toBeGreaterThan(0)
    expect(screen.getByText('¥3,860,000.00')).toBeInTheDocument()
    expect(screen.getByText('第 1-10 项 / 共 18 份')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '起草合同' })).toBeInTheDocument()
  })

  it('查询时携带类型、状态、相对方与到期日筛选', async () => {
    const { emitted } = render(ContractListView, { props })

    await fireEvent.update(screen.getByLabelText('合同关键词'), '云平台')
    await fireEvent.update(screen.getByLabelText('合同类型'), 'SERVICE')
    await fireEvent.update(screen.getByLabelText('合同状态'), 'PENDING_APPROVAL')
    await fireEvent.update(screen.getByLabelText('相对方'), 'cp_002')
    await fireEvent.update(screen.getByLabelText('到期日起'), '2026-12-01')
    await fireEvent.update(screen.getByLabelText('到期日止'), '2027-12-31')
    await fireEvent.click(screen.getByRole('button', { name: '查询' }))

    const events = emitted().search
    const payload = events[events.length - 1][0]
    expect(payload).toMatchObject({
      keyword: '云平台',
      type: 'SERVICE',
      status: 'PENDING_APPROVAL',
      counterpartyId: 'cp_002',
      expireFrom: '2026-12-01',
      expireTo: '2027-12-31'
    })
  })

  it('点击行与详情链接发出查看事件', async () => {
    const { emitted } = render(ContractListView, { props })
    await fireEvent.click(screen.getByText('CR-2026-002'))
    expect(emitted().view[0]).toEqual(['ctr_002'])
  })
})
