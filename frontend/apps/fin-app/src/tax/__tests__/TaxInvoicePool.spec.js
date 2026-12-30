import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/vue'
import TaxInvoicePool from '../TaxInvoicePool.vue'
import { createTaxMockTransport } from '../mock'

function withQuery(path, params = {}) {
  const search = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') {
      search.append(key, value)
    }
  })
  const text = search.toString()
  return text ? `${path}?${text}` : path
}

function buildClient() {
  const transport = createTaxMockTransport(undefined, { delay: 0 })
  return {
    taxInvoices: params => transport.handle(withQuery('/api/fin/tax/invoices', params)),
    taxPeriods: () => transport.handle('/api/fin/tax/periods'),
    taxRates: params => transport.handle(withQuery('/api/fin/tax/rates', params))
  }
}

describe('销项 / 进项发票池', () => {
  it('渲染发票池并展示汇总与状态', async () => {
    render(TaxInvoicePool, { props: { client: buildClient(), canFile: true } })

    expect(await screen.findByText('销项发票')).toBeInTheDocument()
    expect(screen.getAllByText('进项发票').length).toBeGreaterThan(0)
    expect(screen.getAllByText('已查验').length).toBeGreaterThan(0)
    expect(screen.getAllByText('待查验').length).toBeGreaterThan(0)
  })

  it('无查验权限时禁用查验登记且行内操作隐藏', async () => {
    render(TaxInvoicePool, { props: { client: buildClient(), canFile: false } })

    expect(await screen.findByRole('button', { name: '查验登记' })).toBeDisabled()
    expect(screen.getByText('fin:tax:file')).toBeInTheDocument()
    expect(screen.queryAllByRole('button', { name: '查验' })).toHaveLength(0)
    expect(screen.queryAllByRole('button', { name: '入账' })).toHaveLength(0)
  })

  it('有查验权限时待查验发票可查验，已入账发票提示不可重复登记', async () => {
    render(TaxInvoicePool, { props: { client: buildClient(), canFile: true } })
    await screen.findByText('23889909')

    const verifyButtons = screen.getAllByRole('button', { name: '查验' })
    expect(verifyButtons.some(button => !button.disabled)).toBe(true)

    const registerButtons = screen.getAllByRole('button', { name: '入账' })
    expect(registerButtons.some(button => button.disabled)).toBe(true)
    expect(registerButtons.some(button => (button.getAttribute('title') || '').includes('请先完成发票查验'))).toBe(true)
  })

  it('空列表展示空态', async () => {
    render(TaxInvoicePool, {
      props: {
        client: {
          taxInvoices: async () => ({
            items: [],
            total: 0,
            summary: { amount: 0, taxAmount: 0, pending: 0, abnormal: 0 }
          }),
          taxPeriods: async () => ({ items: [] }),
          taxRates: async () => ({ items: [] })
        },
        canFile: true
      }
    })

    expect(await screen.findByText('没有符合条件的发票')).toBeInTheDocument()
  })
})
