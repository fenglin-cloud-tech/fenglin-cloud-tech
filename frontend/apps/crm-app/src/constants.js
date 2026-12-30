// 丰麟云客户域 · 微应用常量：权限点、导航、状态字典与演示视角
// 权限点与 /api/crm/** 鉴权口径一致，前端仅做入口隐藏与按钮禁用，最终以后端判定为准

export const CRM_PERMISSIONS = {
  ACCOUNT_READ: 'crm:account:read',
  ACCOUNT_WRITE: 'crm:account:write',
  LEAD_READ: 'crm:lead:read',
  LEAD_WRITE: 'crm:lead:write',
  // 契约仅提供 crm:lead:write，线索转客户复用写权限
  LEAD_CONVERT: 'crm:lead:write',
  OPPORTUNITY_READ: 'crm:opportunity:read',
  OPPORTUNITY_WRITE: 'crm:opportunity:write',
  // 契约仅提供 crm:opportunity:write，赢/输判定复用写权限
  OPPORTUNITY_CLOSE: 'crm:opportunity:write',
  QUOTE_READ: 'crm:quote:read',
  QUOTE_WRITE: 'crm:quote:write',
  QUOTE_APPROVE: 'crm:quote:approve',
  CONTRACT_READ: 'crm:contract:read',
  CONTRACT_WRITE: 'crm:contract:write',
  // 契约仅提供 crm:contract:write，签署复用写权限
  CONTRACT_SIGN: 'crm:contract:write',
  ORDER_READ: 'crm:order:read',
  ORDER_WRITE: 'crm:order:write',
  ORDER_CONFIRM: 'crm:order:confirm',
  ORDER_SHIP: 'crm:order:ship',
  MEMBER_READ: 'crm:member:read',
  MEMBER_WRITE: 'crm:member:write',
  CAMPAIGN_READ: 'crm:campaign:read',
  CAMPAIGN_WRITE: 'crm:campaign:write',
  SERVICE_READ: 'crm:service:read',
  SERVICE_WRITE: 'crm:service:write',
  // 派单与升级单独授权：服务经理派单、工程师仅处理自有工单
  SERVICE_DISPATCH: 'crm:service:dispatch',
  SERVICE_CLOSE: 'crm:service:write',
  CHANNEL_READ: 'crm:channel:read',
  CHANNEL_WRITE: 'crm:channel:write',
  // 准入审批与返利结算分离，避免渠道运营越权结算
  CHANNEL_APPROVE: 'crm:channel:write',
  CHANNEL_SETTLE: 'crm:channel:settle'
}

export const PERMISSION_LABELS = {
  'crm:account:read': '查看客户档案与 360',
  'crm:account:write': '维护客户、联系人与标签',
  'crm:lead:read': '查看线索池',
  'crm:lead:write': '维护线索与线索转客户',
  'crm:opportunity:read': '查看商机与预测',
  'crm:opportunity:write': '维护商机、阶段推进与赢输判定',
  'crm:quote:read': '查看报价单',
  'crm:quote:write': '创建报价与版本',
  'crm:quote:approve': '报价审批',
  'crm:contract:read': '查看销售合同',
  'crm:contract:write': '维护销售合同与签署',
  'crm:order:read': '查看销售订单与履约',
  'crm:order:write': '创建、确认、发货、签收与退货',
  'crm:member:read': '查看会员档案与积分',
  'crm:member:write': '维护会员档案与积分调整',
  'crm:campaign:read': '查看营销活动、客群与 ROI',
  'crm:campaign:write': '维护优惠券、营销活动与客群',
  'crm:service:read': '查看服务工单、备件、记录与服务合同',
  'crm:service:write': '受理服务请求、登记服务记录与回访',
  'crm:service:dispatch': '派单、指派工程师与超时升级',
  'crm:service:close': '关闭服务工单与归档满意度',
  'crm:channel:read': '查看经销商、政策、返利、渠道订单与库存',
  'crm:channel:write': '维护经销商、渠道订单与库存上报',
  'crm:channel:approve': '经销商准入审批与等级调整',
  'crm:channel:settle': '返利规则维护与结算单确认'
}

// 顶层页签即工作台三个入口：客户 360 / 线索与商机 / 报价与销售合同
export const MODULES = [
  {
    key: 'account',
    label: '客户 360',
    icon: '客',
    permission: CRM_PERMISSIONS.ACCOUNT_READ,
    kicker: 'CUSTOMER 360',
    desc: '客户主数据、联系人与标签、活动时间线，以及商机 / 报价 / 合同 / 发票四域聚合快照。',
    tabs: [
      { key: 'list', label: '客户列表', permission: CRM_PERMISSIONS.ACCOUNT_READ },
      { key: 'timeline', label: '活动时间线', permission: CRM_PERMISSIONS.ACCOUNT_READ }
    ]
  },
  {
    key: 'lead',
    label: '线索与商机',
    icon: '线',
    permission: CRM_PERMISSIONS.LEAD_READ,
    kicker: 'LEAD TO CASH',
    desc: '线索培育与转客户、商机看板与阶段推进，金额、概率、加权预测、赢输原因与竞争对手。',
    tabs: [
      { key: 'leads', label: '线索池', permission: CRM_PERMISSIONS.LEAD_READ },
      { key: 'board', label: '商机看板', permission: CRM_PERMISSIONS.OPPORTUNITY_READ }
    ]
  },
  {
    key: 'quote',
    label: '报价与销售合同',
    icon: '价',
    permission: CRM_PERMISSIONS.QUOTE_READ,
    kicker: 'QUOTE TO CONTRACT',
    desc: '报价单多版本、行项目与折扣、审批流转与转销售合同；合同列表、详情与电子签署。',
    tabs: [
      { key: 'quotes', label: '报价单', permission: CRM_PERMISSIONS.QUOTE_READ },
      { key: 'contracts', label: '销售合同', permission: CRM_PERMISSIONS.CONTRACT_READ }
    ]
  },
  {
    key: 'order',
    label: '订单与履约',
    icon: '单',
    permission: CRM_PERMISSIONS.ORDER_READ,
    kicker: 'ORDER TO CASH',
    desc: '销售订单从报价或合同转入，覆盖确认、发货、签收、退货全流程，跟踪回款状态与销售发票关联。',
    tabs: [
      { key: 'orders', label: '订单台账', permission: CRM_PERMISSIONS.ORDER_READ },
      { key: 'fulfillment', label: '履约看板', permission: CRM_PERMISSIONS.ORDER_READ }
    ]
  },
  {
    key: 'member',
    label: '会员与营销',
    icon: '会',
    permission: CRM_PERMISSIONS.MEMBER_READ,
    kicker: 'MEMBER & GROWTH',
    desc: '会员档案与等级、积分台账、优惠券、营销活动、客群分群，以及活动成员与 ROI 指标。',
    tabs: [
      { key: 'members', label: '会员档案', permission: CRM_PERMISSIONS.MEMBER_READ },
      { key: 'points', label: '积分台账', permission: CRM_PERMISSIONS.MEMBER_READ },
      { key: 'coupons', label: '优惠券', permission: CRM_PERMISSIONS.CAMPAIGN_READ },
      { key: 'campaigns', label: '营销活动', permission: CRM_PERMISSIONS.CAMPAIGN_READ },
      { key: 'segments', label: '客群分群', permission: CRM_PERMISSIONS.CAMPAIGN_READ }
    ]
  },
  {
    key: 'service',
    label: '售后服务与工单',
    icon: '服',
    permission: CRM_PERMISSIONS.SERVICE_READ,
    kicker: 'SERVICE & TICKET',
    desc: '服务请求受理、派单与工程师、SLA 倒计时与超时升级、备件领用、服务记录与回访满意度、服务合同与保养计划。',
    tabs: [
      { key: 'requests', label: '服务工单', permission: CRM_PERMISSIONS.SERVICE_READ },
      { key: 'parts', label: '备件领用', permission: CRM_PERMISSIONS.SERVICE_READ },
      { key: 'records', label: '服务记录与回访', permission: CRM_PERMISSIONS.SERVICE_READ },
      { key: 'contracts', label: '服务合同与保养', permission: CRM_PERMISSIONS.SERVICE_READ }
    ]
  },
  {
    key: 'channel',
    label: '渠道与经销',
    icon: '渠',
    permission: CRM_PERMISSIONS.CHANNEL_READ,
    kicker: 'CHANNEL & PARTNER',
    desc: '经销商列表与准入审核、等级与渠道政策、返利规则与结算单、渠道订单、渠道库存上报视图与渠道门户数据。',
    tabs: [
      { key: 'dealers', label: '经销商与准入', permission: CRM_PERMISSIONS.CHANNEL_READ },
      { key: 'policies', label: '等级与政策', permission: CRM_PERMISSIONS.CHANNEL_READ },
      { key: 'rebates', label: '返利与结算', permission: CRM_PERMISSIONS.CHANNEL_READ },
      { key: 'orders', label: '渠道订单', permission: CRM_PERMISSIONS.CHANNEL_READ },
      { key: 'inventory', label: '渠道库存', permission: CRM_PERMISSIONS.CHANNEL_READ },
      { key: 'portal', label: '渠道门户', permission: CRM_PERMISSIONS.CHANNEL_READ }
    ]
  }
]

export const MODULE_MAP = MODULES.reduce((result, item) => {
  result[item.key] = item
  return result
}, {})

export const ACCOUNT_STATUSES = [
  { value: 'ACTIVE', label: '合作中', tone: 'ok' },
  { value: 'POTENTIAL', label: '潜在客户', tone: 'info' },
  { value: 'INACTIVE', label: '已停用', tone: 'gray' },
  { value: 'CHURNED', label: '已流失', tone: 'danger' }
]

export const ACCOUNT_LEVELS = [
  { value: 'A', label: 'A · 战略客户', tone: 'ok' },
  { value: 'B', label: 'B · 重点客户', tone: 'copper' },
  { value: 'C', label: 'C · 一般客户', tone: 'info' },
  { value: 'D', label: 'D · 观察客户', tone: 'gray' }
]

export const INDUSTRIES = [
  { value: 'MANUFACTURE', label: '智能制造' },
  { value: 'IT', label: '信息技术' },
  { value: 'FINANCE', label: '金融保险' },
  { value: 'MEDICAL', label: '医疗健康' },
  { value: 'EDUCATION', label: '教育' },
  { value: 'ENERGY', label: '能源电力' },
  { value: 'RETAIL', label: '零售连锁' },
  { value: 'LOGISTICS', label: '物流运输' },
  { value: 'REAL_ESTATE', label: '建筑地产' },
  { value: 'GOVERNMENT', label: '政府公共' }
]

export const TIMELINE_TYPES = [
  { value: 'CALL', label: '电话沟通', tone: 'info' },
  { value: 'VISIT', label: '上门拜访', tone: 'copper' },
  { value: 'EMAIL', label: '邮件往来', tone: 'gray' },
  { value: 'MEETING', label: '客户拜访', tone: 'copper' },
  { value: 'NOTE', label: '内部备注', tone: 'gray' },
  { value: 'OPPORTUNITY', label: '商机进展', tone: 'warn' },
  { value: 'QUOTE', label: '报价流转', tone: 'warn' },
  { value: 'CONTRACT', label: '合同签署', tone: 'ok' },
  { value: 'INVOICE', label: '开票收款', tone: 'ok' }
]

// 契约 crm.yaml 活动类型仅允许 CALL/VISIT/EMAIL/MEETING/NOTE
export const ACTIVITY_TYPES = [
  { value: 'CALL', label: '电话沟通' },
  { value: 'VISIT', label: '上门拜访' },
  { value: 'EMAIL', label: '邮件往来' },
  { value: 'MEETING', label: '会议沟通' },
  { value: 'NOTE', label: '内部备注' }
]

export const LEAD_STATUSES = [
  { value: 'NEW', label: '新线索', tone: 'info' },
  { value: 'CONTACTED', label: '已联系', tone: 'warn' },
  { value: 'QUALIFIED', label: '已确认', tone: 'copper' },
  { value: 'CONVERTED', label: '已转客户', tone: 'ok' },
  { value: 'LOST', label: '已失效', tone: 'danger' }
]

export const LEAD_SOURCES = [
  { value: 'WEB', label: '官网表单' },
  { value: 'EXHIBITION', label: '行业展会' },
  { value: 'REFERRAL', label: '客户转介绍' },
  { value: 'OUTBOUND', label: '主动拓展' },
  { value: 'AD', label: '广告投放' },
  { value: 'PARTNER', label: '渠道伙伴' },
  { value: 'PHONE', label: '电话来源' },
  { value: 'OTHER', label: '其他来源' }
]

export const OPPORTUNITY_STAGES = [
  { value: 'QUALIFY', label: '需求确认', tone: 'info', probability: 20 },
  { value: 'PROPOSAL', label: '方案报价', tone: 'copper', probability: 45 },
  { value: 'NEGOTIATION', label: '商务谈判', tone: 'warn', probability: 70 },
  { value: 'WON', label: '赢单', tone: 'ok', probability: 100 },
  { value: 'LOST', label: '输单', tone: 'danger', probability: 0 }
]

export const OPEN_STAGES = ['QUALIFY', 'PROPOSAL', 'NEGOTIATION']

export const WIN_REASONS = [
  { value: 'SOLUTION', label: '方案匹配度' },
  { value: 'PRICE', label: '价格优势' },
  { value: 'RELATIONSHIP', label: '客户关系' },
  { value: 'SERVICE', label: '交付与服务' },
  { value: 'BRAND', label: '品牌与案例' }
]

export const LOSS_REASONS = [
  { value: 'PRICE', label: '价格偏高' },
  { value: 'FEATURE', label: '功能缺失' },
  { value: 'COMPETITION', label: '竞争对手介入' },
  { value: 'TIMING', label: '项目时机' },
  { value: 'BUDGET', label: '预算取消' },
  { value: 'RELATIONSHIP', label: '客户关系' }
]

export const COMPETITOR_THREATS = [
  { value: 'HIGH', label: '高威胁', tone: 'danger' },
  { value: 'MEDIUM', label: '中威胁', tone: 'warn' },
  { value: 'LOW', label: '低威胁', tone: 'gray' }
]

export const QUOTE_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'PENDING_APPROVAL', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '已批准', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' },
  { value: 'CONVERTED', label: '已转合同', tone: 'info' }
]

export const CONTRACT_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'PENDING_SIGN', label: '待签署', tone: 'warn' },
  { value: 'SIGNED', label: '已签署', tone: 'ok' },
  { value: 'ACTIVE', label: '履约中', tone: 'info' },
  { value: 'CLOSED', label: '已关闭', tone: 'gray' }
]

export const INVOICE_STATUSES = [
  { value: 'ISSUED', label: '已开票', tone: 'info' },
  { value: 'PAID', label: '已收款', tone: 'ok' },
  { value: 'OVERDUE', label: '逾期未收', tone: 'danger' },
  { value: 'VOID', label: '已作废', tone: 'gray' }
]

export const PAYMENT_TERMS = [
  { value: 'NET_30', label: '月结 30 天' },
  { value: 'NET_60', label: '月结 60 天' },
  { value: 'NET_90', label: '月结 90 天' },
  { value: 'PREPAID', label: '预付全款' },
  { value: 'MILESTONE', label: '按里程碑分期' }
]

export const TAX_RATES = [0.13, 0.09, 0.06, 0.03]

// 订单状态与 openapi/crm.yaml Order.status 枚举一一对应
export const ORDER_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'CONFIRMED', label: '已确认', tone: 'warn' },
  { value: 'ALLOCATED', label: '已分配', tone: 'copper' },
  { value: 'SHIPPED', label: '已发货', tone: 'info' },
  { value: 'RECEIVED', label: '已签收', tone: 'ok' },
  { value: 'CLOSED', label: '已关闭', tone: 'ok' },
  { value: 'CANCELLED', label: '已取消', tone: 'gray' }
]

export const ORDER_PAYMENT_STATUSES = [
  { value: 'UNPAID', label: '未回款', tone: 'danger' },
  { value: 'PARTIALLY_PAID', label: '部分回款', tone: 'warn' },
  { value: 'PAID', label: '已回款', tone: 'ok' }
]

export const ORDER_SOURCES = [
  { value: 'MANUAL', label: '手工创建' },
  { value: 'QUOTE', label: '报价转入' },
  { value: 'CONTRACT', label: '合同转入' }
]

export const SHIPMENT_STATUSES = [
  { value: 'IN_TRANSIT', label: '运输中', tone: 'info' },
  { value: 'SIGNED', label: '已签收', tone: 'ok' }
]

export const RETURN_STATUSES = [
  { value: 'PENDING', label: '待处理', tone: 'warn' },
  { value: 'APPROVED', label: '已批准', tone: 'info' },
  { value: 'COMPLETED', label: '已完成', tone: 'ok' }
]

// 会员等级与租户等级配置（BRONZE/SILVER/GOLD/PLATINUM）一致
export const MEMBER_LEVELS = [
  { value: 'BRONZE', label: '青铜会员', tone: 'gray' },
  { value: 'SILVER', label: '白银会员', tone: 'info' },
  { value: 'GOLD', label: '黄金会员', tone: 'copper' },
  { value: 'PLATINUM', label: '铂金会员', tone: 'ok' }
]

export const MEMBER_STATUSES = [
  { value: 'ACTIVE', label: '活跃', tone: 'ok' },
  { value: 'INACTIVE', label: '沉默', tone: 'gray' }
]

export const POINT_TYPES = [
  { value: 'EARN', label: '获得', tone: 'ok' },
  { value: 'REDEEM', label: '抵扣', tone: 'warn' },
  { value: 'ADJUST', label: '调整', tone: 'info' },
  { value: 'EXPIRE', label: '过期', tone: 'gray' }
]

export const COUPON_TYPES = [
  { value: 'AMOUNT', label: '满减券', tone: 'info' },
  { value: 'DISCOUNT', label: '折扣券', tone: 'copper' }
]

export const COUPON_STATUSES = [
  { value: 'UNUSED', label: '未使用', tone: 'ok' },
  { value: 'USED', label: '已使用', tone: 'gray' },
  { value: 'EXPIRED', label: '已过期', tone: 'gray' }
]

export const CAMPAIGN_TYPES = [
  { value: 'PROMOTION', label: '促销转化' },
  { value: 'NEW_PRODUCT', label: '新品推广' },
  { value: 'LEAD_GEN', label: '拉新获客' },
  { value: 'RETENTION', label: '复购留存' }
]

export const CAMPAIGN_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'LAUNCHED', label: '进行中', tone: 'ok' },
  { value: 'COMPLETED', label: '已结束', tone: 'gray' },
  { value: 'CANCELLED', label: '已取消', tone: 'danger' }
]

export const CAMPAIGN_CHANNELS = [
  { value: 'WECHAT', label: '企业微信' },
  { value: 'SMS', label: '短信' },
  { value: 'EMAIL', label: '邮件' },
  { value: 'PHONE', label: '电话外呼' },
  { value: 'OFFLINE', label: '线下活动' }
]

export const CAMPAIGN_MEMBER_STATUSES = [
  { value: 'INVITED', label: '已邀请', tone: 'info' },
  { value: 'JOINED', label: '已加入', tone: 'warn' },
  { value: 'CONVERTED', label: '已转化', tone: 'ok' }
]

export const SEGMENT_STATUSES = [
  { value: 'ACTIVE', label: '启用中', tone: 'ok' },
  { value: 'INACTIVE', label: '已停用', tone: 'gray' }
]

// ---------------------------------------------------------------- 售后服务与工单
export const SERVICE_REQUEST_STATUSES = [
  { value: 'PENDING', label: '待受理', tone: 'warn' },
  { value: 'ASSIGNED', label: '已派单', tone: 'info' },
  { value: 'IN_PROGRESS', label: '处理中', tone: 'copper' },
  { value: 'RESOLVED', label: '已解决', tone: 'ok' },
  { value: 'CLOSED', label: '已关闭', tone: 'gray' },
  { value: 'CANCELLED', label: '已取消', tone: 'gray' }
]

export const SERVICE_PRIORITIES = [
  { value: 'P1', label: 'P1 · 紧急', tone: 'danger', responseMinutes: 30, resolveMinutes: 240 },
  { value: 'P2', label: 'P2 · 高', tone: 'warn', responseMinutes: 120, resolveMinutes: 480 },
  { value: 'P3', label: 'P3 · 普通', tone: 'info', responseMinutes: 240, resolveMinutes: 1440 },
  { value: 'P4', label: 'P4 · 低', tone: 'gray', responseMinutes: 480, resolveMinutes: 2880 }
]

export const SERVICE_ISSUE_TYPES = [
  { value: 'INCIDENT', label: '故障报修', tone: 'danger' },
  { value: 'CONSULT', label: '使用咨询', tone: 'info' },
  { value: 'INSTALL', label: '安装调试', tone: 'copper' },
  { value: 'MAINTENANCE', label: '例行保养', tone: 'ok' },
  { value: 'COMPLAINT', label: '服务投诉', tone: 'warn' }
]

// SLA 状态在列表与详情中统一呈现，升级提示由 sla.js 按剩余比例推导
export const SLA_STATUSES = [
  { value: 'ON_TRACK', label: 'SLA 正常', tone: 'ok' },
  { value: 'AT_RISK', label: 'SLA 即将超时', tone: 'warn' },
  { value: 'BREACHED', label: 'SLA 已超时', tone: 'danger' },
  { value: 'MET', label: 'SLA 已达标', tone: 'ok' },
  { value: 'PAUSED', label: 'SLA 暂停', tone: 'gray' }
]

export const SERVICE_RESOLUTION_TYPES = [
  { value: 'REMOTE', label: '远程处理' },
  { value: 'ONSITE', label: '现场处理' },
  { value: 'REPLACE', label: '备件更换' },
  { value: 'RETURN', label: '返厂维修' }
]

export const SERVICE_SOURCES = [
  { value: 'PORTAL', label: '渠道门户' },
  { value: 'PHONE', label: '电话受理' },
  { value: 'EMAIL', label: '邮件受理' },
  { value: 'ENGINEER', label: '工程师登记' }
]

export const SERVICE_CONTRACT_STATUSES = [
  { value: 'ACTIVE', label: '生效中', tone: 'ok' },
  { value: 'EXPIRING', label: '即将到期', tone: 'warn' },
  { value: 'EXPIRED', label: '已到期', tone: 'gray' },
  { value: 'DRAFT', label: '草稿', tone: 'gray' }
]

export const MAINTENANCE_STATUSES = [
  { value: 'PENDING', label: '待执行', tone: 'info' },
  { value: 'DONE', label: '已完成', tone: 'ok' },
  { value: 'OVERDUE', label: '已逾期', tone: 'danger' }
]

export const VISIT_RESULTS = [
  { value: 'RESOLVED', label: '已解决', tone: 'ok' },
  { value: 'PARTIAL', label: '部分解决', tone: 'warn' },
  { value: 'UNRESOLVED', label: '未解决', tone: 'danger' }
]

// ---------------------------------------------------------------- 渠道与经销
export const DEALER_LEVELS = [
  { value: 'STRATEGIC', label: '战略经销', tone: 'ok', rebateRate: 0.09 },
  { value: 'GOLD', label: '金牌经销', tone: 'copper', rebateRate: 0.07 },
  { value: 'SILVER', label: '银牌经销', tone: 'info', rebateRate: 0.05 },
  { value: 'BRONZE', label: '铜牌经销', tone: 'gray', rebateRate: 0.03 }
]

export const DEALER_STATUSES = [
  { value: 'PENDING', label: '待准入', tone: 'warn' },
  { value: 'ACTIVE', label: '合作中', tone: 'ok' },
  { value: 'SUSPENDED', label: '已暂停', tone: 'danger' },
  { value: 'REJECTED', label: '已驳回', tone: 'gray' }
]

export const ADMISSION_STAGES = [
  { value: 'SUBMITTED', label: '已提交', tone: 'info' },
  { value: 'REVIEWING', label: '审核中', tone: 'warn' },
  { value: 'APPROVED', label: '已通过', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' }
]

export const REBATE_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'PENDING', label: '待结算', tone: 'warn' },
  { value: 'SETTLED', label: '已结算', tone: 'ok' },
  { value: 'PAID', label: '已支付', tone: 'ok' }
]

export const REBATE_BASIS = [
  { value: 'SALES', label: '按销售额' },
  { value: 'PAYMENT', label: '按回款额' },
  { value: 'GROWTH', label: '按同比增长' }
]

export const CHANNEL_ORDER_STATUSES = [
  { value: 'SUBMITTED', label: '已提交', tone: 'warn' },
  { value: 'CONFIRMED', label: '已确认', tone: 'info' },
  { value: 'SHIPPED', label: '已发货', tone: 'copper' },
  { value: 'RECEIVED', label: '已签收', tone: 'ok' },
  { value: 'CLOSED', label: '已关闭', tone: 'gray' },
  { value: 'CANCELLED', label: '已取消', tone: 'gray' }
]

export const INVENTORY_REPORT_STATUSES = [
  { value: 'SUBMITTED', label: '已上报', tone: 'info' },
  { value: 'CONFIRMED', label: '已确认', tone: 'ok' },
  { value: 'LATE', label: '逾期上报', tone: 'danger' }
]

export const CHANNEL_PORTAL_ROLES = [
  { value: 'ADMIN', label: '经销商管理员' },
  { value: 'SALES', label: '渠道销售' },
  { value: 'SERVICE', label: '售后服务' }
]

export function metaOf(list, value) {
  return list.find(item => item.value === value) || { label: value || '—', tone: 'gray' }
}

// 演示视角：仅 mock 模式下可切换，真实模式完全由登录态权限点决定
export const PERSONAS = [
  {
    key: 'director',
    label: '客户总监',
    description: '客户、线索、商机、报价与合同全量权限，可审批报价与签署合同',
    permissions: Object.values(CRM_PERMISSIONS)
  },
  {
    key: 'sales',
    label: '销售代表',
    description: '维护客户与线索、推进商机、创建报价与订单；可查看会员与活动，不可审批报价、不可签署合同',
    permissions: [
      CRM_PERMISSIONS.ACCOUNT_READ,
      CRM_PERMISSIONS.ACCOUNT_WRITE,
      CRM_PERMISSIONS.LEAD_READ,
      CRM_PERMISSIONS.LEAD_WRITE,
      CRM_PERMISSIONS.LEAD_CONVERT,
      CRM_PERMISSIONS.OPPORTUNITY_READ,
      CRM_PERMISSIONS.OPPORTUNITY_WRITE,
      CRM_PERMISSIONS.OPPORTUNITY_CLOSE,
      CRM_PERMISSIONS.QUOTE_READ,
      CRM_PERMISSIONS.QUOTE_WRITE,
      CRM_PERMISSIONS.CONTRACT_READ,
      CRM_PERMISSIONS.ORDER_READ,
      CRM_PERMISSIONS.ORDER_WRITE,
      CRM_PERMISSIONS.MEMBER_READ,
      CRM_PERMISSIONS.CAMPAIGN_READ,
      CRM_PERMISSIONS.SERVICE_READ,
      CRM_PERMISSIONS.SERVICE_WRITE,
      CRM_PERMISSIONS.CHANNEL_READ
    ]
  },
  {
    key: 'salesops',
    label: '销售运营',
    description: '查看客户与线索、审批报价、维护合同与订单履约、会员积分及营销活动，可派单与回访、审批经销商准入与返利结算',
    permissions: [
      CRM_PERMISSIONS.ACCOUNT_READ,
      CRM_PERMISSIONS.LEAD_READ,
      CRM_PERMISSIONS.OPPORTUNITY_READ,
      CRM_PERMISSIONS.OPPORTUNITY_CLOSE,
      CRM_PERMISSIONS.QUOTE_READ,
      CRM_PERMISSIONS.QUOTE_APPROVE,
      CRM_PERMISSIONS.CONTRACT_READ,
      CRM_PERMISSIONS.CONTRACT_WRITE,
      CRM_PERMISSIONS.CONTRACT_SIGN,
      CRM_PERMISSIONS.ORDER_READ,
      CRM_PERMISSIONS.ORDER_WRITE,
      CRM_PERMISSIONS.MEMBER_READ,
      CRM_PERMISSIONS.MEMBER_WRITE,
      CRM_PERMISSIONS.CAMPAIGN_READ,
      CRM_PERMISSIONS.CAMPAIGN_WRITE,
      CRM_PERMISSIONS.SERVICE_READ,
      CRM_PERMISSIONS.SERVICE_WRITE,
      CRM_PERMISSIONS.SERVICE_DISPATCH,
      CRM_PERMISSIONS.SERVICE_CLOSE,
      CRM_PERMISSIONS.CHANNEL_READ,
      CRM_PERMISSIONS.CHANNEL_WRITE,
      CRM_PERMISSIONS.CHANNEL_APPROVE,
      CRM_PERMISSIONS.CHANNEL_SETTLE
    ]
  },
  {
    key: 'viewer',
    label: '只读查看',
    description: '仅可浏览客户、线索、商机、报价、合同、订单、会员营销、服务工单与渠道数据，所有写操作隐藏或禁用',
    permissions: [
      CRM_PERMISSIONS.ACCOUNT_READ,
      CRM_PERMISSIONS.LEAD_READ,
      CRM_PERMISSIONS.OPPORTUNITY_READ,
      CRM_PERMISSIONS.QUOTE_READ,
      CRM_PERMISSIONS.CONTRACT_READ,
      CRM_PERMISSIONS.ORDER_READ,
      CRM_PERMISSIONS.MEMBER_READ,
      CRM_PERMISSIONS.CAMPAIGN_READ,
      CRM_PERMISSIONS.SERVICE_READ,
      CRM_PERMISSIONS.CHANNEL_READ
    ]
  }
]

export const DEFAULT_PAGE_SIZE = 10
export const PAGE_SIZES = [10, 20, 50]
