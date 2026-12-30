import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import OpportunityBoard from './OpportunityBoard.vue'

const base = {
  accountName: '华东智造集团有限公司',
  owner: '林清',
  expectedCloseDate: '2027-01-15',
  competitorCount: 2,
  weightedAmount: 2145000,
  probability: 0.75
}

const opportunity = {
  ...base,
  id: 'opp_1',
  no: 'OPP-2026-0201',
  name: '智能工厂二期数字化中枢',
  stage: 'QUALIFY',
  amount: 2860000
}

const won = {
  ...base,
  id: 'opp_2',
  no: 'OPP-2026-0202',
  name: '合同域独立部署',
  stage: 'WON',
  amount: 520000,
  probability: 1,
  winReason: 'SOLUTION'
}

const summary = {
  open: 1,
  pipelineAmount: 2860000,
  weightedAmount: 2145000,
  wonAmount: 520000,
  wonCount: 1,
  lostCount: 0,
  expectedCloseSoon: 1
}

function renderBoard() {
  return render(OpportunityBoard, {
    props: {
      items: [opportunity, won],
      summary,
      loading: false,
      error: '',
      actions: {
        create: { visible: true, allowed: true, reason: '' },
        forOpp: () => ({ advance: { visible: true, allowed: true, reason: '' } })
      },
      permissionNotes: []
    }
  })
}

describe('OpportunityBoard 商机看板', () => {
  it('按阶段渲染列、金额与加权预测', () => {
    renderBoard()
    expect(screen.getByText('需求确认')).toBeInTheDocument()
    expect(screen.getByText('方案报价')).toBeInTheDocument()
    expect(screen.getByText('商务谈判')).toBeInTheDocument()
    expect(screen.getAllByText('赢单').length).toBeGreaterThan(0)
    expect(screen.getByText('智能工厂二期数字化中枢')).toBeInTheDocument()
    expect(screen.getByText('赢率 75%')).toBeInTheDocument()
    expect(screen.getAllByText('预测 ¥214.50 万').length).toBeGreaterThan(0)
  })

  it('点击卡片打开商机详情', async () => {
    const { emitted } = renderBoard()
    await fireEvent.click(screen.getByText('智能工厂二期数字化中枢'))
    expect(emitted().view[0][0].id).toBe('opp_1')
  })

  it('阶段推进按钮发出下一阶段事件', async () => {
    const { emitted } = renderBoard()
    await fireEvent.click(screen.getByRole('button', { name: '推进至方案报价' }))
    expect(emitted().advance[0][0]).toMatchObject({
      item: { id: 'opp_1' },
      stage: 'PROPOSAL'
    })
  })

  it('无新建权限时隐藏新建商机入口', () => {
    render(OpportunityBoard, {
      props: {
        items: [opportunity],
        summary,
        loading: false,
        error: '',
        actions: {
          create: { visible: false, allowed: false, reason: '缺少商机维护权限 crm:opportunity:write' },
          forOpp: () => ({ advance: { visible: false, allowed: false, reason: '缺少商机维护权限' } })
        },
        permissionNotes: [{ permission: 'crm:opportunity:write', label: '维护商机与阶段推进' }]
      }
    })
    expect(screen.queryByText('+ 新建商机')).toBeNull()
    expect(screen.getByText('无新建权限 · 仅可查看')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '推进至方案报价' })).toBeNull()
  })
})
