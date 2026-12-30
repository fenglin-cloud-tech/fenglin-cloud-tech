import { afterEach, describe, expect, it, vi } from 'vitest'

vi.mock('../mock', () => ({
  isMockEnabled: () => false,
  mockTransport: { handle: vi.fn() }
}))

const { api, onAuthError } = await import('../api')

describe('工作台 401/令牌版本失效统一处理', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    onAuthError(null)
  })

  it.each([
    [401, { code: 'FL100401', message: '令牌已失效' }],
    [403, { code: 'FL100403', message: '令牌版本失效' }]
  ])('HTTP %s 触发会话清理回调并抛出原始错误', async (status, payload) => {
    const handler = vi.fn()
    onAuthError(handler)
    vi.stubGlobal('fetch', vi.fn(async () => ({
      ok: false,
      status,
      json: async () => payload
    })))

    await expect(api.workbenchSummary('stale-token')).rejects.toMatchObject({
      code: payload.code,
      status
    })
    expect(handler).toHaveBeenCalledTimes(1)
  })

  it('权限类 403（FL110602）不误判为会话失效', async () => {
    const handler = vi.fn()
    onAuthError(handler)
    vi.stubGlobal('fetch', vi.fn(async () => ({
      ok: false,
      status: 403,
      json: async () => ({ code: 'FL110602', message: '当前租户未开通该应用' })
    })))

    await expect(api.workbenchSummary('token')).rejects.toMatchObject({ code: 'FL110602' })
    expect(handler).not.toHaveBeenCalled()
  })

  it('成功响应不触发会话清理', async () => {
    const handler = vi.fn()
    onAuthError(handler)
    vi.stubGlobal('fetch', vi.fn(async () => ({
      ok: true,
      status: 200,
      json: async () => ({ code: 'OK', data: { ok: true } })
    })))

    await expect(api.workbenchSummary('token')).resolves.toEqual({ ok: true })
    expect(handler).not.toHaveBeenCalled()
  })
})
