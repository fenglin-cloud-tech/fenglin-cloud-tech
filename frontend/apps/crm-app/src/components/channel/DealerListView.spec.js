import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import DealerListView from './DealerListView.vue'
import { CRM_PERMISSIONS } from '../../constants'

const dealer = {
  id: 'dlr_9101',
  no: 'DL-2026-9101',
  name: '海岚智能科技（深圳）有限公司',
  region: '华南',
  city: '深圳',
  level: 'SILVER',
  status: 'PENDING',
  admissionStage: 'REVIEWING',
  contact: '曾岚',
  phone: '133-7700-2210',
  owner: '周牧',
  annualTarget: 3600000,
  ytdSales: 0,
  achievementRate: 0,
  rebatePending: 0,
  orderCount: 0,
  inventoryValue: 0
}

const summary = {
  total: 11,
  active: 7,
  pending: 2,
  suspended: 1,
  ytdSales: 28940000,
  rebatePending: 916400,
  avgAchievement: 0.72
}

function renderList({ approve = true } = {}) {
  return render(DealerListView, {
    props: {
      items: [dealer],
      total: 1,
      page: 1,
      size: 10,
      loading: false,
      error: '',
      filters: { keyword: '', status: 'ALL', level: 'ALL' },
      summary,
      actions: {
        create: { visible: true, allowed: true, reason: '' },
        approve: {
          visible: approve,
          allowed: true,
          reason: approve ? '' : '缺少渠道准入审批权限 crm:channel:write'
        }
      },
      permissionNotes: approve
        ? []
        : [{ permission: CRM_PERMISSIONS.CHANNEL_APPROVE, label: '经销商准入审批与等级调整' }]
    }
  })
}

describe('DealerListView 经销商与准入', () => {
  it('渲染经销商、等级、达成率与渠道统计', () => {
    renderList()
    expect(screen.getByText('海岚智能科技（深圳）有限公司')).toBeInTheDocument()
    expect(screen.getAllByText('银牌经销').length).toBeGreaterThan(0)
    expect(screen.getAllByText('待准入').length).toBeGreaterThan(0)
    expect(screen.getByText('华南 · 深圳')).toBeInTheDocument()
    expect(screen.getAllByText('待结返利').length).toBeGreaterThan(0)
    expect(screen.getByText('四级政策')).toBeInTheDocument()
  })

  it('无准入审批权限时禁用审批按钮并展示原因', () => {
    renderList({ approve: false })
    const button = screen.getByRole('button', { name: '准入审批' })
    expect(button).toBeDisabled()
    expect(button.getAttribute('title')).toContain('crm:channel:write')
    expect(screen.getByText(/crm:channel:write/)).toBeInTheDocument()
  })

  it('点击准入审批发出事件', async () => {
    const { emitted } = renderList()
    await fireEvent.click(screen.getByRole('button', { name: '准入审批' }))
    expect(emitted().approve).toBeTruthy()
    expect(emitted().approve[0][0].id).toBe('dlr_9101')
  })

  it('空数据展示空态', () => {
    render(DealerListView, {
      props: {
        items: [],
        total: 0,
        page: 1,
        size: 10,
        loading: false,
        error: '',
        filters: {},
        summary: null,
        actions: {},
        permissionNotes: []
      }
    })
    expect(screen.getByText('没有符合条件的经销商')).toBeInTheDocument()
    expect(screen.queryByRole('table')).toBeNull()
  })
})
