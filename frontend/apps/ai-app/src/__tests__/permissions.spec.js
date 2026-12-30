import { describe, expect, it } from 'vitest'
import {
  AI_PERMISSIONS,
  ALL_AI_PERMISSIONS,
  MODULES,
  PERSONAS
} from '../constants'
import {
  auditActionStates,
  createPermissionSet,
  findPersona,
  forecastActionStates,
  personaByPermissions,
  resolveViewMode,
  riskFollowUpState,
  visibleModules
} from '../permissions'

describe('智能域权限模型', () => {
  it('精确权限、域通配与全局通配均可命中', () => {
    const exact = createPermissionSet([AI_PERMISSIONS.RISK_READ])
    expect(exact.has(AI_PERMISSIONS.RISK_READ)).toBe(true)
    expect(exact.has(AI_PERMISSIONS.AUDIT_READ)).toBe(false)
    expect(exact.any()).toBe(true)

    const domain = createPermissionSet(['ai:audit:*'])
    expect(domain.has(AI_PERMISSIONS.AUDIT_READ)).toBe(true)
    expect(domain.has(AI_PERMISSIONS.AUDIT_REVIEW)).toBe(true)
    expect(domain.has(AI_PERMISSIONS.RISK_READ)).toBe(false)

    const all = createPermissionSet(['*'])
    expect(all.has(AI_PERMISSIONS.FORECAST_RUN)).toBe(true)
    expect(all.readCount()).toBe(MODULES.length)

    const none = createPermissionSet([])
    expect(none.any()).toBe(false)
  })

  it('页签严格按 read / ask 权限点过滤', () => {
    expect(visibleModules(createPermissionSet([AI_PERMISSIONS.RISK_READ])).map(item => item.key))
      .toEqual(['risk'])

    expect(visibleModules(createPermissionSet([
      AI_PERMISSIONS.FORECAST_READ,
      AI_PERMISSIONS.FORECAST_RUN,
      AI_PERMISSIONS.AUDIT_READ,
      AI_PERMISSIONS.ASSISTANT_ASK
    ])).map(item => item.key)).toEqual(['forecast', 'audit', 'assistant'])

    expect(visibleModules(createPermissionSet([]))).toEqual([])
  })

  it('视图模式按读权限与动作权限派生', () => {
    expect(resolveViewMode([])).toBe('denied')
    expect(resolveViewMode([AI_PERMISSIONS.FORECAST_READ])).toBe('readonly')
    expect(resolveViewMode([AI_PERMISSIONS.FORECAST_READ, AI_PERMISSIONS.FORECAST_RUN])).toBe('operator')
    expect(resolveViewMode(ALL_AI_PERMISSIONS)).toBe('full')
  })

  it('预测重算缺 ai:forecast:run 时禁用并说明权限点', () => {
    const denied = forecastActionStates({
      permissionSet: createPermissionSet([AI_PERMISSIONS.FORECAST_READ])
    })
    expect(denied.run.allowed).toBe(false)
    expect(denied.run.visible).toBe(false)
    expect(denied.run.reason).toContain('ai:forecast:run')

    const allowed = forecastActionStates({
      permissionSet: createPermissionSet([AI_PERMISSIONS.FORECAST_RUN])
    })
    expect(allowed.run.allowed).toBe(true)

    const busy = forecastActionStates({
      permissionSet: createPermissionSet([AI_PERMISSIONS.FORECAST_RUN]),
      busy: true
    })
    expect(busy.run.allowed).toBe(false)
    expect(busy.run.reason).toContain('正在运行')
  })

  it('审单复核缺 ai:audit:review 时禁用，完成复核后不可重复处理', () => {
    const readOnly = auditActionStates({
      permissionSet: createPermissionSet([AI_PERMISSIONS.AUDIT_READ]),
      ticket: { status: 'PENDING' },
      selectedCount: 2
    })
    expect(readOnly.approve.allowed).toBe(false)
    expect(readOnly.return.allowed).toBe(false)
    expect(readOnly.escalate.allowed).toBe(false)
    expect(readOnly.batch.allowed).toBe(false)
    expect(readOnly.batch.reason).toContain('ai:audit:review')

    const reviewer = auditActionStates({
      permissionSet: createPermissionSet([AI_PERMISSIONS.AUDIT_REVIEW]),
      ticket: { status: 'APPROVED' },
      selectedCount: 0
    })
    expect(reviewer.approve.allowed).toBe(false)
    expect(reviewer.approve.reason).toContain('已完成复核')
    expect(reviewer.batch.allowed).toBe(false)
    expect(reviewer.batch.reason).toContain('勾选')

    const pending = auditActionStates({
      permissionSet: createPermissionSet([AI_PERMISSIONS.AUDIT_REVIEW]),
      ticket: { status: 'PENDING' },
      selectedCount: 3
    })
    expect(pending.approve.allowed).toBe(true)
    expect(pending.batch.allowed).toBe(true)
  })

  it('风险跟进在风险项关闭后禁用', () => {
    expect(riskFollowUpState({ customer: { status: 'OPEN' } }).allowed).toBe(true)
    const closed = riskFollowUpState({ customer: { status: 'RESOLVED' } })
    expect(closed.allowed).toBe(false)
    expect(closed.reason).toContain('风险已关闭')
  })

  it('演示视角与按权限反查保持稳定', () => {
    expect(findPersona('auditor').permissions).toContain(AI_PERMISSIONS.AUDIT_REVIEW)
    expect(PERSONAS.find(item => item.key === 'none').permissions).toEqual([])
    expect(personaByPermissions(ALL_AI_PERMISSIONS).key).toBe('analyst')
    expect(personaByPermissions([]).key).toBe('none')
  })
})
