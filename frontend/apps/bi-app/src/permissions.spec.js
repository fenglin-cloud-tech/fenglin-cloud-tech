import { describe, expect, it } from 'vitest'
import {
  createPermissionSet,
  dashboardActionStates,
  missingPermissionNotes,
  reportActionStates,
  resolveViewMode
} from './permissions'
import { BI_PERMISSIONS } from './constants'

describe('数据域权限集合', () => {
  it('精确权限点与域通配均可命中', () => {
    const exact = createPermissionSet([BI_PERMISSIONS.REPORT_READ])
    expect(exact.has(BI_PERMISSIONS.REPORT_READ)).toBe(true)
    expect(exact.has(BI_PERMISSIONS.REPORT_WRITE)).toBe(false)

    const wildcard = createPermissionSet(['bi:report:*'])
    expect(wildcard.has(BI_PERMISSIONS.REPORT_READ)).toBe(true)
    expect(wildcard.has('bi:report:export')).toBe(true)
    expect(wildcard.has(BI_PERMISSIONS.METRIC_READ)).toBe(false)

    const global = createPermissionSet(['bi:*'])
    expect(global.has(BI_PERMISSIONS.ASSET_READ)).toBe(true)
  })

  it('无权限 / 只读 / 操作 / 完整视图判定', () => {
    expect(resolveViewMode([])).toBe('denied')
    expect(resolveViewMode([BI_PERMISSIONS.DASHBOARD_READ, BI_PERMISSIONS.REPORT_READ])).toBe('readonly')
    expect(resolveViewMode([
      BI_PERMISSIONS.DASHBOARD_READ,
      BI_PERMISSIONS.REPORT_READ,
      BI_PERMISSIONS.REPORT_WRITE
    ])).toBe('operator')
    expect(resolveViewMode(['bi:*'])).toBe('full')
  })

  it('缺失权限时动作隐藏并给出原因', () => {
    const permissionSet = createPermissionSet([BI_PERMISSIONS.REPORT_READ])
    const states = reportActionStates({ permissionSet })
    expect(states.save.visible).toBe(false)
    expect(states.save.reason).toContain('bi:report:write')
    // 导出复用读权限，订阅复用写权限（契约未单列 export/subscribe 权限点）
    expect(states.export.allowed).toBe(true)
    expect(states.subscribe.visible).toBe(false)
  })

  it('驾驶舱已发布时发布按钮禁用并说明原因', () => {
    const permissionSet = createPermissionSet(['bi:dashboard:*'])
    const states = dashboardActionStates({ status: 'PUBLISHED' }, { permissionSet })
    expect(states.publish.visible).toBe(true)
    expect(states.publish.allowed).toBe(false)
    expect(states.publish.reason).toContain('已发布')
    expect(states.refresh.allowed).toBe(true)
  })

  it('权限说明条只列出缺失的权限', () => {
    const permissionSet = createPermissionSet([BI_PERMISSIONS.REPORT_READ])
    const notes = missingPermissionNotes(permissionSet, [
      BI_PERMISSIONS.REPORT_WRITE,
      BI_PERMISSIONS.METRIC_WRITE
    ])
    expect(notes.map(item => item.permission)).toEqual([
      BI_PERMISSIONS.REPORT_WRITE,
      BI_PERMISSIONS.METRIC_WRITE
    ])
  })
})
