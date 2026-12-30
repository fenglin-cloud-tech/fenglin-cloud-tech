import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import AccountListView from './AccountListView.vue'
import { createPermissionSet } from '../../permissions'
import { CRM_PERMISSIONS } from '../../constants'

const account = {
  id: 'acc_1',
  no: 'CUS-2026-0001',
  name: '华东智造集团有限公司',
  industry: 'MANUFACTURE',
  level: 'A',
  status: 'ACTIVE',
  owner: '林清',
  region: '华东 · 苏州',
  contactCount: 3,
  primaryContact: '徐立群',
  healthScore: 92,
  pipelineAmount: 2860000,
  openOpportunityCount: 1,
  contractAmount: 2340000,
  contractCount: 1,
  unpaidAmount: 770000,
  invoiceAmount: 2340000,
  lastActivityAt: '2026-12-16T15:20:00'
}

const summary = {
  total: 9,
  active: 6,
  potential: 2,
  churned: 1,
  highValue: 2,
  pipelineAmount: 9110000,
  contractAmount: 6180000,
  unpaidAmount: 1010000
}

function renderList({ canWrite = false } = {}) {
  return render(AccountListView, {
    props: {
      items: [account],
      total: 1,
      page: 1,
      size: 10,
      loading: false,
      error: '',
      filters: { keyword: '', status: 'ALL', level: 'ALL', industry: 'ALL', owner: 'ALL' },
      summary,
      canWrite,
      permissionNotes: canWrite
        ? []
        : [{ permission: CRM_PERMISSIONS.ACCOUNT_WRITE, label: '维护客户、联系人与标签' }]
    }
  })
}

describe('AccountListView 客户列表', () => {
  it('渲染客户档案与 360 聚合指标', () => {
    renderList({ canWrite: true })
    expect(screen.getByText('华东智造集团有限公司')).toBeInTheDocument()
    expect(screen.getByText('CUS-2026-0001')).toBeInTheDocument()
    expect(screen.getByText('1 个在谈商机')).toBeInTheDocument()
    expect(screen.getByText('健康度 92 / 100')).toBeInTheDocument()
    expect(screen.getByText(/新建客户/)).toBeInTheDocument()
  })

  it('无写权限时隐藏新建入口并说明原因', () => {
    renderList({ canWrite: false })
    expect(screen.queryByRole('button', { name: '+ 新建客户' })).toBeNull()
    expect(screen.getByText('无新建权限 · 仅可查看')).toBeInTheDocument()
    expect(screen.getByText('客户写操作已按权限收起')).toBeInTheDocument()
    expect(screen.getByText(/crm:account:write/)).toBeInTheDocument()
  })

  it('点击客户名称向父组件发出 360 查看事件', async () => {
    const { emitted } = renderList()
    await fireEvent.click(screen.getByText('华东智造集团有限公司'))
    expect(emitted().view).toBeTruthy()
    expect(emitted().view[0][0].id).toBe('acc_1')
  })

  it('空数据时展示空态而不是表格', () => {
    render(AccountListView, {
      props: {
        items: [],
        total: 0,
        page: 1,
        size: 10,
        loading: false,
        error: '',
        filters: { keyword: '', status: 'ALL', level: 'ALL', industry: 'ALL', owner: 'ALL' },
        summary: null,
        canWrite: false,
        permissionNotes: []
      }
    })
    expect(screen.getByText('没有符合条件的客户')).toBeInTheDocument()
    expect(screen.queryByRole('table')).toBeNull()
  })
})
