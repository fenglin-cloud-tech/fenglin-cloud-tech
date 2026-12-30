import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import InventoryView from '../InventoryView.vue'

const plans = [
  {
    id: 'inv_202612',
    code: 'INV-2026-012',
    name: '2026 年末固定资产全面盘点',
    scope: '全公司',
    owner: '周敏',
    plannedDate: '2026-12-20',
    status: 'IN_PROGRESS',
    taskCount: 3,
    checkedCount: 2,
    surplusCount: 1,
    deficitCount: 1
  },
  {
    id: 'inv_202606',
    code: 'INV-2026-006',
    name: '2026 年中资产抽盘',
    scope: '上海张江总部',
    owner: '陈涛',
    plannedDate: '2026-06-25',
    status: 'COMPLETED',
    taskCount: 2,
    checkedCount: 2,
    surplusCount: 0,
    deficitCount: 0
  }
]

const plan = {
  id: 'inv_202612',
  code: 'INV-2026-012',
  name: '2026 年末固定资产全面盘点',
  scope: '全公司',
  owner: '周敏',
  plannedDate: '2026-12-20',
  status: 'IN_PROGRESS',
  remark: '覆盖四地资产',
  tasks: [
    {
      id: 't1',
      assetId: 'ast_0001',
      assetNo: 'FA-2023-0001',
      name: '研发图形工作站',
      categoryName: '电子设备',
      departmentName: '平台研发部',
      expectedLocationName: '上海张江总部',
      actualLocationName: '上海张江总部',
      result: 'FOUND',
      handled: true
    },
    {
      id: 't2',
      assetId: 'ast_0002',
      assetNo: 'FA-2023-0002',
      name: '会议室激光投影系统',
      categoryName: '电子设备',
      departmentName: '行政管理部',
      expectedLocationName: '上海虹桥办公区',
      actualLocationName: '上海虹桥办公区',
      result: 'SURPLUS',
      handled: false
    },
    {
      id: 't3',
      assetId: 'ast_0003',
      assetNo: 'FA-2023-0003',
      name: '智能仓储 AGV 搬运机器人',
      categoryName: '生产设备',
      departmentName: '制造中心',
      expectedLocationName: '武汉制造基地',
      actualLocationName: '上海中心仓',
      result: 'MISSING',
      handled: false
    },
    {
      id: 't4',
      assetId: 'ast_0004',
      assetNo: 'FA-2023-0004',
      name: '商务笔记本电脑批次',
      categoryName: '电子设备',
      departmentName: '华东销售部',
      expectedLocationName: '上海虹桥办公区',
      actualLocationName: '',
      result: 'PENDING',
      handled: false
    }
  ]
}

const writable = { visible: true, allowed: true, reason: '' }

describe('资产盘点视图', () => {
  it('展示计划列表、进度与差异数量', () => {
    render(InventoryView, {
      props: { plans, plan, selectedId: 'inv_202612', writeState: writable }
    })

    expect(screen.getAllByText('2026 年末固定资产全面盘点').length).toBeGreaterThan(0)
    expect(screen.getByText('2026 年中资产抽盘')).toBeInTheDocument()
    expect(screen.getAllByText('盘点中').length).toBeGreaterThan(0)
    expect(screen.getByText(/盘盈 1 · 盘亏 1/)).toBeInTheDocument()
    expect(screen.getByText('进度 75.0%（3/4）')).toBeInTheDocument()
  })

  it('渲染任务结果与差异处理状态', () => {
    render(InventoryView, {
      props: { plans, plan, selectedId: 'inv_202612', writeState: writable }
    })

    expect(screen.getByText('账实相符')).toBeInTheDocument()
    expect(screen.getByText('盘盈')).toBeInTheDocument()
    expect(screen.getByText('盘亏')).toBeInTheDocument()
    expect(screen.getByText('待盘点')).toBeInTheDocument()
    expect(screen.getAllByText('已处理').length).toBe(1)
    expect(screen.getAllByText('待处理').length).toBe(2)
  })

  it('录入与差异处理按钮按任务状态可用', async () => {
    const onCheck = vi.fn()
    const onHandle = vi.fn()
    render(InventoryView, {
      props: { plans, plan, selectedId: 'inv_202612', writeState: writable, onCheck, onHandle }
    })

    const checkButtons = screen.getAllByRole('button', { name: '录入' })
    const enabledCheck = checkButtons.find(button => !button.disabled)
    expect(enabledCheck).toBeTruthy()
    await fireEvent.click(enabledCheck)
    expect(onCheck).toHaveBeenCalledWith(expect.objectContaining({ id: 't4' }))

    const handleButtons = screen.getAllByRole('button', { name: '处理差异' })
    expect(handleButtons).toHaveLength(2)
    expect(handleButtons[0]).toBeEnabled()
    await fireEvent.click(handleButtons[0])
    expect(onHandle).toHaveBeenCalledWith(expect.objectContaining({ id: 't2' }))
  })

  it('无盘点写权限时禁用录入与差异处理', () => {
    render(InventoryView, {
      props: {
        plans,
        plan,
        selectedId: 'inv_202612',
        writeState: { visible: false, allowed: false, reason: '缺少权限 eam:inventory:write' }
      }
    })

    const checkButtons = screen.getAllByRole('button', { name: '录入' })
    expect(checkButtons.length).toBeGreaterThan(0)
    checkButtons.forEach(button => {
      expect(button).toBeDisabled()
      expect(button).toHaveAttribute('title', '缺少权限 eam:inventory:write')
    })
    screen.getAllByRole('button', { name: '处理差异' }).forEach(button => {
      expect(button).toBeDisabled()
    })
    expect(screen.getByText('当前角色仅可查看盘点结果')).toBeInTheDocument()
  })

  it('切换计划回传计划标识', async () => {
    const onSelect = vi.fn()
    render(InventoryView, {
      props: { plans, plan, selectedId: 'inv_202612', writeState: writable, onSelect }
    })

    const card = screen.getByText('2026 年中资产抽盘').closest('button')
    await fireEvent.click(card)
    expect(onSelect).toHaveBeenCalledWith('inv_202606')
  })
})
