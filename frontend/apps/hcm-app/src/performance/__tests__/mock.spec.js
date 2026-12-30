import { describe, expect, it } from 'vitest'
import { createPerformanceMockTransport } from '../mock'

describe('绩效 mock 传输层', () => {
  it('目标进度按关键结果加权计算，并支持保存评价', async () => {
    const transport = createPerformanceMockTransport(undefined, { delay: 0 })

    const goals = await transport.handle('/api/hcm/performance/goals?cycleId=cyc_2026h2&scope=PERSONAL')
    expect(goals.items.length).toBeGreaterThan(0)

    const updated = await transport.handle('/api/hcm/performance/goals/goal_5001/progress', {
      method: 'POST',
      body: {
        keyResults: [
          { id: 'kr_1', current: 1.8, progress: 100 },
          { id: 'kr_2', current: 0.5, progress: 100 },
          { id: 'kr_3', current: 90, progress: 90 }
        ],
        confidence: 'ON_TRACK'
      }
    })
    expect(updated.progress).toBe(97)

    const submitted = await transport.handle('/api/hcm/performance/reviews/rev_6002/submit', {
      method: 'POST',
      body: {
        scores: { performance: 4.4, capability: 4.2, values: 4.5 },
        overall: 'A',
        highlights: '目标达成稳定，交付质量高。',
        improvements: '加强跨团队协同。',
        comment: '继续保持。'
      }
    })
    expect(submitted.status).toBe('SUBMITTED')
    expect(submitted.score).toBe(4.4)
  })

  it('存在未校准员工时禁止关闭周期', async () => {
    const transport = createPerformanceMockTransport(undefined, { delay: 0 })
    await expect(transport.handle('/api/hcm/performance/cycles/cyc_2026h2/close', {
      method: 'POST',
      body: { comment: '直接关闭' }
    })).rejects.toThrow('仍有员工未完成校准')
  })
})
