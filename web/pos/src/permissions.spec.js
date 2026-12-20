import { describe, expect, it } from 'vitest'
import {
  POS_PERMISSIONS,
  cashierActionStates,
  createPermissionSet,
  missingPermissionNotes,
  omniActionStates,
  personaByPermissions,
  promoActionStates,
  resolveViewMode,
  retailActionStates,
  stockActionStates
} from './permissions'

describe('createPermissionSet · 权限点与通配', () => {
  it('支持全局通配与域通配', () => {
    const can = createPermissionSet(['*'])
    expect(can.has(POS_PERMISSIONS.POS_CHECKOUT)).toBe(true)
    expect(can.has('crm:anything:read')).toBe(true)
  })

  it('仅匹配同域通配，不越权到其他域', () => {
    const can = createPermissionSet(['crm:pos:*'])
    expect(can.has('crm:pos:refund')).toBe(true)
    expect(can.has('crm:omni:read')).toBe(false)
  })

  it('精确权限点生效', () => {
    const can = createPermissionSet(['crm:retail:read', 'crm:pos:read'])
    expect(can.has('crm:pos:read')).toBe(true)
    expect(can.has('crm:pos:write')).toBe(false)
    expect(can.has('')).toBe(false)
  })
})

describe('resolveViewMode · 控制视图', () => {
  it('无零售域权限时拒绝访问', () => {
    expect(resolveViewMode([])).toBe('denied')
    expect(resolveViewMode(['scm:product:read'])).toBe('denied')
  })

  it('仅读权限为只读视图', () => {
    expect(resolveViewMode(['crm:pos:read', 'crm:inventory:read'])).toBe('readonly')
  })

  it('含写权限为操作视图，全模块 + 写权限为完整视图', () => {
    expect(resolveViewMode(['crm:pos:read', 'crm:pos:write'])).toBe('operator')
    expect(resolveViewMode(['crm:*'])).toBe('full')
  })
})

describe('动作状态 · 权限与业务状态双校验', () => {
  const manager = createPermissionSet(Object.values(POS_PERMISSIONS))
  const viewer = createPermissionSet(['crm:pos:read', 'crm:retail:read', 'crm:inventory:read'])

  it('无开班权限时入口不可见', () => {
    const actions = cashierActionStates({ register: { status: 'ACTIVE' }, permissionSet: viewer })
    expect(actions.openShift.visible).toBe(false)
    expect(actions.openShift.reason).toContain('crm:retail:write')
  })

  it('已有当班班次时开班禁用并给出原因', () => {
    const actions = cashierActionStates({
      shift: { status: 'OPEN' },
      register: { status: 'ACTIVE' },
      permissionSet: manager
    })
    expect(actions.openShift.visible).toBe(true)
    expect(actions.openShift.allowed).toBe(false)
    expect(actions.openShift.reason).toContain('已有当班班次')
  })

  it('待支付订单可收款、已支付订单可退货', () => {
    const pending = cashierActionStates({ order: { status: 'PENDING_PAYMENT' }, permissionSet: manager })
    expect(pending.checkout.allowed).toBe(true)
    expect(pending.refund.allowed).toBe(false)
    const paid = cashierActionStates({ order: { status: 'PARTIALLY_REFUNDED' }, permissionSet: manager })
    expect(paid.refund.allowed).toBe(true)
    expect(paid.checkout.allowed).toBe(false)
  })

  it('全渠道路由与拆单仅对已接单订单开放', () => {
    expect(omniActionStates({ status: 'ACCEPTED' }, { permissionSet: manager }).route.allowed).toBe(true)
    expect(omniActionStates({ status: 'ROUTED' }, { permissionSet: manager }).route.allowed).toBe(false)
    expect(omniActionStates({ status: 'ACCEPTED' }, { permissionSet: viewer }).split.visible).toBe(false)
  })

  it('发货与备货需要存在对应履约单', () => {
    const routed = omniActionStates({
      status: 'ROUTED',
      fulfillments: [{ type: 'SHIP', status: 'RESERVED' }]
    }, { permissionSet: manager })
    expect(routed.ship.allowed).toBe(true)
    expect(routed.readyPickup.allowed).toBe(false)

    const split = omniActionStates({
      status: 'SPLIT',
      splits: [{ fulfillments: [{ type: 'PICKUP', status: 'RESERVED' }] }]
    }, { permissionSet: manager })
    expect(split.readyPickup.allowed).toBe(true)
    expect(split.ship.allowed).toBe(false)
  })

  it('促销与库存动作按权限点显隐', () => {
    expect(promoActionStates({ permissionSet: viewer }).create.visible).toBe(false)
    expect(retailActionStates({ permissionSet: viewer }).createStore.visible).toBe(false)
    expect(stockActionStates({ permissionSet: viewer }).confirm.visible).toBe(false)
  })

  it('缺失权限说明用于权限提示条', () => {
    const notes = missingPermissionNotes(viewer, ['crm:pos:refund', 'crm:inventory:write'])
    expect(notes.map(item => item.permission)).toEqual(['crm:pos:refund', 'crm:inventory:write'])
    expect(notes[0].label).toContain('退货')
  })
})

describe('personaByPermissions', () => {
  it('按交集最多的演示视角反查', () => {
    expect(personaByPermissions([
      POS_PERMISSIONS.POS_READ,
      POS_PERMISSIONS.POS_WRITE,
      POS_PERMISSIONS.POS_CHECKOUT,
      POS_PERMISSIONS.POS_REFUND,
      POS_PERMISSIONS.POS_SHIFT
    ]).key).toBe('cashier')
  })
})
