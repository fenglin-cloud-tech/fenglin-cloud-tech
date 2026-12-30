// 订单履约与会员营销演示数据：与客户、报价、合同、发票共享同一租户主数据
// 仅在 mock 模式使用；真实模式由 /api/crm/** 返回并经 backend.js 适配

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

function orderLines(prefix, amount, taxRate = 0.06) {
  const net = round2(amount / (1 + taxRate))
  const first = round2(net * 0.72)
  return [
    {
      id: `${prefix}_l1`,
      itemName: '丰麟云枢 · 平台订阅与许可',
      spec: '企业版 / 年',
      unit: '套',
      quantity: 1,
      unitPrice: first,
      discountRate: 0
    },
    {
      id: `${prefix}_l2`,
      itemName: '实施交付与上线支持',
      spec: '人天 × 30',
      unit: '项',
      quantity: 1,
      unitPrice: round2(net - first),
      discountRate: 0
    }
  ]
}

function linesFromQuote(quote) {
  return (quote?.lines || []).map((line, index) => ({
    id: `${quote.id}_ol${index + 1}`,
    itemName: line.itemName,
    spec: line.spec || '',
    unit: line.unit || '项',
    quantity: Number(line.quantity || 1),
    unitPrice: Number(line.unitPrice || 0),
    discountRate: Number(line.discountRate || 0)
  }))
}

function quoteTotal(quote) {
  const net = (quote?.lines || []).reduce(
    (total, line) => total + Number(line.quantity || 1) * Number(line.unitPrice || 0)
      * (1 - Number(line.discountRate || 0)),
    0
  )
  return round2(net * (1 + Number(quote?.taxRate || 0)))
}

function accountNameOf(accounts, id) {
  return accounts.find(item => item.id === id)?.name || ''
}

export function createCommerceSeed({ accounts = [], quotes = [], contracts = [] } = {}) {
  const quoteById = new Map(quotes.map(item => [item.id, item]))
  const contractById = new Map(contracts.map(item => [item.id, item]))

  const quote4004 = quoteById.get('quo_4004')
  const quote4003 = quoteById.get('quo_4003')
  const contract5001 = contractById.get('ctr_5001')
  const contract5003 = contractById.get('ctr_5003')
  const contract5004 = contractById.get('ctr_5004')
  const contract5005 = contractById.get('ctr_5005')

  const orders = [
    {
      id: 'ord_7001',
      no: 'SO-2026-0701',
      name: '星汇零售 · 门店运营协同增购订单',
      accountId: 'acc_1005',
      accountName: accountNameOf(accounts, 'acc_1005'),
      source: 'QUOTE',
      quoteId: 'quo_4004',
      contractId: '',
      status: 'PENDING_CONFIRM',
      paymentStatus: 'UNPAID',
      owner: '孙域',
      taxRate: 0.06,
      amount: quote4004 ? quoteTotal(quote4004) : 428600,
      paidAmount: 0,
      orderDate: dateOffset(-2),
      expectedDeliveryDate: dateOffset(12),
      contactName: '麦子豪',
      contactPhone: '137-5566-1100',
      shippingAddress: '广东省广州市天河区体育西路 103 号 星汇总部 8 层',
      lines: quote4004 ? linesFromQuote(quote4004) : orderLines('ord_7001', 428600),
      shipments: [],
      returns: [],
      invoiceIds: [],
      remark: '由报价 QUO-2026-0304 转入，客户要求分两批配送至区域仓。',
      createdAt: offset(-2, 10),
      updatedAt: offset(-2, 10)
    },
    {
      id: 'ord_7002',
      no: 'SO-2026-0702',
      name: '云启信息 · 合同域独立部署交付订单',
      accountId: 'acc_1002',
      accountName: accountNameOf(accounts, 'acc_1002'),
      source: 'CONTRACT',
      quoteId: '',
      contractId: 'ctr_5001',
      status: 'SHIPPED',
      paymentStatus: 'PARTIAL',
      owner: '周牧',
      taxRate: 0.06,
      amount: contract5001?.amount || 499200,
      paidAmount: 166400,
      orderDate: dateOffset(-30),
      expectedDeliveryDate: dateOffset(2),
      contactName: '贺知远',
      contactPhone: '136-1188-2044',
      shippingAddress: '北京市海淀区上地十街 10 号院 3 号楼 云启信息机房',
      lines: orderLines('ord_7002', contract5001?.amount || 499200),
      shipments: [
        {
          id: 'shp_7002_1',
          no: 'SHIP-2026-0621',
          carrier: '顺丰速运',
          trackingNo: 'SF13982647021',
          quantity: 1,
          receiver: '贺知远',
          shippedAt: offset(-3, 14),
          signedAt: '',
          status: 'IN_TRANSIT',
          note: '私有化部署介质与许可文件，签收需核对封条。'
        }
      ],
      returns: [],
      invoiceIds: ['inv_6003', 'inv_6004'],
      remark: '按合同 Ctr-2026-0501 履约，首期款已到账。',
      createdAt: offset(-32, 9),
      updatedAt: offset(-3, 14)
    },
    {
      id: 'ord_7003',
      no: 'SO-2025-0688',
      name: '华东智造 · 智能工厂一期扩容订单',
      accountId: 'acc_1001',
      accountName: accountNameOf(accounts, 'acc_1001'),
      source: 'CONTRACT',
      quoteId: '',
      contractId: 'ctr_5003',
      status: 'PARTIALLY_SHIPPED',
      paymentStatus: 'OVERDUE',
      owner: '林清',
      taxRate: 0.06,
      amount: contract5003?.amount || 2340000,
      paidAmount: 1170000,
      orderDate: dateOffset(-88),
      expectedDeliveryDate: dateOffset(-5),
      contactName: '徐立群',
      contactPhone: '138-0013-8001',
      shippingAddress: '江苏省苏州市工业园区星湖街 328 号 华东智造数据中心',
      lines: orderLines('ord_7003', contract5003?.amount || 2340000),
      shipments: [
        {
          id: 'shp_7003_1',
          no: 'SHIP-2025-0918',
          carrier: '德邦物流',
          trackingNo: 'DP8820147733',
          quantity: 1,
          receiver: '沈珂',
          shippedAt: offset(-60, 10),
          signedAt: offset(-55, 15),
          status: 'SIGNED',
          note: '一期扩容服务器与网络设备已签收。'
        },
        {
          id: 'shp_7003_2',
          no: 'SHIP-2026-0106',
          carrier: '德邦物流',
          trackingNo: 'DP8820175904',
          quantity: 1,
          receiver: '沈珂',
          shippedAt: offset(-8, 9),
          signedAt: '',
          status: 'IN_TRANSIT',
          note: '二期边缘节点设备，预计本周送达。'
        }
      ],
      returns: [],
      invoiceIds: ['inv_6001', 'inv_6002'],
      remark: '二期首款逾期 10 天，已发送催收提醒。',
      createdAt: offset(-90, 9),
      updatedAt: offset(-8, 9)
    },
    {
      id: 'ord_7004',
      no: 'SO-2026-0703',
      name: '恒泰医疗 · GxP 合规工作台试点订单',
      accountId: 'acc_1003',
      accountName: accountNameOf(accounts, 'acc_1003'),
      source: 'MANUAL',
      quoteId: '',
      contractId: '',
      status: 'CONFIRMED',
      paymentStatus: 'UNPAID',
      owner: '陈嘉禾',
      taxRate: 0.06,
      amount: 186000,
      paidAmount: 0,
      orderDate: dateOffset(-6),
      expectedDeliveryDate: dateOffset(9),
      contactName: '姜文渊',
      contactPhone: '139-2211-6600',
      shippingAddress: '上海市浦东新区张江高科技园区科苑路 88 号',
      lines: orderLines('ord_7004', 186000),
      shipments: [],
      returns: [],
      invoiceIds: [],
      remark: '试点 50 用户，需随货提供等保三级与 GxP 合规说明。',
      createdAt: offset(-6, 11),
      updatedAt: offset(-4, 10)
    },
    {
      id: 'ord_7005',
      no: 'SO-2025-0652',
      name: '长风物流 · 2026 年度平台服务订单',
      accountId: 'acc_1006',
      accountName: accountNameOf(accounts, 'acc_1006'),
      source: 'CONTRACT',
      quoteId: '',
      contractId: 'ctr_5004',
      status: 'RECEIVED',
      paymentStatus: 'OVERDUE',
      owner: '周牧',
      taxRate: 0.06,
      amount: contract5004?.amount || 880000,
      paidAmount: 640000,
      orderDate: dateOffset(-350),
      expectedDeliveryDate: dateOffset(-340),
      contactName: '伍承志',
      contactPhone: '136-7788-2200',
      shippingAddress: '湖北省武汉市东西湖区临空港大道 66 号 信息中心',
      lines: orderLines('ord_7005', contract5004?.amount || 880000),
      shipments: [
        {
          id: 'shp_7005_1',
          no: 'SHIP-2025-1120',
          carrier: '京东物流',
          trackingNo: 'JD00923847561',
          quantity: 1,
          receiver: '伍承志',
          shippedAt: offset(-348, 10),
          signedAt: offset(-342, 16),
          status: 'SIGNED',
          note: '年度许可与实施资料已签收。'
        }
      ],
      returns: [],
      invoiceIds: ['inv_6005', 'inv_6006'],
      remark: '合同即将到期，续约商机已进入谈判。',
      createdAt: offset(-352, 9),
      updatedAt: offset(-342, 16)
    },
    {
      id: 'ord_7006',
      no: 'SO-2026-0704',
      name: '鼎盛能源 · 集团管控 POC 服务订单',
      accountId: 'acc_1004',
      accountName: accountNameOf(accounts, 'acc_1004'),
      source: 'MANUAL',
      quoteId: '',
      contractId: '',
      status: 'COMPLETED',
      paymentStatus: 'PAID',
      owner: '赵一诺',
      taxRate: 0.06,
      amount: 320000,
      paidAmount: 320000,
      orderDate: dateOffset(-52),
      expectedDeliveryDate: dateOffset(-30),
      contactName: '韩立',
      contactPhone: '133-9911-2200',
      shippingAddress: '陕西省西安市高新区锦业路 1 号 数字化办公室',
      lines: orderLines('ord_7006', 320000),
      shipments: [
        {
          id: 'shp_7006_1',
          no: 'SHIP-2026-0412',
          carrier: '专车配送',
          trackingNo: 'POC-XA-0412',
          quantity: 1,
          receiver: '韩立',
          shippedAt: offset(-40, 9),
          signedAt: offset(-38, 14),
          status: 'SIGNED',
          note: 'POC 环境与压测报告交付完成。'
        }
      ],
      returns: [],
      invoiceIds: [],
      remark: 'POC 验收通过，集团框架协议另行签署。',
      createdAt: offset(-55, 10),
      updatedAt: offset(-29, 16)
    },
    {
      id: 'ord_7007',
      no: 'SO-2026-0691',
      name: '明德教育 · 校区行政协同试用订单',
      accountId: 'acc_1007',
      accountName: accountNameOf(accounts, 'acc_1007'),
      source: 'MANUAL',
      quoteId: '',
      contractId: '',
      status: 'RETURNED',
      paymentStatus: 'PARTIAL',
      owner: '陈嘉禾',
      taxRate: 0.06,
      amount: 68000,
      paidAmount: 30000,
      orderDate: dateOffset(-34),
      expectedDeliveryDate: dateOffset(-20),
      contactName: '苏晴',
      contactPhone: '138-9900-4400',
      shippingAddress: '四川省成都市高新区天府三街 199 号 明德教育总部',
      lines: orderLines('ord_7007', 68000),
      shipments: [
        {
          id: 'shp_7007_1',
          no: 'SHIP-2026-0509',
          carrier: '顺丰速运',
          trackingNo: 'SF13882019467',
          quantity: 1,
          receiver: '苏晴',
          shippedAt: offset(-26, 11),
          signedAt: offset(-23, 15),
          status: 'SIGNED',
          note: '试用账号与操作手册交付。'
        }
      ],
      returns: [
        {
          id: 'ret_7007_1',
          no: 'RTN-2026-0032',
          reason: '试用范围与校区实际流程不匹配，申请退订',
          quantity: 1,
          amount: 68000,
          status: 'COMPLETED',
          at: offset(-12, 10),
          note: '已扣除实施人天成本，剩余款项原路退回。'
        }
      ],
      invoiceIds: [],
      remark: '试用结束退订，保留 2027 年 Q1 复购跟进。',
      createdAt: offset(-36, 9),
      updatedAt: offset(-12, 10)
    },
    {
      id: 'ord_7008',
      no: 'SO-2026-0698',
      name: '鼎盛能源 · 集团统一管控框架订单',
      accountId: 'acc_1004',
      accountName: accountNameOf(accounts, 'acc_1004'),
      source: 'QUOTE',
      quoteId: 'quo_4003',
      contractId: 'ctr_5002',
      status: 'CONFIRMED',
      paymentStatus: 'UNPAID',
      owner: '赵一诺',
      taxRate: 0.06,
      amount: quote4003 ? quoteTotal(quote4003) : 1917600,
      paidAmount: 0,
      orderDate: dateOffset(-7),
      expectedDeliveryDate: dateOffset(25),
      contactName: '韩立',
      contactPhone: '133-9911-2200',
      shippingAddress: '陕西省西安市高新区锦业路 1 号 鼎盛能源集团总部',
      lines: quote4003 ? linesFromQuote(quote4003) : orderLines('ord_7008', 1917600),
      shipments: [],
      returns: [],
      invoiceIds: [],
      remark: '已批准报价转入，待客户完成合同用印后启动交付。',
      createdAt: offset(-7, 10),
      updatedAt: offset(-5, 16)
    },
    {
      id: 'ord_7009',
      no: 'SO-2025-0620',
      name: '星汇零售 · 门店协同服务订单',
      accountId: 'acc_1005',
      accountName: accountNameOf(accounts, 'acc_1005'),
      source: 'CONTRACT',
      quoteId: '',
      contractId: 'ctr_5005',
      status: 'COMPLETED',
      paymentStatus: 'PAID',
      owner: '孙域',
      taxRate: 0.06,
      amount: contract5005?.amount || 360000,
      paidAmount: contract5005?.amount || 360000,
      orderDate: dateOffset(-400),
      expectedDeliveryDate: dateOffset(-380),
      contactName: '麦子豪',
      contactPhone: '137-5566-1100',
      shippingAddress: '广东省广州市天河区体育西路 103 号 星汇总部',
      lines: orderLines('ord_7009', contract5005?.amount || 360000),
      shipments: [
        {
          id: 'shp_7009_1',
          no: 'SHIP-2025-1106',
          carrier: '顺丰速运',
          trackingNo: 'SF13772004851',
          quantity: 1,
          receiver: '麦子豪',
          shippedAt: offset(-390, 10),
          signedAt: offset(-386, 14),
          status: 'SIGNED',
          note: '门店协同服务交付完成。'
        }
      ],
      returns: [],
      invoiceIds: [],
      remark: '合同履约完成并结项。',
      createdAt: offset(-402, 9),
      updatedAt: offset(-380, 15)
    },
    {
      id: 'ord_7010',
      no: 'SO-2026-0705',
      name: '云启信息 · 客户域数据迁移增购订单',
      accountId: 'acc_1002',
      accountName: accountNameOf(accounts, 'acc_1002'),
      source: 'MANUAL',
      quoteId: '',
      contractId: '',
      status: 'DRAFT',
      paymentStatus: 'UNPAID',
      owner: '周牧',
      taxRate: 0.06,
      amount: 96000,
      paidAmount: 0,
      orderDate: dateOffset(-1),
      expectedDeliveryDate: dateOffset(20),
      contactName: '林双',
      contactPhone: '135-1188-3901',
      shippingAddress: '北京市海淀区上地十街 10 号院 3 号楼',
      lines: orderLines('ord_7010', 96000),
      shipments: [],
      returns: [],
      invoiceIds: [],
      remark: '数据迁移范围待客户确认后提交确认。',
      createdAt: offset(-1, 15),
      updatedAt: offset(-1, 15)
    }
  ]

  const members = [
    {
      id: 'mem_8001',
      no: 'MBR-2024-1001',
      name: '顾清欢',
      phone: '138-1024-8801',
      email: 'gu.qh@example.com',
      level: 'GOLD',
      status: 'ACTIVE',
      points: 12800,
      totalSpend: 86000,
      orderCount: 12,
      joinDate: '2024-03-18',
      birthday: '1990-05-12',
      region: '华东 · 上海',
      owner: '林清',
      accountId: 'acc_1001',
      tags: ['高复购', '母婴', '私域活跃'],
      preferredChannel: 'WECHAT',
      lastActiveAt: offset(-1, 10),
      remark: '连续 12 个月复购，对会员日权益敏感。',
      createdAt: offset(-620, 10),
      updatedAt: offset(-1, 10)
    },
    {
      id: 'mem_8002',
      no: 'MBR-2024-1002',
      name: '沈砚',
      phone: '139-2210-7732',
      email: 'shen.yan@example.com',
      level: 'SILVER',
      status: 'ACTIVE',
      points: 5600,
      totalSpend: 32000,
      orderCount: 8,
      joinDate: '2024-09-02',
      birthday: '1993-11-08',
      region: '华东 · 杭州',
      owner: '周牧',
      accountId: 'acc_1002',
      tags: ['数码', '价格敏感'],
      preferredChannel: 'SMS',
      lastActiveAt: offset(-3, 15),
      remark: '偏好大促节点下单，客单价稳定。',
      createdAt: offset(-480, 11),
      updatedAt: offset(-3, 15)
    },
    {
      id: 'mem_8003',
      no: 'MBR-2023-0901',
      name: '陆知微',
      phone: '136-8890-2245',
      email: 'lu.zw@example.com',
      level: 'PLATINUM',
      status: 'ACTIVE',
      points: 28600,
      totalSpend: 210000,
      orderCount: 26,
      joinDate: '2023-06-11',
      birthday: '1987-02-19',
      region: '华北 · 北京',
      owner: '赵一诺',
      accountId: 'acc_1004',
      tags: ['企业采购', '高客单', '决策人'],
      preferredChannel: 'PHONE',
      lastActiveAt: offset(-1, 16),
      remark: '集团采购决策人，重点维护。',
      createdAt: offset(-920, 9),
      updatedAt: offset(-1, 16)
    },
    {
      id: 'mem_8004',
      no: 'MBR-2026-1108',
      name: '周聿',
      phone: '137-5566-9021',
      email: 'zhou.yu@example.com',
      level: 'NORMAL',
      status: 'ACTIVE',
      points: 1200,
      totalSpend: 6800,
      orderCount: 3,
      joinDate: '2026-08-20',
      birthday: '1998-07-03',
      region: '华南 · 广州',
      owner: '孙域',
      accountId: 'acc_1005',
      tags: ['新客', '门店零售'],
      preferredChannel: 'WECHAT',
      lastActiveAt: offset(-6, 11),
      remark: '首单新客，待完成二单培育。',
      createdAt: offset(-120, 10),
      updatedAt: offset(-6, 11)
    },
    {
      id: 'mem_8005',
      no: 'MBR-2025-1005',
      name: '苏晚',
      phone: '135-7788-3301',
      email: 'su.wan@example.com',
      level: 'SILVER',
      status: 'ACTIVE',
      points: 4300,
      totalSpend: 24500,
      orderCount: 6,
      joinDate: '2025-02-14',
      birthday: '1991-12-21',
      region: '西南 · 成都',
      owner: '陈嘉禾',
      accountId: 'acc_1007',
      tags: ['教育', '活动敏感'],
      preferredChannel: 'EMAIL',
      lastActiveAt: offset(-9, 14),
      remark: '参加过两次线下品鉴活动。',
      createdAt: offset(-380, 12),
      updatedAt: offset(-9, 14)
    },
    {
      id: 'mem_8006',
      no: 'MBR-2024-1006',
      name: '秦朗',
      phone: '136-3300-2200',
      email: 'qin.lang@example.com',
      level: 'GOLD',
      status: 'ACTIVE',
      points: 15400,
      totalSpend: 98000,
      orderCount: 15,
      joinDate: '2024-01-09',
      birthday: '1985-09-16',
      region: '东北 · 沈阳',
      owner: '周牧',
      accountId: 'acc_1006',
      tags: ['供应链', '高复购', '企业采购'],
      preferredChannel: 'PHONE',
      lastActiveAt: offset(-2, 9),
      remark: '年度框架采购，关注交付时效。',
      createdAt: offset(-700, 9),
      updatedAt: offset(-2, 9)
    },
    {
      id: 'mem_8007',
      no: 'MBR-2026-1109',
      name: '白露',
      phone: '135-4400-3300',
      email: 'bai.lu@example.com',
      level: 'NORMAL',
      status: 'INACTIVE',
      points: 800,
      totalSpend: 4200,
      orderCount: 2,
      joinDate: '2026-05-18',
      birthday: '1995-04-09',
      region: '华东 · 南京',
      owner: '陈嘉禾',
      accountId: 'acc_1007',
      tags: ['沉睡', '价格敏感'],
      preferredChannel: 'SMS',
      lastActiveAt: offset(-96, 10),
      remark: '超过 90 天未活跃，进入唤醒客群。',
      createdAt: offset(-210, 10),
      updatedAt: offset(-96, 10)
    },
    {
      id: 'mem_8008',
      no: 'MBR-2024-1008',
      name: '岳峰',
      phone: '138-6600-5500',
      email: 'yue.feng@example.com',
      level: 'GOLD',
      status: 'ACTIVE',
      points: 11200,
      totalSpend: 76000,
      orderCount: 11,
      joinDate: '2024-04-22',
      birthday: '1984-01-30',
      region: '华南 · 佛山',
      owner: '孙域',
      accountId: 'acc_1009',
      tags: ['制造', '多组织'],
      preferredChannel: 'WECHAT',
      lastActiveAt: offset(-4, 15),
      remark: '多工厂协同场景，增购潜力高。',
      createdAt: offset(-610, 15),
      updatedAt: offset(-4, 15)
    },
    {
      id: 'mem_8009',
      no: 'MBR-2025-1010',
      name: '温宁',
      phone: '137-7700-6600',
      email: 'wen.ning@example.com',
      level: 'SILVER',
      status: 'FROZEN',
      points: 3900,
      totalSpend: 21000,
      orderCount: 5,
      joinDate: '2025-03-08',
      birthday: '1992-08-25',
      region: '华中 · 长沙',
      owner: '陈嘉禾',
      tags: ['教育', '风险冻结'],
      preferredChannel: 'EMAIL',
      lastActiveAt: offset(-42, 11),
      remark: '存在异常退款记录，暂冻积分与权益。',
      createdAt: offset(-350, 11),
      updatedAt: offset(-30, 11)
    },
    {
      id: 'mem_8010',
      no: 'MBR-2023-0802',
      name: '段毅',
      phone: '135-9900-8800',
      email: 'duan.yi@example.com',
      level: 'PLATINUM',
      status: 'ACTIVE',
      points: 32000,
      totalSpend: 268000,
      orderCount: 31,
      joinDate: '2023-02-06',
      birthday: '1980-06-14',
      region: '西北 · 银川',
      owner: '赵一诺',
      accountId: 'acc_1008',
      tags: ['能源', '企业采购', '高客单', '决策人'],
      preferredChannel: 'PHONE',
      lastActiveAt: offset(-1, 9),
      remark: '集团财务共享负责人，年度采购规模最大。',
      createdAt: offset(-1050, 9),
      updatedAt: offset(-1, 9)
    }
  ]

  const pointsLedger = [
    { id: 'pts_1', memberId: 'mem_8001', memberName: '顾清欢', type: 'EARN', points: 860, balance: 12800, source: '订单消费', refNo: 'SO-2026-0701', at: offset(-2, 10), note: '订单实付金额 1 元累计 1 分' },
    { id: 'pts_2', memberId: 'mem_8003', memberName: '陆知微', type: 'EARN', points: 2600, balance: 28600, source: '企业采购', refNo: 'SO-2026-0708', at: offset(-3, 14), note: '铂金会员双倍积分' },
    { id: 'pts_3', memberId: 'mem_8002', memberName: '沈砚', type: 'REDEEM', points: -500, balance: 5600, source: '积分抵现', refNo: 'SO-2026-0695', at: offset(-4, 16), note: '抵扣订单金额 50 元' },
    { id: 'pts_4', memberId: 'mem_8006', memberName: '秦朗', type: 'EARN', points: 1200, balance: 15400, source: '年度续约', refNo: 'SO-2025-0652', at: offset(-5, 9), note: '续约奖励积分' },
    { id: 'pts_5', memberId: 'mem_8007', memberName: '白露', type: 'EXPIRE', points: -300, balance: 800, source: '积分过期', refNo: 'EXP-2026-0031', at: offset(-7, 0), note: '2024 年度积分到期清零' },
    { id: 'pts_6', memberId: 'mem_8004', memberName: '周聿', type: 'EARN', points: 200, balance: 1200, source: '新客首单', refNo: 'SO-2026-0689', at: offset(-8, 11), note: '新客首单奖励' },
    { id: 'pts_7', memberId: 'mem_8005', memberName: '苏晚', type: 'ADJUST', points: 300, balance: 4300, source: '活动补偿', refNo: 'CMP-2026-0203', at: offset(-9, 14), note: '活动延迟发放补偿' },
    { id: 'pts_8', memberId: 'mem_8010', memberName: '段毅', type: 'EARN', points: 3200, balance: 32000, source: '企业采购', refNo: 'SO-2026-0704', at: offset(-10, 10), note: '年度采购积分' },
    { id: 'pts_9', memberId: 'mem_8008', memberName: '岳峰', type: 'EARN', points: 980, balance: 11200, source: '订单消费', refNo: 'SO-2026-0690', at: offset(-11, 15), note: '订单完成发放' },
    { id: 'pts_10', memberId: 'mem_8009', memberName: '温宁', type: 'ADJUST', points: -400, balance: 3900, source: '风控冻结', refNo: 'RISK-2026-0008', at: offset(-12, 9), note: '异常退款扣回积分' },
    { id: 'pts_11', memberId: 'mem_8001', memberName: '顾清欢', type: 'REDEEM', points: -800, balance: 11940, source: '权益兑换', refNo: 'CPN-2026-0902', at: offset(-16, 13), note: '兑换金卡 9 折券' },
    { id: 'pts_12', memberId: 'mem_8003', memberName: '陆知微', type: 'REDEEM', points: -1500, balance: 26000, source: '积分抵现', refNo: 'SO-2026-0688', at: offset(-20, 16), note: '抵扣订单金额 150 元' },
    { id: 'pts_13', memberId: 'mem_8006', memberName: '秦朗', type: 'EARN', points: 600, balance: 14200, source: '活动奖励', refNo: 'CMP-2026-0201', at: offset(-22, 10), note: '双十二活动首单奖励' },
    { id: 'pts_14', memberId: 'mem_8002', memberName: '沈砚', type: 'EARN', points: 450, balance: 6100, source: '订单消费', refNo: 'SO-2026-0680', at: offset(-26, 14), note: '订单完成发放' },
    { id: 'pts_15', memberId: 'mem_8004', memberName: '周聿', type: 'EARN', points: 1000, balance: 1000, source: '注册奖励', refNo: 'REG-2026-1108', at: offset(-120, 10), note: '新会员注册礼' },
    { id: 'pts_16', memberId: 'mem_8010', memberName: '段毅', type: 'REDEEM', points: -2000, balance: 28800, source: '权益兑换', refNo: 'CPN-2026-0904', at: offset(-32, 11), note: '兑换铂金专属礼盒' }
  ]

  const coupons = [
    { id: 'cpn_9001', code: 'NEW50', name: '新客立减券', type: 'AMOUNT', value: 50, threshold: 299, status: 'ACTIVE', issued: 1200, used: 486, validFrom: dateOffset(-30), validTo: dateOffset(60), memberLevel: '', campaignId: 'cmp_9202', createdAt: offset(-30, 9) },
    { id: 'cpn_9002', code: 'GOLD90', name: '金卡会员 9 折券', type: 'DISCOUNT', value: 0.9, threshold: 1000, status: 'ACTIVE', issued: 600, used: 210, validFrom: dateOffset(-20), validTo: dateOffset(45), memberLevel: 'GOLD', campaignId: 'cmp_9201', createdAt: offset(-20, 10) },
    { id: 'cpn_9003', code: 'DOUBLE12', name: '双十二满 1000 减 150', type: 'AMOUNT', value: 150, threshold: 1000, status: 'SCHEDULED', issued: 0, used: 0, validFrom: dateOffset(5), validTo: dateOffset(20), memberLevel: '', campaignId: 'cmp_9201', createdAt: offset(-2, 14) },
    { id: 'cpn_9004', code: 'PLATINUM-GIFT', name: '铂金专属赠品券', type: 'GIFT', value: 1, threshold: 5000, status: 'ACTIVE', issued: 120, used: 38, validFrom: dateOffset(-40), validTo: dateOffset(80), memberLevel: 'PLATINUM', campaignId: 'cmp_9204', createdAt: offset(-40, 11) },
    { id: 'cpn_9005', code: 'WAKE80', name: '沉睡会员唤醒券', type: 'AMOUNT', value: 80, threshold: 399, status: 'EXPIRED', issued: 800, used: 122, validFrom: dateOffset(-90), validTo: dateOffset(-5), memberLevel: 'NORMAL', campaignId: 'cmp_9203', createdAt: offset(-90, 9) },
    { id: 'cpn_9006', code: 'B2B95', name: '企业采购 95 折券', type: 'DISCOUNT', value: 0.95, threshold: 20000, status: 'ACTIVE', issued: 200, used: 44, validFrom: dateOffset(-60), validTo: dateOffset(120), memberLevel: 'PLATINUM', campaignId: 'cmp_9205', createdAt: offset(-60, 10) },
    { id: 'cpn_9007', code: 'DOUBLE11', name: '双十一满 1500 减 200', type: 'AMOUNT', value: 200, threshold: 1500, status: 'EXPIRED', issued: 2000, used: 1200, validFrom: dateOffset(-70), validTo: dateOffset(-35), memberLevel: '', campaignId: '', createdAt: offset(-70, 9) },
    { id: 'cpn_9008', code: 'NEWYEAR100', name: '新年礼遇满 699 减 100', type: 'AMOUNT', value: 100, threshold: 699, status: 'DISABLED', issued: 500, used: 80, validFrom: dateOffset(-10), validTo: dateOffset(30), memberLevel: 'SILVER', campaignId: 'cmp_9206', createdAt: offset(-10, 15) }
  ]

  const segments = [
    {
      id: 'seg_9101',
      no: 'SEG-2026-0101',
      name: '高价值复购客群',
      description: '金卡及以上、累计消费 5 万元以上且近 90 天活跃的会员，作为大促与会员日核心投放人群。',
      owner: '林清',
      status: 'ACTIVE',
      memberCount: 68,
      criteria: { levels: ['GOLD', 'PLATINUM'], tags: ['高复购'], regions: [], minSpend: 50000, lastActiveDays: 90 },
      createdAt: offset(-90, 10),
      updatedAt: offset(-2, 16)
    },
    {
      id: 'seg_9102',
      no: 'SEG-2026-0102',
      name: '新客首单培育',
      description: '注册 90 天内、订单数不超过 2 单的普通与银卡会员，用于首单礼与二单转化。',
      owner: '周牧',
      status: 'ACTIVE',
      memberCount: 142,
      criteria: { levels: ['NORMAL', 'SILVER'], tags: ['新客'], regions: [], minSpend: 0, lastActiveDays: 30 },
      createdAt: offset(-60, 11),
      updatedAt: offset(-5, 9)
    },
    {
      id: 'seg_9103',
      no: 'SEG-2026-0103',
      name: '沉睡会员唤醒',
      description: '超过 90 天未活跃、历史累计消费 5000 元以上的会员，用于短信与电话唤醒。',
      owner: '陈嘉禾',
      status: 'ACTIVE',
      memberCount: 96,
      criteria: { levels: ['NORMAL', 'SILVER'], tags: ['沉睡'], regions: [], minSpend: 5000, lastActiveDays: 120 },
      createdAt: offset(-45, 14),
      updatedAt: offset(-9, 10)
    },
    {
      id: 'seg_9104',
      no: 'SEG-2026-0104',
      name: '华东母婴高潜',
      description: '华东区域、母婴标签、近 30 天有互动的高潜会员，用于线下品鉴会邀约。',
      owner: '孙域',
      status: 'ACTIVE',
      memberCount: 34,
      criteria: { levels: ['GOLD', 'SILVER'], tags: ['母婴', '私域活跃'], regions: ['华东'], minSpend: 20000, lastActiveDays: 30 },
      createdAt: offset(-30, 15),
      updatedAt: offset(-3, 11)
    },
    {
      id: 'seg_9105',
      no: 'SEG-2026-0105',
      name: '企业采购决策人',
      description: '企业采购、高客单标签，累计消费 10 万元以上的决策人会员，用于年度答谢与框架续约。',
      owner: '赵一诺',
      status: 'ACTIVE',
      memberCount: 21,
      criteria: { levels: ['PLATINUM'], tags: ['企业采购', '决策人'], regions: [], minSpend: 100000, lastActiveDays: 180 },
      createdAt: offset(-120, 9),
      updatedAt: offset(-1, 15)
    }
  ]

  const campaigns = [
    {
      id: 'cmp_9201',
      no: 'CMP-2026-0201',
      name: '双十二会员狂欢',
      type: 'PROMOTION',
      status: 'RUNNING',
      channel: 'WECHAT',
      segmentId: 'seg_9101',
      budget: 80000,
      cost: 52000,
      revenue: 386000,
      orderCount: 96,
      leadCount: 42,
      memberCount: 68,
      startDate: dateOffset(-12),
      endDate: dateOffset(8),
      owner: '林清',
      goal: '核心会员复购率提升 15%，活动期 GMV 突破 35 万元。',
      createdAt: offset(-30, 10),
      updatedAt: offset(-1, 16)
    },
    {
      id: 'cmp_9202',
      no: 'CMP-2026-0202',
      name: '新客首单礼',
      type: 'ACQUISITION',
      status: 'RUNNING',
      channel: 'SMS',
      segmentId: 'seg_9102',
      budget: 30000,
      cost: 18500,
      revenue: 96000,
      orderCount: 58,
      leadCount: 120,
      memberCount: 142,
      startDate: dateOffset(-20),
      endDate: dateOffset(10),
      owner: '周牧',
      goal: '新客首单转化率不低于 35%，获客成本控制在 260 元以内。',
      createdAt: offset(-40, 9),
      updatedAt: offset(-2, 9)
    },
    {
      id: 'cmp_9203',
      no: 'CMP-2026-0203',
      name: '沉睡会员唤醒计划',
      type: 'RETENTION',
      status: 'PAUSED',
      channel: 'PHONE',
      segmentId: 'seg_9103',
      budget: 24000,
      cost: 21000,
      revenue: 68000,
      orderCount: 24,
      leadCount: 8,
      memberCount: 96,
      startDate: dateOffset(-35),
      endDate: dateOffset(-5),
      owner: '陈嘉禾',
      goal: '唤醒 20% 沉睡会员，回收 6 万元增量收入。',
      createdAt: offset(-50, 14),
      updatedAt: offset(-6, 10)
    },
    {
      id: 'cmp_9204',
      no: 'CMP-2026-0204',
      name: '铂金专属品鉴会',
      type: 'LAUNCH',
      status: 'SCHEDULED',
      channel: 'OFFLINE',
      segmentId: 'seg_9101',
      budget: 120000,
      cost: 0,
      revenue: 0,
      orderCount: 0,
      leadCount: 0,
      memberCount: 34,
      startDate: dateOffset(10),
      endDate: dateOffset(12),
      owner: '林清',
      goal: '完成 30 位铂金会员邀约，现场发布新品并收集 10 条高价值需求。',
      createdAt: offset(-12, 15),
      updatedAt: offset(-4, 11)
    },
    {
      id: 'cmp_9205',
      no: 'CMP-2025-0188',
      name: '年度企业采购答谢',
      type: 'RETENTION',
      status: 'FINISHED',
      channel: 'EMAIL',
      segmentId: 'seg_9105',
      budget: 50000,
      cost: 47000,
      revenue: 520000,
      orderCount: 18,
      leadCount: 6,
      memberCount: 21,
      startDate: dateOffset(-90),
      endDate: dateOffset(-60),
      owner: '赵一诺',
      goal: '完成年度框架续约 15 家，续约金额 50 万元。',
      createdAt: offset(-120, 9),
      updatedAt: offset(-58, 16)
    },
    {
      id: 'cmp_9206',
      no: 'CMP-2026-0205',
      name: '新年礼遇预售',
      type: 'PROMOTION',
      status: 'DRAFT',
      channel: 'WECHAT',
      segmentId: 'seg_9102',
      budget: 60000,
      cost: 0,
      revenue: 0,
      orderCount: 0,
      leadCount: 0,
      memberCount: 142,
      startDate: dateOffset(20),
      endDate: dateOffset(40),
      owner: '孙域',
      goal: '新年礼盒预售 800 单，撬动沉睡会员回流。',
      createdAt: offset(-3, 10),
      updatedAt: offset(-3, 10)
    }
  ]

  const campaignMemberSeed = [
    ['cmp_9201', 'mem_8001', 'CONVERTED', 3860],
    ['cmp_9201', 'mem_8003', 'CONVERTED', 12800],
    ['cmp_9201', 'mem_8006', 'REACHED', 0],
    ['cmp_9201', 'mem_8008', 'TARGETED', 0],
    ['cmp_9201', 'mem_8010', 'CONVERTED', 21600],
    ['cmp_9202', 'mem_8004', 'CONVERTED', 680],
    ['cmp_9202', 'mem_8002', 'REACHED', 0],
    ['cmp_9202', 'mem_8005', 'TARGETED', 0],
    ['cmp_9202', 'mem_8007', 'EXCLUDED', 0],
    ['cmp_9203', 'mem_8007', 'REACHED', 0],
    ['cmp_9203', 'mem_8002', 'CONVERTED', 1280],
    ['cmp_9203', 'mem_8005', 'TARGETED', 0],
    ['cmp_9204', 'mem_8001', 'TARGETED', 0],
    ['cmp_9204', 'mem_8003', 'REACHED', 0],
    ['cmp_9204', 'mem_8010', 'TARGETED', 0],
    ['cmp_9205', 'mem_8010', 'CONVERTED', 268000],
    ['cmp_9205', 'mem_8003', 'CONVERTED', 86000],
    ['cmp_9205', 'mem_8006', 'CONVERTED', 42000],
    ['cmp_9205', 'mem_8008', 'REACHED', 0],
    ['cmp_9206', 'mem_8004', 'TARGETED', 0],
    ['cmp_9206', 'mem_8002', 'TARGETED', 0],
    ['cmp_9206', 'mem_8005', 'TARGETED', 0]
  ]

  const memberById = new Map(members.map(item => [item.id, item]))
  const campaignMembers = campaignMemberSeed.map(([campaignId, memberId, status, revenue], index) => {
    const member = memberById.get(memberId)
    return {
      id: `cmpm_${index + 1}`,
      campaignId,
      memberId,
      memberName: member?.name || '',
      memberNo: member?.no || '',
      level: member?.level || 'NORMAL',
      status,
      channel: campaigns.find(item => item.id === campaignId)?.channel || 'WECHAT',
      joinedAt: offset(-20 + index, 10),
      convertedAt: status === 'CONVERTED' ? offset(-15 + index, 15) : '',
      revenue: round2(revenue)
    }
  })

  return { orders, members, pointsLedger, coupons, segments, campaigns, campaignMembers }
}
