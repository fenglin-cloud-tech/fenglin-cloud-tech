import { describe, expect, it } from 'vitest'
import { toUtcIso } from './format'

describe('TMS 时间格式', () => {
  it('datetime-local 本地时间转成带 Z 的 UTC ISO', () => {
    // 契约要求带时区；浏览器按本地时区解析后转 UTC，不再把本地时间当 UTC 直接提交
    const expected = new Date('2026-12-22T09:00').toISOString().replace(/\.\d{3}Z$/, 'Z')
    expect(toUtcIso('2026-12-22T09:00')).toBe(expected)
    expect(toUtcIso('2026-12-22T09:00')).toMatch(/Z$/)
  })

  it('空值与非法值返回 null，由页面必填校验兜底', () => {
    expect(toUtcIso('')).toBeNull()
    expect(toUtcIso(null)).toBeNull()
    expect(toUtcIso('不是时间')).toBeNull()
  })
})
