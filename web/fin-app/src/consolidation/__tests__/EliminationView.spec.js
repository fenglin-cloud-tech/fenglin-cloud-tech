import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import EliminationView from '../EliminationView.vue'
import { createConsolidationMockTransport } from '../mock'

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
  const transport = createConsolidationMockTransport(undefined, { delay: 0 })
  return {
    eliminations: params =>
      transport.handle(withQuery('/api/fin/consolidation/eliminations', params)),
    createElimination: vi.fn(body =>
      transport.handle('/api/fin/consolidation/eliminations', { method: 'POST', body })),
    postElimination: vi.fn((id, body) =>
      transport.handle(`/api/fin/consolidation/eliminations/${id}/post`, { method: 'POST', body }))
  }
}

describe('抵消分录编制与过账', () => {
  it('无编制权限时新增禁用，无过账权限时过账入口隐藏', async () => {
    render(EliminationView, {
      props: {
        client: buildClient(),
        canWrite: false,
        canApprove: false,
        userName: '林清'
      }
    })

    expect(await screen.findByRole('button', { name: '新增抵消分录' })).toBeDisabled()
    await screen.findByText('EL-2026-12-004')
    expect(screen.queryAllByRole('button', { name: '过账' })).toHaveLength(0)
    expect(screen.getAllByText('fin:consolidation:run').length).toBeGreaterThan(0)
  })

  it('编制人不可过账本人分录，他人草稿可过账', async () => {
    const client = buildClient()
    render(EliminationView, {
      props: {
        client,
        canWrite: true,
        canApprove: true,
        userName: '林清'
      }
    })

    const ownRow = (await screen.findByText('EL-2026-12-004')).closest('tr')
    const ownPost = Array.from(ownRow.querySelectorAll('button')).find(button => button.textContent.trim() === '过账')
    expect(ownPost).toBeDisabled()
    expect(ownPost.getAttribute('title')).toContain('审批分离')

    const otherRow = screen.getByText('EL-2026-12-008').closest('tr')
    const otherPost = Array.from(otherRow.querySelectorAll('button')).find(button => button.textContent.trim() === '过账')
    expect(otherPost).toBeEnabled()
    await fireEvent.click(otherPost)
    await fireEvent.click(await screen.findByRole('button', { name: '确认过账' }))

    await waitFor(() => expect(client.postElimination).toHaveBeenCalledTimes(1))
    expect(client.postElimination.mock.calls[0][0]).toBe('el_008')
  })

  it('新增抵消分录保存后调用创建接口', async () => {
    const client = buildClient()
    render(EliminationView, {
      props: {
        client,
        canWrite: true,
        canApprove: false,
        userName: '林清'
      }
    })

    await fireEvent.click(await screen.findByRole('button', { name: '新增抵消分录' }))
    await fireEvent.update(screen.getByPlaceholderText('如：内部往来期末余额抵销'), '期末内部往来抵销')
    await fireEvent.click(screen.getByRole('button', { name: '保存草稿' }))

    await waitFor(() => expect(client.createElimination).toHaveBeenCalledTimes(1))
    expect(client.createElimination.mock.calls[0][0].memo).toBe('期末内部往来抵销')
    expect(client.createElimination.mock.calls[0][0].amount).toBe(1000000)
  })
})
