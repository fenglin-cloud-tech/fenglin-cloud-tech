import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/vue'
import BudgetVariance from '../BudgetVariance.vue'
import { createBudgetMockTransport } from '../mock'

function buildClient() {
  const transport = createBudgetMockTransport(undefined, { delay: 0 })
  return {
    budgetVersions: () => transport.handle('/api/fin/budget/versions'),
    budgetVersion: id => transport.handle(`/api/fin/budget/versions/${id}`)
  }
}

describe('预算执行与差异', () => {
  it('展示维度差异、预警与条目级差异', async () => {
    render(BudgetVariance, { props: { client: buildClient() } })

    expect(await screen.findByText('部门维度差异')).toBeInTheDocument()
    expect(screen.getAllByText('差异预警').length).toBeGreaterThan(0)
    expect(screen.getByText('条目级差异')).toBeInTheDocument()
    expect(screen.getAllByText('已超预算').length).toBeGreaterThan(0)
    expect(screen.getByText('版本时间线')).toBeInTheDocument()
  })

  it('版本列表为空时展示空态', async () => {
    render(BudgetVariance, {
      props: { client: { budgetVersions: async () => ({ items: [] }) } }
    })

    expect(await screen.findByText('暂无预算差异数据')).toBeInTheDocument()
  })

  it('接口失败时展示错误态与重试入口', async () => {
    render(BudgetVariance, {
      props: { client: { budgetVersions: async () => { throw new Error('网关不可用') } } }
    })

    expect(await screen.findByText('预算差异加载失败')).toBeInTheDocument()
    expect(screen.getByText('网关不可用')).toBeInTheDocument()
  })
})
