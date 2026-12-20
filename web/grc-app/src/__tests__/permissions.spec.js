import { describe, expect, it } from 'vitest'
import {
  auditIssueActionState,
  auditPlanActionState,
  contractActionState,
  createPermissionSet,
  editState,
  isExpiring,
  legalCaseActionState,
  resolveViewMode,
  whistleActionState
} from '../permissions'
import { GRC_PERMISSIONS } from '../constants'

const FULL = [
  GRC_PERMISSIONS.READ,
  GRC_PERMISSIONS.CONTRACT_WRITE,
  GRC_PERMISSIONS.CONTRACT_APPROVE,
  GRC_PERMISSIONS.CONTRACT_SIGN,
  GRC_PERMISSIONS.CONTRACT_ARCHIVE,
  GRC_PERMISSIONS.LEGAL_READ,
  GRC_PERMISSIONS.LEGAL_WRITE,
  GRC_PERMISSIONS.LEGAL_CLOSE,
  GRC_PERMISSIONS.AUDIT_READ,
  GRC_PERMISSIONS.AUDIT_WRITE,
  GRC_PERMISSIONS.AUDIT_EXECUTE
]

describe('合同权限与动作可用性', () => {
  it('没有 grc:read 时整应用拒绝访问', () => {
    expect(resolveViewMode([])).toBe('denied')
    expect(createPermissionSet([]).any()).toBe(false)
    expect(resolveViewMode(FULL)).toBe('full')
    expect(resolveViewMode([GRC_PERMISSIONS.READ, GRC_PERMISSIONS.CONTRACT_WRITE])).toBe('owner')
  })

  it('仅法务或仅审计权限时整应用仍可访问，且只派生对应视角', () => {
    expect(resolveViewMode([GRC_PERMISSIONS.LEGAL_READ, GRC_PERMISSIONS.LEGAL_WRITE])).toBe('legal')
    expect(resolveViewMode([GRC_PERMISSIONS.AUDIT_READ, GRC_PERMISSIONS.AUDIT_WRITE])).toBe('audit')
    expect(resolveViewMode([GRC_PERMISSIONS.AUDIT_WRITE])).toBe('audit')
  })

  it('域通配与写权限隐含同域读取权限', () => {
    const can = createPermissionSet(['grc:legal:*'])
    expect(can.has(GRC_PERMISSIONS.LEGAL_READ)).toBe(true)
    expect(can.has(GRC_PERMISSIONS.LEGAL_WRITE)).toBe(true)
    expect(can.has(GRC_PERMISSIONS.AUDIT_READ)).toBe(false)

    const audit = createPermissionSet([GRC_PERMISSIONS.AUDIT_WRITE])
    expect(audit.has(GRC_PERMISSIONS.AUDIT_READ)).toBe(true)
  })

  it('待审批合同仅审批动作可用，签署动作禁用并给出原因', () => {
    const can = permission => FULL.includes(permission)
    const state = contractActionState({ status: 'PENDING_APPROVAL' }, { can })
    expect(state.approve).toEqual({ visible: true, allowed: true, reason: '' })
    expect(state.sign.visible).toBe(true)
    expect(state.sign.allowed).toBe(false)
    expect(state.sign.reason).toContain('仅待签署合同可签署')
    expect(state.change.allowed).toBe(false)
  })

  it('执行中合同可变更、续签与归档，终止后仅可归档', () => {
    const can = permission => FULL.includes(permission)
    const active = contractActionState({ status: 'ACTIVE' }, { can })
    expect(active.change.allowed).toBe(true)
    expect(active.renew.allowed).toBe(true)
    expect(active.archive.allowed).toBe(true)

    const terminated = contractActionState({ status: 'TERMINATED' }, { can })
    expect(terminated.archive.allowed).toBe(true)
    expect(terminated.change.allowed).toBe(false)
  })

  it('无对应权限的动作直接隐藏', () => {
    const can = permission => permission === GRC_PERMISSIONS.READ
    const state = contractActionState({ status: 'PENDING_APPROVAL' }, { can })
    expect(state.approve.visible).toBe(false)
    expect(state.approve.reason).toContain('grc:contract:approve')
    expect(state.sign.visible).toBe(false)
  })

  it('仅草稿或已驳回合同可编辑', () => {
    const can = permission => permission === GRC_PERMISSIONS.CONTRACT_WRITE
    expect(editState({ status: 'DRAFT' }, { can }).allowed).toBe(true)
    expect(editState({ status: 'ACTIVE' }, { can }).allowed).toBe(false)
    expect(editState(null, { can }).allowed).toBe(true)
    expect(editState(null, { can: () => false }).visible).toBe(false)
  })

  it('执行中且 30 天内到期属于即将到期', () => {
    const soon = new Date()
    soon.setDate(soon.getDate() + 5)
    const expireDate = soon.toISOString().slice(0, 10)
    expect(isExpiring({ status: 'ACTIVE', expireDate }, 30)).toBe(true)
    expect(isExpiring({ status: 'DRAFT', expireDate }, 30)).toBe(false)
  })

  it('案件阶段只能向前推进，结案后禁用并说明原因', () => {
    const can = permission => permission === GRC_PERMISSIONS.LEGAL_WRITE
    const inProgress = legalCaseActionState({ stage: 'EVIDENCE' }, { can })
    expect(inProgress.advance.allowed).toBe(true)
    expect(inProgress.nextStage).toBe('FIRST_HEARING')
    expect(inProgress.nextStageLabel).toBe('一审开庭')

    const closed = legalCaseActionState({ stage: 'CLOSED' }, { can })
    expect(closed.advance.allowed).toBe(false)
    expect(closed.advance.visible).toBe(true)
    expect(closed.advance.reason).toContain('不可继续推进')

    const readonly = legalCaseActionState({ stage: 'EVIDENCE' }, { can: () => false })
    expect(readonly.advance.visible).toBe(false)
    expect(readonly.advance.reason).toContain('grc:legal:write')

    // 结案阶段（下一阶段 CLOSED）需 grc:legal:close，仅有写权限时按钮隐藏
    const closingWrite = legalCaseActionState({ stage: 'ENFORCEMENT' }, { can })
    expect(closingWrite.nextStage).toBe('CLOSED')
    expect(closingWrite.advance.visible).toBe(false)
    expect(closingWrite.advance.reason).toContain('grc:legal:close')

    const closing = legalCaseActionState(
      { stage: 'ENFORCEMENT' },
      { can: permission => permission === GRC_PERMISSIONS.LEGAL_CLOSE }
    )
    expect(closing.advance.allowed).toBe(true)
  })

  it('审计计划与举报调查按流程推进，关闭后禁用', () => {
    const can = permission => permission === GRC_PERMISSIONS.AUDIT_EXECUTE
    const plan = auditPlanActionState({ status: 'APPROVED' }, { can })
    expect(plan.advance.allowed).toBe(true)
    expect(plan.nextStatus).toBe('IN_PROGRESS')
    expect(auditPlanActionState({ status: 'CLOSED' }, { can }).advance.allowed).toBe(false)

    const writeOnly = auditPlanActionState(
      { status: 'APPROVED' },
      { can: permission => permission === GRC_PERMISSIONS.AUDIT_WRITE }
    )
    expect(writeOnly.advance.visible).toBe(false)
    expect(writeOnly.advance.reason).toContain('grc:audit:execute')

    const whistle = whistleActionState({ status: 'RECEIVED' }, { can })
    expect(whistle.advance.allowed).toBe(true)
    expect(whistleActionState({ status: 'DISMISSED' }, { can }).advance.allowed).toBe(false)
  })

  it('审计问题关闭后整改动作禁用并给出原因', () => {
    const can = permission => permission === GRC_PERMISSIONS.AUDIT_EXECUTE
    expect(auditIssueActionState({ status: 'RECTIFYING' }, { can }).rectify.allowed).toBe(true)
    const closed = auditIssueActionState({ status: 'CLOSED' }, { can })
    expect(closed.rectify.allowed).toBe(false)
    expect(closed.rectify.reason).toContain('无需继续整改')
  })
})
