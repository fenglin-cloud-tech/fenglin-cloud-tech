import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/vue'
import KpiCard from './KpiCard.vue'

describe('KpiCard', () => {
  it('渲染指标名称、数值、同比与目标完成度', () => {
    const { container } = render(KpiCard, {
      props: {
        index: 0,
        kpi: {
          key: 'revenue',
          label: '营业收入',
          value: 1286400000,
          format: 'currency',
          target: 1350000000,
          delta: 12.4,
          status: 'up',
          hint: '同比 +12.4%',
          trend: [1, 2, 3, 4, 5]
        }
      }
    })

    expect(screen.getByText('营业收入')).toBeInTheDocument()
    expect(screen.getByText(/12\.86 亿/)).toBeInTheDocument()
    expect(screen.getByText('+12.4%')).toBeInTheDocument()
    expect(screen.getByText('95.3%')).toBeInTheDocument()
    expect(container.querySelector('.bi-kpi')?.classList.contains('is-ok')).toBe(true)
  })

  it('风险指标使用 danger 语调并渲染迷你趋势图', () => {
    const { container } = render(KpiCard, {
      props: {
        kpi: {
          label: '回款金额',
          value: 1104200000,
          format: 'currency',
          target: 1200000000,
          delta: -3.2,
          status: 'risk',
          hint: '回款率低于目标',
          trend: [5, 4, 3, 2]
        }
      }
    })

    expect(container.querySelector('.bi-kpi')?.classList.contains('is-danger')).toBe(true)
    expect(screen.getByText('-3.2%')).toBeInTheDocument()
    expect(container.querySelector('svg.bi-spark')).toBeTruthy()
  })
})
