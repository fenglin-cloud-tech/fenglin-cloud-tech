import { describe, expect, it } from 'vitest'
import { createTaxMockTransport } from '../mock'

describe('税务与发票 mock 传输层', () => {
  it('看板汇总销项、进项、应纳增值税与待缴税款', async () => {
    const transport = createTaxMockTransport(undefined, { delay: 0 })
    const data = await transport.handle('/api/fin/tax/dashboard')

    expect(data.kpis.outputTax).toBe(220500)
    expect(data.kpis.inputTax).toBe(70140)
    expect(data.kpis.vatPayable).toBe(138360)
    expect(data.kpis.surtaxTotal).toBe(16603.2)
    expect(data.invoiceStats.pending).toBeGreaterThan(0)
    expect(data.alerts.length).toBeGreaterThan(0)
  })

  it('发票查验登记后重复查验被拒绝，查验后可直接入账', async () => {
    const transport = createTaxMockTransport(undefined, { delay: 0 })
    const payload = {
      direction: 'INPUT',
      type: 'VAT_SPECIAL',
      code: '031002600299',
      no: '24889999',
      invoiceDate: '2026-12-18',
      counterparty: '测试供应商有限公司',
      taxNo: '91310000TEST00001X',
      amount: 10000,
      taxRate: 0.13
    }

    const verified = await transport.handle('/api/fin/tax/invoices/verify', {
      method: 'POST',
      body: payload
    })
    expect(verified.invoice.status).toBe('VERIFIED')
    expect(verified.invoice.taxAmount).toBe(1300)
    expect(verified.invoice.period).toBe('2026-12')

    await expect(transport.handle('/api/fin/tax/invoices/verify', {
      method: 'POST',
      body: payload
    })).rejects.toThrow(/已登记，请勿重复查验/)

    const registered = await transport.handle(
      `/api/fin/tax/invoices/${verified.invoice.id}/register`,
      { method: 'POST' }
    )
    expect(registered.status).toBe('REGISTERED')
    expect(registered.voucherNo).toMatch(/^记-/)
  })

  it('校验不通过的发票代码无法查验', async () => {
    const transport = createTaxMockTransport(undefined, { delay: 0 })
    await expect(transport.handle('/api/fin/tax/invoices/verify', {
      method: 'POST',
      body: { direction: 'OUTPUT', code: '123', no: '12345678', amount: 100, taxRate: 0.13 }
    })).rejects.toThrow(/发票代码必须为 12 位数字/)
  })

  it('税款缴纳后状态变为已缴纳并写入税务台账', async () => {
    const transport = createTaxMockTransport(undefined, { delay: 0 })
    const result = await transport.handle('/api/fin/tax/payments?status=PENDING')
    const target = result.items.find(item => item.taxType === 'VAT')
    expect(target.amount).toBe(138360)

    const paid = await transport.handle(`/api/fin/tax/payments/${target.id}/pay`, {
      method: 'POST',
      body: { method: 'TIPS', paidAt: '2026-12-18' }
    })
    expect(paid.status).toBe('PAID')
    expect(paid.voucherNo).toMatch(/^记-/)

    const ledger = await transport.handle('/api/fin/tax/ledger?period=2026-12')
    expect(ledger.items.some(item => item.voucherNo === paid.voucherNo)).toBe(true)
  })

  it('增值税汇总按税率归集并校验应纳额', async () => {
    const transport = createTaxMockTransport(undefined, { delay: 0 })
    const vat = await transport.handle('/api/fin/tax/vat-summary?period=2026-12')

    expect(vat.outputTax).toBe(220500)
    expect(vat.inputTax).toBe(70140)
    expect(vat.payable).toBe(138360)
    expect(vat.byRate.length).toBe(3)
    expect(vat.byRate.reduce((sum, item) => sum + item.outputTax, 0)).toBe(220500)
  })
})
