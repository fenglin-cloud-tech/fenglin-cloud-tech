import { describe, expect, it } from 'vitest'
import {
  applicationActionState,
  canOpenTab,
  createPermissionSet,
  invoiceActionState,
  offerActionState,
  planActionState,
  refundActionState,
  scheduleActionState,
  schedulePublishState,
  termRegisterState,
  visibleTabs
} from './permissions'
import { EDU_PERMISSIONS, PERSONA_MAP } from './constants'

const adminCan = createPermissionSet(Object.values(EDU_PERMISSIONS))
const readonlyCan = createPermissionSet([
  EDU_PERMISSIONS.ADMISSION_READ,
  EDU_PERMISSIONS.STUDENT_READ,
  EDU_PERMISSIONS.ACADEMIC_READ,
  EDU_PERMISSIONS.FIN_READ
])

describe('导航权限', () => {
  it('只读视角可见四域入口但没有写操作', () => {
    const tabs = visibleTabs(readonlyCan.values)
    expect(tabs.map(tab => tab.group)).toEqual(
      expect.arrayContaining(['admission', 'student', 'academic', 'finance'])
    )
    expect(tabs.find(tab => tab.key === 'finance-bill-batch')).toBeUndefined()
    expect(canOpenTab(readonlyCan.values, 'student-roster')).toBe(true)
    expect(canOpenTab([], 'student-roster')).toBe(false)
  })

  it('任课教师看不到收费入口', () => {
    const tabs = visibleTabs(PERSONA_MAP.teacher.permissions)
    expect(tabs.some(tab => tab.group === 'finance')).toBe(false)
    expect(tabs.some(tab => tab.group === 'academic')).toBe(true)
  })
})

describe('招生动作门禁', () => {
  it('仅草稿计划可发布，已发布计划可关闭', () => {
    expect(planActionState({ status: 'DRAFT' }, adminCan.has).publish.allowed).toBe(true)
    expect(planActionState({ status: 'PUBLISHED' }, adminCan.has).publish.reason).toContain('已发布')
    expect(planActionState({ status: 'PUBLISHED' }, adminCan.has).close.allowed).toBe(true)
    expect(planActionState({ status: 'DRAFT' }, readonlyCan.has).publish.visible).toBe(false)
  })

  it('终态报名不可审核或取消', () => {
    expect(applicationActionState({ status: 'SUBMITTED' }, adminCan.has).review.allowed).toBe(true)
    expect(applicationActionState({ status: 'CHECKED_IN' }, adminCan.has).review.allowed).toBe(false)
    expect(applicationActionState({ status: 'CHECKED_IN' }, adminCan.has).cancel.allowed).toBe(false)
  })

  it('录取确认与撤回按状态与权限区分', () => {
    expect(offerActionState({ status: 'ISSUED' }, adminCan.has).confirm.allowed).toBe(true)
    expect(offerActionState({ status: 'ACCEPTED' }, adminCan.has).confirm.allowed).toBe(false)
    expect(offerActionState({ status: 'ACCEPTED' }, adminCan.has).revoke.allowed).toBe(true)
    expect(offerActionState({ status: 'ISSUED' }, readonlyCan.has).confirm.visible).toBe(false)
  })
})

describe('学籍与教务门禁', () => {
  it('学期注册拦截非在籍、已注册与欠费由服务端另行校验', () => {
    expect(termRegisterState({ status: 'ENROLLED', registrationStatus: 'UNREGISTERED' }, adminCan.has).allowed).toBe(true)
    expect(termRegisterState({ status: 'SUSPENDED', registrationStatus: 'UNREGISTERED' }, adminCan.has).allowed).toBe(false)
    expect(termRegisterState({ status: 'ENROLLED', registrationStatus: 'REGISTERED' }, adminCan.has).allowed).toBe(false)
    expect(termRegisterState({ status: 'ENROLLED', registrationStatus: 'UNREGISTERED' }, adminCan.has, true).reason).toContain('学期已关闭')
  })

  it('存在冲突时发布课表被拦截，EAM 未校验时给出告警', () => {
    expect(schedulePublishState([{ conflictStatus: 'DETECTED' }], adminCan.has).allowed).toBe(false)
    const skipped = schedulePublishState([{ conflictStatus: 'SKIPPED_EAM_UNAVAILABLE' }], adminCan.has)
    expect(skipped.allowed).toBe(true)
    expect(skipped.warning).toContain('人工确认')
    expect(schedulePublishState([], readonlyCan.has).visible).toBe(false)
  })

  it('已调课记录不可重复调整，学期关闭后只读', () => {
    const adjusted = scheduleActionState({ status: 'ADJUSTED', supersededBy: 'sch_new' }, adminCan.has)
    expect(adjusted.adjust.allowed).toBe(false)
    const closed = scheduleActionState({ status: 'PUBLISHED' }, adminCan.has, true)
    expect(closed.cancel.allowed).toBe(false)
  })
})

describe('收费与退费门禁', () => {
  it('退费审批、确认退回与重试按状态推进', () => {
    expect(refundActionState({ status: 'PENDING_APPROVAL' }, adminCan.has).approve.allowed).toBe(true)
    expect(refundActionState({ status: 'PENDING_APPROVAL' }, adminCan.has).confirmPaid.allowed).toBe(false)
    expect(refundActionState({ status: 'APPROVED' }, adminCan.has).confirmPaid.allowed).toBe(true)
    expect(refundActionState({ status: 'FAILED' }, adminCan.has).retry.allowed).toBe(true)
    expect(refundActionState({ status: 'APPROVED' }, readonlyCan.has).confirmPaid.visible).toBe(false)
  })

  it('已开票才能红冲，已红冲不可重复开票', () => {
    expect(invoiceActionState({ status: 'SUCCESS', receiptStatus: 'NONE' }, adminCan.has).issue.allowed).toBe(true)
    expect(invoiceActionState({ status: 'SUCCESS', receiptStatus: 'ISSUED' }, adminCan.has).issue.allowed).toBe(false)
    expect(invoiceActionState({ status: 'SUCCESS', receiptStatus: 'ISSUED' }, adminCan.has).redFlush.allowed).toBe(true)
    expect(invoiceActionState({ status: 'SUCCESS', receiptStatus: 'RED_FLUSHED' }, adminCan.has).redFlush.allowed).toBe(false)
  })
})
