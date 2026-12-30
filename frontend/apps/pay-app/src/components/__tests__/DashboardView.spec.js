import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import DashboardView from '../DashboardView.vue'

const overview = {
  period: '2026-12',
  runStatus: 'DRAFT',
  periodMeta: { period: '2026-12', payDate: '2026-12-25' },
  totals: {
    headcount: 12,
    gross: 295200,
    net: 219176.4,
    tax: 30286.85,
    socialTotal: 119578.37,
    socialCompany: 74661.62,
    avgGross: 24600,
    warningCount: 3
  },
  byDepartment: [
    { departmentId: 'd_rd', name: '平台研发部', headcount: 4, gross: 123200, ratio: 0.4173 },
    { departmentId: 'd_fin', name: '财务中心', headcount: 2, gross: 46700, ratio: 0.1582 }
  ],
  trend: [
    { period: '2026-10', gross: 309500, net: 247800 },
    { period: '2026-11', gross: 318600, net: 254900 }
  ],
  checks: [
    { key: 'headcount', label: '人员范围', detail: '12 名计薪员工', status: 'ok' },
    { key: 'tax', label: '专项附加扣除', detail: '温言未确认专项附加扣除', status: 'warn' }
  ],
  todos: [
    { id: 'td_1', title: '唐晓转正调薪待确认', detail: '预计基本工资 13,000 → 15,000 元', tone: 'warn', tab: 'profiles' }
  ],
  bank: { accountCount: 12, invalidCount: 0, bankName: '招商银行（主代发行）' }
}

describe('薪酬看板', () => {
  it('展示本月应发、实发、人数、个税与社保公积金', () => {
    render(DashboardView, { props: { overview, period: '2026-12' } })

    expect(screen.getByText('本月应发')).toBeInTheDocument()
    expect(screen.getByText('¥295,200.00')).toBeInTheDocument()
    expect(screen.getByText('本月实发')).toBeInTheDocument()
    expect(screen.getByText('¥219,176.40')).toBeInTheDocument()
    expect(screen.getByText('计薪人数')).toBeInTheDocument()
    expect(screen.getByText('个人所得税')).toBeInTheDocument()
    expect(screen.getByText('社保公积金')).toBeInTheDocument()
  })

  it('展示部门分布、算薪校验、趋势与待办风险', () => {
    render(DashboardView, { props: { overview, period: '2026-12' } })

    expect(screen.getByText('部门薪酬分布')).toBeInTheDocument()
    expect(screen.getByText('平台研发部')).toBeInTheDocument()
    expect(screen.getByText('算薪进度')).toBeInTheDocument()
    expect(screen.getByText('人员范围')).toBeInTheDocument()
    expect(screen.getByText('专项附加扣除')).toBeInTheDocument()
    expect(screen.getByText('近 6 期应发趋势')).toBeInTheDocument()
    expect(screen.getByText('唐晓转正调薪待确认')).toBeInTheDocument()
    expect(screen.getByText('发放与代发')).toBeInTheDocument()
  })

  it('点击待办或算薪入口时向上抛出导航事件', async () => {
    const { emitted } = render(DashboardView, { props: { overview, period: '2026-12' } })

    await fireEvent.click(screen.getByText('进入算薪向导'))
    expect(emitted().navigate[0]).toEqual(['wizard'])

    await fireEvent.click(screen.getByText('唐晓转正调薪待确认'))
    expect(emitted().navigate[1]).toEqual(['profiles'])
  })
})
