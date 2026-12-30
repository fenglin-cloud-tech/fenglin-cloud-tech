import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import TreasuryInstructions from '../TreasuryInstructions.vue'
import { createTreasuryMockTransport } from '../mock'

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
  const transport = createTreasuryMockTransport(undefined, { delay: 0 })
  return {
    treasuryInstructions: params =>
      transport.handle(withQuery('/api/fin/treasury/instructions', params)),
    createTreasuryInstruction: vi.fn(body =>
      transport.handle('/api/fin/treasury/instructions', { method: 'POST', body })),
    submitTreasuryInstruction: vi.fn(id =>
      transport.handle(`/api/fin/treasury/instructions/${id}/submit`, { method: 'POST', body: {} })),
    executeTreasuryInstruction: vi.fn((id, body) =>
      transport.handle(`/api/fin/treasury/instructions/${id}/execute`, { method: 'POST', body }))
  }
}

describe('收付款指令与执行', () => {
  it('无执行权限时执行按钮隐藏并说明缺少权限点', async () => {
    render(TreasuryInstructions, {
      props: {
        client: buildClient(),
        permissions: ['fin:treasury:read', 'fin:treasury:write'],
        userName: '林清'
      }
    })

    await screen.findByText('PI-2026-12-0021')
    expect(screen.queryAllByRole('button', { name: '执行' })).toHaveLength(0)
    expect(screen.getAllByText('fin:treasury:execute').length).toBeGreaterThan(0)
  })

  it('无编制权限时新建指令禁用', async () => {
    render(TreasuryInstructions, {
      props: {
        client: buildClient(),
        permissions: ['fin:treasury:read', 'fin:treasury:execute'],
        userName: '林清'
      }
    })

    expect(await screen.findByRole('button', { name: '新建收付款指令' })).toBeDisabled()
    expect(screen.getAllByText('fin:treasury:write').length).toBeGreaterThan(0)
  })

  it('待执行指令确认后调用执行接口', async () => {
    const client = buildClient()
    render(TreasuryInstructions, {
      props: {
        client,
        permissions: ['fin:treasury:read', 'fin:treasury:write', 'fin:treasury:execute'],
        userName: '林清'
      }
    })

    const row = (await screen.findByText('PI-2026-12-0021')).closest('tr')
    const execute = Array.from(row.querySelectorAll('button')).find(button => button.textContent.trim() === '执行')
    expect(execute).toBeEnabled()
    await fireEvent.click(execute)

    expect(await screen.findByRole('heading', { name: '执行收付款指令' })).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '确认执行' }))

    await waitFor(() => expect(client.executeTreasuryInstruction).toHaveBeenCalledTimes(1))
    expect(client.executeTreasuryInstruction.mock.calls[0][0]).toBe('ti_001')
  })

  it('草稿指令的执行按钮禁用并给出原因', async () => {
    render(TreasuryInstructions, {
      props: {
        client: buildClient(),
        permissions: ['fin:treasury:read', 'fin:treasury:write', 'fin:treasury:execute'],
        userName: '林清'
      }
    })

    const row = (await screen.findByText('PI-2026-12-0023')).closest('tr')
    const execute = Array.from(row.querySelectorAll('button')).find(button => button.textContent.trim() === '执行')
    expect(execute).toBeDisabled()
    expect(execute.getAttribute('title')).toContain('需先提交')
  })
})
