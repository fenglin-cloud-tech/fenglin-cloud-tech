// 财务会计演示数据：一套自洽的总账数据（科目余额、凭证、期间、三大报表）
// 金额口径：人民币元，保留两位小数；报表由科目余额派生，保证借贷平衡

const BASE_ACCOUNTS = [
  { code: '1001', name: '库存现金', category: 'ASSET', direction: 'DEBIT', opening: 128000, debit: 46000, credit: 32000, auxiliary: [], remark: '出纳保管，日清月结' },
  { code: '1002', name: '银行存款', category: 'ASSET', direction: 'DEBIT', opening: 0, debit: 0, credit: 0, auxiliary: [], remark: '按开户行设置明细科目' },
  { code: '100201', name: '基本存款账户', category: 'ASSET', direction: 'DEBIT', opening: 1860000, debit: 742310, credit: 690000, auxiliary: [], parentCode: '1002', remark: '招商银行上海分行' },
  { code: '100202', name: '一般存款账户', category: 'ASSET', direction: 'DEBIT', opening: 640000, debit: 120000, credit: 96000, auxiliary: [], parentCode: '1002', remark: '工商银行苏州分行' },
  { code: '1012', name: '其他货币资金', category: 'ASSET', direction: 'DEBIT', opening: 85000, debit: 0, credit: 12000, auxiliary: [], remark: '银行承兑汇票保证金' },
  { code: '1122', name: '应收账款', category: 'ASSET', direction: 'DEBIT', opening: 1240000, debit: 318000, credit: 212000, auxiliary: ['LEGAL_ENTITY'], remark: '按客户核算，含账龄分析' },
  { code: '1123', name: '预付账款', category: 'ASSET', direction: 'DEBIT', opening: 96000, debit: 0, credit: 0, auxiliary: ['LEGAL_ENTITY'], remark: '预付供应商货款' },
  { code: '1221', name: '其他应收款', category: 'ASSET', direction: 'DEBIT', opening: 58000, debit: 24000, credit: 6000, auxiliary: ['DEPARTMENT'], remark: '备用金与员工借款' },
  { code: '1403', name: '原材料', category: 'ASSET', direction: 'DEBIT', opening: 420000, debit: 88000, credit: 62000, auxiliary: [], remark: '按仓库与物料类别核算' },
  { code: '1405', name: '库存商品', category: 'ASSET', direction: 'DEBIT', opening: 780000, debit: 0, credit: 168000, auxiliary: [], remark: '产成品库存' },
  { code: '1601', name: '固定资产', category: 'ASSET', direction: 'DEBIT', opening: 3600000, debit: 0, credit: 0, auxiliary: [], remark: '房屋建筑物、设备与办公资产' },
  { code: '1602', name: '累计折旧', category: 'ASSET', direction: 'CREDIT', opening: 720000, debit: 0, credit: 34400, auxiliary: [], remark: '固定资产备抵科目' },
  { code: '1701', name: '无形资产', category: 'ASSET', direction: 'DEBIT', opening: 480000, debit: 0, credit: 0, auxiliary: [], remark: '软件著作权与土地使用权' },
  { code: '2001', name: '短期借款', category: 'LIABILITY', direction: 'CREDIT', opening: 500000, debit: 0, credit: 0, auxiliary: [], remark: '银行流动资金贷款' },
  { code: '2202', name: '应付账款', category: 'LIABILITY', direction: 'CREDIT', opening: 620000, debit: 156800, credit: 99440, auxiliary: ['LEGAL_ENTITY'], remark: '按供应商核算' },
  { code: '2203', name: '预收账款', category: 'LIABILITY', direction: 'CREDIT', opening: 120000, debit: 0, credit: 0, auxiliary: ['LEGAL_ENTITY'], remark: '预收客户服务款' },
  { code: '2211', name: '应付职工薪酬', category: 'LIABILITY', direction: 'CREDIT', opening: 0, debit: 0, credit: 279000, auxiliary: ['DEPARTMENT'], remark: '工资、奖金与社会保险' },
  { code: '2221', name: '应交税费', category: 'LIABILITY', direction: 'CREDIT', opening: 0, debit: 0, credit: 0, auxiliary: [], remark: '按税种设置明细科目' },
  { code: '222101', name: '应交增值税', category: 'LIABILITY', direction: 'CREDIT', opening: 0, debit: 11440, credit: 18000, auxiliary: [], parentCode: '2221', remark: '销项税额与进项税额' },
  { code: '222102', name: '应交企业所得税', category: 'LIABILITY', direction: 'CREDIT', opening: 86000, debit: 0, credit: 0, auxiliary: [], parentCode: '2221', remark: '季度预缴与年度汇算清缴' },
  { code: '2241', name: '其他应付款', category: 'LIABILITY', direction: 'CREDIT', opening: 42000, debit: 0, credit: 0, auxiliary: [], remark: '押金与暂收款' },
  { code: '3001', name: '实收资本', category: 'EQUITY', direction: 'CREDIT', opening: 5000000, debit: 0, credit: 0, auxiliary: [], remark: '股东实缴资本' },
  { code: '3103', name: '本年利润', category: 'EQUITY', direction: 'CREDIT', opening: 1204400, debit: 0, credit: 0, auxiliary: [], remark: '年度内累计经营成果' },
  { code: '3104', name: '利润分配', category: 'EQUITY', direction: 'CREDIT', opening: 1094600, debit: 0, credit: 0, auxiliary: [], remark: '提取盈余公积与未分配利润' },
  { code: '4001', name: '生产成本', category: 'COST', direction: 'DEBIT', opening: 0, debit: 92600, credit: 0, auxiliary: ['PROJECT'], remark: '在制产品成本归集' },
  { code: '4101', name: '制造费用', category: 'COST', direction: 'DEBIT', opening: 0, debit: 24800, credit: 0, auxiliary: ['DEPARTMENT'], remark: '车间间接费用' },
  { code: '6001', name: '主营业务收入', category: 'PROFIT_LOSS', direction: 'CREDIT', opening: 0, debit: 0, credit: 300000, auxiliary: ['LEGAL_ENTITY'], remark: '软件与实施服务收入' },
  { code: '6051', name: '其他业务收入', category: 'PROFIT_LOSS', direction: 'CREDIT', opening: 0, debit: 0, credit: 0, auxiliary: [], remark: '技术服务与租赁收入' },
  { code: '6401', name: '主营业务成本', category: 'PROFIT_LOSS', direction: 'DEBIT', opening: 0, debit: 168000, credit: 0, auxiliary: [], remark: '项目交付成本' },
  { code: '6601', name: '销售费用', category: 'PROFIT_LOSS', direction: 'DEBIT', opening: 0, debit: 0, credit: 0, auxiliary: ['DEPARTMENT'], remark: '市场推广与销售人员费用' },
  { code: '6602', name: '管理费用', category: 'PROFIT_LOSS', direction: 'DEBIT', opening: 0, debit: 216890, credit: 0, auxiliary: ['DEPARTMENT'], remark: '管理人员薪酬与行政开支' },
  { code: '6603', name: '财务费用', category: 'PROFIT_LOSS', direction: 'DEBIT', opening: 0, debit: 0, credit: 0, auxiliary: [], remark: '利息支出与手续费' }
]

const PERIODS = [
  { id: '2026-10', name: '2026年10月', status: 'CLOSED', startDate: '2026-10-01', endDate: '2026-10-31', closedBy: '林清', closedAt: '2026-11-03T09:20:00+08:00', factor: 0.73 },
  { id: '2026-11', name: '2026年11月', status: 'CLOSED', startDate: '2026-11-01', endDate: '2026-11-30', closedBy: '林清', closedAt: '2026-12-02T10:05:00+08:00', factor: 0.86 },
  { id: '2026-12', name: '2026年12月', status: 'OPEN', startDate: '2026-12-01', endDate: '2026-12-31', closedBy: '', closedAt: '', factor: 1 },
  { id: '2027-01', name: '2027年1月', status: 'OPEN', startDate: '2027-01-01', endDate: '2027-01-31', closedBy: '', closedAt: '', factor: 0 }
]

const RAW_VOUCHERS = [
  {
    id: 'vch_202612_0001',
    no: '记-2026-12-0001',
    period: '2026-12',
    date: '2026-12-02',
    status: 'POSTED',
    summary: '计提2026年11月职工薪酬',
    createdBy: '林清',
    createdAt: '2026-12-02T09:12:00+08:00',
    reviewedBy: '朱峰',
    reviewedAt: '2026-12-02T10:40:00+08:00',
    postedBy: '孙浩',
    postedAt: '2026-12-02T11:15:00+08:00',
    attachments: [{ name: '工资汇总表-2026年11月.xlsx', size: 42800 }],
    lines: [
      { summary: '管理人员薪酬', accountCode: '6602', debit: 186400, credit: 0, auxiliary: { DEPARTMENT: '财务中心' } },
      { summary: '生产人员薪酬', accountCode: '4001', debit: 92600, credit: 0, auxiliary: { PROJECT: 'P2026-智能产线' } },
      { summary: '应付工资总额', accountCode: '2211', debit: 0, credit: 279000, auxiliary: { DEPARTMENT: '财务中心' } }
    ]
  },
  {
    id: 'vch_202612_0002',
    no: '记-2026-12-0002',
    period: '2026-12',
    date: '2026-12-05',
    status: 'SUBMITTED',
    summary: '支付苏州精密机械供应商货款',
    createdBy: '朱峰',
    createdAt: '2026-12-05T14:20:00+08:00',
    reviewedBy: '',
    reviewedAt: '',
    postedBy: '',
    postedAt: '',
    attachments: [{ name: '付款申请单.pdf', size: 186000 }, { name: '银行回单.pdf', size: 96500 }],
    lines: [
      { summary: '支付9月采购货款', accountCode: '2202', debit: 156800, credit: 0, auxiliary: { LEGAL_ENTITY: '苏州精密机械有限公司' } },
      { summary: '基本户转账', accountCode: '100201', debit: 0, credit: 156800, auxiliary: {} }
    ]
  },
  {
    id: 'vch_202612_0003',
    no: '记-2026-12-0003',
    period: '2026-12',
    date: '2026-12-06',
    status: 'REVIEWED',
    summary: '确认企业数字化平台实施服务收入',
    createdBy: '孙浩',
    createdAt: '2026-12-06T10:05:00+08:00',
    reviewedBy: '朱峰',
    reviewedAt: '2026-12-06T16:30:00+08:00',
    postedBy: '',
    postedAt: '',
    attachments: [{ name: '验收单-云枢平台.pdf', size: 312000 }],
    lines: [
      { summary: '应收实施服务款', accountCode: '1122', debit: 318000, credit: 0, auxiliary: { LEGAL_ENTITY: '华东制造集团' } },
      { summary: '实施服务收入', accountCode: '6001', debit: 0, credit: 300000, auxiliary: { LEGAL_ENTITY: '华东制造集团' } },
      { summary: '销项税额（6%）', accountCode: '222101', debit: 0, credit: 18000, auxiliary: {} }
    ]
  },
  {
    id: 'vch_202612_0004',
    no: '记-2026-12-0004',
    period: '2026-12',
    date: '2026-12-08',
    status: 'DRAFT',
    summary: '采购生产用原材料入库',
    createdBy: '林清',
    createdAt: '2026-12-08T09:32:00+08:00',
    reviewedBy: '',
    reviewedAt: '',
    postedBy: '',
    postedAt: '',
    attachments: [{ name: '采购合同-2026-118.pdf', size: 254000 }],
    lines: [
      { summary: '原材料入库', accountCode: '1403', debit: 88000, credit: 0, auxiliary: {} },
      { summary: '进项税额（13%）', accountCode: '222101', debit: 11440, credit: 0, auxiliary: {} },
      { summary: '应付供应商货款', accountCode: '2202', debit: 0, credit: 99440, auxiliary: { LEGAL_ENTITY: '宁波金属材料有限公司' } }
    ]
  },
  {
    id: 'vch_202612_0005',
    no: '记-2026-12-0005',
    period: '2026-12',
    date: '2026-12-09',
    status: 'POSTED',
    summary: '报销客户成功团队差旅费',
    createdBy: '朱峰',
    createdAt: '2026-12-09T15:45:00+08:00',
    reviewedBy: '林清',
    reviewedAt: '2026-12-10T09:10:00+08:00',
    postedBy: '孙浩',
    postedAt: '2026-12-10T10:02:00+08:00',
    attachments: [{ name: '差旅报销单-2026-1124.pdf', size: 142000 }],
    lines: [
      { summary: '客户拜访差旅费', accountCode: '6602', debit: 12650, credit: 0, auxiliary: { DEPARTMENT: '客户成功部' } },
      { summary: '基本户付款', accountCode: '100201', debit: 0, credit: 12650, auxiliary: {} }
    ]
  },
  {
    id: 'vch_202612_0006',
    no: '记-2026-12-0006',
    period: '2026-12',
    date: '2026-12-10',
    status: 'POSTED',
    summary: '收到华东制造集团项目回款',
    createdBy: '孙浩',
    createdAt: '2026-12-10T11:26:00+08:00',
    reviewedBy: '林清',
    reviewedAt: '2026-12-10T14:05:00+08:00',
    postedBy: '朱峰',
    postedAt: '2026-12-10T15:20:00+08:00',
    attachments: [{ name: '银行进账单.pdf', size: 88200 }],
    lines: [
      { summary: '收到项目进度款', accountCode: '100201', debit: 212000, credit: 0, auxiliary: {} },
      { summary: '冲减应收账款', accountCode: '1122', debit: 0, credit: 212000, auxiliary: { LEGAL_ENTITY: '华东制造集团' } }
    ]
  },
  {
    id: 'vch_202612_0007',
    no: '记-2026-12-0007',
    period: '2026-12',
    date: '2026-12-11',
    status: 'SUBMITTED',
    summary: '计提12月固定资产折旧',
    createdBy: '林清',
    createdAt: '2026-12-11T09:05:00+08:00',
    reviewedBy: '',
    reviewedAt: '',
    postedBy: '',
    postedAt: '',
    attachments: [],
    lines: [
      { summary: '车间设备折旧', accountCode: '4101', debit: 24800, credit: 0, auxiliary: { DEPARTMENT: '制造中心' } },
      { summary: '管理用资产折旧', accountCode: '6602', debit: 9600, credit: 0, auxiliary: { DEPARTMENT: '财务中心' } },
      { summary: '累计折旧', accountCode: '1602', debit: 0, credit: 34400, auxiliary: {} }
    ]
  },
  {
    id: 'vch_202612_0008',
    no: '记-2026-12-0008',
    period: '2026-12',
    date: '2026-12-12',
    status: 'DRAFT',
    summary: '支付办公场地水电物业费',
    createdBy: '朱峰',
    createdAt: '2026-12-12T16:18:00+08:00',
    reviewedBy: '',
    reviewedAt: '',
    postedBy: '',
    postedAt: '',
    attachments: [{ name: '物业费发票.pdf', size: 118000 }],
    lines: [
      { summary: '办公场地物业费', accountCode: '6602', debit: 8240, credit: 0, auxiliary: { DEPARTMENT: '行政部' } },
      { summary: '一般户付款', accountCode: '100202', debit: 0, credit: 8240, auxiliary: {} }
    ]
  },
  {
    id: 'vch_202612_0009',
    no: '记-2026-12-0009',
    period: '2026-12',
    date: '2026-12-13',
    status: 'REVIEWED',
    summary: '结转已交付项目主营业务成本',
    createdBy: '林清',
    createdAt: '2026-12-13T10:42:00+08:00',
    reviewedBy: '朱峰',
    reviewedAt: '2026-12-13T15:10:00+08:00',
    postedBy: '',
    postedAt: '',
    attachments: [],
    lines: [
      { summary: '项目交付成本', accountCode: '6401', debit: 168000, credit: 0, auxiliary: {} },
      { summary: '库存商品出库', accountCode: '1405', debit: 0, credit: 168000, auxiliary: {} }
    ]
  },
  {
    id: 'vch_202612_0010',
    no: '记-2026-12-0010',
    period: '2026-12',
    date: '2026-12-15',
    status: 'REVERSED',
    summary: '误记办公用品采购（已红冲）',
    createdBy: '孙浩',
    createdAt: '2026-12-15T09:20:00+08:00',
    reviewedBy: '林清',
    reviewedAt: '2026-12-15T10:00:00+08:00',
    postedBy: '朱峰',
    postedAt: '2026-12-15T10:30:00+08:00',
    reversedBy: '朱峰',
    reversedAt: '2026-12-16T09:15:00+08:00',
    reversalOf: 'vch_202612_0010R',
    attachments: [],
    lines: [
      { summary: '办公用品（金额重复）', accountCode: '6602', debit: 3200, credit: 0, auxiliary: { DEPARTMENT: '行政部' } },
      { summary: '基本户付款', accountCode: '100201', debit: 0, credit: 3200, auxiliary: {} }
    ]
  },
  {
    id: 'vch_202612_0010R',
    no: '记-2026-12-0010R',
    period: '2026-12',
    date: '2026-12-16',
    status: 'POSTED',
    summary: '红冲：误记办公用品采购',
    createdBy: '朱峰',
    createdAt: '2026-12-16T09:15:00+08:00',
    reviewedBy: '林清',
    reviewedAt: '2026-12-16T09:40:00+08:00',
    postedBy: '孙浩',
    postedAt: '2026-12-16T10:05:00+08:00',
    reversalOf: 'vch_202612_0010',
    attachments: [],
    lines: [
      { summary: '红冲办公用品（冲回）', accountCode: '6602', debit: 0, credit: 3200, auxiliary: { DEPARTMENT: '行政部' } },
      { summary: '红冲付款（冲回）', accountCode: '100201', debit: 3200, credit: 0, auxiliary: {} }
    ]
  },
  {
    id: 'vch_202611_0007',
    no: '记-2026-11-0007',
    period: '2026-11',
    date: '2026-11-18',
    status: 'POSTED',
    summary: '支付年度云资源服务费',
    createdBy: '朱峰',
    createdAt: '2026-11-18T11:05:00+08:00',
    reviewedBy: '林清',
    reviewedAt: '2026-11-18T14:20:00+08:00',
    postedBy: '孙浩',
    postedAt: '2026-11-18T15:00:00+08:00',
    attachments: [{ name: '云资源服务合同.pdf', size: 306000 }],
    lines: [
      { summary: '年度云资源服务费', accountCode: '6602', debit: 96000, credit: 0, auxiliary: { DEPARTMENT: '技术中心' } },
      { summary: '基本户付款', accountCode: '100201', debit: 0, credit: 96000, auxiliary: {} }
    ]
  },
  {
    id: 'vch_202611_0011',
    no: '记-2026-11-0011',
    period: '2026-11',
    date: '2026-11-25',
    status: 'POSTED',
    summary: '确认运维服务收入',
    createdBy: '林清',
    createdAt: '2026-11-25T09:40:00+08:00',
    reviewedBy: '朱峰',
    reviewedAt: '2026-11-25T13:10:00+08:00',
    postedBy: '孙浩',
    postedAt: '2026-11-25T14:00:00+08:00',
    attachments: [],
    lines: [
      { summary: '应收运维服务款', accountCode: '1122', debit: 106000, credit: 0, auxiliary: { LEGAL_ENTITY: '南方能源科技' } },
      { summary: '运维服务收入', accountCode: '6001', debit: 0, credit: 100000, auxiliary: { LEGAL_ENTITY: '南方能源科技' } },
      { summary: '销项税额（6%）', accountCode: '222101', debit: 0, credit: 6000, auxiliary: {} }
    ]
  },
  {
    id: 'vch_202610_0005',
    no: '记-2026-10-0005',
    period: '2026-10',
    date: '2026-10-21',
    status: 'POSTED',
    summary: '采购办公设备一批',
    createdBy: '孙浩',
    createdAt: '2026-10-21T10:15:00+08:00',
    reviewedBy: '林清',
    reviewedAt: '2026-10-21T14:30:00+08:00',
    postedBy: '朱峰',
    postedAt: '2026-10-21T15:40:00+08:00',
    attachments: [{ name: '设备采购清单.xlsx', size: 55600 }],
    lines: [
      { summary: '办公电脑与显示器', accountCode: '1601', debit: 48600, credit: 0, auxiliary: {} },
      { summary: '进项税额（13%）', accountCode: '222101', debit: 6318, credit: 0, auxiliary: {} },
      { summary: '一般户付款', accountCode: '100202', debit: 0, credit: 54918, auxiliary: {} }
    ]
  }
]

const round2 = value => Math.round((Number(value) || 0) * 100) / 100

function clone(value) {
  return JSON.parse(JSON.stringify(value))
}

function accountId(code) {
  return `acc_${code}`
}

/** 期间科目数据：2026-12 为基准，更早期间按系数折算，2027-01 结转期初且无发生额 */
function periodAccounts(period) {
  const meta = PERIODS.find(item => item.id === period) || PERIODS[2]

  if (period === '2027-01') {
    const carried = BASE_ACCOUNTS.map(item => {
      const closing = item.direction === 'DEBIT'
        ? item.opening + item.debit - item.credit
        : item.opening + item.credit - item.debit
      return { ...item, opening: round2(closing), debit: 0, credit: 0 }
    })
    const profitLoss = carried.filter(item => item.category === 'PROFIT_LOSS')
    const netProfit = profitLoss.reduce(
      (sum, item) => sum + (item.direction === 'CREDIT' ? item.opening : -item.opening),
      0
    )
    profitLoss.forEach(item => {
      item.opening = 0
    })
    const profit = carried.find(item => item.code === '3103')
    if (profit) {
      profit.opening = round2(profit.opening + netProfit)
    }
    return carried
  }

  const factor = meta.factor
  const scaled = BASE_ACCOUNTS.map(item => ({
    ...item,
    opening: round2(item.opening * factor),
    debit: round2(item.debit * factor),
    credit: round2(item.credit * factor)
  }))
  if (period === '2026-12') {
    return scaled
  }
  // 历史期间：抹平分位四舍五入差额，保证试算平衡（借方发生与贷方发生须全额对齐）
  const debitTotal = scaled.reduce((sum, item) => sum + item.debit, 0)
  const creditTotal = scaled.reduce((sum, item) => sum + item.credit, 0)
  const diff = round2(debitTotal - creditTotal)
  const plug = scaled.find(item => item.code === '3104')
  if (plug && diff !== 0) {
    if (diff > 0) {
      plug.credit = round2(plug.credit + diff)
    } else {
      plug.debit = round2(plug.debit + Math.abs(diff))
    }
  }
  return scaled
}

export function closingOf(account) {
  return round2(
    account.direction === 'DEBIT'
      ? account.opening + account.debit - account.credit
      : account.opening + account.credit - account.debit
  )
}

/** 科目树 + 余额：父科目汇总子科目发生额 */
export function buildTreeFromAccounts(accounts, period = '2026-12') {
  const nodes = accounts.map(item => ({
    id: item.id || accountId(item.code),
    code: item.code,
    name: item.name,
    category: item.category,
    direction: item.direction,
    auxiliary: item.auxiliary || [],
    remark: item.remark || '',
    parentId: item.parentId !== undefined
      ? item.parentId
      : (item.parentCode ? accountId(item.parentCode) : ''),
    status: item.status || 'ACTIVE',
    level: (item.parentId || item.parentCode) ? 2 : 1,
    isLeaf: true,
    opening: round2(item.opening),
    debit: round2(item.debit),
    credit: round2(item.credit),
    closing: closingOf(item)
  }))

  const byId = new Map(nodes.map(node => [node.id, node]))
  nodes.forEach(node => {
    node.children = []
  })
  nodes.forEach(node => {
    if (node.parentId && byId.has(node.parentId)) {
      byId.get(node.parentId).children.push(node)
      byId.get(node.parentId).isLeaf = false
    }
  })

  const rollup = node => {
    if (!node.children.length) {
      return node
    }
    node.children.forEach(rollup)
    node.opening = round2(node.children.reduce((sum, item) => sum + item.opening, 0))
    node.debit = round2(node.children.reduce((sum, item) => sum + item.debit, 0))
    node.credit = round2(node.children.reduce((sum, item) => sum + item.credit, 0))
    node.closing = round2(node.children.reduce((sum, item) => sum + item.closing, 0))
    return node
  }

  const roots = nodes.filter(node => !node.parentId).map(rollup)
  const leaves = nodes.filter(node => node.isLeaf)
  return {
    period,
    items: nodes,
    roots,
    totals: {
      accountCount: nodes.length,
      leafCount: leaves.length,
      debitClosing: round2(leaves.reduce((sum, node) => sum + (node.direction === 'DEBIT' ? node.closing : 0), 0)),
      creditClosing: round2(leaves.reduce((sum, node) => sum + (node.direction === 'CREDIT' ? node.closing : 0), 0))
    }
  }
}

export function buildAccountTree(period = '2026-12') {
  return buildTreeFromAccounts(periodAccounts(period), period)
}

export function buildPeriodAccounts(period = '2026-12') {
  return periodAccounts(period)
}

/** 凭证行补齐科目名称与借贷方向，便于列表与详情直接渲染 */
function enrichVoucher(voucher, accounts) {
  const byCode = new Map(accounts.map(item => [item.code, item]))
  const lines = voucher.lines.map((line, index) => {
    const account = byCode.get(line.accountCode)
    return {
      id: `${voucher.id}_l${index + 1}`,
      summary: line.summary,
      accountId: accountId(line.accountCode),
      accountCode: line.accountCode,
      accountName: account ? account.name : line.accountCode,
      direction: account ? account.direction : 'DEBIT',
      debit: round2(line.debit),
      credit: round2(line.credit),
      auxiliary: line.auxiliary || {}
    }
  })
  const debitTotal = round2(lines.reduce((sum, line) => sum + line.debit, 0))
  const creditTotal = round2(lines.reduce((sum, line) => sum + line.credit, 0))
  return {
    ...voucher,
    attachments: voucher.attachments || [],
    lines,
    debitTotal,
    creditTotal,
    balanced: debitTotal === creditTotal
  }
}

/** 科目余额表：期初/本期/期末按借贷方向展开 */
export function buildLedgerFromAccounts(accounts, period = '2026-12') {
  const rows = accounts
    .filter(item => item.opening !== 0 || item.debit !== 0 || item.credit !== 0)
    .sort((a, b) => a.code.localeCompare(b.code))
    .map(item => {
      const closing = closingOf(item)
      return {
        accountId: accountId(item.code),
        accountCode: item.code,
        accountName: item.name,
        direction: item.direction,
        openingDebit: item.direction === 'DEBIT' ? round2(item.opening) : 0,
        openingCredit: item.direction === 'CREDIT' ? round2(item.opening) : 0,
        periodDebit: round2(item.debit),
        periodCredit: round2(item.credit),
        closingDebit: item.direction === 'DEBIT' ? closing : 0,
        closingCredit: item.direction === 'CREDIT' ? closing : 0
      }
    })
  const totals = rows.reduce(
    (acc, row) => ({
      openingDebit: round2(acc.openingDebit + row.openingDebit),
      openingCredit: round2(acc.openingCredit + row.openingCredit),
      periodDebit: round2(acc.periodDebit + row.periodDebit),
      periodCredit: round2(acc.periodCredit + row.periodCredit),
      closingDebit: round2(acc.closingDebit + row.closingDebit),
      closingCredit: round2(acc.closingCredit + row.closingCredit)
    }),
    { openingDebit: 0, openingCredit: 0, periodDebit: 0, periodCredit: 0, closingDebit: 0, closingCredit: 0 }
  )
  return {
    period,
    periodName: (PERIODS.find(item => item.id === period) || {}).name || period,
    rows,
    totals,
    balanced: totals.periodDebit === totals.periodCredit && totals.closingDebit === totals.closingCredit
  }
}

export function buildLedger(period = '2026-12') {
  return buildLedgerFromAccounts(periodAccounts(period), period)
}

function valueOf(accounts, code) {
  const account = accounts.find(item => item.code === code)
  return account ? closingOf(account) : 0
}

function openingOf(accounts, code) {
  const account = accounts.find(item => item.code === code)
  return account ? round2(account.opening) : 0
}

function sumCodes(accounts, codes, getter) {
  return round2(codes.reduce((sum, code) => sum + getter(accounts, code), 0))
}

/** 资产负债表：由科目余额派生，含未结转损益，资产 = 负债 + 所有者权益 */
export function buildBalanceSheet(period = '2026-12') {
  const accounts = periodAccounts(period)
  const plAccounts = accounts.filter(item => item.category === 'PROFIT_LOSS')
  // 贷方发生额减借方发生额即当期损益，收入为正、成本费用为负
  const profit = round2(plAccounts.reduce((sum, item) => sum + item.credit - item.debit, 0))
  const cashCodes = ['1001', '100201', '100202', '1012']
  const inventoryCodes = ['1403', '1405', '4001', '4101']
  const taxCodes = ['222101', '222102']
  const assetTotal = round2(
    sumCodes(accounts, cashCodes, valueOf) +
    sumCodes(accounts, ['1122', '1123', '1221'], valueOf) +
    sumCodes(accounts, inventoryCodes, valueOf) +
    valueOf(accounts, '1601') - valueOf(accounts, '1602') +
    valueOf(accounts, '1701')
  )
  const assetOpening = round2(
    sumCodes(accounts, cashCodes, openingOf) +
    sumCodes(accounts, ['1122', '1123', '1221'], openingOf) +
    sumCodes(accounts, inventoryCodes, openingOf) +
    openingOf(accounts, '1601') - openingOf(accounts, '1602') +
    openingOf(accounts, '1701')
  )
  const liabilityTotal = round2(
    sumCodes(accounts, ['2001', '2202', '2203', '2211', '2241'], valueOf) +
    sumCodes(accounts, taxCodes, valueOf)
  )
  const liabilityOpening = round2(
    sumCodes(accounts, ['2001', '2202', '2203', '2211', '2241'], openingOf) +
    sumCodes(accounts, taxCodes, openingOf)
  )
  const equityBase = round2(
    sumCodes(accounts, ['3001', '3103', '3104'], valueOf)
  )
  const equityBaseOpening = round2(
    sumCodes(accounts, ['3001', '3103', '3104'], openingOf)
  )
  const equityTotal = round2(equityBase + profit)
  const equityOpening = round2(equityBaseOpening)

  return {
    period,
    currency: 'CNY',
    assets: [
      { kind: 'heading', name: '流动资产：' },
      { name: '货币资金', closing: sumCodes(accounts, cashCodes, valueOf), opening: sumCodes(accounts, cashCodes, openingOf) },
      { name: '应收账款', closing: valueOf(accounts, '1122'), opening: openingOf(accounts, '1122') },
      { name: '预付账款', closing: valueOf(accounts, '1123'), opening: openingOf(accounts, '1123') },
      { name: '其他应收款', closing: valueOf(accounts, '1221'), opening: openingOf(accounts, '1221') },
      { name: '存货', closing: sumCodes(accounts, inventoryCodes, valueOf), opening: sumCodes(accounts, inventoryCodes, openingOf) },
      { kind: 'subtotal', name: '流动资产合计', closing: round2(sumCodes(accounts, cashCodes, valueOf) + sumCodes(accounts, ['1122', '1123', '1221'], valueOf) + sumCodes(accounts, inventoryCodes, valueOf)), opening: round2(sumCodes(accounts, cashCodes, openingOf) + sumCodes(accounts, ['1122', '1123', '1221'], openingOf) + sumCodes(accounts, inventoryCodes, openingOf)) },
      { kind: 'heading', name: '非流动资产：' },
      { name: '固定资产原价', closing: valueOf(accounts, '1601'), opening: openingOf(accounts, '1601') },
      { name: '减：累计折旧', closing: valueOf(accounts, '1602'), opening: openingOf(accounts, '1602') },
      { name: '固定资产账面价值', closing: round2(valueOf(accounts, '1601') - valueOf(accounts, '1602')), opening: round2(openingOf(accounts, '1601') - openingOf(accounts, '1602')) },
      { name: '无形资产', closing: valueOf(accounts, '1701'), opening: openingOf(accounts, '1701') },
      { kind: 'subtotal', name: '非流动资产合计', closing: round2(valueOf(accounts, '1601') - valueOf(accounts, '1602') + valueOf(accounts, '1701')), opening: round2(openingOf(accounts, '1601') - openingOf(accounts, '1602') + openingOf(accounts, '1701')) },
      { kind: 'total', name: '资产总计', closing: assetTotal, opening: assetOpening }
    ],
    liabilities: [
      { kind: 'heading', name: '流动负债：' },
      { name: '短期借款', closing: valueOf(accounts, '2001'), opening: openingOf(accounts, '2001') },
      { name: '应付账款', closing: valueOf(accounts, '2202'), opening: openingOf(accounts, '2202') },
      { name: '预收账款', closing: valueOf(accounts, '2203'), opening: openingOf(accounts, '2203') },
      { name: '应付职工薪酬', closing: valueOf(accounts, '2211'), opening: openingOf(accounts, '2211') },
      { name: '应交税费', closing: sumCodes(accounts, taxCodes, valueOf), opening: sumCodes(accounts, taxCodes, openingOf) },
      { name: '其他应付款', closing: valueOf(accounts, '2241'), opening: openingOf(accounts, '2241') },
      { kind: 'total', name: '负债合计', closing: liabilityTotal, opening: liabilityOpening }
    ],
    equity: [
      { kind: 'heading', name: '所有者权益：' },
      { name: '实收资本', closing: valueOf(accounts, '3001'), opening: openingOf(accounts, '3001') },
      { name: '本年利润', closing: valueOf(accounts, '3103'), opening: openingOf(accounts, '3103') },
      { name: '利润分配', closing: valueOf(accounts, '3104'), opening: openingOf(accounts, '3104') },
      { name: '本期损益（未结转）', closing: profit, opening: 0 },
      { kind: 'total', name: '所有者权益合计', closing: equityTotal, opening: equityOpening }
    ],
    totals: {
      assets: { closing: assetTotal, opening: assetOpening },
      liabilities: { closing: liabilityTotal, opening: liabilityOpening },
      equity: { closing: equityTotal, opening: equityOpening },
      liabilitiesAndEquity: { closing: round2(liabilityTotal + equityTotal), opening: round2(liabilityOpening + equityOpening) }
    },
    balanced: assetTotal === round2(liabilityTotal + equityTotal)
  }
}

/** 利润表：本期金额按当期损益科目发生额，本年累计为演示口径 */
export function buildProfitLoss(period = '2026-12') {
  const accounts = periodAccounts(period)
  const revenue = round2(accounts.filter(item => item.code.startsWith('60')).reduce((sum, item) => sum + item.credit - item.debit, 0))
  const cost = round2(accounts.filter(item => item.code === '6401').reduce((sum, item) => sum + item.debit - item.credit, 0))
  const admin = round2(accounts.filter(item => item.code === '6602').reduce((sum, item) => sum + item.debit - item.credit, 0))
  const selling = round2(accounts.filter(item => item.code === '6601').reduce((sum, item) => sum + item.debit - item.credit, 0))
  const finance = round2(accounts.filter(item => item.code === '6603').reduce((sum, item) => sum + item.debit - item.credit, 0))
  const operating = round2(revenue - cost - admin - selling - finance)
  const isCurrent = period === '2026-12'
  const annualRevenue = isCurrent ? 4860000 : round2(revenue)
  const annualCost = isCurrent ? 3012000 : cost
  const annualAdmin = isCurrent ? 842000 : admin
  const annualSelling = isCurrent ? 218000 : selling
  const annualFinance = isCurrent ? 31200 : finance
  const annualTax = isCurrent ? 26400 : 0
  const annualRnd = isCurrent ? 296000 : 0
  const annualOther = isCurrent ? 12000 : 0
  const annualOperating = isCurrent
    ? round2(annualRevenue - annualCost - annualTax - annualSelling - annualAdmin - annualRnd - annualFinance + annualOther)
    : operating
  const annualNonOperating = isCurrent ? 6000 : 0
  const annualTotal = round2(annualOperating - annualNonOperating)
  const annualIncomeTax = isCurrent ? 68400 : 0
  const annualNet = round2(annualTotal - annualIncomeTax)

  return {
    period,
    rows: [
      { kind: 'total', name: '一、营业收入', current: revenue, year: annualRevenue },
      { name: '减：营业成本', current: cost, year: annualCost, indent: 1 },
      { name: '税金及附加', current: 0, year: annualTax, indent: 1 },
      { name: '销售费用', current: selling, year: annualSelling, indent: 1 },
      { name: '管理费用', current: admin, year: annualAdmin, indent: 1 },
      { name: '研发费用', current: 0, year: annualRnd, indent: 1 },
      { name: '财务费用', current: finance, year: annualFinance, indent: 1 },
      { name: '加：其他收益', current: 0, year: annualOther, indent: 1 },
      { kind: 'subtotal', name: '二、营业利润', current: operating, year: annualOperating },
      { name: '减：营业外支出', current: 0, year: annualNonOperating, indent: 1 },
      { kind: 'subtotal', name: '三、利润总额', current: operating, year: annualTotal },
      { name: '减：所得税费用', current: 0, year: annualIncomeTax, indent: 1 },
      { kind: 'total', name: '四、净利润', current: operating, year: annualNet }
    ],
    totals: { current: operating, year: annualNet }
  }
}

/** 现金流量表：本期与本年累计口径，期末现金与货币资金余额一致 */
export function buildCashFlow(period = '2026-12') {
  const accounts = periodAccounts(period)
  const cashClosing = round2(['1001', '100201', '100202', '1012'].reduce((sum, code) => sum + valueOf(accounts, code), 0))
  const isCurrent = period === '2026-12'
  const sales = isCurrent ? 212000 : round2(cashClosing * 0.18)
  const otherIn = 0
  const purchase = isCurrent ? 156800 : round2(cashClosing * 0.13)
  const payroll = 0
  const tax = 0
  const otherOut = isCurrent ? 20890 : round2(cashClosing * 0.02)
  const operating = round2(sales + otherIn - purchase - payroll - tax - otherOut)
  const investing = 0
  const financing = 0
  const netIncrease = round2(operating + investing + financing)
  const openingCash = round2(cashClosing - netIncrease)

  const yearOperating = 252000
  const yearInvesting = -486000
  const yearFinancing = 136000
  const yearNet = round2(yearOperating + yearInvesting + yearFinancing)
  return {
    period,
    rows: [
      { kind: 'heading', name: '一、经营活动产生的现金流量' },
      { name: '销售商品、提供劳务收到的现金', current: sales, year: 5180000, indent: 1 },
      { name: '收到其他与经营活动有关的现金', current: otherIn, year: 26000, indent: 1 },
      { name: '购买商品、接受劳务支付的现金', current: -purchase, year: -3120000, indent: 1 },
      { name: '支付给职工以及为职工支付的现金', current: -payroll, year: -1180000, indent: 1 },
      { name: '支付的各项税费', current: -tax, year: -268000, indent: 1 },
      { name: '支付其他与经营活动有关的现金', current: -otherOut, year: -386000, indent: 1 },
      { kind: 'subtotal', name: '经营活动产生的现金流量净额', current: operating, year: yearOperating },
      { kind: 'heading', name: '二、投资活动产生的现金流量' },
      { name: '购建固定资产、无形资产支付的现金', current: 0, year: -486000, indent: 1 },
      { kind: 'subtotal', name: '投资活动产生的现金流量净额', current: investing, year: yearInvesting },
      { kind: 'heading', name: '三、筹资活动产生的现金流量' },
      { name: '取得借款收到的现金', current: 0, year: 500000, indent: 1 },
      { name: '偿还债务支付的现金', current: 0, year: -200000, indent: 1 },
      { name: '分配股利、利润支付的现金', current: 0, year: -164000, indent: 1 },
      { kind: 'subtotal', name: '筹资活动产生的现金流量净额', current: financing, year: yearFinancing },
      { kind: 'total', name: '四、现金及现金等价物净增加额', current: netIncrease, year: yearNet },
      { name: '加：期初现金及现金等价物余额', current: openingCash, year: 2889310 },
      { kind: 'total', name: '五、期末现金及现金等价物余额', current: cashClosing, year: cashClosing }
    ],
    totals: { netIncrease, closing: cashClosing },
    balanced: round2(openingCash + netIncrease) === cashClosing
  }
}

/** 明细账：按科目汇总已记账凭证行，逐笔结出余额 */
export function buildJournal(period = '2026-12', accountCode = '100201', vouchers = [], fallback = null) {
  const accounts = periodAccounts(period)
  const account = accounts.find(item => item.code === accountCode) || fallback || accounts[0]
  const ledgerRow = buildLedger(period).rows.find(item => item.accountCode === account.code)
  const opening = ledgerRow
    ? (account.direction === 'DEBIT' ? ledgerRow.openingDebit : ledgerRow.openingCredit)
    : 0
  const entries = vouchers
    .filter(item => item.period === period && item.status === 'POSTED')
    .flatMap(item => item.lines
      .filter(line => line.accountCode === account.code)
      .map(line => ({
        date: item.date,
        voucherId: item.id,
        voucherNo: item.no,
        summary: line.summary || item.summary,
        debit: line.debit,
        credit: line.credit
      })))
    .sort((a, b) => (a.date === b.date ? a.voucherNo.localeCompare(b.voucherNo) : a.date.localeCompare(b.date)))

  let balance = opening
  const rows = entries.map(entry => {
    balance = account.direction === 'DEBIT'
      ? round2(balance + entry.debit - entry.credit)
      : round2(balance + entry.credit - entry.debit)
    return { ...entry, balance }
  })
  return {
    period,
    account: { code: account.code, name: account.name, direction: account.direction },
    opening,
    rows,
    totals: {
      debit: round2(rows.reduce((sum, row) => sum + row.debit, 0)),
      credit: round2(rows.reduce((sum, row) => sum + row.credit, 0)),
      balance
    }
  }
}

export function createSeed() {
  const accounts = periodAccounts('2026-12')
  const vouchers = clone(RAW_VOUCHERS).map(item => enrichVoucher(item, accounts))
  return {
    accounts,
    periods: clone(PERIODS),
    vouchers,
    nextSerial: 11
  }
}

export const MOCK_ACCOUNT_BASE = BASE_ACCOUNTS
export const MOCK_PERIOD_BASE = PERIODS
