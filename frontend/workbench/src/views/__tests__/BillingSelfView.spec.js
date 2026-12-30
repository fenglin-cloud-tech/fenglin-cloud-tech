import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import { createMemoryHistory, createRouter } from 'vue-router'

const apiMock = vi.hoisted(() => ({
  workbenchSummary: vi.fn(),
  billingSubscription: vi.fn(),
  billingBills: vi.fn(),
  billingInvoices: vi.fn(),
  entitlements: vi.fn()
}))

vi.mock('../../api', () => ({
  USING_MOCK: true,
  api: apiMock
}))

const { default: BillingSelfView } = await import('../BillingSelfView.vue')
const { session } = await import('../../store')

const activeSubscription = {
  subscriptionId: 'sub_tnt_demo_pro',
  tenantId: 'tnt_demo',
  planCode: 'PRO',
  planVersion: 3,
  status: 'ACTIVE',
  billingCycle: 'MONTH',
  startAt: '2025-06-01T00:00:00Z',
  currentPeriodStart: '2026-12-01T00:00:00Z',
  currentPeriodEnd: '2027-01-01T00:00:00Z',
  trialEndAt: null,
  cancelAtPeriodEnd: false,
  seats: 800,
  autoRenew: true,
  source: 'SALES',
  revision: 7,
  units: ['P0-1', 'P0-2'],
  planSnapshot: {
    planCode: 'PRO',
    planVersion: 3,
    edition: 'PRO',
    seats: 800,
    quota: { seat: 500, apiQps: 120, storageGb: 500 },
    units: ['P0-1', 'P0-2']
  }
}

const entitlements = {
  tenantId: 'tnt_demo',
  version: 42,
  tenantStatus: 'ACTIVE',
  planCode: 'PRO',
  subscriptionStatus: 'ACTIVE',
  seatQuota: 500,
  seatUsed: 137,
  units: ['P0-1', 'P0-2'],
  expireAt: '2027-01-01T00:00:00Z'
}

const bills = [
  {
    billId: 'bill_202612_demo',
    billNo: 'BILL-202612-demo-0001',
    periodStart: '2026-12-01T00:00:00Z',
    periodEnd: '2027-01-01T00:00:00Z',
    currency: 'CNY',
    totalAmount: '43778.0000',
    paidAmount: '20000.0000',
    status: 'PARTIALLY_PAID',
    dueDate: '2026-12-15'
  }
]

const invoices = [
  {
    invoiceId: 'inv_202612_001',
    invoiceNo: 'INV-202612-0001',
    invoiceType: 'VAT_SPECIAL',
    title: '丰麟云创示范集团',
    totalAmount: '21200.0000',
    status: 'ISSUED',
    issuedAt: '2026-12-06T02:30:00Z',
    fileRef: 'mock://invoice/INV-202612-0001'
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
      { path: '/tenants', component: stub },
      { path: '/login', component: stub }
    ]
  })
}

async function mountView() {
  const router = buildRouter()
  router.push('/workbench/billing')
  await router.isReady()
  render(BillingSelfView, { global: { plugins: [router] } })
}

beforeEach(() => {
  vi.clearAllMocks()
  session.token = 'test-token'
  session.tenantId = 'tnt_demo'
  session.tenantName = '丰麟云创示范集团'
  session.user = { displayName: '张三' }
  apiMock.workbenchSummary.mockResolvedValue({
    pendingTodoCount: 1,
    unreadTodoCount: 1,
    unreadMessageCount: 0
  })
  apiMock.billingSubscription.mockResolvedValue(activeSubscription)
  apiMock.entitlements.mockResolvedValue(entitlements)
  apiMock.billingBills.mockResolvedValue({ items: bills, total: 1 })
  apiMock.billingInvoices.mockResolvedValue({ items: invoices, total: 1 })
})

describe('BillingSelfView 租户订阅自助页', () => {
  it('展示当前套餐、席位用量，并可切换到账单与发票', async () => {
    await mountView()

    expect((await screen.findAllByText(/专业版/)).length).toBeGreaterThan(0)
    expect(screen.getAllByText('137 / 500').length).toBeGreaterThan(0)

    await fireEvent.click(screen.getByRole('tab', { name: /账单/ }))
    expect(await screen.findByText('BILL-202612-demo-0001')).toBeInTheDocument()
    expect(screen.getByText('部分收款')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('tab', { name: /发票/ }))
    expect(await screen.findByText('INV-202612-0001')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '下载' })).toBeEnabled()
  })

  it('试用订阅展示剩余天数与无账单空态', async () => {
    apiMock.billingSubscription.mockResolvedValue({
      ...activeSubscription,
      subscriptionId: 'sub_tnt_second_basic',
      planCode: 'BASIC',
      status: 'TRIAL',
      seats: 50,
      trialEndAt: '2026-12-27T00:00:00Z',
      planSnapshot: { ...activeSubscription.planSnapshot, planCode: 'BASIC', edition: 'BASIC' }
    })
    apiMock.entitlements.mockResolvedValue({
      ...entitlements,
      planCode: 'BASIC',
      subscriptionStatus: 'TRIAL',
      seatQuota: 50,
      seatUsed: 42,
      expireAt: '2026-12-27T00:00:00Z'
    })
    apiMock.billingBills.mockResolvedValue({ items: [], total: 0 })
    apiMock.billingInvoices.mockResolvedValue({ items: [], total: 0 })

    await mountView()

    expect(await screen.findByText(/试用期剩余/)).toBeInTheDocument()
    expect(screen.getAllByText('42 / 50').length).toBeGreaterThan(0)

    await fireEvent.click(screen.getByRole('tab', { name: /账单/ }))
    expect(await screen.findByText('暂无账单')).toBeInTheDocument()
  })
})
