import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import ServiceDeskModule from '../admin/ServiceDeskModule.vue'

const catalog = [
  {
    id: 'cat_002', code: 'ADM-02', name: '门禁权限', category: '安全通行',
    description: '办公区、机房与访客通道门禁开通与回收', sla: '4 小时', owner: '何知远', icon: '门'
  },
  {
    id: 'cat_003', code: 'ADM-03', name: '办公设备报修', category: '设施维修',
    description: '打印机、投影、饮水机与办公家具报修', sla: '1 个工作日', owner: '沈聿', icon: '修'
  }
]

const tickets = [
  {
    id: 'tkt_002', code: 'TKT-2026-0452', catalogId: 'cat_003', catalogName: '办公设备报修',
    title: '12F 打印机频繁卡纸', description: '12F 东侧复合机连续卡纸。',
    priority: 'HIGH', status: 'ASSIGNED', requester: '林清越', department: '产品研发部',
    assignee: '沈聿', solution: '', createdAt: '2026-12-19T09:15:00', resolvedAt: ''
  },
  {
    id: 'tkt_001', code: 'TKT-2026-0451', catalogId: 'cat_002', catalogName: '门禁权限',
    title: '新增访客通道临时权限', description: '下周二客户参观。',
    priority: 'MEDIUM', status: 'OPEN', requester: '何知远', department: '安全合规部',
    assignee: '', solution: '', createdAt: '2026-12-19T08:40:00', resolvedAt: ''
  }
]

const filters = { status: 'ALL', keyword: '' }

describe('行政服务 · 服务台模块', () => {
  it('展示服务目录与工单状态', () => {
    render(ServiceDeskModule, {
      props: { catalog, tickets, filters, canApply: true, canHandle: true }
    })

    expect(screen.getAllByText('门禁权限').length).toBeGreaterThan(0)
    expect(screen.getByText('SLA 4 小时')).toBeInTheDocument()
    expect(screen.getByText('TKT-2026-0452')).toBeInTheDocument()
    expect(screen.getAllByText('待受理').length).toBeGreaterThan(0)
    expect(screen.getAllByText('处理中').length).toBeGreaterThan(0)
  })

  it('从服务目录发起工单并携带目录与优先级', async () => {
    const { emitted } = render(ServiceDeskModule, {
      props: { catalog, tickets, filters, canApply: true, canHandle: true }
    })

    const applyButtons = screen.getAllByRole('button', { name: '申请' })
    await fireEvent.click(applyButtons[0])
    await fireEvent.update(screen.getByLabelText('工单标题'), '访客通道权限开通')
    await fireEvent.update(screen.getByLabelText('需求描述'), '下周二 6 位访客，10:00-16:00。')
    const submitButtons = screen.getAllByRole('button', { name: '提交工单' })
    await fireEvent.click(submitButtons.at(-1))

    expect(emitted().create[0][0]).toMatchObject({
      catalogId: 'cat_002',
      title: '访客通道权限开通',
      priority: 'MEDIUM'
    })
  })

  it('指派处理人与办结工单分别触发动作', async () => {
    const { emitted } = render(ServiceDeskModule, {
      props: { catalog, tickets, filters, canApply: true, canHandle: true }
    })

    const assignButtons = screen.getAllByRole('button', { name: '指派' })
    await fireEvent.click(assignButtons[0])
    await fireEvent.click(screen.getByRole('button', { name: '确认指派' }))
    expect(emitted().assign[0][0]).toMatchObject({ id: 'tkt_002', assignee: '沈聿' })

    await fireEvent.click(screen.getByRole('button', { name: '办结' }))
    await fireEvent.update(screen.getByLabelText('处理结果'), '已更换搓纸轮并完成连续打印测试。')
    await fireEvent.click(screen.getByRole('button', { name: '确认办结' }))
    expect(emitted().resolve[0][0]).toEqual({
      id: 'tkt_002',
      solution: '已更换搓纸轮并完成连续打印测试。'
    })
  })

  it('缺少办理权限时禁用指派与办结并说明所需权限', () => {
    render(ServiceDeskModule, {
      props: { catalog, tickets, filters, canApply: false, canHandle: false }
    })

    expect(screen.getAllByRole('button', { name: '指派' })[0]).toBeDisabled()
    expect(screen.getByRole('button', { name: '办结' })).toBeDisabled()
    expect(screen.getByText('仅可查看，缺少 oac:admin:write')).toBeInTheDocument()
    expect(screen.getByText('oac:admin:approve')).toBeInTheDocument()
  })
})
