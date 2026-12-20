import { describe, expect, it } from 'vitest'
import { createMockTransport } from './transport'
import { createSeed } from './data'

function makePayload(overrides = {}) {
  return {
    sourceType: 'MANUAL',
    siteId: 'site_sh',
    customerId: 'cus_xy',
    origin: {
      siteId: 'site_sh',
      address: '上海市浦东新区金桥路 1188 号',
      city: '上海',
      lat: 31.2572,
      lng: 121.5908,
      contact: '许然',
      phone: '139-1188-2042'
    },
    destination: {
      siteId: 'site_hz',
      address: '杭州市上城区秋涛路 288 号',
      city: '杭州',
      lat: 30.2741,
      lng: 120.1551,
      contact: '方洁',
      phone: '138-6677-9900'
    },
    requiredPickupAt: '2026-12-21T08:00:00',
    requiredDeliveryAt: '2026-12-21T14:00:00',
    isTempControlled: true,
    tempMinC: 0,
    tempMaxC: 8,
    freightMode: 'BY_WEIGHT',
    lines: [
      {
        materialCode: 'FRESH-TEST',
        materialName: '测试冷链货物',
        unit: '箱',
        quantity: 100,
        unitWeight: 5,
        unitVolume: 0.02,
        packageCount: 100,
        tempRequired: true
      }
    ],
    ...overrides
  }
}

function createTransport() {
  return createMockTransport(createSeed(), { delay: 0, userName: '测试调度' })
}

describe('物流 mock 传输层：订单与 SCM-04 运单引用', () => {
  it('创建、提交、确认后只新增 SCM 运单镜像，不产生第二套运单模型', async () => {
    const transport = createTransport()
    const beforeShipments = transport.state.shipments.length

    const created = await transport.request({
      method: 'POST',
      path: '/api/scm/tms/orders',
      body: makePayload()
    })
    expect(created.order.status).toBe('DRAFT')
    expect(created.order.chargeableWeight).toBe(500)
    expect(created.order.shipmentId).toBe('')

    const submitted = await transport.request({
      method: 'POST',
      path: `/api/scm/tms/orders/${created.order.id}/submit`,
      body: { version: created.order.version }
    })
    expect(submitted.order.status).toBe('SUBMITTED')

    const confirmed = await transport.request({
      method: 'POST',
      path: `/api/scm/tms/orders/${created.order.id}/confirm`,
      body: {
        carrierId: 'car_ad',
        laneId: 'lane_ad_sh_hz',
        planDate: '2026-12-21',
        expectedArrival: '2026-12-21',
        version: submitted.order.version
      }
    })
    expect(confirmed.order.status).toBe('CONFIRMED')
    expect(confirmed.order.shipmentId).toBeTruthy()
    expect(confirmed.order.shipmentNo).toMatch(/^SHP/)
    expect(confirmed.plan.planNo).toMatch(/^PL/)
    expect(transport.state.shipments.length).toBe(beforeShipments + 1)
    expect(confirmed.lines).toHaveLength(1)

    const mirrored = transport.state.shipments.find(item => item.id === confirmed.order.shipmentId)
    expect(mirrored.carrierId).toBe('car_ad')
    expect(mirrored.originName).toContain('金桥路')
    expect(mirrored.status).toBe('PLANNED')
  })

  it('确认时校验线路归属承运商', async () => {
    const transport = createTransport()
    const created = await transport.request({
      method: 'POST',
      path: '/api/scm/tms/orders',
      body: makePayload()
    })
    await expect(transport.request({
      method: 'POST',
      path: `/api/scm/tms/orders/${created.order.id}/confirm`,
      body: {
        carrierId: 'car_ad',
        laneId: 'lane_jy_sh_sz',
        planDate: '2026-12-21',
        version: created.order.version
      }
    })).rejects.toMatchObject({ code: 'FL230603' })
  })

  it('温控订单确认必须带有效温度区间', async () => {
    const transport = createTransport()
    await expect(transport.request({
      method: 'POST',
      path: '/api/scm/tms/orders',
      body: makePayload({ tempMinC: 8, tempMaxC: 2 })
    })).rejects.toMatchObject({ code: 'FL230601' })
  })
})

describe('物流 mock 传输层：派车、出车、回场与 SCM 快照', () => {
  async function confirmOrder(transport) {
    const created = await transport.request({
      method: 'POST',
      path: '/api/scm/tms/orders',
      body: makePayload()
    })
    return transport.request({
      method: 'POST',
      path: `/api/scm/tms/orders/${created.order.id}/confirm`,
      body: {
        carrierId: 'car_ad',
        laneId: 'lane_ad_sh_hz',
        planDate: '2026-12-21',
        version: created.order.version
      }
    })
  }

  it('派车、指派、出车、回场串联订单与 SCM 运单状态', async () => {
    const transport = createTransport()
    const confirmed = await confirmOrder(transport)

    const created = await transport.request({
      method: 'POST',
      path: '/api/scm/tms/dispatches',
      body: {
        orderIds: [confirmed.order.id],
        dispatchDate: '2026-12-20',
        windowStart: '2026-12-20T08:00:00',
        windowEnd: '2026-12-20T18:00:00'
      }
    })
    expect(created.dispatch.status).toBe('DRAFT')
    expect(created.lines[0].shipmentNo).toBe(confirmed.order.shipmentNo)
    expect(created.route.stops).toHaveLength(2)

    const assigned = await transport.request({
      method: 'POST',
      path: `/api/scm/tms/dispatches/${created.dispatch.id}/assign`,
      body: {
        vehicleId: 'veh_03',
        driverId: 'drv_03',
        windowStart: '2026-12-20T08:00:00',
        windowEnd: '2026-12-20T18:00:00',
        version: created.dispatch.version
      }
    })
    expect(assigned.dispatch.status).toBe('ASSIGNED')
    expect(assigned.shipments[0].assignmentSynced).toBe(true)
    const shipmentAfterAssign = transport.state.shipments.find(item => item.id === confirmed.order.shipmentId)
    expect(shipmentAfterAssign.vehicleNo).toBe('苏E·T5088')
    expect(shipmentAfterAssign.driver).toBe('赵晨')

    const started = await transport.request({
      method: 'POST',
      path: `/api/scm/tms/dispatches/${created.dispatch.id}/start`,
      body: { startOdometerKm: 40000, version: assigned.dispatch.version }
    })
    expect(started.dispatch.status).toBe('IN_PROGRESS')
    const orderAfterStart = transport.state.orders.find(item => item.id === confirmed.order.id)
    expect(orderAfterStart.status).toBe('IN_TRANSIT')

    const completed = await transport.request({
      method: 'POST',
      path: `/api/scm/tms/dispatches/${created.dispatch.id}/complete`,
      body: { endOdometerKm: 40192, waitingMinutes: 15, version: started.dispatch.version }
    })
    expect(completed.dispatch.status).toBe('COMPLETED')
    expect(completed.dispatch.actualDistanceKm).toBe(192)
    const orderAfterComplete = transport.state.orders.find(item => item.id === confirmed.order.id)
    const shipmentAfterComplete = transport.state.shipments.find(item => item.id === confirmed.order.shipmentId)
    expect(orderAfterComplete.status).toBe('DELIVERED')
    expect(shipmentAfterComplete.status).toBe('DELIVERED')
  })

  it('温控订单禁止指派普通车，候选运力过滤非冷藏车', async () => {
    const transport = createTransport()
    const optimized = await transport.request({
      method: 'POST',
      path: '/api/scm/tms/routes/optimize',
      body: { orderIds: ['tms_10'], planDate: '2026-12-20', maxCandidates: 5 }
    })
    expect(optimized.candidates.length).toBeGreaterThan(0)
    expect(optimized.candidates.every(item => item.vehicleId !== 'veh_02')).toBe(true)
    expect(optimized.rejected.some(item =>
      item.vehicleId === 'veh_02' && item.reasonCode === 'REFRIGERATION_REQUIRED')).toBe(true)

    const created = await transport.request({
      method: 'POST',
      path: '/api/scm/tms/dispatches',
      body: {
        orderIds: ['tms_10'],
        dispatchDate: '2026-12-20',
        windowStart: '2026-12-20T08:00:00',
        windowEnd: '2026-12-20T18:00:00'
      }
    })
    await expect(transport.request({
      method: 'POST',
      path: `/api/scm/tms/dispatches/${created.dispatch.id}/assign`,
      body: { vehicleId: 'veh_02', driverId: 'drv_02', version: created.dispatch.version }
    })).rejects.toMatchObject({ code: 'FL230614' })
  })
})

describe('物流 mock 传输层：轨迹、温控、围栏与告警', () => {
  it('温控曲线识别越界窗口并支持 CSV 导出', async () => {
    const transport = createTransport()
    const curve = await transport.request({
      method: 'GET',
      path: '/api/scm/tms/shipments/sp_03/temperatures'
    })
    expect(curve.tempMinC).toBe(0)
    expect(curve.tempMaxC).toBe(8)
    expect(curve.excursionCount).toBe(1)
    expect(curve.points.some(item => item.isExcursion)).toBe(true)

    const csv = await transport.request({
      method: 'GET',
      path: '/api/scm/tms/shipments/sp_03/temperatures/export'
    })
    expect(csv.split('\n')[0]).toContain('事件时间')
    expect(csv).toContain('9.6')
  })

  it('告警响应、围栏新建与停用', async () => {
    const transport = createTransport()
    const acked = await transport.request({
      method: 'POST',
      path: '/api/scm/tms/alerts/alt_01/ack',
      body: { note: '已联系司机降温' }
    })
    expect(acked.status).toBe('ACKED')
    expect(acked.ackedBy).toBe('测试调度')

    const fence = await transport.request({
      method: 'POST',
      path: '/api/scm/tms/geofences',
      body: {
        code: 'TEST-GF-01',
        name: '测试围栏',
        siteId: 'site_sh',
        fenceType: 'CIRCLE',
        purpose: 'WAREHOUSE',
        centerLat: 31.25,
        centerLng: 121.59,
        radiusM: 300
      }
    })
    expect(fence.status).toBe('ACTIVE')
    expect(fence.areaSqm).toBeGreaterThan(0)

    const disabled = await transport.request({
      method: 'POST',
      path: `/api/scm/tms/geofences/${fence.id}/disable`,
      body: { version: fence.version }
    })
    expect(disabled.status).toBe('DISABLED')
  })
})

describe('物流 mock 传输层：计费与对账', () => {
  it('按发布规则试算并生成计费单，分项金额平衡', async () => {
    const transport = createTransport()
    const dryRun = await transport.request({
      method: 'POST',
      path: '/api/scm/freight/calculate',
      body: {
        shipmentId: 'sp_03',
        direction: 'CUSTOMER',
        billDate: '2026-12-20',
        dryRun: true
      }
    })
    expect(dryRun.calc.id).toBe('')
    expect(dryRun.calc.totalAmount).toBeGreaterThan(0)
    expect(dryRun.calc.ruleId).toBe('rule_03')
    expect(dryRun.balanced).toBe(true)

    const before = transport.state.calcs.length
    const saved = await transport.request({
      method: 'POST',
      path: '/api/scm/freight/calculate',
      body: {
        shipmentId: 'sp_03',
        direction: 'CUSTOMER',
        billDate: '2026-12-20',
        dryRun: false
      }
    })
    expect(saved.calc.id).toBeTruthy()
    expect(saved.calc.calcNo).toMatch(/^FRC/)
    expect(transport.state.calcs.length).toBe(before + 1)
    expect(saved.lines.reduce((sum, line) => sum + line.amount, 0)).toBeCloseTo(saved.calc.untaxedAmount, 2)
  })

  it('对账创建识别金额差异，差异处理后可确认抛账', async () => {
    const transport = createTransport()
    const created = await transport.request({
      method: 'POST',
      path: '/api/scm/freight/reconciliations',
      body: {
        direction: 'CARRIER',
        partyId: 'car_sj',
        periodStart: '2026-12-19',
        periodEnd: '2026-12-19',
        partyLines: [
          { shipmentNo: 'SHP20261219004', externalWaybillNo: 'SJ-WB-001', partyAmount: 850 }
        ]
      }
    })
    expect(created.recon.lineCount).toBe(1)
    expect(created.recon.diffCount).toBe(1)
    expect(created.recon.varianceAmount).toBeCloseTo(-7, 2)
    const line = created.lines[0]
    expect(line.diffType).toBe('AMOUNT_DIFF')

    const resolved = await transport.request({
      method: 'POST',
      path: `/api/scm/freight/reconciliations/${created.recon.id}/lines/${line.id}/resolve`,
      body: { resolution: 'ACCEPT_PARTY', note: '接受承运商账单金额' }
    })
    expect(resolved.recon.status).toBe('CONFIRMING')
    expect(resolved.lines[0].resolution).toBe('ACCEPTED_PARTY')

    const confirmed = await transport.request({
      method: 'POST',
      path: `/api/scm/freight/reconciliations/${created.recon.id}/confirm`,
      body: { confirmNote: '本期对账完成', postToFinance: true }
    })
    expect(confirmed.recon.status).toBe('CONFIRMED')
    expect(confirmed.recon.postStatus).toBe('POSTED')
    expect(confirmed.recon.apRef).toMatch(/^AP/)
  })
})
