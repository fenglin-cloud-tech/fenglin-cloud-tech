import { describe, expect, it } from 'vitest'
import {
  actionState,
  createPermissionSet,
  dispatchActionStates,
  findPersona,
  orderActionStates,
  personaByPermissions,
  resolveViewMode
} from './permissions'
import { PERSONAS, TMS_PERMISSIONS } from './constants'

describe('权限集合与后端细分权限码兼容', () => {
  it('仅有后端细分读权限时，契约读权限仍成立', () => {
    const can = createPermissionSet(['scm:tms:order:read'])
    expect(can.has(TMS_PERMISSIONS.TMS_READ)).toBe(true)
    expect(can.has(TMS_PERMISSIONS.TRACK_READ)).toBe(false)
    expect(can.has(TMS_PERMISSIONS.ORDER_WRITE)).toBe(false)
  })

  it('契约权限不会隐式放大为写权限', () => {
    const can = createPermissionSet(['scm:tms:read'])
    expect(can.has(TMS_PERMISSIONS.TMS_READ)).toBe(true)
    expect(can.has(TMS_PERMISSIONS.ORDER_WRITE)).toBe(false)
    expect(can.has(TMS_PERMISSIONS.DISPATCH_WRITE)).toBe(false)
  })

  it('运费会计可读计费并执行计算/对账，但不可派车', () => {
    const can = createPermissionSet(findPersona('freight').permissions)
    expect(can.has(TMS_PERMISSIONS.FREIGHT_READ)).toBe(true)
    expect(can.has(TMS_PERMISSIONS.FREIGHT_CALC)).toBe(true)
    expect(can.has(TMS_PERMISSIONS.FREIGHT_RECONCILE)).toBe(true)
    expect(can.has(TMS_PERMISSIONS.DISPATCH_WRITE)).toBe(false)
  })
})

describe('视图模式与动作状态', () => {
  it('识别 full / operator / readonly / denied', () => {
    expect(resolveViewMode(Object.values(TMS_PERMISSIONS))).toBe('full')
    expect(resolveViewMode(['scm:tms:read', 'scm:tms:order:write', 'scm:freight:read'])).toBe('operator')
    expect(resolveViewMode(['scm:tms:read', 'scm:tms:track:read'])).toBe('readonly')
    expect(resolveViewMode([])).toBe('denied')
  })

  it('缺少权限时动作不渲染；状态不满足时渲染但禁用并给出原因', () => {
    const readOnly = createPermissionSet(['scm:tms:read'])
    const draft = orderActionStates({ status: 'DRAFT' }, { can: readOnly.has })
    expect(draft.submit.visible).toBe(false)
    expect(draft.confirm.visible).toBe(false)

    const writer = createPermissionSet(['scm:tms:read', 'scm:tms:order:write'])
    const confirmed = orderActionStates({ status: 'CONFIRMED' }, { can: writer.has })
    expect(confirmed.submit.visible).toBe(true)
    expect(confirmed.submit.allowed).toBe(false)
    expect(confirmed.submit.reason).toContain('草稿')
    expect(confirmed.cancel.allowed).toBe(true)
    expect(confirmed.resync.allowed).toBe(false)

    const inTransit = orderActionStates({ status: 'IN_TRANSIT' }, { can: writer.has })
    expect(inTransit.cancel.allowed).toBe(false)
    expect(inTransit.cancel.reason).toContain('不可取消')
  })

  it('派车动作区分改派权限仅持有调度派车权限的账号', () => {
    const dispatcher = createPermissionSet([
      'scm:tms:read',
      'scm:tms:dispatch:write'
    ])
    const states = dispatchActionStates({ status: 'ASSIGNED' }, { can: dispatcher.has })
    expect(states.assign.allowed).toBe(true)
    expect(states.start.allowed).toBe(true)
    expect(states.reassign.visible).toBe(false)

    const leader = createPermissionSet(['scm:tms:dispatch:reassign'])
    const leaderStates = dispatchActionStates({ status: 'ASSIGNED' }, { can: leader.has })
    expect(leaderStates.reassign.visible).toBe(true)
    expect(leaderStates.reassign.allowed).toBe(true)
    expect(leaderStates.assign.visible).toBe(false)
  })

  it('actionState 保留可见但禁用的审计语义', () => {
    const state = actionState({
      can: () => true,
      permission: 'x',
      allowed: false,
      denyReason: '当前状态不可操作'
    })
    expect(state.visible).toBe(true)
    expect(state.allowed).toBe(false)
    expect(state.reason).toBe('当前状态不可操作')
  })

  it('按权限集合匹配最接近的演示视角', () => {
    expect(personaByPermissions(findPersona('freight').permissions).key).toBe('freight')
    expect(PERSONAS.length).toBeGreaterThanOrEqual(4)
  })
})
