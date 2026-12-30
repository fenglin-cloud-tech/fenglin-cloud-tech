// 订阅生命周期：状态机与动作可用性严格对齐设计文档 02 §4.1/§4.3
export const SUBSCRIPTION_FLOW = [
  {
    status: 'TRIAL',
    label: 'TRIAL 试用',
    summary: '14 天试用，继承所选套餐权益与席位；不生成账单',
    access: '可登录、可写入、不可开通新单元'
  },
  {
    status: 'ACTIVE',
    label: 'ACTIVE 生效',
    summary: '正常服务，生成账单；可续费、变更与加购',
    access: '可登录、可写入、可开通新单元'
  },
  {
    status: 'PAST_DUE',
    label: 'PAST_DUE 逾期',
    summary: '续费失败进入 7 天宽限，催缴；不可开通新单元',
    access: '可登录（提示）、可写入、不可开通新单元'
  },
  {
    status: 'SUSPENDED',
    label: 'SUSPENDED 停用',
    summary: '欠费/违规停用，仅管理员可登录；30 天后转 EXPIRED',
    access: '仅管理员登录、业务只读'
  },
  {
    status: 'CANCELLED',
    label: 'CANCELLED 取消',
    summary: '不续费，服务保留至账期结束，到期转 EXPIRED',
    access: '到期前可登录、可写入'
  },
  {
    status: 'EXPIRED',
    label: 'EXPIRED 过期',
    summary: '服务终止，数据保留 90 天',
    access: '不可登录、不可写入'
  }
]

const ACTION_MATRIX = {
  activate: ['TRIAL'],
  change: ['TRIAL', 'ACTIVE'],
  seats: ['TRIAL', 'ACTIVE'],
  addItem: ['ACTIVE'],
  removeItem: ['ACTIVE'],
  renew: ['ACTIVE', 'PAST_DUE'],
  suspend: ['TRIAL', 'ACTIVE', 'PAST_DUE'],
  resume: ['SUSPENDED'],
  cancel: ['TRIAL', 'ACTIVE', 'PAST_DUE']
}

export function subscriptionActions(status) {
  const normalized = status || ''
  return Object.fromEntries(
    Object.entries(ACTION_MATRIX).map(([action, statuses]) => [action, statuses.includes(normalized)])
  )
}

const EDITION_RANK = { BASIC: 1, PRO: 2, ULTIMATE: 3, INTERNAL: 4 }

export function planRank(edition) {
  return EDITION_RANK[edition] || 0
}

export function isDowngrade(fromEdition, toEdition) {
  const from = planRank(fromEdition)
  const to = planRank(toEdition)
  return from > 0 && to > 0 && to < from
}

/**
 * 设计文档 02 §4.3：升级立即生效；降级写入 PENDING 变更，下期开始生效。
 * 目标套餐版本缺失时按当前版本处理。
 */
export function resolveChangeMode({ fromEdition, toEdition, requestedMode = 'IMMEDIATE' }) {
  const downgraded = isDowngrade(fromEdition, toEdition)
  return {
    downgraded,
    effectiveMode: downgraded ? 'NEXT_PERIOD' : requestedMode
  }
}

export const PROVISIONING_STEPS = [
  'CREATE_TENANT',
  'BILLING_SUBSCRIBE',
  'INSTALL_SUITES',
  'MATERIALIZE_APPS',
  'BOOTSTRAP_ADMIN',
  'BOOTSTRAP_MASTER_DATA',
  'COMPUTE_ENTITLEMENT'
]
