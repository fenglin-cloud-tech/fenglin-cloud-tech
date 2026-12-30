import { beforeEach, describe, expect, it } from 'vitest'
import { createMockTransport } from './transport'
import { createSeed } from './data'

let transport

beforeEach(() => {
  transport = createMockTransport(createSeed(), { delay: 0 })
})

const call = (path, method = 'GET', body) => transport.handle(path, { method, body, actor: '测试用户' })

describe('物流与运输 mock 传输层 /api/scm/logistics/**', () => {
  it('承运商线路新增与停用校验', async () => {
    const lane = await call('/api/scm/logistics/carriers/car_001/lanes', 'POST', {
      code: 'SH-WH',
      from: '上海',
      to: '武汉',
      mode: 'FTL',
      distanceKm: 830,
      basePrice: 760
    })
    expect(lane.code).toBe('SH-WH')
    const lanes = await call('/api/scm/logistics/carriers/car_001/lanes')
    expect(lanes.some(item => item.code === 'SH-WH')).toBe(true)

    const suspended = await call('/api/scm/logistics/carriers/car_001/status', 'PUT', { status: 'SUSPENDED' })
    expect(suspended.status).toBe('SUSPENDED')
    await expect(call('/api/scm/logistics/carriers/car_001/lanes', 'POST', {
      code: 'SH-NJ',
      from: '上海',
      to: '南京'
    })).rejects.toThrow('已停用的承运商不可新增线路')
  })

  it('运输计划发运后同步推进关联运单节点', async () => {
    const before = await call('/api/scm/logistics/waybills/wb_001')
    expect(before.status).toBe('CREATED')
    expect(before.nodeCount).toBe(1)

    const plan = await call('/api/scm/logistics/plans/tp_001/dispatch', 'POST')
    expect(plan.status).toBe('DISPATCHED')
    expect(plan.waybillNos).toEqual(['WB-2026-1218-01'])

    const waybill = await call('/api/scm/logistics/waybills/wb_001')
    expect(waybill.status).toBe('PICKED_UP')
    expect(waybill.tracking).toHaveLength(2)
    expect(waybill.latestNode.node).toBe('已揽收')

    await expect(call('/api/scm/logistics/plans/tp_003/dispatch', 'POST'))
      .rejects.toThrow('仅待配载或配载中的运输计划可发运')
  })

  it('运单推进到签收后写入签收人与时间', async () => {
    const advanced = await call('/api/scm/logistics/waybills/wb_001/advance', 'POST', { operator: '调度员' })
    expect(advanced.status).toBe('PICKED_UP')
    expect(advanced.latestNode.operator).toBe('调度员')

    const signed = await call('/api/scm/logistics/waybills/wb_003/sign', 'POST', { signer: '马旭' })
    expect(signed.status).toBe('SIGNED')
    expect(signed.signer).toBe('马旭')
    expect(signed.signedAt).not.toBe('')
    expect(signed.progress).toBe(1)

    await expect(call('/api/scm/logistics/waybills/wb_004/advance', 'POST'))
      .rejects.toThrow('运单已签收、异常或退回，无法继续推进节点')
  })

  it('运费对账确认清零差异并拒绝重复结算', async () => {
    const disputed = await call('/api/scm/logistics/freight-statements/fs_002/confirm', 'POST')
    expect(disputed.status).toBe('CONFIRMED')
    expect(disputed.diffAmount).toBe(0)
    expect(disputed.confirmedBy).toBe('测试用户')

    const disputedAgain = await call('/api/scm/logistics/freight-statements/fs_002/dispute', 'POST', { reason: '重量复核' })
    expect(disputedAgain.status).toBe('DISPUTED')
    expect(disputedAgain.remark).toContain('重量复核')

    await expect(call('/api/scm/logistics/freight-statements/fs_004/confirm', 'POST'))
      .rejects.toThrow('该账单已结算，无需重复确认')
  })

  it('异常上报联动运单状态并登记赔付', async () => {
    const exception = await call('/api/scm/logistics/exceptions', 'POST', {
      waybillNo: 'WB-2026-1217-04',
      type: 'DELAY',
      level: 'HIGH',
      location: '嘉兴分拨中心',
      description: '干线拥堵延误 6 小时',
      claimAmount: 1200
    })
    expect(exception.status).toBe('OPEN')
    expect(exception.carrierName).toBe('顺丰供应链（华东）')

    const waybill = await call('/api/scm/logistics/waybills/wb_002')
    expect(waybill.status).toBe('EXCEPTION')

    const claimed = await call(`/api/scm/logistics/exceptions/${exception.id}/claim`, 'POST', {
      approvedAmount: 1200,
      resolution: '承运商确认延误赔付'
    })
    expect(claimed.status).toBe('CLAIMING')
    expect(claimed.approvedAmount).toBe(1200)
    expect(claimed.claimRate).toBe(1)
  })
})

describe('需求计划与补货 mock 传输层 /api/scm/replenishment/**', () => {
  it('需求预测返回历史、预测与准确率汇总', async () => {
    const page = await call('/api/scm/replenishment/forecast?page=1&size=10')
    expect(page.total).toBe(8)
    expect(page.items).toHaveLength(8)
    expect(page.summary.belowTarget).toBe(3)
    const worst = page.items[0]
    expect(worst.materialCode).toBe('PT-FASTENER-045')
    expect(worst.accuracy).toBeLessThan(0.9)
    expect(worst.forecast).toHaveLength(3)
    expect(worst.history).toHaveLength(6)
    expect(worst.nextPeriod).toBe('2026-12')
  })

  it('安全库存策略更新后重算再订货点与风险', async () => {
    const before = await call('/api/scm/replenishment/policies?keyword=PT-MOTOR-010')
    expect(before.items[0].risk).toBe('CRITICAL')

    const updated = await call('/api/scm/replenishment/policies/pol_003', 'PUT', {
      safetyStock: 80,
      serviceLevel: 0.99,
      leadDays: 21
    })
    expect(updated.safetyStock).toBe(80)
    expect(updated.reorderPoint).toBe(161.9)
    expect(updated.updatedBy).toBe('测试用户')

    await expect(call('/api/scm/replenishment/policies/pol_003', 'PUT', { serviceLevel: 1.2 }))
      .rejects.toThrow('服务水平需在 0 与 1 之间')
  })

  it('补货建议审批、执行与忽略按状态机流转', async () => {
    const approved = await call('/api/scm/replenishment/suggestions/sg_001/approve', 'POST')
    expect(approved.status).toBe('APPROVED')
    const executed = await call('/api/scm/replenishment/suggestions/sg_001/execute', 'POST')
    expect(executed.status).toBe('EXECUTED')
    await expect(call('/api/scm/replenishment/suggestions/sg_001/approve', 'POST'))
      .rejects.toThrow('仅待处理建议可审批')

    const dismissed = await call('/api/scm/replenishment/suggestions/sg_002/dismiss', 'POST', { reason: '改用调拨' })
    expect(dismissed.status).toBe('DISMISSED')
    expect(dismissed.dismissedReason).toBe('改用调拨')
  })

  it('缺料预警摊平缺料行并按齐套状态汇总', async () => {
    const page = await call('/api/scm/replenishment/shortages')
    expect(page.total).toBe(4)
    expect(page.items.find(item => item.no === 'MO-2026-0451').status).toBe('SHORTAGE')
    expect(page.alerts).toHaveLength(3)
    expect(page.alerts[0].level).toBe('CRITICAL')
    expect(page.summary.shortageOrders).toBe(3)
    expect(page.summary.readyOrders).toBe(1)
    expect(page.items[0].warehouseId).toBe('wh_003')
  })

  it('缺料转补货建议写入建议列表', async () => {
    const created = await call('/api/scm/replenishment/suggestions', 'POST', {
      type: 'REPLENISH',
      materialId: 'mat_003',
      warehouseId: 'wh_002',
      quantity: 10,
      urgency: 'HIGH',
      requiredAt: '2026-12-20',
      sourceRef: 'MO-2026-0451'
    })
    expect(created.status).toBe('PENDING')
    expect(created.materialCode).toBe('PT-MOTOR-010')
    expect(created.available).toBe(26)
    expect(created.estimatedAmount).toBe(16800)

    const list = await call('/api/scm/replenishment/suggestions?status=PENDING')
    expect(list.items.some(item => item.id === created.id)).toBe(true)
  })
})
