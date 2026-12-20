import { describe, expect, it } from 'vitest'
import {
  CLN_PERMISSIONS,
  chargeActionState,
  claimActionState,
  createPermissionSet,
  emrActionState,
  personaByPermissions,
  orderActionState,
  reconDiffActionState,
  registrationActionState,
  resolveViewMode,
  settlementActionState,
  ticketActionState,
  visitFinishBlockers,
  visibleTabs
} from '../permissions'

const doctor = [
  CLN_PERMISSIONS.PATIENT_READ,
  CLN_PERMISSIONS.VISIT_READ,
  CLN_PERMISSIONS.VISIT_START,
  CLN_PERMISSIONS.VISIT_FINISH,
  CLN_PERMISSIONS.ORDER_READ,
  CLN_PERMISSIONS.ORDER_WRITE,
  CLN_PERMISSIONS.ORDER_CANCEL,
  CLN_PERMISSIONS.EMR_READ,
  CLN_PERMISSIONS.EMR_WRITE,
  CLN_PERMISSIONS.EMR_SIGN,
  CLN_PERMISSIONS.LIS_READ,
  CLN_PERMISSIONS.PACS_READ
]

describe('医疗权限与动作状态', () => {
  it('权限集合支持单点与任一匹配', () => {
    const can = createPermissionSet([CLN_PERMISSIONS.PATIENT_READ])
    expect(can.has(CLN_PERMISSIONS.PATIENT_READ)).toBe(true)
    expect(can.has(CLN_PERMISSIONS.PATIENT_MERGE)).toBe(false)
    expect(can.anyOf([CLN_PERMISSIONS.PATIENT_MERGE, CLN_PERMISSIONS.PATIENT_READ])).toBe(true)
    expect(can.anyMedical()).toBe(true)
  })

  it('导航按权限裁剪，医生可见病历但不可见收费', () => {
    const tabs = visibleTabs(doctor).map(tab => tab.key)
    expect(tabs).toContain('patient')
    expect(tabs).toContain('emr')
    expect(tabs).toContain('results')
    expect(tabs).not.toContain('charge')
    expect(tabs).not.toContain('insurance')
  })

  it('视角按临床 / 收费 / 导诊 / 只读派生', () => {
    expect(resolveViewMode([])).toBe('denied')
    expect(resolveViewMode(doctor)).toBe('clinical')
    expect(
      resolveViewMode([
        CLN_PERMISSIONS.FIN_READ,
        CLN_PERMISSIONS.FIN_CHARGE,
        CLN_PERMISSIONS.FIN_SETTLE
      ])
    ).toBe('finance')
    expect(
      resolveViewMode([
        CLN_PERMISSIONS.PATIENT_READ,
        CLN_PERMISSIONS.PATIENT_WRITE,
        CLN_PERMISSIONS.REGISTRATION_WRITE
      ])
    ).toBe('frontdesk')
    expect(resolveViewMode([CLN_PERMISSIONS.PATIENT_READ])).toBe('readonly')
  })

  it('未支付挂号费不允许签到，已签到不允许退号', () => {
    const can = permission =>
      [CLN_PERMISSIONS.REGISTRATION_WRITE, CLN_PERMISSIONS.REGISTRATION_CANCEL].includes(permission)
    const unpaid = registrationActionState(
      { status: 'REGISTERED', paymentStatus: 'UNPAID' },
      { can }
    )
    expect(unpaid.checkIn.allowed).toBe(false)
    expect(unpaid.checkIn.reason).toContain('未支付')

    const checkedIn = registrationActionState(
      { status: 'CHECKED_IN', paymentStatus: 'PAID' },
      { can }
    )
    expect(checkedIn.cancel.allowed).toBe(false)
    expect(checkedIn.cancel.reason).toContain('已签到')
  })

  it('无退号权限时动作隐藏并给出权限码', () => {
    const state = registrationActionState(
      { status: 'REGISTERED', paymentStatus: 'PAID' },
      { can: () => false }
    )
    expect(state.cancel.visible).toBe(false)
    expect(state.cancel.reason).toContain('cln:registration:cancel')
  })

  it('队列票仅候诊/叫号/就诊中可操作', () => {
    const can = permission => permission === CLN_PERMISSIONS.QUEUE_CALL
    expect(ticketActionState({ status: 'WAITING' }, { can }).call.allowed).toBe(true)
    expect(ticketActionState({ status: 'DONE' }, { can }).call.allowed).toBe(false)
    expect(ticketActionState({ status: 'SKIPPED' }, { can }).skip.allowed).toBe(false)
  })

  it('结束就诊阻断项覆盖草稿医嘱、未签名病历与缺失病历', () => {
    const blockers = visitFinishBlockers({
      orders: [{ status: 'DRAFT' }, { status: 'SUBMITTED' }],
      emrDocuments: [{ status: 'DRAFT' }],
      chargeId: ''
    })
    expect(blockers.map(item => item.key)).toEqual(['orders', 'emr'])
    expect(blockers[0].detail).toContain('1 条草稿医嘱')

    const missing = visitFinishBlockers({ orders: [], emrDocuments: [], chargeId: '' })
    expect(missing.map(item => item.key)).toEqual(['emr_missing', 'charge'])

    const ready = visitFinishBlockers({
      orders: [{ status: 'SUBMITTED' }],
      emrDocuments: [{ status: 'SIGNED' }],
      chargeId: 'chg_1'
    })
    expect(ready).toEqual([])
  })

  it('已签名病历只读，需走修订', () => {
    const can = permission =>
      [CLN_PERMISSIONS.EMR_WRITE, CLN_PERMISSIONS.EMR_SIGN].includes(permission)
    const signed = emrActionState({ status: 'SIGNED' }, { can })
    expect(signed.edit.allowed).toBe(false)
    expect(signed.sign.allowed).toBe(false)
    expect(signed.amend.allowed).toBe(true)
  })

  it('医嘱、收费、结算、申报与差异动作遵循状态机', () => {
    const all = () => true
    expect(orderActionState({ status: 'DRAFT' }, { can: all }).submit.allowed).toBe(true)
    expect(orderActionState({ status: 'EXECUTED' }, { can: all }).submit.allowed).toBe(false)
    expect(
      chargeActionState({ status: 'PAID' }, { can: all }).pay.allowed
    ).toBe(false)
    expect(
      chargeActionState({ status: 'PAID' }, { can: all }).refund.allowed
    ).toBe(true)
    expect(
      settlementActionState({ status: 'CONFIRMED' }, { can: all }).confirm.allowed
    ).toBe(false)
    expect(claimActionState({ status: 'SUBMITTED' }, { can: all }).submit.allowed).toBe(false)
    expect(reconDiffActionState({ status: 'RESOLVED' }, { can: all }).resolve.allowed).toBe(false)
  })

  it('真实模式按权限推导视角时能取到已命名的视角', () => {
    expect(personaByPermissions(doctor).key).toBe('doctor')
    expect(personaByPermissions([CLN_PERMISSIONS.FIN_CHARGE]).key).toBe('cashier')
    expect(personaByPermissions([CLN_PERMISSIONS.FIN_SETTLE]).key).toBe('insurance')
    expect(personaByPermissions([CLN_PERMISSIONS.QUEUE_CALL]).key).toBe('nurse')
    expect(personaByPermissions([CLN_PERMISSIONS.REGISTRATION_WRITE]).key).toBe('clerk')
    expect(personaByPermissions([CLN_PERMISSIONS.PATIENT_READ]).key).toBe('viewer')
  })
})
