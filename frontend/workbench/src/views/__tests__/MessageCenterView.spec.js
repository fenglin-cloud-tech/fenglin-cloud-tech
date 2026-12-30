import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import { createMemoryHistory, createRouter } from 'vue-router'

const messagesApi = vi.fn()
const readMessageApi = vi.fn()
const messageDetailApi = vi.fn()
const readAllApi = vi.fn()

vi.mock('../../api', () => ({
  USING_MOCK: true,
  api: {
    messages: (...args) => messagesApi(...args),
    messageDetail: (...args) => messageDetailApi(...args),
    readMessage: (...args) => readMessageApi(...args),
    readAllMessages: (...args) => readAllApi(...args),
    workbenchSummary: vi.fn(() =>
      Promise.resolve({ unreadTodoCount: 3, unreadMessageCount: 2, pendingTodoCount: 3 })
    )
  }
}))

const { default: MessageCenterView } = await import('../MessageCenterView.vue')

const allMessages = [
  {
    id: 'msg_001',
    category: 'APPROVAL',
    title: '你有 2 笔费用报销待审批',
    body: '费用报销 EXP202612010001 已进入你的审批队列。',
    level: 'HIGH',
    read: false,
    createdAt: '2026-12-17T01:25:00Z'
  },
  {
    id: 'msg_002',
    category: 'ANNOUNCEMENT',
    title: '2026 年度费用报销截止提醒',
    body: '请在 12 月 28 日前完成提交与审批。',
    level: 'NORMAL',
    read: true,
    createdAt: '2026-12-15T06:00:00Z'
  }
]

function buildRouter() {
  const stub = { template: '<div />' }
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: stub },
      { path: '/workbench', component: stub },
      { path: '/workbench/todos', component: stub },
      { path: '/workbench/messages', component: stub },
      { path: '/workbench/apps', component: stub },
      { path: '/workbench/billing', component: stub },
      { path: '/apps/expense', component: stub },
      { path: '/tenants', component: stub }
    ]
  })
}

async function mountView() {
  const router = buildRouter()
  router.push('/workbench/messages')
  await router.isReady()
  render(MessageCenterView, { global: { plugins: [router] } })
  return router
}

beforeEach(() => {
  messagesApi.mockReset()
  readMessageApi.mockReset()
  messageDetailApi.mockReset()
  readAllApi.mockReset()
  readMessageApi.mockResolvedValue({ id: 'msg_001', read: true })
  messageDetailApi.mockResolvedValue({
    ...allMessages[0],
    read: true,
    readAt: '2026-12-17T02:00:00Z'
  })
  readAllApi.mockResolvedValue({ unreadCount: 0 })
  messagesApi.mockImplementation(async () => ({
    items: allMessages,
    total: allMessages.length,
    counts: { total: 2, unread: 1, byCategory: { APPROVAL: 1, ANNOUNCEMENT: 1 } }
  }))
})

describe('MessageCenterView 消息中心', () => {
  it('按分类展示消息并在展开时标记已读', async () => {
    await mountView()

    expect(await screen.findByText('你有 2 笔费用报销待审批')).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: /全部消息/ })).toHaveAttribute('aria-selected', 'true')

    await fireEvent.click(screen.getByText('你有 2 笔费用报销待审批'))

    await waitFor(() => expect(messageDetailApi).toHaveBeenCalledTimes(1))
    expect(messageDetailApi.mock.calls[0][1]).toBe('msg_001')
    expect(screen.getByText('费用报销 EXP202612010001 已进入你的审批队列。')).toBeInTheDocument()
  })

  it('全部已读后列表为空时展示空态', async () => {
    await mountView()
    await screen.findByText('你有 2 笔费用报销待审批')

    messagesApi.mockImplementation(async () => ({
      items: [],
      total: 0,
      counts: { total: 2, unread: 0, byCategory: { APPROVAL: 1, ANNOUNCEMENT: 1 } }
    }))

    await fireEvent.click(screen.getByRole('button', { name: '全部已读' }))

    await waitFor(() => expect(readAllApi).toHaveBeenCalledTimes(1))
    expect(await screen.findByText('当前分类暂无消息')).toBeInTheDocument()
  })
})
