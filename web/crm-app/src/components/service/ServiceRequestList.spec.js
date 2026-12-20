import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import ServiceRequestList from './ServiceRequestList.vue'
import { CRM_PERMISSIONS } from '../../constants'

function minutesFromNow(minutes) {
  const date = new Date()
  date.setMinutes(date.getMinutes() + minutes)
  const pad = value => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:00`
}

const request = {
  id: 'srv_9001',
  no: 'SR-2026-9901',
  accountName: '华东智造集团有限公司',
  product: '丰麟云枢 · 企业综合管理操作系统',
  contactName: '徐立群',
  issueType: 'INCIDENT',
  priority: 'P1',
  status: 'IN_PROGRESS',
  source: 'PHONE',
  engineerName: '许知遥',
  engineerLevel: 'L3',
  reportedAt: minutesFromNow(-60),
  responseDueAt: minutesFromNow(30),
  resolveDueAt: minutesFromNow(180),
  resolveMinutes: 240,
  partCount: 1,
  partAmount: 1800,
  satisfaction: 0,
  escalated: false
}

const summary = {
  total: 11,
  pending: 3,
  processing: 2,
  atRisk: 2,
  breached: 1,
  resolvedToday: 4,
  avgSatisfaction: 4.3
}

function renderList({ create = true } = {}) {
  return render(ServiceRequestList, {
    props: {
      items: [request],
      total: 1,
      page: 1,
      size: 10,
      loading: false,
      error: '',
      filters: { keyword: '', status: 'ALL', priority: 'ALL', slaStatus: 'ALL' },
      summary,
      actions: {
        create: {
          visible: create,
          allowed: true,
          reason: create ? '' : '缺少服务受理权限 crm:service:write'
        }
      },
      permissionNotes: create
        ? []
        : [{ permission: CRM_PERMISSIONS.SERVICE_WRITE, label: '受理服务请求、登记记录与回访' }]
    }
  })
}

describe('ServiceRequestList 服务工单', () => {
  it('渲染工单、SLA 倒计时、工程师与统计', () => {
    renderList()
    expect(screen.getByText('SR-2026-9901')).toBeInTheDocument()
    expect(screen.getByText('华东智造集团有限公司')).toBeInTheDocument()
    expect(screen.getAllByText('P1 · 紧急').length).toBeGreaterThan(0)
    expect(screen.getByText('许知遥')).toBeInTheDocument()
    expect(screen.getAllByText('SLA 正常').length).toBeGreaterThan(0)
    expect(screen.getAllByText('处理中').length).toBeGreaterThan(0)
    expect(screen.getByText('平均满意度')).toBeInTheDocument()
  })

  it('无受理权限时隐藏新建入口并说明缺失权限点', () => {
    renderList({ create: false })
    expect(screen.queryByRole('button', { name: '+ 受理服务请求' })).toBeNull()
    expect(screen.getByText('无服务受理权限 · 仅可查看')).toBeInTheDocument()
    expect(screen.getByText('服务操作已按权限收起')).toBeInTheDocument()
    expect(screen.getByText(/crm:service:write/)).toBeInTheDocument()
  })

  it('点击工单号发出详情事件', async () => {
    const { emitted } = renderList()
    await fireEvent.click(screen.getByText('SR-2026-9901'))
    expect(emitted().view).toBeTruthy()
    expect(emitted().view[0][0].id).toBe('srv_9001')
  })

  it('空数据展示空态并可受理新请求', () => {
    render(ServiceRequestList, {
      props: {
        items: [],
        total: 0,
        page: 1,
        size: 10,
        loading: false,
        error: '',
        filters: { keyword: '', status: 'ALL', priority: 'ALL', slaStatus: 'ALL' },
        summary: null,
        actions: { create: { visible: true, allowed: true, reason: '' } },
        permissionNotes: []
      }
    })
    expect(screen.getByText('没有符合条件的服务工单')).toBeInTheDocument()
    expect(screen.queryByRole('table')).toBeNull()
    expect(screen.getByRole('button', { name: '受理服务请求' })).toBeInTheDocument()
  })

  it('加载与错误态可重试', async () => {
    const { emitted, rerender } = render(ServiceRequestList, {
      props: {
        items: [],
        total: 0,
        page: 1,
        size: 10,
        loading: true,
        error: '',
        filters: {},
        summary: null,
        actions: {},
        permissionNotes: []
      }
    })
    expect(screen.getByText('正在加载服务工单…')).toBeInTheDocument()

    await rerender({ loading: false, error: '客户域服务未就绪' })
    expect(screen.getByText('客户域服务未就绪')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '重新加载' }))
    expect(emitted().retry).toBeTruthy()
  })
})
