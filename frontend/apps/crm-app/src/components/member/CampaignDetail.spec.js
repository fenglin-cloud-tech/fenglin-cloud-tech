import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import CampaignDetail from './CampaignDetail.vue'

const campaign = {
  id: 'cmp_9201',
  no: 'CMP-2026-0201',
  name: '双十二会员狂欢',
  type: 'PROMOTION',
  status: 'LAUNCHED',
  channel: 'WECHAT',
  owner: '林清',
  segmentId: 'seg_9101',
  segmentName: '高价值复购客群',
  startDate: '2026-12-06',
  endDate: '2026-12-26',
  goal: '核心会员复购率提升 15%',
  budget: 80000,
  cost: 52000,
  revenue: 386000,
  orderCount: 96,
  leadCount: 42,
  memberCount: 68,
  convertedCount: 18,
  roi: 6.42,
  conversionRate: 0.41,
  remainingBudget: 28000,
  metrics: {
    budget: 80000,
    cost: 52000,
    revenue: 386000,
    orderCount: 96,
    leadCount: 42,
    memberCount: 68,
    convertedCount: 18,
    roi: 6.42,
    conversionRate: 0.41,
    remainingBudget: 28000
  },
  segment: {
    id: 'seg_9101',
    name: '高价值复购客群',
    description: '金卡及以上、累计消费 5 万元以上的核心会员。',
    memberCount: 68,
    criteria: { levels: ['GOLD', 'PLATINUM'], tags: ['高复购'], minSpend: 50000, lastActiveDays: 90 }
  },
  members: [
    {
      id: 'cmpm_1',
      memberId: 'mem_8001',
      memberName: '顾清欢',
      memberNo: 'MBR-2024-1001',
      level: 'GOLD',
      status: 'CONVERTED',
      channel: 'WECHAT',
      joinedAt: '2026-12-06',
      convertedAt: '2026-12-08',
      revenue: 3860
    }
  ]
}

const actions = { campaign: { visible: true, allowed: true, reason: '' } }

describe('CampaignDetail 营销活动与 ROI', () => {
  it('渲染 ROI、转化率与活动成员', () => {
    render(CampaignDetail, { props: { campaign, loading: false, error: '', actions } })
    expect(screen.getByText('双十二会员狂欢')).toBeInTheDocument()
    expect(screen.getByText('642%')).toBeInTheDocument()
    expect(screen.getByText('41.0%')).toBeInTheDocument()
    expect(screen.getByText('¥386,000.00')).toBeInTheDocument()
    expect(screen.getByText('顾清欢')).toBeInTheDocument()
    expect(screen.getByText('¥3,860.00')).toBeInTheDocument()
    expect(screen.getByText('高价值复购客群')).toBeInTheDocument()
  })

  it('进行中活动不可重复启动', () => {
    render(CampaignDetail, { props: { campaign, loading: false, error: '', actions } })
    expect(screen.getByRole('button', { name: '启动活动' })).toBeDisabled()
  })

  it('无营销维护权限时隐藏状态操作并说明原因', () => {
    render(CampaignDetail, {
      props: {
        campaign,
        loading: false,
        error: '',
        actions: { campaign: { visible: false, allowed: false, reason: '缺少营销维护权限 crm:campaign:write' } }
      }
    })
    expect(screen.queryByRole('button', { name: '启动活动' })).toBeNull()
    expect(screen.getByText(/crm:campaign:write/)).toBeInTheDocument()
  })

  it('草稿活动点击启动发出状态变更事件', async () => {
    const { emitted } = render(CampaignDetail, {
      props: { campaign: { ...campaign, status: 'DRAFT' }, loading: false, error: '', actions }
    })
    await fireEvent.click(screen.getByRole('button', { name: '启动活动' }))
    expect(emitted()['status-change'][0][0]).toBe('LAUNCHED')
  })
})
