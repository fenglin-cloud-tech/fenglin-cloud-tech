// 客户域演示数据：客户、联系人、标签、活动时间线、线索、商机、报价、合同与发票
// 数据仅用于 mock 模式；真实模式由 /api/crm/** 提供，字段经 backend.js 适配
import { createCommerceSeed } from './commerce'
import { createServiceSeed } from './service'
import { createChannelSeed } from './channel'

function pad(value) {
  return String(value).padStart(2, '0')
}

function dateText(date) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

function offset(days, hour = 9) {
  const date = new Date()
  date.setDate(date.getDate() + days)
  date.setHours(hour, 20, 0, 0)
  return `${dateText(date)}T${pad(hour)}:20:00`
}

function dateOffset(days) {
  const date = new Date()
  date.setDate(date.getDate() + days)
  return dateText(date)
}

export const CREDIT_OWNERS = ['林清', '周牧', '陈嘉禾', '赵一诺', '孙域']

export function createSeed() {
  const accounts = [
    {
      id: 'acc_1001',
      no: 'CUS-2024-0001',
      name: '华东智造集团有限公司',
      shortName: '华东智造',
      industry: 'MANUFACTURE',
      scale: 'LARGE',
      level: 'A',
      status: 'ACTIVE',
      owner: '林清',
      region: '华东 · 苏州',
      website: 'www.huadong-ims.com',
      phone: '0512-6688 2030',
      email: 'contact@huadong-ims.com',
      address: '江苏省苏州市工业园区星湖街 328 号',
      taxNo: '91320594MA1X8K2Q6T',
      creditLimit: 3000000,
      annualRevenue: 86000000,
      employees: 4200,
      healthScore: 92,
      source: '客户转介绍',
      tags: ['战略客户', '上市公司', '智能制造', '决策链完整'],
      contacts: [
        { id: 'ct_1', name: '徐立群', title: '集团 CIO', phone: '138-0013-8001', email: 'xu.liqun@huadong-ims.com', primary: true },
        { id: 'ct_2', name: '沈珂', title: '信息化部经理', phone: '139-0013-9022', email: 'shen.ke@huadong-ims.com', primary: false },
        { id: 'ct_3', name: '罗敏', title: '采购总监', phone: '137-0013-7733', email: 'luo.min@huadong-ims.com', primary: false }
      ],
      createdAt: '2023-04-18T02:10:00',
      updatedAt: offset(-2, 15),
      remark: '集团级数字化中枢项目，已完成三期扩容，2027 年规划智能工厂二期。'
    },
    {
      id: 'acc_1002',
      no: 'CUS-2024-0002',
      name: '云启信息技术股份有限公司',
      shortName: '云启信息',
      industry: 'IT',
      scale: 'LARGE',
      level: 'A',
      status: 'ACTIVE',
      owner: '周牧',
      region: '华北 · 北京',
      website: 'www.yunqi-tech.cn',
      phone: '010-8876 5521',
      email: 'hq@yunqi-tech.cn',
      address: '北京市海淀区上地十街 10 号院 3 号楼',
      taxNo: '91110108MA01C9R22F',
      creditLimit: 2200000,
      annualRevenue: 142000000,
      employees: 1800,
      healthScore: 88,
      source: '行业展会',
      tags: ['高潜', '续约客户', '技术驱动'],
      contacts: [
        { id: 'ct_4', name: '贺知远', title: '运营副总裁', phone: '136-1188-2044', email: 'he.zy@yunqi-tech.cn', primary: true },
        { id: 'ct_5', name: '林双', title: '财务共享中心负责人', phone: '135-1188-3901', email: 'lin.shuang@yunqi-tech.cn', primary: false }
      ],
      createdAt: '2023-09-02T06:30:00',
      updatedAt: offset(-6, 10),
      remark: '订阅财务 + 人力 + 客户域，关注跨域数据口径一致性。'
    },
    {
      id: 'acc_1003',
      no: 'CUS-2024-0003',
      name: '恒泰医疗科技（上海）有限公司',
      shortName: '恒泰医疗',
      industry: 'MEDICAL',
      scale: 'MEDIUM',
      level: 'B',
      status: 'ACTIVE',
      owner: '陈嘉禾',
      region: '华东 · 上海',
      website: 'www.hengtai-med.com',
      phone: '021-5566 8877',
      email: 'info@hengtai-med.com',
      address: '上海市浦东新区张江高科技园区科苑路 88 号',
      taxNo: '91310115MA1K4P8N3B',
      creditLimit: 800000,
      annualRevenue: 32000000,
      employees: 760,
      healthScore: 79,
      source: '官网表单',
      tags: ['医疗器械', '合规要求高', '需技术验证'],
      contacts: [
        { id: 'ct_6', name: '姜文渊', title: '信息技术总监', phone: '139-2211-6600', email: 'jiang.wy@hengtai-med.com', primary: true },
        { id: 'ct_7', name: '施雨', title: '质量合规经理', phone: '138-2211-5500', email: 'shi.yu@hengtai-med.com', primary: false }
      ],
      createdAt: '2024-02-26T03:00:00',
      updatedAt: offset(-11, 16),
      remark: '等保三级与 GxP 双合规要求，报价需附安全白皮书。'
    },
    {
      id: 'acc_1004',
      no: 'CUS-2024-0004',
      name: '鼎盛能源集团有限公司',
      shortName: '鼎盛能源',
      industry: 'ENERGY',
      scale: 'LARGE',
      level: 'B',
      status: 'POTENTIAL',
      owner: '赵一诺',
      region: '西北 · 西安',
      website: 'www.dingsheng-energy.com',
      phone: '029-8811 3344',
      email: 'bd@dingsheng-energy.com',
      address: '陕西省西安市高新区锦业路 1 号',
      taxNo: '91610131MA6TX0K88L',
      creditLimit: 0,
      annualRevenue: 218000000,
      employees: 6500,
      healthScore: 74,
      source: '主动拓展',
      tags: ['大型集团', '预算审批严格', '价格敏感'],
      contacts: [
        { id: 'ct_8', name: '韩立', title: '数字化办公室主任', phone: '133-9911-2200', email: 'han.li@dingsheng-energy.com', primary: true }
      ],
      createdAt: '2025-11-08T08:20:00',
      updatedAt: offset(-3, 14),
      remark: '集团统一管控诉求，需先做 POC 验证多租户隔离能力。'
    },
    {
      id: 'acc_1005',
      no: 'CUS-2024-0005',
      name: '星汇零售连锁有限公司',
      shortName: '星汇零售',
      industry: 'RETAIL',
      scale: 'MEDIUM',
      level: 'C',
      status: 'ACTIVE',
      owner: '孙域',
      region: '华南 · 广州',
      website: 'www.xinghui-retail.cn',
      phone: '020-3388 9911',
      email: 'service@xinghui-retail.cn',
      address: '广东省广州市天河区体育西路 103 号',
      taxNo: '91440101MA5D2L9Q4W',
      creditLimit: 600000,
      annualRevenue: 46000000,
      employees: 2300,
      healthScore: 68,
      source: '渠道伙伴',
      tags: ['连锁零售', '门店多', '响应要求高'],
      contacts: [
        { id: 'ct_9', name: '麦子豪', title: '运营负责人', phone: '137-5566-1100', email: 'mai.zh@xinghui-retail.cn', primary: true }
      ],
      createdAt: '2024-06-14T02:40:00',
      updatedAt: offset(-18, 11),
      remark: '门店报销与考勤场景使用频率高，关注移动端体验。'
    },
    {
      id: 'acc_1006',
      no: 'CUS-2024-0006',
      name: '长风物流股份有限公司',
      shortName: '长风物流',
      industry: 'LOGISTICS',
      scale: 'MEDIUM',
      level: 'B',
      status: 'ACTIVE',
      owner: '周牧',
      region: '华中 · 武汉',
      website: 'www.changfeng-logi.com',
      phone: '027-6677 8899',
      email: 'it@changfeng-logi.com',
      address: '湖北省武汉市东西湖区临空港大道 66 号',
      taxNo: '91420112MA4KX7E55H',
      creditLimit: 1200000,
      annualRevenue: 58000000,
      employees: 3100,
      healthScore: 83,
      source: '行业展会',
      tags: ['物流', '合同续约', '多组织'],
      contacts: [
        { id: 'ct_10', name: '伍承志', title: '信息中心总经理', phone: '136-7788-2200', email: 'wu.cz@changfeng-logi.com', primary: true },
        { id: 'ct_11', name: '陆琳', title: '财务经理', phone: '135-7788-3300', email: 'lu.lin@changfeng-logi.com', primary: false }
      ],
      createdAt: '2024-01-09T05:10:00',
      updatedAt: offset(-8, 9),
      remark: '2026 年 12 月底合同到期，续约谈判中。'
    },
    {
      id: 'acc_1007',
      no: 'CUS-2024-0007',
      name: '明德教育科技有限公司',
      shortName: '明德教育',
      industry: 'EDUCATION',
      scale: 'SMALL',
      level: 'C',
      status: 'POTENTIAL',
      owner: '陈嘉禾',
      region: '西南 · 成都',
      website: 'www.mingde-edu.cn',
      phone: '028-8899 1100',
      email: 'hello@mingde-edu.cn',
      address: '四川省成都市高新区天府三街 199 号',
      taxNo: '91510100MA6B1T7K9R',
      creditLimit: 0,
      annualRevenue: 12000000,
      employees: 320,
      healthScore: 62,
      source: '广告投放',
      tags: ['教育', '预算有限', '试用中'],
      contacts: [
        { id: 'ct_12', name: '苏晴', title: '行政总监', phone: '138-9900-4400', email: 'su.qing@mingde-edu.cn', primary: true }
      ],
      createdAt: '2026-10-22T07:00:00',
      updatedAt: offset(-21, 10),
      remark: 'POC 试用第 3 周，服务工单响应速度是决策关键。'
    },
    {
      id: 'acc_1008',
      no: 'CUS-2024-0008',
      name: '华筑建设集团有限公司',
      shortName: '华筑建设',
      industry: 'REAL_ESTATE',
      scale: 'MEDIUM',
      level: 'D',
      status: 'CHURNED',
      owner: '孙域',
      region: '华北 · 天津',
      website: 'www.huazhu-construction.com',
      phone: '022-5566 7788',
      email: 'office@huazhu-construction.com',
      address: '天津市滨海新区第二大街 58 号',
      taxNo: '91120116MA05X1P33D',
      creditLimit: 0,
      annualRevenue: 27000000,
      employees: 900,
      healthScore: 31,
      source: '官网表单',
      tags: ['流失', '价格敏感', '预算冻结'],
      contacts: [
        { id: 'ct_13', name: '鲁鹏', title: '办公室副主任', phone: '139-5566-9900', email: 'lu.peng@huazhu-construction.com', primary: true }
      ],
      createdAt: '2024-08-30T04:20:00',
      updatedAt: offset(-64, 15),
      remark: '2026 年 9 月因预算冻结终止合作，保留复购跟进。'
    }
  ]

  const leads = [
    {
      id: 'lead_2001',
      no: 'LEAD-2026-0101',
      name: '瑞康医药集团 · 统一工作台',
      company: '瑞康医药集团',
      contactName: '方岚',
      title: '信息中心副主任',
      phone: '137-2200-1188',
      email: 'fang.lan@ruikang-pharm.com',
      source: 'EXHIBITION',
      status: 'QUALIFIED',
      owner: '林清',
      industry: 'MEDICAL',
      region: '华东 · 杭州',
      score: 86,
      estimatedAmount: 960000,
      createdAt: offset(-22, 10),
      updatedAt: offset(-2, 16),
      remark: '展会现场深度沟通，已确认 2027 Q1 立项预算。',
      convertedAccountId: ''
    },
    {
      id: 'lead_2002',
      no: 'LEAD-2026-0102',
      name: '北辰重工 · 供应链协同试点',
      company: '北辰重工',
      contactName: '秦朗',
      title: '供应链部长',
      phone: '136-3300-2200',
      email: 'qin.lang@beichen-heavy.com',
      source: 'REFERRAL',
      status: 'CONTACTED',
      owner: '周牧',
      industry: 'MANUFACTURE',
      region: '东北 · 沈阳',
      score: 72,
      estimatedAmount: 480000,
      createdAt: offset(-15, 9),
      updatedAt: offset(-4, 14),
      remark: '由华东智造 CIO 转介绍，关注供应商准入与采购审批。',
      convertedAccountId: ''
    },
    {
      id: 'lead_2003',
      no: 'LEAD-2026-0103',
      name: '青禾食品 · 门店费用管控',
      company: '青禾食品',
      contactName: '白露',
      title: '财务经理',
      phone: '135-4400-3300',
      email: 'bai.lu@qinghe-food.com',
      source: 'WEB',
      status: 'NEW',
      owner: '陈嘉禾',
      industry: 'RETAIL',
      region: '华东 · 南京',
      score: 58,
      estimatedAmount: 180000,
      createdAt: offset(-6, 8),
      updatedAt: offset(-6, 8),
      remark: '官网表单留资，待首次电话触达。',
      convertedAccountId: ''
    },
    {
      id: 'lead_2004',
      no: 'LEAD-2026-0104',
      name: '远望资本 · 集团管控升级',
      company: '远望资本',
      contactName: '顾行舟',
      title: 'CFO',
      phone: '139-5500-4400',
      email: 'gu.xz@yuanwang-cap.com',
      source: 'PARTNER',
      status: 'QUALIFIED',
      owner: '赵一诺',
      industry: 'FINANCE',
      region: '华北 · 北京',
      score: 91,
      estimatedAmount: 1680000,
      createdAt: offset(-30, 11),
      updatedAt: offset(-1, 15),
      remark: '渠道伙伴联合推进，已完成两轮方案汇报。',
      convertedAccountId: ''
    },
    {
      id: 'lead_2005',
      no: 'LEAD-2026-0105',
      name: '海川新材 · 多工厂协同',
      company: '海川新材',
      contactName: '岳峰',
      title: '运营总监',
      phone: '138-6600-5500',
      email: 'yue.feng@haichuan-material.com',
      source: 'OUTBOUND',
      status: 'CONTACTED',
      owner: '孙域',
      industry: 'MANUFACTURE',
      region: '华南 · 佛山',
      score: 64,
      estimatedAmount: 350000,
      createdAt: offset(-12, 10),
      updatedAt: offset(-5, 9),
      remark: '主动拓展触达，客户正在比较三家厂商。',
      convertedAccountId: ''
    },
    {
      id: 'lead_2006',
      no: 'LEAD-2026-0106',
      name: '启明教育 · 校区行政协同',
      company: '启明教育',
      contactName: '温宁',
      title: '行政负责人',
      phone: '137-7700-6600',
      email: 'wen.ning@qiming-edu.cn',
      source: 'AD',
      status: 'LOST',
      owner: '陈嘉禾',
      industry: 'EDUCATION',
      region: '华中 · 长沙',
      score: 35,
      estimatedAmount: 90000,
      createdAt: offset(-40, 9),
      updatedAt: offset(-9, 16),
      remark: '预算取消，转为 2027 年再跟进。',
      convertedAccountId: '',
      lostReason: 'BUDGET'
    },
    {
      id: 'lead_2007',
      no: 'LEAD-2026-0107',
      name: '江海港务 · 合同全生命周期',
      company: '江海港务集团',
      contactName: '海事',
      title: '法务部长',
      phone: '136-8800-7700',
      email: 'haishi@jianghai-port.com',
      source: 'EXHIBITION',
      status: 'NEW',
      owner: '周牧',
      industry: 'LOGISTICS',
      region: '华东 · 宁波',
      score: 61,
      estimatedAmount: 620000,
      createdAt: offset(-3, 15),
      updatedAt: offset(-3, 15),
      remark: '展会名片收集，需先确认合同域独立部署要求。',
      convertedAccountId: ''
    },
    {
      id: 'lead_2008',
      no: 'LEAD-2026-0108',
      name: '新岭能源 · 预算与费控',
      company: '新岭能源',
      contactName: '段毅',
      title: '财务共享负责人',
      phone: '135-9900-8800',
      email: 'duan.yi@xinling-energy.com',
      source: 'REFERRAL',
      status: 'CONVERTED',
      owner: '赵一诺',
      industry: 'ENERGY',
      region: '西北 · 银川',
      score: 88,
      estimatedAmount: 780000,
      createdAt: offset(-36, 10),
      updatedAt: offset(-7, 11),
      remark: '已完成转客户，商机进入方案报价阶段。',
      convertedAccountId: 'acc_1009'
    }
  ]

  const opportunities = [
    {
      id: 'opp_3001',
      no: 'OPP-2026-0201',
      name: '华东智造 · 智能工厂二期数字化中枢',
      accountId: 'acc_1001',
      stage: 'NEGOTIATION',
      amount: 2860000,
      probability: 0.75,
      expectedCloseDate: dateOffset(28),
      owner: '林清',
      source: '老客户扩容',
      competitors: [
        { name: '蓝海数智', threat: 'MEDIUM', note: '价格更低，但缺少等保三级与多租户隔离案例' },
        { name: '自研团队', threat: 'LOW', note: '客户内部自研人力不足，倾向采购' }
      ],
      winReason: '',
      lossReason: '',
      createdAt: offset(-62, 9),
      updatedAt: offset(-1, 17)
    },
    {
      id: 'opp_3002',
      no: 'OPP-2026-0202',
      name: '云启信息 · 财务共享与客户域一体化',
      accountId: 'acc_1002',
      stage: 'PROPOSAL',
      amount: 1240000,
      probability: 0.5,
      expectedCloseDate: dateOffset(46),
      owner: '周牧',
      source: '续约增购',
      competitors: [
        { name: '云枢竞品 A', threat: 'HIGH', note: '已进入客户短名单，报价低 12%' }
      ],
      winReason: '',
      lossReason: '',
      createdAt: offset(-38, 10),
      updatedAt: offset(-3, 15)
    },
    {
      id: 'opp_3003',
      no: 'OPP-2026-0203',
      name: '恒泰医疗 · GxP 合规工作台',
      accountId: 'acc_1003',
      stage: 'QUALIFY',
      amount: 680000,
      probability: 0.25,
      expectedCloseDate: dateOffset(74),
      owner: '陈嘉禾',
      source: '官网线索',
      competitors: [
        { name: '医联云', threat: 'MEDIUM', note: '医疗行业垂直方案，功能贴合但扩展性弱' }
      ],
      winReason: '',
      lossReason: '',
      createdAt: offset(-24, 14),
      updatedAt: offset(-6, 10)
    },
    {
      id: 'opp_3004',
      no: 'OPP-2026-0204',
      name: '鼎盛能源 · 集团统一管控 POC',
      accountId: 'acc_1004',
      stage: 'PROPOSAL',
      amount: 1980000,
      probability: 0.45,
      expectedCloseDate: dateOffset(58),
      owner: '赵一诺',
      source: '主动拓展',
      competitors: [
        { name: '蓝海数智', threat: 'HIGH', note: '已在集团兄弟单位上线' },
        { name: '国际厂商 B', threat: 'MEDIUM', note: '品牌强但本地化与响应速度偏弱' }
      ],
      winReason: '',
      lossReason: '',
      createdAt: offset(-41, 11),
      updatedAt: offset(-2, 16)
    },
    {
      id: 'opp_3005',
      no: 'OPP-2026-0205',
      name: '星汇零售 · 门店运营协同增购',
      accountId: 'acc_1005',
      stage: 'NEGOTIATION',
      amount: 420000,
      probability: 0.8,
      expectedCloseDate: dateOffset(18),
      owner: '孙域',
      source: '增购',
      competitors: [],
      winReason: '',
      lossReason: '',
      createdAt: offset(-33, 9),
      updatedAt: offset(-4, 13)
    },
    {
      id: 'opp_3006',
      no: 'OPP-2026-0206',
      name: '长风物流 · 2027 年度续约',
      accountId: 'acc_1006',
      stage: 'NEGOTIATION',
      amount: 960000,
      probability: 0.7,
      expectedCloseDate: dateOffset(12),
      owner: '周牧',
      source: '续约',
      competitors: [
        { name: '自研替代', threat: 'LOW', note: '客户 IT 团队提出自研评估，尚未立项' }
      ],
      winReason: '',
      lossReason: '',
      createdAt: offset(-52, 10),
      updatedAt: offset(-2, 9)
    },
    {
      id: 'opp_3007',
      no: 'OPP-2026-0207',
      name: '明德教育 · 校区行政与费控试点',
      accountId: 'acc_1007',
      stage: 'QUALIFY',
      amount: 160000,
      probability: 0.2,
      expectedCloseDate: dateOffset(88),
      owner: '陈嘉禾',
      source: '试用转商机',
      competitors: [
        { name: '轻量 SaaS C', threat: 'MEDIUM', note: '价格低，功能覆盖仅费控' }
      ],
      winReason: '',
      lossReason: '',
      createdAt: offset(-14, 15),
      updatedAt: offset(-7, 10)
    },
    {
      id: 'opp_3008',
      no: 'OPP-2026-0208',
      name: '瑞康医药 · 统一工作台一期',
      accountId: 'acc_1009',
      stage: 'PROPOSAL',
      amount: 960000,
      probability: 0.55,
      expectedCloseDate: dateOffset(52),
      owner: '林清',
      source: '线索转商机',
      competitors: [
        { name: '医联云', threat: 'MEDIUM', note: '已有医药行业客户案例' }
      ],
      winReason: '',
      lossReason: '',
      createdAt: offset(-7, 11),
      updatedAt: offset(-1, 15)
    },
    {
      id: 'opp_3009',
      no: 'OPP-2026-0109',
      name: '云启信息 · 合同域独立部署',
      accountId: 'acc_1002',
      stage: 'WON',
      amount: 520000,
      probability: 1,
      expectedCloseDate: dateOffset(-9),
      owner: '周牧',
      source: '增购',
      competitors: [],
      winReason: 'SOLUTION',
      lossReason: '',
      createdAt: offset(-96, 9),
      updatedAt: offset(-9, 16)
    },
    {
      id: 'opp_3010',
      no: 'OPP-2026-0110',
      name: '华筑建设 · 协同办公改造',
      accountId: 'acc_1008',
      stage: 'LOST',
      amount: 300000,
      probability: 0,
      expectedCloseDate: dateOffset(-40),
      owner: '孙域',
      source: '老客户',
      competitors: [
        { name: '轻量 SaaS C', threat: 'HIGH', note: '以低价中标' }
      ],
      winReason: '',
      lossReason: 'PRICE',
      createdAt: offset(-120, 10),
      updatedAt: offset(-40, 15)
    }
  ]

  const quotes = [
    {
      id: 'quo_4001',
      no: 'QUO-2026-0301',
      accountId: 'acc_1001',
      accountName: '华东智造集团有限公司',
      opportunityId: 'opp_3001',
      opportunityName: '华东智造 · 智能工厂二期数字化中枢',
      status: 'PENDING_APPROVAL',
      version: 2,
      owner: '林清',
      validUntil: dateOffset(24),
      taxRate: 0.06,
      discountRate: 0.08,
      currency: 'CNY',
      lines: [
        { id: 'ql_1', itemName: '丰麟云枢 · 平台订阅（500 用户）', spec: '企业版 / 年', unit: '套', quantity: 1, unitPrice: 1800000, discountRate: 0.08 },
        { id: 'ql_2', itemName: '智能制造域实施服务', spec: '人天 × 60', unit: '项', quantity: 1, unitPrice: 720000, discountRate: 0.08 },
        { id: 'ql_3', itemName: '等保三级测评与整改支持', spec: '含测评陪同', unit: '项', quantity: 1, unitPrice: 180000, discountRate: 0 }
      ],
      versions: [
        { version: 1, amount: 2776140, discountRate: 0.03, status: 'SUPERSEDED', createdAt: offset(-30, 10), note: '初版报价，客户要求整体折扣' },
        { version: 2, amount: 2648304, discountRate: 0.0747, status: 'PENDING_APPROVAL', createdAt: offset(-6, 14), note: '按客户预算调整折扣至 8%' }
      ],
      approval: { approver: '', at: '', comment: '', decision: '' },
      contractId: '',
      createdAt: offset(-30, 10),
      updatedAt: offset(-6, 14),
      remark: '客户要求 8% 整体折扣，需销售运营审批。'
    },
    {
      id: 'quo_4002',
      no: 'QUO-2026-0302',
      accountId: 'acc_1002',
      accountName: '云启信息技术股份有限公司',
      opportunityId: 'opp_3002',
      opportunityName: '云启信息 · 财务共享与客户域一体化',
      status: 'DRAFT',
      version: 1,
      owner: '周牧',
      validUntil: dateOffset(30),
      taxRate: 0.06,
      discountRate: 0.05,
      currency: 'CNY',
      lines: [
        { id: 'ql_4', itemName: '丰麟云枢 · 平台订阅（200 用户）', spec: '企业版 / 年', unit: '套', quantity: 1, unitPrice: 860000, discountRate: 0.05 },
        { id: 'ql_5', itemName: '财务共享域实施', spec: '人天 × 40', unit: '项', quantity: 1, unitPrice: 320000, discountRate: 0.05 },
        { id: 'ql_6', itemName: '客户域数据迁移', spec: '含清洗与校验', unit: '项', quantity: 1, unitPrice: 120000, discountRate: 0 }
      ],
      versions: [
        { version: 1, amount: 1245000, discountRate: 0.05, status: 'DRAFT', createdAt: offset(-5, 11), note: '初稿，待补充客户域实施范围' }
      ],
      approval: { approver: '', at: '', comment: '', decision: '' },
      contractId: '',
      createdAt: offset(-5, 11),
      updatedAt: offset(-5, 11),
      remark: '待与客户确认报价范围后提交审批。'
    },
    {
      id: 'quo_4003',
      no: 'QUO-2026-0303',
      accountId: 'acc_1004',
      accountName: '鼎盛能源集团有限公司',
      opportunityId: 'opp_3004',
      opportunityName: '鼎盛能源 · 集团统一管控 POC',
      status: 'APPROVED',
      version: 3,
      owner: '赵一诺',
      validUntil: dateOffset(15),
      taxRate: 0.06,
      discountRate: 0.12,
      currency: 'CNY',
      lines: [
        { id: 'ql_7', itemName: '丰麟云枢 · 私有化部署许可', spec: '集团版', unit: '套', quantity: 1, unitPrice: 1500000, discountRate: 0.12 },
        { id: 'ql_8', itemName: 'POC 验证与迁移服务', spec: '人天 × 45', unit: '项', quantity: 1, unitPrice: 480000, discountRate: 0.12 }
      ],
      versions: [
        { version: 1, amount: 2088000, discountRate: 0.02, status: 'SUPERSEDED', createdAt: offset(-28, 9), note: '标准报价' },
        { version: 2, amount: 2016000, discountRate: 0.06, status: 'SUPERSEDED', createdAt: offset(-18, 15), note: '客户要求 6% 折扣' },
        { version: 3, amount: 1917600, discountRate: 0.12, status: 'APPROVED', createdAt: offset(-9, 10), note: '集团框架协议价，审批通过' }
      ],
      approval: { approver: '林清', at: offset(-8, 16), comment: '同意战略折扣，需锁定三年框架。', decision: 'APPROVED' },
      contractId: 'ctr_5002',
      createdAt: offset(-28, 9),
      updatedAt: offset(-8, 16),
      remark: '已批准，待客户走内部用印流程。'
    },
    {
      id: 'quo_4004',
      no: 'QUO-2026-0304',
      accountId: 'acc_1005',
      accountName: '星汇零售连锁有限公司',
      opportunityId: 'opp_3005',
      opportunityName: '星汇零售 · 门店运营协同增购',
      status: 'APPROVED',
      version: 1,
      owner: '孙域',
      validUntil: dateOffset(20),
      taxRate: 0.06,
      discountRate: 0.03,
      currency: 'CNY',
      lines: [
        { id: 'ql_9', itemName: '门店运营协同模块（120 门店）', spec: '标准版 / 年', unit: '套', quantity: 1, unitPrice: 380000, discountRate: 0.03 },
        { id: 'ql_10', itemName: '移动端培训与上线支持', spec: '人天 × 12', unit: '项', quantity: 1, unitPrice: 60000, discountRate: 0 }
      ],
      versions: [
        { version: 1, amount: 428600, discountRate: 0.03, status: 'APPROVED', createdAt: offset(-20, 14), note: '增购标准报价' }
      ],
      approval: { approver: '林清', at: offset(-19, 10), comment: '增购折扣在授权范围内。', decision: 'APPROVED' },
      contractId: '',
      createdAt: offset(-20, 14),
      updatedAt: offset(-19, 10),
      remark: '待转销售合同。'
    },
    {
      id: 'quo_4005',
      no: 'QUO-2026-0305',
      accountId: 'acc_1006',
      accountName: '长风物流股份有限公司',
      opportunityId: 'opp_3006',
      opportunityName: '长风物流 · 2027 年度续约',
      status: 'DRAFT',
      version: 1,
      owner: '周牧',
      validUntil: dateOffset(35),
      taxRate: 0.06,
      discountRate: 0.06,
      currency: 'CNY',
      lines: [
        { id: 'ql_11', itemName: '丰麟云枢 · 年度续约（180 用户）', spec: '企业版 / 年', unit: '套', quantity: 1, unitPrice: 780000, discountRate: 0.06 },
        { id: 'ql_12', itemName: '物流域扩展与培训', spec: '人天 × 20', unit: '项', quantity: 1, unitPrice: 180000, discountRate: 0.06 }
      ],
      versions: [
        { version: 1, amount: 902400, discountRate: 0.06, status: 'DRAFT', createdAt: offset(-8, 9), note: '续约初稿' }
      ],
      approval: { approver: '', at: '', comment: '', decision: '' },
      contractId: '',
      createdAt: offset(-8, 9),
      updatedAt: offset(-8, 9),
      remark: '客户希望延长至 18 个月，待确认。'
    },
    {
      id: 'quo_4006',
      no: 'QUO-2026-0306',
      accountId: 'acc_1002',
      accountName: '云启信息技术股份有限公司',
      opportunityId: 'opp_3009',
      opportunityName: '云启信息 · 合同域独立部署',
      status: 'CONVERTED',
      version: 1,
      owner: '周牧',
      validUntil: dateOffset(-2),
      taxRate: 0.06,
      discountRate: 0.04,
      currency: 'CNY',
      lines: [
        { id: 'ql_13', itemName: '合同域独立部署许可', spec: '按 500 并发', unit: '套', quantity: 1, unitPrice: 420000, discountRate: 0.04 },
        { id: 'ql_14', itemName: '法务流程配置服务', spec: '人天 × 15', unit: '项', quantity: 1, unitPrice: 100000, discountRate: 0.04 }
      ],
      versions: [
        { version: 1, amount: 499200, discountRate: 0.04, status: 'CONVERTED', createdAt: offset(-40, 10), note: '已转销售合同' }
      ],
      approval: { approver: '林清', at: offset(-38, 15), comment: '合规范围确认，同意。', decision: 'APPROVED' },
      contractId: 'ctr_5001',
      createdAt: offset(-40, 10),
      updatedAt: offset(-36, 11),
      remark: '已转合同 Ctr-2026-0501。'
    },
    {
      id: 'quo_4007',
      no: 'QUO-2026-0307',
      accountId: 'acc_1003',
      accountName: '恒泰医疗科技（上海）有限公司',
      opportunityId: 'opp_3003',
      opportunityName: '恒泰医疗 · GxP 合规工作台',
      status: 'REJECTED',
      version: 1,
      owner: '陈嘉禾',
      validUntil: dateOffset(10),
      taxRate: 0.06,
      discountRate: 0.15,
      currency: 'CNY',
      lines: [
        { id: 'ql_15', itemName: '丰麟云枢 · 医疗合规版（120 用户）', spec: '企业版 / 年', unit: '套', quantity: 1, unitPrice: 560000, discountRate: 0.15 },
        { id: 'ql_16', itemName: '等保三级整改支持', spec: '含渗透测试', unit: '项', quantity: 1, unitPrice: 120000, discountRate: 0.15 }
      ],
      versions: [
        { version: 1, amount: 581400, discountRate: 0.15, status: 'REJECTED', createdAt: offset(-12, 10), note: '折扣超出授权，审批驳回' }
      ],
      approval: { approver: '林清', at: offset(-11, 14), comment: '15% 折扣超出标准授权，请拆分服务包后重报。', decision: 'REJECTED' },
      contractId: '',
      createdAt: offset(-12, 10),
      updatedAt: offset(-11, 14),
      remark: '需拆分服务包并重新提交版本 2。'
    }
  ]

  const contracts = [
    {
      id: 'ctr_5001',
      no: 'Ctr-2026-0501',
      name: '云启信息 · 合同域独立部署销售合同',
      accountId: 'acc_1002',
      accountName: '云启信息技术股份有限公司',
      quoteId: 'quo_4006',
      amount: 499200,
      status: 'ACTIVE',
      owner: '周牧',
      paymentTerms: 'MILESTONE',
      startDate: dateOffset(-34),
      endDate: dateOffset(331),
      signAt: offset(-36, 11),
      signedBy: '周牧',
      clientSigner: '贺知远',
      createdAt: offset(-36, 11),
      updatedAt: offset(-34, 9),
      remark: '分三期收款，首期已到账。'
    },
    {
      id: 'ctr_5002',
      no: 'Ctr-2026-0502',
      name: '鼎盛能源 · 集团统一管控框架协议',
      accountId: 'acc_1004',
      accountName: '鼎盛能源集团有限公司',
      quoteId: 'quo_4003',
      amount: 1917600,
      status: 'PENDING_SIGN',
      owner: '赵一诺',
      paymentTerms: 'NET_60',
      startDate: dateOffset(1),
      endDate: dateOffset(365),
      signAt: '',
      signedBy: '',
      clientSigner: '',
      createdAt: offset(-8, 17),
      updatedAt: offset(-8, 17),
      remark: '客户法务用印中，预计本月完成签署。'
    },
    {
      id: 'ctr_5003',
      no: 'Ctr-2025-0488',
      name: '华东智造 · 智能工厂一期平台合同',
      accountId: 'acc_1001',
      accountName: '华东智造集团有限公司',
      quoteId: '',
      amount: 2340000,
      status: 'ACTIVE',
      owner: '林清',
      paymentTerms: 'NET_30',
      startDate: dateOffset(-320),
      endDate: dateOffset(45),
      signAt: offset(-324, 10),
      signedBy: '林清',
      clientSigner: '徐立群',
      createdAt: offset(-324, 10),
      updatedAt: offset(-2, 15),
      remark: '一期验收完成，二期商机推进中。'
    },
    {
      id: 'ctr_5004',
      no: 'Ctr-2026-0462',
      name: '长风物流 · 2026 年度平台服务合同',
      accountId: 'acc_1006',
      accountName: '长风物流股份有限公司',
      quoteId: '',
      amount: 880000,
      status: 'SIGNED',
      owner: '周牧',
      paymentTerms: 'NET_60',
      startDate: dateOffset(-360),
      endDate: dateOffset(5),
      signAt: offset(-364, 14),
      signedBy: '周牧',
      clientSigner: '伍承志',
      createdAt: offset(-364, 14),
      updatedAt: offset(-8, 9),
      remark: '即将到期，续约商机已进入谈判。'
    },
    {
      id: 'ctr_5005',
      no: 'Ctr-2026-0451',
      name: '星汇零售 · 门店协同服务合同',
      accountId: 'acc_1005',
      accountName: '星汇零售连锁有限公司',
      quoteId: '',
      amount: 360000,
      status: 'CLOSED',
      owner: '孙域',
      paymentTerms: 'NET_30',
      startDate: dateOffset(-400),
      endDate: dateOffset(-35),
      signAt: offset(-404, 10),
      signedBy: '孙域',
      clientSigner: '麦子豪',
      createdAt: offset(-404, 10),
      updatedAt: offset(-30, 16),
      remark: '履约完成并结项，增购商机另行推进。'
    }
  ]

  const invoices = [
    { id: 'inv_6001', no: 'INV-2026-0901', contractId: 'ctr_5003', accountId: 'acc_1001', amount: 1170000, paidAmount: 1170000, status: 'PAID', issuedAt: offset(-180, 10), dueAt: dateOffset(-150) },
    { id: 'inv_6002', no: 'INV-2026-0962', contractId: 'ctr_5003', accountId: 'acc_1001', amount: 1170000, paidAmount: 400000, status: 'OVERDUE', issuedAt: offset(-70, 10), dueAt: dateOffset(-10) },
    { id: 'inv_6003', no: 'INV-2026-1008', contractId: 'ctr_5001', accountId: 'acc_1002', amount: 166400, paidAmount: 166400, status: 'PAID', issuedAt: offset(-30, 11), dueAt: dateOffset(-1) },
    { id: 'inv_6004', no: 'INV-2026-1044', contractId: 'ctr_5001', accountId: 'acc_1002', amount: 166400, paidAmount: 0, status: 'ISSUED', issuedAt: offset(-4, 15), dueAt: dateOffset(26) },
    { id: 'inv_6005', no: 'INV-2026-0877', contractId: 'ctr_5004', accountId: 'acc_1006', amount: 440000, paidAmount: 440000, status: 'PAID', issuedAt: offset(-210, 9), dueAt: dateOffset(-150) },
    { id: 'inv_6006', no: 'INV-2026-0931', contractId: 'ctr_5004', accountId: 'acc_1006', amount: 440000, paidAmount: 200000, status: 'OVERDUE', issuedAt: offset(-95, 14), dueAt: dateOffset(-35) }
  ]

  const timeline = [
    { id: 'tl_1', accountId: 'acc_1001', type: 'MEETING', title: '二期项目启动会', content: '与徐立群 CIO 及采购、财务三方确认二期范围，明确 12 月完成商务谈判。', actor: '林清', at: offset(-2, 15) },
    { id: 'tl_2', accountId: 'acc_1001', type: 'QUOTE', title: '报价 QUO-2026-0301 版本 2 已提交审批', content: '按客户预算整体折扣调整至 8%，金额 ¥2,692,800。', actor: '林清', at: offset(-6, 14) },
    { id: 'tl_3', accountId: 'acc_1001', type: 'INVOICE', title: '发票 INV-2026-0962 逾期提醒', content: '二期首款 ¥1,170,000 已逾期 10 天，已发送催收邮件。', actor: '系统', at: offset(-9, 9) },
    { id: 'tl_4', accountId: 'acc_1001', type: 'CALL', title: '采购总监罗敏电话沟通', content: '确认等保测评由客户指定机构执行，需在合同中补充责任边界。', actor: '林清', at: offset(-13, 11) },
    { id: 'tl_5', accountId: 'acc_1002', type: 'CONTRACT', title: '合同 Ctr-2026-0501 进入履约中', content: '首期款到账，实施团队已进场。', actor: '周牧', at: offset(-34, 9) },
    { id: 'tl_6', accountId: 'acc_1002', type: 'MEETING', title: '财务共享中心需求澄清', content: '林双提出凭证与客户域数据口径一致性要求，需财务域协同。', actor: '周牧', at: offset(-3, 15) },
    { id: 'tl_7', accountId: 'acc_1002', type: 'EMAIL', title: '发送客户域一体化方案 V1.2', content: '附实施排期与数据迁移清单。', actor: '周牧', at: offset(-11, 10) },
    { id: 'tl_8', accountId: 'acc_1003', type: 'NOTE', title: '合规要求补充记录', content: 'GxP 审计追踪需保留 10 年，平台日志策略需单独配置。', actor: '陈嘉禾', at: offset(-6, 10) },
    { id: 'tl_9', accountId: 'acc_1003', type: 'CALL', title: '姜文渊技术答疑', content: '确认多租户隔离与字段级加密能力，客户认可。', actor: '陈嘉禾', at: offset(-16, 14) },
    { id: 'tl_10', accountId: 'acc_1004', type: 'QUOTE', title: '框架协议报价版本 3 审批通过', content: '12% 战略折扣获批，锁定三年框架。', actor: '林清', at: offset(-8, 16) },
    { id: 'tl_11', accountId: 'acc_1004', type: 'MEETING', title: '集团数字化办公室 POC 评审', content: '韩立主任要求补充多租户压测报告与等保三级证明。', actor: '赵一诺', at: offset(-3, 14) },
    { id: 'tl_12', accountId: 'acc_1005', type: 'QUOTE', title: '增购报价审批通过', content: '门店协同模块 120 门店，金额 ¥428,600。', actor: '孙域', at: offset(-19, 10) },
    { id: 'tl_13', accountId: 'acc_1006', type: 'MEETING', title: '2027 续约谈判第一轮', content: '客户希望延长至 18 个月并要求 8% 折扣，待内部评估。', actor: '周牧', at: offset(-8, 9) },
    { id: 'tl_14', accountId: 'acc_1006', type: 'INVOICE', title: '发票 INV-2026-0931 部分收款', content: '已收 ¥200,000，剩余 ¥240,000 逾期 35 天。', actor: '系统', at: offset(-30, 16) },
    { id: 'tl_15', accountId: 'acc_1007', type: 'MEETING', title: 'POC 第三周复盘', content: '校区行政使用活跃，但预算需 2027 Q1 才能落实。', actor: '陈嘉禾', at: offset(-21, 10) },
    { id: 'tl_16', accountId: 'acc_1008', type: 'NOTE', title: '流失原因归档', content: '预算冻结，客户选择低价轻量方案，保留复购跟进。', actor: '孙域', at: offset(-64, 15) },
    { id: 'tl_17', accountId: 'acc_1009', type: 'NOTE', title: '线索转客户完成', content: '由线索 LEAD-2026-0108 转换，客户编码 CUS-2026-0009。', actor: '赵一诺', at: offset(-7, 11) },
    { id: 'tl_18', accountId: 'acc_1009', type: 'OPPORTUNITY', title: '商机 OPP-2026-0208 进入方案报价', content: '预计成交 ¥960,000，概率 55%。', actor: '林清', at: offset(-1, 15) }
  ]

  // 线索转客户产生的第 9 个客户（与 LEAD-2026-0108 对应）
  accounts.push({
    id: 'acc_1009',
    no: 'CUS-2026-0009',
    name: '新岭能源集团股份有限公司',
    shortName: '新岭能源',
    industry: 'ENERGY',
    scale: 'MEDIUM',
    level: 'B',
    status: 'ACTIVE',
    owner: '赵一诺',
    region: '西北 · 银川',
    website: 'www.xinling-energy.com',
    phone: '0951-668 2200',
    email: 'contact@xinling-energy.com',
    address: '宁夏银川市金凤区北京中路 168 号',
    taxNo: '91640100MA75X8K33N',
    creditLimit: 700000,
    annualRevenue: 38000000,
    employees: 1200,
    healthScore: 77,
    source: '线索转换',
    tags: ['新客户', '能源', '预算充足'],
    contacts: [
      { id: 'ct_14', name: '段毅', title: '财务共享负责人', phone: '135-9900-8800', email: 'duan.yi@xinling-energy.com', primary: true }
    ],
    createdAt: offset(-7, 11),
    updatedAt: offset(-1, 15),
    remark: '由线索 LEAD-2026-0108 转换，已进入方案报价阶段。'
  })

  return {
    accounts,
    leads,
    opportunities,
    quotes,
    contracts,
    invoices,
    timeline,
    ...createCommerceSeed({ accounts, quotes, contracts }),
    ...createServiceSeed(),
    ...createChannelSeed(),
    meta: {
      owners: CREDIT_OWNERS,
      industries: ['MANUFACTURE', 'IT', 'FINANCE', 'MEDICAL', 'EDUCATION', 'ENERGY', 'RETAIL', 'LOGISTICS', 'REAL_ESTATE', 'GOVERNMENT'],
      taxRates: [0.13, 0.09, 0.06, 0.03]
    }
  }
}
