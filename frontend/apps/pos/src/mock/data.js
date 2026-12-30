// 零售 POS 演示数据：门店、收银台、商品、库存、班次、订单、促销、全渠道与对账单
// 说明：数据仅存在于 mock 传输层，界面不写死任何门店 / 收银台 / 商品；
// 演示数据可通过界面新建门店、收银台与商品订单持续扩展。
import { round2 } from '../format'

function isoAt(offsetMinutes = 0, base = new Date()) {
  const date = new Date(base.getTime() + offsetMinutes * 60000)
  const pad = value => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

function dateOnlyAt(offsetDays = 0, base = new Date()) {
  return isoAt(offsetDays * 1440, base).slice(0, 10)
}

const SKU_NAMES = {
  'SKU-1001': '手冲咖啡豆 250g · 耶加雪菲',
  'SKU-1002': '陶瓷马克杯 350ml · 雾灰',
  'SKU-1003': '智能保温杯 500ml · 曜石黑',
  'SKU-1004': '蓝牙降噪耳机 Air',
  'SKU-1005': '便携充电宝 10000mAh',
  'SKU-1006': '帆布托特包 · 原色',
  'SKU-1007': '亚麻衬衫 · 米白 M',
  'SKU-1008': '香氛蜡烛 · 雪松',
  'SKU-1009': '旅行颈枕 · 记忆棉',
  'SKU-1010': '冷萃咖啡液 6 瓶装',
  'SKU-1011': '桌面收纳盒 · 胡桃木'
}

const CATALOG = [
  { skuCode: 'SKU-1001', barcode: '6901001000011', skuName: SKU_NAMES['SKU-1001'], unit: '袋', category: '食品', listPrice: 128 },
  { skuCode: 'SKU-1002', barcode: '6901001000028', skuName: SKU_NAMES['SKU-1002'], unit: '只', category: '家居', listPrice: 69 },
  { skuCode: 'SKU-1003', barcode: '6901001000035', skuName: SKU_NAMES['SKU-1003'], unit: '只', category: '生活电器', listPrice: 239 },
  { skuCode: 'SKU-1004', barcode: '6901001000042', skuName: SKU_NAMES['SKU-1004'], unit: '副', category: '数码', listPrice: 899 },
  { skuCode: 'SKU-1005', barcode: '6901001000059', skuName: SKU_NAMES['SKU-1005'], unit: '只', category: '数码', listPrice: 159 },
  { skuCode: 'SKU-1006', barcode: '6901001000066', skuName: SKU_NAMES['SKU-1006'], unit: '只', category: '箱包', listPrice: 119 },
  { skuCode: 'SKU-1007', barcode: '6901001000073', skuName: SKU_NAMES['SKU-1007'], unit: '件', category: '服饰', listPrice: 329 },
  { skuCode: 'SKU-1008', barcode: '6901001000080', skuName: SKU_NAMES['SKU-1008'], unit: '只', category: '家居', listPrice: 189 },
  { skuCode: 'SKU-1009', barcode: '6901001000097', skuName: SKU_NAMES['SKU-1009'], unit: '只', category: '出行', listPrice: 99 },
  { skuCode: 'SKU-1010', barcode: '6901001000103', skuName: SKU_NAMES['SKU-1010'], unit: '盒', category: '食品', listPrice: 88 },
  { skuCode: 'SKU-1011', barcode: '6901001000110', skuName: SKU_NAMES['SKU-1011'], unit: '只', category: '家居', listPrice: 49 }
]

// 门店库存计划：[SKU 序号, 在手, 预留, 累计销量, 单位成本]
const STOCK_PLAN = {
  store_sh01: [
    [1, 48, 4, 132, 76], [2, 86, 2, 240, 32], [3, 22, 0, 88, 132], [4, 9, 3, 41, 620],
    [5, 60, 2, 156, 88], [6, 34, 0, 96, 58], [7, 18, 1, 52, 168], [8, 27, 2, 74, 96],
    [9, 41, 0, 63, 42], [10, 55, 3, 121, 52], [11, 72, 0, 38, 24]
  ],
  store_hz01: [
    [1, 30, 2, 88, 76], [2, 52, 0, 140, 32], [3, 14, 1, 56, 132], [4, 0, 0, 32, 620],
    [5, 28, 1, 92, 88], [6, 22, 0, 60, 58], [7, 10, 0, 31, 168], [8, 16, 1, 44, 96],
    [9, 25, 0, 38, 42], [10, 32, 2, 70, 52], [11, 46, 0, 22, 24]
  ],
  store_cd01: [
    [1, 26, 1, 64, 76], [2, 38, 0, 102, 32], [3, 12, 0, 40, 132], [4, 5, 0, 26, 620],
    [5, 19, 0, 68, 88], [6, 14, 0, 39, 58], [7, 8, 0, 21, 168], [8, 11, 0, 30, 96],
    [9, 17, 0, 28, 42], [10, 21, 0, 52, 52], [11, 33, 0, 18, 24]
  ],
  store_sz01: [
    [1, 18, 0, 44, 76], [2, 30, 0, 78, 32], [3, 9, 0, 33, 132], [4, 12, 0, 19, 620],
    [5, 24, 0, 51, 88], [6, 11, 0, 27, 58], [7, 6, 0, 15, 168], [8, 9, 0, 22, 96],
    [9, 13, 0, 20, 42], [10, 15, 0, 36, 52], [11, 27, 0, 13, 24]
  ]
}

function buildStocks(stores) {
  const stocks = []
  stores.forEach((store, storeIndex) => {
    const plan = STOCK_PLAN[store.id] || STOCK_PLAN.store_sh01
    plan.forEach(([skuIndex, onHand, reserved, sold, unitCost]) => {
      const item = CATALOG[skuIndex - 1]
      stocks.push({
        id: `stock_${store.id}_${item.skuCode}`,
        storeId: store.id,
        storeName: store.name,
        skuCode: item.skuCode,
        skuName: item.skuName,
        onHandQuantity: onHand,
        reservedQuantity: reserved,
        availableQuantity: round2(onHand - reserved),
        soldQuantity: sold,
        unitCost,
        updatedAt: isoAt(-storeIndex * 45 - 30)
      })
    })
  })
  return stocks
}

function makeLine({
  id, skuCode, quantity, unitPrice, listPrice, discountAmount = 0,
  promotionDiscountAmount = 0, refundedQuantity = 0, refundedAmount = 0, allocations = []
}) {
  const lineAmount = round2(quantity * unitPrice)
  return {
    id,
    lineNo: 0,
    skuCode,
    skuName: SKU_NAMES[skuCode] || skuCode,
    unit: (CATALOG.find(item => item.skuCode === skuCode) || {}).unit || '件',
    quantity,
    listPrice: listPrice ?? unitPrice,
    unitPrice,
    lineAmount,
    discountAmount: round2(discountAmount),
    promotionDiscountAmount: round2(promotionDiscountAmount),
    netAmount: round2(lineAmount - discountAmount - promotionDiscountAmount),
    refundedQuantity,
    refundedAmount: round2(refundedAmount),
    remark: '',
    allocations
  }
}

function makeOrder({
  id, orderNo, store, registerId, shiftId = '', memberId = '', memberName = '',
  status = 'PAID', salesChannel = 'STORE', offline = false, clientOrderNo = '',
  occurredAt, paidAt = '', syncedAt = '', lines, payments = [], refunds = []
}) {
  const orderLines = lines.map((line, index) => ({ ...line, lineNo: index + 1 }))
  const subtotalAmount = round2(orderLines.reduce((sum, line) => sum + line.lineAmount, 0))
  const promotionDiscountAmount = round2(orderLines.reduce((sum, line) => sum + line.promotionDiscountAmount, 0))
  const discountAmount = round2(orderLines.reduce((sum, line) => sum + line.discountAmount, 0))
  const totalAmount = round2(subtotalAmount - discountAmount - promotionDiscountAmount)
  const paidAmount = round2(payments.reduce((sum, item) => sum + item.amount, 0))
  const refundedAmount = round2(refunds.reduce((sum, item) => sum + item.amount, 0))
  return {
    id,
    orderNo,
    clientOrderNo,
    storeId: store.id,
    storeName: store.name,
    registerId,
    shiftId,
    memberId,
    memberName,
    status,
    statusLabel: '',
    salesChannel,
    salesChannelLabel: '',
    offline,
    subtotalAmount,
    discountAmount,
    promotionDiscountAmount,
    totalAmount,
    paidAmount,
    refundedAmount,
    currency: 'CNY',
    occurredAt,
    paidAt,
    syncedAt,
    remark: offline ? '门店网络中断期间开单，恢复后补传' : '',
    lines: orderLines,
    payments,
    refunds,
    createdAt: occurredAt,
    updatedAt: paidAt || occurredAt
  }
}

function makePayment({ id, paymentNo, method, amount, transactionNo = '', paidAt, refundedAmount = 0 }) {
  const status = refundedAmount <= 0 ? 'SUCCESS'
    : (refundedAmount >= amount ? 'REFUNDED' : 'PARTIALLY_REFUNDED')
  return {
    id,
    paymentNo,
    method,
    methodLabel: '',
    amount: round2(amount),
    status,
    statusLabel: '',
    transactionNo,
    paidAt,
    refundedAmount: round2(refundedAmount),
    remark: ''
  }
}

function makeOmniOrder({
  id, omniNo, externalOrderNo, channel, lines, status = 'ACCEPTED',
  store = null, pickupRequired = false, pickup = null, splits = [],
  receiverName = '王女士', receiverPhone = '138****6621', receiverAddress = '',
  memberName = '', occurredAt = isoAt(-120)
}) {
  const normalizedLines = lines.map((line, index) => ({
    id: `${id}_l${index + 1}`,
    lineNo: index + 1,
    skuCode: line.skuCode,
    skuName: SKU_NAMES[line.skuCode] || line.skuCode,
    quantity: line.quantity,
    unitPrice: line.unitPrice,
    amount: round2(line.quantity * line.unitPrice),
    fulfilledQuantity: line.fulfilledQuantity || 0,
    remark: ''
  }))
  const subtotalAmount = round2(normalizedLines.reduce((sum, line) => sum + line.amount, 0))
  return {
    id,
    omniNo,
    externalOrderNo,
    channelId: channel.id,
    channelCode: channel.channelCode,
    channelType: channel.channelType,
    channelTypeLabel: '',
    storeId: store ? store.id : '',
    status,
    statusLabel: '',
    memberId: memberName ? 'member_demo' : '',
    memberName,
    receiverName,
    receiverPhone,
    receiverAddress,
    subtotalAmount,
    discountAmount: 0,
    totalAmount: subtotalAmount,
    currency: 'CNY',
    pickupRequired,
    pickupCode: pickup ? pickup.pickupCode : '',
    remark: '',
    lines: normalizedLines,
    splits,
    pickup,
    createdAt: occurredAt,
    updatedAt: occurredAt
  }
}

function makeFulfillment({ id, no, orderId, splitId, store, type, status, lines }) {
  return {
    id,
    fulfillmentNo: no,
    orderId,
    splitId,
    storeId: store.id,
    storeName: store.name,
    type,
    typeLabel: '',
    status,
    statusLabel: '',
    carrier: '',
    trackingNo: '',
    fulfilledAt: '',
    lines
  }
}

export function createSeed(now = new Date()) {
  // 演示数据锚点：早于中午时锚定到当日 12:00，避免班次与订单跨营业日导致日结口径漂移
  const anchor = new Date(now)
  if (anchor.getHours() < 12) {
    anchor.setHours(12, 0, 0, 0)
  }
  const iso = (offsetMinutes = 0) => isoAt(offsetMinutes, anchor)
  const dateOnly = (offsetDays = 0) => dateOnlyAt(offsetDays, anchor)
  const yesterday = new Date(anchor)
  yesterday.setDate(yesterday.getDate() - 1)
  const yesterdayAt = (hour, minute = 0) => {
    const date = new Date(yesterday)
    date.setHours(hour, minute, 0, 0)
    return isoAt(0, date)
  }

  const stores = [
    {
      id: 'store_sh01',
      storeNo: 'SH-001',
      name: '丰麟生活 · 上海静安旗舰店',
      region: '华东 · 上海',
      address: '上海市静安区南京西路 1266 号 1F',
      contactName: '周敏',
      contactPhone: '021-6288 9012',
      status: 'ACTIVE',
      statusLabel: '',
      remark: '旗舰店 · 支持全渠道自提与即时配送',
      registerCount: 3,
      createdAt: iso(-2400 * 60),
      updatedAt: iso(-60)
    },
    {
      id: 'store_hz01',
      storeNo: 'HZ-001',
      name: '丰麟生活 · 杭州湖滨银泰店',
      region: '华东 · 杭州',
      address: '杭州市上城区延安路 258 号 B1',
      contactName: '李哲',
      contactPhone: '0571-8700 2211',
      status: 'ACTIVE',
      statusLabel: '',
      remark: '商圈店 · 自提主门店',
      registerCount: 2,
      createdAt: iso(-1800 * 60),
      updatedAt: iso(-90)
    },
    {
      id: 'store_cd01',
      storeNo: 'CD-001',
      name: '丰麟生活 · 成都太古里店',
      region: '西南 · 成都',
      address: '成都市锦江区中纱帽街 8 号 2F',
      contactName: '何雨',
      contactPhone: '028-8666 3377',
      status: 'ACTIVE',
      statusLabel: '',
      remark: '旅游商圈店 · 支持跨境自提',
      registerCount: 2,
      createdAt: iso(-1200 * 60),
      updatedAt: iso(-120)
    },
    {
      id: 'store_sz01',
      storeNo: 'SZ-001',
      name: '丰麟生活 · 深圳湾万象城店',
      region: '华南 · 深圳',
      address: '深圳市南山区科苑南路 2888 号 L1',
      contactName: '陈可',
      contactPhone: '0755-8660 1188',
      status: 'INACTIVE',
      statusLabel: '',
      remark: '门店改造中，暂停收银',
      registerCount: 1,
      createdAt: iso(-900 * 60),
      updatedAt: iso(-150)
    }
  ]

  const registers = []
  stores.forEach(store => {
    const count = store.registerCount
    for (let index = 1; index <= count; index += 1) {
      registers.push({
        id: `reg_${store.id}_${index}`,
        storeId: store.id,
        registerNo: `${store.storeNo}-${String(index).padStart(2, '0')}`,
        name: `${index} 号收银台`,
        status: store.id === 'store_sz01' ? 'INACTIVE' : 'ACTIVE',
        statusLabel: '',
        remark: index === 1 ? '主收银台 · 支持扫码枪' : '',
        createdAt: store.createdAt
      })
    }
  })

  const catalog = CATALOG.map(item => ({ ...item, unitPrice: item.listPrice }))
  const stocks = buildStocks(stores)
  const storeMap = Object.fromEntries(stores.map(store => [store.id, store]))

  const shifts = [
    {
      id: 'shift_sh01_1',
      shiftNo: `PS-${dateOnly(0).replace(/-/g, '')}-0001`,
      storeId: 'store_sh01',
      storeName: storeMap.store_sh01.name,
      registerId: 'reg_store_sh01_1',
      registerNo: 'SH-001-01',
      cashierId: 'user_chenxiao',
      cashierName: '陈晓',
      status: 'OPEN',
      statusLabel: '',
      openingCash: 500,
      cashSales: 1005.1,
      cashRefunds: 151.05,
      expectedCash: 1354.05,
      countedCash: null,
      differenceAmount: null,
      orderCount: 2,
      openedAt: iso(-260),
      closedAt: '',
      closedBy: '',
      remark: '早班'
    },
    {
      id: 'shift_sh01_2',
      shiftNo: `PS-${dateOnly(-1).replace(/-/g, '')}-0012`,
      storeId: 'store_sh01',
      storeName: storeMap.store_sh01.name,
      registerId: 'reg_store_sh01_2',
      registerNo: 'SH-001-02',
      cashierId: 'user_luyao',
      cashierName: '陆瑶',
      status: 'CLOSED',
      statusLabel: '',
      openingCash: 800,
      cashSales: 2420.5,
      cashRefunds: 0,
      expectedCash: 3220.5,
      countedCash: 3200,
      differenceAmount: -20.5,
      orderCount: 18,
      openedAt: yesterdayAt(9),
      closedAt: yesterdayAt(17),
      closedBy: '陆瑶',
      remark: '晚班长款差异已登记'
    },
    {
      id: 'shift_hz01_1',
      shiftNo: `PS-${dateOnly(0).replace(/-/g, '')}-0002`,
      storeId: 'store_hz01',
      storeName: storeMap.store_hz01.name,
      registerId: 'reg_store_hz01_1',
      registerNo: 'HZ-001-01',
      cashierId: 'user_wangqi',
      cashierName: '王琪',
      status: 'OPEN',
      statusLabel: '',
      openingCash: 300,
      cashSales: 0,
      cashRefunds: 0,
      expectedCash: 300,
      countedCash: null,
      differenceAmount: null,
      orderCount: 0,
      openedAt: iso(-180),
      closedAt: '',
      closedBy: '',
      remark: ''
    }
  ]

  const promotions = [
    {
      id: 'promo_full_15',
      campaignNo: 'PM-20261201-001',
      name: '静安店满 100 减 15',
      type: 'FULL_REDUCTION',
      typeLabel: '',
      status: 'ACTIVE',
      statusLabel: '',
      priority: 10,
      stackable: false,
      storeId: 'store_sh01',
      startAt: iso(-1440),
      endAt: iso(60 * 24 * 30),
      minAmount: 100,
      discountRate: null,
      reduceAmount: 15,
      description: '门店满减，不与其他非叠加活动共用',
      rules: [],
      createdAt: iso(-2880),
      updatedAt: iso(-1440)
    },
    {
      id: 'promo_percent_5',
      campaignNo: 'PM-20261205-002',
      name: '全场 95 折（会员日）',
      type: 'PERCENT_DISCOUNT',
      typeLabel: '',
      status: 'ACTIVE',
      statusLabel: '',
      priority: 20,
      stackable: true,
      storeId: null,
      startAt: iso(-720),
      endAt: iso(60 * 24 * 10),
      minAmount: 0,
      discountRate: 0.05,
      reduceAmount: null,
      description: '全门店叠加折扣，可与满减同享',
      rules: [],
      createdAt: iso(-2160),
      updatedAt: iso(-720)
    },
    {
      id: 'promo_coffee_rule',
      campaignNo: 'PM-20261210-003',
      name: '咖啡豆第二件 9 折',
      type: 'PERCENT_DISCOUNT',
      typeLabel: '',
      status: 'ACTIVE',
      statusLabel: '',
      priority: 30,
      stackable: true,
      storeId: null,
      startAt: iso(-360),
      endAt: iso(60 * 24 * 20),
      minAmount: 0,
      discountRate: null,
      reduceAmount: null,
      description: '指定 SKU 买满 2 件，按行金额 10% 减免',
      rules: [
        {
          id: 'rule_coffee_1',
          skuCode: 'SKU-1001',
          minQuantity: 2,
          minAmount: 0,
          discountRate: 0.1,
          reduceAmount: null
        }
      ],
      createdAt: iso(-1440),
      updatedAt: iso(-360)
    },
    {
      id: 'promo_home_50',
      campaignNo: 'PM-20261218-004',
      name: '家居满 300 减 50',
      type: 'THRESHOLD_DISCOUNT',
      typeLabel: '',
      status: 'DRAFT',
      statusLabel: '',
      priority: 5,
      stackable: false,
      storeId: null,
      startAt: iso(-60),
      endAt: iso(60 * 24 * 15),
      minAmount: 300,
      discountRate: null,
      reduceAmount: 50,
      description: '家居品类门槛促销，发布后生效',
      rules: [
        {
          id: 'rule_home_1',
          skuCode: 'SKU-1008',
          minQuantity: 1,
          minAmount: 189,
          discountRate: null,
          reduceAmount: 50
        }
      ],
      createdAt: iso(-120),
      updatedAt: iso(-120)
    },
    {
      id: 'promo_expired',
      campaignNo: 'PM-20261001-005',
      name: '国庆满 200 减 30（已结束）',
      type: 'FULL_REDUCTION',
      typeLabel: '',
      status: 'EXPIRED',
      statusLabel: '',
      priority: 10,
      stackable: false,
      storeId: null,
      startAt: iso(-60 * 24 * 80),
      endAt: iso(-60 * 24 * 70),
      minAmount: 200,
      discountRate: null,
      reduceAmount: 30,
      description: '历史活动，仅用于列表展示',
      rules: [],
      createdAt: iso(-60 * 24 * 90),
      updatedAt: iso(-60 * 24 * 70)
    }
  ]

  const orders = [
    makeOrder({
      id: 'pos_order_1',
      orderNo: `SO-${dateOnly(0).replace(/-/g, '')}-0001`,
      store: storeMap.store_sh01,
      registerId: 'reg_store_sh01_1',
      shiftId: 'shift_sh01_1',
      memberId: 'member_1001',
      memberName: '张岚',
      occurredAt: iso(-96),
      paidAt: iso(-94),
      lines: [
        makeLine({
          id: 'pos_order_1_l1', skuCode: 'SKU-1001', quantity: 2, unitPrice: 128, listPrice: 128,
          promotionDiscountAmount: 22.55, allocations: [
            { campaignId: 'promo_percent_5', campaignName: '全场 95 折（会员日）', ruleId: null, discountAmount: 12.8 },
            { campaignId: 'promo_full_15', campaignName: '静安店满 100 减 15', ruleId: null, discountAmount: 9.75 }
          ]
        }),
        makeLine({
          id: 'pos_order_1_l2', skuCode: 'SKU-1002', quantity: 2, unitPrice: 69, listPrice: 69,
          promotionDiscountAmount: 12.15, allocations: [
            { campaignId: 'promo_percent_5', campaignName: '全场 95 折（会员日）', ruleId: null, discountAmount: 6.9 },
            { campaignId: 'promo_full_15', campaignName: '静安店满 100 减 15', ruleId: null, discountAmount: 5.25 }
          ]
        })
      ],
      payments: [
        makePayment({
          id: 'pay_1', paymentNo: 'PAY-20261220-0001', method: 'WECHAT', amount: 359.3,
          transactionNo: 'WX202612200001', paidAt: iso(-94)
        })
      ]
    }),
    makeOrder({
      id: 'pos_order_2',
      orderNo: `SO-${dateOnly(0).replace(/-/g, '')}-0002`,
      store: storeMap.store_sh01,
      registerId: 'reg_store_sh01_1',
      shiftId: 'shift_sh01_1',
      memberId: 'member_1002',
      memberName: '许洋',
      status: 'PARTIALLY_REFUNDED',
      occurredAt: iso(-64),
      paidAt: iso(-63),
      lines: [
        makeLine({
          id: 'pos_order_2_l1', skuCode: 'SKU-1004', quantity: 1, unitPrice: 899, listPrice: 899,
          promotionDiscountAmount: 44.95, allocations: [
            { campaignId: 'promo_percent_5', campaignName: '全场 95 折（会员日）', ruleId: null, discountAmount: 44.95 }
          ]
        }),
        makeLine({
          id: 'pos_order_2_l2', skuCode: 'SKU-1005', quantity: 1, unitPrice: 159, listPrice: 159,
          promotionDiscountAmount: 7.95, refundedQuantity: 1, refundedAmount: 151.05,
          allocations: [
            { campaignId: 'promo_percent_5', campaignName: '全场 95 折（会员日）', ruleId: null, discountAmount: 7.95 }
          ]
        })
      ],
      payments: [
        makePayment({
          id: 'pay_2', paymentNo: 'PAY-20261220-0002', method: 'CASH', amount: 1005.1,
          transactionNo: '', paidAt: iso(-63), refundedAmount: 151.05
        })
      ],
      refunds: [
        {
          id: 'refund_1',
          refundNo: `RF-${dateOnly(0).replace(/-/g, '')}-0001`,
          orderId: 'pos_order_2',
          paymentId: 'pay_2',
          amount: 151.05,
          reason: '顾客现场退货，包装完好',
          status: 'COMPLETED',
          operatorId: 'user_chenxiao',
          operatorName: '陈晓',
          refundedAt: iso(-40),
          lines: [
            {
              id: 'refund_1_l1',
              orderLineId: 'pos_order_2_l2',
              skuCode: 'SKU-1005',
              skuName: SKU_NAMES['SKU-1005'],
              quantity: 1,
              amount: 151.05
            }
          ]
        }
      ]
    }),
    makeOrder({
      id: 'pos_order_3',
      orderNo: `SO-${dateOnly(0).replace(/-/g, '')}-0003`,
      store: storeMap.store_hz01,
      registerId: 'reg_store_hz01_1',
      shiftId: 'shift_hz01_1',
      status: 'PENDING_PAYMENT',
      occurredAt: iso(-32),
      lines: [
        makeLine({
          id: 'pos_order_3_l1', skuCode: 'SKU-1003', quantity: 1, unitPrice: 239, listPrice: 239,
          promotionDiscountAmount: 11.95, allocations: [
            { campaignId: 'promo_percent_5', campaignName: '全场 95 折（会员日）', ruleId: null, discountAmount: 11.95 }
          ]
        })
      ]
    }),
    makeOrder({
      id: 'pos_order_4',
      orderNo: `SO-${dateOnly(-1).replace(/-/g, '')}-0018`,
      store: storeMap.store_sh01,
      registerId: 'reg_store_sh01_2',
      shiftId: 'shift_sh01_2',
      status: 'PAID',
      occurredAt: yesterdayAt(15),
      paidAt: yesterdayAt(15, 2),
      lines: [
        makeLine({
          id: 'pos_order_4_l1', skuCode: 'SKU-1008', quantity: 1, unitPrice: 189, listPrice: 189,
          promotionDiscountAmount: 9.84, allocations: [
            { campaignId: 'promo_full_15', campaignName: '静安店满 100 减 15', ruleId: null, discountAmount: 9.84 }
          ]
        }),
        makeLine({
          id: 'pos_order_4_l2', skuCode: 'SKU-1009', quantity: 1, unitPrice: 99, listPrice: 99,
          promotionDiscountAmount: 5.16, allocations: [
            { campaignId: 'promo_full_15', campaignName: '静安店满 100 减 15', ruleId: null, discountAmount: 5.16 }
          ]
        })
      ],
      payments: [
        makePayment({
          id: 'pay_4', paymentNo: 'PAY-20261219-0018', method: 'CASH', amount: 273,
          transactionNo: '', paidAt: yesterdayAt(15, 2)
        })
      ]
    }),
    makeOrder({
      id: 'pos_order_5',
      orderNo: `SO-${dateOnly(0).replace(/-/g, '')}-0004`,
      store: storeMap.store_cd01,
      registerId: 'reg_store_cd01_1',
      shiftId: '',
      status: 'PAID',
      offline: true,
      clientOrderNo: 'OFF-CD01-20261220-0007',
      salesChannel: 'STORE',
      occurredAt: iso(-22),
      paidAt: iso(-21),
      syncedAt: iso(-8),
      lines: [
        makeLine({
          id: 'pos_order_5_l1', skuCode: 'SKU-1006', quantity: 1, unitPrice: 119, listPrice: 119,
          promotionDiscountAmount: 5.95, allocations: [
            { campaignId: 'promo_percent_5', campaignName: '全场 95 折（会员日）', ruleId: null, discountAmount: 5.95 }
          ]
        }),
        makeLine({
          id: 'pos_order_5_l2', skuCode: 'SKU-1010', quantity: 2, unitPrice: 88, listPrice: 88,
          promotionDiscountAmount: 8.8, allocations: [
            { campaignId: 'promo_percent_5', campaignName: '全场 95 折（会员日）', ruleId: null, discountAmount: 8.8 }
          ]
        })
      ],
      payments: [
        makePayment({
          id: 'pay_5', paymentNo: 'PAY-20261220-0005', method: 'ALIPAY', amount: 280.25,
          transactionNo: 'ALI202612209887', paidAt: iso(-21)
        })
      ]
    })
  ]

  const channels = [
    {
      id: 'ch_tmall', channelCode: 'TMALL', channelName: '天猫旗舰店', channelType: 'THIRD_PARTY',
      channelTypeLabel: '', status: 'ACTIVE', statusLabel: '', remark: '订单每 5 分钟拉取',
      createdAt: iso(-60 * 24 * 200)
    },
    {
      id: 'ch_miniapp', channelCode: 'MINIAPP', channelName: '丰麟云小程序', channelType: 'PICKUP',
      channelTypeLabel: '', status: 'ACTIVE', statusLabel: '', remark: '支持门店自提',
      createdAt: iso(-60 * 24 * 160)
    },
    {
      id: 'ch_douyin', channelCode: 'DOUYIN', channelName: '抖音小店', channelType: 'THIRD_PARTY',
      channelTypeLabel: '', status: 'ACTIVE', statusLabel: '', remark: '直播订单接入',
      createdAt: iso(-60 * 24 * 90)
    },
    {
      id: 'ch_meituan', channelCode: 'MEITUAN', channelName: '美团闪购', channelType: 'DELIVERY',
      channelTypeLabel: '', status: 'ACTIVE', statusLabel: '', remark: '3 公里即时配送',
      createdAt: iso(-60 * 24 * 60)
    }
  ]
  const channelMap = Object.fromEntries(channels.map(item => [item.channelCode, item]))

  const split1 = {
    id: 'split_1',
    splitNo: `SP-${dateOnly(0).replace(/-/g, '')}-0001`,
    orderId: 'omni_order_2',
    storeId: 'store_sh01',
    storeName: storeMap.store_sh01.name,
    status: 'FULFILLING',
    statusLabel: '履约中',
    totalAmount: 256,
    fulfillments: [
      makeFulfillment({
        id: 'ful_1',
        no: `FF-${dateOnly(0).replace(/-/g, '')}-0001`,
        orderId: 'omni_order_2',
        splitId: 'split_1',
        store: storeMap.store_sh01,
        type: 'SHIP',
        status: 'RESERVED',
        lines: [{ id: 'ful_1_l1', orderLineId: 'omni_order_2_l1', skuCode: 'SKU-1001', quantity: 2 }]
      })
    ]
  }

  const split2a = {
    id: 'split_2a',
    splitNo: `SP-${dateOnly(0).replace(/-/g, '')}-0002`,
    orderId: 'omni_order_3',
    storeId: 'store_sh01',
    storeName: storeMap.store_sh01.name,
    status: 'FULFILLING',
    statusLabel: '履约中',
    totalAmount: 239,
    fulfillments: [
      makeFulfillment({
        id: 'ful_2a',
        no: `FF-${dateOnly(0).replace(/-/g, '')}-0002`,
        orderId: 'omni_order_3',
        splitId: 'split_2a',
        store: storeMap.store_sh01,
        type: 'PICKUP',
        status: 'RESERVED',
        lines: [{ id: 'ful_2a_l1', orderLineId: 'omni_order_3_l1', skuCode: 'SKU-1003', quantity: 1 }]
      })
    ]
  }
  const split2b = {
    id: 'split_2b',
    splitNo: `SP-${dateOnly(0).replace(/-/g, '')}-0003`,
    orderId: 'omni_order_3',
    storeId: 'store_hz01',
    storeName: storeMap.store_hz01.name,
    status: 'FULFILLING',
    statusLabel: '履约中',
    totalAmount: 138,
    fulfillments: [
      makeFulfillment({
        id: 'ful_2b',
        no: `FF-${dateOnly(0).replace(/-/g, '')}-0003`,
        orderId: 'omni_order_3',
        splitId: 'split_2b',
        store: storeMap.store_hz01,
        type: 'PICKUP',
        status: 'RESERVED',
        lines: [{ id: 'ful_2b_l1', orderLineId: 'omni_order_3_l2', skuCode: 'SKU-1002', quantity: 2 }]
      })
    ]
  }

  const omniOrders = [
    makeOmniOrder({
      id: 'omni_order_1',
      omniNo: `OM-${dateOnly(0).replace(/-/g, '')}-0001`,
      externalOrderNo: 'MP-20261220-0091',
      channel: channelMap.MINIAPP,
      pickupRequired: true,
      pickup: {
        id: 'pickup_1', pickupCode: 'PK-8842', status: 'PENDING', statusLabel: '',
        verifiedAt: '', verifiedBy: '', remark: ''
      },
      memberName: '李女士',
      receiverAddress: '到店自提',
      occurredAt: iso(-70),
      lines: [
        { skuCode: 'SKU-1004', quantity: 1, unitPrice: 899 },
        { skuCode: 'SKU-1002', quantity: 1, unitPrice: 69 }
      ]
    }),
    makeOmniOrder({
      id: 'omni_order_2',
      omniNo: `OM-${dateOnly(0).replace(/-/g, '')}-0002`,
      externalOrderNo: 'TM2026122000123',
      channel: channelMap.TMALL,
      status: 'ROUTED',
      store: storeMap.store_sh01,
      receiverName: '赵先生',
      receiverPhone: '137****2190',
      receiverAddress: '上海市黄浦区西藏中路 168 号 12 楼',
      occurredAt: iso(-150),
      lines: [{ skuCode: 'SKU-1001', quantity: 2, unitPrice: 128 }],
      splits: [split1]
    }),
    makeOmniOrder({
      id: 'omni_order_3',
      omniNo: `OM-${dateOnly(0).replace(/-/g, '')}-0003`,
      externalOrderNo: 'MP-20261220-0088',
      channel: channelMap.MINIAPP,
      status: 'SPLIT',
      pickupRequired: true,
      pickup: {
        id: 'pickup_3', pickupCode: 'PK-9017', status: 'PENDING', statusLabel: '',
        verifiedAt: '', verifiedBy: '', remark: ''
      },
      memberName: '孙先生',
      receiverAddress: '到店自提',
      occurredAt: iso(-220),
      lines: [
        { skuCode: 'SKU-1003', quantity: 1, unitPrice: 239 },
        { skuCode: 'SKU-1002', quantity: 2, unitPrice: 69 }
      ],
      splits: [split2a, split2b]
    }),
    makeOmniOrder({
      id: 'omni_order_4',
      omniNo: `OM-${dateOnly(-1).replace(/-/g, '')}-0019`,
      externalOrderNo: 'DY-20261219-7712',
      channel: channelMap.DOUYIN,
      status: 'FULFILLED',
      store: storeMap.store_hz01,
      receiverName: '钱女士',
      receiverPhone: '139****7781',
      receiverAddress: '杭州市西湖区文三路 90 号',
      occurredAt: iso(-1450),
      lines: [{ skuCode: 'SKU-1008', quantity: 1, unitPrice: 189, fulfilledQuantity: 1 }],
      splits: [
        {
          id: 'split_4',
          splitNo: `SP-${dateOnly(-1).replace(/-/g, '')}-0011`,
          orderId: 'omni_order_4',
          storeId: 'store_hz01',
          storeName: storeMap.store_hz01.name,
          status: 'FULFILLED',
          statusLabel: '已完成',
          totalAmount: 189,
          fulfillments: [
            {
              ...makeFulfillment({
                id: 'ful_4',
                no: `FF-${dateOnly(-1).replace(/-/g, '')}-0011`,
                orderId: 'omni_order_4',
                splitId: 'split_4',
                store: storeMap.store_hz01,
                type: 'SHIP',
                status: 'SHIPPED',
                lines: [{ id: 'ful_4_l1', orderLineId: 'omni_order_4_l1', skuCode: 'SKU-1008', quantity: 1 }]
              }),
              carrier: '顺丰速运',
              trackingNo: 'SF1234567890',
              fulfilledAt: iso(-1400)
            }
          ]
        }
      ]
    })
  ]

  const recons = [
    {
      id: 'recon_1',
      reconNo: `RC-${dateOnly(0).replace(/-/g, '')}-0001`,
      storeId: 'store_sh01',
      storeName: storeMap.store_sh01.name,
      businessDate: dateOnly(0),
      status: 'DRAFT',
      statusLabel: '',
      lineCount: 3,
      systemQuantity: 0,
      channelQuantity: 0,
      diffQuantity: 0,
      diffAmount: 0,
      remark: '渠道盘点差异待确认',
      createdBy: '陈晓',
      createdAt: iso(-55),
      confirmedAt: '',
      confirmedBy: '',
      lines: []
    },
    {
      id: 'recon_2',
      reconNo: `RC-${dateOnly(-2).replace(/-/g, '')}-0008`,
      storeId: 'store_hz01',
      storeName: storeMap.store_hz01.name,
      businessDate: dateOnly(-2),
      status: 'CONFIRMED',
      statusLabel: '',
      lineCount: 2,
      systemQuantity: 0,
      channelQuantity: 0,
      diffQuantity: 0,
      diffAmount: 0,
      remark: '差异已回写并复核',
      createdBy: '王琪',
      createdAt: iso(-60 * 24 * 2),
      confirmedAt: iso(-60 * 24 * 2 + 120),
      confirmedBy: '李哲',
      lines: []
    }
  ]

  // 对账单行：以库存为系统口径，渠道数量制造可解释差异
  const reconPlan = {
    recon_1: [
      { skuCode: 'SKU-1002', channelQuantity: 84, reason: '门店盘点少 2 件' },
      { skuCode: 'SKU-1006', channelQuantity: 35, reason: '渠道退货入库 1 件' },
      { skuCode: 'SKU-1009', channelQuantity: 41, reason: '盘平' }
    ],
    recon_2: [
      { skuCode: 'SKU-1001', channelQuantity: 29, reason: '渠道盘点少 1 件' },
      { skuCode: 'SKU-1011', channelQuantity: 46, reason: '盘平' }
    ]
  }
  recons.forEach(recon => {
    recon.lines = (reconPlan[recon.id] || []).map((plan, index) => {
      const stock = stocks.find(item => item.storeId === recon.storeId && item.skuCode === plan.skuCode)
      const systemQuantity = stock ? stock.onHandQuantity : 0
      const unitCost = stock ? stock.unitCost : 0
      const diffQuantity = round2(plan.channelQuantity - systemQuantity)
      return {
        id: `${recon.id}_l${index + 1}`,
        skuCode: plan.skuCode,
        skuName: SKU_NAMES[plan.skuCode] || plan.skuCode,
        systemQuantity,
        channelQuantity: plan.channelQuantity,
        diffQuantity,
        unitCost,
        diffAmount: round2(diffQuantity * unitCost),
        reason: plan.reason
      }
    })
    recon.lineCount = recon.lines.length
    recon.systemQuantity = round2(recon.lines.reduce((sum, line) => sum + line.systemQuantity, 0))
    recon.channelQuantity = round2(recon.lines.reduce((sum, line) => sum + line.channelQuantity, 0))
    recon.diffQuantity = round2(recon.channelQuantity - recon.systemQuantity)
    recon.diffAmount = round2(recon.lines.reduce((sum, line) => sum + line.diffAmount, 0))
  })

  const daycloses = [
    {
      id: 'dayclose_1',
      daycloseNo: `DC-${dateOnly(-1).replace(/-/g, '')}-001`,
      storeId: 'store_sh01',
      storeName: storeMap.store_sh01.name,
      businessDate: dateOnly(-1),
      orderCount: 18,
      grossAmount: 9860.4,
      discountAmount: 412.3,
      refundAmount: 151.05,
      netAmount: 9297.05,
      cashAmount: 3220.5,
      nonCashAmount: 6076.55,
      openingCash: 800,
      expectedCash: 3220.5,
      countedCash: 3200,
      differenceAmount: -20.5,
      status: 'CLOSED',
      closedBy: '陆瑶',
      closedAt: yesterdayAt(18),
      remark: '晚班日结'
    }
  ]

  return {
    stores,
    registers,
    catalog,
    stocks,
    shifts,
    orders,
    promotions,
    channels,
    omniOrders,
    recons,
    daycloses,
    sequence: {
      store: 4,
      register: 20,
      order: 5,
      payment: 5,
      refund: 1,
      shift: 4,
      promotion: 5,
      omni: 4,
      recon: 2,
      dayclose: 1
    }
  }
}

export { CATALOG, SKU_NAMES }
