import { describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { reactive } from 'vue'
import PosOrderList from './PosOrderList.vue'

const LIST_ORDER = {
  id: 'ord_list_1',
  orderNo: 'POS20261221000001',
  storeName: '丰麟示范门店',
  memberName: '散客',
  status: 'PAID',
  statusLabel: '已收款',
  subtotalAmount: 100,
  discountAmount: 0,
  promotionDiscountAmount: 0,
  totalAmount: 100,
  refundedAmount: 0,
  salesChannel: 'STORE'
}

const DETAIL_ORDER = {
  ...LIST_ORDER,
  lines: [{ lineId: 'l1', skuId: 'sku_1', skuName: '测试商品', quantity: 1, unitPrice: 100, lineAmount: 100, refundedQuantity: 0 }],
  refunds: []
}

function mountList(client) {
  return mount(PosOrderList, {
    props: {
      storeId: 'store_1',
      client,
      permissionSet: { has: () => true }
    },
    global: {
      provide: { pos: { workspace: reactive({ registerId: 'reg_1' }) } }
    }
  })
}

describe('POS 订单列表', () => {
  it('列表行点击退货先拉取订单详情，避免打开空弹窗', async () => {
    const client = {
      orders: vi.fn(async () => ({ items: [LIST_ORDER], total: 1, statusCounts: {} })),
      order: vi.fn(async () => DETAIL_ORDER),
      refund: vi.fn()
    }
    const wrapper = mountList(client)
    await flushPromises()

    const refundButton = wrapper.findAll('button').find(btn => btn.text() === '退货')
    expect(refundButton).toBeTruthy()
    await refundButton.trigger('click')
    await flushPromises()

    // 列表行只有汇总字段，退货必须先按 id 取详情，弹窗才能带出明细
    expect(client.order).toHaveBeenCalledWith('ord_list_1')
    expect(wrapper.text()).toContain('测试商品')
    wrapper.unmount()
  })

  it('详情拉取失败时提示先打开订单详情，不弹空窗', async () => {
    const client = {
      orders: vi.fn(async () => ({ items: [LIST_ORDER], total: 1, statusCounts: {} })),
      order: vi.fn(async () => {
        throw new Error('订单不存在')
      }),
      refund: vi.fn()
    }
    const wrapper = mountList(client)
    await flushPromises()

    const refundButton = wrapper.findAll('button').find(btn => btn.text() === '退货')
    await refundButton.trigger('click')
    await flushPromises()

    const toasts = wrapper.emitted('toast') || []
    expect(toasts.length).toBe(1)
    expect(String(toasts[0][0])).toContain('请先打开订单详情')
    wrapper.unmount()
  })
})
