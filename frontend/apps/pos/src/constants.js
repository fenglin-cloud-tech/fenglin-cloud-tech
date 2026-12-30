// 丰麟云零售 POS · 权限、导航与契约枚举字典
// 权限点与 ecosystem/contracts/openapi/crm-retail.yaml 的 x-permission 完全一致，
// 前端仅做入口隐藏与按钮禁用，最终以后端 @RequirePermission 判定为准。

export const POS_PERMISSIONS = {
  RETAIL_READ: 'crm:retail:read',
  RETAIL_WRITE: 'crm:retail:write',
  POS_READ: 'crm:pos:read',
  POS_WRITE: 'crm:pos:write',
  POS_CHECKOUT: 'crm:pos:checkout',
  POS_REFUND: 'crm:pos:refund',
  POS_SHIFT: 'crm:pos:shift',
  POS_DAYCLOSE: 'crm:pos:dayclose',
  PROMO_READ: 'crm:promo:read',
  PROMO_WRITE: 'crm:promo:write',
  OMNI_READ: 'crm:omni:read',
  OMNI_WRITE: 'crm:omni:write',
  OMNI_SPLIT: 'crm:omni:split',
  OMNI_FULFILL: 'crm:omni:fulfill',
  INVENTORY_READ: 'crm:inventory:read',
  INVENTORY_WRITE: 'crm:inventory:write',
  INVENTORY_RECONCILE: 'crm:inventory:reconcile'
}

export const PERMISSION_LABELS = {
  'crm:retail:read': '查看门店、收银台与班次',
  'crm:retail:write': '维护门店、收银台与开班',
  'crm:pos:read': '查看 POS 订单与收银数据',
  'crm:pos:write': '扫码开单与离线补传',
  'crm:pos:checkout': '聚合支付收款',
  'crm:pos:refund': '退货冲正',
  'crm:pos:shift': '交班与现金清点',
  'crm:pos:dayclose': '门店日结',
  'crm:promo:read': '查看促销活动与价格试算',
  'crm:promo:write': '创建与发布促销活动',
  'crm:omni:read': '查看全渠道订单与渠道',
  'crm:omni:write': '接入与路由全渠道订单',
  'crm:omni:split': '多门店拆单',
  'crm:omni:fulfill': '履约发货与自提核销',
  'crm:inventory:read': '查看门店库存与对账单',
  'crm:inventory:write': '调整门店库存',
  'crm:inventory:reconcile': '渠道库存对账与确认'
}

export const MODULES = [
  {
    key: 'cashier',
    label: '收银台',
    icon: '收',
    permission: POS_PERMISSIONS.POS_READ,
    kicker: 'POS TERMINAL',
    desc: '门店与收银台切换、开班交班、扫码开单、促销试算、聚合支付与日结，覆盖门店现场全流程。',
    tabs: [
      { key: 'workstation', label: '收银工作台', permission: POS_PERMISSIONS.POS_READ },
      { key: 'stores', label: '门店与班次', permission: POS_PERMISSIONS.RETAIL_READ },
      { key: 'orders', label: '订单与退货', permission: POS_PERMISSIONS.POS_READ }
    ]
  },
  {
    key: 'promo',
    label: '促销与分摊',
    icon: '促',
    permission: POS_PERMISSIONS.PROMO_READ,
    kicker: 'PROMOTION & ALLOCATION',
    desc: '满减、折扣与门槛促销的优先级与叠加控制，按行金额比例分摊优惠并吸收尾差，支持价格试算复核。',
    tabs: [
      { key: 'promotions', label: '促销活动', permission: POS_PERMISSIONS.PROMO_READ },
      { key: 'pricing', label: '价格试算', permission: POS_PERMISSIONS.PROMO_READ }
    ]
  },
  {
    key: 'omni',
    label: '全渠道履约',
    icon: '渠',
    permission: POS_PERMISSIONS.OMNI_READ,
    kicker: 'OMNI FULFILLMENT',
    desc: '第三方渠道订单接入、门店路由锁库、多门店拆单、发货与自提备货核销，订单级幂等可追溯。',
    tabs: [
      { key: 'orders', label: '全渠道订单', permission: POS_PERMISSIONS.OMNI_READ },
      { key: 'channels', label: '渠道管理', permission: POS_PERMISSIONS.OMNI_READ }
    ]
  },
  {
    key: 'stock',
    label: '门店库存',
    icon: '库',
    permission: POS_PERMISSIONS.INVENTORY_READ,
    kicker: 'STORE INVENTORY',
    desc: '门店 SKU 在手、预留与可用量管理，渠道库存对账单生成、差异核算与确认回写，防止超卖。',
    tabs: [
      { key: 'stocks', label: '门店库存', permission: POS_PERMISSIONS.INVENTORY_READ },
      { key: 'recons', label: '渠道对账', permission: POS_PERMISSIONS.INVENTORY_READ }
    ]
  }
]

export const MODULE_MAP = MODULES.reduce((result, item) => {
  result[item.key] = item
  return result
}, {})

// 套件单元（CRM-V01）深链统一使用 tab=pos 指向收银台，映射到模块键 cashier
export const TAB_ALIASES = { pos: 'cashier' }

export function normalizeTabKey(key = '') {
  const value = String(key || '').trim()
  return TAB_ALIASES[value] || value
}

export const STORE_STATUSES = [
  { value: 'ACTIVE', label: '营业中', tone: 'ok' },
  { value: 'INACTIVE', label: '已停业', tone: 'gray' }
]

export const REGISTER_STATUSES = [
  { value: 'ACTIVE', label: '启用', tone: 'ok' },
  { value: 'INACTIVE', label: '停用', tone: 'gray' }
]

export const SHIFT_STATUSES = [
  { value: 'OPEN', label: '当班中', tone: 'ok' },
  { value: 'CLOSED', label: '已交班', tone: 'gray' }
]

export const POS_ORDER_STATUSES = [
  { value: 'PENDING_PAYMENT', label: '待支付', tone: 'warn' },
  { value: 'PAID', label: '已支付', tone: 'ok' },
  { value: 'PARTIALLY_REFUNDED', label: '部分退货', tone: 'info' },
  { value: 'REFUNDED', label: '已全额退货', tone: 'gray' },
  { value: 'CANCELLED', label: '已取消', tone: 'danger' }
]

export const SALES_CHANNELS = [
  { value: 'STORE', label: '门店购', tone: 'info' },
  { value: 'PICKUP', label: '门店自提', tone: 'copper' },
  { value: 'OMNI', label: '全渠道', tone: 'warn' }
]

export const PAYMENT_METHODS = [
  { value: 'CASH', label: '现金', tone: 'ok' },
  { value: 'WECHAT', label: '微信支付', tone: 'ok' },
  { value: 'ALIPAY', label: '支付宝', tone: 'info' },
  { value: 'BANK_CARD', label: '银行卡', tone: 'info' },
  { value: 'STORED_VALUE', label: '储值卡', tone: 'copper' },
  { value: 'OTHER', label: '其他', tone: 'gray' }
]

export const PAYMENT_STATUSES = [
  { value: 'SUCCESS', label: '支付成功', tone: 'ok' },
  { value: 'PARTIALLY_REFUNDED', label: '部分退款', tone: 'warn' },
  { value: 'REFUNDED', label: '已退款', tone: 'gray' }
]

export const PROMO_TYPES = [
  { value: 'FULL_REDUCTION', label: '满减', tone: 'copper' },
  { value: 'PERCENT_DISCOUNT', label: '折扣', tone: 'info' },
  { value: 'THRESHOLD_DISCOUNT', label: '门槛优惠', tone: 'warn' }
]

export const PROMO_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'ACTIVE', label: '进行中', tone: 'ok' },
  { value: 'EXPIRED', label: '已结束', tone: 'gray' },
  { value: 'CANCELLED', label: '已取消', tone: 'danger' }
]

export const OMNI_ORDER_STATUSES = [
  { value: 'ACCEPTED', label: '已接单', tone: 'warn' },
  { value: 'ROUTED', label: '已路由', tone: 'info' },
  { value: 'SPLIT', label: '已拆单', tone: 'copper' },
  { value: 'FULFILLING', label: '履约中', tone: 'warn' },
  { value: 'FULFILLED', label: '已完成', tone: 'ok' },
  { value: 'CANCELLED', label: '已取消', tone: 'gray' }
]

export const OMNI_CHANNEL_TYPES = [
  { value: 'ONLINE', label: '线上商城', tone: 'info' },
  { value: 'STORE', label: '门店渠道', tone: 'copper' },
  { value: 'PICKUP', label: '自提渠道', tone: 'warn' },
  { value: 'DELIVERY', label: '即时配送', tone: 'ok' },
  { value: 'THIRD_PARTY', label: '第三方平台', tone: 'gray' }
]

export const FULFILLMENT_TYPES = [
  { value: 'SHIP', label: '发货', tone: 'info' },
  { value: 'PICKUP', label: '自提', tone: 'copper' },
  { value: 'DELIVERY', label: '配送', tone: 'ok' }
]

export const FULFILLMENT_STATUSES = [
  { value: 'RESERVED', label: '已锁库', tone: 'warn' },
  { value: 'SHIPPED', label: '已发货', tone: 'info' },
  { value: 'READY', label: '备货完成', tone: 'copper' },
  { value: 'PICKED_UP', label: '已自提', tone: 'ok' },
  { value: 'FULFILLED', label: '已履约', tone: 'ok' },
  { value: 'CANCELLED', label: '已取消', tone: 'gray' }
]

export const RECON_STATUSES = [
  { value: 'DRAFT', label: '待确认', tone: 'warn' },
  { value: 'CONFIRMED', label: '已确认', tone: 'ok' }
]

export const PICKUP_STATUSES = [
  { value: 'PENDING', label: '待核销', tone: 'warn' },
  { value: 'VERIFIED', label: '已核销', tone: 'ok' }
]

export function metaOf(list, value) {
  return list.find(item => item.value === value) || { label: value || '—', tone: 'gray' }
}

// 演示视角：仅 mock 模式下可切换，真实模式完全由登录态权限点决定
export const PERSONAS = [
  {
    key: 'manager',
    label: '店长',
    description: '门店全量权限：门店与收银台、开班交班、收款退款、日结、促销与全渠道履约、库存对账',
    permissions: Object.values(POS_PERMISSIONS)
  },
  {
    key: 'cashier',
    label: '收银员',
    description: '当班收银：扫码开单、聚合支付、退货、开班交班；可查看促销与库存，不可维护门店与日结',
    permissions: [
      POS_PERMISSIONS.RETAIL_READ,
      POS_PERMISSIONS.POS_READ,
      POS_PERMISSIONS.POS_WRITE,
      POS_PERMISSIONS.POS_CHECKOUT,
      POS_PERMISSIONS.POS_REFUND,
      POS_PERMISSIONS.POS_SHIFT,
      POS_PERMISSIONS.PROMO_READ,
      POS_PERMISSIONS.OMNI_READ,
      POS_PERMISSIONS.INVENTORY_READ
    ]
  },
  {
    key: 'omniops',
    label: '全渠道运营',
    description: '渠道订单接入、门店路由与拆单、履约发货与自提核销、促销维护与渠道库存对账',
    permissions: [
      POS_PERMISSIONS.RETAIL_READ,
      POS_PERMISSIONS.POS_READ,
      POS_PERMISSIONS.PROMO_READ,
      POS_PERMISSIONS.PROMO_WRITE,
      POS_PERMISSIONS.OMNI_READ,
      POS_PERMISSIONS.OMNI_WRITE,
      POS_PERMISSIONS.OMNI_SPLIT,
      POS_PERMISSIONS.OMNI_FULFILL,
      POS_PERMISSIONS.INVENTORY_READ,
      POS_PERMISSIONS.INVENTORY_WRITE,
      POS_PERMISSIONS.INVENTORY_RECONCILE
    ]
  },
  {
    key: 'viewer',
    label: '只读查看',
    description: '仅浏览收银订单、促销、全渠道与库存数据，所有写操作隐藏或禁用',
    permissions: [
      POS_PERMISSIONS.RETAIL_READ,
      POS_PERMISSIONS.POS_READ,
      POS_PERMISSIONS.PROMO_READ,
      POS_PERMISSIONS.OMNI_READ,
      POS_PERMISSIONS.INVENTORY_READ
    ]
  }
]

export const DEFAULT_PAGE_SIZE = 10
export const PAGE_SIZES = [10, 20, 50]
