// 权限与控制视图：按 scm:supplier:* / scm:purchase:* / scm:inventory:* 收缩入口与动作
import { PERSONAS, SCM_PERMISSIONS } from './constants'

export { SCM_PERMISSIONS }

/** 演示视角解析：未知 key 回落到供应链经理，保证 mock 始终有可操作角色 */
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

export function createPermissionSet(permissions = []) {
  const values = Array.isArray(permissions) ? permissions : []
  const set = new Set(values.filter(Boolean))
  return {
    values: [...set],
    has: permission => set.has(permission),
    any: () => [...set].some(item => item.startsWith('scm:'))
  }
}

/** denied：无任何 scm:* 权限；其余按模块读权限组合派生 */
export function resolveViewMode(permissions = []) {
  const can = createPermissionSet(permissions)
  if (!can.any()) {
    return 'denied'
  }
  const modules = [
    can.has(SCM_PERMISSIONS.SUPPLIER_READ),
    can.has(SCM_PERMISSIONS.PURCHASE_READ),
    can.has(SCM_PERMISSIONS.INVENTORY_READ),
    can.has(SCM_PERMISSIONS.LOGISTICS_READ),
    can.has(SCM_PERMISSIONS.REPLENISH_READ)
  ].filter(Boolean).length
  const writes = can.values.some(item => /:(write|review|approve|receive|block|evaluate|transfer|count|reserve|settle|claim)$/.test(item))
  if (modules === 5 && writes) {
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

/** 供应商状态动作矩阵（准入、冻结、黑名单、评估） */
export function supplierActionStates(supplier, { can, permissionSet } = {}) {
  const status = supplier?.status || 'DRAFT'
  const has = permission => (permissionSet ? permissionSet.has(permission) : Boolean(can?.(permission)))

  const submit = actionState({
    can: has,
    permission: SCM_PERMISSIONS.SUPPLIER_WRITE,
    allowed: ['DRAFT', 'REJECTED'].includes(status),
    missingReason: '缺少供应商维护权限 scm:supplier:write',
    denyReason: '仅草稿或已驳回的供应商可提交准入审核'
  })

  const review = actionState({
    can: has,
    permission: SCM_PERMISSIONS.SUPPLIER_REVIEW,
    allowed: status === 'PENDING_REVIEW',
    missingReason: '缺少准入审核权限 scm:supplier:approve',
    denyReason: '仅待准入审核的供应商可办理审核'
  })

  const freeze = actionState({
    can: has,
    permission: SCM_PERMISSIONS.SUPPLIER_BLOCK,
    allowed: status === 'ACTIVE',
    missingReason: '缺少冻结/黑名单权限 scm:supplier:approve',
    denyReason: '仅合格在册的供应商可冻结'
  })

  const unfreeze = actionState({
    can: has,
    permission: SCM_PERMISSIONS.SUPPLIER_BLOCK,
    allowed: status === 'FROZEN',
    missingReason: '缺少冻结/黑名单权限 scm:supplier:approve',
    denyReason: '仅已冻结的供应商可解冻'
  })

  const blacklist = actionState({
    can: has,
    permission: SCM_PERMISSIONS.SUPPLIER_BLOCK,
    allowed: ['ACTIVE', 'FROZEN'].includes(status),
    missingReason: '缺少冻结/黑名单权限 scm:supplier:approve',
    denyReason: status === 'BLACKLIST' ? '该供应商已在黑名单中' : '仅合格在册或已冻结的供应商可加入黑名单'
  })

  const evaluate = actionState({
    can: has,
    permission: SCM_PERMISSIONS.SUPPLIER_EVALUATE,
    allowed: status === 'ACTIVE',
    missingReason: '缺少绩效评估权限 scm:supplier:write',
    denyReason: '仅合格在册的供应商可发起绩效评估'
  })

  return { submit, review, freeze, unfreeze, blacklist, evaluate }
}

/** 采购单据通用动作：提交、审批、收货、退货 */
export function purchaseActionStates(record, { permissionSet, kind = 'order' } = {}) {
  const status = record?.status || 'DRAFT'
  const has = permission => Boolean(permissionSet?.has(permission))
  const writePermission = SCM_PERMISSIONS.PURCHASE_WRITE
  const approvePermission = SCM_PERMISSIONS.PURCHASE_APPROVE

  const submit = actionState({
    can: has,
    permission: writePermission,
    allowed: status === 'DRAFT',
    missingReason: '缺少采购维护权限 scm:purchase:write',
    denyReason: '仅草稿单据可提交审批'
  })

  const approve = actionState({
    can: has,
    permission: approvePermission,
    allowed: status === 'PENDING_APPROVAL',
    missingReason: '缺少采购审批权限 scm:purchase:approve',
    denyReason: '仅待审批单据可审批'
  })

  const receive = actionState({
    can: () => has(writePermission) && has(approvePermission),
    permission: `${writePermission} + ${approvePermission}`,
    allowed: kind === 'order' && ['APPROVED', 'PARTIAL_RECEIVED'].includes(status),
    missingReason: '办理收货需同时具备 scm:purchase:write 与 scm:purchase:approve（建单 + 确认入库）',
    denyReason: '仅已批准或部分收货的采购订单可办理收货'
  })

  const returnGoods = actionState({
    can: () => has(writePermission) && has(approvePermission),
    permission: `${writePermission} + ${approvePermission}`,
    allowed: kind === 'order' && ['PARTIAL_RECEIVED', 'RECEIVED', 'CLOSED'].includes(status)
      && Number(record?.receivedQuantity || record?.receivedQty || 0) > 0,
    missingReason: '办理退货需同时具备 scm:purchase:write 与 scm:purchase:approve（建单 + 确认出库）',
    denyReason: '需存在已收货数量才可办理退货'
  })

  return { submit, approve, receive, returnGoods }
}

/** 库存动作：出入库、调拨、盘点、预留 */
export function inventoryActionStates({ permissionSet } = {}) {
  const has = permission => Boolean(permissionSet?.has(permission))
  return {
    inbound: actionState({
      can: has,
      permission: SCM_PERMISSIONS.INVENTORY_WRITE,
      missingReason: '缺少出入库权限 scm:inventory:write'
    }),
    outbound: actionState({
      can: has,
      permission: SCM_PERMISSIONS.INVENTORY_WRITE,
      missingReason: '缺少出入库权限 scm:inventory:write'
    }),
    transfer: actionState({
      can: has,
      permission: SCM_PERMISSIONS.INVENTORY_TRANSFER,
      missingReason: '缺少调拨权限 scm:inventory:write'
    }),
    count: actionState({
      can: has,
      permission: SCM_PERMISSIONS.INVENTORY_COUNT,
      missingReason: '缺少盘点差异调整权限 scm:inventory:adjust'
    }),
    reserve: actionState({
      can: has,
      permission: SCM_PERMISSIONS.INVENTORY_RESERVE,
      missingReason: '缺少预留权限 scm:inventory:write'
    })
  }
}

/** 权限说明条：列出当前角色缺失的可写权限，解释入口为何隐藏/禁用 */
export function missingPermissionNotes(permissionSet, permissions = []) {
  const missing = permissions.filter(item => !permissionSet.has(item))
  return missing.map(item => ({
    permission: item,
    label: PERMISSION_LABEL_FALLBACK[item] || item
  }))
}

/** 物流动作矩阵：计划创建/发运、运单推进与签收、运费对账、异常上报与赔付 */
export function logisticsActionStates(record = {}, { permissionSet } = {}) {
  const has = permission => Boolean(permissionSet?.has(permission))
  const status = record?.status || ''

  const createPlan = actionState({
    can: has,
    permission: SCM_PERMISSIONS.LOGISTICS_WRITE,
    missingReason: '缺少物流作业权限 scm:logistics:write'
  })

  const dispatch = actionState({
    can: has,
    permission: SCM_PERMISSIONS.LOGISTICS_WRITE,
    allowed: ['DRAFT', 'LOADING'].includes(status),
    missingReason: '缺少物流作业权限 scm:logistics:write',
    denyReason: '仅待配载或配载中的运输计划可发运'
  })

  const advance = actionState({
    can: has,
    permission: SCM_PERMISSIONS.LOGISTICS_WRITE,
    allowed: ['CREATED', 'PICKED_UP', 'IN_TRANSIT', 'OUT_FOR_DELIVERY'].includes(status),
    missingReason: '缺少物流作业权限 scm:logistics:write',
    denyReason: '运单已签收、异常或退回，无法继续推进节点'
  })

  const sign = actionState({
    can: has,
    permission: SCM_PERMISSIONS.LOGISTICS_WRITE,
    allowed: ['PICKED_UP', 'IN_TRANSIT', 'OUT_FOR_DELIVERY'].includes(status),
    missingReason: '缺少物流作业权限 scm:logistics:write',
    denyReason: '仅已揽收、运输中或派送中的运单可签收'
  })

  const confirmSettlement = actionState({
    can: has,
    permission: SCM_PERMISSIONS.LOGISTICS_SETTLE,
    allowed: ['PENDING', 'MATCHED', 'DISPUTED', 'CONFIRMED'].includes(status),
    missingReason: '缺少运费结算权限 scm:logistics:settle',
    denyReason: '该账单已结算，无需重复确认'
  })

  const disputeSettlement = actionState({
    can: has,
    permission: SCM_PERMISSIONS.LOGISTICS_SETTLE,
    allowed: ['PENDING', 'MATCHED', 'CONFIRMED'].includes(status),
    missingReason: '缺少运费结算权限 scm:logistics:settle',
    denyReason: '仅待对账、已匹配或已确认的账单可提出差异'
  })

  const reportException = actionState({
    can: has,
    permission: SCM_PERMISSIONS.LOGISTICS_WRITE,
    missingReason: '缺少物流作业权限 scm:logistics:write'
  })

  const handleException = actionState({
    can: has,
    permission: SCM_PERMISSIONS.LOGISTICS_WRITE,
    allowed: ['OPEN', 'PROCESSING'].includes(status),
    missingReason: '缺少物流作业权限 scm:logistics:write',
    denyReason: '仅待处理或处理中的异常可推进处理'
  })

  const claim = actionState({
    can: has,
    permission: SCM_PERMISSIONS.LOGISTICS_CLAIM,
    allowed: ['OPEN', 'PROCESSING', 'CLAIMING'].includes(status),
    missingReason: '缺少异常赔付权限 scm:logistics:claim',
    denyReason: '该异常已结案，无法再发起赔付'
  })

  return { createPlan, dispatch, advance, sign, confirmSettlement, disputeSettlement, reportException, handleException, claim }
}

/** 补货动作矩阵：策略维护、建议审批与执行、缺料转补货 */
export function replenishmentActionStates({ permissionSet } = {}) {
  const has = permission => Boolean(permissionSet?.has(permission))
  return {
    adjustPolicy: actionState({
      can: has,
      permission: SCM_PERMISSIONS.REPLENISH_WRITE,
      missingReason: '缺少补货策略维护权限 scm:replenish:write'
    }),
    approveSuggestion: actionState({
      can: has,
      permission: SCM_PERMISSIONS.REPLENISH_APPROVE,
      missingReason: '缺少补货建议处置权限 scm:replenish:write'
    }),
    executeSuggestion: actionState({
      can: has,
      permission: SCM_PERMISSIONS.REPLENISH_WRITE,
      missingReason: '缺少补货执行权限 scm:replenish:write'
    }),
    dismissSuggestion: actionState({
      can: has,
      permission: SCM_PERMISSIONS.REPLENISH_APPROVE,
      missingReason: '缺少补货建议处置权限 scm:replenish:write'
    }),
    createSuggestion: actionState({
      can: has,
      permission: SCM_PERMISSIONS.REPLENISH_WRITE,
      missingReason: '缺少补货执行权限 scm:replenish:write'
    })
  }
}

const PERMISSION_LABEL_FALLBACK = {
  'scm:supplier:write': '维护供应商档案',
  'scm:supplier:approve': '供应商准入审核与冻结/黑名单',
  'scm:purchase:write': '维护采购单据与收货',
  'scm:purchase:approve': '采购审批',
  'scm:inventory:write': '出入库、调拨与物料维护',
  'scm:inventory:adjust': '库存盘点差异调整',
  'scm:logistics:write': '承运商、运输计划与运单作业',
  'scm:logistics:settle': '运费结算与对账确认',
  'scm:logistics:claim': '运输异常赔付处理',
  'scm:replenish:write': '安全库存策略与补货执行',
  'scm:replenish:approve': '补货与调拨建议审批'
}
