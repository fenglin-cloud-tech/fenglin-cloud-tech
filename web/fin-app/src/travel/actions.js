// 商旅与差旅操作可用性：缺少权限点时入口隐藏；状态或审批分离不满足时禁用并说明原因
import { TRAVEL_PERMISSIONS } from './constants'

function allow(reason = '') {
  return { visible: true, allowed: true, reason }
}

function deny(reason) {
  return { visible: true, allowed: false, reason }
}

function hidden(reason) {
  return { visible: false, allowed: false, reason }
}

export function travelRequestActionState(request, { can, userName = '' } = {}) {
  const canWrite = can ? can(TRAVEL_PERMISSIONS.WRITE) : false
  const canApprove = can ? can(TRAVEL_PERMISSIONS.APPROVE) : false
  const status = request?.status || 'DRAFT'
  const isApplicant = Boolean(userName) && request?.applicant === userName

  const submit = !canWrite
    ? hidden('缺少编制权限 fin:travel:write')
    : status === 'DRAFT'
      ? allow()
      : deny('仅草稿状态的申请可提交审批')

  const approve = !canApprove
    ? hidden('缺少审批权限 fin:travel:approve')
    : status !== 'SUBMITTED'
      ? deny('仅待审批申请可审批')
      : isApplicant
        ? deny('审批分离：申请人不可审批本人出差申请')
        : allow()

  const reject = !canApprove
    ? hidden('缺少审批权限 fin:travel:approve')
    : status !== 'SUBMITTED'
      ? deny('仅待审批申请可驳回')
      : isApplicant
        ? deny('审批分离：申请人不可审批本人出差申请')
        : allow()

  return { submit, approve, reject }
}

export function travelBookingActionState(booking, { can } = {}) {
  const canWrite = can ? can(TRAVEL_PERMISSIONS.WRITE) : false
  const status = booking?.status || 'BOOKED'
  if (!canWrite) {
    return {
      change: hidden('缺少变更权限 fin:travel:write'),
      cancel: hidden('缺少变更权限 fin:travel:write')
    }
  }
  if (status === 'USED') {
    return { change: deny('已出行的预订不可改签'), cancel: deny('已出行的预订不可取消') }
  }
  if (status === 'CANCELLED') {
    return { change: deny('已取消的预订不可改签'), cancel: deny('该预订已取消') }
  }
  if (booking?.canChange === false) {
    return { change: deny('已确认对账的预订不可改签，请走线下调整'), cancel: deny('已确认对账的预订不可取消') }
  }
  return { change: allow('改签可能产生差价与手续费'), cancel: allow('取消将按供应商规则退款') }
}

export function travelReconActionState(recon, { can } = {}) {
  const canWrite = can ? can(TRAVEL_PERMISSIONS.WRITE) : false
  if (!canWrite) {
    return { writeBack: hidden('缺少回写权限 fin:travel:write') }
  }
  if (recon?.status === 'WRITTEN_BACK') {
    return { writeBack: deny('该期间对账单已回写报销，不可重复回写') }
  }
  if (recon?.status === 'PENDING') {
    return { writeBack: deny('对账单待确认，请先与商旅平台完成对账') }
  }
  return { writeBack: allow('回写后将生成费用报销单并关联发票') }
}

export function overStandardInfo(row, { hotelPrice = 0, flightClass = 'ECONOMY' } = {}) {
  const hotelLimit = Number(row?.hotelLimit) || 0
  const price = Number(hotelPrice) || 0
  const classRank = { ECONOMY: 1, PREMIUM: 2, BUSINESS: 3, FIRST: 4 }
  const allowedRank = classRank[row?.flightClass] || 1
  const actualRank = classRank[flightClass] || 1
  const classOver = actualRank > allowedRank
  return {
    hotelOver: price > hotelLimit && hotelLimit > 0,
    hotelDiff: Math.max(0, price - hotelLimit),
    classOver,
    over: (price > hotelLimit && hotelLimit > 0) || classOver
  }
}
