// 权限校验与业务动作可用性：入口按权限点隐藏，状态不满足时禁用并给出原因。
// 权限点来源与后端一致，前端不自行发明授权规则。
import {
  CLN_PERMISSIONS,
  LABELS,
  PERSONAS,
  PERSONA_MAP,
  TABS
} from './constants'

export { CLN_PERMISSIONS }

export function createPermissionSet(permissions = []) {
  const values = (Array.isArray(permissions) ? permissions : []).filter(Boolean)
  const set = new Set(values)
  return {
    values: [...set],
    has: permission => set.has(permission),
    anyOf: list => (Array.isArray(list) ? list : [list]).some(item => set.has(item)),
    anyMedical: () => [...set].some(item => item.startsWith('cln:') || item.startsWith('fin:medical:'))
  }
}

export function visibleTabs(permissions = []) {
  const can = createPermissionSet(permissions)
  return TABS.filter(tab => can.anyOf(tab.anyOf || []))
}

/**
 * denied：完全没有医疗域权限
 * full：患者、就诊、医嘱、收费、医保写权限齐全（管理员）
 * clinical / frontdesk / finance / readonly：按权限组合派生
 */
export function resolveViewMode(permissions = []) {
  const can = createPermissionSet(permissions)
  if (!can.anyMedical()) {
    return 'denied'
  }
  const hasClinical =
    can.has(CLN_PERMISSIONS.ORDER_WRITE) &&
    can.has(CLN_PERMISSIONS.EMR_SIGN) &&
    can.has(CLN_PERMISSIONS.VISIT_START)
  const hasFinance =
    can.has(CLN_PERMISSIONS.FIN_CHARGE) && can.has(CLN_PERMISSIONS.FIN_SETTLE)
  if (hasClinical && hasFinance) {
    return 'full'
  }
  if (hasClinical) {
    return 'clinical'
  }
  if (hasFinance) {
    return 'finance'
  }
  if (
    can.anyOf([
      CLN_PERMISSIONS.REGISTRATION_WRITE,
      CLN_PERMISSIONS.PATIENT_WRITE,
      CLN_PERMISSIONS.QUEUE_CALL
    ])
  ) {
    return 'frontdesk'
  }
  return 'readonly'
}

export function findPersona(key) {
  return PERSONA_MAP[key] || PERSONAS[0]
}

export function personaByPermissions(permissions = []) {
  const can = createPermissionSet(permissions)
  if (can.has(CLN_PERMISSIONS.ORDER_WRITE) && can.has(CLN_PERMISSIONS.EMR_SIGN)) {
    return PERSONA_MAP.doctor
  }
  if (can.has(CLN_PERMISSIONS.FIN_SETTLE)) {
    return PERSONA_MAP.insurance
  }
  if (can.has(CLN_PERMISSIONS.FIN_CHARGE)) {
    return PERSONA_MAP.cashier
  }
  if (can.has(CLN_PERMISSIONS.QUEUE_CALL) && !can.has(CLN_PERMISSIONS.REGISTRATION_WRITE)) {
    return PERSONA_MAP.nurse
  }
  if (can.has(CLN_PERMISSIONS.REGISTRATION_WRITE)) {
    return PERSONA_MAP.clerk
  }
  return PERSONA_MAP.viewer
}

const ALLOWED = { visible: true, allowed: true, reason: '' }

function denied(reason) {
  return { visible: true, allowed: false, reason }
}

function hidden(reason) {
  return { visible: false, allowed: false, reason }
}

function label(map, value, fallback = '') {
  return map[value]?.label || fallback || value || '—'
}

/** 挂号单动作：退号/签到/改约/接诊按状态与权限点派生 */
export function registrationActionState(registration = {}, { can } = {}) {
  const has = permission => (can ? can(permission) : false)
  const status = registration.status || 'REGISTERED'
  const paymentStatus = registration.paymentStatus || 'UNPAID'
  const statusText = label(LABELS.REGISTRATION_STATUSES, status)
  const canWrite = has(CLN_PERMISSIONS.REGISTRATION_WRITE)
  const canCancel = has(CLN_PERMISSIONS.REGISTRATION_CANCEL)
  const canVisit = has(CLN_PERMISSIONS.VISIT_START)

  const closed = ['CANCELLED', 'COMPLETED', 'NO_SHOW'].includes(status)
  const checkedIn = ['CHECKED_IN', 'IN_VISIT'].includes(status)

  return {
    cancel: canCancel
      ? closed || checkedIn
        ? denied(checkedIn ? '患者已签到，退号前需先取消就诊' : `挂号单${statusText}，不可退号`)
        : ALLOWED
      : hidden('缺少权限 cln:registration:cancel'),
    checkIn: canWrite
      ? status === 'REGISTERED'
        ? paymentStatus === 'UNPAID'
          ? denied('挂号费未支付，完成收费后方可签到')
          : ALLOWED
        : denied(`仅已挂号状态可签到，当前为${statusText}`)
      : hidden('缺少权限 cln:registration:write'),
    reassign: canWrite
      ? ['REGISTERED', 'CHECKED_IN'].includes(status)
        ? ALLOWED
        : denied(`挂号单${statusText}，不可改约`)
      : hidden('缺少权限 cln:registration:write'),
    startVisit: canVisit
      ? ['REGISTERED', 'CHECKED_IN'].includes(status)
        ? ALLOWED
        : denied(`挂号单${statusText}，不可接诊`)
      : hidden('缺少权限 cln:visit:start')
  }
}

/** 队列票动作：叫号/过号/完成 */
export function ticketActionState(ticket = {}, { can } = {}) {
  const has = permission => (can ? can(permission) : false)
  const status = ticket.status || 'WAITING'
  const canCall = has(CLN_PERMISSIONS.QUEUE_CALL)
  const statusText = label(LABELS.TICKET_STATUSES, status)
  const open = ['WAITING', 'CALLED', 'SERVING'].includes(status)
  return {
    call: canCall
      ? open
        ? ALLOWED
        : denied(`队列票${statusText}，不可叫号`)
      : hidden('缺少权限 cln:queue:call'),
    skip: canCall
      ? ['WAITING', 'CALLED'].includes(status)
        ? ALLOWED
        : denied(`队列票${statusText}，不可过号`)
      : hidden('缺少权限 cln:queue:call'),
    complete: canCall
      ? open
        ? ALLOWED
        : denied(`队列票${statusText}，不可完成`)
      : hidden('缺少权限 cln:queue:call')
  }
}

/**
 * 结束就诊阻断项：未提交医嘱、未签名病历、未生成费用。
 * 返回数组，空数组表示可以结束。
 */
export function visitFinishBlockers({ orders = [], emrDocuments = [], chargeId = '' } = {}) {
  const blockers = []
  const draftOrders = orders.filter(order => order.status === 'DRAFT')
  if (draftOrders.length) {
    blockers.push({
      key: 'orders',
      label: '存在未提交医嘱',
      detail: `${draftOrders.length} 条草稿医嘱需提交或作废`,
      action: 'orders'
    })
  }
  const unsigned = emrDocuments.filter(doc => doc.status === 'DRAFT')
  if (unsigned.length) {
    blockers.push({
      key: 'emr',
      label: '门诊病历未签名',
      detail: `${unsigned.length} 份病历仍为草稿`,
      action: 'emr'
    })
  }
  if (!emrDocuments.length) {
    blockers.push({
      key: 'emr_missing',
      label: '缺少门诊病历',
      detail: '结束就诊前需完成门诊病历并签名',
      action: 'emr'
    })
  }
  if (!chargeId && !orders.some(order => ['SUBMITTED', 'EXECUTING', 'EXECUTED'].includes(order.status))) {
    blockers.push({
      key: 'charge',
      label: '未生成费用',
      detail: '需至少提交一条医嘱以生成待收费明细',
      action: 'orders'
    })
  }
  return blockers
}

/** 医嘱动作：提交/作废/执行/停嘱 */
export function orderActionState(order = {}, { can } = {}) {
  const has = permission => (can ? can(permission) : false)
  const status = order.status || 'DRAFT'
  const statusText = label(LABELS.ORDER_STATUSES, status)
  return {
    submit: has(CLN_PERMISSIONS.ORDER_WRITE)
      ? status === 'DRAFT'
        ? ALLOWED
        : denied(`医嘱${statusText}，不可提交`)
      : hidden('缺少权限 cln:order:write'),
    cancel: has(CLN_PERMISSIONS.ORDER_CANCEL)
      ? ['DRAFT', 'SUBMITTED'].includes(status)
        ? ALLOWED
        : denied(`医嘱${statusText}，不可作废`)
      : hidden('缺少权限 cln:order:cancel'),
    execute: has(CLN_PERMISSIONS.ORDER_EXECUTE)
      ? ['SUBMITTED', 'EXECUTING'].includes(status)
        ? ALLOWED
        : denied(`医嘱${statusText}，不可执行`)
      : hidden('缺少权限 cln:order:execute'),
    stop: has(CLN_PERMISSIONS.ORDER_WRITE)
      ? ['SUBMITTED', 'EXECUTING'].includes(status)
        ? ALLOWED
        : denied(`医嘱${statusText}，不可停嘱`)
      : hidden('缺少权限 cln:order:write')
  }
}

/** 病历动作：编辑/签名/修订 */
export function emrActionState(document = {}, { can } = {}) {
  const has = permission => (can ? can(permission) : false)
  const status = document.status || 'DRAFT'
  return {
    edit: has(CLN_PERMISSIONS.EMR_WRITE)
      ? status === 'DRAFT'
        ? ALLOWED
        : denied('病历已签名，需通过修订生成新版本')
      : hidden('缺少权限 cln:emr:write'),
    sign: has(CLN_PERMISSIONS.EMR_SIGN)
      ? status === 'DRAFT'
        ? ALLOWED
        : denied('病历已签名，不可重复签名')
      : hidden('缺少权限 cln:emr:sign'),
    amend: has(CLN_PERMISSIONS.EMR_WRITE)
      ? ['SIGNED', 'AMENDED'].includes(status)
        ? ALLOWED
        : denied('仅已签名病历可修订')
      : hidden('缺少权限 cln:emr:write')
  }
}

/** 收费单动作：试算/收款/退费/作废/开票 */
export function chargeActionState(charge = {}, { can } = {}) {
  const has = permission => (can ? can(permission) : false)
  const status = charge.status || 'DRAFT'
  const statusText = label(LABELS.CHARGE_STATUSES, status)
  const canCharge = has(CLN_PERMISSIONS.FIN_CHARGE)
  return {
    preview: canCharge
      ? ['DRAFT', 'PENDING_PAYMENT'].includes(status)
        ? ALLOWED
        : denied(`收费单${statusText}，不可试算`)
      : hidden('缺少权限 fin:medical:charge'),
    pay: canCharge
      ? ['PENDING_PAYMENT', 'DRAFT'].includes(status)
        ? ALLOWED
        : denied(`收费单${statusText}，不可收款`)
      : hidden('缺少权限 fin:medical:charge'),
    refund: has(CLN_PERMISSIONS.FIN_WRITE)
      ? ['PAID', 'PARTIALLY_REFUNDED'].includes(status)
        ? ALLOWED
        : denied(`收费单${statusText}，不可退费`)
      : hidden('缺少权限 fin:medical:write'),
    cancel: has(CLN_PERMISSIONS.FIN_WRITE)
      ? ['DRAFT', 'PENDING_PAYMENT'].includes(status)
        ? ALLOWED
        : denied(`收费单${statusText}，不可作废`)
      : hidden('缺少权限 fin:medical:write'),
    invoice: canCharge
      ? status === 'PAID'
        ? ALLOWED
        : denied(`收费单${statusText}，不可开票`)
      : hidden('缺少权限 fin:medical:charge')
  }
}

/** 结算单动作：正式结算/撤销 */
export function settlementActionState(settlement = {}, { can } = {}) {
  const has = permission => (can ? can(permission) : false)
  const status = settlement.status || 'DRAFT'
  const statusText = label(LABELS.SETTLEMENT_STATUSES, status)
  return {
    confirm: has(CLN_PERMISSIONS.FIN_SETTLE)
      ? status === 'DRAFT'
        ? ALLOWED
        : denied(`结算单${statusText}，不可重复结算`)
      : hidden('缺少权限 fin:medical:settle'),
    void: has(CLN_PERMISSIONS.FIN_SETTLE)
      ? ['DRAFT', 'CONFIRMED'].includes(status)
        ? ALLOWED
        : denied(`结算单${statusText}，不可撤销`)
      : hidden('缺少权限 fin:medical:settle')
  }
}

/** 申报批次动作：提交 */
export function claimActionState(claim = {}, { can } = {}) {
  const has = permission => (can ? can(permission) : false)
  const status = claim.status || 'DRAFT'
  const statusText = label(LABELS.CLAIM_STATUSES, status)
  return {
    submit: has(CLN_PERMISSIONS.FIN_CLAIM)
      ? status === 'DRAFT'
        ? ALLOWED
        : denied(`申报批次${statusText}，不可重复提交`)
      : hidden('缺少权限 fin:medical:claim')
  }
}

/** 对账差异处理：必须存在开放差异 */
export function reconDiffActionState(diff = {}, { can } = {}) {
  const has = permission => (can ? can(permission) : false)
  const status = diff.status || 'OPEN'
  return {
    resolve: has(CLN_PERMISSIONS.FIN_RECON)
      ? ['OPEN', 'PROCESSING'].includes(status)
        ? ALLOWED
        : denied('该差异已处理')
      : hidden('缺少权限 fin:medical:reconcile')
  }
}
