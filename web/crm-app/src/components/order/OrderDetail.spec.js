import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import OrderDetail from './OrderDetail.vue'

const order = {
  id: 'ord_7002',
  no: 'SO-2026-0702',
  name: '云启信息 · 合同域独立部署交付订单',
  accountName: '云启信息技术股份有限公司',
  source: 'CONTRACT',
  status: 'SHIPPED',
  paymentStatus: 'PARTIALLY_PAID',
  owner: '周牧',
  taxRate: 0.06,
  amount: 499200,
  paidAmount: 166400,
  outstandingAmount: 332800,
  invoiceCount: 2,
  shipmentCount: 1,
  returnCount: 0,
  lineCount: 2,
  orderDate: '2026-11-20',
  expectedDeliveryDate: '2026-12-28',
  contactName: '贺知远',
  contactPhone: '136-1188-2044',
  shippingAddress: '北京市海淀区上地十街 10 号院 3 号楼',
  contractId: 'ctr_5001',
  quoteId: '',
  remark: '按合同履约',
  lines: [
    { id: 'l1', itemName: '平台订阅与许可', spec: '企业版 / 年', unit: '套', quantity: 1, unitPrice: 339000, discountRate: 0 },
    { id: 'l2', itemName: '实施交付与上线支持', spec: '人天 × 30', unit: '项', quantity: 1, unitPrice: 132000, discountRate: 0 }
  ],
  shipments: [
    {
      id: 'shp_1',
      no: 'SHIP-2026-0621',
      carrier: '顺丰速运',
      trackingNo: 'SF13982647021',
      receiver: '贺知远',
      shippedAt: '2026-12-15T14:20:00',
      signedAt: '',
      status: 'IN_TRANSIT'
    }
  ],
  returns: [
    {
      id: 'ret_1',
      no: 'RTN-2026-0032',
      reason: '范围调整',
      amount: 20000,
      status: 'COMPLETED',
      at: '2026-12-01T10:00:00'
    }
  ],
  invoices: [
    {
      id: 'inv_1',
      no: 'INV-2026-1044',
      amount: 166400,
      paidAmount: 0,
      status: 'ISSUED',
      issuedAt: '2026-12-10',
      dueAt: '2027-01-10'
    }
  ],
  contract: { id: 'ctr_5001', no: 'Ctr-2026-0501', amount: 499200, status: 'ACTIVE', paymentTerms: 'MILESTONE', endDate: '2027-11-30' }
}

const actions = {
  confirm: { visible: true, allowed: false, reason: '仅草稿或待确认订单可执行确认' },
  ship: { visible: true, allowed: false, reason: '仅已确认或部分发货订单可执行发货' },
  receive: { visible: true, allowed: true, reason: '' },
  return: { visible: true, allowed: true, reason: '' },
  invoice: { visible: true, allowed: true, reason: '' }
}

describe('OrderDetail 订单履约详情', () => {
  it('渲染行项目、发货、退货与关联发票', () => {
    render(OrderDetail, { props: { order, loading: false, error: '', actions } })
    expect(screen.getByText('SO-2026-0702')).toBeInTheDocument()
    expect(screen.getByText('平台订阅与许可')).toBeInTheDocument()
    expect(screen.getByText('SHIP-2026-0621')).toBeInTheDocument()
    expect(screen.getByText('RTN-2026-0032')).toBeInTheDocument()
    expect(screen.getByText('INV-2026-1044')).toBeInTheDocument()
    expect(screen.getByText('Ctr-2026-0501')).toBeInTheDocument()
    expect(screen.getAllByText('¥499,200.00').length).toBeGreaterThan(0)
  })

  it('按状态启用或禁用履约动作', async () => {
    const { emitted } = render(OrderDetail, { props: { order, loading: false, error: '', actions } })
    expect(screen.getByRole('button', { name: '确认订单' })).toBeDisabled()
    expect(screen.getByRole('button', { name: '登记发货' })).toBeDisabled()
    await fireEvent.click(screen.getByRole('button', { name: '确认签收' }))
    expect(emitted().receive).toBeTruthy()
    await fireEvent.click(screen.getByRole('button', { name: '关联发票' }))
    expect(emitted().invoice).toBeTruthy()
  })

  it('无订单维护权限时隐藏动作并说明权限点', () => {
    render(OrderDetail, {
      props: {
        order,
        loading: false,
        error: '',
        actions: {
          confirm: { visible: false, allowed: false, reason: '缺少订单维护权限 crm:order:write' },
          ship: { visible: false, allowed: false, reason: '' },
          receive: { visible: false, allowed: false, reason: '' },
          return: { visible: false, allowed: false, reason: '' },
          invoice: { visible: false, allowed: false, reason: '' }
        }
      }
    })
    expect(screen.queryByRole('button', { name: '确认订单' })).toBeNull()
    expect(screen.queryByRole('button', { name: '关联发票' })).toBeNull()
    expect(screen.getByText(/crm:order:write/)).toBeInTheDocument()
  })
})
