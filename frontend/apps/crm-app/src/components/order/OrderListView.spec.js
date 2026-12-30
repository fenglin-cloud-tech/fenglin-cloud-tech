import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import OrderListView from './OrderListView.vue'
import { CRM_PERMISSIONS } from '../../constants'

const order = {
  id: 'ord_1',
  no: 'SO-2026-0702',
  name: '云启信息 · 合同域独立部署交付订单',
  accountName: '云启信息技术股份有限公司',
  source: 'CONTRACT',
  status: 'SHIPPED',
  paymentStatus: 'PARTIALLY_PAID',
  owner: '周牧',
  amount: 499200,
  paidAmount: 166400,
  outstandingAmount: 332800,
  invoiceCount: 2,
  shipmentCount: 1,
  returnCount: 0,
  lineCount: 2,
  orderDate: '2026-11-20',
  expectedDeliveryDate: '2026-12-28',
  contractId: 'ctr_5001',
  latestShipment: { carrier: '顺丰速运', trackingNo: 'SF13982647021' }
}

const summary = {
  total: 10,
  open: 6,
  pendingConfirm: 2,
  confirmed: 1,
  shipping: 2,
  received: 1,
  completed: 1,
  returned: 1,
  totalAmount: 5000000,
  paidAmount: 2000000,
  outstandingAmount: 3000000,
  overdue: 2
}

function renderList({ write = true } = {}) {
  return render(OrderListView, {
    props: {
      items: [order],
      total: 1,
      page: 1,
      size: 10,
      loading: false,
      error: '',
      filters: { keyword: '', status: 'ALL', paymentStatus: 'ALL' },
      summary,
      actions: {
        create: { visible: write, allowed: true, reason: write ? '' : '缺少订单维护权限 crm:order:write' },
        convert: { visible: write, allowed: true, reason: '' }
      },
      permissionNotes: write
        ? []
        : [{ permission: CRM_PERMISSIONS.ORDER_WRITE, label: '创建、确认、发货、签收与退货' }]
    }
  })
}

describe('OrderListView 订单台账', () => {
  it('渲染订单、回款状态与履约统计', () => {
    renderList()
    expect(screen.getByText('SO-2026-0702')).toBeInTheDocument()
    expect(screen.getByText('云启信息技术股份有限公司')).toBeInTheDocument()
    expect(screen.getAllByText('已发货').length).toBeGreaterThan(0)
    expect(screen.getAllByText('部分回款').length).toBeGreaterThan(0)
    expect(screen.getByText('¥499,200.00')).toBeInTheDocument()
    expect(screen.getByText('发货 1 · 退货 0')).toBeInTheDocument()
    expect(screen.getByText('待回款')).toBeInTheDocument()
  })

  it('无订单维护权限时隐藏新建与转入入口并说明原因', () => {
    renderList({ write: false })
    expect(screen.queryByRole('button', { name: '+ 新建订单' })).toBeNull()
    expect(screen.queryByRole('button', { name: '从报价 / 合同转入' })).toBeNull()
    expect(screen.getByText('无订单维护权限 · 仅可查看')).toBeInTheDocument()
    expect(screen.getByText('订单操作已按权限收起')).toBeInTheDocument()
    expect(screen.getByText(/crm:order:write/)).toBeInTheDocument()
  })

  it('点击订单号发出详情事件', async () => {
    const { emitted } = renderList()
    await fireEvent.click(screen.getByText('SO-2026-0702'))
    expect(emitted().view).toBeTruthy()
    expect(emitted().view[0][0].id).toBe('ord_1')
  })

  it('空数据展示空态而不是表格', () => {
    render(OrderListView, {
      props: {
        items: [],
        total: 0,
        page: 1,
        size: 10,
        loading: false,
        error: '',
        filters: { keyword: '', status: 'ALL', paymentStatus: 'ALL' },
        summary: null,
        actions: {},
        permissionNotes: []
      }
    })
    expect(screen.getByText('没有符合条件的销售订单')).toBeInTheDocument()
    expect(screen.queryByRole('table')).toBeNull()
  })
})
