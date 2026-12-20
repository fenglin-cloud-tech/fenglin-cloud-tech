// 渠道与经销演示数据：经销商与准入、等级政策、返利规则与结算单、渠道订单、库存上报、渠道门户
// 金额与达成率相对当前时间生成，保证演示中的季度返利与月度库存始终有可比口径

function pad(value) {
  return String(value).padStart(2, '0')
}

function dateText(date) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

function dateOffset(days) {
  const date = new Date()
  date.setDate(date.getDate() + days)
  return dateText(date)
}

function offset(days, hour = 9) {
  return `${dateOffset(days)}T${pad(hour)}:20:00`
}

function round2(value) {
  return Math.round((Number(value) || 0) * 100) / 100
}

export function createChannelSeed() {
  const dealers = [
    {
      id: 'dlr_1101', no: 'DL-2024-0001', name: '华东智造数字科技有限公司', shortName: '华东智造数字',
      region: '华东', city: '苏州', level: 'STRATEGIC', status: 'ACTIVE', admissionStage: 'APPROVED',
      contact: '徐立群', phone: '138-0013-8001', email: 'partner@huadong-digital.com', taxNo: '91320594MA21H8K7Q',
      creditLimit: 3000000, deposit: 200000, owner: '林清', score: 96, signedAt: dateOffset(-720),
      annualTarget: 12000000, ytdSales: 10280000, rebateRate: 0.09, orderCount: 26, openTickets: 2,
      inventoryValue: 1860000, submittedAt: offset(-726), approvedAt: offset(-720), rejectReason: '',
      remark: '集团级战略伙伴，覆盖长三角制造客户。'
    },
    {
      id: 'dlr_1102', no: 'DL-2024-0002', name: '云启华北信息技术服务有限公司', shortName: '云启华北',
      region: '华北', city: '北京', level: 'GOLD', status: 'ACTIVE', admissionStage: 'APPROVED',
      contact: '贺知远', phone: '136-1188-2044', email: 'channel@yunqi-north.cn', taxNo: '91110108MA01YQ2X9',
      creditLimit: 2200000, deposit: 150000, owner: '周牧', score: 91, signedAt: dateOffset(-640),
      annualTarget: 9000000, ytdSales: 7420000, rebateRate: 0.07, orderCount: 21, openTickets: 1,
      inventoryValue: 1240000, submittedAt: offset(-646), approvedAt: offset(-640), rejectReason: '',
      remark: '云服务与协同办公重点渠道。'
    },
    {
      id: 'dlr_1103', no: 'DL-2024-0003', name: '恒泰医疗渠道服务（上海）有限公司', shortName: '恒泰渠道',
      region: '华东', city: '上海', level: 'SILVER', status: 'ACTIVE', admissionStage: 'APPROVED',
      contact: '姜文渊', phone: '139-2211-6600', email: 'partner@hengtai-channel.com', taxNo: '91310115MA1K9T4L2',
      creditLimit: 900000, deposit: 80000, owner: '陈嘉禾', score: 84, signedAt: dateOffset(-420),
      annualTarget: 4200000, ytdSales: 2860000, rebateRate: 0.05, orderCount: 14, openTickets: 3,
      inventoryValue: 620000, submittedAt: offset(-427), approvedAt: offset(-420), rejectReason: '',
      remark: '医疗合规场景，需随货提供 GxP 资料。'
    },
    {
      id: 'dlr_1104', no: 'DL-2024-0004', name: '北方能源数字化服务联盟', shortName: '北方能源联盟',
      region: '华北', city: '天津', level: 'GOLD', status: 'ACTIVE', admissionStage: 'APPROVED',
      contact: '韩立', phone: '137-1100-8820', email: 'alliance@bf-energy.com', taxNo: '91120116MA05N7P31',
      creditLimit: 1800000, deposit: 120000, owner: '林清', score: 89, signedAt: dateOffset(-580),
      annualTarget: 7600000, ytdSales: 5980000, rebateRate: 0.07, orderCount: 18, openTickets: 1,
      inventoryValue: 980000, submittedAt: offset(-586), approvedAt: offset(-580), rejectReason: '',
      remark: '集团合并报表与预算项目主要渠道。'
    },
    {
      id: 'dlr_1105', no: 'DL-2025-0005', name: '鲜丰零售区域代理有限公司', shortName: '鲜丰零售代理',
      region: '华东', city: '杭州', level: 'SILVER', status: 'ACTIVE', admissionStage: 'APPROVED',
      contact: '曹颖', phone: '135-2200-7712', email: 'channel@xf-retail.com', taxNo: '91330106MA2J4R8K6',
      creditLimit: 1200000, deposit: 100000, owner: '孙域', score: 82, signedAt: dateOffset(-360),
      annualTarget: 5600000, ytdSales: 4120000, rebateRate: 0.05, orderCount: 16, openTickets: 2,
      inventoryValue: 760000, submittedAt: offset(-366), approvedAt: offset(-360), rejectReason: '',
      remark: '零售连锁会员营销场景。'
    },
    {
      id: 'dlr_1106', no: 'DL-2025-0006', name: '云岭教育华东代理有限公司', shortName: '云岭教育代理',
      region: '华东', city: '南京', level: 'BRONZE', status: 'ACTIVE', admissionStage: 'APPROVED',
      contact: '罗敏', phone: '137-3300-5521', email: 'partner@yl-edu.cn', taxNo: '91320105MA22E5H41',
      creditLimit: 600000, deposit: 50000, owner: '赵一诺', score: 76, signedAt: dateOffset(-240),
      annualTarget: 2800000, ytdSales: 1640000, rebateRate: 0.03, orderCount: 9, openTickets: 0,
      inventoryValue: 320000, submittedAt: offset(-247), approvedAt: offset(-240), rejectReason: '',
      remark: '教育行业项目型渠道，回款周期偏长。'
    },
    {
      id: 'dlr_1107', no: 'DL-2025-0007', name: '南方物流华南服务商', shortName: '南方物流服务',
      region: '华南', city: '广州', level: 'BRONZE', status: 'ACTIVE', admissionStage: 'APPROVED',
      contact: '邓凯', phone: '136-4400-8890', email: 'service@nf-logistics.com', taxNo: '91440101MA5C8T2N7',
      creditLimit: 700000, deposit: 60000, owner: '孙域', score: 74, signedAt: dateOffset(-200),
      annualTarget: 3000000, ytdSales: 1520000, rebateRate: 0.03, orderCount: 8, openTickets: 1,
      inventoryValue: 410000, submittedAt: offset(-206), approvedAt: offset(-200), rejectReason: '',
      remark: '供应链协同与仓储场景。'
    },
    {
      id: 'dlr_1108', no: 'DL-2026-0008', name: '新岭能源西北经销有限公司', shortName: '新岭西北经销',
      region: '西北', city: '银川', level: 'BRONZE', status: 'PENDING', admissionStage: 'SUBMITTED',
      contact: '段毅', phone: '135-9900-8800', email: 'apply@xl-energy-nw.com', taxNo: '91640100MA75X9K34',
      creditLimit: 500000, deposit: 0, owner: '赵一诺', score: 0, signedAt: '',
      annualTarget: 2200000, ytdSales: 0, rebateRate: 0.03, orderCount: 0, openTickets: 0,
      inventoryValue: 0, submittedAt: offset(-6), approvedAt: '', rejectReason: '',
      remark: '能源行业新签渠道，待资质与保证金审核。',
      admissionLogs: [
        { id: 'alog_1108_1', action: 'SUBMIT', comment: '提交准入申请，附营业执照与保证金承诺函', actor: '赵一诺', at: offset(-6) },
        { id: 'alog_1108_2', action: 'REVIEW', comment: '资质初审通过，等待渠道经理终审', actor: '周牧', at: offset(-4) }
      ]
    },
    {
      id: 'dlr_1109', no: 'DL-2026-0009', name: '海岚智能科技（深圳）有限公司', shortName: '海岚智能',
      region: '华南', city: '深圳', level: 'SILVER', status: 'PENDING', admissionStage: 'REVIEWING',
      contact: '曾岚', phone: '133-7700-2210', email: 'apply@hailan-ai.com', taxNo: '91440300MA5F7L9P2',
      creditLimit: 800000, deposit: 80000, owner: '周牧', score: 0, signedAt: '',
      annualTarget: 3600000, ytdSales: 0, rebateRate: 0.05, orderCount: 0, openTickets: 0,
      inventoryValue: 0, submittedAt: offset(-12), approvedAt: '', rejectReason: '',
      remark: '智能制造成熟方案商，正在核验实施团队资质。',
      admissionLogs: [
        { id: 'alog_1109_1', action: 'SUBMIT', comment: '提交准入申请，申请银牌等级', actor: '周牧', at: offset(-12) },
        { id: 'alog_1109_2', action: 'REVIEW', comment: '正在核验实施团队认证与近三年案例', actor: '林清', at: offset(-5) }
      ]
    },
    {
      id: 'dlr_1110', no: 'DL-2024-0010', name: '恒美医疗渠道服务有限公司', shortName: '恒美渠道',
      region: '华东', city: '上海', level: 'BRONZE', status: 'SUSPENDED', admissionStage: 'APPROVED',
      contact: '施雨', phone: '138-2211-5500', email: 'service@hm-med.com', taxNo: '91310115MA1K2F8R5',
      creditLimit: 400000, deposit: 40000, owner: '陈嘉禾', score: 58, signedAt: dateOffset(-300),
      annualTarget: 1800000, ytdSales: 620000, rebateRate: 0.03, orderCount: 4, openTickets: 4,
      inventoryValue: 180000, submittedAt: offset(-306), approvedAt: offset(-300), rejectReason: '',
      remark: '连续两个季度未达最低目标，暂停新单受理。',
      admissionLogs: [
        { id: 'alog_1110_1', action: 'SUBMIT', comment: '提交准入申请', actor: '陈嘉禾', at: offset(-306) },
        { id: 'alog_1110_2', action: 'APPROVE', comment: '准入通过，授予铜牌等级', actor: '林清', at: offset(-300) },
        { id: 'alog_1110_3', action: 'SUSPEND', comment: '连续两个季度未达最低目标，暂停新单受理并启动整改', actor: '林清', at: offset(-40) }
      ]
    },
    {
      id: 'dlr_1111', no: 'DL-2026-0011', name: '星野数据服务有限公司', shortName: '星野数据',
      region: '西南', city: '成都', level: 'BRONZE', status: 'REJECTED', admissionStage: 'REJECTED',
      contact: '罗川', phone: '132-8800-6631', email: 'apply@xingye-data.com', taxNo: '91510100MA6C3D7H9',
      creditLimit: 0, deposit: 0, owner: '孙域', score: 0, signedAt: '',
      annualTarget: 1200000, ytdSales: 0, rebateRate: 0.03, orderCount: 0, openTickets: 0,
      inventoryValue: 0, submittedAt: offset(-45), approvedAt: '', rejectReason: '近三年无同类项目实施案例，资质不满足金牌以下准入要求',
      remark: '已驳回，可在补充案例后重新提交。',
      admissionLogs: [
        { id: 'alog_1111_1', action: 'SUBMIT', comment: '提交准入申请', actor: '孙域', at: offset(-45) },
        { id: 'alog_1111_2', action: 'REJECT', comment: '近三年无同类项目实施案例，资质不满足准入要求', actor: '林清', at: offset(-40) }
      ]
    }
  ]

  const policies = [
    {
      id: 'pol_1201', level: 'STRATEGIC', name: '战略经销政策', discountFloor: 0.68, rebateRate: 0.09,
      creditDays: 60, minAnnualSales: 8000000, depositRequired: 200000, status: 'ACTIVE',
      benefits: ['优先项目报备', '联合市场活动', '专属解决方案顾问', '季度返利预付 30%', '高层季度业务回顾']
    },
    {
      id: 'pol_1202', level: 'GOLD', name: '金牌经销政策', discountFloor: 0.74, rebateRate: 0.07,
      creditDays: 45, minAnnualSales: 5000000, depositRequired: 120000, status: 'ACTIVE',
      benefits: ['项目报备保护 90 天', '市场发展基金 2%', '二线技术支持', '季度返利结算']
    },
    {
      id: 'pol_1203', level: 'SILVER', name: '银牌经销政策', discountFloor: 0.8, rebateRate: 0.05,
      creditDays: 30, minAnnualSales: 2500000, depositRequired: 80000, status: 'ACTIVE',
      benefits: ['标准报价折扣', '在线培训与认证', '月度返利对账']
    },
    {
      id: 'pol_1204', level: 'BRONZE', name: '铜牌经销政策', discountFloor: 0.88, rebateRate: 0.03,
      creditDays: 15, minAnnualSales: 1000000, depositRequired: 50000, status: 'ACTIVE',
      benefits: ['标准报价折扣', '公开课培训', '季度返利结算']
    }
  ]

  const rebateRules = [
    { id: 'rr_1301', name: '战略经销季度销售返利', level: 'STRATEGIC', basis: 'SALES', rate: 0.09, threshold: 2000000, cap: 600000, period: 'QUARTERLY', status: 'ACTIVE' },
    { id: 'rr_1302', name: '金牌经销季度回款返利', level: 'GOLD', basis: 'PAYMENT', rate: 0.07, threshold: 1500000, cap: 400000, period: 'QUARTERLY', status: 'ACTIVE' },
    { id: 'rr_1303', name: '银牌经销季度销售返利', level: 'SILVER', basis: 'SALES', rate: 0.05, threshold: 800000, cap: 200000, period: 'QUARTERLY', status: 'ACTIVE' },
    { id: 'rr_1304', name: '铜牌经销年度增长返利', level: 'BRONZE', basis: 'GROWTH', rate: 0.03, threshold: 500000, cap: 120000, period: 'YEARLY', status: 'ACTIVE' },
    { id: 'rr_1305', name: '战略经销年度超额返利', level: 'STRATEGIC', basis: 'SALES', rate: 0.02, threshold: 12000000, cap: 300000, period: 'YEARLY', status: 'DRAFT' }
  ]

  const statements = [
    { id: 'rs_1401', no: 'RBS-2026-Q4-001', dealerId: 'dlr_1101', dealerName: '华东智造数字科技有限公司', level: 'STRATEGIC', period: '2026Q4', ruleName: '战略经销季度销售返利', salesAmount: 4360000, rebateRate: 0.09, rebateAmount: 392400, paidAmount: 0, status: 'PENDING', generatedAt: offset(-3), settledAt: '' },
    { id: 'rs_1402', no: 'RBS-2026-Q4-002', dealerId: 'dlr_1102', dealerName: '云启华北信息技术服务有限公司', level: 'GOLD', period: '2026Q4', ruleName: '金牌经销季度回款返利', salesAmount: 3180000, rebateRate: 0.07, rebateAmount: 222600, paidAmount: 0, status: 'PENDING', generatedAt: offset(-3), settledAt: '' },
    { id: 'rs_1403', no: 'RBS-2026-Q4-003', dealerId: 'dlr_1104', dealerName: '北方能源数字化服务联盟', level: 'GOLD', period: '2026Q4', ruleName: '金牌经销季度回款返利', salesAmount: 2460000, rebateRate: 0.07, rebateAmount: 172200, paidAmount: 172200, status: 'SETTLED', generatedAt: offset(-9), settledAt: offset(-5) },
    { id: 'rs_1404', no: 'RBS-2026-Q4-004', dealerId: 'dlr_1103', dealerName: '恒泰医疗渠道服务（上海）有限公司', level: 'SILVER', period: '2026Q4', ruleName: '银牌经销季度销售返利', salesAmount: 1180000, rebateRate: 0.05, rebateAmount: 59000, paidAmount: 59000, status: 'PAID', generatedAt: offset(-16), settledAt: offset(-12) },
    { id: 'rs_1405', no: 'RBS-2026-Q4-005', dealerId: 'dlr_1105', dealerName: '鲜丰零售区域代理有限公司', level: 'SILVER', period: '2026Q4', ruleName: '银牌经销季度销售返利', salesAmount: 1460000, rebateRate: 0.05, rebateAmount: 73000, paidAmount: 0, status: 'PENDING', generatedAt: offset(-3), settledAt: '' },
    { id: 'rs_1406', no: 'RBS-2026-Q4-006', dealerId: 'dlr_1106', dealerName: '云岭教育华东代理有限公司', level: 'BRONZE', period: '2026Q4', ruleName: '铜牌经销年度增长返利', salesAmount: 560000, rebateRate: 0.03, rebateAmount: 16800, paidAmount: 0, status: 'DRAFT', generatedAt: offset(-1), settledAt: '' },
    { id: 'rs_1407', no: 'RBS-2026-Q3-001', dealerId: 'dlr_1101', dealerName: '华东智造数字科技有限公司', level: 'STRATEGIC', period: '2026Q3', ruleName: '战略经销季度销售返利', salesAmount: 4020000, rebateRate: 0.09, rebateAmount: 361800, paidAmount: 361800, status: 'PAID', generatedAt: offset(-95), settledAt: offset(-90) },
    { id: 'rs_1408', no: 'RBS-2026-Q3-002', dealerId: 'dlr_1107', dealerName: '南方物流华南服务商', level: 'BRONZE', period: '2026Q3', ruleName: '铜牌经销年度增长返利', salesAmount: 480000, rebateRate: 0.03, rebateAmount: 14400, paidAmount: 14400, status: 'PAID', generatedAt: offset(-95), settledAt: offset(-88) }
  ]

  const orders = [
    { id: 'co_1501', no: 'CHO-2026-1201', dealerId: 'dlr_1101', dealerName: '华东智造数字科技有限公司', accountName: '华东智造集团有限公司', amount: 1280000, status: 'SHIPPED', paymentStatus: 'PARTIALLY_PAID', orderDate: dateOffset(-8), expectedDate: dateOffset(6), lineCount: 4, owner: '林清' },
    { id: 'co_1502', no: 'CHO-2026-1202', dealerId: 'dlr_1102', dealerName: '云启华北信息技术服务有限公司', accountName: '云启信息技术股份有限公司', amount: 860000, status: 'CONFIRMED', paymentStatus: 'UNPAID', orderDate: dateOffset(-4), expectedDate: dateOffset(12), lineCount: 2, owner: '周牧' },
    { id: 'co_1503', no: 'CHO-2026-1203', dealerId: 'dlr_1104', dealerName: '北方能源数字化服务联盟', accountName: '北方能源控股集团', amount: 1460000, status: 'RECEIVED', paymentStatus: 'PAID', orderDate: dateOffset(-26), expectedDate: dateOffset(-12), lineCount: 5, owner: '林清' },
    { id: 'co_1504', no: 'CHO-2026-1204', dealerId: 'dlr_1103', dealerName: '恒泰医疗渠道服务（上海）有限公司', accountName: '恒泰医疗科技（上海）有限公司', amount: 420000, status: 'SUBMITTED', paymentStatus: 'UNPAID', orderDate: dateOffset(-1), expectedDate: dateOffset(18), lineCount: 3, owner: '陈嘉禾' },
    { id: 'co_1505', no: 'CHO-2026-1205', dealerId: 'dlr_1105', dealerName: '鲜丰零售区域代理有限公司', accountName: '鲜丰零售连锁有限公司', amount: 680000, status: 'CLOSED', paymentStatus: 'PAID', orderDate: dateOffset(-40), expectedDate: dateOffset(-20), lineCount: 4, owner: '孙域' },
    { id: 'co_1506', no: 'CHO-2026-1206', dealerId: 'dlr_1106', dealerName: '云岭教育华东代理有限公司', accountName: '云岭教育科技集团', amount: 260000, status: 'CANCELLED', paymentStatus: 'UNPAID', orderDate: dateOffset(-18), expectedDate: dateOffset(-2), lineCount: 2, owner: '赵一诺' },
    { id: 'co_1507', no: 'CHO-2026-1207', dealerId: 'dlr_1107', dealerName: '南方物流华南服务商', accountName: '南方物流集团有限公司', amount: 340000, status: 'SHIPPED', paymentStatus: 'PARTIALLY_PAID', orderDate: dateOffset(-11), expectedDate: dateOffset(3), lineCount: 3, owner: '孙域' },
    { id: 'co_1508', no: 'CHO-2026-1208', dealerId: 'dlr_1101', dealerName: '华东智造数字科技有限公司', accountName: '新岭能源集团股份有限公司', amount: 920000, status: 'CONFIRMED', paymentStatus: 'UNPAID', orderDate: dateOffset(-2), expectedDate: dateOffset(16), lineCount: 3, owner: '林清' },
    { id: 'co_1509', no: 'CHO-2026-1209', dealerId: 'dlr_1102', dealerName: '云启华北信息技术服务有限公司', accountName: '星海传媒股份有限公司', amount: 380000, status: 'SUBMITTED', paymentStatus: 'UNPAID', orderDate: dateOffset(-1), expectedDate: dateOffset(20), lineCount: 2, owner: '周牧' },
    { id: 'co_1510', no: 'CHO-2026-1210', dealerId: 'dlr_1104', dealerName: '北方能源数字化服务联盟', accountName: '北方能源控股集团', amount: 1520000, status: 'CONFIRMED', paymentStatus: 'PARTIALLY_PAID', orderDate: dateOffset(-6), expectedDate: dateOffset(9), lineCount: 6, owner: '林清' },
    { id: 'co_1511', no: 'CHO-2026-1211', dealerId: 'dlr_1103', dealerName: '恒泰医疗渠道服务（上海）有限公司', accountName: '恒美医疗连锁', amount: 190000, status: 'RECEIVED', paymentStatus: 'PAID', orderDate: dateOffset(-32), expectedDate: dateOffset(-18), lineCount: 2, owner: '陈嘉禾' },
    { id: 'co_1512', no: 'CHO-2026-1212', dealerId: 'dlr_1105', dealerName: '鲜丰零售区域代理有限公司', accountName: '鲜丰零售连锁有限公司', amount: 540000, status: 'SUBMITTED', paymentStatus: 'UNPAID', orderDate: dateOffset(-2), expectedDate: dateOffset(15), lineCount: 4, owner: '孙域' }
  ]

  const inventory = [
    {
      id: 'ci_1601', dealerId: 'dlr_1101', dealerName: '华东智造数字科技有限公司', period: '2026-11', reportedAt: offset(-18), status: 'CONFIRMED',
      skuCount: 4, totalQuantity: 46, totalValue: 1860000, turnoverDays: 38,
      items: [
        { sku: 'SKU-HUB-ENT', name: '丰麟云枢企业版许可', quantity: 12, value: 960000, lastMonthQuantity: 10 },
        { sku: 'SKU-GW-200', name: '智能网关模块', quantity: 8, value: 144000, lastMonthQuantity: 6 },
        { sku: 'SKU-EC-500', name: '边缘计算终端', quantity: 6, value: 324000, lastMonthQuantity: 8 },
        { sku: 'SKU-OA-STD', name: '协同办公标准许可', quantity: 20, value: 432000, lastMonthQuantity: 18 }
      ]
    },
    {
      id: 'ci_1602', dealerId: 'dlr_1102', dealerName: '云启华北信息技术服务有限公司', period: '2026-11', reportedAt: offset(-17), status: 'CONFIRMED',
      skuCount: 3, totalQuantity: 32, totalValue: 1240000, turnoverDays: 42,
      items: [
        { sku: 'SKU-HUB-ENT', name: '丰麟云枢企业版许可', quantity: 9, value: 720000, lastMonthQuantity: 11 },
        { sku: 'SKU-FIN-SHARE', name: '财务共享模块', quantity: 8, value: 320000, lastMonthQuantity: 7 },
        { sku: 'SKU-OA-STD', name: '协同办公标准许可', quantity: 15, value: 200000, lastMonthQuantity: 12 }
      ]
    },
    {
      id: 'ci_1603', dealerId: 'dlr_1104', dealerName: '北方能源数字化服务联盟', period: '2026-11', reportedAt: offset(-16), status: 'SUBMITTED',
      skuCount: 3, totalQuantity: 28, totalValue: 980000, turnoverDays: 35,
      items: [
        { sku: 'SKU-CON-GRP', name: '集团合并报表模块', quantity: 6, value: 480000, lastMonthQuantity: 5 },
        { sku: 'SKU-BUD-ENT', name: '全面预算模块', quantity: 10, value: 350000, lastMonthQuantity: 9 },
        { sku: 'SKU-HUB-ENT', name: '丰麟云枢企业版许可', quantity: 12, value: 150000, lastMonthQuantity: 12 }
      ]
    },
    {
      id: 'ci_1604', dealerId: 'dlr_1103', dealerName: '恒泰医疗渠道服务（上海）有限公司', period: '2026-11', reportedAt: offset(-15), status: 'CONFIRMED',
      skuCount: 3, totalQuantity: 18, totalValue: 620000, turnoverDays: 51,
      items: [
        { sku: 'SKU-QMS-GXP', name: '质量管理 GxP 模块', quantity: 5, value: 400000, lastMonthQuantity: 4 },
        { sku: 'SKU-HUB-ENT', name: '丰麟云枢企业版许可', quantity: 7, value: 140000, lastMonthQuantity: 7 },
        { sku: 'SKU-DK-USB', name: '加密狗', quantity: 6, value: 80000, lastMonthQuantity: 5 }
      ]
    },
    {
      id: 'ci_1605', dealerId: 'dlr_1105', dealerName: '鲜丰零售区域代理有限公司', period: '2026-11', reportedAt: offset(-20), status: 'LATE',
      skuCount: 2, totalQuantity: 24, totalValue: 760000, turnoverDays: 29,
      items: [
        { sku: 'SKU-MEM-ENT', name: '会员与营销模块', quantity: 14, value: 560000, lastMonthQuantity: 11 },
        { sku: 'SKU-HUB-ENT', name: '丰麟云枢企业版许可', quantity: 10, value: 200000, lastMonthQuantity: 10 }
      ]
    },
    {
      id: 'ci_1606', dealerId: 'dlr_1107', dealerName: '南方物流华南服务商', period: '2026-11', reportedAt: offset(-14), status: 'SUBMITTED',
      skuCount: 2, totalQuantity: 14, totalValue: 410000, turnoverDays: 58,
      items: [
        { sku: 'SKU-SCM-WMS', name: '供应链仓储模块', quantity: 6, value: 300000, lastMonthQuantity: 8 },
        { sku: 'SKU-HUB-ENT', name: '丰麟云枢企业版许可', quantity: 8, value: 110000, lastMonthQuantity: 8 }
      ]
    }
  ]

  return { dealers, policies, rebateRules, rebateStatements: statements, channelOrders: orders, inventoryReports: inventory }
}
