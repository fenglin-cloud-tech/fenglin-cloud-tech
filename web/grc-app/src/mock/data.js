// 丰麟云合同 · 合同全生命周期演示数据
// 合同日期按当前日期动态偏移，保证看板、到期提醒与履约里程碑始终处于可演示状态
import { addDays, today } from '../format'

const BASE = today()

function at(date, time = '09:30:00') {
  return `${date}T${time}`
}

function shift(days, time) {
  return at(addDays(BASE, days), time)
}

const PARTY_SEED = [
  {
    id: 'cp_001',
    code: 'CP-0001',
    name: '华东智造股份有限公司',
    shortName: '华东智造',
    type: 'CUSTOMER',
    creditCode: '91310000MA1FL8X23K',
    contact: '王海峰',
    phone: '021-6888 3201',
    email: 'wanghaifeng@hdzz.com',
    address: '上海市浦东新区金桥路 1688 号',
    status: 'ACTIVE',
    level: 'A',
    contractCount: 4,
    totalAmount: 12860000,
    lastContractAt: addDays(BASE, -12),
    remark: '战略客户，年度框架内滚动下单，回款记录良好。'
  },
  {
    id: 'cp_002',
    code: 'CP-0002',
    name: '云启数科（杭州）有限公司',
    shortName: '云启数科',
    type: 'SUPPLIER',
    creditCode: '91330106MA2B7K9L4C',
    contact: '林晓峰',
    phone: '0571-8899 6210',
    email: 'linxf@yunqi-tech.com',
    address: '杭州市西湖区文三路 478 号',
    status: 'ACTIVE',
    level: 'A',
    contractCount: 3,
    totalAmount: 6480000,
    lastContractAt: addDays(BASE, -40),
    remark: '云平台与数据中台核心服务商，SLA 达成率 99.95%。'
  },
  {
    id: 'cp_003',
    code: 'CP-0003',
    name: '宁波精工机械有限公司',
    shortName: '宁波精工',
    type: 'SUPPLIER',
    creditCode: '91330201MA2GQ6Y18X',
    contact: '陈国栋',
    phone: '0574-8766 1108',
    email: 'chengd@nbjg.com.cn',
    address: '宁波市北仑区大港工业城 12 号',
    status: 'WATCH',
    level: 'B',
    contractCount: 5,
    totalAmount: 9360000,
    lastContractAt: addDays(BASE, -65),
    remark: '交付周期波动较大，近两批次存在延期，重点关注履约进度。'
  },
  {
    id: 'cp_004',
    code: 'CP-0004',
    name: '恒远物流集团有限公司',
    shortName: '恒远物流',
    type: 'PARTNER',
    creditCode: '91440300MA5F8R2N6T',
    contact: '周立新',
    phone: '0755-2668 9921',
    email: 'zhoulx@hengyuan-logistics.com',
    address: '深圳市南山区物流园三号路 9 号',
    status: 'ACTIVE',
    level: 'A',
    contractCount: 2,
    totalAmount: 5400000,
    lastContractAt: addDays(BASE, -90),
    remark: '全国干线运输合作方，旺季运力保障需提前 15 天确认。'
  },
  {
    id: 'cp_005',
    code: 'CP-0005',
    name: '汇通置业有限公司',
    shortName: '汇通置业',
    type: 'SUPPLIER',
    creditCode: '91310115MA1K4B7P0H',
    contact: '赵敏',
    phone: '021-5208 7733',
    email: 'zhaomin@huitong-re.com',
    address: '上海市徐汇区漕溪北路 88 号',
    status: 'ACTIVE',
    level: 'B',
    contractCount: 2,
    totalAmount: 960000,
    lastContractAt: addDays(BASE, -140),
    remark: '办公场地出租方，续租需提前 60 天发起。'
  },
  {
    id: 'cp_006',
    code: 'CP-0006',
    name: '星海医疗科技股份有限公司',
    shortName: '星海医疗',
    type: 'CUSTOMER',
    creditCode: '91320100MA1M9T6P2W',
    contact: '许志远',
    phone: '025-8366 1188',
    email: 'xuzhiyuan@xinghai-med.com',
    address: '南京市江宁区科学园天元中路 58 号',
    status: 'ACTIVE',
    level: 'A',
    contractCount: 3,
    totalAmount: 11400000,
    lastContractAt: addDays(BASE, -8),
    remark: '医疗信息化重点客户，合同审批需法务与财务并行会签。'
  },
  {
    id: 'cp_007',
    code: 'CP-0007',
    name: '智联数据服务有限公司',
    shortName: '智联数据',
    type: 'PARTNER',
    creditCode: '91110108MA01L5Q67N',
    contact: '孙可',
    phone: '010-6278 3390',
    email: 'sunke@zhilian-data.com',
    address: '北京市海淀区中关村东路 66 号',
    status: 'WATCH',
    level: 'B',
    contractCount: 2,
    totalAmount: 0,
    lastContractAt: addDays(BASE, -22),
    remark: '数据交换合作方，保密协议需完成年度复审。'
  },
  {
    id: 'cp_008',
    code: 'CP-0008',
    name: '华信管理咨询有限公司',
    shortName: '华信咨询',
    type: 'SUPPLIER',
    creditCode: '91310000MA1G9K2R3D',
    contact: '顾晓宁',
    phone: '021-6336 5520',
    email: 'guxn@huaxin-consulting.com',
    address: '上海市黄浦区中山南路 100 号',
    status: 'ACTIVE',
    level: 'A',
    contractCount: 3,
    totalAmount: 3260000,
    lastContractAt: addDays(BASE, -35),
    remark: '流程咨询与实施服务商，顾问团队稳定。'
  },
  {
    id: 'cp_009',
    code: 'CP-0009',
    name: '远洋装备制造有限公司',
    shortName: '远洋装备',
    type: 'CUSTOMER',
    creditCode: '91370200MA3N7C8T5F',
    contact: '刘洋',
    phone: '0532-8577 9012',
    email: 'liuyang@yuanyang-equip.com',
    address: '青岛市黄岛区海西路 216 号',
    status: 'ACTIVE',
    level: 'B',
    contractCount: 2,
    totalAmount: 5100000,
    lastContractAt: addDays(BASE, -55),
    remark: '出口成套设备客户，结算币种为人民币。'
  }
]

const CLAUSE_SEED = [
  {
    id: 'cl_001',
    code: 'CL-001',
    title: '合同标的与交付',
    category: '交付条款',
    risk: 'MEDIUM',
    required: true,
    usageCount: 46,
    content:
      '乙方应按照附件《交付清单》约定的规格、数量与时间完成交付。交付地点为甲方指定地点，运输、保险及卸货费用由乙方承担。交付前 3 个工作日，乙方应书面通知甲方验收安排。'
  },
  {
    id: 'cl_002',
    code: 'CL-002',
    title: '价款与支付方式',
    category: '价款条款',
    risk: 'LOW',
    required: true,
    usageCount: 52,
    content:
      '合同含税总价为人民币壹佰万元整（¥1,000,000.00），税率 6%。合同生效后 10 个工作日内支付 30% 预付款；验收合格后支付 60%；质保期满支付 10% 尾款。所有款项以银行转账方式支付。'
  },
  {
    id: 'cl_003',
    code: 'CL-003',
    title: '违约责任',
    category: '责任条款',
    risk: 'HIGH',
    required: true,
    usageCount: 41,
    content:
      '任何一方违反本合同约定，应赔偿守约方因此遭受的直接损失。乙方逾期交付的，每逾期一日按合同总价的 0.5‰ 支付违约金；逾期超过 30 日，甲方有权解除合同并要求乙方支付合同总价 10% 的违约金。'
  },
  {
    id: 'cl_004',
    code: 'CL-004',
    title: '知识产权归属',
    category: '知识产权',
    risk: 'HIGH',
    required: true,
    usageCount: 33,
    content:
      '乙方为履行本合同专门开发的交付成果，其知识产权归甲方所有；乙方原有知识产权及通用组件仍归乙方所有，但乙方授予甲方永久、不可撤销、可转授的使用许可。任何第三方侵权主张由乙方负责处理并承担赔偿责任。'
  },
  {
    id: 'cl_005',
    code: 'CL-005',
    title: '保密义务',
    category: '保密条款',
    risk: 'MEDIUM',
    required: true,
    usageCount: 57,
    content:
      '双方对因履行本合同知悉的对方商业秘密、技术资料与经营信息承担保密义务，保密期限自合同签署之日起至合同终止后 5 年。未经对方书面同意，不得向任何第三方披露或用于本合同之外的用途。'
  },
  {
    id: 'cl_006',
    code: 'CL-006',
    title: '数据安全与合规',
    category: '合规条款',
    risk: 'HIGH',
    required: true,
    usageCount: 29,
    content:
      '涉及个人信息或重要数据的处理，应遵守《数据安全法》《个人信息保护法》及等保三级要求。乙方不得将数据出境或用于模型训练；发生数据安全事件应在 2 小时内通知甲方并配合处置。'
  },
  {
    id: 'cl_007',
    code: 'CL-007',
    title: '验收标准与质保',
    category: '质量条款',
    risk: 'LOW',
    required: true,
    usageCount: 44,
    content:
      '甲方应在交付后 10 个工作日内完成验收，验收标准以附件《技术规格书》为准。质保期为验收合格之日起 12 个月，质保期内非甲方原因造成的故障由乙方免费修复。'
  },
  {
    id: 'cl_008',
    code: 'CL-008',
    title: '合同解除与终止',
    category: '终止条款',
    risk: 'MEDIUM',
    required: false,
    usageCount: 26,
    content:
      '经双方协商一致可书面解除本合同。一方严重违约且在收到守约方书面催告后 15 日内仍未纠正的，守约方有权单方解除合同。合同解除不影响已发生的付款义务、保密义务与争议解决条款的效力。'
  },
  {
    id: 'cl_009',
    code: 'CL-009',
    title: '不可抗力',
    category: '通用条款',
    risk: 'LOW',
    required: true,
    usageCount: 48,
    content:
      '因不可抗力导致合同无法履行或延迟履行的，受影响方应在事件发生后 5 日内提供有效证明，双方协商延期或部分免除责任。不可抗力持续超过 60 日的，任何一方有权解除合同。'
  },
  {
    id: 'cl_010',
    code: 'CL-010',
    title: '争议解决与管辖',
    category: '争议解决',
    risk: 'LOW',
    required: true,
    usageCount: 51,
    content:
      '因本合同引起的争议，双方应友好协商解决；协商不成的，任一方可向甲方所在地有管辖权的人民法院提起诉讼。诉讼期间，双方应继续履行无争议部分。'
  },
  {
    id: 'cl_011',
    code: 'CL-011',
    title: '反腐败与商业道德',
    category: '合规条款',
    risk: 'MEDIUM',
    required: true,
    usageCount: 38,
    content:
      '双方承诺遵守反腐败法律法规，不得直接或间接向对方员工、代理人提供不正当利益。违反本条款的，守约方有权立即解除合同并要求赔偿全部损失。'
  },
  {
    id: 'cl_012',
    code: 'CL-012',
    title: '续约与价格调整',
    category: '续约条款',
    risk: 'MEDIUM',
    required: false,
    usageCount: 21,
    content:
      '合同期满前 60 日，双方可协商续签。续签价格调整幅度不超过上一合同年度服务单价的 5%，调整需以书面补充协议确认。'
  }
]

const CLAUSE_MAP = CLAUSE_SEED.reduce((result, item) => {
  result[item.id] = item
  return result
}, {})

function clauses(ids) {
  return ids.map(id => ({ ...CLAUSE_MAP[id] })).filter(Boolean)
}

const TEMPLATE_SEED = [
  {
    id: 'tpl_001',
    code: 'TPL-SALES-001',
    name: '标准销售合同（设备类）',
    type: 'SALES',
    version: 'v3.2',
    status: 'PUBLISHED',
    description: '适用于成套设备、硬件产品的销售交付，含验收、质保与知识产权保护条款。',
    owner: '法务部 · 王敏',
    usageCount: 38,
    updatedAt: addDays(BASE, -16),
    clauseIds: ['cl_001', 'cl_002', 'cl_003', 'cl_004', 'cl_007', 'cl_010']
  },
  {
    id: 'tpl_002',
    code: 'TPL-SERVICE-002',
    name: '服务采购合同（运维类）',
    type: 'SERVICE',
    version: 'v2.1',
    status: 'PUBLISHED',
    description: '适用于云平台、系统运维与技术支持服务，含 SLA、数据安全与保密条款。',
    owner: '法务部 · 王敏',
    usageCount: 27,
    updatedAt: addDays(BASE, -32),
    clauseIds: ['cl_002', 'cl_005', 'cl_006', 'cl_007', 'cl_010']
  },
  {
    id: 'tpl_003',
    code: 'TPL-PURCHASE-003',
    name: '采购框架协议',
    type: 'PURCHASE',
    version: 'v1.6',
    status: 'PUBLISHED',
    description: '适用于年度采购框架，约定价格机制、下单流程与质量责任。',
    owner: '采购中心 · 陈国栋',
    usageCount: 19,
    updatedAt: addDays(BASE, -48),
    clauseIds: ['cl_001', 'cl_002', 'cl_003', 'cl_007', 'cl_011']
  },
  {
    id: 'tpl_004',
    code: 'TPL-LEASE-004',
    name: '办公场地租赁合同',
    type: 'LEASE',
    version: 'v1.3',
    status: 'PUBLISHED',
    description: '适用于办公场地租赁，含租金、押金、修缮责任与提前解约条款。',
    owner: '综合管理部 · 赵敏',
    usageCount: 12,
    updatedAt: addDays(BASE, -70),
    clauseIds: ['cl_002', 'cl_003', 'cl_008', 'cl_009', 'cl_010']
  },
  {
    id: 'tpl_005',
    code: 'TPL-NDA-005',
    name: '双向保密协议',
    type: 'NDA',
    version: 'v2.0',
    status: 'PUBLISHED',
    description: '适用于合作洽谈、数据交换与供应商准入场景的双向保密约定。',
    owner: '法务部 · 王敏',
    usageCount: 31,
    updatedAt: addDays(BASE, -25),
    clauseIds: ['cl_005', 'cl_006', 'cl_009', 'cl_010']
  }
]

function partyOf(id) {
  return PARTY_SEED.find(item => item.id === id) || PARTY_SEED[0]
}

function approvalsFor(status) {
  const nodes = [
    { node: '商务初审', approver: '陈涛' },
    { node: '法务会签', approver: '王敏' },
    { node: '财务会签', approver: '李思' },
    { node: '总经理审批', approver: '周敏' }
  ]
  if (status === 'DRAFT') {
    return []
  }
  if (status === 'PENDING_APPROVAL') {
    return [
      { ...nodes[0], status: 'APPROVED', comment: '商务条款与报价符合授权，同意提交。', at: shift(-2, '10:20:00') },
      { ...nodes[1], status: 'PENDING', comment: '', at: '' },
      { ...nodes[2], status: 'PENDING', comment: '', at: '' }
    ].map((item, index) => ({ id: `ap_${index + 1}`, ...item }))
  }
  if (status === 'REJECTED') {
    return [
      { ...nodes[0], status: 'APPROVED', comment: '商务条款无异议。', at: shift(-4, '10:20:00') },
      { ...nodes[1], status: 'REJECTED', comment: '违约责任条款未覆盖逾期交付上限，请补充后重新提交。', at: shift(-3, '15:40:00') }
    ].map((item, index) => ({ id: `ap_${index + 1}`, ...item }))
  }
  return nodes.map((item, index) => ({
    id: `ap_${index + 1}`,
    ...item,
    status: 'APPROVED',
    comment: index === 1 ? '条款已按法务意见修订，同意用印。' : '同意。',
    at: shift(-5 + index, '11:00:00')
  }))
}

function signaturesFor(status, party, signDate) {
  if (!['APPROVED', 'ACTIVE', 'EXPIRED', 'TERMINATED', 'ARCHIVED'].includes(status)) {
    return []
  }
  const signed = ['ACTIVE', 'EXPIRED', 'TERMINATED', 'ARCHIVED'].includes(status)
  return [
    {
      id: 'sg_1',
      party: '丰麟云创科技有限公司',
      signer: '周敏',
      method: 'ESIGN',
      status: signed ? 'SIGNED' : 'PENDING',
      signedAt: signed ? at(signDate, '14:10:00') : ''
    },
    {
      id: 'sg_2',
      party: party.name,
      signer: party.contact,
      method: 'ESIGN',
      status: signed ? 'SIGNED' : 'PENDING',
      signedAt: signed ? at(signDate, '16:30:00') : ''
    }
  ]
}

function milestonesFor(status, offsetDays = 30) {
  const done = ['EXPIRED', 'ARCHIVED'].includes(status)
  const active = ['ACTIVE', 'TERMINATED'].includes(status)
  return [
    {
      id: 'ms_1',
      name: '合同签署与生效',
      plannedDate: shift(-90),
      actualDate: shift(-88),
      status: 'DONE',
      owner: '陈涛',
      amount: 0,
      remark: '双方完成电子签章'
    },
    {
      id: 'ms_2',
      name: '首批交付与验收',
      plannedDate: shift(-20),
      actualDate: done || active ? shift(-18) : '',
      status: done ? 'DONE' : active ? 'DONE' : 'PENDING',
      owner: '项目交付部',
      amount: 0,
      remark: '按技术规格书完成验收'
    },
    {
      id: 'ms_3',
      name: '中期履约检查',
      plannedDate: shift(Math.max(8, Math.floor(offsetDays / 2))),
      actualDate: '',
      status: active ? 'IN_PROGRESS' : 'PENDING',
      owner: '合同负责人',
      amount: 0,
      remark: '核对交付进度与付款节点'
    },
    {
      id: 'ms_4',
      name: '验收结算与尾款',
      plannedDate: shift(offsetDays),
      actualDate: done ? shift(offsetDays) : '',
      status: done ? 'DONE' : 'PENDING',
      owner: '财务共享中心',
      amount: 0,
      remark: '质保金按合同约定结算'
    }
  ]
}

const CONTRACT_SEED = [
  {
    id: 'ctr_001',
    contractNo: 'CR-2026-001',
    name: '智能制造产线升级项目销售合同',
    type: 'SALES',
    status: 'ACTIVE',
    owner: '陈涛',
    department: '智能制造事业部',
    counterpartyId: 'cp_001',
    amount: 3860000,
    signDate: addDays(BASE, -168),
    effectiveDate: addDays(BASE, -160),
    expireDate: addDays(BASE, 12),
    autoRenew: false,
    templateId: 'tpl_001',
    clauseIds: ['cl_001', 'cl_002', 'cl_003', 'cl_004', 'cl_007', 'cl_010'],
    createdAt: addDays(BASE, -180),
    changeSummary: '因产线扩容追加两组视觉检测工位，合同金额由 356 万元调整为 386 万元。',
    previousAmount: 3560000
  },
  {
    id: 'ctr_002',
    contractNo: 'CR-2026-002',
    name: '云平台年度运维服务合同',
    type: 'SERVICE',
    status: 'ACTIVE',
    owner: '李思',
    department: '信息技术中心',
    counterpartyId: 'cp_002',
    amount: 1280000,
    signDate: addDays(BASE, -155),
    effectiveDate: addDays(BASE, -150),
    expireDate: addDays(BASE, 25),
    autoRenew: true,
    templateId: 'tpl_002',
    clauseIds: ['cl_002', 'cl_005', 'cl_006', 'cl_007', 'cl_010'],
    createdAt: addDays(BASE, -170)
  },
  {
    id: 'ctr_003',
    contractNo: 'CR-2026-003',
    name: '精密传动部件采购框架合同',
    type: 'PURCHASE',
    status: 'ACTIVE',
    owner: '陈国栋',
    department: '采购中心',
    counterpartyId: 'cp_003',
    amount: 920000,
    signDate: addDays(BASE, -120),
    effectiveDate: addDays(BASE, -115),
    expireDate: addDays(BASE, 58),
    autoRenew: true,
    templateId: 'tpl_003',
    clauseIds: ['cl_001', 'cl_002', 'cl_003', 'cl_007', 'cl_011'],
    createdAt: addDays(BASE, -140)
  },
  {
    id: 'ctr_004',
    contractNo: 'CR-2026-004',
    name: '全国干线运输服务框架协议',
    type: 'FRAMEWORK',
    status: 'ACTIVE',
    owner: '刘洋',
    department: '供应链管理部',
    counterpartyId: 'cp_004',
    amount: 2400000,
    signDate: addDays(BASE, -320),
    effectiveDate: addDays(BASE, -300),
    expireDate: addDays(BASE, 180),
    autoRenew: true,
    templateId: 'tpl_003',
    clauseIds: ['cl_001', 'cl_002', 'cl_003', 'cl_008', 'cl_010'],
    createdAt: addDays(BASE, -340),
    renewSummary: '首年合作运力达成率 98.6%，双方协商续签一年并维持原单价。',
    previousExpireDate: addDays(BASE, -180)
  },
  {
    id: 'ctr_005',
    contractNo: 'CR-2026-005',
    name: '上海研发中心办公场地租赁合同',
    type: 'LEASE',
    status: 'ACTIVE',
    owner: '赵敏',
    department: '综合管理部',
    counterpartyId: 'cp_005',
    amount: 480000,
    signDate: addDays(BASE, -260),
    effectiveDate: addDays(BASE, -245),
    expireDate: addDays(BASE, 300),
    autoRenew: false,
    templateId: 'tpl_004',
    clauseIds: ['cl_002', 'cl_003', 'cl_008', 'cl_009', 'cl_010'],
    createdAt: addDays(BASE, -275)
  },
  {
    id: 'ctr_006',
    contractNo: 'CR-2026-018',
    name: '区域医疗信息化平台建设合同',
    type: 'SALES',
    status: 'PENDING_APPROVAL',
    owner: '陈涛',
    department: '智能制造事业部',
    counterpartyId: 'cp_006',
    amount: 5200000,
    signDate: '',
    effectiveDate: addDays(BASE, 15),
    expireDate: addDays(BASE, 380),
    autoRenew: false,
    templateId: 'tpl_001',
    clauseIds: ['cl_001', 'cl_002', 'cl_003', 'cl_004', 'cl_006', 'cl_007', 'cl_010'],
    createdAt: addDays(BASE, -6)
  },
  {
    id: 'ctr_007',
    contractNo: 'CR-2026-007',
    name: '客户数据保密协议（智联数据）',
    type: 'NDA',
    status: 'PENDING_APPROVAL',
    owner: '王敏',
    department: '法务部',
    counterpartyId: 'cp_007',
    amount: 0,
    signDate: '',
    effectiveDate: addDays(BASE, 5),
    expireDate: addDays(BASE, 735),
    autoRenew: false,
    templateId: 'tpl_005',
    clauseIds: ['cl_005', 'cl_006', 'cl_009', 'cl_010'],
    createdAt: addDays(BASE, -4)
  },
  {
    id: 'ctr_008',
    contractNo: 'CR-2026-008',
    name: '集团流程咨询与实施服务合同',
    type: 'SERVICE',
    status: 'APPROVED',
    owner: '李思',
    department: '企业管理部',
    counterpartyId: 'cp_008',
    amount: 760000,
    signDate: '',
    effectiveDate: addDays(BASE, 10),
    expireDate: addDays(BASE, 220),
    autoRenew: false,
    templateId: 'tpl_002',
    clauseIds: ['cl_002', 'cl_005', 'cl_006', 'cl_007', 'cl_010'],
    createdAt: addDays(BASE, -12)
  },
  {
    id: 'ctr_009',
    contractNo: 'CR-2026-009',
    name: '伺服电机批量采购合同',
    type: 'PURCHASE',
    status: 'DRAFT',
    owner: '陈国栋',
    department: '采购中心',
    counterpartyId: 'cp_003',
    amount: 1100000,
    signDate: '',
    effectiveDate: addDays(BASE, 20),
    expireDate: addDays(BASE, 200),
    autoRenew: false,
    templateId: 'tpl_003',
    clauseIds: ['cl_001', 'cl_002', 'cl_003', 'cl_007', 'cl_011'],
    createdAt: addDays(BASE, -2)
  },
  {
    id: 'ctr_010',
    contractNo: 'CR-2026-010',
    name: '海外成套设备出口销售合同',
    type: 'SALES',
    status: 'DRAFT',
    owner: '刘洋',
    department: '国际业务部',
    counterpartyId: 'cp_009',
    amount: 2750000,
    signDate: '',
    effectiveDate: addDays(BASE, 30),
    expireDate: addDays(BASE, 400),
    autoRenew: false,
    templateId: 'tpl_001',
    clauseIds: ['cl_001', 'cl_002', 'cl_003', 'cl_004', 'cl_006', 'cl_010'],
    createdAt: addDays(BASE, -1)
  },
  {
    id: 'ctr_011',
    contractNo: 'CR-2026-011',
    name: '北京办事处办公场地租赁合同',
    type: 'LEASE',
    status: 'EXPIRED',
    owner: '赵敏',
    department: '综合管理部',
    counterpartyId: 'cp_005',
    amount: 360000,
    signDate: addDays(BASE, -400),
    effectiveDate: addDays(BASE, -380),
    expireDate: addDays(BASE, -20),
    autoRenew: false,
    templateId: 'tpl_004',
    clauseIds: ['cl_002', 'cl_003', 'cl_008', 'cl_009', 'cl_010'],
    createdAt: addDays(BASE, -420)
  },
  {
    id: 'ctr_012',
    contractNo: 'CR-2026-012',
    name: '数据中台运维补充服务合同',
    type: 'SERVICE',
    status: 'EXPIRED',
    owner: '李思',
    department: '信息技术中心',
    counterpartyId: 'cp_002',
    amount: 640000,
    signDate: addDays(BASE, -200),
    effectiveDate: addDays(BASE, -190),
    expireDate: addDays(BASE, -5),
    autoRenew: false,
    templateId: 'tpl_002',
    clauseIds: ['cl_002', 'cl_005', 'cl_006', 'cl_007', 'cl_010'],
    createdAt: addDays(BASE, -210)
  },
  {
    id: 'ctr_013',
    contractNo: 'CR-2026-013',
    name: '华南区域物流合作框架协议',
    type: 'FRAMEWORK',
    status: 'TERMINATED',
    owner: '刘洋',
    department: '供应链管理部',
    counterpartyId: 'cp_004',
    amount: 1500000,
    signDate: addDays(BASE, -250),
    effectiveDate: addDays(BASE, -240),
    expireDate: addDays(BASE, 120),
    autoRenew: false,
    templateId: 'tpl_003',
    clauseIds: ['cl_001', 'cl_002', 'cl_003', 'cl_008', 'cl_010'],
    createdAt: addDays(BASE, -270),
    terminateDate: addDays(BASE, -30),
    terminateReason: '合作方区域网络调整，双方协商一致提前终止，已完成的运输服务据实结算。'
  },
  {
    id: 'ctr_014',
    contractNo: 'CR-2026-014',
    name: '工装夹具采购合同',
    type: 'PURCHASE',
    status: 'ARCHIVED',
    owner: '陈国栋',
    department: '采购中心',
    counterpartyId: 'cp_003',
    amount: 880000,
    signDate: addDays(BASE, -500),
    effectiveDate: addDays(BASE, -480),
    expireDate: addDays(BASE, -120),
    autoRenew: false,
    templateId: 'tpl_003',
    clauseIds: ['cl_001', 'cl_002', 'cl_003', 'cl_007', 'cl_011'],
    createdAt: addDays(BASE, -520),
    archivedAt: addDays(BASE, -90)
  },
  {
    id: 'ctr_015',
    contractNo: 'CR-2026-015',
    name: '智慧园区系统集成销售合同',
    type: 'SALES',
    status: 'REJECTED',
    owner: '陈涛',
    department: '智能制造事业部',
    counterpartyId: 'cp_006',
    amount: 3200000,
    signDate: '',
    effectiveDate: addDays(BASE, 25),
    expireDate: addDays(BASE, 365),
    autoRenew: false,
    templateId: 'tpl_001',
    clauseIds: ['cl_001', 'cl_002', 'cl_003', 'cl_004', 'cl_010'],
    createdAt: addDays(BASE, -8)
  },
  {
    id: 'ctr_016',
    contractNo: 'CR-2026-016',
    name: '核心系统安全评估服务合同',
    type: 'SERVICE',
    status: 'ACTIVE',
    owner: '王敏',
    department: '信息安全部',
    counterpartyId: 'cp_008',
    amount: 260000,
    signDate: addDays(BASE, -110),
    effectiveDate: addDays(BASE, -100),
    expireDate: addDays(BASE, 7),
    autoRenew: false,
    templateId: 'tpl_002',
    clauseIds: ['cl_002', 'cl_005', 'cl_006', 'cl_007', 'cl_010'],
    createdAt: addDays(BASE, -125)
  },
  {
    id: 'ctr_017',
    contractNo: 'CR-2026-017',
    name: '新能源电池模组销售合同',
    type: 'SALES',
    status: 'ACTIVE',
    owner: '陈涛',
    department: '智能制造事业部',
    counterpartyId: 'cp_001',
    amount: 1950000,
    signDate: addDays(BASE, -80),
    effectiveDate: addDays(BASE, -75),
    expireDate: addDays(BASE, 72),
    autoRenew: true,
    templateId: 'tpl_001',
    clauseIds: ['cl_001', 'cl_002', 'cl_003', 'cl_004', 'cl_007', 'cl_010'],
    createdAt: addDays(BASE, -95)
  },
  {
    id: 'ctr_018',
    contractNo: 'CR-2026-018B',
    name: '供应商数据交换保密协议',
    type: 'NDA',
    status: 'ACTIVE',
    owner: '王敏',
    department: '法务部',
    counterpartyId: 'cp_007',
    amount: 0,
    signDate: addDays(BASE, -60),
    effectiveDate: addDays(BASE, -55),
    expireDate: addDays(BASE, 675),
    autoRenew: true,
    templateId: 'tpl_005',
    clauseIds: ['cl_005', 'cl_006', 'cl_009', 'cl_010'],
    createdAt: addDays(BASE, -70)
  }
]

function buildTimeline(contract) {
  const party = partyOf(contract.counterpartyId)
  const items = [
    {
      id: 'tl_create',
      at: at(contract.createdAt, '09:10:00'),
      type: 'CREATE',
      title: '合同起草',
      operator: contract.owner,
      detail: `依据模板「${TEMPLATE_SEED.find(item => item.id === contract.templateId)?.name || '标准模板'}」起草，相对方 ${party.name}`
    }
  ]
  if (contract.status !== 'DRAFT') {
    items.push({
      id: 'tl_submit',
      at: at(addDays(contract.createdAt, 1), '10:30:00'),
      type: 'SUBMIT',
      title: '提交审批',
      operator: contract.owner,
      detail: '提交商务、法务与财务会签'
    })
  }
  if (['PENDING_APPROVAL', 'REJECTED'].includes(contract.status)) {
    items.push({
      id: 'tl_approval',
      at: at(addDays(contract.createdAt, 2), '14:20:00'),
      type: contract.status === 'REJECTED' ? 'REJECT' : 'APPROVE',
      title: contract.status === 'REJECTED' ? '法务会签驳回' : '商务初审通过',
      operator: '王敏',
      detail: contract.status === 'REJECTED' ? '违约责任条款需补充逾期上限' : '等待法务与财务会签'
    })
  }
  if (['APPROVED', 'ACTIVE', 'EXPIRED', 'TERMINATED', 'ARCHIVED'].includes(contract.status)) {
    items.push({
      id: 'tl_approve',
      at: at(addDays(contract.createdAt, 3), '11:00:00'),
      type: 'APPROVE',
      title: '审批通过',
      operator: '周敏',
      detail: '商务、法务、财务会签完成，进入用印签署'
    })
  }
  if (['ACTIVE', 'EXPIRED', 'TERMINATED', 'ARCHIVED'].includes(contract.status) && contract.signDate) {
    items.push({
      id: 'tl_sign',
      at: at(contract.signDate, '16:30:00'),
      type: 'SIGN',
      title: '双方签署完成',
      operator: '周敏',
      detail: `电子签章完成，相对方签署人 ${party.contact}`
    })
  }
  if (contract.previousAmount) {
    items.push({
      id: 'tl_change',
      at: at(addDays(contract.createdAt, 60), '15:10:00'),
      type: 'CHANGE',
      title: '合同变更',
      operator: contract.owner,
      detail: contract.changeSummary
    })
  }
  if (contract.previousExpireDate) {
    items.push({
      id: 'tl_renew',
      at: at(contract.previousExpireDate, '10:40:00'),
      type: 'RENEW',
      title: '合同续签',
      operator: contract.owner,
      detail: contract.renewSummary
    })
  }
  if (['EXPIRED'].includes(contract.status)) {
    items.push({
      id: 'tl_expired',
      at: at(contract.expireDate, '23:59:00'),
      type: 'EXPIRED',
      title: '合同到期',
      operator: '系统',
      detail: '合同有效期届满，等待归档或续签'
    })
  }
  if (contract.status === 'TERMINATED' && contract.terminateDate) {
    items.push({
      id: 'tl_terminate',
      at: at(contract.terminateDate, '17:00:00'),
      type: 'TERMINATE',
      title: '合同终止',
      operator: contract.owner,
      detail: contract.terminateReason
    })
  }
  if (contract.status === 'ARCHIVED' && contract.archivedAt) {
    items.push({
      id: 'tl_archive',
      at: at(contract.archivedAt, '09:00:00'),
      type: 'ARCHIVE',
      title: '合同归档',
      operator: '王敏',
      detail: '合同正文、签署记录与履约材料归档留存'
    })
  }
  return items.sort((a, b) => String(b.at).localeCompare(String(a.at)))
}

function buildChanges(contract) {
  const items = []
  if (contract.previousAmount) {
    items.push({
      id: 'chg_1',
      type: 'CHANGE',
      summary: contract.changeSummary,
      oldAmount: contract.previousAmount,
      newAmount: contract.amount,
      oldExpireDate: '',
      newExpireDate: '',
      operator: contract.owner,
      at: at(addDays(contract.createdAt, 60), '15:10:00'),
      remark: '补充协议已双方签署'
    })
  }
  if (contract.previousExpireDate) {
    items.push({
      id: 'chg_2',
      type: 'RENEW',
      summary: contract.renewSummary,
      oldAmount: contract.amount,
      newAmount: contract.amount,
      oldExpireDate: contract.previousExpireDate,
      newExpireDate: contract.expireDate,
      operator: contract.owner,
      at: at(contract.previousExpireDate, '10:40:00'),
      remark: '续签补充协议'
    })
  }
  if (contract.terminateDate) {
    items.push({
      id: 'chg_3',
      type: 'TERMINATE',
      summary: '合同提前终止',
      oldAmount: contract.amount,
      newAmount: contract.amount,
      oldExpireDate: contract.expireDate,
      newExpireDate: contract.terminateDate,
      operator: contract.owner,
      at: at(contract.terminateDate, '17:00:00'),
      remark: contract.terminateReason
    })
  }
  return items
}

function buildContract(seed, index) {
  const party = partyOf(seed.counterpartyId)
  const template = TEMPLATE_SEED.find(item => item.id === seed.templateId)
  const offsetDays = Math.round(
    (new Date(`${seed.expireDate}T00:00:00`) - new Date(`${BASE}T00:00:00`)) / 86400000
  )
  return {
    ...seed,
    counterpartyName: party.name,
    templateName: template?.name || '',
    currency: 'CNY',
    clauses: clauses(seed.clauseIds),
    attachments: [
      { id: `att_${index}_1`, name: `${seed.contractNo}-合同正文.pdf`, size: '1.2 MB', type: 'pdf', uploadedAt: at(seed.createdAt), placeholder: true },
      { id: `att_${index}_2`, name: '对方资质与授权材料.pdf', size: '684 KB', type: 'pdf', uploadedAt: at(seed.createdAt), placeholder: true },
      { id: `att_${index}_3`, name: '商务报价与比价记录.xlsx', size: '126 KB', type: 'xlsx', uploadedAt: at(seed.createdAt), placeholder: true }
    ],
    approvals: approvalsFor(seed.status),
    signatures: signaturesFor(seed.status, party, seed.signDate || seed.createdAt),
    milestones: milestonesFor(seed.status, Math.max(7, offsetDays)),
    timeline: buildTimeline(seed),
    changes: buildChanges(seed),
    updatedAt: at(addDays(seed.createdAt, 4), '18:00:00'),
    remark: seed.remark || ''
  }
}

const LEGAL_CASE_SEED = [
  {
    id: 'lc_001',
    caseNo: 'LC-2026-001',
    title: '华东智造产线尾款拖欠诉讼',
    type: 'CONTRACT',
    role: 'PLAINTIFF',
    counterparty: '华东智造股份有限公司',
    court: '上海市浦东新区人民法院',
    courtCaseNo: '（2026）沪0115民初12876号',
    amount: 860000,
    owner: '王敏',
    lawyerId: 'lw_001',
    stage: 'FIRST_HEARING',
    risk: 'HIGH',
    filedDate: shift(-126),
    nextHearingDate: shift(9),
    summary: '对方以验收瑕疵为由拒付尾款 86 万元，已完成证据交换，等待一审开庭。',
    timeline: [
      { id: 'lt_0011', at: at(shift(-126), '10:10:00'), type: 'INTAKE', title: '立案受理', operator: '王敏', detail: '完成案件评估并委托外部律所代理' },
      { id: 'lt_0012', at: at(shift(-96), '14:30:00'), type: 'EVIDENCE', title: '证据准备', operator: '赵立', detail: '整理交付验收单、往来函件与对账单共 18 份' },
      { id: 'lt_0013', at: at(shift(-30), '09:40:00'), type: 'FIRST_HEARING', title: '一审开庭', operator: '赵立', detail: '完成证据交换，法院确定下次开庭时间' }
    ],
    evidence: [
      { id: 'ev_0011', name: '交付验收单.pdf', type: 'pdf', submittedAt: shift(-96) },
      { id: 'ev_0012', name: '催款函及快递凭证.pdf', type: 'pdf', submittedAt: shift(-90) },
      { id: 'ev_0013', name: '往来对账单.xlsx', type: 'xlsx', submittedAt: shift(-88) }
    ]
  },
  {
    id: 'lc_002',
    caseNo: 'LC-2026-002',
    title: '前研发工程师竞业限制违约金仲裁',
    type: 'LABOR',
    role: 'RESPONDENT',
    counterparty: '张某（原研发工程师）',
    court: '上海市劳动人事争议仲裁委员会',
    courtCaseNo: '沪劳人仲（2026）办字第 338 号',
    amount: 420000,
    owner: '王敏',
    lawyerId: 'lw_002',
    stage: 'EVIDENCE',
    risk: 'MEDIUM',
    filedDate: shift(-38),
    nextHearingDate: shift(21),
    summary: '员工离职后入职直接竞争对手，主张竞业限制补偿过低，要求确认竞业条款无效。',
    timeline: [
      { id: 'lt_0021', at: at(shift(-38), '11:00:00'), type: 'INTAKE', title: '答辩受理', operator: '王敏', detail: '完成仲裁答辩材料准备' },
      { id: 'lt_0022', at: at(shift(-12), '15:20:00'), type: 'EVIDENCE', title: '证据准备', operator: '周洁', detail: '补充竞业协议、补偿支付凭证与新单位工商信息' }
    ],
    evidence: [
      { id: 'ev_0021', name: '竞业限制协议.pdf', type: 'pdf', submittedAt: shift(-12) },
      { id: 'ev_0022', name: '补偿金支付流水.pdf', type: 'pdf', submittedAt: shift(-11) }
    ]
  },
  {
    id: 'lc_003',
    caseNo: 'LC-2026-003',
    title: '“丰麟云枢”商标侵权及不正当竞争',
    type: 'IP',
    role: 'PLAINTIFF',
    counterparty: '深圳某数字科技有限公司',
    court: '深圳市中级人民法院',
    courtCaseNo: '（2026）粤03民初952号',
    amount: 1500000,
    owner: '王敏',
    lawyerId: 'lw_003',
    stage: 'JUDGMENT',
    risk: 'CRITICAL',
    filedDate: shift(-210),
    nextHearingDate: '',
    summary: '被告使用近似商标开展同类 SaaS 业务，已开庭审理，等待一审判决。',
    timeline: [
      { id: 'lt_0031', at: at(shift(-210), '09:00:00'), type: 'INTAKE', title: '立案受理', operator: '王敏', detail: '完成侵权证据公证与起诉状提交' },
      { id: 'lt_0032', at: at(shift(-150), '10:30:00'), type: 'EVIDENCE', title: '证据准备', operator: '孙律', detail: '完成 26 份侵权页面与销售数据公证' },
      { id: 'lt_0033', at: at(shift(-36), '14:00:00'), type: 'FIRST_HEARING', title: '一审开庭', operator: '孙律', detail: '双方完成法庭辩论，法院择期宣判' }
    ],
    evidence: [
      { id: 'ev_0031', name: '侵权页面公证书.pdf', type: 'pdf', submittedAt: shift(-150) },
      { id: 'ev_0032', name: '商标注册证.pdf', type: 'pdf', submittedAt: shift(-150) }
    ]
  },
  {
    id: 'lc_004',
    caseNo: 'LC-2026-004',
    title: '数据中心机房租赁合同解除争议',
    type: 'CONTRACT',
    role: 'DEFENDANT',
    counterparty: '汇通置业有限公司',
    court: '上海仲裁委员会',
    courtCaseNo: '沪仲裁（2026）第 0712 号',
    amount: 560000,
    owner: '李思',
    lawyerId: 'lw_001',
    stage: 'ENFORCEMENT',
    risk: 'MEDIUM',
    filedDate: shift(-300),
    nextHearingDate: '',
    summary: '仲裁裁决我方支付 56 万元场地恢复费用，已进入执行阶段并分期履行。',
    timeline: [
      { id: 'lt_0041', at: at(shift(-300), '10:00:00'), type: 'INTAKE', title: '仲裁受理', operator: '李思', detail: '完成仲裁答辩与反请求材料' },
      { id: 'lt_0042', at: at(shift(-180), '09:30:00'), type: 'JUDGMENT', title: '裁决作出', operator: '王敏', detail: '裁决我方承担部分场地恢复费用' },
      { id: 'lt_0043', at: at(shift(-60), '11:00:00'), type: 'ENFORCEMENT', title: '执行阶段', operator: '李思', detail: '按和解协议分两期支付，首期已履行' }
    ],
    evidence: [
      { id: 'ev_0041', name: '仲裁裁决书.pdf', type: 'pdf', submittedAt: shift(-180) },
      { id: 'ev_0042', name: '分期履行协议.pdf', type: 'pdf', submittedAt: shift(-58) }
    ]
  },
  {
    id: 'lc_005',
    caseNo: 'LC-2026-005',
    title: '供应商数据泄露索赔应对',
    type: 'TORT',
    role: 'DEFENDANT',
    counterparty: '智联数据服务有限公司',
    court: '北京市海淀区人民法院',
    courtCaseNo: '（2026）京0108民初6621号',
    amount: 980000,
    owner: '王敏',
    lawyerId: 'lw_004',
    stage: 'INTAKE',
    risk: 'HIGH',
    filedDate: shift(-9),
    nextHearingDate: shift(35),
    summary: '合作方主张数据接口缺陷导致其客户流失，已收到起诉材料，正在评估责任边界。',
    timeline: [
      { id: 'lt_0051', at: at(shift(-9), '16:10:00'), type: 'INTAKE', title: '立案受理', operator: '王敏', detail: '完成起诉材料初步审查与应诉方案' }
    ],
    evidence: [
      { id: 'ev_0051', name: '起诉状副本.pdf', type: 'pdf', submittedAt: shift(-9) },
      { id: 'ev_0052', name: '接口联调记录.zip', type: 'zip', submittedAt: shift(-7) }
    ]
  },
  {
    id: 'lc_006',
    caseNo: 'LC-2025-018',
    title: '办公楼租赁押金返还纠纷',
    type: 'CONTRACT',
    role: 'PLAINTIFF',
    counterparty: '恒远物流集团有限公司',
    court: '上海市徐汇区人民法院',
    courtCaseNo: '（2025）沪0104民初8891号',
    amount: 120000,
    owner: '赵敏',
    lawyerId: 'lw_002',
    stage: 'CLOSED',
    risk: 'LOW',
    filedDate: shift(-420),
    nextHearingDate: '',
    summary: '押金返还争议经调解结案，对方已全额返还并承担诉讼费。',
    timeline: [
      { id: 'lt_0061', at: at(shift(-420), '09:20:00'), type: 'INTAKE', title: '立案受理', operator: '赵敏', detail: '提交起诉状与租赁合同' },
      { id: 'lt_0062', at: at(shift(-360), '10:00:00'), type: 'JUDGMENT', title: '调解结案', operator: '王敏', detail: '对方全额返还押金 12 万元' },
      { id: 'lt_0063', at: at(shift(-350), '15:00:00'), type: 'CLOSED', title: '执行完毕', operator: '赵敏', detail: '款项到账，案件归档' }
    ],
    evidence: [{ id: 'ev_0061', name: '民事调解书.pdf', type: 'pdf', submittedAt: shift(-360) }]
  }
]

const LAWYER_SEED = [
  {
    id: 'lw_001',
    name: '赵立',
    firm: '上海锦天城律师事务所',
    licenseNo: '13101200910876543',
    specialty: ['商事诉讼', '合同纠纷', '仲裁'],
    phone: '021-6888 6120',
    email: 'zhaoli@allbrightlaw.com',
    rating: 4.8,
    status: 'ACTIVE',
    caseCount: 12,
    hourlyRate: 2200,
    partner: '王敏',
    since: '2022-03-01',
    remark: '长期代理公司商事合同争议，回款类案件胜诉率高。'
  },
  {
    id: 'lw_002',
    name: '周洁',
    firm: '北京大成（上海）律师事务所',
    licenseNo: '13101201211678901',
    specialty: ['劳动争议', '竞业限制', '员工关系'],
    phone: '021-5878 3390',
    email: 'zhoujie@dentons.cn',
    rating: 4.6,
    status: 'ACTIVE',
    caseCount: 8,
    hourlyRate: 1800,
    partner: '王敏',
    since: '2023-06-15',
    remark: '劳动与竞业限制领域响应及时，适合突发员工争议。'
  },
  {
    id: 'lw_003',
    name: '孙律',
    firm: '北京市金杜律师事务所',
    licenseNo: '11101201012345678',
    specialty: ['知识产权', '不正当竞争', '数据合规'],
    phone: '010-5878 5566',
    email: 'sunlv@cn.kwm.com',
    rating: 4.9,
    status: 'ACTIVE',
    caseCount: 6,
    hourlyRate: 3200,
    partner: '王敏',
    since: '2021-09-01',
    remark: '知识产权诉讼与数据合规联合服务，重大案件首选。'
  },
  {
    id: 'lw_004',
    name: '顾晓宁',
    firm: '浙江天册律师事务所',
    licenseNo: '13301201510765432',
    specialty: ['侵权责任', '产品责任', '数据安全'],
    phone: '0571-8790 1122',
    email: 'guxn@tclawfirm.com',
    rating: 4.4,
    status: 'REVIEW',
    caseCount: 3,
    hourlyRate: 1600,
    partner: '李思',
    since: '2025-01-10',
    remark: '新接入律所，重大案件分工与保密条款待年度复核。'
  },
  {
    id: 'lw_005',
    name: '陈国栋',
    firm: '广东华商律师事务所',
    licenseNo: '14401201110987654',
    specialty: ['行政争议', '合规调查', '海关事务'],
    phone: '0755-8288 9012',
    email: 'chengd@huashanglaw.com',
    rating: 4.2,
    status: 'SUSPENDED',
    caseCount: 2,
    hourlyRate: 1500,
    partner: '赵敏',
    since: '2024-04-18',
    remark: '上年度服务质量评估未达标，暂停新案委托。'
  }
]

const CONSULTATION_SEED = [
  {
    id: 'cs_001',
    ticketNo: 'LQ-2026-0031',
    title: '销售合同背靠背付款条款是否可接受',
    department: '智能制造事业部',
    requester: '陈涛',
    category: '合同审查',
    priority: 'HIGH',
    status: 'ANSWERED',
    assignee: '王敏',
    question: '客户要求在合同中加入“收到最终用户回款后付款”条款，是否可以直接签署？',
    answer: '不建议直接接受无限期背靠背条款，应约定最长付款宽限期并保留对最终用户回款的核查权。',
    createdAt: shift(-6),
    dueDate: shift(-3),
    answeredAt: shift(-4)
  },
  {
    id: 'cs_002',
    ticketNo: 'LQ-2026-0032',
    title: '数据出境场景下标准合同备案流程',
    department: '信息技术中心',
    requester: '李思',
    category: '数据合规',
    priority: 'HIGH',
    status: 'ASSIGNED',
    assignee: '王敏',
    question: '海外客户要求远程访问境内运维数据，需要完成哪些合规手续？',
    answer: '',
    createdAt: shift(-3),
    dueDate: shift(2),
    answeredAt: ''
  },
  {
    id: 'cs_003',
    ticketNo: 'LQ-2026-0033',
    title: '员工调岗通知的送达与签收要求',
    department: '人力资源部',
    requester: '周敏',
    category: '劳动用工',
    priority: 'MEDIUM',
    status: 'OPEN',
    assignee: '',
    question: '员工拒绝签收调岗通知时，如何留存有效送达证据？',
    answer: '',
    createdAt: shift(-1),
    dueDate: shift(4),
    answeredAt: ''
  },
  {
    id: 'cs_004',
    ticketNo: 'LQ-2026-0028',
    title: '软件著作权归属与开源组件使用',
    department: '产品研发中心',
    requester: '刘洋',
    category: '知识产权',
    priority: 'MEDIUM',
    status: 'CLOSED',
    assignee: '王敏',
    question: '产品使用 Apache 2.0 组件是否需要对外开源？',
    answer: 'Apache 2.0 允许闭源商用，但需保留版权声明与 NOTICE 文件，不得使用其商标背书。',
    createdAt: shift(-21),
    dueDate: shift(-16),
    answeredAt: shift(-18)
  },
  {
    id: 'cs_005',
    ticketNo: 'LQ-2026-0029',
    title: '渠道合作协议中的独家条款风险',
    department: '渠道销售部',
    requester: '赵敏',
    category: '合同审查',
    priority: 'LOW',
    status: 'ANSWERED',
    assignee: '王敏',
    question: '区域独家代理条款应如何设置退出机制？',
    answer: '建议按年度考核最低采购额，未达标自动转为非独家，并保留 60 天书面终止权。',
    createdAt: shift(-12),
    dueDate: shift(-8),
    answeredAt: shift(-10)
  },
  {
    id: 'cs_006',
    ticketNo: 'LQ-2026-0034',
    title: '供应商廉洁承诺函模板确认',
    department: '采购中心',
    requester: '陈国栋',
    category: '合规审查',
    priority: 'LOW',
    status: 'OPEN',
    assignee: '',
    question: '新版供应商准入是否需要同步签署廉洁承诺函？',
    answer: '',
    createdAt: shift(-2),
    dueDate: shift(6),
    answeredAt: ''
  }
]

const IP_ASSET_SEED = [
  {
    id: 'ip_001',
    ipNo: 'IP-PAT-2024-001',
    name: '一种多租户数据隔离与权限路由方法',
    type: 'PATENT',
    ownerDept: '平台研发中心',
    inventors: '张维、李思',
    applicationNo: 'CN202410358721.4',
    applicationDate: shift(-820),
    grantedDate: shift(-380),
    expireDate: shift(2920),
    status: 'GRANTED',
    risk: 'LOW',
    annualFee: 9000,
    jurisdiction: '中国'
  },
  {
    id: 'ip_002',
    ipNo: 'IP-PAT-2025-004',
    name: '基于事件溯源的跨域业务协同系统',
    type: 'PATENT',
    ownerDept: '平台研发中心',
    inventors: '王海、张维',
    applicationNo: 'CN202510227311.8',
    applicationDate: shift(-410),
    grantedDate: '',
    expireDate: '',
    status: 'PENDING',
    risk: 'MEDIUM',
    annualFee: 0,
    jurisdiction: '中国'
  },
  {
    id: 'ip_003',
    ipNo: 'IP-TM-2023-002',
    name: '丰麟云枢（第 42 类）',
    type: 'TRADEMARK',
    ownerDept: '品牌市场部',
    inventors: '',
    applicationNo: 'TM2023051288',
    applicationDate: shift(-950),
    grantedDate: shift(-640),
    expireDate: shift(3400),
    status: 'GRANTED',
    risk: 'LOW',
    annualFee: 0,
    jurisdiction: '中国'
  },
  {
    id: 'ip_004',
    ipNo: 'IP-TM-2025-006',
    name: 'FENGLIN CLOUD HUB（第 9/42 类）',
    type: 'TRADEMARK',
    ownerDept: '品牌市场部',
    inventors: '',
    applicationNo: 'TM2025118032',
    applicationDate: shift(-190),
    grantedDate: '',
    expireDate: '',
    status: 'PENDING',
    risk: 'MEDIUM',
    annualFee: 0,
    jurisdiction: '马德里体系'
  },
  {
    id: 'ip_005',
    ipNo: 'IP-SW-2024-011',
    name: '丰麟云枢统一工作台软件 V3.0',
    type: 'SOFTWARE',
    ownerDept: '产品研发中心',
    inventors: '刘洋、陈涛',
    applicationNo: '2024SR1188201',
    applicationDate: shift(-520),
    grantedDate: shift(-470),
    expireDate: shift(4500),
    status: 'GRANTED',
    risk: 'LOW',
    annualFee: 0,
    jurisdiction: '中国'
  },
  {
    id: 'ip_006',
    ipNo: 'IP-CR-2024-003',
    name: '丰麟云枢品牌视觉识别系统',
    type: 'COPYRIGHT',
    ownerDept: '品牌市场部',
    inventors: '设计中心',
    applicationNo: '2024-F-0012833',
    applicationDate: shift(-600),
    grantedDate: shift(-570),
    expireDate: shift(9000),
    status: 'GRANTED',
    risk: 'LOW',
    annualFee: 0,
    jurisdiction: '中国'
  },
  {
    id: 'ip_007',
    ipNo: 'IP-PAT-2022-009',
    name: '一种表单引擎动态渲染方法',
    type: 'PATENT',
    ownerDept: '平台研发中心',
    inventors: '张维',
    applicationNo: 'CN202210998811.2',
    applicationDate: shift(-1500),
    grantedDate: shift(-1100),
    expireDate: shift(-20),
    status: 'EXPIRED',
    risk: 'MEDIUM',
    annualFee: 0,
    jurisdiction: '中国'
  },
  {
    id: 'ip_008',
    ipNo: 'IP-SW-2026-002',
    name: '丰麟云枢智能审批引擎软件 V1.0',
    type: 'SOFTWARE',
    ownerDept: '产品研发中心',
    inventors: '李思、王海',
    applicationNo: '',
    applicationDate: '',
    grantedDate: '',
    expireDate: '',
    status: 'DRAFT',
    risk: 'LOW',
    annualFee: 0,
    jurisdiction: '中国'
  }
]

const LEGAL_RISK_SEED = [
  {
    id: 'lr_001',
    riskNo: 'LR-2026-001',
    title: '背靠背付款条款导致回款周期不可控',
    category: '合同履约',
    source: '合同审查',
    department: '智能制造事业部',
    probability: 4,
    impact: 5,
    level: 'CRITICAL',
    trend: 'UP',
    status: 'OPEN',
    owner: '陈涛',
    identifiedDate: shift(-18),
    dueDate: shift(12),
    mitigation: '统一修订付款条款模板，设置最长 90 天付款宽限期并增加回款核查权。',
    linkedCaseNo: 'LC-2026-001'
  },
  {
    id: 'lr_002',
    riskNo: 'LR-2026-002',
    title: '核心研发人员离职引发竞业与商业秘密风险',
    category: '劳动用工',
    source: '员工关系',
    department: '人力资源部',
    probability: 4,
    impact: 4,
    level: 'HIGH',
    trend: 'FLAT',
    status: 'MONITORING',
    owner: '周敏',
    identifiedDate: shift(-60),
    dueDate: shift(30),
    mitigation: '完善竞业限制名单与补偿机制，离职面谈增加保密提醒并回收权限。',
    linkedCaseNo: 'LC-2026-002'
  },
  {
    id: 'lr_003',
    riskNo: 'LR-2026-003',
    title: '商标近似使用导致品牌混淆',
    category: '知识产权',
    source: '市场监测',
    department: '品牌市场部',
    probability: 3,
    impact: 5,
    level: 'HIGH',
    trend: 'DOWN',
    status: 'MITIGATED',
    owner: '王敏',
    identifiedDate: shift(-210),
    dueDate: shift(-10),
    mitigation: '完成商标异议与侵权诉讼，建立季度市场监测与快速投诉机制。',
    linkedCaseNo: 'LC-2026-003'
  },
  {
    id: 'lr_004',
    riskNo: 'LR-2026-004',
    title: '数据处理协议缺失导致合规处罚',
    category: '数据合规',
    source: '内控自查',
    department: '信息技术中心',
    probability: 3,
    impact: 5,
    level: 'HIGH',
    trend: 'UP',
    status: 'OPEN',
    owner: '李思',
    identifiedDate: shift(-25),
    dueDate: shift(20),
    mitigation: '补齐数据处理者协议与跨境评估，完成供应商数据安全尽调。',
    linkedCaseNo: ''
  },
  {
    id: 'lr_005',
    riskNo: 'LR-2026-005',
    title: '外聘律所服务质量与费率失控',
    category: '外部资源',
    source: '费用分析',
    department: '法务部',
    probability: 2,
    impact: 3,
    level: 'MEDIUM',
    trend: 'FLAT',
    status: 'MONITORING',
    owner: '王敏',
    identifiedDate: shift(-90),
    dueDate: shift(45),
    mitigation: '建立律所年度评价与小时费率上限，重大案件实行双人复核。',
    linkedCaseNo: ''
  },
  {
    id: 'lr_006',
    riskNo: 'LR-2026-006',
    title: '开源组件许可证传染风险',
    category: '知识产权',
    source: '研发审计',
    department: '产品研发中心',
    probability: 2,
    impact: 4,
    level: 'MEDIUM',
    trend: 'FLAT',
    status: 'CLOSED',
    owner: '刘洋',
    identifiedDate: shift(-160),
    dueDate: shift(-40),
    mitigation: '完成组件清单 SBOM 梳理，禁止引入 GPL/AGPL 组件并纳入发布门禁。',
    linkedCaseNo: ''
  },
  {
    id: 'lr_007',
    riskNo: 'LR-2026-007',
    title: '供应商廉洁承诺缺失引发商业贿赂风险',
    category: '商业合规',
    source: '举报线索',
    department: '采购中心',
    probability: 3,
    impact: 4,
    level: 'HIGH',
    trend: 'UP',
    status: 'OPEN',
    owner: '陈国栋',
    identifiedDate: shift(-8),
    dueDate: shift(25),
    mitigation: '供应商准入强制签署廉洁承诺函，关键岗位年度利益冲突申报。',
    linkedCaseNo: ''
  }
]

const LEGAL_FEE_SEED = [
  {
    id: 'lf_001',
    feeNo: 'LF-2026-0011',
    caseNo: 'LC-2026-001',
    type: 'COUNSEL',
    payee: '上海锦天城律师事务所',
    amount: 68000,
    currency: 'CNY',
    status: 'PAID',
    invoiceNo: 'INV-2026-1188',
    incurredDate: shift(-20),
    applicant: '王敏',
    remark: '一审阶段代理费，按阶段分期支付'
  },
  {
    id: 'lf_002',
    feeNo: 'LF-2026-0012',
    caseNo: 'LC-2026-001',
    type: 'LITIGATION',
    payee: '上海市浦东新区人民法院',
    amount: 12400,
    currency: 'CNY',
    status: 'PAID',
    invoiceNo: 'FY-2026-0921',
    incurredDate: shift(-120),
    applicant: '王敏',
    remark: '案件受理费与保全费'
  },
  {
    id: 'lf_003',
    feeNo: 'LF-2026-0013',
    caseNo: 'LC-2026-003',
    type: 'COUNSEL',
    payee: '北京市金杜律师事务所',
    amount: 220000,
    currency: 'CNY',
    status: 'APPROVED',
    invoiceNo: '',
    incurredDate: shift(-5),
    applicant: '王敏',
    remark: '知识产权诉讼第二阶段代理费，待支付'
  },
  {
    id: 'lf_004',
    feeNo: 'LF-2026-0014',
    caseNo: 'LC-2026-005',
    type: 'NOTARY',
    payee: '上海市徐汇公证处',
    amount: 8600,
    currency: 'CNY',
    status: 'PLANNED',
    invoiceNo: '',
    incurredDate: shift(3),
    applicant: '王敏',
    remark: '证据保全公证，待审批'
  },
  {
    id: 'lf_005',
    feeNo: 'LF-2026-0015',
    caseNo: '',
    type: 'IP',
    payee: '国家知识产权局',
    amount: 15000,
    currency: 'CNY',
    status: 'PAID',
    invoiceNo: 'ZC-2026-3381',
    incurredDate: shift(-45),
    applicant: '刘洋',
    remark: '发明专利年费与商标续展费'
  },
  {
    id: 'lf_006',
    feeNo: 'LF-2026-0016',
    caseNo: 'LC-2026-002',
    type: 'COUNSEL',
    payee: '北京大成（上海）律师事务所',
    amount: 36000,
    currency: 'CNY',
    status: 'APPROVED',
    invoiceNo: '',
    incurredDate: shift(-2),
    applicant: '周敏',
    remark: '劳动争议仲裁阶段代理费'
  },
  {
    id: 'lf_007',
    feeNo: 'LF-2026-0017',
    caseNo: '',
    type: 'OTHER',
    payee: '华信管理咨询有限公司',
    amount: 48000,
    currency: 'CNY',
    status: 'REJECTED',
    invoiceNo: '',
    incurredDate: shift(-14),
    applicant: '赵敏',
    remark: '合规体系咨询费用，预算科目不符已驳回'
  }
]

const AUDIT_RISK_SEED = [
  {
    code: 'AR-01',
    name: '采购付款审批绕过',
    process: '采购到付款',
    department: '采购中心',
    likelihood: 4,
    impact: 5,
    inherentScore: 20,
    residualScore: 12,
    level: 'HIGH',
    owner: '陈国栋',
    controlCount: 4,
    trend: 'FLAT'
  },
  {
    code: 'AR-02',
    name: '收入确认跨期',
    process: '收入与应收',
    department: '财务共享中心',
    likelihood: 3,
    impact: 5,
    inherentScore: 15,
    residualScore: 8,
    level: 'HIGH',
    owner: '李思',
    controlCount: 5,
    trend: 'DOWN'
  },
  {
    code: 'AR-03',
    name: '资金支付双签失效',
    process: '资金管理',
    department: '财务共享中心',
    likelihood: 2,
    impact: 5,
    inherentScore: 10,
    residualScore: 5,
    level: 'MEDIUM',
    owner: '李思',
    controlCount: 3,
    trend: 'FLAT'
  },
  {
    code: 'AR-04',
    name: '供应商准入资质过期',
    process: '供应商管理',
    department: '供应链管理部',
    likelihood: 4,
    impact: 3,
    inherentScore: 12,
    residualScore: 8,
    level: 'MEDIUM',
    owner: '刘洋',
    controlCount: 2,
    trend: 'UP'
  },
  {
    code: 'AR-05',
    name: '个人信息访问越权',
    process: '数据安全',
    department: '信息技术中心',
    likelihood: 3,
    impact: 5,
    inherentScore: 15,
    residualScore: 10,
    level: 'HIGH',
    owner: '李思',
    controlCount: 4,
    trend: 'UP'
  },
  {
    code: 'AR-06',
    name: '合同用印审批不完整',
    process: '合同管理',
    department: '法务部',
    likelihood: 2,
    impact: 4,
    inherentScore: 8,
    residualScore: 4,
    level: 'LOW',
    owner: '王敏',
    controlCount: 3,
    trend: 'DOWN'
  }
]

const AUDIT_CONTROL_SEED = [
  {
    id: 'ac_001',
    controlNo: 'AC-P2P-01',
    name: '采购订单三级审批',
    process: '采购到付款',
    objective: '确保采购订单金额、供应商与预算在授权范围内',
    type: 'PREVENTIVE',
    frequency: '每单',
    owner: '采购中心 · 陈国栋',
    keyControl: true,
    status: 'EFFECTIVE',
    lastTestedAt: shift(-35),
    evidenceCount: 12,
    deficiency: ''
  },
  {
    id: 'ac_002',
    controlNo: 'AC-P2P-04',
    name: '供应商银行账户变更复核',
    process: '采购到付款',
    objective: '防止供应商账户被篡改导致资金损失',
    type: 'DETECTIVE',
    frequency: '每月',
    owner: '财务共享中心 · 李思',
    keyControl: true,
    status: 'INEFFECTIVE',
    lastTestedAt: shift(-20),
    evidenceCount: 6,
    deficiency: '2 笔账户变更未取得供应商盖章确认函，已开具审计问题。'
  },
  {
    id: 'ac_003',
    controlNo: 'AC-R2R-02',
    name: '收入确认五步法复核',
    process: '收入与应收',
    objective: '确保履约义务识别与收入确认时点符合准则',
    type: 'PREVENTIVE',
    frequency: '每月',
    owner: '财务共享中心 · 李思',
    keyControl: true,
    status: 'EFFECTIVE',
    lastTestedAt: shift(-40),
    evidenceCount: 18,
    deficiency: ''
  },
  {
    id: 'ac_004',
    controlNo: 'AC-TRE-01',
    name: '资金支付双人复核与 U 盾分持',
    process: '资金管理',
    objective: '确保支付指令经过授权与复核，防范资金舞弊',
    type: 'PREVENTIVE',
    frequency: '每笔',
    owner: '财务共享中心 · 李思',
    keyControl: true,
    status: 'EFFECTIVE',
    lastTestedAt: shift(-15),
    evidenceCount: 9,
    deficiency: ''
  },
  {
    id: 'ac_005',
    controlNo: 'AC-SCM-03',
    name: '供应商资质到期预警',
    process: '供应商管理',
    objective: '确保合作供应商资质持续有效',
    type: 'DETECTIVE',
    frequency: '每季度',
    owner: '供应链管理部 · 刘洋',
    keyControl: false,
    status: 'WATCH',
    lastTestedAt: shift(-60),
    evidenceCount: 5,
    deficiency: '3 家供应商资质将在 30 天内到期，需提前续证。'
  },
  {
    id: 'ac_006',
    controlNo: 'AC-DAT-02',
    name: '敏感数据访问权限季度复核',
    process: '数据安全',
    objective: '确保个人信息访问遵循最小必要原则',
    type: 'DETECTIVE',
    frequency: '每季度',
    owner: '信息技术中心 · 李思',
    keyControl: true,
    status: 'PENDING',
    lastTestedAt: '',
    evidenceCount: 0,
    deficiency: '本季度权限复核尚未执行。'
  },
  {
    id: 'ac_007',
    controlNo: 'AC-CTR-01',
    name: '合同用印前法务与财务会签',
    process: '合同管理',
    objective: '确保合同条款与金额经法务、财务双重确认',
    type: 'PREVENTIVE',
    frequency: '每份',
    owner: '法务部 · 王敏',
    keyControl: true,
    status: 'EFFECTIVE',
    lastTestedAt: shift(-28),
    evidenceCount: 14,
    deficiency: ''
  },
  {
    id: 'ac_008',
    controlNo: 'AC-HR-02',
    name: '离职权限即时回收',
    process: '人力资源',
    objective: '确保离职员工系统权限与资产当日回收',
    type: 'PREVENTIVE',
    frequency: '每人',
    owner: '人力资源部 · 周敏',
    keyControl: false,
    status: 'EFFECTIVE',
    lastTestedAt: shift(-50),
    evidenceCount: 7,
    deficiency: ''
  }
]

const AUDIT_PLAN_SEED = [
  {
    id: 'ap_001',
    planNo: 'AP-2026-001',
    name: '2026 年度采购与付款专项审计',
    type: 'ANNUAL',
    year: 2026,
    scope: '采购中心、财务共享中心 2025-10 至 2026-09 采购订单、付款与供应商准入',
    lead: '张审计',
    team: ['张审计', '陈稽核', '王合规'],
    startDate: shift(-60),
    endDate: shift(30),
    status: 'IN_PROGRESS',
    progress: 62,
    findings: 4,
    projects: [
      { code: 'P-2026-011', name: '采购订单审批测试', scope: '抽取 60 笔订单', lead: '张审计', status: 'IN_PROGRESS', progress: 70, startDate: shift(-60), endDate: shift(5) },
      { code: 'P-2026-012', name: '供应商准入与账户变更', scope: '全量账户变更', lead: '陈稽核', status: 'REVIEW', progress: 90, startDate: shift(-50), endDate: shift(10) },
      { code: 'P-2026-013', name: '付款与资金支付复核', scope: '抽取 40 笔付款', lead: '王合规', status: 'DRAFT', progress: 20, startDate: shift(-20), endDate: shift(30) }
    ]
  },
  {
    id: 'ap_002',
    planNo: 'AP-2026-002',
    name: '数据安全与个人信息保护审计',
    type: 'SPECIAL',
    year: 2026,
    scope: '核心业务系统个人信息处理、权限管理与跨境传输',
    lead: '王合规',
    team: ['王合规', '李技术'],
    startDate: shift(-20),
    endDate: shift(55),
    status: 'APPROVED',
    progress: 15,
    findings: 1,
    projects: [
      { code: 'P-2026-021', name: '个人信息访问权限复核', scope: '12 个核心系统', lead: '王合规', status: 'IN_PROGRESS', progress: 30, startDate: shift(-20), endDate: shift(25) },
      { code: 'P-2026-022', name: '数据出境合规评估', scope: '3 条跨境链路', lead: '李技术', status: 'DRAFT', progress: 0, startDate: shift(10), endDate: shift(55) }
    ]
  },
  {
    id: 'ap_003',
    planNo: 'AP-2026-003',
    name: '合同管理内控专项审计',
    type: 'SPECIAL',
    year: 2026,
    scope: '合同起草、审批、用印、履约与归档全流程',
    lead: '陈稽核',
    team: ['陈稽核', '张审计'],
    startDate: shift(-100),
    endDate: shift(-15),
    status: 'REVIEW',
    progress: 88,
    findings: 3,
    projects: [
      { code: 'P-2026-031', name: '合同用印审批抽样', scope: '抽取 80 份合同', lead: '陈稽核', status: 'REVIEW', progress: 95, startDate: shift(-100), endDate: shift(-20) },
      { code: 'P-2026-032', name: '履约与归档完整性', scope: '全量在管合同', lead: '张审计', status: 'REVIEW', progress: 80, startDate: shift(-90), endDate: shift(-15) }
    ]
  },
  {
    id: 'ap_004',
    planNo: 'AP-2025-009',
    name: '2025 年度财务报告内控审计',
    type: 'ANNUAL',
    year: 2025,
    scope: '财务报告相关内部控制与整改验证',
    lead: '张审计',
    team: ['张审计', '李技术'],
    startDate: shift(-300),
    endDate: shift(-180),
    status: 'CLOSED',
    progress: 100,
    findings: 6,
    projects: [
      { code: 'P-2025-091', name: '收入与应收循环', scope: '全量收入', lead: '张审计', status: 'CLOSED', progress: 100, startDate: shift(-300), endDate: shift(-220) },
      { code: 'P-2025-092', name: '资金与费用循环', scope: '全量资金', lead: '李技术', status: 'CLOSED', progress: 100, startDate: shift(-280), endDate: shift(-180) }
    ]
  }
]

const AUDIT_WORKPAPER_SEED = [
  {
    id: 'wp_001',
    paperNo: 'WP-2026-0011',
    planNo: 'AP-2026-001',
    title: '采购订单审批抽样测试表',
    procedure: '从 2025-10 至 2026-09 采购订单中随机抽取 60 笔，检查审批层级、预算校验与供应商一致性。',
    preparer: '张审计',
    reviewer: '陈稽核',
    preparedAt: shift(-22),
    status: 'REVIEWED',
    conclusion: '58 笔审批完整，2 笔超授权金额先执行后补批，已列入问题清单。',
    evidenceCount: 8,
    index: 'P2P-01'
  },
  {
    id: 'wp_002',
    paperNo: 'WP-2026-0012',
    planNo: 'AP-2026-001',
    title: '供应商银行账户变更测试表',
    procedure: '全量检查报告期内 14 笔供应商账户变更，核对变更申请、供应商确认函与复核记录。',
    preparer: '陈稽核',
    reviewer: '张审计',
    preparedAt: shift(-15),
    status: 'SUBMITTED',
    conclusion: '2 笔变更缺少供应商盖章确认函，控制执行失效。',
    evidenceCount: 6,
    index: 'P2P-04'
  },
  {
    id: 'wp_003',
    paperNo: 'WP-2026-0013',
    planNo: 'AP-2026-001',
    title: '付款审批与资金支付复核',
    procedure: '抽取 40 笔付款，检查付款申请、合同/发票匹配、双人复核与网银授权。',
    preparer: '王合规',
    reviewer: '',
    preparedAt: shift(-6),
    status: 'DRAFT',
    conclusion: '',
    evidenceCount: 4,
    index: 'P2P-07'
  },
  {
    id: 'wp_004',
    paperNo: 'WP-2026-0021',
    planNo: 'AP-2026-002',
    title: '个人信息访问权限清单',
    procedure: '导出 12 个核心系统权限清单，核对岗位授权矩阵与最小必要原则。',
    preparer: '王合规',
    reviewer: '张审计',
    preparedAt: shift(-10),
    status: 'SUBMITTED',
    conclusion: '发现 3 个系统存在离职人员权限未及时回收，已发整改通知。',
    evidenceCount: 5,
    index: 'DAT-02'
  },
  {
    id: 'wp_005',
    paperNo: 'WP-2026-0031',
    planNo: 'AP-2026-003',
    title: '合同用印审批抽样表',
    procedure: '抽取 80 份合同，检查法务会签、财务会签、用印登记与归档完整性。',
    preparer: '陈稽核',
    reviewer: '张审计',
    preparedAt: shift(-30),
    status: 'REVIEWED',
    conclusion: '76 份完整，4 份缺少财务会签记录，其中 1 份已用印。',
    evidenceCount: 10,
    index: 'CTR-01'
  },
  {
    id: 'wp_006',
    paperNo: 'WP-2026-0032',
    planNo: 'AP-2026-003',
    title: '合同履约与归档完整性测试',
    procedure: '核对在管合同履约里程碑、到期提醒与归档记录。',
    preparer: '张审计',
    reviewer: '陈稽核',
    preparedAt: shift(-18),
    status: 'SUBMITTED',
    conclusion: '2 份到期合同未在 30 天内完成归档。',
    evidenceCount: 7,
    index: 'CTR-04'
  },
  {
    id: 'wp_007',
    paperNo: 'WP-2025-0091',
    planNo: 'AP-2025-009',
    title: '收入确认截止性测试',
    procedure: '抽取资产负债表日前后各 20 笔收入，检查签收与验收单据。',
    preparer: '张审计',
    reviewer: '李技术',
    preparedAt: shift(-240),
    status: 'ARCHIVED',
    conclusion: '未发现跨期确认，控制有效。',
    evidenceCount: 12,
    index: 'R2R-02'
  },
  {
    id: 'wp_008',
    paperNo: 'WP-2025-0092',
    planNo: 'AP-2025-009',
    title: '资金支付双签测试',
    procedure: '抽取 50 笔付款，检查双人复核与 U 盾分持执行情况。',
    preparer: '李技术',
    reviewer: '张审计',
    preparedAt: shift(-220),
    status: 'ARCHIVED',
    conclusion: '双签执行有效，未发现异常。',
    evidenceCount: 9,
    index: 'TRE-01'
  }
]

const AUDIT_ISSUE_SEED = [
  {
    id: 'ai_001',
    issueNo: 'AI-2026-001',
    title: '供应商银行账户变更缺少书面确认',
    source: 'AUDIT',
    severity: 'HIGH',
    department: '财务共享中心',
    owner: '李思',
    foundDate: shift(-15),
    dueDate: shift(15),
    status: 'RECTIFYING',
    progress: 60,
    rectification: '补充 2 家供应商盖章确认函，修订账户变更流程并增加双人复核节点。',
    verifier: '陈稽核',
    linkedPlan: 'AP-2026-001',
    closedAt: ''
  },
  {
    id: 'ai_002',
    issueNo: 'AI-2026-002',
    title: '2 笔采购订单超授权金额先执行后补批',
    source: 'AUDIT',
    severity: 'MEDIUM',
    department: '采购中心',
    owner: '陈国栋',
    foundDate: shift(-22),
    dueDate: shift(-2),
    status: 'OVERDUE',
    progress: 40,
    rectification: '补充授权审批记录，优化采购系统金额阈值校验与超额拦截。',
    verifier: '张审计',
    linkedPlan: 'AP-2026-001',
    closedAt: ''
  },
  {
    id: 'ai_003',
    issueNo: 'AI-2026-003',
    title: '离职人员系统权限未及时回收',
    source: 'AUDIT',
    severity: 'HIGH',
    department: '信息技术中心',
    owner: '李思',
    foundDate: shift(-10),
    dueDate: shift(20),
    status: 'OPEN',
    progress: 0,
    rectification: '完成 3 个系统权限回收，接入 HR 离职事件自动停用接口。',
    verifier: '王合规',
    linkedPlan: 'AP-2026-002',
    closedAt: ''
  },
  {
    id: 'ai_004',
    issueNo: 'AI-2026-004',
    title: '4 份合同缺少财务会签记录',
    source: 'AUDIT',
    severity: 'HIGH',
    department: '法务部',
    owner: '王敏',
    foundDate: shift(-30),
    dueDate: shift(5),
    status: 'PENDING_VERIFY',
    progress: 100,
    rectification: '补充会签说明并对已用印合同开展补充审批，系统增加会签完整性校验。',
    verifier: '陈稽核',
    linkedPlan: 'AP-2026-003',
    closedAt: ''
  },
  {
    id: 'ai_005',
    issueNo: 'AI-2026-005',
    title: '到期合同未在 30 天内归档',
    source: 'AUDIT',
    severity: 'LOW',
    department: '法务部',
    owner: '王敏',
    foundDate: shift(-18),
    dueDate: shift(12),
    status: 'RECTIFYING',
    progress: 80,
    rectification: '完成 2 份合同归档，到期提醒增加归档任务自动派发。',
    verifier: '张审计',
    linkedPlan: 'AP-2026-003',
    closedAt: ''
  },
  {
    id: 'ai_006',
    issueNo: 'AI-2026-006',
    title: '供应商资质到期未及时续证',
    source: 'SELF_ASSESSMENT',
    severity: 'MEDIUM',
    department: '供应链管理部',
    owner: '刘洋',
    foundDate: shift(-55),
    dueDate: shift(-25),
    status: 'CLOSED',
    progress: 100,
    rectification: '3 家供应商已完成续证，台账增加 60 天预警。',
    verifier: '陈稽核',
    linkedPlan: '',
    closedAt: shift(-20)
  }
]

const WHISTLE_CASE_SEED = [
  {
    id: 'wc_001',
    caseNo: 'WB-2026-001',
    channel: 'HOTLINE',
    category: 'BRIBE',
    severity: 'HIGH',
    anonymous: true,
    reportedAt: shift(-12),
    status: 'INVESTIGATING',
    investigator: '王合规',
    department: '采购中心',
    summary: '举报某采购主管在供应商准入过程中收受礼品卡，并泄露比价信息。',
    findings: '已调取近 6 个月供应商准入记录与比价日志，约谈 3 名相关人员。',
    protection: '举报人匿名，调查过程仅限调查组三人知悉，材料单独加密存放。'
  },
  {
    id: 'wc_002',
    caseNo: 'WB-2026-002',
    channel: 'EMAIL',
    category: 'FRAUD',
    severity: 'HIGH',
    anonymous: false,
    reportedAt: shift(-40),
    status: 'REVIEW',
    investigator: '张审计',
    department: '财务共享中心',
    summary: '举报报销单据存在连号发票与虚构差旅，涉及金额约 4.8 万元。',
    findings: '核实 12 笔异常报销，其中 7 笔无法提供行程证明，已追回 2.6 万元。',
    protection: '实名举报，已签署保密承诺，禁止任何形式的打击报复。'
  },
  {
    id: 'wc_003',
    caseNo: 'WB-2026-003',
    channel: 'ONLINE',
    category: 'CONFLICT',
    severity: 'MEDIUM',
    anonymous: true,
    reportedAt: shift(-6),
    status: 'RECEIVED',
    investigator: '',
    department: '产品研发中心',
    summary: '举报某技术负责人配偶经营与公司存在竞争关系的软件外包公司。',
    findings: '',
    protection: '匿名受理，待完成利益冲突申报核验后决定是否立案。'
  },
  {
    id: 'wc_004',
    caseNo: 'WB-2026-004',
    channel: 'LETTER',
    category: 'MISCONDUCT',
    severity: 'LOW',
    anonymous: true,
    reportedAt: shift(-70),
    status: 'CLOSED',
    investigator: '陈稽核',
    department: '综合管理部',
    summary: '反映办公楼装修采购未执行比价程序。',
    findings: '经核查采购金额低于比价门槛，但供应商选择记录不完整，已完善台账。',
    protection: '匿名举报，受理与结案告知通过加密邮箱完成。'
  },
  {
    id: 'wc_005',
    caseNo: 'WB-2026-005',
    channel: 'EMAIL',
    category: 'OTHER',
    severity: 'LOW',
    anonymous: false,
    reportedAt: shift(-90),
    status: 'DISMISSED',
    investigator: '王合规',
    department: '渠道销售部',
    summary: '反映渠道返利政策调整未提前通知合作伙伴。',
    findings: '属于商务政策沟通问题，未发现违纪违规，转业务部门改进沟通机制。',
    protection: '实名举报人信息仅调查组可见。'
  }
]

export function createSeed() {
  return {
    contracts: CONTRACT_SEED.map(buildContract),
    parties: PARTY_SEED.map(item => ({ ...item })),
    templates: TEMPLATE_SEED.map(item => ({
      ...item,
      clauses: clauses(item.clauseIds),
      clauseCount: item.clauseIds.length,
      typeLabel: undefined
    })),
    clauses: CLAUSE_SEED.map(item => ({ ...item })),
    legalCases: LEGAL_CASE_SEED.map(item => ({
      ...item,
      lawyerName: LAWYER_SEED.find(lawyer => lawyer.id === item.lawyerId)?.name || ''
    })),
    lawyers: LAWYER_SEED.map(item => ({ ...item })),
    consultations: CONSULTATION_SEED.map(item => ({ ...item })),
    ipAssets: IP_ASSET_SEED.map(item => ({ ...item })),
    legalRisks: LEGAL_RISK_SEED.map(item => ({ ...item })),
    legalFees: LEGAL_FEE_SEED.map(item => ({ ...item })),
    auditRisks: AUDIT_RISK_SEED.map(item => ({ ...item })),
    auditControls: AUDIT_CONTROL_SEED.map(item => ({ ...item })),
    auditPlans: AUDIT_PLAN_SEED.map(item => ({ ...item })),
    workpapers: AUDIT_WORKPAPER_SEED.map(item => ({ ...item })),
    auditIssues: AUDIT_ISSUE_SEED.map(item => ({ ...item })),
    whistleCases: WHISTLE_CASE_SEED.map(item => ({ ...item })),
    meta: {
      currentPeriod: BASE.slice(0, 7),
      departments: [
        { id: 'dept_sales', name: '智能制造事业部' },
        { id: 'dept_it', name: '信息技术中心' },
        { id: 'dept_purchase', name: '采购中心' },
        { id: 'dept_scm', name: '供应链管理部' },
        { id: 'dept_admin', name: '综合管理部' },
        { id: 'dept_legal', name: '法务部' },
        { id: 'dept_fin', name: '财务共享中心' },
        { id: 'dept_intl', name: '国际业务部' },
        { id: 'dept_mgmt', name: '企业管理部' },
        { id: 'dept_sec', name: '信息安全部' }
      ],
      owners: [
        { id: 'usr_chentao', name: '陈涛', department: '智能制造事业部' },
        { id: 'usr_lisi', name: '李思', department: '信息技术中心' },
        { id: 'usr_chenguodong', name: '陈国栋', department: '采购中心' },
        { id: 'usr_liuyang', name: '刘洋', department: '供应链管理部' },
        { id: 'usr_zhaomin', name: '赵敏', department: '综合管理部' },
        { id: 'usr_wangmin', name: '王敏', department: '法务部' }
      ]
    }
  }
}

export { BASE }
