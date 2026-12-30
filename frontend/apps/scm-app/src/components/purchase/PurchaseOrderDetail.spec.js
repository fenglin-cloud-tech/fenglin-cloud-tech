import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/vue'
import PurchaseOrderDetail from './PurchaseOrderDetail.vue'
import { createPermissionSet } from '../../permissions'
import { SCM_PERMISSIONS } from '../../constants'

const order = {
  id: 'po_001',
  no: 'PO-2026-0088',
  supplierName: '常州瑞达紧固件有限公司',
  status: 'APPROVED',
  orderDate: '2026-12-16',
  expectedDate: '2026-12-24',
  buyer: '赵倩',
  department: '供应链中心 / 采购组',
  warehouseId: 'wh_001',
  warehouseName: '上海原料仓',
  paymentTerm: 'NET_60',
  taxRate: 0.13,
  totalAmount: 5800,
  taxAmount: 754,
  amountWithTax: 6554,
  receivedRate: 0,
  receivedQuantity: 0,
  sourceRequisitionNo: 'PR-2026-0118',
  remark: '紧固件二供首批订单，到货全检。',
  createdAt: '2026-12-16T07:00:00',
  lines: [
    {
      id: 'pol_0011',
      materialId: 'mat_006',
      materialCode: 'PT-FASTENER-045',
      materialName: '内六角螺栓',
      spec: 'M8 × 30',
      unit: '盒',
      quantity: 100,
      receivedQty: 0,
      returnedQty: 0,
      unitPrice: 58,
      amount: 5800,
      priceSource: 'RFQ-2026-0040'
    }
  ],
  approvals: [
    { node: '采购经理审批', approver: '林清', status: 'PENDING', at: '', comment: '' }
  ],
  receipts: []
}

function renderDetail(permissionSet) {
  return render(PurchaseOrderDetail, {
    props: { order, loading: false, error: '', permissionSet }
  })
}

describe('PurchaseOrderDetail 采购订单详情', () => {
  it('渲染明细、金额与审批链路，并提示移动加权平均成本', () => {
    renderDetail(createPermissionSet(Object.values(SCM_PERMISSIONS)))
    expect(screen.getByText('常州瑞达紧固件有限公司')).toBeInTheDocument()
    expect(screen.getAllByText('PO-2026-0088').length).toBeGreaterThan(0)
    expect(screen.getByText('内六角螺栓')).toBeInTheDocument()
    expect(screen.getByText('采购经理审批')).toBeInTheDocument()
    expect(screen.getAllByText(/移动加权平均成本/).length).toBeGreaterThan(0)
  })

  it('已批准订单的审批按钮禁用并说明状态原因，收货按钮可用', () => {
    renderDetail(createPermissionSet(Object.values(SCM_PERMISSIONS)))
    const approveButton = screen.getByRole('button', { name: '采购审批' })
    expect(approveButton).toBeDisabled()
    expect(approveButton.getAttribute('title')).toContain('仅待审批')
    const receiveButton = screen.getByRole('button', { name: '办理收货' })
    expect(receiveButton).toBeEnabled()
    const returnButton = screen.getByRole('button', { name: '采购退货' })
    expect(returnButton).toBeDisabled()
    expect(returnButton.getAttribute('title')).toContain('已收货数量')
  })

  it('缺少收货与审批权限时隐藏对应入口', () => {
    renderDetail(createPermissionSet([
      SCM_PERMISSIONS.PURCHASE_READ,
      SCM_PERMISSIONS.PURCHASE_WRITE
    ]))
    expect(screen.queryByRole('button', { name: '办理收货' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '采购审批' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: '提交审批' })).toBeDisabled()
  })
})
