// 物流控制塔演示种子：网点、客户、承运商、线路、车辆、司机来自主数据集合，
// SCM-04 运单为只读镜像（TMS 只保存 shipmentId/shipmentNo 引用），不新增第二套运单。
import { round2, round4 } from '../format'

const DAY = '2026-12-20'

function address(site, contact = '', phone = '') {
  return {
    siteId: site.id,
    address: site.address,
    city: site.city,
    lat: site.lat,
    lng: site.lng,
    contact,
    phone
  }
}

function line(seq, materialCode, materialName, unit, quantity, unitWeight, unitVolume, packageCount, extra = {}) {
  const count = packageCount || Math.ceil(quantity)
  return {
    id: `line_${materialCode}_${seq}`,
    lineNo: seq,
    sourceType: extra.sourceType || 'SALES_ORDER',
    sourceRef: extra.sourceRef || '',
    materialId: extra.materialId || `mat_${materialCode.toLowerCase()}`,
    materialCode,
    materialName,
    unit,
    quantity: round4(quantity),
    unitWeight: round4(unitWeight),
    unitVolume: round4(unitVolume),
    packageCount: count,
    weight: round4(quantity * unitWeight),
    volume: round4(quantity * unitVolume),
    goodsNote: extra.goodsNote || '',
    tempRequired: Boolean(extra.tempRequired),
    isSplitOut: false
  }
}

function totalsOf(lines, freightMode) {
  const totalQuantity = round4(lines.reduce((sum, item) => sum + item.quantity, 0))
  const totalWeight = round4(lines.reduce((sum, item) => sum + item.weight, 0))
  const totalVolume = round4(lines.reduce((sum, item) => sum + item.volume, 0))
  const packageCount = lines.reduce((sum, item) => sum + item.packageCount, 0)
  const chargeableWeight = freightMode === 'BY_VOLUME_WEIGHT'
    ? round4(Math.max(totalWeight, totalVolume * 167))
    : totalWeight
  return { totalQuantity, totalWeight, totalVolume, packageCount, chargeableWeight }
}

export function createSeed() {
  const sites = [
    {
      id: 'site_sh',
      code: 'SH-01',
      name: '上海总仓',
      type: 'HUB',
      city: '上海',
      address: '上海市浦东新区金桥路 1188 号',
      lat: 31.2572,
      lng: 121.5908
    },
    {
      id: 'site_sz',
      code: 'SZ-02',
      name: '苏州分拨中心',
      type: 'HUB',
      city: '苏州',
      address: '苏州市工业园区星港街 199 号',
      lat: 31.3016,
      lng: 120.6233
    },
    {
      id: 'site_hz',
      code: 'HZ-03',
      name: '杭州城配网点',
      type: 'BRANCH',
      city: '杭州',
      address: '杭州市上城区秋涛路 288 号',
      lat: 30.2741,
      lng: 120.1551
    },
    {
      id: 'site_nj',
      code: 'NJ-04',
      name: '南京江北网点',
      type: 'BRANCH',
      city: '南京',
      address: '南京市江北新区浦滨路 211 号',
      lat: 32.0603,
      lng: 118.7969
    }
  ]
  const siteMap = Object.fromEntries(sites.map(item => [item.id, item]))

  const customers = [
    {
      id: 'cus_hy',
      code: 'C-HY',
      name: '华东医药配送',
      contactName: '陈立',
      contactPhone: '138-0013-8001',
      city: '上海'
    },
    {
      id: 'cus_xy',
      code: 'C-XY',
      name: '星野生鲜',
      contactName: '许然',
      contactPhone: '139-1188-2042',
      city: '上海'
    },
    {
      id: 'cus_hs',
      code: 'C-HS',
      name: '恒晟电子',
      contactName: '顾言',
      contactPhone: '137-5566-9012',
      city: '苏州'
    },
    {
      id: 'cus_yt',
      code: 'C-YT',
      name: '云途家居',
      contactName: '沈禾',
      contactPhone: '136-8899-4411',
      city: '杭州'
    }
  ]

  const carriers = [
    {
      id: 'car_sj',
      code: 'SJ',
      name: '顺捷物流',
      carrierType: 'EXTERNAL',
      serviceLevel: 'A',
      settlementCycle: 'MONTHLY',
      currency: 'CNY',
      status: 'ACTIVE',
      contactName: '罗成',
      contactPhone: '021-6058-1120'
    },
    {
      id: 'car_ad',
      code: 'AD',
      name: '安达冷链',
      carrierType: 'EXTERNAL',
      serviceLevel: 'A',
      settlementCycle: 'MONTHLY',
      currency: 'CNY',
      status: 'ACTIVE',
      contactName: '袁冰',
      contactPhone: '021-6058-2231'
    },
    {
      id: 'car_ct',
      code: 'CT',
      name: '畅通干线',
      carrierType: 'EXTERNAL',
      serviceLevel: 'B',
      settlementCycle: 'HALF_MONTH',
      currency: 'CNY',
      status: 'ACTIVE',
      contactName: '马骁',
      contactPhone: '025-8820-7712'
    },
    {
      id: 'car_jy',
      code: 'JY',
      name: '嘉运城配',
      carrierType: 'EXTERNAL',
      serviceLevel: 'B',
      settlementCycle: 'MONTHLY',
      currency: 'CNY',
      status: 'ACTIVE',
      contactName: '杜衡',
      contactPhone: '0512-6612-3388'
    }
  ]

  const lane = (id, carrierId, code, originCity, destinationCity, distanceKm, transitHours, baseFreight, pricePerKg, pricePerKm, minCharge) => ({
    id,
    carrierId,
    laneCode: code,
    originCity,
    destinationCity,
    transportMode: 'TRUCK',
    distanceKm,
    transitHours,
    baseFreight,
    pricePerKg,
    pricePerKm,
    minCharge,
    status: 'ACTIVE'
  })
  const lanes = [
    lane('lane_sj_sh_hz', 'car_sj', 'SJ-SH-HZ', '上海', '杭州', 185, 3.5, 620, 0.48, 4.2, 300),
    lane('lane_sj_sh_nj', 'car_sj', 'SJ-SH-NJ', '上海', '南京', 310, 5.5, 980, 0.52, 4.5, 380),
    lane('lane_ad_sh_hz', 'car_ad', 'AD-SH-HZ', '上海', '杭州', 190, 4, 880, 0.62, 5.4, 420),
    lane('lane_ad_sz_sh', 'car_ad', 'AD-SZ-SH', '苏州', '上海', 105, 2.5, 520, 0.55, 4.8, 320),
    lane('lane_ct_sz_nj', 'car_ct', 'CT-SZ-NJ', '苏州', '南京', 215, 4, 720, 0.45, 3.9, 300),
    lane('lane_ct_sh_sz', 'car_ct', 'CT-SH-SZ', '上海', '苏州', 98, 2, 360, 0.38, 3.4, 220),
    lane('lane_jy_sh_sz', 'car_jy', 'JY-SH-SZ', '上海', '苏州', 92, 1.8, 300, 0.35, 3.2, 200),
    lane('lane_jy_hz_sh', 'car_jy', 'JY-HZ-SH', '杭州', '上海', 178, 3.2, 560, 0.42, 3.8, 280)
  ]

  const vehicles = [
    {
      id: 'veh_01', vehicleNo: '沪A·T2031', vehicleType: 'VAN', isRefrigerated: false,
      tempMinC: null, tempMaxC: null, ratedWeightKg: 1500, ratedVolumeM3: 12, maxLoadRate: 95,
      ownerType: 'SELF', carrierId: '', deviceId: 'JT808-3101002031', siteId: 'site_sh',
      status: 'AVAILABLE', nextMaintenanceAt: '2027-01-12', version: 2
    },
    {
      id: 'veh_02', vehicleNo: '沪B·T7712', vehicleType: 'BOX_TRUCK', isRefrigerated: false,
      tempMinC: null, tempMaxC: null, ratedWeightKg: 8000, ratedVolumeM3: 45, maxLoadRate: 90,
      ownerType: 'SELF', carrierId: '', deviceId: 'JT808-3101007712', siteId: 'site_sh',
      status: 'IN_USE', nextMaintenanceAt: '2027-02-03', version: 4
    },
    {
      id: 'veh_03', vehicleNo: '苏E·T5088', vehicleType: 'REFRIGERATED', isRefrigerated: true,
      tempMinC: 0, tempMaxC: 8, ratedWeightKg: 5000, ratedVolumeM3: 30, maxLoadRate: 88,
      ownerType: 'SELF', carrierId: '', deviceId: 'JT808-3205005088', siteId: 'site_sh',
      status: 'IN_USE', nextMaintenanceAt: '2026-12-28', version: 6
    },
    {
      id: 'veh_04', vehicleNo: '浙A·T9931', vehicleType: 'BOX_TRUCK', isRefrigerated: false,
      tempMinC: null, tempMaxC: null, ratedWeightKg: 6000, ratedVolumeM3: 38, maxLoadRate: 92,
      ownerType: 'SELF', carrierId: '', deviceId: 'JT808-3301009931', siteId: 'site_sh',
      status: 'IN_USE', nextMaintenanceAt: '2027-01-20', version: 3
    },
    {
      id: 'veh_05', vehicleNo: '沪C·T6620', vehicleType: 'FLATBED', isRefrigerated: false,
      tempMinC: null, tempMaxC: null, ratedWeightKg: 12000, ratedVolumeM3: 50, maxLoadRate: 95,
      ownerType: 'SELF', carrierId: '', deviceId: 'JT808-3101006620', siteId: 'site_hz',
      status: 'AVAILABLE', nextMaintenanceAt: '2027-03-09', version: 2
    },
    {
      id: 'veh_06', vehicleNo: '苏A·T1188', vehicleType: 'REFRIGERATED', isRefrigerated: true,
      tempMinC: -20, tempMaxC: -15, ratedWeightKg: 4000, ratedVolumeM3: 25, maxLoadRate: 90,
      ownerType: 'SELF', carrierId: '', deviceId: 'JT808-3201001188', siteId: 'site_sz',
      status: 'AVAILABLE', nextMaintenanceAt: '2027-01-05', version: 1
    },
    {
      id: 'veh_07', vehicleNo: '沪D·T4412', vehicleType: 'VAN', isRefrigerated: false,
      tempMinC: null, tempMaxC: null, ratedWeightKg: 1200, ratedVolumeM3: 10, maxLoadRate: 90,
      ownerType: 'SELF', carrierId: '', deviceId: 'JT808-3101004412', siteId: 'site_sh',
      status: 'MAINTENANCE', nextMaintenanceAt: '2026-12-22', version: 1
    },
    {
      id: 'veh_08', vehicleNo: '浙B·T7788', vehicleType: 'CONTAINER', isRefrigerated: false,
      tempMinC: null, tempMaxC: null, ratedWeightKg: 20000, ratedVolumeM3: 60, maxLoadRate: 96,
      ownerType: 'SELF', carrierId: '', deviceId: 'JT808-3302007788', siteId: 'site_hz',
      status: 'AVAILABLE', nextMaintenanceAt: '2027-02-18', version: 1
    },
    {
      id: 'veh_09', vehicleNo: '沪E·T3321', vehicleType: 'BOX_TRUCK', isRefrigerated: false,
      tempMinC: null, tempMaxC: null, ratedWeightKg: 7500, ratedVolumeM3: 40, maxLoadRate: 92,
      ownerType: 'OUTSOURCED', carrierId: 'car_sj', deviceId: 'JT808-3101003321', siteId: 'site_sh',
      status: 'AVAILABLE', nextMaintenanceAt: '2027-01-30', version: 1
    },
    {
      id: 'veh_10', vehicleNo: '苏F·T9090', vehicleType: 'REFRIGERATED', isRefrigerated: true,
      tempMinC: 0, tempMaxC: 8, ratedWeightKg: 4500, ratedVolumeM3: 28, maxLoadRate: 88,
      ownerType: 'OUTSOURCED', carrierId: 'car_ad', deviceId: 'JT808-3206009090', siteId: 'site_sz',
      status: 'IN_USE', nextMaintenanceAt: '2027-01-16', version: 2
    }
  ]

  const drivers = [
    { id: 'drv_01', name: '王海', phone: '138-1020-3301', licenseType: 'A2', qualificationValidTo: '2027-06-30', siteId: 'site_sh', carrierId: '' },
    { id: 'drv_02', name: '李强', phone: '138-1020-3302', licenseType: 'B2', qualificationValidTo: '2027-03-18', siteId: 'site_sh', carrierId: '' },
    { id: 'drv_03', name: '赵晨', phone: '138-1020-3303', licenseType: 'A2', qualificationValidTo: '2027-08-12', siteId: 'site_sh', carrierId: '' },
    { id: 'drv_04', name: '周凯', phone: '138-1020-3304', licenseType: 'B2', qualificationValidTo: '2026-12-29', siteId: 'site_sh', carrierId: '' },
    { id: 'drv_05', name: '孙磊', phone: '138-1020-3305', licenseType: 'A2', qualificationValidTo: '2027-05-09', siteId: 'site_hz', carrierId: '' },
    { id: 'drv_06', name: '郑楠', phone: '138-1020-3306', licenseType: 'B2', qualificationValidTo: '2027-02-11', siteId: 'site_sz', carrierId: '' },
    { id: 'drv_07', name: '何川', phone: '138-1020-3307', licenseType: 'A2', qualificationValidTo: '2027-09-23', siteId: 'site_hz', carrierId: '' },
    { id: 'drv_08', name: '罗宇', phone: '138-1020-3308', licenseType: 'B2', qualificationValidTo: '2027-01-08', siteId: 'site_sh', carrierId: 'car_sj' }
  ]

  const shift = (id, driverId, driverName, vehicleId, shiftType, startAt, endAt, status) => ({
    id,
    driverId,
    driverName,
    shiftDate: DAY,
    startAt,
    endAt,
    shiftType,
    vehicleId,
    driverLicenseType: drivers.find(item => item.id === driverId)?.licenseType || 'B2',
    qualificationValidTo: drivers.find(item => item.id === driverId)?.qualificationValidTo || '',
    maxDrivingMinutes: 480,
    maxContinuousMinutes: 240,
    status,
    version: 1
  })
  const shifts = [
    shift('shift_01', 'drv_01', '王海', 'veh_01', 'DAY', `${DAY}T07:00:00`, `${DAY}T17:00:00`, 'ACTIVE'),
    shift('shift_02', 'drv_02', '李强', 'veh_02', 'DAY', `${DAY}T07:00:00`, `${DAY}T17:00:00`, 'ACTIVE'),
    shift('shift_03', 'drv_03', '赵晨', 'veh_03', 'DAY', `${DAY}T07:30:00`, `${DAY}T17:30:00`, 'ACTIVE'),
    shift('shift_04', 'drv_04', '周凯', 'veh_04', 'DAY', `${DAY}T08:00:00`, `${DAY}T18:00:00`, 'ACTIVE'),
    shift('shift_05', 'drv_05', '孙磊', 'veh_05', 'DAY', `${DAY}T08:00:00`, `${DAY}T18:00:00`, 'ACTIVE'),
    shift('shift_06', 'drv_06', '郑楠', 'veh_06', 'NIGHT', `${DAY}T18:00:00`, `${DAY}T23:59:00`, 'PLANNED'),
    shift('shift_07', 'drv_07', '何川', 'veh_08', 'DAY', `${DAY}T09:00:00`, `${DAY}T19:00:00`, 'PLANNED'),
    shift('shift_08', 'drv_08', '罗宇', 'veh_09', 'LONG_HAUL', `${DAY}T06:00:00`, `${DAY}T20:00:00`, 'PLANNED')
  ]

  // ---------------------------------------------------------------- SCM-04 运单镜像（只读）
  const shipments = [
    {
      id: 'sp_01', shipmentNo: 'SHP20261220001', planId: 'plan_01', planNo: 'PL20261220001',
      carrierId: 'car_ct', carrierName: '畅通干线', laneId: 'lane_ct_sz_nj', laneCode: 'CT-SZ-NJ',
      originName: '苏州分拨中心', destinationName: '南京江北网点', transportMode: 'TRUCK',
      status: 'PLANNED', shipDate: DAY, expectedArrival: '2026-12-20',
      departedAt: null, deliveredAt: null, receiver: '', driver: '', vehicleNo: '',
      totalQuantity: 40, totalWeight: 1000, totalVolume: 6, freightAmount: 450,
      deductibleAmount: 0, payableAmount: 450, settlementId: '', settled: false
    },
    {
      id: 'sp_02', shipmentNo: 'SHP20261220002', planId: 'plan_03', planNo: 'PL20261220003',
      carrierId: 'car_jy', carrierName: '嘉运城配', laneId: 'lane_jy_sh_sz', laneCode: 'JY-SH-SZ',
      originName: '上海总仓', destinationName: '苏州分拨中心', transportMode: 'TRUCK',
      status: 'DEPARTED', shipDate: DAY, expectedArrival: DAY,
      departedAt: `${DAY}T07:20:00`, deliveredAt: null, receiver: '', driver: '李强', vehicleNo: '沪B·T7712',
      totalQuantity: 110, totalWeight: 1970, totalVolume: 39.2, freightAmount: 2488.6,
      deductibleAmount: 0, payableAmount: 2488.6, settlementId: '', settled: false
    },
    {
      id: 'sp_03', shipmentNo: 'SHP20261220003', planId: 'plan_04', planNo: 'PL20261220004',
      carrierId: 'car_ad', carrierName: '安达冷链', laneId: 'lane_ad_sh_hz', laneCode: 'AD-SH-HZ',
      originName: '上海总仓', destinationName: '杭州城配网点', transportMode: 'TRUCK',
      status: 'IN_TRANSIT', shipDate: DAY, expectedArrival: DAY,
      departedAt: `${DAY}T08:10:00`, deliveredAt: null, receiver: '', driver: '赵晨', vehicleNo: '苏E·T5088',
      totalQuantity: 80, totalWeight: 1450, totalVolume: 3.7, freightAmount: 1019.2,
      deductibleAmount: 0, payableAmount: 1019.2, settlementId: '', settled: false
    },
    {
      id: 'sp_04', shipmentNo: 'SHP20261219004', planId: 'plan_05', planNo: 'PL20261219005',
      carrierId: 'car_sj', carrierName: '顺捷物流', laneId: 'lane_sj_sh_nj', laneCode: 'SJ-SH-NJ',
      originName: '上海总仓', destinationName: '南京江北网点', transportMode: 'TRUCK',
      status: 'DELIVERED', shipDate: '2026-12-19', expectedArrival: '2026-12-19',
      departedAt: '2026-12-19T08:15:00', deliveredAt: '2026-12-19T18:40:00', receiver: '周敏',
      driver: '王海', vehicleNo: '浙A·T9931',
      totalQuantity: 150, totalWeight: 1400, totalVolume: 3.5, freightAmount: 857,
      deductibleAmount: 0, payableAmount: 857, settlementId: '', settled: false
    },
    {
      id: 'sp_05', shipmentNo: 'SHP20261215005', planId: 'plan_06', planNo: 'PL20261215006',
      carrierId: 'car_ct', carrierName: '畅通干线', laneId: 'lane_ct_sh_sz', laneCode: 'CT-SH-SZ',
      originName: '杭州城配网点', destinationName: '上海总仓', transportMode: 'TRUCK',
      status: 'DELIVERED', shipDate: '2026-12-15', expectedArrival: '2026-12-15',
      departedAt: '2026-12-15T09:05:00', deliveredAt: '2026-12-15T16:20:00', receiver: '刘畅',
      driver: '孙磊', vehicleNo: '沪C·T6620',
      totalQuantity: 300, totalWeight: 1200, totalVolume: 4, freightAmount: 457.8,
      deductibleAmount: 0, payableAmount: 457.8, settlementId: 'stl_01', settled: true
    },
    {
      id: 'sp_06', shipmentNo: 'SHP20261220006', planId: 'plan_02', planNo: 'PL20261220002',
      carrierId: 'car_ad', carrierName: '安达冷链', laneId: 'lane_ad_sz_sh', laneCode: 'AD-SZ-SH',
      originName: '苏州分拨中心', destinationName: '上海总仓', transportMode: 'TRUCK',
      status: 'PLANNED', shipDate: DAY, expectedArrival: DAY,
      departedAt: null, deliveredAt: null, receiver: '', driver: '', vehicleNo: '',
      totalQuantity: 220, totalWeight: 1720, totalVolume: 5, freightAmount: 1066,
      deductibleAmount: 0, payableAmount: 1066, settlementId: '', settled: false
    }
  ]

  const plans = [
    { id: 'plan_01', planNo: 'PL20261220001', carrierId: 'car_ct', carrierName: '畅通干线', laneId: 'lane_ct_sz_nj', planDate: DAY, status: 'PLANNED', totalWeight: 1000, totalVolume: 6 },
    { id: 'plan_02', planNo: 'PL20261220002', carrierId: 'car_ad', carrierName: '安达冷链', laneId: 'lane_ad_sz_sh', planDate: DAY, status: 'PLANNED', totalWeight: 1720, totalVolume: 5 },
    { id: 'plan_03', planNo: 'PL20261220003', carrierId: 'car_jy', carrierName: '嘉运城配', laneId: 'lane_jy_sh_sz', planDate: DAY, status: 'DISPATCHED', totalWeight: 1970, totalVolume: 39.2 },
    { id: 'plan_04', planNo: 'PL20261220004', carrierId: 'car_ad', carrierName: '安达冷链', laneId: 'lane_ad_sh_hz', planDate: DAY, status: 'DISPATCHED', totalWeight: 1450, totalVolume: 3.7 },
    { id: 'plan_05', planNo: 'PL20261219005', carrierId: 'car_sj', carrierName: '顺捷物流', laneId: 'lane_sj_sh_nj', planDate: '2026-12-19', status: 'COMPLETED', totalWeight: 1400, totalVolume: 3.5 },
    { id: 'plan_06', planNo: 'PL20261215006', carrierId: 'car_ct', carrierName: '畅通干线', laneId: 'lane_ct_sh_sz', planDate: '2026-12-15', status: 'COMPLETED', totalWeight: 1200, totalVolume: 4 }
  ]

  // ---------------------------------------------------------------- TMS 运输订单
  const orderLines = {}
  function makeOrder(id, no, base, lines, extra = {}) {
    const computed = totalsOf(lines, base.freightMode)
    const order = {
      id,
      orderNo: no,
      sourceType: base.sourceType || 'MANUAL',
      sourceRef: base.sourceRef || '',
      legalEntityId: 'le_sh',
      regionId: 'rg_east',
      siteId: base.siteId,
      customerId: base.customerId,
      customerName: customers.find(item => item.id === base.customerId)?.name || '',
      contractId: base.contractId || '',
      customerContactName: base.customerContactName || '',
      customerContactPhone: base.customerContactPhone || '',
      origin: base.origin,
      destination: base.destination,
      requiredPickupAt: base.requiredPickupAt,
      requiredDeliveryAt: base.requiredDeliveryAt,
      isTimeoutAccepted: Boolean(base.isTimeoutAccepted),
      isTempControlled: Boolean(base.isTempControlled),
      tempMinC: base.tempMinC ?? null,
      tempMaxC: base.tempMaxC ?? null,
      freightMode: base.freightMode,
      freightRuleId: base.freightRuleId || '',
      carrierId: base.carrierId || '',
      carrierName: base.carrierId ? carriers.find(item => item.id === base.carrierId)?.name || '' : '',
      laneId: base.laneId || '',
      podRequired: base.podRequired !== false,
      ...computed,
      freightEstimateAmount: base.freightEstimateAmount ?? null,
      planId: base.planId || '',
      planNo: base.planNo || '',
      shipmentId: base.shipmentId || '',
      shipmentNo: base.shipmentNo || '',
      parentOrderId: '',
      status: base.status,
      statusLabel: '',
      submittedAt: base.submittedAt || '',
      confirmedAt: base.confirmedAt || '',
      dispatchedAt: base.dispatchedAt || '',
      deliveredAt: base.deliveredAt || '',
      receiver: base.receiver || '',
      cancelledAt: base.cancelledAt || '',
      cancelReason: base.cancelReason || '',
      remark: base.remark || '',
      version: base.version || 1,
      createdAt: base.createdAt || `${DAY}T06:40:00`,
      updatedAt: base.updatedAt || `${DAY}T06:40:00`,
      ...extra
    }
    orderLines[id] = lines
    return order
  }

  const sh = siteMap.site_sh
  const sz = siteMap.site_sz
  const hz = siteMap.site_hz
  const nj = siteMap.site_nj

  const orders = [
    makeOrder('tms_01', 'TMS202612200001', {
      sourceType: 'CONTRACT', siteId: 'site_sh', customerId: 'cus_xy',
      contractId: 'CT-XY-2026', customerContactName: '许然', customerContactPhone: '139-1188-2042',
      origin: address(sh, '许然', '139-1188-2042'), destination: address(sz, '吴桐', '137-2020-1111'),
      requiredPickupAt: '2026-12-21T08:00:00', requiredDeliveryAt: '2026-12-21T14:00:00',
      freightMode: 'BY_WEIGHT', freightEstimateAmount: 1094.4, status: 'DRAFT',
      remark: '客户要求 12-21 早班提货'
    }, [
      line(1, 'SKU-MILK', '低温鲜奶 950ml', '箱', 240, 6, 0.02, 240, { tempRequired: true }),
      line(2, 'SKU-VEG', '净菜组合装', '箱', 180, 8, 0.03, 180, { tempRequired: true })
    ]),
    makeOrder('tms_02', 'TMS202612200002', {
      sourceType: 'CRM_ORDER', sourceRef: 'CRM-SO-20261218-0042',
      siteId: 'site_sh', customerId: 'cus_hy', contractId: 'CT-HY-2026',
      customerContactName: '陈立', customerContactPhone: '138-0013-8001',
      origin: address(sh, '陈立', '138-0013-8001'), destination: address(hz, '顾晓', '137-8899-2001'),
      requiredPickupAt: '2026-12-21T06:30:00', requiredDeliveryAt: '2026-12-21T12:00:00',
      isTempControlled: true, tempMinC: 2, tempMaxC: 8, freightMode: 'BY_WEIGHT',
      freightEstimateAmount: 690.4, status: 'SUBMITTED',
      submittedAt: `${DAY}T09:12:00`, remark: '冷链药品，需留存温度曲线'
    }, [
      line(1, 'MED-REAGENT', '体外诊断试剂', '箱', 120, 5, 0.01, 120, { tempRequired: true, goodsNote: '2-8℃' }),
      line(2, 'MED-VACCINE', '疫苗冷链箱', '箱', 80, 4, 0.008, 80, { tempRequired: true, goodsNote: '2-8℃' })
    ]),
    makeOrder('tms_03', 'TMS202612200003', {
      sourceType: 'CONTRACT', siteId: 'site_sz', customerId: 'cus_hs', contractId: 'CT-HS-2026',
      customerContactName: '顾言', customerContactPhone: '137-5566-9012',
      origin: address(sz, '顾言', '137-5566-9012'), destination: address(nj, '周敏', '136-7788-3311'),
      requiredPickupAt: '2026-12-20T14:00:00', requiredDeliveryAt: '2026-12-20T22:00:00',
      freightMode: 'BY_WEIGHT', freightEstimateAmount: 450,
      carrierId: 'car_ct', laneId: 'lane_ct_sz_nj',
      planId: 'plan_01', planNo: 'PL20261220001', shipmentId: 'sp_01', shipmentNo: 'SHP20261220001',
      status: 'CONFIRMED', submittedAt: `${DAY}T07:20:00`, confirmedAt: `${DAY}T08:05:00`
    }, [
      line(1, 'ELE-SERVER', '机架式服务器', '台', 40, 25, 0.15, 40, { sourceType: 'SALES_ORDER' })
    ]),
    makeOrder('tms_04', 'TMS202612200004', {
      sourceType: 'MANUAL', siteId: 'site_sh', customerId: 'cus_yt',
      customerContactName: '沈禾', customerContactPhone: '136-8899-4411',
      origin: address(sh, '沈禾', '136-8899-4411'), destination: address(sz, '陆川', '135-9080-1122'),
      requiredPickupAt: `${DAY}T07:00:00`, requiredDeliveryAt: `${DAY}T14:00:00`,
      freightMode: 'BY_VOLUME_WEIGHT', freightEstimateAmount: 3211.01,
      carrierId: 'car_jy', laneId: 'lane_jy_sh_sz',
      planId: 'plan_03', planNo: 'PL20261220003', shipmentId: 'sp_02', shipmentNo: 'SHP20261220002',
      status: 'DISPATCHED', submittedAt: `${DAY}T06:10:00`, confirmedAt: `${DAY}T06:30:00`,
      dispatchedAt: `${DAY}T07:10:00`, remark: '体积重计费，装车后需回传装载率'
    }, [
      line(1, 'HOM-SOFA', '布艺三人沙发', '件', 30, 35, 0.8, 30),
      line(2, 'HOM-TABLE', '实木餐桌', '件', 20, 28, 0.4, 20),
      line(3, 'HOM-LAMP', '落地灯具', '件', 60, 6, 0.12, 60)
    ]),
    makeOrder('tms_05', 'TMS202612200005', {
      sourceType: 'CONTRACT', siteId: 'site_sh', customerId: 'cus_xy', contractId: 'CT-XY-2026',
      customerContactName: '许然', customerContactPhone: '139-1188-2042',
      origin: address(sh, '许然', '139-1188-2042'), destination: address(hz, '方洁', '138-6677-9900'),
      requiredPickupAt: `${DAY}T08:00:00`, requiredDeliveryAt: `${DAY}T13:30:00`,
      isTempControlled: true, tempMinC: 0, tempMaxC: 8, freightMode: 'BY_WEIGHT',
      freightEstimateAmount: 1019.2, carrierId: 'car_ad', laneId: 'lane_ad_sh_hz',
      planId: 'plan_04', planNo: 'PL20261220004', shipmentId: 'sp_03', shipmentNo: 'SHP20261220003',
      status: 'IN_TRANSIT', submittedAt: `${DAY}T06:35:00`, confirmedAt: `${DAY}T07:00:00`,
      dispatchedAt: `${DAY}T07:45:00`
    }, [
      line(1, 'FRESH-BERRY', '精品莓果', '箱', 50, 20, 0.05, 50, { tempRequired: true }),
      line(2, 'FRESH-DAIRY', '低温酸奶', '箱', 30, 15, 0.04, 30, { tempRequired: true })
    ]),
    makeOrder('tms_06', 'TMS202612190006', {
      sourceType: 'EDI', sourceRef: 'EDI-20261219-7781', siteId: 'site_sh', customerId: 'cus_hs',
      customerContactName: '顾言', customerContactPhone: '137-5566-9012',
      origin: address(sh, '顾言', '137-5566-9012'), destination: address(nj, '周敏', '136-7788-3311'),
      requiredPickupAt: '2026-12-19T08:00:00', requiredDeliveryAt: '2026-12-19T19:00:00',
      freightMode: 'BY_WEIGHT', freightEstimateAmount: 728, carrierId: 'car_sj', laneId: 'lane_sj_sh_nj',
      planId: 'plan_05', planNo: 'PL20261219005', shipmentId: 'sp_04', shipmentNo: 'SHP20261219004',
      status: 'DELIVERED', submittedAt: '2026-12-19T06:00:00', confirmedAt: '2026-12-19T06:20:00',
      dispatchedAt: '2026-12-19T07:50:00', deliveredAt: '2026-12-19T18:40:00', receiver: '周敏'
    }, [
      line(1, 'ELE-CHIP', '存储控制芯片', '箱', 100, 8, 0.02, 100),
      line(2, 'ELE-MODULE', '通信模组', '箱', 50, 12, 0.03, 50)
    ]),
    makeOrder('tms_07', 'TMS202612150007', {
      sourceType: 'CONTRACT', siteId: 'site_hz', customerId: 'cus_hy', contractId: 'CT-HY-2026',
      customerContactName: '陈立', customerContactPhone: '138-0013-8001',
      origin: address(hz, '陈立', '138-0013-8001'), destination: address(sh, '顾晓', '137-8899-2001'),
      requiredPickupAt: '2026-12-15T08:00:00', requiredDeliveryAt: '2026-12-15T17:00:00',
      isTempControlled: true, tempMinC: 2, tempMaxC: 8, freightMode: 'BY_WEIGHT',
      freightEstimateAmount: 864, carrierId: 'car_ct', laneId: 'lane_ct_sh_sz',
      planId: 'plan_06', planNo: 'PL20261215006', shipmentId: 'sp_05', shipmentNo: 'SHP20261215005',
      status: 'CLOSED', submittedAt: '2026-12-15T06:10:00', confirmedAt: '2026-12-15T06:30:00',
      dispatchedAt: '2026-12-15T08:40:00', deliveredAt: '2026-12-15T16:20:00', receiver: '刘畅'
    }, [
      line(1, 'MED-TABLET', '冷链药品整箱', '箱', 200, 3, 0.01, 200, { tempRequired: true }),
      line(2, 'MED-SAMPLE', '临床样本箱', '箱', 100, 6, 0.02, 100, { tempRequired: true })
    ]),
    makeOrder('tms_08', 'TMS202612200008', {
      sourceType: 'MANUAL', siteId: 'site_sz', customerId: 'cus_yt',
      customerContactName: '沈禾', customerContactPhone: '136-8899-4411',
      origin: address(sz, '沈禾', '136-8899-4411'), destination: address(sh, '陆川', '135-9080-1122'),
      requiredPickupAt: '2026-12-21T09:00:00', requiredDeliveryAt: '2026-12-21T15:00:00',
      freightMode: 'BY_TRIP', freightEstimateAmount: 300, status: 'CANCELLED',
      submittedAt: `${DAY}T06:00:00`, cancelledAt: `${DAY}T07:15:00`, cancelReason: '客户临时取消发货'
    }, [
      line(1, 'HOM-CABINET', '定制衣柜', '件', 60, 30, 0.5, 60)
    ]),
    makeOrder('tms_09', 'TMS202612200009', {
      sourceType: 'CRM_ORDER', sourceRef: 'CRM-SO-20261220-0007',
      siteId: 'site_sh', customerId: 'cus_hs', contractId: 'CT-HS-2026',
      customerContactName: '顾言', customerContactPhone: '137-5566-9012',
      origin: address(sh, '顾言', '137-5566-9012'), destination: address(sz, '吴桐', '137-2020-1111'),
      requiredPickupAt: `${DAY}T15:00:00`, requiredDeliveryAt: `${DAY}T20:00:00`,
      freightMode: 'BY_WEIGHT', freightEstimateAmount: 364.8, status: 'SUBMITTED',
      submittedAt: `${DAY}T10:05:00`
    }, [
      line(1, 'ELE-ROUTER', '企业级路由器', '箱', 80, 12, 0.04, 80)
    ]),
    makeOrder('tms_10', 'TMS202612200010', {
      sourceType: 'CONTRACT', siteId: 'site_sz', customerId: 'cus_xy', contractId: 'CT-XY-2026',
      customerContactName: '许然', customerContactPhone: '139-1188-2042',
      origin: address(sz, '许然', '139-1188-2042'), destination: address(sh, '方洁', '138-6677-9900'),
      requiredPickupAt: '2026-12-21T05:30:00', requiredDeliveryAt: '2026-12-21T11:00:00',
      isTempControlled: true, tempMinC: 0, tempMaxC: 8, freightMode: 'BY_WEIGHT',
      freightEstimateAmount: 1066, carrierId: 'car_ad', laneId: 'lane_ad_sz_sh',
      planId: 'plan_02', planNo: 'PL20261220002', shipmentId: 'sp_06', shipmentNo: 'SHP20261220006',
      status: 'CONFIRMED', submittedAt: `${DAY}T08:20:00`, confirmedAt: `${DAY}T09:00:00`
    }, [
      line(1, 'FRESH-VEG', '净菜周转箱', '箱', 100, 10, 0.03, 100, { tempRequired: true }),
      line(2, 'FRESH-EGG', '鲜蛋托盘', '箱', 80, 5, 0.02, 80, { tempRequired: true }),
      line(3, 'FRESH-SAUCE', '低温酱料', '箱', 40, 8, 0.01, 40, { tempRequired: true })
    ])
  ]

  // ---------------------------------------------------------------- 派车单
  const dispatchDetail = (base, lines, stops, segments, shipments, reassignLog = []) => ({
    base: { ...base },
    lines,
    route: {
      id: `route_${base.id}`,
      dispatchId: base.id,
      routeMode: base.routeMode,
      totalDistanceKm: base.plannedDistanceKm,
      totalDurationMin: base.plannedMinutes,
      optimizeStrategy: 'GREEDY_SCORE',
      optimizeScore: base.optimizeScore ?? 86,
      thresholdDeviationKm: 3,
      stops
    },
    segments,
    shipments,
    reassignLog
  })

  const stop = (seq, type, site, plannedArriveAt, plannedLeaveAt, actualArriveAt = null, actualLeaveAt = null) => ({
    id: `stop_${seq}_${site.id}`,
    seq,
    stopType: type,
    orderId: '',
    address: site.address,
    city: site.city,
    lat: site.lat,
    lng: site.lng,
    plannedArriveAt,
    plannedLeaveAt,
    actualArriveAt,
    actualLeaveAt
  })

  const segment = (dispatchId, from, to, distanceKm, vehicleId, driverId, carrierId, status) => ({
    id: `seg_${dispatchId}`,
    dispatchId,
    seq: 1,
    segmentType: 'LINEHAUL',
    transportMode: 'TRUCK',
    carrierId,
    vehicleId,
    driverId,
    fromStopSeq: from,
    toStopSeq: to,
    distanceKm,
    status
  })

  const dispatches = [
    dispatchDetail({
      id: 'dsp_01', dispatchNo: 'DSP20261220000001', legalEntityId: 'le_sh', regionId: 'rg_east',
      siteId: 'site_sh', fleetId: 'fleet_self', dispatchDate: DAY, routeMode: 'SINGLE',
      vehicleId: 'veh_02', vehicleNo: '沪B·T7712', driverId: 'drv_02', driverName: '李强',
      driverShiftId: 'shift_02', carrierId: '', isOutsourced: false,
      windowStart: `${DAY}T07:00:00`, windowEnd: `${DAY}T13:00:00`,
      plannedDistanceKm: 92, actualDistanceKm: 68, plannedMinutes: 130,
      drivingMinutes: 88, idleMinutes: 12, waitingMinutes: 18,
      loadWeight: 1970, loadVolume: 39.2, loadRate: 24,
      tripStartedAt: `${DAY}T07:20:00`, tripCompletedAt: null, startOdometerKm: 34520,
      endOdometerKm: null, status: 'IN_PROGRESS', statusLabel: '运输中',
      reassignCount: 0, overrideBy: '', overrideReason: '', cancelledAt: '', cancelReason: '',
      remark: '城配多点，先到苏州园区', version: 3,
      createdAt: `${DAY}T07:08:00`, updatedAt: `${DAY}T08:55:00`
    }, [
      { id: 'dl_01', orderId: 'tms_04', orderNo: 'TMS202612200004', lineNo: 1, planId: 'plan_03', shipmentId: 'sp_02', shipmentNo: 'SHP20261220002', pickupSeq: 1, deliverySeq: 2, weight: 1970, volume: 39.2, packageCount: 110, status: 'LOADED' }
    ], [
      stop(1, 'PICKUP', sh, `${DAY}T07:00:00`, `${DAY}T07:40:00`, `${DAY}T07:32:00`, `${DAY}T07:52:00`),
      stop(2, 'DELIVERY', sz, `${DAY}T09:30:00`, `${DAY}T10:20:00`)
    ], [segment('dsp_01', 1, 2, 92, 'veh_02', 'drv_02', '', 'IN_PROGRESS')], [
      { orderId: 'tms_04', shipmentId: 'sp_02', shipmentNo: 'SHP20261220002', status: 'DEPARTED', assignmentSynced: true }
    ]),
    dispatchDetail({
      id: 'dsp_02', dispatchNo: 'DSP20261220000002', legalEntityId: 'le_sh', regionId: 'rg_east',
      siteId: 'site_sh', fleetId: 'fleet_self', dispatchDate: DAY, routeMode: 'SINGLE',
      vehicleId: 'veh_03', vehicleNo: '苏E·T5088', driverId: 'drv_03', driverName: '赵晨',
      driverShiftId: 'shift_03', carrierId: '', isOutsourced: false,
      windowStart: `${DAY}T08:00:00`, windowEnd: `${DAY}T14:00:00`,
      plannedDistanceKm: 190, actualDistanceKm: 142, plannedMinutes: 240,
      drivingMinutes: 150, idleMinutes: 8, waitingMinutes: 6,
      loadWeight: 1450, loadVolume: 3.7, loadRate: 29,
      tripStartedAt: `${DAY}T08:10:00`, tripCompletedAt: null, startOdometerKm: 18760,
      endOdometerKm: null, status: 'IN_PROGRESS', statusLabel: '运输中',
      reassignCount: 0, overrideBy: '', overrideReason: '', cancelledAt: '', cancelReason: '',
      remark: '冷链 0-8℃，温控告警需 5 分钟内响应', version: 4,
      createdAt: `${DAY}T07:40:00`, updatedAt: `${DAY}T09:42:00`
    }, [
      { id: 'dl_02', orderId: 'tms_05', orderNo: 'TMS202612200005', lineNo: 1, planId: 'plan_04', shipmentId: 'sp_03', shipmentNo: 'SHP20261220003', pickupSeq: 1, deliverySeq: 2, weight: 1450, volume: 3.7, packageCount: 80, status: 'LOADED' }
    ], [
      stop(1, 'PICKUP', sh, `${DAY}T08:00:00`, `${DAY}T08:30:00`, `${DAY}T08:12:00`, `${DAY}T08:28:00`),
      stop(2, 'DELIVERY', hz, `${DAY}T12:00:00`, `${DAY}T12:40:00`)
    ], [segment('dsp_02', 1, 2, 190, 'veh_03', 'drv_03', '', 'IN_PROGRESS')], [
      { orderId: 'tms_05', shipmentId: 'sp_03', shipmentNo: 'SHP20261220003', status: 'IN_TRANSIT', assignmentSynced: true }
    ]),
    dispatchDetail({
      id: 'dsp_03', dispatchNo: 'DSP20261219000003', legalEntityId: 'le_sh', regionId: 'rg_east',
      siteId: 'site_sh', fleetId: 'fleet_self', dispatchDate: '2026-12-19', routeMode: 'SINGLE',
      vehicleId: 'veh_04', vehicleNo: '浙A·T9931', driverId: 'drv_04', driverName: '周凯',
      driverShiftId: 'shift_04', carrierId: '', isOutsourced: false,
      windowStart: '2026-12-19T07:30:00', windowEnd: '2026-12-19T19:00:00',
      plannedDistanceKm: 310, actualDistanceKm: 318, plannedMinutes: 330,
      drivingMinutes: 342, idleMinutes: 36, waitingMinutes: 30,
      loadWeight: 1400, loadVolume: 3.5, loadRate: 23,
      tripStartedAt: '2026-12-19T08:15:00', tripCompletedAt: '2026-12-19T18:40:00',
      startOdometerKm: 52180, endOdometerKm: 52498, status: 'COMPLETED', statusLabel: '已完成',
      reassignCount: 1, overrideBy: '', overrideReason: '', cancelledAt: '', cancelReason: '',
      remark: '', version: 5,
      createdAt: '2026-12-19T07:10:00', updatedAt: '2026-12-19T18:42:00'
    }, [
      { id: 'dl_03', orderId: 'tms_06', orderNo: 'TMS202612190006', lineNo: 1, planId: 'plan_05', shipmentId: 'sp_04', shipmentNo: 'SHP20261219004', pickupSeq: 1, deliverySeq: 2, weight: 1400, volume: 3.5, packageCount: 150, status: 'DELIVERED' }
    ], [
      stop(1, 'PICKUP', sh, '2026-12-19T08:00:00', '2026-12-19T08:40:00', '2026-12-19T08:12:00', '2026-12-19T08:45:00'),
      stop(2, 'DELIVERY', nj, '2026-12-19T18:00:00', '2026-12-19T19:00:00', '2026-12-19T18:35:00', '2026-12-19T18:40:00')
    ], [segment('dsp_03', 1, 2, 310, 'veh_04', 'drv_04', '', 'DONE')], [
      { orderId: 'tms_06', shipmentId: 'sp_04', shipmentNo: 'SHP20261219004', status: 'DELIVERED', assignmentSynced: true }
    ], [
      { at: '2026-12-19T06:55:00', fromVehicleNo: '沪A·T2031', toVehicleNo: '浙A·T9931', fromDriverName: '王海', toDriverName: '周凯', reason: '原车辆临时维保', operator: '林清' }
    ]),
    dispatchDetail({
      id: 'dsp_04', dispatchNo: 'DSP20261215000004', legalEntityId: 'le_sh', regionId: 'rg_east',
      siteId: 'site_hz', fleetId: 'fleet_self', dispatchDate: '2026-12-15', routeMode: 'SINGLE',
      vehicleId: 'veh_05', vehicleNo: '沪C·T6620', driverId: 'drv_05', driverName: '孙磊',
      driverShiftId: 'shift_05', carrierId: '', isOutsourced: false,
      windowStart: '2026-12-15T08:30:00', windowEnd: '2026-12-15T17:30:00',
      plannedDistanceKm: 178, actualDistanceKm: 182, plannedMinutes: 230,
      drivingMinutes: 214, idleMinutes: 18, waitingMinutes: 12,
      loadWeight: 1200, loadVolume: 4, loadRate: 24,
      tripStartedAt: '2026-12-15T09:05:00', tripCompletedAt: '2026-12-15T16:20:00',
      startOdometerKm: 91240, endOdometerKm: 91422, status: 'COMPLETED', statusLabel: '已完成',
      reassignCount: 0, overrideBy: '', overrideReason: '', cancelledAt: '', cancelReason: '',
      remark: '', version: 3,
      createdAt: '2026-12-15T08:10:00', updatedAt: '2026-12-15T16:22:00'
    }, [
      { id: 'dl_04', orderId: 'tms_07', orderNo: 'TMS202612150007', lineNo: 1, planId: 'plan_06', shipmentId: 'sp_05', shipmentNo: 'SHP20261215005', pickupSeq: 1, deliverySeq: 2, weight: 1200, volume: 4, packageCount: 300, status: 'DELIVERED' }
    ], [
      stop(1, 'PICKUP', hz, '2026-12-15T08:30:00', '2026-12-15T09:10:00', '2026-12-15T08:52:00', '2026-12-15T09:10:00'),
      stop(2, 'DELIVERY', sh, '2026-12-15T15:30:00', '2026-12-15T16:30:00', '2026-12-15T16:12:00', '2026-12-15T16:20:00')
    ], [segment('dsp_04', 1, 2, 178, 'veh_05', 'drv_05', '', 'DONE')], [
      { orderId: 'tms_07', shipmentId: 'sp_05', shipmentNo: 'SHP20261215005', status: 'DELIVERED', assignmentSynced: true }
    ]),
    dispatchDetail({
      id: 'dsp_05', dispatchNo: 'DSP20261220000005', legalEntityId: 'le_sh', regionId: 'rg_east',
      siteId: 'site_sz', fleetId: 'fleet_self', dispatchDate: DAY, routeMode: 'SINGLE',
      vehicleId: '', vehicleNo: '', driverId: '', driverName: '',
      driverShiftId: '', carrierId: 'car_ct', isOutsourced: true,
      windowStart: `${DAY}T14:00:00`, windowEnd: `${DAY}T22:00:00`,
      plannedDistanceKm: 215, actualDistanceKm: null, plannedMinutes: 260,
      drivingMinutes: null, idleMinutes: null, waitingMinutes: null,
      loadWeight: 1000, loadVolume: 6, loadRate: 16,
      tripStartedAt: null, tripCompletedAt: null, startOdometerKm: null,
      endOdometerKm: null, status: 'DRAFT', statusLabel: '待派车',
      reassignCount: 0, overrideBy: '', overrideReason: '', cancelledAt: '', cancelReason: '',
      remark: '外协承运商待确认车辆', version: 1,
      createdAt: `${DAY}T08:10:00`, updatedAt: `${DAY}T08:10:00`
    }, [
      { id: 'dl_05', orderId: 'tms_03', orderNo: 'TMS202612200003', lineNo: 1, planId: 'plan_01', shipmentId: 'sp_01', shipmentNo: 'SHP20261220001', pickupSeq: 1, deliverySeq: 2, weight: 1000, volume: 6, packageCount: 40, status: 'PENDING' }
    ], [
      stop(1, 'PICKUP', sz, `${DAY}T14:00:00`, `${DAY}T14:40:00`),
      stop(2, 'DELIVERY', nj, `${DAY}T18:20:00`, `${DAY}T19:00:00`)
    ], [segment('dsp_05', 1, 2, 215, '', '', 'car_ct', 'PLANNED')], [
      { orderId: 'tms_03', shipmentId: 'sp_01', shipmentNo: 'SHP20261220001', status: 'PLANNED', assignmentSynced: false }
    ])
  ]

  // ---------------------------------------------------------------- 轨迹与温控
  const tracks = {
    sp_02: {
      shipmentId: 'sp_02',
      shipmentNo: 'SHP20261220002',
      vehicleNo: '沪B·T7712',
      driverName: '李强',
      nodes: [
        { nodeType: 'PICKUP', nodeTypeLabel: '提货', location: '上海总仓', description: '装载 110 件，装载率 24%', operator: '李强', nodeTime: `${DAY}T07:32:00` },
        { nodeType: 'DEPART', nodeTypeLabel: '离场', location: '上海总仓月台', description: '车辆驶离，前往苏州分拨中心', operator: '李强', nodeTime: `${DAY}T07:52:00` },
        { nodeType: 'TRANSIT', nodeTypeLabel: '途经', location: '昆山花桥', description: 'G2 京沪高速，车速 62km/h', operator: '系统', nodeTime: `${DAY}T08:36:00` }
      ],
      points: [
        { eventTime: `${DAY}T07:52:00`, lat: 31.2572, lng: 121.5908, speedKph: 12, temperatureC: null, source: 'JT808', isBackfill: false },
        { eventTime: `${DAY}T08:04:00`, lat: 31.2791, lng: 121.4012, speedKph: 48, temperatureC: null, source: 'JT808', isBackfill: false },
        { eventTime: `${DAY}T08:16:00`, lat: 31.2918, lng: 121.2384, speedKph: 66, temperatureC: null, source: 'JT808', isBackfill: false },
        { eventTime: `${DAY}T08:28:00`, lat: 31.3022, lng: 121.0846, speedKph: 71, temperatureC: null, source: 'JT808', isBackfill: false },
        { eventTime: `${DAY}T08:36:00`, lat: 31.3081, lng: 121.0162, speedKph: 58, temperatureC: null, source: 'JT808', isBackfill: false },
        { eventTime: `${DAY}T08:48:00`, lat: 31.3094, lng: 120.8921, speedKph: 44, temperatureC: null, source: 'JT808', isBackfill: false },
        { eventTime: `${DAY}T09:02:00`, lat: 31.3048, lng: 120.7442, speedKph: 63, temperatureC: null, source: 'JT808', isBackfill: false },
        { eventTime: `${DAY}T09:18:00`, lat: 31.3016, lng: 120.6233, speedKph: 9, temperatureC: null, source: 'JT808', isBackfill: false }
      ],
      summary: {
        distanceKm: 68, durationMinutes: 86, maxSpeedKph: 71, stopCount: 1, stopMinutes: 18,
        gpsLostWindows: [{ from: `${DAY}T08:40:00`, to: `${DAY}T08:44:00` }], excursionCount: 0
      },
      truncated: false,
      detailUrl: ''
    },
    sp_03: {
      shipmentId: 'sp_03',
      shipmentNo: 'SHP20261220003',
      vehicleNo: '苏E·T5088',
      driverName: '赵晨',
      nodes: [
        { nodeType: 'PICKUP', nodeTypeLabel: '提货', location: '上海总仓冷链月台', description: '装载 80 件，预冷 4.2℃', operator: '赵晨', nodeTime: `${DAY}T08:12:00` },
        { nodeType: 'DEPART', nodeTypeLabel: '离场', location: '上海总仓', description: '启程前往杭州城配网点', operator: '赵晨', nodeTime: `${DAY}T08:28:00` },
        { nodeType: 'TRANSIT', nodeTypeLabel: '途经', location: '嘉兴服务区', description: '温度 9.6℃ 超过上限 8℃', operator: '系统', nodeTime: `${DAY}T09:40:00` }
      ],
      points: [
        { eventTime: `${DAY}T08:28:00`, lat: 31.2572, lng: 121.5908, speedKph: 16, temperatureC: 4.2, source: 'JT808', isBackfill: false },
        { eventTime: `${DAY}T08:42:00`, lat: 31.1924, lng: 121.4188, speedKph: 52, temperatureC: 4.6, source: 'JT808', isBackfill: false },
        { eventTime: `${DAY}T08:56:00`, lat: 31.1052, lng: 121.2411, speedKph: 68, temperatureC: 5.1, source: 'JT808', isBackfill: false },
        { eventTime: `${DAY}T09:10:00`, lat: 30.9984, lng: 121.0624, speedKph: 74, temperatureC: 5.8, source: 'JT808', isBackfill: false },
        { eventTime: `${DAY}T09:24:00`, lat: 30.8891, lng: 120.9012, speedKph: 69, temperatureC: 7.4, source: 'JT808', isBackfill: false },
        { eventTime: `${DAY}T09:40:00`, lat: 30.7521, lng: 120.7518, speedKph: 61, temperatureC: 9.6, source: 'JT808', isBackfill: false },
        { eventTime: `${DAY}T09:52:00`, lat: 30.6812, lng: 120.6222, speedKph: 58, temperatureC: 8.9, source: 'JT808', isBackfill: false },
        { eventTime: `${DAY}T10:06:00`, lat: 30.5588, lng: 120.4412, speedKph: 66, temperatureC: 7.2, source: 'JT808', isBackfill: false },
        { eventTime: `${DAY}T10:18:00`, lat: 30.4122, lng: 120.2988, speedKph: 55, temperatureC: 6.1, source: 'JT808', isBackfill: false }
      ],
      summary: {
        distanceKm: 142, durationMinutes: 110, maxSpeedKph: 74, stopCount: 0, stopMinutes: 0,
        gpsLostWindows: [], excursionCount: 1
      },
      truncated: false,
      detailUrl: ''
    },
    sp_04: {
      shipmentId: 'sp_04',
      shipmentNo: 'SHP20261219004',
      vehicleNo: '浙A·T9931',
      driverName: '周凯',
      nodes: [
        { nodeType: 'PICKUP', nodeTypeLabel: '提货', location: '上海总仓', description: '装载 150 件', operator: '周凯', nodeTime: '2026-12-19T08:12:00' },
        { nodeType: 'DEPART', nodeTypeLabel: '离场', location: '上海总仓', description: '启程前往南京', operator: '周凯', nodeTime: '2026-12-19T08:45:00' },
        { nodeType: 'TRANSIT', nodeTypeLabel: '途经', location: '常州横林', description: 'G42 沪蓉高速', operator: '系统', nodeTime: '2026-12-19T12:20:00' },
        { nodeType: 'ARRIVE', nodeTypeLabel: '到达', location: '南京江北网点', description: '到达收货点', operator: '周凯', nodeTime: '2026-12-19T18:35:00' },
        { nodeType: 'DELIVERED', nodeTypeLabel: '签收', location: '南京江北网点', description: '收货人 周敏 签收', operator: '周敏', nodeTime: '2026-12-19T18:40:00' }
      ],
      points: [
        { eventTime: '2026-12-19T08:45:00', lat: 31.2572, lng: 121.5908, speedKph: 18, temperatureC: null, source: 'JT808', isBackfill: false },
        { eventTime: '2026-12-19T09:40:00', lat: 31.4862, lng: 120.9812, speedKph: 78, temperatureC: null, source: 'JT808', isBackfill: false },
        { eventTime: '2026-12-19T10:52:00', lat: 31.7021, lng: 120.4211, speedKph: 82, temperatureC: null, source: 'JT808', isBackfill: false },
        { eventTime: '2026-12-19T12:20:00', lat: 31.7812, lng: 120.0118, speedKph: 75, temperatureC: null, source: 'JT808', isBackfill: false },
        { eventTime: '2026-12-19T14:08:00', lat: 32.0122, lng: 119.4212, speedKph: 80, temperatureC: null, source: 'JT808', isBackfill: false },
        { eventTime: '2026-12-19T16:22:00', lat: 32.0881, lng: 118.9888, speedKph: 62, temperatureC: null, source: 'JT808', isBackfill: false },
        { eventTime: '2026-12-19T18:35:00', lat: 32.0603, lng: 118.7969, speedKph: 8, temperatureC: null, source: 'JT808', isBackfill: false }
      ],
      summary: {
        distanceKm: 318, durationMinutes: 595, maxSpeedKph: 82, stopCount: 2, stopMinutes: 46,
        gpsLostWindows: [], excursionCount: 0
      },
      truncated: false,
      detailUrl: ''
    },
    sp_05: {
      shipmentId: 'sp_05',
      shipmentNo: 'SHP20261215005',
      vehicleNo: '沪C·T6620',
      driverName: '孙磊',
      nodes: [
        { nodeType: 'PICKUP', nodeTypeLabel: '提货', location: '杭州城配网点', description: '装载 300 件', operator: '孙磊', nodeTime: '2026-12-15T08:52:00' },
        { nodeType: 'DEPART', nodeTypeLabel: '离场', location: '杭州城配网点', description: '启程前往上海', operator: '孙磊', nodeTime: '2026-12-15T09:10:00' },
        { nodeType: 'DELIVERED', nodeTypeLabel: '签收', location: '上海总仓', description: '收货人 刘畅 签收', operator: '刘畅', nodeTime: '2026-12-15T16:20:00' }
      ],
      points: [
        { eventTime: '2026-12-15T09:10:00', lat: 30.2741, lng: 120.1551, speedKph: 14, temperatureC: 4.8, source: 'JT808', isBackfill: false },
        { eventTime: '2026-12-15T10:18:00', lat: 30.4212, lng: 120.3188, speedKph: 64, temperatureC: 4.2, source: 'JT808', isBackfill: false },
        { eventTime: '2026-12-15T11:40:00', lat: 30.6112, lng: 120.4812, speedKph: 72, temperatureC: 3.9, source: 'JT808', isBackfill: false },
        { eventTime: '2026-12-15T13:05:00', lat: 30.8221, lng: 120.7288, speedKph: 68, temperatureC: 4.1, source: 'JT808', isBackfill: false },
        { eventTime: '2026-12-15T14:42:00', lat: 31.0088, lng: 121.0212, speedKph: 74, temperatureC: 4.6, source: 'JT808', isBackfill: false },
        { eventTime: '2026-12-15T16:12:00', lat: 31.2572, lng: 121.5908, speedKph: 7, temperatureC: 5.2, source: 'JT808', isBackfill: false }
      ],
      summary: {
        distanceKm: 182, durationMinutes: 430, maxSpeedKph: 74, stopCount: 1, stopMinutes: 18,
        gpsLostWindows: [], excursionCount: 0
      },
      truncated: false,
      detailUrl: ''
    }
  }

  // ---------------------------------------------------------------- 围栏与告警
  const geofences = [
    {
      id: 'gf_01', code: 'SH-HUB-DOCK', name: '上海总仓月台围栏', siteId: 'site_sh',
      fenceType: 'CIRCLE', purpose: 'WAREHOUSE', centerLat: 31.2572, centerLng: 121.5908,
      radiusM: 800, polygon: [], priority: 10, alertOnEnter: false, alertOnExit: true,
      debounceMinutes: 5, status: 'ACTIVE', areaSqm: 2010619, version: 2,
      createdAt: '2026-11-02T09:00:00', updatedAt: '2026-12-01T10:20:00'
    },
    {
      id: 'gf_02', code: 'SZ-HUB', name: '苏州分拨中心围栏', siteId: 'site_sz',
      fenceType: 'CIRCLE', purpose: 'WAREHOUSE', centerLat: 31.3016, centerLng: 120.6233,
      radiusM: 600, polygon: [], priority: 10, alertOnEnter: true, alertOnExit: true,
      debounceMinutes: 5, status: 'ACTIVE', areaSqm: 1130973, version: 1,
      createdAt: '2026-11-02T09:05:00', updatedAt: '2026-11-02T09:05:00'
    },
    {
      id: 'gf_03', code: 'HZ-CITY', name: '杭州城配交付围栏', siteId: 'site_hz',
      fenceType: 'CIRCLE', purpose: 'DELIVERY', centerLat: 30.2741, centerLng: 120.1551,
      radiusM: 500, polygon: [], priority: 20, alertOnEnter: true, alertOnExit: false,
      debounceMinutes: 3, status: 'ACTIVE', areaSqm: 785398, version: 1,
      createdAt: '2026-11-10T14:00:00', updatedAt: '2026-11-10T14:00:00'
    },
    {
      id: 'gf_04', code: 'SH-HZ-NO-TRUCK', name: '沪杭高速货车禁行区', siteId: 'site_hz',
      fenceType: 'POLYGON', purpose: 'RESTRICTED', centerLat: 30.75, centerLng: 120.75,
      radiusM: null,
      polygon: [[30.86, 120.62], [30.87, 120.92], [30.66, 120.94], [30.64, 120.66]],
      priority: 1, alertOnEnter: true, alertOnExit: false, debounceMinutes: 1,
      status: 'ACTIVE', areaSqm: 322000000, version: 3,
      createdAt: '2026-10-12T08:00:00', updatedAt: '2026-12-05T11:30:00'
    },
    {
      id: 'gf_05', code: 'NJ-JB', name: '南京江北网点围栏', siteId: 'site_nj',
      fenceType: 'CIRCLE', purpose: 'DELIVERY', centerLat: 32.0603, centerLng: 118.7969,
      radiusM: 700, polygon: [], priority: 20, alertOnEnter: true, alertOnExit: true,
      debounceMinutes: 5, status: 'DISABLED', areaSqm: 1539380, version: 2,
      createdAt: '2026-11-18T10:00:00', updatedAt: '2026-12-10T16:00:00'
    }
  ]

  const alerts = [
    {
      id: 'alt_01', shipmentId: 'sp_03', shipmentNo: 'SHP20261220003', dispatchId: 'dsp_02',
      vehicleNo: '苏E·T5088', driverName: '赵晨', alertType: 'TEMP_EXCURSION', alertTypeLabel: '温度越界',
      severity: 'HIGH', geofenceId: '', geofenceName: '', occurredAt: `${DAY}T09:40:00`,
      lat: 30.7521, lng: 120.7518, thresholdValue: 8, actualValue: 9.6, status: 'OPEN',
      ackedBy: '', ackedAt: '', exceptionId: '', closedAt: '', remark: '', version: 1
    },
    {
      id: 'alt_02', shipmentId: 'sp_02', shipmentNo: 'SHP20261220002', dispatchId: 'dsp_01',
      vehicleNo: '沪B·T7712', driverName: '李强', alertType: 'GEOFENCE_EXIT', alertTypeLabel: '驶出围栏',
      severity: 'MEDIUM', geofenceId: 'gf_01', geofenceName: '上海总仓月台围栏', occurredAt: `${DAY}T07:56:00`,
      lat: 31.2631, lng: 121.5812, thresholdValue: null, actualValue: null, status: 'OPEN',
      ackedBy: '', ackedAt: '', exceptionId: '', closedAt: '', remark: '', version: 1
    },
    {
      id: 'alt_03', shipmentId: 'sp_02', shipmentNo: 'SHP20261220002', dispatchId: 'dsp_01',
      vehicleNo: '沪B·T7712', driverName: '李强', alertType: 'DWELL_OVER', alertTypeLabel: '停留超时',
      severity: 'MEDIUM', geofenceId: 'gf_01', geofenceName: '上海总仓月台围栏', occurredAt: `${DAY}T08:30:00`,
      lat: 31.2572, lng: 121.5908, thresholdValue: 30, actualValue: 46, status: 'ACKED',
      ackedBy: '林清', ackedAt: `${DAY}T08:36:00`, exceptionId: '', closedAt: '', remark: '已电话确认装车排队', version: 1
    },
    {
      id: 'alt_04', shipmentId: 'sp_03', shipmentNo: 'SHP20261220003', dispatchId: 'dsp_02',
      vehicleNo: '苏E·T5088', driverName: '赵晨', alertType: 'GEOFENCE_RESTRICTED', alertTypeLabel: '闯入禁行区',
      severity: 'HIGH', geofenceId: 'gf_04', geofenceName: '沪杭高速货车禁行区', occurredAt: `${DAY}T09:05:00`,
      lat: 30.7891, lng: 120.7622, thresholdValue: null, actualValue: null, status: 'CLOSED',
      ackedBy: '林清', ackedAt: `${DAY}T09:08:00`, exceptionId: 'EXC20261220001',
      closedAt: `${DAY}T09:26:00`, remark: '已引导绕行，未产生罚款', version: 1
    },
    {
      id: 'alt_05', shipmentId: 'sp_06', shipmentNo: 'SHP20261220006', dispatchId: 'dsp_05',
      vehicleNo: '', driverName: '', alertType: 'GPS_LOST', alertTypeLabel: 'GPS 丢失',
      severity: 'LOW', geofenceId: '', geofenceName: '', occurredAt: `${DAY}T09:32:00`,
      lat: null, lng: null, thresholdValue: null, actualValue: null, status: 'OPEN',
      ackedBy: '', ackedAt: '', exceptionId: '', closedAt: '', remark: '终端 32 分钟未上报', version: 1
    }
  ]

  // ---------------------------------------------------------------- 运价规则
  const rate = (seq, lowerBound, upperBound, unitPrice, baseCharge, rateUnit = 'KG') => ({
    id: `rate_${seq}`, seq, lowerBound, upperBound, unitPrice, baseCharge, rateUnit
  })
  const surcharge = (seq, surchargeType, calcMethod, rateValue, extra = {}) => ({
    id: `surcharge_${seq}`,
    seq,
    surchargeType,
    calcMethod,
    rate: rateValue,
    freeMinutes: extra.freeMinutes ?? null,
    freeStops: extra.freeStops ?? null,
    minAmount: extra.minAmount ?? null,
    maxAmount: extra.maxAmount ?? null,
    isTaxable: extra.isTaxable !== false
  })

  const rules = [
    {
      id: 'rule_01', ruleCode: 'CR-HY-SH-HZ', ruleName: '华东医药 沪杭冷链客户价', ruleVersion: 3,
      direction: 'CUSTOMER', partyId: 'cus_hy', partyName: '华东医药配送', contractId: 'CT-HY-2026',
      legalEntityId: 'le_sh', laneId: 'lane_ad_sh_hz', transportMode: 'TRUCK', vehicleType: 'REFRIGERATED',
      goodsCategory: '医药冷链', freightMode: 'BY_WEIGHT', stairMode: null,
      volumeWeightRatio: 167, minCharge: 380, currency: 'CNY', taxCode: 'TAX9', taxRate: 0.09,
      effectiveFrom: '2026-01-01', effectiveTo: '2026-12-31', priority: 20,
      status: 'PUBLISHED', publishedAt: '2025-12-20T10:00:00', publishedBy: '王苹',
      replacedByRuleId: '', version: 6, createdAt: '2025-12-10T09:00:00', updatedAt: '2025-12-20T10:00:00',
      rates: [
        rate(1, 0, 500, 0.72, 0),
        rate(2, 500, 2000, 0.62, 0),
        rate(3, 2000, null, 0.55, 0)
      ],
      surcharges: [
        surcharge(1, 'TEMP_CONTROL', 'FIXED', 120),
        surcharge(2, 'FUEL', 'PERCENT_OF_BASE', 0.06)
      ]
    },
    {
      id: 'rule_02', ruleCode: 'CR-SJ-CARRIER-SH-HZ', ruleName: '顺捷物流 沪杭应付价', ruleVersion: 2,
      direction: 'CARRIER', partyId: 'car_sj', partyName: '顺捷物流', contractId: 'CT-SJ-2026',
      legalEntityId: 'le_sh', laneId: 'lane_sj_sh_hz', transportMode: 'TRUCK', vehicleType: 'BOX_TRUCK',
      goodsCategory: '普货', freightMode: 'BY_WEIGHT', stairMode: null,
      volumeWeightRatio: 167, minCharge: 300, currency: 'CNY', taxCode: 'TAX9', taxRate: 0.09,
      effectiveFrom: '2026-01-01', effectiveTo: '2026-12-31', priority: 20,
      status: 'PUBLISHED', publishedAt: '2025-12-18T15:00:00', publishedBy: '王苹',
      replacedByRuleId: '', version: 4, createdAt: '2025-12-08T09:00:00', updatedAt: '2025-12-18T15:00:00',
      rates: [
        rate(1, 0, 500, 0.38, 0),
        rate(2, 500, 2000, 0.32, 0),
        rate(3, 2000, null, 0.28, 0)
      ],
      surcharges: [surcharge(1, 'FUEL', 'PERCENT_OF_BASE', 0.08)]
    },
    {
      id: 'rule_03', ruleCode: 'CR-XY-SH-SZ', ruleName: '星野生鲜 沪苏冷链阶梯价', ruleVersion: 1,
      direction: 'CUSTOMER', partyId: 'cus_xy', partyName: '星野生鲜', contractId: 'CT-XY-2026',
      legalEntityId: 'le_sh', laneId: 'lane_ct_sh_sz', transportMode: 'TRUCK', vehicleType: 'REFRIGERATED',
      goodsCategory: '生鲜', freightMode: 'STAIR', stairMode: 'PROGRESSIVE',
      volumeWeightRatio: 167, minCharge: 260, currency: 'CNY', taxCode: 'TAX9', taxRate: 0.09,
      effectiveFrom: '2026-02-01', effectiveTo: '2027-01-31', priority: 30,
      status: 'PUBLISHED', publishedAt: '2026-01-20T11:00:00', publishedBy: '王苹',
      replacedByRuleId: '', version: 2, createdAt: '2026-01-15T09:00:00', updatedAt: '2026-01-20T11:00:00',
      rates: [
        rate(1, 0, 500, 0.85, 120),
        rate(2, 500, 1500, 0.70, 0),
        rate(3, 1500, null, 0.60, 0)
      ],
      surcharges: [surcharge(1, 'TEMP_CONTROL', 'FIXED', 100)]
    },
    {
      id: 'rule_04', ruleCode: 'CR-HS-VW', ruleName: '恒晟电子 体积重客户价', ruleVersion: 1,
      direction: 'CUSTOMER', partyId: 'cus_hs', partyName: '恒晟电子', contractId: 'CT-HS-2026',
      legalEntityId: 'le_sh', laneId: '', transportMode: 'TRUCK', vehicleType: 'BOX_TRUCK',
      goodsCategory: '电子', freightMode: 'BY_VOLUME_WEIGHT', stairMode: null,
      volumeWeightRatio: 167, minCharge: 260, currency: 'CNY', taxCode: 'TAX9', taxRate: 0.09,
      effectiveFrom: '2026-03-01', effectiveTo: '2027-02-28', priority: 40,
      status: 'DRAFT', publishedAt: '', publishedBy: '', replacedByRuleId: '', version: 1,
      createdAt: '2026-12-12T10:00:00', updatedAt: '2026-12-12T10:00:00',
      rates: [rate(1, 0, null, 0.45, 0)],
      surcharges: []
    },
    {
      id: 'rule_05', ruleCode: 'CR-AD-CARRIER-COLD', ruleName: '安达冷链 应付价', ruleVersion: 2,
      direction: 'CARRIER', partyId: 'car_ad', partyName: '安达冷链', contractId: 'CT-AD-2026',
      legalEntityId: 'le_sh', laneId: 'lane_ad_sh_hz', transportMode: 'TRUCK', vehicleType: 'REFRIGERATED',
      goodsCategory: '医药冷链', freightMode: 'BY_WEIGHT', stairMode: null,
      volumeWeightRatio: 167, minCharge: 360, currency: 'CNY', taxCode: 'TAX9', taxRate: 0.09,
      effectiveFrom: '2026-01-01', effectiveTo: '2026-12-31', priority: 20,
      status: 'PUBLISHED', publishedAt: '2025-12-22T09:00:00', publishedBy: '王苹',
      replacedByRuleId: '', version: 3, createdAt: '2025-12-12T09:00:00', updatedAt: '2025-12-22T09:00:00',
      rates: [
        rate(1, 0, 500, 0.45, 0),
        rate(2, 500, 2000, 0.40, 0),
        rate(3, 2000, null, 0.36, 0)
      ],
      surcharges: [surcharge(1, 'TEMP_CONTROL', 'FIXED', 80)]
    },
    {
      id: 'rule_06', ruleCode: 'CR-JY-CARRIER-CITY', ruleName: '嘉运城配 城配应付价', ruleVersion: 1,
      direction: 'CARRIER', partyId: 'car_jy', partyName: '嘉运城配', contractId: 'CT-JY-2026',
      legalEntityId: 'le_sh', laneId: 'lane_jy_sh_sz', transportMode: 'TRUCK', vehicleType: 'VAN',
      goodsCategory: '城配', freightMode: 'BY_TRIP', stairMode: null,
      volumeWeightRatio: 167, minCharge: 0, currency: 'CNY', taxCode: 'TAX9', taxRate: 0.09,
      effectiveFrom: '2026-01-01', effectiveTo: '2026-12-31', priority: 20,
      status: 'PUBLISHED', publishedAt: '2025-12-16T14:00:00', publishedBy: '王苹',
      replacedByRuleId: '', version: 1, createdAt: '2025-12-10T09:00:00', updatedAt: '2025-12-16T14:00:00',
      rates: [rate(1, 0, null, 320, 0, 'TRIP')],
      surcharges: [surcharge(1, 'MULTI_STOP', 'PER_STOP', 40, { freeStops: 1 })]
    },
    {
      id: 'rule_07', ruleCode: 'CR-CT-CARRIER-CITY', ruleName: '畅通干线 应付价', ruleVersion: 1,
      direction: 'CARRIER', partyId: 'car_ct', partyName: '畅通干线', contractId: 'CT-CT-2026',
      legalEntityId: 'le_sh', laneId: 'lane_ct_sh_sz', transportMode: 'TRUCK', vehicleType: 'FLATBED',
      goodsCategory: '普货', freightMode: 'BY_WEIGHT', stairMode: null,
      volumeWeightRatio: 167, minCharge: 260, currency: 'CNY', taxCode: 'TAX9', taxRate: 0.09,
      effectiveFrom: '2026-01-01', effectiveTo: '2026-12-31', priority: 20,
      status: 'PUBLISHED', publishedAt: '2025-12-16T14:10:00', publishedBy: '王苹',
      replacedByRuleId: '', version: 1, createdAt: '2025-12-10T09:05:00', updatedAt: '2025-12-16T14:10:00',
      rates: [rate(1, 0, null, 0.35, 0)],
      surcharges: [surcharge(1, 'WAITING', 'PER_HOUR', 60, { freeMinutes: 60 })]
    }
  ]

  // ---------------------------------------------------------------- 计费单
  const calcLine = (seq, lineType, description, quantity, unit, unitPrice, rateValue, amountValue, formula, isTaxable = true) => ({
    seq,
    lineType,
    description,
    quantity,
    unit,
    unitPrice,
    rate: rateValue,
    amount: amountValue,
    formula,
    isTaxable
  })
  const calc = (base, lines) => ({
    ...base,
    lines
  })
  const calcs = [
    calc({
      id: 'fc_01', calcNo: 'FRC202612200001', direction: 'CUSTOMER', orderId: 'tms_05',
      shipmentId: 'sp_03', shipmentNo: 'SHP20261220003', dispatchId: 'dsp_02',
      partyId: 'cus_hy', partyName: '华东医药配送', legalEntityId: 'le_sh',
      ruleId: 'rule_01', ruleVersion: 3, billDate: DAY,
      actualWeightKg: 1450, volumeM3: 3.7, chargeableWeightKg: 1450, distanceKm: 190,
      baseAmount: 899, minChargeAdjust: 0, surchargeAmount: 173.94, discountAmount: 0,
      untaxedAmount: 1072.94, taxRate: 0.09, taxAmount: 96.56, totalAmount: 1169.5,
      currency: 'CNY', status: 'DRAFT', calcSource: 'SHIPMENT_DELIVERED',
      confirmedAt: '', voidReason: '', version: 1, createdAt: `${DAY}T10:20:00`
    }, [
      calcLine(1, 'BASE', '计费重量 1450kg × 0.620000', 1450, 'kg', 0.62, 0.62, 899, '1450kg × 0.620000 = 899.00'),
      calcLine(2, 'SURCHARGE', '温控附加费', 1, '次', 120, null, 120, '固定 120.00'),
      calcLine(3, 'SURCHARGE', '燃油附加费 6% × 899.00', null, null, null, 0.06, 53.94, '899.00 × 6% = 53.94')
    ]),
    calc({
      id: 'fc_02', calcNo: 'FRC202612190002', direction: 'CARRIER', orderId: 'tms_06',
      shipmentId: 'sp_04', shipmentNo: 'SHP20261219004', dispatchId: 'dsp_03',
      partyId: 'car_sj', partyName: '顺捷物流', legalEntityId: 'le_sh',
      ruleId: 'rule_02', ruleVersion: 2, billDate: '2026-12-19',
      actualWeightKg: 1400, volumeM3: 3.5, chargeableWeightKg: 1400, distanceKm: 310,
      baseAmount: 728, minChargeAdjust: 0, surchargeAmount: 58.24, discountAmount: 0,
      untaxedAmount: 786.24, taxRate: 0.09, taxAmount: 70.76, totalAmount: 857,
      currency: 'CNY', status: 'DRAFT', calcSource: 'SHIPMENT_DELIVERED',
      confirmedAt: '', voidReason: '', version: 1, createdAt: '2026-12-19T19:10:00'
    }, [
      calcLine(1, 'BASE', '计费重量 1400kg × 0.520000', 1400, 'kg', 0.52, 0.52, 728, '1400kg × 0.520000 = 728.00'),
      calcLine(2, 'SURCHARGE', '燃油附加费 8% × 728.00', null, null, null, 0.08, 58.24, '728.00 × 8% = 58.24')
    ]),
    calc({
      id: 'fc_03', calcNo: 'FRC202612190003', direction: 'CUSTOMER', orderId: 'tms_06',
      shipmentId: 'sp_04', shipmentNo: 'SHP20261219004', dispatchId: 'dsp_03',
      partyId: 'cus_hs', partyName: '恒晟电子', legalEntityId: 'le_sh',
      ruleId: 'rule_04', ruleVersion: 1, billDate: '2026-12-19',
      actualWeightKg: 1400, volumeM3: 3.5, chargeableWeightKg: 1400, distanceKm: 310,
      baseAmount: 630, minChargeAdjust: 0, surchargeAmount: 0, discountAmount: 0,
      untaxedAmount: 630, taxRate: 0.09, taxAmount: 56.7, totalAmount: 686.7,
      currency: 'CNY', status: 'CONFIRMED', calcSource: 'SHIPMENT_DELIVERED',
      confirmedAt: '2026-12-19T20:02:00', confirmedBy: '王苹', voidReason: '', version: 2,
      createdAt: '2026-12-19T19:20:00'
    }, [
      calcLine(1, 'BASE', '计费重量 1400kg × 0.450000', 1400, 'kg', 0.45, 0.45, 630, '1400kg × 0.450000 = 630.00')
    ]),
    calc({
      id: 'fc_04', calcNo: 'FRC202612150004', direction: 'CARRIER', orderId: 'tms_07',
      shipmentId: 'sp_05', shipmentNo: 'SHP20261215005', dispatchId: 'dsp_04',
      partyId: 'car_ct', partyName: '畅通干线', legalEntityId: 'le_sh',
      ruleId: 'rule_07', ruleVersion: 1, billDate: '2026-12-15',
      actualWeightKg: 1200, volumeM3: 4, chargeableWeightKg: 1200, distanceKm: 178,
      baseAmount: 420, minChargeAdjust: 0, surchargeAmount: 0, discountAmount: 0,
      untaxedAmount: 420, taxRate: 0.09, taxAmount: 37.8, totalAmount: 457.8,
      currency: 'CNY', status: 'CONFIRMED', calcSource: 'SHIPMENT_DELIVERED',
      confirmedAt: '2026-12-15T18:10:00', confirmedBy: '王苹', voidReason: '', version: 2,
      createdAt: '2026-12-15T17:30:00'
    }, [
      calcLine(1, 'BASE', '计费重量 1200kg × 0.350000', 1200, 'kg', 0.35, 0.35, 420, '1200kg × 0.350000 = 420.00')
    ]),
    calc({
      id: 'fc_05', calcNo: 'FRC202612200005', direction: 'CUSTOMER', orderId: 'tms_04',
      shipmentId: 'sp_02', shipmentNo: 'SHP20261220002', dispatchId: 'dsp_01',
      partyId: 'cus_yt', partyName: '云途家居', legalEntityId: 'le_sh',
      ruleId: 'rule_04', ruleVersion: 1, billDate: DAY,
      actualWeightKg: 1970, volumeM3: 39.2, chargeableWeightKg: 6546.4, distanceKm: 92,
      baseAmount: 2945.88, minChargeAdjust: 0, surchargeAmount: 0, discountAmount: 0,
      untaxedAmount: 2945.88, taxRate: 0.09, taxAmount: 265.13, totalAmount: 3211.01,
      currency: 'CNY', status: 'DRAFT', calcSource: 'MANUAL',
      confirmedAt: '', voidReason: '', version: 1, createdAt: `${DAY}T09:10:00`
    }, [
      calcLine(1, 'BASE', '体积重 6546.4kg × 0.450000', 6546.4, 'kg', 0.45, 0.45, 2945.88, '6546.4kg × 0.450000 = 2945.88')
    ]),
    calc({
      id: 'fc_06', calcNo: 'FRC202612180006', direction: 'CUSTOMER', orderId: 'tms_04',
      shipmentId: 'sp_02', shipmentNo: 'SHP20261220002', dispatchId: 'dsp_01',
      partyId: 'cus_yt', partyName: '云途家居', legalEntityId: 'le_sh',
      ruleId: 'rule_04', ruleVersion: 1, billDate: '2026-12-18',
      actualWeightKg: 1970, volumeM3: 39.2, chargeableWeightKg: 6546.4, distanceKm: 92,
      baseAmount: 2945.88, minChargeAdjust: 0, surchargeAmount: 0, discountAmount: 0,
      untaxedAmount: 2945.88, taxRate: 0.09, taxAmount: 265.13, totalAmount: 3211.01,
      currency: 'CNY', status: 'VOID', calcSource: 'MANUAL',
      confirmedAt: '', voidReason: '重复计费，已由 FRC202612200005 替代', version: 2,
      createdAt: '2026-12-18T11:30:00'
    }, [])
  ]

  // ---------------------------------------------------------------- 对账单
  const reconLine = (id, shipmentNo, ourAmount, partyAmount, diffType, resolution = 'OPEN', extra = {}) => ({
    id,
    calcId: extra.calcId || '',
    shipmentId: extra.shipmentId || '',
    shipmentNo,
    externalWaybillNo: extra.externalWaybillNo || shipmentNo,
    shipDate: extra.shipDate || '2026-12-12',
    ourAmount,
    partyAmount,
    diffAmount: round2(partyAmount - ourAmount),
    diffType,
    resolution,
    resolutionNote: extra.resolutionNote || '',
    attachmentRefs: extra.attachmentRefs || [],
    resolvedBy: extra.resolvedBy || '',
    resolvedAt: extra.resolvedAt || ''
  })

  const recons = [
    {
      id: 'rc_01', reconNo: 'FRC20261201000001', direction: 'CARRIER', partyId: 'car_sj',
      partyName: '顺捷物流', legalEntityId: 'le_sh', periodStart: '2026-12-01', periodEnd: '2026-12-15',
      currency: 'CNY', lineCount: 4, matchedCount: 2, diffCount: 2,
      ourAmount: 2860.4, partyAmount: 2812, varianceAmount: -48.4, varianceRate: -0.0169,
      writeOffAmount: 0, status: 'MATCHING', postStatus: 'NOT_POSTED',
      arRef: '', apRef: '', settlementId: '', confirmedAt: '', confirmedBy: '',
      disputeReason: '', version: 2, createdAt: '2026-12-16T09:00:00',
      lines: [
        reconLine('rl_01', 'SHP20261219004', 857, 850, 'AMOUNT_DIFF', 'OPEN', { calcId: 'fc_02', shipmentId: 'sp_04' }),
        reconLine('rl_02', 'SHP20261210011', 620, 620, 'AMOUNT_DIFF', '', { shipDate: '2026-12-10' }),
        reconLine('rl_03', 'SHP20261212012', 420, 0, 'MISSING_IN_PARTY', 'OPEN', { shipDate: '2026-12-12' }),
        reconLine('rl_04', 'SHP20261214013', 963.4, 962, 'WEIGHT_DIFF', 'ACCEPTED_PARTY', { shipDate: '2026-12-14' })
      ]
    },
    {
      id: 'rc_02', reconNo: 'FRC20261201000002', direction: 'CUSTOMER', partyId: 'cus_hy',
      partyName: '华东医药配送', legalEntityId: 'le_sh', periodStart: '2026-12-01', periodEnd: '2026-12-15',
      currency: 'CNY', lineCount: 3, matchedCount: 3, diffCount: 0,
      ourAmount: 3520, partyAmount: 3520, varianceAmount: 0, varianceRate: 0,
      writeOffAmount: 0, status: 'CONFIRMED', postStatus: 'POSTED',
      arRef: 'AR20261215001', apRef: '', settlementId: 'stl_02', confirmedAt: '2026-12-16T15:20:00',
      confirmedBy: '王苹', disputeReason: '', version: 3, createdAt: '2026-12-16T10:00:00',
      lines: [
        reconLine('rl_05', 'SHP20261205021', 1200, 1200, 'AMOUNT_DIFF', '', { shipDate: '2026-12-05' }),
        reconLine('rl_06', 'SHP20261208022', 1160, 1160, 'AMOUNT_DIFF', '', { shipDate: '2026-12-08' }),
        reconLine('rl_07', 'SHP20261212023', 1160, 1160, 'AMOUNT_DIFF', '', { shipDate: '2026-12-12' })
      ]
    }
  ]

  return {
    meta: { sites, customers, carriers, lanes, vehicles, drivers, shifts },
    orders,
    orderLines,
    plans,
    shipments,
    dispatches,
    tracks,
    geofences,
    alerts,
    rules,
    calcs,
    recons,
    sequences: {
      order: 10,
      dispatch: 5,
      plan: 6,
      shipment: 6,
      geofence: 5,
      alert: 5,
      calc: 6,
      recon: 2
    }
  }
}
