import { describe, expect, it } from 'vitest'
import { createMockTransport } from './transport'
import { createSeed } from './data'

function setup() {
  return createMockTransport(createSeed(), { delay: 0 })
}

describe('订单与会员营销 mock 传输层', () => {
  it('订单列表返回履约与回款摘要', async () => {
    const transport = setup()
    const page = await transport.handle('/api/crm/orders?page=1&size=20', { method: 'GET' })
    expect(page.total).toBeGreaterThanOrEqual(8)
    expect(page.summary.totalAmount).toBeGreaterThan(0)
    expect(page.summary.outstandingAmount).toBeGreaterThan(0)
    expect(page.items[0].invoiceCount).toBeGreaterThanOrEqual(0)
  })

  it('报价转订单后可按确认、发货、签收、退货推进履约', async () => {
    const transport = setup()
    const created = await transport.handle('/api/crm/orders/from-quote', {
      method: 'POST',
      body: { quoteId: 'quo_4004' }
    })
    expect(created.source).toBe('QUOTE')
    expect(created.status).toBe('PENDING_CONFIRM')
    expect(created.lineCount).toBeGreaterThan(0)

    const confirmed = await transport.handle(`/api/crm/orders/${created.id}/confirm`, { method: 'POST' })
    expect(confirmed.status).toBe('CONFIRMED')

    const shipped = await transport.handle(`/api/crm/orders/${created.id}/ship`, {
      method: 'POST',
      body: { carrier: '顺丰速运', trackingNo: 'SF-TEST-001' }
    })
    expect(shipped.status).toBe('SHIPPED')
    expect(shipped.shipmentCount).toBe(1)

    const received = await transport.handle(`/api/crm/orders/${created.id}/receive`, {
      method: 'POST',
      body: { receiver: '麦子豪' }
    })
    expect(received.status).toBe('RECEIVED')

    const returned = await transport.handle(`/api/crm/orders/${created.id}/return`, {
      method: 'POST',
      body: { reason: '客户调整采购范围', amount: 1000 }
    })
    expect(returned.status).toBe('RETURNED')
    expect(returned.returnCount).toBe(1)
  })

  it('合同转订单带出客户、金额与来源合同', async () => {
    const transport = setup()
    const created = await transport.handle('/api/crm/orders/from-contract', {
      method: 'POST',
      body: { contractId: 'ctr_5001' }
    })
    expect(created.source).toBe('CONTRACT')
    expect(created.contractId).toBe('ctr_5001')
    expect(created.accountName).toContain('云启信息')
    expect(created.amount).toBeGreaterThan(0)
    expect(created.status).toBe('PENDING_CONFIRM')
  })

  it('订单关联发票后按发票汇总回款状态', async () => {
    const transport = setup()
    const candidates = await transport.handle('/api/crm/orders/ord_7002/invoice-candidates', { method: 'GET' })
    expect(candidates.length).toBeGreaterThan(0)

    const detail = await transport.handle('/api/crm/orders/ord_7002/invoices', {
      method: 'POST',
      body: { invoiceIds: ['inv_6003'] }
    })
    expect(detail.invoiceCount).toBe(1)
    expect(detail.paidAmount).toBe(166400)
    expect(detail.paymentStatus).toBe('PARTIAL')
  })

  it('会员创建、积分调整与台账联动', async () => {
    const transport = setup()
    const member = await transport.handle('/api/crm/members', {
      method: 'POST',
      body: { name: '测试会员', phone: '138-0000-1234', level: 'SILVER' }
    })
    expect(member.no).toMatch(/^MBR-/)
    expect(member.points).toBe(0)

    const adjusted = await transport.handle(`/api/crm/members/${member.id}/points`, {
      method: 'POST',
      body: { type: 'EARN', points: 500, source: '测试奖励' }
    })
    expect(adjusted.member.points).toBe(500)
    expect(adjusted.entry.balance).toBe(500)

    const ledger = await transport.handle(`/api/crm/points?memberId=${member.id}`, { method: 'GET' })
    expect(ledger.total).toBe(1)
    expect(ledger.items[0].points).toBe(500)
  })

  it('营销活动详情返回 ROI 指标与活动成员', async () => {
    const transport = setup()
    const detail = await transport.handle('/api/crm/campaigns/cmp_9201', { method: 'GET' })
    expect(detail.name).toBe('双十二会员狂欢')
    expect(detail.metrics.revenue).toBeGreaterThan(0)
    expect(detail.metrics.roi).toBeGreaterThan(0)
    expect(detail.members.length).toBeGreaterThan(0)

    const paused = await transport.handle('/api/crm/campaigns/cmp_9201/status', {
      method: 'POST',
      body: { status: 'PAUSED' }
    })
    expect(paused.status).toBe('PAUSED')
  })

  it('客群创建与列表可用', async () => {
    const transport = setup()
    const created = await transport.handle('/api/crm/segments', {
      method: 'POST',
      body: {
        name: '测试高潜客群',
        description: '单元测试创建',
        criteria: { levels: ['GOLD'], tags: ['高复购'], minSpend: 10000, lastActiveDays: 30 }
      }
    })
    expect(created.no).toMatch(/^SEG-/)
    expect(created.criteria.levels).toEqual(['GOLD'])

    const list = await transport.handle('/api/crm/segments', { method: 'GET' })
    expect(list.total).toBeGreaterThanOrEqual(6)
  })
})
