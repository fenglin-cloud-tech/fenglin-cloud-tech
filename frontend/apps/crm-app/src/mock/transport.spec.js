import { describe, expect, it } from 'vitest'
import { createMockTransport } from './transport'
import { createSeed } from './data'

function setup() {
  return createMockTransport(createSeed(), { delay: 0 })
}

describe('客户域 mock 传输层', () => {
  it('客户列表返回统计摘要并支持关键词过滤', async () => {
    const transport = setup()
    const page = await transport.handle('/api/crm/accounts?page=1&size=10', { method: 'GET' })
    expect(page.total).toBeGreaterThanOrEqual(9)
    expect(page.summary.total).toBe(page.total)
    expect(page.summary.pipelineAmount).toBeGreaterThan(0)

    const filtered = await transport.handle('/api/crm/accounts?keyword=华东智造', { method: 'GET' })
    expect(filtered.total).toBe(1)
    expect(filtered.items[0].name).toContain('华东智造')
    expect(filtered.items[0].openOpportunityCount).toBeGreaterThan(0)
  })

  it('客户 360 聚合商机、报价、合同与发票快照', async () => {
    const transport = setup()
    const data = await transport.handle('/api/crm/accounts/acc_1001/360', { method: 'GET' })
    expect(data.accountId).toBe('acc_1001')
    expect(data.summary.openOpportunityCount).toBeGreaterThan(0)
    expect(data.summary.contractAmount).toBeGreaterThan(0)
    expect(data.summary.unpaidAmount).toBeGreaterThan(0)
    expect(data.opportunities.length).toBeGreaterThan(0)
    expect(data.quotes.length).toBeGreaterThan(0)
    expect(data.contracts.length).toBeGreaterThan(0)
    expect(data.invoices.length).toBeGreaterThan(0)
  })

  it('新建客户校验必填与重名', async () => {
    const transport = setup()
    await expect(transport.handle('/api/crm/accounts', {
      method: 'POST',
      body: { name: '' }
    })).rejects.toThrow('请填写客户名称')

    await expect(transport.handle('/api/crm/accounts', {
      method: 'POST',
      body: { name: '华东智造集团有限公司' }
    })).rejects.toThrow('同名客户已存在')

    const created = await transport.handle('/api/crm/accounts', {
      method: 'POST',
      body: { name: '测试新客户有限公司', industry: 'IT', level: 'C', tags: ['测试'] }
    })
    expect(created.no).toMatch(/^CUS-/)
    expect(created.status).toBe('POTENTIAL')
  })

  it('线索转客户后状态变更且不可重复转换', async () => {
    const transport = setup()
    const result = await transport.handle('/api/crm/leads/lead_2003/convert', {
      method: 'POST',
      body: { name: '青禾食品集团有限公司', level: 'B' }
    })
    expect(result.lead.status).toBe('CONVERTED')
    expect(result.account.name).toBe('青禾食品集团有限公司')
    expect(result.account.contacts[0].name).toBe('白露')

    await expect(transport.handle('/api/crm/leads/lead_2003/convert', {
      method: 'POST',
      body: { name: '青禾食品集团有限公司' }
    })).rejects.toThrow('已转为客户')
  })

  it('商机阶段推进与赢输判定校验原因', async () => {
    const transport = setup()
    const advanced = await transport.handle('/api/crm/opportunities/opp_3003/advance', {
      method: 'POST',
      body: { stage: 'PROPOSAL' }
    })
    expect(advanced.stage).toBe('PROPOSAL')
    expect(advanced.probability).toBeCloseTo(0.45)
    expect(advanced.weightedAmount).toBeCloseTo(advanced.amount * 0.45, 2)

    await expect(transport.handle('/api/crm/opportunities/opp_3003/close', {
      method: 'POST',
      body: { result: 'LOST' }
    })).rejects.toThrow('输单原因')

    const won = await transport.handle('/api/crm/opportunities/opp_3003/close', {
      method: 'POST',
      body: { result: 'WON', reason: 'SOLUTION' }
    })
    expect(won.stage).toBe('WON')
    expect(won.probability).toBe(1)
  })

  it('报价版本、审批与转销售合同链路可用', async () => {
    const transport = setup()
    const quote = await transport.handle('/api/crm/quotes/quo_4002', { method: 'GET' })
    expect(quote.status).toBe('DRAFT')
    expect(quote.amount).toBeGreaterThan(0)

    const versioned = await transport.handle('/api/crm/quotes/quo_4002/versions', {
      method: 'POST',
      body: { note: '调整折扣' }
    })
    expect(versioned.version).toBe(2)
    expect(versioned.versionCount).toBe(2)

    const submitted = await transport.handle('/api/crm/quotes/quo_4002/submit', {
      method: 'POST',
      body: {}
    })
    expect(submitted.status).toBe('PENDING_APPROVAL')

    await expect(transport.handle('/api/crm/quotes/quo_4002/convert', {
      method: 'POST',
      body: {}
    })).rejects.toThrow('仅已批准')

    const approved = await transport.handle('/api/crm/quotes/quo_4002/approve', {
      method: 'POST',
      body: { decision: 'APPROVE', comment: '同意' }
    })
    expect(approved.status).toBe('APPROVED')
    expect(approved.approval.approver).toBeTruthy()

    const contract = await transport.handle('/api/crm/quotes/quo_4002/convert', {
      method: 'POST',
      body: { paymentTerms: 'NET_60' }
    })
    expect(contract.status).toBe('PENDING_SIGN')
    expect(contract.amount).toBeCloseTo(approved.amount, 2)

    const signed = await transport.handle(`/api/crm/contracts/${contract.id}/sign`, {
      method: 'POST',
      body: { clientSigner: '林双' }
    })
    expect(signed.status).toBe('SIGNED')
    expect(signed.clientSigner).toBe('林双')

    await expect(transport.handle(`/api/crm/contracts/${contract.id}/sign`, {
      method: 'POST',
      body: {}
    })).rejects.toThrow('仅待签署')
  })

  it('未知接口返回 404 错误码', async () => {
    const transport = setup()
    await expect(transport.handle('/api/crm/unknown', { method: 'GET' }))
      .rejects.toMatchObject({ status: 404, code: 'FL400404' })
  })

  it('服务工单列表返回 SLA 摘要并支持优先级与 SLA 过滤', async () => {
    const transport = setup()
    const page = await transport.handle('/api/crm/service/requests?page=1&size=20', { method: 'GET' })
    expect(page.total).toBeGreaterThanOrEqual(10)
    expect(page.summary.total).toBe(page.total)
    expect(page.summary.breached).toBeGreaterThan(0)
    expect(page.summary.atRisk).toBeGreaterThan(0)

    const p1 = await transport.handle('/api/crm/service/requests?priority=P1&size=20', { method: 'GET' })
    expect(p1.items.every(item => item.priority === 'P1')).toBe(true)
    expect(p1.items[0].slaStatus).toBeTruthy()

    const breached = await transport.handle('/api/crm/service/requests?slaStatus=BREACHED&size=20', { method: 'GET' })
    expect(breached.items.every(item => item.slaStatus === 'BREACHED')).toBe(true)
  })

  it('服务工单受理 → 派单 → 开工 → 解决 → 回访 → 关闭全流程', async () => {
    const transport = setup()
    const created = await transport.handle('/api/crm/service/requests', {
      method: 'POST',
      body: {
        accountName: '测试服务客户有限公司',
        product: '丰麟云枢 · 协同办公',
        description: '工作台无法登录',
        priority: 'P2',
        contactName: '测试联系人'
      },
      actor: '林清'
    })
    expect(created.no).toMatch(/^SR-/)
    expect(created.status).toBe('PENDING')
    expect(created.resolveDueAt).toBeTruthy()

    const dispatched = await transport.handle(`/api/crm/service/requests/${created.id}/dispatch`, {
      method: 'POST',
      body: { engineerId: 'eng_702' },
      actor: '林清'
    })
    expect(dispatched.status).toBe('ASSIGNED')
    expect(dispatched.engineerName).toBe('郑砚')
    expect(dispatched.respondedAt).toBeTruthy()

    const started = await transport.handle(`/api/crm/service/requests/${created.id}/start`, {
      method: 'POST',
      body: {}
    })
    expect(started.status).toBe('IN_PROGRESS')

    const resolved = await transport.handle(`/api/crm/service/requests/${created.id}/resolve`, {
      method: 'POST',
      body: { resolutionType: 'REMOTE', solution: '重置会话并刷新网关缓存' }
    })
    expect(resolved.status).toBe('RESOLVED')
    expect(resolved.resolution.solution).toContain('刷新网关')

    const followed = await transport.handle(`/api/crm/service/requests/${created.id}/follow-ups`, {
      method: 'POST',
      body: { result: 'RESOLVED', satisfaction: 5, comment: '响应很快' },
      actor: '林清'
    })
    expect(followed.request.followUp.satisfaction).toBe(5)
    expect(followed.request.satisfaction).toBe(5)

    const closed = await transport.handle(`/api/crm/service/requests/${created.id}/close`, {
      method: 'POST',
      body: {}
    })
    expect(closed.status).toBe('CLOSED')

    const records = await transport.handle('/api/crm/service/records?page=1&size=50', { method: 'GET' })
    expect(records.items.some(item => item.requestNo === created.no)).toBe(true)
    expect(records.summary.avgSatisfaction).toBeGreaterThan(0)
  })

  it('备件领用实时扣减库存并拒绝超量领用', async () => {
    const transport = setup()
    const before = await transport.handle('/api/crm/service/parts', { method: 'GET' })
    const gateway = before.find(item => item.id === 'part_801')

    const detail = await transport.handle('/api/crm/service/requests/srv_6001/parts', {
      method: 'POST',
      body: { partId: 'part_801', quantity: 2 },
      actor: '许知遥'
    })
    expect(detail.request.partCount).toBeGreaterThanOrEqual(3)
    expect(detail.parts.length).toBe(2)

    const after = await transport.handle('/api/crm/service/parts', { method: 'GET' })
    expect(after.find(item => item.id === 'part_801').stock).toBe(gateway.stock - 2)

    await expect(transport.handle('/api/crm/service/requests/srv_6001/parts', {
      method: 'POST',
      body: { partId: 'part_801', quantity: 999 }
    })).rejects.toThrow('库存不足')
  })

  it('服务合同、保养计划与工程师工作量聚合', async () => {
    const transport = setup()
    const contracts = await transport.handle('/api/crm/service/contracts', { method: 'GET' })
    expect(contracts.total).toBeGreaterThanOrEqual(5)
    expect(contracts.summary.expiring).toBeGreaterThan(0)

    const plans = await transport.handle('/api/crm/service/plans', { method: 'GET' })
    expect(plans.length).toBeGreaterThanOrEqual(5)
    expect(plans.some(item => item.status === 'OVERDUE')).toBe(true)

    const engineers = await transport.handle('/api/crm/service/engineers', { method: 'GET' })
    expect(engineers.length).toBeGreaterThanOrEqual(6)
    expect(engineers.find(item => item.id === 'eng_701').workload).toBeGreaterThan(0)
  })

  it('渠道经销商列表返回准入与返利摘要，支持等级与状态过滤', async () => {
    const transport = setup()
    const page = await transport.handle('/api/crm/channel/dealers?page=1&size=20', { method: 'GET' })
    expect(page.total).toBeGreaterThanOrEqual(11)
    expect(page.summary.pending).toBe(2)
    expect(page.summary.rebatePending).toBeGreaterThan(0)
    expect(page.items[0].status).toBe('PENDING')

    const pending = await transport.handle('/api/crm/channel/dealers?status=PENDING&size=20', { method: 'GET' })
    expect(pending.items.every(item => item.status === 'PENDING')).toBe(true)

    const gold = await transport.handle('/api/crm/channel/dealers?level=GOLD&size=20', { method: 'GET' })
    expect(gold.items.every(item => item.level === 'GOLD')).toBe(true)
  })

  it('经销商准入申请与审批通过后按等级应用返利比例', async () => {
    const transport = setup()
    await expect(transport.handle('/api/crm/channel/dealers', {
      method: 'POST',
      body: { name: '', contact: '张三', phone: '13800000000' }
    })).rejects.toThrow('请填写经销商名称')

    const created = await transport.handle('/api/crm/channel/dealers', {
      method: 'POST',
      body: {
        name: '测试渠道服务有限公司',
        contact: '张三',
        phone: '13800000000',
        level: 'SILVER',
        annualTarget: 2000000
      },
      actor: '孙域'
    })
    expect(created.status).toBe('PENDING')
    expect(created.admissionStage).toBe('SUBMITTED')

    const approved = await transport.handle(`/api/crm/channel/dealers/${created.id}/approve`, {
      method: 'POST',
      body: { decision: 'APPROVED', level: 'GOLD', comment: '资质齐全' },
      actor: '周牧'
    })
    expect(approved.status).toBe('ACTIVE')
    expect(approved.level).toBe('GOLD')
    expect(approved.rebateRate).toBe(0.07)
    expect(approved.admissionLogs.length).toBeGreaterThanOrEqual(2)

    await expect(transport.handle(`/api/crm/channel/dealers/${created.id}/approve`, {
      method: 'POST',
      body: { decision: 'APPROVED' }
    })).rejects.toThrow('仅待准入')
  })

  it('返利结算单确认、渠道订单确认与库存上报确认', async () => {
    const transport = setup()
    const rebates = await transport.handle('/api/crm/channel/rebates?page=1&size=50', { method: 'GET' })
    expect(rebates.summary.pendingCount).toBeGreaterThan(0)
    const pending = rebates.items.find(item => item.status === 'PENDING')

    const settled = await transport.handle('/api/crm/channel/rebates/settle', {
      method: 'POST',
      body: { statementIds: [pending.id] },
      actor: '周牧'
    })
    expect(settled.items[0].status).toBe('SETTLED')
    expect(settled.items[0].paidAmount).toBe(settled.items[0].rebateAmount)

    await expect(transport.handle('/api/crm/channel/rebates/settle', {
      method: 'POST',
      body: { statementIds: [pending.id] }
    })).rejects.toThrow('不可结算')

    const orders = await transport.handle('/api/crm/channel/orders?page=1&size=50', { method: 'GET' })
    const submitted = orders.items.find(item => item.status === 'SUBMITTED')
    const confirmed = await transport.handle(`/api/crm/channel/orders/${submitted.id}/confirm`, {
      method: 'POST',
      body: {}
    })
    expect(confirmed.status).toBe('CONFIRMED')

    const inventory = await transport.handle('/api/crm/channel/inventory?page=1&size=50', { method: 'GET' })
    const report = inventory.items.find(item => item.status === 'SUBMITTED')
    const confirmedReport = await transport.handle(`/api/crm/channel/inventory/${report.id}/confirm`, {
      method: 'POST',
      body: {}
    })
    expect(confirmedReport.status).toBe('CONFIRMED')
  })

  it('渠道门户聚合经销商、订单、返利与库存数据', async () => {
    const transport = setup()
    const portal = await transport.handle('/api/crm/channel/portal', { method: 'GET' })
    expect(portal.summary.dealers).toBeGreaterThanOrEqual(11)
    expect(portal.summary.activeDealers).toBeGreaterThan(0)
    expect(portal.summary.portalUsers).toBeGreaterThan(0)
    expect(portal.dealers.length).toBe(portal.summary.activeDealers)
    expect(portal.dealers.every(item => item.dealerName)).toBe(true)
  })
})
