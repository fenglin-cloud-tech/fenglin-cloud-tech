import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import FacilityVisitorView from '../FacilityVisitorView.vue'

const visitors = [
  {
    id: 'v1',
    name: '徐宁',
    company: '普华永道咨询',
    phone: '139****8821',
    host: '王会计',
    hostDept: '财务部',
    purpose: '年度审计沟通',
    visitDate: '2026-12-19',
    visitTime: '14:30',
    gate: '张江 1F 访客通道',
    badgeNo: '',
    status: 'PENDING'
  },
  {
    id: 'v2',
    name: '周慧',
    company: '上海证大律师事务所',
    phone: '136****4478',
    host: '周敏',
    hostDept: '行政管理部',
    purpose: '合同用印见证',
    visitDate: '2026-12-19',
    visitTime: '15:00',
    gate: '张江 1F 访客通道',
    badgeNo: 'V-20261219-02',
    status: 'APPROVED'
  },
  {
    id: 'v3',
    name: '郭晓',
    company: '杭州云启科技有限公司',
    phone: '138****2210',
    host: '陈涛',
    hostDept: '平台研发部',
    purpose: '技术方案交流',
    visitDate: '2026-12-19',
    visitTime: '10:00',
    gate: '张江 1F 访客通道',
    badgeNo: 'V-20261219-01',
    status: 'CHECKED_IN'
  }
]

const allowed = { visible: true, allowed: true, reason: '' }
const allPermissions = () => true

describe('访客管理视图', () => {
  it('展示访客统计、状态与通行凭证', () => {
    render(FacilityVisitorView, {
      props: {
        visitors,
        can: allPermissions,
        writeState: allowed,
        approveState: allowed
      }
    })

    expect(screen.getAllByText('待审批').length).toBeGreaterThan(0)
    expect(screen.getByText('V-20261219-02')).toBeInTheDocument()
    expect(screen.getByText('徐宁')).toBeInTheDocument()
    expect(screen.getByText('郭晓')).toBeInTheDocument()
  })

  it('按访客状态提供审批、放行与离场动作', async () => {
    const result = render(FacilityVisitorView, {
      props: {
        visitors,
        can: allPermissions,
        writeState: allowed,
        approveState: allowed
      }
    })

    await fireEvent.click(screen.getByRole('button', { name: '通过' }))
    expect(result.emitted().action[0][0]).toMatchObject({ action: 'approve' })
    expect(result.emitted().action[0][0].visitor.id).toBe('v1')

    await fireEvent.click(screen.getByRole('button', { name: '放行' }))
    expect(result.emitted().action[1][0]).toMatchObject({ action: 'check-in' })
    expect(result.emitted().action[1][0].visitor.id).toBe('v2')

    await fireEvent.click(screen.getByRole('button', { name: '离场' }))
    expect(result.emitted().action[2][0]).toMatchObject({ action: 'check-out' })
    expect(result.emitted().action[2][0].visitor.id).toBe('v3')
  })

  it('缺少审批权限时隐藏审批与放行按钮并说明', () => {
    render(FacilityVisitorView, {
      props: {
        visitors,
        can: () => false,
        writeState: allowed,
        approveState: { visible: false, allowed: false, reason: '缺少权限 eam:visitor:write' }
      }
    })

    expect(screen.queryByRole('button', { name: '通过' })).toBeNull()
    expect(screen.queryByRole('button', { name: '放行' })).toBeNull()
    expect(screen.getByText(/缺少权限 eam:visitor:write/)).toBeInTheDocument()
  })

  it('无登记权限时访客登记按钮禁用', () => {
    render(FacilityVisitorView, {
      props: {
        visitors,
        can: allPermissions,
        writeState: { visible: false, allowed: false, reason: '缺少权限 eam:visitor:write' },
        approveState: allowed
      }
    })

    expect(screen.getByRole('button', { name: '访客登记' })).toBeDisabled()
    expect(screen.getByRole('button', { name: '访客登记' })).toHaveAttribute(
      'title',
      '缺少权限 eam:visitor:write'
    )
  })
})
