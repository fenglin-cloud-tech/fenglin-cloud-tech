// 权限与控制视图：按 crm:account:* / crm:lead:* / crm:opportunity:* / crm:quote:* / crm:contract:* 收缩入口与动作
// 支持三种授权写法：精确权限点、域通配（crm:quote:*）、全局通配（crm:* / *）
import { CRM_PERMISSIONS, MODULES, PERSONAS } from './constants'

export { CRM_PERMISSIONS }

/** 演示视角解析：未知 key 回落到客户总监，保证 mock 始终有可操作角色 */
export function findPersona(key) {
  return PERSONAS.find(item => item.key === key) || PERSONAS[0]
}

/** 真实登录态反查最接近的演示视角，仅用于展示说明，不参与鉴权 */
export function personaByPermissions(permissions = []) {
  const values = new Set(permissions)
  let best = PERSONAS[PERSONAS.length - 1]
  let bestScore = -1
  PERSONAS.forEach(persona => {
    const score = persona.permissions.filter(item => values.has(item)).length
    if (score > bestScore) {
      best = persona
      bestScore = score
    }
  })
  return best
}

/**
 * 权限集合：
 * - has(permission)：精确命中，或命中域通配 crm:<domain>:*，或命中 crm:* / *
 * - hasDomain(domain)：该域存在任意读权限入口
 */
export function createPermissionSet(permissions = []) {
  const values = Array.isArray(permissions) ? permissions.filter(Boolean) : []
  const set = new Set(values)
  const wildcards = new Set(
    values.filter(item => item === '*' || item.endsWith(':*')).map(item => item.replace(/\*$/, ''))
  )

  function has(permission) {
    if (!permission) {
      return false
    }
    if (set.has(permission)) {
      return true
    }
    const parts = String(permission).split(':')
    // crm:quote:read → 依次回退 crm:quote: / crm: / 全量通配
    for (let index = parts.length - 1; index > 0; index -= 1) {
      if (wildcards.has(`${parts.slice(0, index).join(':')}:`)) {
        return true
      }
    }
    return wildcards.has('')
  }

  return {
    values: [...set],
    has,
    any: () => values.some(item => String(item).startsWith('crm:') || item === '*'),
    readCount: () => MODULES.filter(module => has(module.permission)).length
  }
}

/** denied：无任何 crm:* 权限；其余按模块读权限组合派生 */
export function resolveViewMode(permissions = []) {
  const can = createPermissionSet(permissions)
  if (!can.any()) {
    return 'denied'
  }
  const writes = can.values.some(item => /:(write|convert|close|approve|sign)$/.test(item) || item.endsWith(':*') || item === '*')
  if (can.readCount() === MODULES.length && writes) {
    return 'full'
  }
  if (writes) {
    return 'operator'
  }
  return 'readonly'
}

/**
 * 通用动作可用性：
 * - 缺少权限点：visible=false（入口不渲染，配合权限说明条告知原因）
 * - 状态不满足：visible=true, allowed=false（按钮禁用并展示原因）
 */
export function actionState({
  can,
  permission,
  allowed = true,
  missingReason = '',
  denyReason = ''
} = {}) {
  const granted = typeof can === 'function' ? can(permission) : true
  if (!granted) {
    return { visible: false, allowed: false, reason: missingReason || `缺少权限 ${permission}` }
  }
  if (!allowed) {
    return { visible: true, allowed: false, reason: denyReason }
  }
  return { visible: true, allowed: true, reason: '' }
}

function hasOf(permissionSet, can) {
  return permission => (permissionSet ? permissionSet.has(permission) : Boolean(can?.(permission)))
}

/** 客户动作：新建/编辑档案、维护联系人、维护标签、记录活动 */
export function accountActionStates(account, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = account?.status || 'ACTIVE'
  return {
    create: actionState({
      can: has,
      permission: CRM_PERMISSIONS.ACCOUNT_WRITE,
      missingReason: '缺少客户维护权限 crm:account:write'
    }),
    edit: actionState({
      can: has,
      permission: CRM_PERMISSIONS.ACCOUNT_WRITE,
      allowed: status !== 'CHURNED',
      missingReason: '缺少客户维护权限 crm:account:write',
      denyReason: '已流失客户需先恢复合作状态才能编辑'
    }),
    contact: actionState({
      can: has,
      permission: CRM_PERMISSIONS.ACCOUNT_WRITE,
      allowed: status !== 'CHURNED',
      missingReason: '缺少客户维护权限 crm:account:write',
      denyReason: '已流失客户不可新增联系人'
    }),
    activity: actionState({
      can: has,
      permission: CRM_PERMISSIONS.ACCOUNT_WRITE,
      missingReason: '缺少客户维护权限 crm:account:write'
    })
  }
}

/** 线索动作：新建/编辑、转客户、失效 */
export function leadActionStates(lead, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = lead?.status || 'NEW'
  return {
    create: actionState({
      can: has,
      permission: CRM_PERMISSIONS.LEAD_WRITE,
      missingReason: '缺少线索维护权限 crm:lead:write'
    }),
    edit: actionState({
      can: has,
      permission: CRM_PERMISSIONS.LEAD_WRITE,
      allowed: !['CONVERTED', 'LOST'].includes(status),
      missingReason: '缺少线索维护权限 crm:lead:write',
      denyReason: '已转客户或已失效的线索不可编辑'
    }),
    convert: actionState({
      can: has,
      permission: CRM_PERMISSIONS.LEAD_CONVERT,
      allowed: ['NEW', 'CONTACTED', 'QUALIFIED'].includes(status),
      missingReason: '缺少线索转客户权限 crm:lead:convert',
      denyReason: '仅新线索、已联系或已确认的线索可转为客户'
    }),
    close: actionState({
      can: has,
      permission: CRM_PERMISSIONS.LEAD_WRITE,
      allowed: ['NEW', 'CONTACTED', 'QUALIFIED'].includes(status),
      missingReason: '缺少线索维护权限 crm:lead:write',
      denyReason: '当前线索状态不可标记失效'
    })
  }
}

/** 商机动作：新建/推进阶段、赢单/输单、维护竞争对手 */
export function opportunityActionStates(opportunity, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const stage = opportunity?.stage || 'QUALIFY'
  const open = !['WON', 'LOST'].includes(stage)
  return {
    create: actionState({
      can: has,
      permission: CRM_PERMISSIONS.OPPORTUNITY_WRITE,
      missingReason: '缺少商机维护权限 crm:opportunity:write'
    }),
    advance: actionState({
      can: has,
      permission: CRM_PERMISSIONS.OPPORTUNITY_WRITE,
      allowed: open,
      missingReason: '缺少商机维护权限 crm:opportunity:write',
      denyReason: '已结束的商机不可再推进阶段'
    }),
    close: actionState({
      can: has,
      permission: CRM_PERMISSIONS.OPPORTUNITY_CLOSE,
      allowed: open,
      missingReason: '缺少赢输判定权限 crm:opportunity:close',
      denyReason: '该商机已完成赢单/输单判定'
    }),
    competitor: actionState({
      can: has,
      permission: CRM_PERMISSIONS.OPPORTUNITY_WRITE,
      allowed: open,
      missingReason: '缺少商机维护权限 crm:opportunity:write',
      denyReason: '已结束的商机不可维护竞争对手'
    })
  }
}

/** 报价动作：新建、新版本、提交审批、审批、转合同 */
export function quoteActionStates(quote, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = quote?.status || 'DRAFT'
  return {
    create: actionState({
      can: has,
      permission: CRM_PERMISSIONS.QUOTE_WRITE,
      missingReason: '缺少报价维护权限 crm:quote:write'
    }),
    newVersion: actionState({
      can: has,
      permission: CRM_PERMISSIONS.QUOTE_WRITE,
      allowed: ['DRAFT', 'APPROVED', 'REJECTED'].includes(status),
      missingReason: '缺少报价维护权限 crm:quote:write',
      denyReason: '待审批或已转合同的报价不可新建版本'
    }),
    submit: actionState({
      can: has,
      permission: CRM_PERMISSIONS.QUOTE_WRITE,
      allowed: status === 'DRAFT',
      missingReason: '缺少报价维护权限 crm:quote:write',
      denyReason: '仅草稿报价可提交审批'
    }),
    approve: actionState({
      can: has,
      permission: CRM_PERMISSIONS.QUOTE_APPROVE,
      allowed: status === 'PENDING_APPROVAL',
      missingReason: '缺少报价审批权限 crm:quote:approve',
      denyReason: '仅待审批报价可执行审批'
    }),
    convert: actionState({
      can: has,
      permission: CRM_PERMISSIONS.QUOTE_WRITE,
      allowed: status === 'APPROVED',
      missingReason: '缺少报价维护权限 crm:quote:write',
      denyReason: '仅已批准的报价可转销售合同'
    })
  }
}

/** 合同动作：新建、提交签署、签署、关闭 */
export function contractActionStates(contract, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = contract?.status || 'DRAFT'
  return {
    create: actionState({
      can: has,
      permission: CRM_PERMISSIONS.CONTRACT_WRITE,
      missingReason: '缺少合同维护权限 crm:contract:write'
    }),
    submit: actionState({
      can: has,
      permission: CRM_PERMISSIONS.CONTRACT_WRITE,
      allowed: status === 'DRAFT',
      missingReason: '缺少合同维护权限 crm:contract:write',
      denyReason: '仅草稿合同可提交签署'
    }),
    sign: actionState({
      can: has,
      permission: CRM_PERMISSIONS.CONTRACT_SIGN,
      allowed: status === 'PENDING_SIGN',
      missingReason: '缺少合同签署权限 crm:contract:sign',
      denyReason: '仅待签署合同可办理签署'
    }),
    close: actionState({
      can: has,
      permission: CRM_PERMISSIONS.CONTRACT_WRITE,
      allowed: ['SIGNED', 'ACTIVE'].includes(status),
      missingReason: '缺少合同维护权限 crm:contract:write',
      denyReason: '仅已签署或履约中的合同可关闭'
    })
  }
}

/** 订单动作：新建/转入、确认、分配、发货、签收、退货、回款、发票关联 */
export function orderActionStates(order, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = order?.status || ''
  return {
    create: actionState({
      can: has,
      permission: CRM_PERMISSIONS.ORDER_WRITE,
      missingReason: '缺少订单维护权限 crm:order:write'
    }),
    convert: actionState({
      can: has,
      permission: CRM_PERMISSIONS.ORDER_WRITE,
      missingReason: '缺少订单维护权限 crm:order:write'
    }),
    confirm: actionState({
      can: has,
      permission: CRM_PERMISSIONS.ORDER_CONFIRM,
      allowed: status === 'DRAFT',
      missingReason: '缺少订单确认权限 crm:order:confirm',
      denyReason: '仅草稿订单可执行确认'
    }),
    allocate: actionState({
      can: has,
      permission: CRM_PERMISSIONS.ORDER_WRITE,
      allowed: status === 'CONFIRMED',
      missingReason: '缺少订单维护权限 crm:order:write',
      denyReason: '仅已确认订单可分配库存'
    }),
    ship: actionState({
      can: has,
      permission: CRM_PERMISSIONS.ORDER_SHIP,
      allowed: status === 'ALLOCATED',
      missingReason: '缺少订单发货权限 crm:order:ship',
      denyReason: '仅已分配订单可执行发货'
    }),
    receive: actionState({
      can: has,
      permission: CRM_PERMISSIONS.ORDER_SHIP,
      allowed: status === 'SHIPPED',
      missingReason: '缺少订单发货权限 crm:order:ship',
      denyReason: '仅已发货订单可办理签收'
    }),
    return: actionState({
      can: has,
      permission: CRM_PERMISSIONS.ORDER_SHIP,
      allowed: ['RECEIVED', 'CLOSED'].includes(status),
      missingReason: '缺少订单发货权限 crm:order:ship',
      denyReason: '仅已签收或已关闭订单可发起退货'
    }),
    payment: actionState({
      can: has,
      permission: CRM_PERMISSIONS.ORDER_WRITE,
      allowed: !['DRAFT', 'CANCELLED'].includes(status),
      missingReason: '缺少订单维护权限 crm:order:write',
      denyReason: '草稿或已取消订单不可登记回款'
    }),
    invoice: actionState({
      can: has,
      permission: CRM_PERMISSIONS.ORDER_WRITE,
      allowed: !['DRAFT', 'CANCELLED'].includes(status),
      missingReason: '缺少订单维护权限 crm:order:write',
      denyReason: '草稿或已取消订单不可关联发票'
    }),
    close: actionState({
      can: has,
      permission: CRM_PERMISSIONS.ORDER_WRITE,
      allowed: status === 'RECEIVED',
      missingReason: '缺少订单维护权限 crm:order:write',
      denyReason: '仅已签收订单可关闭'
    })
  }
}

/** 会员动作：新建/编辑、积分调整 */
export function memberActionStates(member, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  return {
    create: actionState({
      can: has,
      permission: CRM_PERMISSIONS.MEMBER_WRITE,
      missingReason: '缺少会员维护权限 crm:member:write'
    }),
    edit: actionState({
      can: has,
      permission: CRM_PERMISSIONS.MEMBER_WRITE,
      missingReason: '缺少会员维护权限 crm:member:write'
    }),
    points: actionState({
      can: has,
      permission: CRM_PERMISSIONS.MEMBER_WRITE,
      allowed: (member?.status || 'ACTIVE') !== 'INACTIVE',
      missingReason: '缺少会员维护权限 crm:member:write',
      denyReason: '已停用会员不可调整积分'
    }),
    level: actionState({
      can: has,
      permission: CRM_PERMISSIONS.MEMBER_WRITE,
      missingReason: '缺少会员维护权限 crm:member:write'
    })
  }
}

/** 营销动作：优惠券、活动、客群 */
export function marketingActionStates({ permissionSet } = {}) {
  const has = hasOf(permissionSet)
  return {
    coupon: actionState({
      can: has,
      permission: CRM_PERMISSIONS.CAMPAIGN_WRITE,
      missingReason: '缺少营销维护权限 crm:campaign:write'
    }),
    campaign: actionState({
      can: has,
      permission: CRM_PERMISSIONS.CAMPAIGN_WRITE,
      missingReason: '缺少营销维护权限 crm:campaign:write'
    }),
    segment: actionState({
      can: has,
      permission: CRM_PERMISSIONS.CAMPAIGN_WRITE,
      missingReason: '缺少营销维护权限 crm:campaign:write'
    })
  }
}

/** 售后动作：受理、派单、开工、解决、升级、备件、回访、关闭 */
export function serviceActionStates(request, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = request?.status || 'PENDING'
  const active = !['CLOSED', 'CANCELLED', 'RESOLVED'].includes(status)
  const assigned = Boolean(request?.engineerId)
  return {
    create: actionState({
      can: has,
      permission: CRM_PERMISSIONS.SERVICE_WRITE,
      missingReason: '缺少服务受理权限 crm:service:write'
    }),
    dispatch: actionState({
      can: has,
      permission: CRM_PERMISSIONS.SERVICE_DISPATCH,
      allowed: ['PENDING', 'ASSIGNED', 'IN_PROGRESS'].includes(status),
      missingReason: '缺少服务派单权限 crm:service:dispatch',
      denyReason: '已解决或已关闭的工单不可再派单'
    }),
    start: actionState({
      can: has,
      permission: CRM_PERMISSIONS.SERVICE_WRITE,
      allowed: status === 'ASSIGNED' && assigned,
      missingReason: '缺少服务处理权限 crm:service:write',
      denyReason: '仅已派单且已指派工程师的工单可开始处理'
    }),
    resolve: actionState({
      can: has,
      permission: CRM_PERMISSIONS.SERVICE_WRITE,
      allowed: status === 'IN_PROGRESS',
      missingReason: '缺少服务处理权限 crm:service:write',
      denyReason: '仅处理中的工单可登记解决方案'
    }),
    escalate: actionState({
      can: has,
      permission: CRM_PERMISSIONS.SERVICE_DISPATCH,
      allowed: active,
      missingReason: '缺少服务派单权限 crm:service:dispatch',
      denyReason: '已结束的工单无需升级'
    }),
    part: actionState({
      can: has,
      permission: CRM_PERMISSIONS.SERVICE_WRITE,
      allowed: ['ASSIGNED', 'IN_PROGRESS'].includes(status),
      missingReason: '缺少服务处理权限 crm:service:write',
      denyReason: '仅已派单或处理中的工单可领用备件'
    }),
    followUp: actionState({
      can: has,
      permission: CRM_PERMISSIONS.SERVICE_WRITE,
      allowed: ['RESOLVED', 'CLOSED'].includes(status),
      missingReason: '缺少服务回访权限 crm:service:write',
      denyReason: '仅已解决的工单可登记回访与满意度'
    }),
    close: actionState({
      can: has,
      permission: CRM_PERMISSIONS.SERVICE_CLOSE,
      allowed: status === 'RESOLVED',
      missingReason: '缺少工单关闭权限 crm:service:close',
      denyReason: '仅已解决的工单可关闭归档'
    })
  }
}

/** 渠道动作：经销商准入申请/审批、渠道订单确认、库存确认、返利结算 */
export function channelActionStates(dealer, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = dealer?.status || 'PENDING'
  return {
    create: actionState({
      can: has,
      permission: CRM_PERMISSIONS.CHANNEL_WRITE,
      missingReason: '缺少经销商维护权限 crm:channel:write'
    }),
    edit: actionState({
      can: has,
      permission: CRM_PERMISSIONS.CHANNEL_WRITE,
      allowed: status !== 'REJECTED',
      missingReason: '缺少经销商维护权限 crm:channel:write',
      denyReason: '已驳回的经销商不可编辑，需重新提交准入'
    }),
    approve: actionState({
      can: has,
      permission: CRM_PERMISSIONS.CHANNEL_APPROVE,
      allowed: status === 'PENDING',
      missingReason: '缺少渠道准入审批权限 crm:channel:approve',
      denyReason: '仅待准入状态的经销商可执行审批'
    }),
    order: actionState({
      can: has,
      permission: CRM_PERMISSIONS.CHANNEL_WRITE,
      missingReason: '缺少渠道维护权限 crm:channel:write'
    }),
    inventory: actionState({
      can: has,
      permission: CRM_PERMISSIONS.CHANNEL_WRITE,
      missingReason: '缺少渠道维护权限 crm:channel:write'
    }),
    settle: actionState({
      can: has,
      permission: CRM_PERMISSIONS.CHANNEL_SETTLE,
      missingReason: '缺少返利结算权限 crm:channel:settle'
    })
  }
}

/** 权限说明条：列出当前角色缺失的可写权限，解释入口为何隐藏/禁用 */
const PERMISSION_LABEL_FALLBACK = {
  'crm:account:write': '维护客户、联系人与标签',
  'crm:lead:write': '维护线索',
  'crm:lead:convert': '线索转客户',
  'crm:opportunity:write': '维护商机与阶段推进',
  'crm:opportunity:close': '商机赢单/输单判定',
  'crm:quote:write': '创建报价与版本',
  'crm:quote:approve': '报价审批',
  'crm:contract:write': '维护销售合同',
  'crm:contract:sign': '销售合同签署',
  'crm:order:write': '创建、确认、发货、签收与退货',
  'crm:member:write': '维护会员档案与积分调整',
  'crm:campaign:write': '维护优惠券、营销活动与客群',
  'crm:service:write': '受理服务请求、登记记录与回访',
  'crm:service:dispatch': '派单、指派工程师与超时升级',
  'crm:service:close': '关闭工单与归档满意度',
  'crm:channel:write': '维护经销商、渠道订单与库存上报',
  'crm:channel:approve': '经销商准入审批与等级调整',
  'crm:channel:settle': '返利规则维护与结算单确认'
}

export function missingPermissionNotes(permissionSet, permissions = []) {
  const has = hasOf(permissionSet)
  return permissions
    .filter(item => !has(item))
    .map(item => ({
      permission: item,
      label: PERMISSION_LABEL_FALLBACK[item] || item
    }))
}
