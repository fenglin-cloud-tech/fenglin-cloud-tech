import { afterEach, describe, expect, it, vi } from 'vitest'
import { createMockTransport } from '../index'
import { PLAN_COVERAGE } from '../fixtures'

function transport() {
  return createMockTransport(undefined, { delay: 0 })
}

const baseTenant = {
  tenantCode: 'acme',
  tenantName: 'ACME 精密制造有限公司',
  industryCode: 'MANUFACTURING_DISCRETE',
  planCode: 'ULTIMATE',
  suiteCodes: ['MFG_DISCRETE'],
  admin: { username: 'acme_admin', displayName: 'ACME 管理员' },
  sampleData: true,
  confirmSampleData: true
}

afterEach(() => {
  vi.useRealTimers()
})

describe('管理端套件 mock 契约', () => {
  it('套件列表不返回清单数组，详情返回 04 定义的字段', async () => {
    const mock = transport()
    const list = await mock.handle('/api/admin/suites?size=100')
    expect(list.total).toBe(7)
    expect(list.items[0]).not.toHaveProperty('units')
    expect(list.items[0]).toHaveProperty('latestVersion')
    expect(list.items[0]).toHaveProperty('industryCode')

    const detail = await mock.handle('/api/admin/suites/TRADE_DISTRIBUTION')
    expect(detail.suiteCode).toBe('TRADE_DISTRIBUTION')
    expect(detail.version.checksum).toHaveLength(64)
    expect(detail.units.length).toBeGreaterThan(20)
    expect(detail.kpis).toHaveLength(5)
    expect(detail.sampleDocuments.length).toBeGreaterThan(0)
  })

  it('套餐未覆盖必选单元时返回 FL110601', async () => {
    const mock = transport()
    expect(PLAN_COVERAGE.BASIC).not.toContain('P2-01')
    await expect(
      mock.handle('/api/admin/tenants', {
        method: 'POST',
        headers: { 'Idempotency-Key': 'k-basic' },
        body: { ...baseTenant, planCode: 'BASIC' }
      })
    ).rejects.toMatchObject({ code: 'FL110601', status: 422 })
  })

  it('开通为异步编排，轮询后可取到 ACTIVE 与套件安装实例', async () => {
    vi.useFakeTimers()
    vi.setSystemTime(new Date('2026-12-20T00:00:00Z'))
    const mock = transport()

    const created = await mock.handle('/api/admin/tenants', {
      method: 'POST',
      headers: { 'Idempotency-Key': 'k-1' },
      body: baseTenant
    })
    expect(created.status).toBe('PROVISIONING')
    expect(created.estimatedSteps).toBe(8)

    // 同键重复请求返回同一开通实例（04 §2.1.1 幂等）
    const duplicated = await mock.handle('/api/admin/tenants', {
      method: 'POST',
      headers: { 'Idempotency-Key': 'k-1' },
      body: baseTenant
    })
    expect(duplicated.provisioningId).toBe(created.provisioningId)

    vi.setSystemTime(new Date('2026-12-20T00:05:00Z'))
    const provisioning = await mock.handle(`/api/admin/tenants/${created.tenantId}/provisioning`)
    expect(provisioning.status).toBe('ACTIVE')
    expect(provisioning.steps.every(step => step.status === 'DONE')).toBe(true)

    const installs = await mock.handle(`/api/admin/tenants/${created.tenantId}/suite-installations`)
    expect(installs).toHaveLength(1)
    expect(installs[0]).toMatchObject({ suiteCode: 'MFG_DISCRETE', status: 'INSTALLED' })
  })

  it('升级目标版本需高于当前版本，完成后版本号更新', async () => {
    vi.useFakeTimers()
    vi.setSystemTime(new Date('2026-12-20T00:00:00Z'))
    const mock = transport()

    await expect(
      mock.handle('/api/admin/tenants/tnt_demo/suite-installations/ins_demo_mfg/upgrade', {
        method: 'POST',
        headers: { 'Idempotency-Key': 'u-0' },
        body: { version: '0.9.0' }
      })
    ).rejects.toMatchObject({ code: 'FL110203', status: 409 })

    const upgrading = await mock.handle('/api/admin/tenants/tnt_demo/suite-installations/ins_demo_mfg/upgrade', {
      method: 'POST',
      headers: { 'Idempotency-Key': 'u-1' },
      body: { version: '1.1.0' }
    })
    expect(upgrading.status).toBe('UPGRADING')

    vi.setSystemTime(new Date('2026-12-20T00:05:00Z'))
    const upgraded = await mock.handle('/api/admin/tenants/tnt_demo/suite-installations/ins_demo_mfg')
    expect(upgraded.status).toBe('INSTALLED')
    expect(upgraded.suiteVersion).toBe('1.1.0')
  })

  it('卸载仅停用入口与权益，最终置 UNINSTALLED', async () => {
    vi.useFakeTimers()
    vi.setSystemTime(new Date('2026-12-20T00:00:00Z'))
    const mock = transport()

    const uninstalling = await mock.handle('/api/admin/tenants/tnt_demo/suite-installations/ins_demo_grp', {
      method: 'DELETE',
      headers: { 'Idempotency-Key': 'd-1' }
    })
    expect(uninstalling.status).toBe('UNINSTALLING')

    vi.setSystemTime(new Date('2026-12-20T00:05:00Z'))
    const uninstalled = await mock.handle('/api/admin/tenants/tnt_demo/suite-installations/ins_demo_grp')
    expect(uninstalled.status).toBe('UNINSTALLED')
    expect(uninstalled.result).toBeNull()
  })

  it('失败的开通实例可从第一个未完成步骤重试', async () => {
    vi.useFakeTimers()
    vi.setSystemTime(new Date('2026-12-20T00:00:00Z'))
    const mock = transport()

    const retried = await mock.handle('/api/admin/tenants/tnt_partner/provisioning/retry', { method: 'POST' })
    expect(retried.status).toBe('PROVISIONING')
    expect(retried.lastError).toBeNull()
    expect(retried.steps.find(step => step.status === 'PENDING').stepCode).toBe('ORG_ROOT')

    vi.setSystemTime(new Date('2026-12-20T00:05:00Z'))
    const provisioning = await mock.handle('/api/admin/tenants/tnt_partner/provisioning')
    expect(provisioning.status).toBe('ACTIVE')
  })
})
