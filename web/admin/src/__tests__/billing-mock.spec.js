import { beforeEach, describe, expect, it } from 'vitest'
import { createMockTransport } from '../mock/billing-transport'

let transport

const idempotent = key => ({ headers: { 'Idempotency-Key': key } })

beforeEach(async () => {
  transport = createMockTransport(undefined, { delay: 0 })
  await transport.handle('/api/auth/login', {
    method: 'POST',
    body: { username: 'platformadmin', password: 'demo1234' }
  })
})

describe('管理端计费 mock 接口', () => {
  it('套餐目录与版本详情返回设计文档字段', async () => {
    const plans = await transport.handle('/api/admin/billing/plans')
    expect(plans.items).toHaveLength(4)
    expect(plans.items.map(plan => plan.planCode)).toEqual(['BASIC', 'PRO', 'ULTIMATE', 'INTERNAL'])

    const detail = await transport.handle('/api/admin/billing/plans/PRO')
    expect(detail.planCode).toBe('PRO')
    const latest = detail.versions.find(version => version.version === detail.latestVersion)
    expect(latest).toMatchObject({ status: 'PUBLISHED', billingCycle: 'MONTH', currency: 'CNY' })
    expect(latest.meters.map(meter => meter.meterCode)).toContain('seat_active')
    expect(latest.units.some(unit => unit.unitCode === 'P2-08' && unit.included === false)).toBe(true)
  })

  it('开通试用、转正生成账单，并按状态机拦截非法操作', async () => {
    const trial = await transport.handle('/api/admin/billing/subscriptions', {
      method: 'POST',
      body: { tenantId: 'tnt_retail', planCode: 'BASIC', seats: 40, trialDays: 14 },
      ...idempotent('create-trial')
    })
    expect(trial.status).toBe('TRIAL')
    expect(trial.trialEndAt).toBeTruthy()

    await expect(
      transport.handle('/api/admin/billing/subscriptions', {
        method: 'POST',
        body: { tenantId: 'tnt_retail', planCode: 'BASIC', seats: 40 }
      })
    ).rejects.toMatchObject({ status: 409, code: 'FL120201' })

    const active = await transport.handle(
      `/api/admin/billing/subscriptions/${trial.subscriptionId}/activate`,
      { method: 'POST' }
    )
    expect(active.status).toBe('ACTIVE')
    expect(active.trialEndAt).toBeNull()

    const bills = await transport.handle('/api/admin/billing/tenants/tnt_retail/bills')
    expect(bills.total).toBe(1)
    expect(bills.items[0].status).toBe('DRAFT')

    await expect(
      transport.handle(`/api/admin/billing/subscriptions/${active.subscriptionId}/suspend`, {
        method: 'POST',
        body: { reason: '   ' }
      })
    ).rejects.toMatchObject({ status: 400, code: 'FL120101' })
  })

  it('席位低于当前用量或超过套餐上限返回 FL120601', async () => {
    const subscription = await transport.handle(
      '/api/admin/billing/tenants/tnt_demo/subscription'
    )
    await expect(
      transport.handle(`/api/admin/billing/subscriptions/${subscription.subscriptionId}/seats`, {
        method: 'POST',
        body: { seats: 5000 }
      })
    ).rejects.toMatchObject({
      status: 409,
      code: 'FL120601',
      details: { limit: 500, suggestAction: 'CHANGE_PLAN' }
    })

    await expect(
      transport.handle(`/api/admin/billing/subscriptions/${subscription.subscriptionId}/seats`, {
        method: 'POST',
        body: { seats: 100 }
      })
    ).rejects.toMatchObject({
      status: 409,
      code: 'FL120601',
      details: { limit: 137 }
    })

    const updated = await transport.handle(
      `/api/admin/billing/subscriptions/${subscription.subscriptionId}/seats`,
      { method: 'POST', body: { seats: 700, effectiveMode: 'IMMEDIATE' } }
    )
    expect(updated.seats).toBe(700)
  })

  it('收款登记幂等、重复回单与账单状态流转', async () => {
    const body = {
      amount: '5000.00',
      method: 'BANK_TRANSFER',
      referenceNo: 'PAY-TEST-001',
      paidAt: '2026-12-20T08:00:00Z'
    }
    const payment = await transport.handle(
      '/api/admin/billing/bills/bill_202612_demo/payments',
      { method: 'POST', body, ...idempotent('pay-1') }
    )
    expect(payment.billStatus).toBe('PARTIALLY_PAID')
    expect(payment.referenceNo).toBe('PAY-TEST-001')

    const replay = await transport.handle(
      '/api/admin/billing/bills/bill_202612_demo/payments',
      { method: 'POST', body, ...idempotent('pay-1') }
    )
    expect(replay.paymentId).toBe(payment.paymentId)

    await expect(
      transport.handle('/api/admin/billing/bills/bill_202612_demo/payments', {
        method: 'POST',
        body: { ...body, referenceNo: 'PAY-TEST-001' },
        ...idempotent('pay-2')
      })
    ).rejects.toMatchObject({ status: 409, code: 'FL120801' })

    await expect(
      transport.handle('/api/admin/billing/bills/bill_202612_demo/payments', {
        method: 'POST',
        body: { ...body, amount: '6000.00' },
        ...idempotent('pay-1')
      })
    ).rejects.toMatchObject({ status: 409, code: 'FL120801' })
  })

  it('账单出具与发票金额校验', async () => {
    const issued = await transport.handle('/api/admin/billing/bills/bill_202701_demo/issue', {
      method: 'POST'
    })
    expect(issued.status).toBe('ISSUED')

    await expect(
      transport.handle('/api/admin/billing/bills/bill_202701_demo/issue', { method: 'POST' })
    ).rejects.toMatchObject({ status: 409, code: 'FL120202' })

    await expect(
      transport.handle('/api/admin/billing/bills/bill_202701_demo/invoices', {
        method: 'POST',
        body: {
          invoiceType: 'VAT_SPECIAL',
          title: '华东智造集团',
          taxNo: '91310000TEST0001',
          amount: '999999.00',
          taxAmount: '0'
        }
      })
    ).rejects.toMatchObject({ status: 422, code: 'FL120203' })

    const invoice = await transport.handle('/api/admin/billing/bills/bill_202701_demo/invoices', {
      method: 'POST',
      body: {
        invoiceType: 'VAT_SPECIAL',
        title: '华东智造集团',
        taxNo: '91310000TEST0001',
        amount: '10000.00',
        taxAmount: '600.00'
      }
    })
    expect(invoice.status).toBe('APPLIED')

    const issuedInvoice = await transport.handle(
      `/api/admin/billing/invoices/${invoice.invoiceId}/issue`,
      {
        method: 'POST',
        body: { invoiceNo: 'INV-TEST-0001', issuedAt: '2026-12-20T08:30:00Z' }
      }
    )
    expect(issuedInvoice.status).toBe('ISSUED')
  })

  it('套餐头、版本草稿与发布按版本快照固化', async () => {
    const plan = await transport.handle('/api/admin/billing/plans', {
      method: 'POST',
      body: {
        planCode: 'ENTERPRISE',
        productCode: 'FL-HUB',
        planName: '企业版',
        edition: 'PRO',
        description: '测试套餐'
      }
    })
    expect(plan).toMatchObject({ planCode: 'ENTERPRISE', status: 'DRAFT', latestVersion: 0 })

    const created = await transport.handle('/api/admin/billing/plans/ENTERPRISE/versions', {
      method: 'POST',
      body: {
        billingCycle: 'MONTH',
        currency: 'CNY',
        basePrice: '1000.0000',
        minSeats: 1,
        maxSeats: 100,
        quota: { seat: 100, apiQps: 60, storageGb: 50 },
        meters: [
          {
            meterCode: 'seat_active',
            includedQty: '100',
            overagePrice: '10.0000',
            aggregation: 'MAX',
            resetPeriod: 'MONTH',
            enforcement: 'HARD'
          }
        ],
        units: [{ unitCode: 'P0-1', included: true, addonPrice: '0.0000', defaultSeats: null }]
      }
    })
    expect(created).toMatchObject({ version: 1, status: 'DRAFT', billingCycle: 'MONTH' })

    const published = await transport.handle(
      '/api/admin/billing/plans/ENTERPRISE/versions/1/publish',
      { method: 'POST' }
    )
    expect(published.status).toBe('PUBLISHED')

    await expect(
      transport.handle('/api/admin/billing/plans/ENTERPRISE/versions/1/publish', {
        method: 'POST'
      })
    ).rejects.toMatchObject({ status: 409, code: 'FL120201' })

    const detail = await transport.handle('/api/admin/billing/plans/ENTERPRISE')
    expect(detail.latestVersion).toBe(1)
    expect(detail.status).toBe('PUBLISHED')
  })

  it('开通失败实例可重试，非失败实例返回 FL110203', async () => {
    const record = await transport.handle('/api/admin/tenants/tnt_retail/provisioning')
    expect(record.status).toBe('PROVISION_FAILED')

    const retried = await transport.handle('/api/admin/tenants/tnt_retail/provisioning/retry', {
      method: 'POST'
    })
    expect(retried.status).toBe('PROVISIONING')

    await expect(
      transport.handle('/api/admin/tenants/tnt_retail/provisioning/retry', { method: 'POST' })
    ).rejects.toMatchObject({ status: 409, code: 'FL110203' })
  })
})
