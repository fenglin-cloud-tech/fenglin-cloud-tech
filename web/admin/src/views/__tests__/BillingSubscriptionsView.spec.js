import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import { createMemoryHistory, createRouter } from 'vue-router'

const apiMock = vi.hoisted(() => ({
  tenants: vi.fn(),
  billingPlans: vi.fn(),
  billingPlan: vi.fn(),
  billingSubscription: vi.fn(),
  createBillingSubscription: vi.fn(),
  activateBillingSubscription: vi.fn(),
  changeBillingSubscription: vi.fn(),
  changeBillingSubscriptionSeats: vi.fn(),
  changeBillingSubscriptionItems: vi.fn(),
  renewBillingSubscription: vi.fn(),
  suspendBillingSubscription: vi.fn(),
  resumeBillingSubscription: vi.fn(),
  cancelBillingSubscription: vi.fn()
}))

vi.mock('../../api', () => ({
  USING_MOCK: false,
  createIdempotencyKey: () => 'test-key',
  api: apiMock
}))

const { default: BillingSubscriptionsView } = await import('../BillingSubscriptionsView.vue')
const { session } = await import('../../store')

const tenant = {
  tenantId: 'tnt_second',
  tenantCode: 'second',
  tenantName: '丰麟云创制造示范',
  planCode: 'BASIC',
  seatQuota: 50,
  isolationLevel: 1,
  status: 'ACTIVE'
}

const planSummary = {
  planCode: 'BASIC',
  productCode: 'FL-HUB',
  planName: '基础版',
  edition: 'BASIC',
  status: 'PUBLISHED',
  latestVersion: 2,
  description: '小微企业'
}

const planDetail = {
  ...planSummary,
  versions: [
    {
      version: 2,
      billingCycle: 'MONTH',
      currency: 'CNY',
      basePrice: '4999.0000',
      minSeats: 10,
      maxSeats: 200,
      quota: { seat: 50, apiQps: 120, storageGb: 100 },
      effectiveFrom: '2026-07-01',
      effectiveTo: null,
      status: 'PUBLISHED',
      checksum: 'sha256:test',
      meters: [
        {
          meterCode: 'seat_active',
          includedQty: '50',
          overagePrice: '38.0000',
          aggregation: 'MAX',
          resetPeriod: 'MONTH',
          enforcement: 'HARD'
        }
      ],
      units: [
        { unitCode: 'P0-1', included: true, addonPrice: '0.0000', defaultSeats: null },
        { unitCode: 'P2-08', included: false, addonPrice: '480.0000', defaultSeats: null }
      ]
    }
  ]
}

function buildSubscription(status = 'TRIAL') {
  return {
    subscriptionId: 'sub_tnt_second_basic',
    tenantId: 'tnt_second',
    productCode: 'FL-HUB',
    planCode: 'BASIC',
    planVersion: 2,
    status,
    billingCycle: 'MONTH',
    startAt: '2026-12-13T00:00:00Z',
    currentPeriodStart: '2026-12-13T00:00:00Z',
    currentPeriodEnd: '2027-01-13T00:00:00Z',
    trialEndAt: '2026-12-27T00:00:00Z',
    cancelAtPeriodEnd: false,
    seats: 50,
    autoRenew: true,
    source: 'ADMIN',
    revision: 1,
    units: ['P0-1'],
    planSnapshot: {
      planCode: 'BASIC',
      planVersion: 2,
      edition: 'BASIC',
      seats: 50,
      quota: { seat: 50, apiQps: 120, storageGb: 100 },
      units: ['P0-1']
    }
  }
}

function buildRouter() {
  const stub = { template: '<div />' }
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: stub },
      { path: '/dashboard', component: stub },
      { path: '/login', component: stub },
      { path: '/billing/plans', component: stub },
      { path: '/billing/subscriptions', component: stub },
      { path: '/billing/usage', component: stub },
      { path: '/billing/bills', component: stub },
      { path: '/billing/invoices', component: stub },
      { path: '/billing/provisioning', component: stub }
    ]
  })
}

async function mountView() {
  const router = buildRouter()
  router.push('/billing/subscriptions')
  await router.isReady()
  render(BillingSubscriptionsView, { global: { plugins: [router] } })
}

beforeEach(() => {
  vi.clearAllMocks()
  window.localStorage.clear()
  session.token = 'test-token'
  session.user = { displayName: '平台管理员' }
  apiMock.tenants.mockResolvedValue([tenant])
  apiMock.billingPlans.mockResolvedValue({ items: [planSummary], total: 1 })
  apiMock.billingPlan.mockResolvedValue(planDetail)
  apiMock.billingSubscription.mockResolvedValue(buildSubscription('TRIAL'))
  apiMock.activateBillingSubscription.mockResolvedValue(buildSubscription('ACTIVE'))
})

describe('BillingSubscriptionsView 订阅管理', () => {
  it('试用订阅展示转正入口，确认后调用 activate 接口', async () => {
    await mountView()

    const activateButton = await screen.findByRole('button', { name: '试用转正' })
    expect(screen.queryByRole('button', { name: '恢复订阅' })).not.toBeInTheDocument()

    await fireEvent.click(activateButton)
    await fireEvent.click(screen.getByRole('button', { name: '确认执行' }))

    await waitFor(() =>
      expect(apiMock.activateBillingSubscription).toHaveBeenCalledWith(
        'test-token',
        'sub_tnt_second_basic'
      )
    )
  })

  it('停用状态只开放恢复入口，不展示转正与加购', async () => {
    apiMock.billingSubscription.mockResolvedValue(buildSubscription('SUSPENDED'))
    await mountView()

    expect(await screen.findByRole('button', { name: '恢复订阅' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '试用转正' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '加购 / 移除单元' })).not.toBeInTheDocument()
  })
})
