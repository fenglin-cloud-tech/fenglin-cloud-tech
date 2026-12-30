import { describe, expect, it } from 'vitest'
import {
  canAccessTab,
  createPermissionSet,
  findPersona,
  personaByPermissions,
  resolveViewMode
} from '../permissions'

describe('薪酬权限模型', () => {
  it('仅有工资条权限时进入员工自助模式', () => {
    const permissions = ['pay:payslip:read']
    expect(resolveViewMode(permissions)).toBe('self')
    expect(canAccessTab(permissions, 'payslips')).toBe(true)
    expect(canAccessTab(permissions, 'dashboard')).toBe(false)
    expect(canAccessTab(permissions, 'payroll')).toBe(false)
  })

  it('拥有 pay:read 时进入完整工作台', () => {
    const permissions = ['pay:read', 'pay:payslip:read', 'pay:tax:read']
    expect(resolveViewMode(permissions)).toBe('full')
    expect(canAccessTab(permissions, 'profiles')).toBe(true)
    expect(canAccessTab(permissions, 'config')).toBe(true)
    expect(canAccessTab(permissions, 'tax')).toBe(true)
    // 算薪向导需要独立权限点
    expect(canAccessTab(permissions, 'wizard')).toBe(false)
  })

  it('没有任何薪酬权限时拒绝访问', () => {
    expect(resolveViewMode([])).toBe('denied')
    expect(canAccessTab([], 'payslips')).toBe(false)
  })

  it('按权限点匹配最接近的演示视角', () => {
    expect(personaByPermissions(['pay:payslip:read']).key).toBe('employee')
    expect(personaByPermissions(['pay:read', 'pay:salary:write', 'pay:payslip:read']).key).toBe('hr')
    expect(findPersona('manager').permissions).toContain('pay:payroll:approve')
    expect(createPermissionSet(['pay:read']).has('pay:read')).toBe(true)
  })
})
