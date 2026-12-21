import { describe, expect, it } from 'vitest'
import { timeOfDay, timeText, toLocalInput, toUtcIso, today } from './format'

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

describe('TMS 时间展示', () => {
  it('详情时间按本地时区还原，不再直接截取 UTC 字符串', () => {
    const iso = '2026-12-22T01:00:00Z'
    const date = new Date(iso)
    const expected = `${today(date)} ${String(date.getHours()).padStart(2, '0')}:${String(
      date.getMinutes()
    ).padStart(2, '0')}`
    expect(timeText(iso)).toBe(expected)
    // 本地 08:00 提交后回填到表单仍是 08:00（UTC 与本地往返一致）
    expect(toUtcIso(toLocalInput(iso))).toBe(iso)
  })

  it('无值显示占位，纯日期原样展示', () => {
    expect(timeText('')).toBe('—')
    expect(timeText('2026-12-22')).toBe('2026-12-22')
    expect(toLocalInput('')).toBe('')
  })

  it('班次下拉只取本地时区 HH:mm，与详情口径一致（DEF-09）', () => {
    const iso = '2026-12-22T00:00:00Z'
    const date = new Date(iso)
    const expected = `${String(date.getHours()).padStart(2, '0')}:${String(
      date.getMinutes()
    ).padStart(2, '0')}`
    expect(timeOfDay(iso)).toBe(expected)
    // 东八区下 UTC 00:00 应展示 08:00，而不是直接切字符串得到的 00:00
    expect(timeOfDay('2026-12-22T00:00:00Z')).toMatch(/^\d{2}:\d{2}$/)
    expect(timeOfDay('')).toBe('—')
  })
})
