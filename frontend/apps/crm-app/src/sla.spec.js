import { describe, expect, it } from 'vitest'
import { countdownText, remainingMinutes, slaSnapshot } from './sla'

const base = {
  status: 'IN_PROGRESS',
  priority: 'P2',
  reportedAt: '2026-12-19T10:00:00',
  responseDueAt: '2026-12-19T12:00:00',
  resolveDueAt: '2026-12-19T18:00:00'
}

describe('服务 SLA 计算', () => {
  it('倒计时文案区分剩余与超时', () => {
    expect(countdownText(195)).toBe('3 小时 15 分')
    expect(countdownText(-45)).toBe('已超时 45 分')
    expect(countdownText(1500)).toBe('1 天 1 小时')
    expect(countdownText(null)).toBe('—')
  })

  it('剩余时间按时间戳计算，支持 Date 与字符串', () => {
    expect(remainingMinutes('2026-12-19T12:00:00', '2026-12-19T11:00:00')).toBe(60)
    expect(remainingMinutes(new Date('2026-12-19T12:00:00'), new Date('2026-12-19T13:00:00'))).toBe(-60)
  })

  it('正常、即将超时与已超时三态按剩余比例判定', () => {
    const normal = slaSnapshot(base, '2026-12-19T12:00:00')
    expect(normal.state).toBe('ON_TRACK')
    expect(normal.remainingMinutes).toBe(360)
    expect(normal.escalate).toBe(false)

    // 剩余 60 分钟，低于 20% 阈值同时触发「60 分钟」保护线
    const risk = slaSnapshot(base, '2026-12-19T17:00:00')
    expect(risk.state).toBe('AT_RISK')
    expect(risk.escalate).toBe(true)
    expect(risk.hint).toContain('20%')

    const breached = slaSnapshot(base, '2026-12-19T19:00:00')
    expect(breached.state).toBe('BREACHED')
    expect(breached.overdue).toBe(true)
    expect(breached.remainingMinutes).toBe(-60)
  })

  it('响应超时独立提示，已响应后不再标记', () => {
    const overdue = slaSnapshot({ ...base, respondedAt: '' }, '2026-12-19T12:30:00')
    expect(overdue.responseOverdue).toBe(true)

    const responded = slaSnapshot({ ...base, respondedAt: '2026-12-19T11:40:00' }, '2026-12-19T12:30:00')
    expect(responded.responseOverdue).toBe(false)
  })

  it('已解决工单按解决时间判定达标或超时', () => {
    const met = slaSnapshot({
      ...base,
      status: 'RESOLVED',
      resolvedAt: '2026-12-19T17:00:00'
    }, '2026-12-20T09:00:00')
    expect(met.state).toBe('MET')
    expect(met.overdue).toBe(false)

    const missed = slaSnapshot({
      ...base,
      status: 'CLOSED',
      resolvedAt: '2026-12-19T19:00:00',
      closedAt: '2026-12-19T20:00:00'
    }, '2026-12-20T09:00:00')
    expect(missed.state).toBe('BREACHED')
    expect(missed.escalate).toBe(true)
  })

  it('取消或暂停的工单不计入升级', () => {
    const cancelled = slaSnapshot({ ...base, status: 'CANCELLED' }, '2026-12-19T19:00:00')
    expect(cancelled.state).toBe('PAUSED')
    expect(cancelled.escalate).toBe(false)
  })
})
