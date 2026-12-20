import { describe, expect, it } from 'vitest'
import { createPermissionSet, granted, personaByPermissions } from '../permissions'
import { OAC_PERMISSIONS } from '../constants'

describe('行政服务通配权限', () => {
  it('oac:admin:* 授予行政服务全部权限点', () => {
    const set = createPermissionSet(['oac:admin:*'])

    expect(granted(set, OAC_PERMISSIONS.ADMIN_READ)).toBe(true)
    expect(granted(set, OAC_PERMISSIONS.ADMIN_WRITE)).toBe(true)
    expect(granted(set, OAC_PERMISSIONS.ADMIN_APPROVE)).toBe(true)
    // 通配不越界到其他命名空间
    expect(granted(set, OAC_PERMISSIONS.READ)).toBe(false)
  })

  it('oac:* 通配授予全部协同办公权限点', () => {
    const set = createPermissionSet(['oac:*'])

    expect(granted(set, OAC_PERMISSIONS.READ)).toBe(true)
    expect(granted(set, OAC_PERMISSIONS.ADMIN_APPROVE)).toBe(true)
    expect(granted(set, OAC_PERMISSIONS.KNOWLEDGE_REVIEW)).toBe(true)
    expect(granted(set, 'pay:read')).toBe(false)
  })

  it('精确权限点不做通配推断', () => {
    const set = createPermissionSet([OAC_PERMISSIONS.ADMIN_READ])

    expect(granted(set, OAC_PERMISSIONS.ADMIN_READ)).toBe(true)
    expect(granted(set, OAC_PERMISSIONS.ADMIN_WRITE)).toBe(false)
  })

  it('通配权限参与演示视角反推', () => {
    // oac:admin:* 只覆盖行政命名空间，最接近行政专员视角
    expect(personaByPermissions(['oac:admin:*']).key).toBe('adminops')
  })
})
