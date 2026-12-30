import { describe, expect, it } from 'vitest'
import { createMockTransport } from '../transport'

function transport() {
  return createMockTransport({ latency: 0 })
}

describe('智能域 mock 传输层', () => {
  it('预测总览返回实际与预测序列、模型与回测', async () => {
    const client = transport()
    const overview = await client.handle('/api/ai/forecast/overview?metric=sales&periods=6&modelId=ensemble')
    expect(overview.metric.key).toBe('sales')
    expect(overview.metric.label).toBe('销售收入')
    expect(overview.series).toHaveLength(18)
    expect(overview.series.filter(point => point.isFuture)).toHaveLength(6)
    expect(overview.series.filter(point => !point.isFuture)).toHaveLength(12)
    expect(overview.models).toHaveLength(4)
    expect(overview.models.find(model => model.id === 'ensemble').accuracy).toBe(95.2)
    expect(overview.backtest.samples).toBe(6)
    expect(overview.summary.nextPeriod).toMatch(/^\d{4}-\d{2}$/)
    expect(overview.summary.lower).toBeLessThan(overview.summary.forecastValue)
    expect(overview.summary.upper).toBeGreaterThan(overview.summary.forecastValue)
    expect(overview.run).toBeTruthy()
  })

  it('现金流预测与销售预测使用不同量级', async () => {
    const client = transport()
    const sales = await client.handle('/api/ai/forecast/overview?metric=sales&periods=6')
    const cash = await client.handle('/api/ai/forecast/overview?metric=cashflow&periods=6')
    expect(cash.metric.label).toBe('经营现金流')
    expect(cash.summary.forecastValue).toBeLessThan(sales.summary.forecastValue)
  })

  it('手动重算生成运行记录并刷新总览', async () => {
    const client = transport()
    const before = await client.handle('/api/ai/forecast/overview?metric=sales&dimension=ALL&periods=6')
    const result = await client.handle('/api/ai/forecast/runs', {
      method: 'POST',
      body: { metric: 'sales', dimension: 'region:EAST', periods: 6, modelId: 'lightgbm' },
      actor: '测试员'
    })
    expect(result.run.status).toBe('SUCCESS')
    expect(result.run.by).toBe('测试员')
    expect(result.run.modelId).toBe('lightgbm')
    expect(result.overview.dimensionLabel).toBe('华东大区')
    expect(result.overview.run.id).toBe(result.run.id)
    expect(result.overview.summary.forecastValue).not.toBe(before.summary.forecastValue)
  })

  it('客户流失分层、特征贡献与负责人筛选', async () => {
    const client = transport()
    const all = await client.handle('/api/ai/risk/customers')
    expect(all.total).toBe(20)
    expect(all.board.map(item => item.level)).toEqual(['HIGH', 'MEDIUM', 'LOW'])
    expect(all.board.reduce((sum, item) => sum + item.count, 0)).toBe(20)
    expect(all.board.find(item => item.level === 'HIGH').count).toBe(6)
    expect(all.drivers).toHaveLength(5)
    expect(all.owners.length).toBeGreaterThan(1)

    const high = await client.handle('/api/ai/risk/customers?level=HIGH')
    expect(high.items).toHaveLength(6)
    expect(high.items.every(item => item.level === 'HIGH')).toBe(true)

    const filtered = await client.handle('/api/ai/risk/customers?keyword=华东智造')
    expect(filtered.items).toHaveLength(1)
    expect(filtered.items[0].features).toHaveLength(5)
  })

  it('客户详情与跟进记录写入风险台账', async () => {
    const client = transport()
    const detail = await client.handle('/api/ai/risk/customers/cus_001')
    expect(detail.name).toContain('华东智造')
    expect(detail.reasons.length).toBeGreaterThan(0)
    expect(detail.followUps.length).toBeGreaterThan(0)

    await expect(client.handle('/api/ai/risk/customers/cus_001/follow-ups', {
      method: 'POST',
      body: { note: '   ' }
    })).rejects.toMatchObject({ status: 400 })

    const result = await client.handle('/api/ai/risk/customers/cus_001/follow-ups', {
      method: 'POST',
      body: { channel: 'VISIT', note: '完成高层回访，客户关注权限治理', result: '同意联合评审' },
      actor: '测试员'
    })
    expect(result.followUp.by).toBe('测试员')
    expect(result.customer.status).toBe('FOLLOWING')
    expect(result.customer.followUps[0].note).toContain('高层回访')
  })

  it('经营异常列表与序列对比详情', async () => {
    const client = transport()
    const list = await client.handle('/api/ai/risk/anomalies')
    expect(list.total).toBe(6)
    expect(list.summary.p1).toBe(1)
    expect(list.items[0].points).toBeUndefined()

    const detail = await client.handle('/api/ai/risk/anomalies/ano_001')
    expect(detail.points).toHaveLength(14)
    expect(detail.points[0].upper).toBeGreaterThan(detail.points[0].lower)
    expect(detail.relatedCustomers.length).toBeGreaterThan(0)

    const p1 = await client.handle('/api/ai/risk/anomalies?level=P1')
    expect(p1.items.every(item => item.level === 'P1')).toBe(true)
  })

  it('审单队列、复核、留痕与批量处理', async () => {
    const client = transport()
    const overview = await client.handle('/api/ai/audit/overview?status=PENDING')
    expect(overview.summary.pending).toBe(11)
    expect(overview.summary.highRisk).toBe(4)
    expect(overview.items).toHaveLength(11)
    expect(overview.trail.length).toBeGreaterThan(0)
    expect(overview.items.every(item => item.status === 'PENDING')).toBe(true)

    const target = overview.items.find(item => item.level === 'HIGH')
    const reviewed = await client.handle(`/api/ai/audit/tickets/${target.id}/review`, {
      method: 'POST',
      body: { action: 'RETURN', comment: '缺少验收单，请补充后重新提交' },
      actor: '测试员'
    })
    expect(reviewed.ticket.status).toBe('RETURNED')
    expect(reviewed.ticket.reviewer).toBe('测试员')
    expect(reviewed.trail.toStatus).toBe('RETURNED')
    expect(reviewed.trail.comment).toContain('验收单')
    expect(reviewed.summary.pending).toBe(10)

    await expect(client.handle(`/api/ai/audit/tickets/${target.id}/review`, {
      method: 'POST',
      body: { action: 'APPROVE', comment: '' }
    })).rejects.toMatchObject({ status: 409 })

    const pending = await client.handle('/api/ai/audit/overview?status=PENDING')
    const batchIds = pending.items.slice(0, 2).map(item => item.id)
    const batch = await client.handle('/api/ai/audit/reviews/batch', {
      method: 'POST',
      body: { ids: [...batchIds, target.id], action: 'APPROVE', comment: '批量通过，材料齐全' },
      actor: '测试员'
    })
    expect(batch.processed).toHaveLength(2)
    expect(batch.skipped).toHaveLength(1)
    expect(batch.summary.pending).toBe(8)
  })

  it('审单详情包含命中规则与处理轨迹', async () => {
    const client = transport()
    const overview = await client.handle('/api/ai/audit/overview?status=PENDING')
    const detail = await client.handle(`/api/ai/audit/tickets/${overview.items[0].id}`)
    expect(detail.rules.length).toBeGreaterThanOrEqual(4)
    expect(detail.rules.some(rule => rule.hit)).toBe(true)
    expect(detail.history.length).toBeGreaterThan(0)
    expect(detail.suggestion.action).toMatch(/APPROVE|RETURN|ESCALATE/)
    expect(detail.trail.length).toBeGreaterThanOrEqual(0)
  })

  it('问答支持新建会话、追问与历史会话', async () => {
    const client = transport()
    const sessions = await client.handle('/api/ai/assistant/sessions')
    expect(sessions.items).toHaveLength(4)
    expect(sessions.items[0].messageCount).toBeGreaterThan(0)

    await expect(client.handle('/api/ai/assistant/ask', {
      method: 'POST',
      body: { question: '  ' }
    })).rejects.toMatchObject({ status: 400 })

    const first = await client.handle('/api/ai/assistant/ask', {
      method: 'POST',
      body: { question: '本月销售收入完成情况如何？' },
      actor: '测试员'
    })
    expect(first.sessionId).toBeTruthy()
    expect(first.answer.citations.length).toBeGreaterThan(0)
    expect(first.answer.points.length).toBeGreaterThan(0)
    expect(first.session.title).toContain('销售收入')

    const loaded = await client.handle(`/api/ai/assistant/sessions/${first.sessionId}`)
    expect(loaded.messages).toHaveLength(2)

    const follow = await client.handle('/api/ai/assistant/ask', {
      method: 'POST',
      body: {
        sessionId: first.sessionId,
        question: '华东大区的贡献是多少？',
        followUpOf: first.answer.id
      }
    })
    expect(follow.answer.followUpOf).toBe(first.answer.id)
    const reloaded = await client.handle(`/api/ai/assistant/sessions/${first.sessionId}`)
    expect(reloaded.messages).toHaveLength(4)

    const riskAnswer = await client.handle('/api/ai/assistant/ask', {
      method: 'POST',
      body: { question: '哪些客户的流失风险最高？' }
    })
    expect(riskAnswer.answer.text).toContain('高风险客户')
    expect(riskAnswer.answer.citations.some(item => item.type === 'MODEL')).toBe(true)
  })
})
