import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import MemberListView from './MemberListView.vue'
import { CRM_PERMISSIONS } from '../../constants'

const member = {
  id: 'mem_8001',
  no: 'MBR-2024-1001',
  name: '顾清欢',
  phone: '138-1024-8801',
  email: 'gu.qh@example.com',
  level: 'GOLD',
  status: 'ACTIVE',
  points: 12800,
  totalSpend: 86000,
  orderCount: 12,
  campaignCount: 2,
  convertedCampaignCount: 1,
  region: '华东 · 上海',
  owner: '林清',
  lastActiveAt: '2026-12-17T10:20:00'
}

const summary = {
  total: 10,
  active: 7,
  inactive: 2,
  frozen: 1,
  highLevel: 5,
  points: 104000,
  totalSpend: 823000,
  avgSpend: 82300
}

function renderList({ write = true } = {}) {
  return render(MemberListView, {
    props: {
      items: [member],
      total: 1,
      page: 1,
      size: 10,
      loading: false,
      error: '',
      filters: { keyword: '', level: 'ALL', status: 'ALL' },
      summary,
      actions: {
        create: { visible: write, allowed: true, reason: write ? '' : '缺少会员维护权限 crm:member:write' }
      },
      permissionNotes: write
        ? []
        : [{ permission: CRM_PERMISSIONS.MEMBER_WRITE, label: '维护会员档案与积分调整' }]
    }
  })
}

describe('MemberListView 会员档案', () => {
  it('渲染会员等级、积分与消费指标', () => {
    renderList()
    expect(screen.getByText('顾清欢')).toBeInTheDocument()
    expect(screen.getByText('MBR-2024-1001 · 林清')).toBeInTheDocument()
    expect(screen.getAllByText('黄金会员').length).toBeGreaterThan(0)
    expect(screen.getAllByText('活跃').length).toBeGreaterThan(0)
    expect(screen.getByText('12,800')).toBeInTheDocument()
    expect(screen.getByText('¥86,000.00')).toBeInTheDocument()
    expect(screen.getByText('12 单 / 2 活动')).toBeInTheDocument()
  })

  it('无会员维护权限时隐藏新建入口并说明原因', () => {
    renderList({ write: false })
    expect(screen.queryByRole('button', { name: '+ 新建会员' })).toBeNull()
    expect(screen.getByText('无会员维护权限 · 仅可查看')).toBeInTheDocument()
    expect(screen.getByText('会员操作已按权限收起')).toBeInTheDocument()
    expect(screen.getByText(/crm:member:write/)).toBeInTheDocument()
  })

  it('点击会员姓名发出详情事件', async () => {
    const { emitted } = renderList()
    await fireEvent.click(screen.getByText('顾清欢'))
    expect(emitted().view).toBeTruthy()
    expect(emitted().view[0][0].id).toBe('mem_8001')
  })

  it('空数据展示空态', () => {
    render(MemberListView, {
      props: {
        items: [],
        total: 0,
        page: 1,
        size: 10,
        loading: false,
        error: '',
        filters: { keyword: '', level: 'ALL', status: 'ALL' },
        summary: null,
        actions: {},
        permissionNotes: []
      }
    })
    expect(screen.getByText('没有符合条件的会员')).toBeInTheDocument()
  })
})
