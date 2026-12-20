// 权限与动作可用性：入口按权限点隐藏；状态不满足时禁用并给出可解释原因
import { EDU_PERMISSIONS, PERSONAS, PERSONA_MAP, TABS } from './constants'

export { EDU_PERMISSIONS }

const ALLOWED = { allowed: true, reason: '', visible: true }

function blocked(reason) {
  return { allowed: false, reason, visible: true }
}

function hidden(reason) {
  return { allowed: false, reason, visible: false }
}

export function createPermissionSet(permissions = []) {
  const values = [...new Set((Array.isArray(permissions) ? permissions : []).filter(Boolean))]
  return {
    values,
    has: permission => values.includes(permission),
    any: prefix => values.some(item => item.startsWith(prefix))
  }
}

export function findPersona(key) {
  return PERSONA_MAP[key] || PERSONAS[0]
}

export function personaFromPermissions(permissions = []) {
  const set = new Set(permissions)
  const exact = PERSONAS.find(persona =>
    persona.permissions.length === set.size && persona.permissions.every(item => set.has(item))
  )
  return exact || PERSONAS[0]
}

export function visibleTabs(permissions = []) {
  const can = createPermissionSet(permissions)
  return TABS.filter(tab => can.has(tab.permission))
}

export function requiredPermission(key) {
  return TABS.find(tab => tab.key === key)?.permission || ''
}

export function gatePermission(can, permission) {
  return can(permission) ? ALLOWED : hidden(`缺少权限 ${permission}`)
}

export function canOpenTab(permissions, key) {
  const permission = requiredPermission(key)
  return Boolean(permission) && permissions.includes(permission)
}

/* ------------------------------ 招生录取 ------------------------------ */

export function planActionState(plan, can) {
  const hasWrite = can(EDU_PERMISSIONS.ADMISSION_WRITE)
  if (!hasWrite) {
    return {
      publish: hidden('缺少权限 edu:admission:write'),
      close: hidden('缺少权限 edu:admission:write')
    }
  }
  const status = plan?.status || 'DRAFT'
  return {
    publish: status === 'DRAFT'
      ? ALLOWED
      : blocked(status === 'PUBLISHED' ? '计划已发布' : '仅草稿计划可发布'),
    close: status === 'PUBLISHED'
      ? ALLOWED
      : blocked(status === 'CLOSED' ? '计划已关闭' : '仅已发布计划可关闭')
  }
}

const REVIEWABLE = ['SUBMITTED', 'UNDER_REVIEW', 'RETURNED']

export function applicationActionState(application, can) {
  const hasWrite = can(EDU_PERMISSIONS.ADMISSION_WRITE)
  const status = application?.status || 'SUBMITTED'
  if (!hasWrite) {
    return {
      review: hidden('缺少权限 edu:admission:write'),
      examResult: hidden('缺少权限 edu:admission:write'),
      cancel: hidden('缺少权限 edu:admission:write')
    }
  }
  const terminal = ['CANCELLED', 'REVIEW_REJECTED', 'CHECKED_IN'].includes(status)
  return {
    review: REVIEWABLE.includes(status)
      ? ALLOWED
      : blocked(`当前状态「${status}」不可审核`),
    examResult: ['REVIEW_PASSED', 'EXAM_SCHEDULED', 'UNDER_REVIEW'].includes(status)
      ? ALLOWED
      : blocked('仅审核通过或已排考试的报名可录成绩'),
    cancel: terminal
      ? blocked('当前报名已结束，不可取消')
      : ALLOWED
  }
}

export function offerActionState(offer, can) {
  const status = offer?.status || 'ISSUED'
  const canConfirm = can(EDU_PERMISSIONS.ADMISSION_CONFIRM)
  const canOffer = can(EDU_PERMISSIONS.ADMISSION_OFFER)
  return {
    confirm: canConfirm
      ? status === 'ISSUED' ? ALLOWED : blocked('仅已发放的录取可确认')
      : hidden('缺少权限 edu:admission:confirm'),
    decline: canConfirm
      ? status === 'ISSUED' ? ALLOWED : blocked('仅待确认的录取可放弃')
      : hidden('缺少权限 edu:admission:confirm'),
    revoke: canOffer
      ? ['ISSUED', 'ACCEPTED'].includes(status) ? ALLOWED : blocked('仅已发放或已接受的录取可撤回')
      : hidden('缺少权限 edu:admission:offer')
  }
}

export function enrollmentActionState(enrollment, can) {
  const status = enrollment?.status || 'PENDING'
  return {
    defer: can(EDU_PERMISSIONS.ADMISSION_CONFIRM)
      ? status === 'PENDING' ? ALLOWED : blocked('仅待报到可保留入学资格')
      : hidden('缺少权限 edu:admission:confirm'),
    checkin: can(EDU_PERMISSIONS.ADMISSION_CONFIRM)
      ? status === 'PENDING' ? ALLOWED : blocked('该报到单已处理')
      : hidden('缺少权限 edu:admission:confirm')
  }
}

/* ------------------------------ 学籍异动 ------------------------------ */

const OPEN_CHANGE = ['DRAFT', 'PENDING', 'APPROVED']

export function statusChangeState(change, can) {
  const hasStatus = can(EDU_PERMISSIONS.STUDENT_STATUS)
  const state = change?.approvalStatus || 'PENDING'
  if (!hasStatus) {
    return {
      approve: hidden('缺少权限 edu:student:status'),
      cancel: hidden('缺少权限 edu:student:status')
    }
  }
  return {
    approve: state === 'PENDING' ? ALLOWED : blocked('仅待审批异动可审批'),
    cancel: OPEN_CHANGE.includes(state) ? ALLOWED : blocked('该异动已生效或已结束，不可撤回')
  }
}

export function termRegisterState(student, can, termClosed = false) {
  if (!can(EDU_PERMISSIONS.STUDENT_STATUS)) {
    return hidden('缺少权限 edu:student:status')
  }
  if (termClosed) {
    return blocked('目标学期已关闭，不可注册')
  }
  if (student?.status !== 'ENROLLED') {
    return blocked('仅在籍学生可学期注册')
  }
  if (student?.registrationStatus === 'REGISTERED') {
    return blocked('本学期已完成注册')
  }
  return ALLOWED
}

/* ------------------------------ 教务考务 ------------------------------ */

export function courseActionState(course, can) {
  const allowed = can(EDU_PERMISSIONS.ACADEMIC_WRITE)
  return {
    edit: allowed ? ALLOWED : hidden('缺少权限 edu:academic:write'),
    toggle: allowed ? ALLOWED : hidden('缺少权限 edu:academic:write')
  }
}

export function teachingPlanActionState(plan, can) {
  if (!can(EDU_PERMISSIONS.ACADEMIC_WRITE)) {
    return { approve: hidden('缺少权限 edu:academic:write') }
  }
  return {
    approve: ['DRAFT', 'PENDING'].includes(plan?.status)
      ? ALLOWED
      : blocked('该教学计划已审核或已关闭')
  }
}

export function classActionState(klass, can) {
  if (!can(EDU_PERMISSIONS.ACADEMIC_WRITE)) {
    return {
      edit: hidden('缺少权限 edu:academic:write'),
      assign: hidden('缺少权限 edu:academic:write')
    }
  }
  const closed = klass?.status === 'CLOSED'
  return {
    edit: closed ? blocked('班级已关闭') : ALLOWED,
    assign: closed
      ? blocked('班级已关闭')
      : (klass?.studentCount || 0) >= (klass?.capacity || 0)
        ? blocked('班级容量已满，请先调整容量')
        : ALLOWED
  }
}

export function scheduleActionState(schedule, can, termClosed = false) {
  if (!can(EDU_PERMISSIONS.ACADEMIC_SCHEDULE)) {
    return {
      adjust: hidden('缺少权限 edu:academic:schedule'),
      substitute: hidden('缺少权限 edu:academic:schedule'),
      cancel: hidden('缺少权限 edu:academic:schedule')
    }
  }
  if (termClosed) {
    return {
      adjust: blocked('学期已关闭，课表只读'),
      substitute: blocked('学期已关闭，课表只读'),
      cancel: blocked('学期已关闭，课表只读')
    }
  }
  const status = schedule?.status || 'DRAFT'
  if (status === 'CANCELLED') {
    return {
      adjust: blocked('已停课排课不可调整'),
      substitute: blocked('已停课排课不可代课'),
      cancel: blocked('该排课已停课')
    }
  }
  if (status === 'ADJUSTED' && schedule?.supersededBy) {
    return {
      adjust: blocked('该排课已被新记录替代，请在替代记录上操作'),
      substitute: blocked('该排课已被新记录替代'),
      cancel: blocked('该排课已被新记录替代')
    }
  }
  return { adjust: ALLOWED, substitute: ALLOWED, cancel: ALLOWED }
}

export function schedulePublishState(schedules, can, termClosed = false) {
  if (!can(EDU_PERMISSIONS.ACADEMIC_SCHEDULE)) {
    return hidden('缺少权限 edu:academic:schedule')
  }
  if (termClosed) {
    return blocked('学期已关闭，不可发布')
  }
  const conflict = (schedules || []).some(item => item.conflictStatus === 'DETECTED')
  if (conflict) {
    return blocked('存在未解决的排课冲突，发布被门禁拦截')
  }
  const skipped = (schedules || []).some(item => item.conflictStatus === 'SKIPPED_EAM_UNAVAILABLE')
  return skipped
    ? { ...ALLOWED, warning: '存在教室占用未校验记录，发布后需人工确认' }
    : ALLOWED
}

export function examActionState(exam, can) {
  if (!can(EDU_PERMISSIONS.ACADEMIC_EXAM)) {
    return {
      publish: hidden('缺少权限 edu:academic:exam'),
      cancel: hidden('缺少权限 edu:academic:exam')
    }
  }
  const status = exam?.status || 'PLANNED'
  return {
    publish: status === 'PLANNED' ? ALLOWED : blocked('仅已计划考试可发布'),
    cancel: ['PLANNED', 'PUBLISHED'].includes(status) ? ALLOWED : blocked('该考试已结束或已取消')
  }
}

/* ------------------------------ 收费退费 ------------------------------ */

export function billActionState(bill, can) {
  const canBill = can(EDU_PERMISSIONS.FIN_BILL)
  const status = bill?.status || 'ISSUED'
  const paid = Number(bill?.paidAmount || 0)
  return {
    cancel: canBill
      ? status === 'CANCELLED'
        ? blocked('账单已作废')
        : paid > 0
          ? blocked('账单已有成功缴费，不可作废')
          : ALLOWED
      : hidden('缺少权限 fin:education:bill'),
    recalculate: canBill
      ? status === 'CANCELLED'
        ? blocked('账单已作废')
        : ALLOWED
      : hidden('缺少权限 fin:education:bill'),
    payment: can(EDU_PERMISSIONS.FIN_WRITE)
      ? ['PAID', 'REFUNDED', 'CANCELLED'].includes(status)
        ? blocked('账单已缴清、已退费或已作废，无需收款')
        : ALLOWED
      : hidden('缺少权限 fin:education:write')
  }
}

export function refundActionState(refund, can) {
  const hasRefund = can(EDU_PERMISSIONS.FIN_REFUND)
  // 审批与资金操作分离：edu:tuition:refund:approve 或历史 fin:education:refund 任一可用
  const canApprove = hasRefund || can(EDU_PERMISSIONS.EDU_REFUND_APPROVE)
  const status = refund?.status || 'PENDING_APPROVAL'
  return {
    approve: canApprove
      ? status === 'PENDING_APPROVAL' ? ALLOWED : blocked('仅待审批退费单可审批')
      : hidden('缺少权限 edu:tuition:refund:approve 或 fin:education:refund'),
    confirmPaid: hasRefund
      ? status === 'APPROVED' ? ALLOWED : blocked('仅已批准退费单可确认退回')
      : hidden('缺少权限 fin:education:refund'),
    retry: hasRefund
      ? status === 'FAILED' ? ALLOWED : blocked('仅退回失败可重试')
      : hidden('缺少权限 fin:education:refund')
  }
}

export function reductionActionState(reduction, can) {
  if (!can(EDU_PERMISSIONS.FIN_WRITE)) {
    return { approve: hidden('缺少权限 fin:education:write') }
  }
  return {
    approve: reduction?.status === 'PENDING_APPROVAL'
      ? ALLOWED
      : blocked('仅待审批减免可审批落账')
  }
}

export function invoiceActionState(payment, can) {
  const status = payment?.receiptStatus || 'NONE'
  return {
    issue: can(EDU_PERMISSIONS.FIN_WRITE)
      ? payment?.status === 'SUCCESS' && ['NONE', 'MANUAL'].includes(status)
        ? ALLOWED
        : blocked('仅成功且未开票的缴费可开票')
      : hidden('缺少权限 fin:education:write'),
    redFlush: can(EDU_PERMISSIONS.FIN_REFUND)
      ? ['ISSUED', 'MANUAL'].includes(status)
        ? ALLOWED
        : blocked('仅已开票或手工票号可红冲')
      : hidden('缺少权限 fin:education:refund')
  }
}
