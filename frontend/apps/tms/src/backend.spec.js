import { describe, expect, it } from 'vitest'
import {
  normalizeCalcDetail,
  normalizeDispatchDetail,
  normalizeMeta,
  normalizeOrder,
  normalizeOrderDetail,
  normalizeReconDetail,
  normalizeRuleDetail
} from './backend'

describe('真实接口适配：契约字段与后端扁平字段归一化', () => {
  it('把后端扁平地址归一为契约 origin/destination', () => {
    const order = normalizeOrder({
      id: 'o1',
      orderNo: 'TMS1',
      originAddress: '上海市浦东新区金桥路 1188 号',
      originCity: '上海',
      originSiteId: 'site_sh',
      originLat: 31.25,
      originLng: 121.59,
      destinationAddress: '杭州市上城区秋涛路 288 号',
      destinationCity: '杭州',
      destinationSiteId: 'site_hz',
      destAddress: 'should-not-win',
      totalWeight: '1450',
      status: 'IN_TRANSIT'
    })
    expect(order.origin.address).toContain('金桥路')
    expect(order.origin.city).toBe('上海')
    expect(order.destination.city).toBe('杭州')
    expect(order.originCity).toBe('上海')
    expect(order.destCity).toBe('杭州')
    expect(order.totalWeight).toBe(1450)
  })

  it('订单 detail 包装归一化并保留明细', () => {
    const detail = normalizeOrderDetail({
      order: { id: 'o1', orderNo: 'TMS1', status: 'DRAFT' },
      lines: [{ lineNo: 1, quantity: '10', weight: '20.5' }],
      timeline: [{ status: 'DRAFT', at: '2026-12-20T08:00:00' }]
    })
    expect(detail.order.orderNo).toBe('TMS1')
    expect(detail.lines[0].quantity).toBe(10)
    expect(detail.lines[0].weight).toBe(20.5)
    expect(detail.timeline[0].at).toContain('08:00')
  })

  it('后端派车详情把顶层 stops 组装为契约 route', () => {
    const detail = normalizeDispatchDetail({
      dispatch: { id: 'd1', dispatchNo: 'DSP1', status: 'ASSIGNED' },
      stops: [
        { seq: 1, stopType: 'PICKUP', lat: 31.25, lng: 121.59 },
        { seq: 2, stopType: 'DELIVERY', lat: 30.27, lng: 120.15 }
      ],
      lines: [{ orderId: 'o1', shipmentId: 's1' }]
    })
    expect(detail.dispatch.dispatchNo).toBe('DSP1')
    expect(detail.route.stops).toHaveLength(2)
    expect(detail.lines[0].shipmentId).toBe('s1')
  })

  it('契约扁平 FreightCalcResult 归一为 calc + lines', () => {
    const detail = normalizeCalcDetail({
      calcId: 'c1',
      calcNo: 'FRC1',
      direction: 'CUSTOMER',
      ruleId: 'r1',
      ruleVersion: 2,
      input: { actualWeightKg: 1450, volumeM3: 3.7, chargeableWeightKg: 1450, distanceKm: 190 },
      amounts: {
        baseAmount: 899,
        minChargeAdjust: 0,
        surchargeAmount: 173.94,
        untaxedAmount: 1072.94,
        taxRate: 0.09,
        taxAmount: 96.56,
        totalAmount: 1169.5,
        currency: 'CNY'
      },
      lines: [{ seq: 1, lineType: 'BASE', amount: 899 }]
    })
    expect(detail.calc.totalAmount).toBe(1169.5)
    expect(detail.calc.chargeableWeightKg).toBe(1450)
    expect(detail.lines).toHaveLength(1)
    expect(detail.balanced).toBe(true)
  })

  it('规则与主数据归一化不写死网点和线路', () => {
    const meta = normalizeMeta({
      sites: [{ id: 'site_sh', name: '上海总仓', city: '上海' }],
      carriers: [{ id: 'car_1', name: '承运商甲', code: 'C1' }],
      lanes: [{ id: 'lane_1', carrierId: 'car_1', laneCode: 'L1', originCity: '上海', destinationCity: '杭州' }]
    })
    expect(meta.sites[0].name).toBe('上海总仓')
    expect(meta.carriers[0].name).toBe('承运商甲')
    expect(meta.lanes[0].laneCode).toBe('L1')
    const detail = normalizeRuleDetail({
      rule: { id: 'r1', ruleCode: 'R1', direction: 'CUSTOMER', freightMode: 'BY_WEIGHT' },
      rates: [{ seq: 1, lowerBound: 0, upperBound: 500, unitPrice: 0.72 }],
      surcharges: [{ seq: 1, surchargeType: 'FUEL', calcMethod: 'PERCENT_OF_BASE', rate: 0.06 }]
    })
    expect(detail.rule.ruleCode).toBe('R1')
    expect(detail.rates[0].unitPrice).toBe(0.72)
    expect(detail.surcharges[0].rate).toBe(0.06)
  })

  it('主数据归一化保留司机准驾车型与有效期（DEF-05）', () => {
    const meta = normalizeMeta({
      drivers: [
        { id: 'drv_1', name: '张建国', driverLicenseType: 'A2', licenseClass: 'A2', licenseValidTo: '2029-12-31', qualificationValidTo: '2027-12-31' },
        { id: 'drv_2', name: '李海峰', driverLicenseType: 'B2' }
      ]
    })
    expect(meta.drivers[0].licenseClass).toBe('A2')
    expect(meta.drivers[0].licenseValidTo).toBe('2029-12-31')
    // 老数据只有 driverLicenseType 时回退为准驾车型
    expect(meta.drivers[1].licenseClass).toBe('B2')
    expect(meta.drivers[1].licenseValidTo).toBe('')
  })

  it('派车详情明细保留回写同步标记（DEF-10）', () => {
    const detail = normalizeDispatchDetail({
      dispatch: { id: 'd1', status: 'ASSIGNED' },
      lines: [
        { id: 'l1', orderNo: 'TMS1', shipmentId: 's1', shipmentNo: 'SHP1', assignmentSynced: true },
        { id: 'l2', orderNo: 'TMS2', shipmentId: '', assignmentSynced: false }
      ]
    })
    expect(detail.lines[0].assignmentSynced).toBe(true)
    expect(detail.lines[1].assignmentSynced).toBe(false)
    // 旧接口只返回 shipments 投影时保持 undefined，由页面回退查找
    const legacy = normalizeDispatchDetail({
      dispatch: { id: 'd2' },
      lines: [{ id: 'l3', shipmentId: 's9' }],
      shipments: [{ shipmentId: 's9', shipmentNo: 'SHP9', assignmentSynced: true }]
    })
    expect(legacy.lines[0].assignmentSynced).toBeUndefined()
    expect(legacy.shipments[0].assignmentSynced).toBe(true)
  })

  it('对账匹配行保留空处理结果，不误标为待处理', () => {
    const detail = normalizeReconDetail({
      recon: { id: 'r1', reconNo: 'RC1', direction: 'CUSTOMER' },
      lines: [
        { id: 'l1', ourAmount: 100, partyAmount: 100, diffAmount: 0, resolution: '' },
        { id: 'l2', ourAmount: 100, partyAmount: 90, diffAmount: -10, resolution: 'OPEN' }
      ]
    })
    expect(detail.lines[0].resolution).toBe('')
    expect(detail.lines[1].resolution).toBe('OPEN')
  })
})
