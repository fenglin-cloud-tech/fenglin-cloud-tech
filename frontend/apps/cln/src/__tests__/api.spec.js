import { afterEach, describe, expect, it, vi } from 'vitest'
import { createApi, newIdempotencyKey, newRequestId } from '../api'

function jsonResponse(payload, status = 200) {
  return {
    ok: status >= 200 && status < 300,
    status,
    text: async () => JSON.stringify(payload)
  }
}

describe('医疗接口客户端', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('查询请求带令牌、租户、应用与请求号，不带幂等键', async () => {
    const fetchMock = vi.fn(async () => jsonResponse({ code: 'OK', data: { items: [], total: 0 } }))
    global.fetch = fetchMock
    const api = createApi({
      mock: false,
      token: 'token-1',
      apiBase: 'https://api.example.com',
      tenantId: 'tnt_1'
    })
    const page = await api.listPatients({ keyword: '张', page: 1, size: 10 })
    expect(page.total).toBe(0)

    const [url, options] = fetchMock.mock.calls[0]
    expect(url).toBe('https://api.example.com/api/cln/patients?keyword=%E5%BC%A0&page=1&size=10')
    expect(options.method).toBe('GET')
    expect(options.headers.Authorization).toBe('Bearer token-1')
    expect(options.headers['X-FL-Tenant']).toBe('tnt_1')
    expect(options.headers['X-FL-App-Id']).toBe('fl-cln-web')
    expect(options.headers['X-FL-Request-Id']).toBeTruthy()
    expect(options.headers['Idempotency-Key']).toBeUndefined()
  })

  it('401 触发会话失效回调，供壳层收起操作入口', async () => {
    global.fetch = vi.fn(async () =>
      jsonResponse({ code: 'FL100401', message: '令牌已失效' }, 401))
    const onAuthError = vi.fn()
    const api = createApi({
      mock: false,
      token: 'stale',
      apiBase: 'https://api.example.com',
      onAuthError
    })
    await expect(api.listPatients({ page: 1, size: 10 })).rejects.toMatchObject({
      code: 'FL100401'
    })
    expect(onAuthError).toHaveBeenCalledTimes(1)
  })

  it('业务错误不触发会话失效回调', async () => {
    global.fetch = vi.fn(async () =>
      jsonResponse({ code: 'FL210209', message: '已存在相同身份患者' }, 409))
    const onAuthError = vi.fn()
    const api = createApi({
      mock: false,
      token: 't',
      apiBase: 'https://api.example.com',
      onAuthError
    })
    await expect(api.listPatients({ page: 1, size: 10 })).rejects.toMatchObject({
      code: 'FL210209'
    })
    expect(onAuthError).not.toHaveBeenCalled()
  })

  it('写请求自动生成幂等键，业务错误码映射为异常', async () => {
    const fetchMock = vi.fn(async () =>
      jsonResponse(
        { code: 'FL210209', message: '已存在相同身份患者', requestId: 'req-9' },
        409
      )
    )
    global.fetch = fetchMock
    const api = createApi({ mock: false, token: 't', apiBase: 'https://api.example.com' })
    await expect(
      api.createPatient({
        name: '张伟',
        gender: 'MALE',
        birthDate: '1978-04-12',
        insuranceType: 'SELF_PAY',
        privacyConsent: true
      })
    ).rejects.toMatchObject({ code: 'FL210209', status: 409, requestId: 'req-9' })

    const [, options] = fetchMock.mock.calls[0]
    expect(options.headers['Idempotency-Key']).toBeTruthy()
    expect(options.body).toContain('"privacyConsent":true')
  })

  it('HTTP 200 但业务 code 非 OK 时也抛错', async () => {
    global.fetch = vi.fn(async () =>
      jsonResponse({ code: 'FL210203', message: '状态冲突' }, 200)
    )
    const api = createApi({ mock: false, token: 't', apiBase: '' })
    await expect(api.getPatient('pat_1')).rejects.toMatchObject({
      code: 'FL210203',
      status: 200
    })
  })

  it('空响应体提示网关未就绪', async () => {
    global.fetch = vi.fn(async () => ({ ok: true, status: 200, text: async () => '' }))
    const api = createApi({ mock: false, token: 't', apiBase: '' })
    await expect(api.getVisit('vis_1')).rejects.toThrow('非 JSON')
  })

  it('请求号与幂等键长度可控且互不相同', () => {
    const first = newRequestId()
    const second = newRequestId()
    expect(first).not.toBe(second)
    expect(newIdempotencyKey().length).toBeLessThanOrEqual(80)
  })
})
