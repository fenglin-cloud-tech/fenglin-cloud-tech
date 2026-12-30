import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import TravelRequests from '../TravelRequests.vue'
import { createTravelMockTransport } from '../mock'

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
  const transport = createTravelMockTransport(undefined, { delay: 0 })
  return {
    travelRequests: params => transport.handle(withQuery('/api/fin/travel/requests', params)),
    createTravelRequest: vi.fn(body => transport.handle('/api/fin/travel/requests', {
      method: 'POST',
      body
    })),
    submitTravelRequest: vi.fn(id => transport.handle(`/api/fin/travel/requests/${id}/submit`, {
      method: 'POST',
      body: {}
    })),
    approveTravelRequest: vi.fn((id, body) => transport.handle(`/api/fin/travel/requests/${id}/approve`, {
      method: 'POST',
      body
    })),
    rejectTravelRequest: vi.fn()
  }
}

describe('出差申请与审批', () => {
  it('无编制权限时禁用新建并提示缺少权限点', async () => {
    render(TravelRequests, {
      props: { client: buildClient(), canWrite: false, canApprove: false, userName: '林清' }
    })

    expect(await screen.findByRole('button', { name: '新建出差申请' })).toBeDisabled()
    expect(screen.getAllByText('fin:travel:write').length).toBeGreaterThan(0)
    expect(screen.queryAllByRole('button', { name: '审批' })).toHaveLength(0)
  })

  it('无审批权限时审批与驳回入口隐藏', async () => {
    render(TravelRequests, {
      props: { client: buildClient(), canWrite: true, canApprove: false, userName: '林清' }
    })

    await screen.findByText('BT-2026-12-0018')
    expect(screen.queryAllByRole('button', { name: '审批' })).toHaveLength(0)
    expect(screen.getAllByText('fin:travel:approve').length).toBeGreaterThan(0)
  })

  it('审批待审批申请后调用审批接口', async () => {
    const client = buildClient()
    render(TravelRequests, {
      props: { client, canWrite: true, canApprove: true, userName: '林清' }
    })

    const row = (await screen.findByText('BT-2026-12-0018')).closest('tr')
    const approve = Array.from(row.querySelectorAll('button')).find(button => button.textContent.includes('审批'))
    expect(approve).toBeEnabled()
    await fireEvent.click(approve)

    expect(await screen.findByRole('heading', { name: '审批出差申请' })).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '确认通过' }))

    await waitFor(() => expect(client.approveTravelRequest).toHaveBeenCalledTimes(1))
    expect(client.approveTravelRequest.mock.calls[0][0]).toBe('tr_0018')
  })

  it('新建申请保存并提交后调用创建接口', async () => {
    const client = buildClient()
    render(TravelRequests, {
      props: { client, canWrite: true, canApprove: false, userName: '林清' }
    })

    await fireEvent.click(await screen.findByRole('button', { name: '新建出差申请' }))
    await fireEvent.update(screen.getByPlaceholderText('出差城市'), '武汉')
    await fireEvent.update(screen.getByPlaceholderText('如：客户现场实施与验收'), '客户现场交付')
    await fireEvent.click(screen.getByRole('button', { name: '保存并提交审批' }))

    await waitFor(() => expect(client.createTravelRequest).toHaveBeenCalledTimes(1))
    expect(client.createTravelRequest.mock.calls[0][0].destination).toBe('武汉')
    expect(client.createTravelRequest.mock.calls[0][0].submit).toBe(true)
  })
})
