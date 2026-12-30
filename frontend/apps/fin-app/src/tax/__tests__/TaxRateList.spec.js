import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import TaxRateList from '../TaxRateList.vue'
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
    taxRates: params => transport.handle(withQuery('/api/fin/tax/rates', params)),
    createTaxRate: vi.fn(),
    updateTaxRate: vi.fn()
  }
}

describe('税率税码维护', () => {
  it('无维护权限时禁用新增并隐藏编辑入口', async () => {
    render(TaxRateList, { props: { client: buildClient(), canWrite: false } })

    expect(await screen.findByRole('button', { name: '新增税码' })).toBeDisabled()
    expect(screen.getByText('fin:tax:write')).toBeInTheDocument()
    expect(screen.queryAllByRole('button', { name: '编辑' })).toHaveLength(0)
  })

  it('系统预置税码不可编辑并说明原因，自定义税码可编辑', async () => {
    render(TaxRateList, { props: { client: buildClient(), canWrite: true } })
    await screen.findByText('VAT13')

    const systemRow = screen.getByText('VAT13').closest('tr')
    const systemEdit = systemRow.querySelector('button')
    expect(systemEdit).toBeDisabled()
    expect(systemEdit.getAttribute('title')).toContain('系统预置税码不可修改')

    const customRow = screen.getByText('VAT03').closest('tr')
    const customEdit = customRow.querySelector('button')
    expect(customEdit).toBeEnabled()
  })

  it('新增税码提交后调用创建接口', async () => {
    const client = buildClient()
    client.createTaxRate = vi.fn().mockResolvedValue({})
    render(TaxRateList, { props: { client, canWrite: true } })

    await fireEvent.click(await screen.findByRole('button', { name: '新增税码' }))
    await fireEvent.update(screen.getByPlaceholderText('如 VAT13'), 'VAT05')
    await fireEvent.update(screen.getByPlaceholderText('如 增值税 13%'), '增值税 5%')
    await fireEvent.click(screen.getByRole('button', { name: '保存' }))

    expect(client.createTaxRate).toHaveBeenCalledTimes(1)
    expect(client.createTaxRate.mock.calls[0][0].code).toBe('VAT05')
    expect(client.createTaxRate.mock.calls[0][0].rate).toBeCloseTo(0.13, 6)
  })
})
