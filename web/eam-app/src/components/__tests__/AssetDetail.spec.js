import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import AssetDetail from '../AssetDetail.vue'

const asset = {
  id: 'ast_0008',
  assetNo: 'FA-2024-0008',
  name: '工业级 3D 打印机',
  categoryName: '生产设备',
  departmentName: '产品设计部',
  locationName: '上海张江总部 · 3F 研发区',
  company: '上海总部',
  status: 'IDLE',
  spec: 'Raise3D Pro3 Plus / 双喷头',
  brand: 'Raise3D',
  unit: '台',
  quantity: 1,
  originalValue: 186000,
  accumulatedDepreciation: 44800,
  netValue: 141200,
  residualRate: 0.05,
  residualValue: 9300,
  monthlyDepreciation: 1400.83,
  method: 'STRAIGHT_LINE',
  usefulLifeMonths: 120,
  usedMonths: 32,
  remainingMonths: 88,
  purchaseDate: '2024-06-18',
  startDate: '2024-07-01',
  supplier: '上海复志信息科技股份有限公司',
  keeperName: '林清',
  userName: '',
  userEmployeeNo: '',
  warrantyEnd: '2026-06-30',
  remark: '产品打样使用',
  depreciationSchedule: [
    { period: '2026-11', amount: 1400.83, accumulated: 43400, netValue: 142600, status: 'POSTED' },
    { period: '2026-12', amount: 1400.83, accumulated: 44800, netValue: 141200, status: 'PENDING' }
  ],
  timeline: [
    {
      id: 'tl_1',
      at: '2026-12-10T09:00:00',
      type: 'REPAIR',
      title: '送修登记',
      operator: '资产管理员',
      detail: '服务商返厂'
    }
  ],
  attachments: [{ id: 'att_1', name: '采购合同.pdf', size: '486 KB', type: 'pdf' }]
}

const allPermissions = [
  'eam:read',
  'eam:asset:write',
  'eam:asset:dispose',
  'eam:depreciation:run',
  'eam:inventory:write'
]

function canAll(permission) {
  return allPermissions.includes(permission)
}

describe('资产卡片详情', () => {
  it('展示基本信息、使用信息与价值面板', () => {
    render(AssetDetail, { props: { asset, can: canAll } })

    expect(screen.getByRole('heading', { name: '工业级 3D 打印机' })).toBeInTheDocument()
    expect(screen.getAllByText('FA-2024-0008').length).toBeGreaterThan(0)
    expect(screen.getByText('购置原值')).toBeInTheDocument()
    expect(screen.getAllByText('累计折旧').length).toBeGreaterThan(0)
    expect(screen.getAllByText('账面净值').length).toBeGreaterThan(0)
    expect(screen.getByText('¥186,000.00')).toBeInTheDocument()
    expect(screen.getAllByText('¥141,200.00').length).toBeGreaterThan(0)
    expect(screen.getByText('Raise3D Pro3 Plus / 双喷头')).toBeInTheDocument()
    expect(screen.getByText('上海复志信息科技股份有限公司')).toBeInTheDocument()
  })

  it('展示折旧明细、变更时间线与附件占位', () => {
    render(AssetDetail, { props: { asset, can: canAll } })

    expect(screen.getByText('折旧明细')).toBeInTheDocument()
    expect(screen.getAllByText('¥1,400.83').length).toBeGreaterThan(0)
    expect(screen.getByText('2026-12')).toBeInTheDocument()
    expect(screen.getByText('待计提')).toBeInTheDocument()
    expect(screen.getByText('送修登记')).toBeInTheDocument()
    expect(screen.getByText('采购合同.pdf')).toBeInTheDocument()
    expect(screen.getByText('资产在库，可办理领用、调拨或借用')).toBeInTheDocument()
  })

  it('按状态启用领用并禁用退库，报废显示为危险操作', () => {
    render(AssetDetail, { props: { asset, can: canAll } })

    expect(screen.getByRole('button', { name: '领用' })).toBeEnabled()
    const returnButton = screen.getByRole('button', { name: '退库' })
    expect(returnButton).toBeDisabled()
    expect(returnButton).toHaveAttribute('title', '仅在用的资产可退库，当前为在库')
    expect(screen.getByRole('button', { name: '报废处置' })).toHaveClass('danger')
  })

  it('点击可用动作回传动作标识', async () => {
    const onAction = vi.fn()
    render(AssetDetail, { props: { asset, can: canAll, onAction } })

    await fireEvent.click(screen.getByRole('button', { name: '领用' }))
    expect(onAction).toHaveBeenCalledWith('issue')
  })

  it('只读权限下隐藏全部业务动作并提示', () => {
    render(AssetDetail, { props: { asset, can: () => false } })

    expect(screen.queryByRole('button', { name: '领用' })).toBeNull()
    expect(screen.queryByRole('button', { name: '报废处置' })).toBeNull()
    expect(screen.getByText('当前角色仅可查看资产卡片')).toBeInTheDocument()
  })

  it('返回台账与重试入口可用', async () => {
    const onBack = vi.fn()
    const onRetry = vi.fn()
    render(AssetDetail, {
      props: { asset: null, loading: false, error: '资产不存在', can: canAll, onBack, onRetry }
    })

    expect(screen.getByText('资产详情加载失败')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '重新加载' }))
    expect(onRetry).toHaveBeenCalled()

    await fireEvent.click(screen.getByRole('button', { name: '← 返回资产台账' }))
    expect(onBack).toHaveBeenCalled()
  })
})
