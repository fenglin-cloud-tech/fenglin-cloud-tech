import { describe, expect, it } from 'vitest'
import { resolveAttendanceScope, resolveViewMode } from '../permissions'

describe('考勤权限派生', () => {
  it('按 att:* 权限点区分员工、经理与 HR 视图', () => {
    expect(resolveAttendanceScope(['att:read', 'att:clock'])).toBe('employee')
    expect(resolveAttendanceScope(['att:read', 'att:clock', 'att:leave:approve'])).toBe('manager')
    expect(resolveAttendanceScope(['att:read', 'att:schedule:write'])).toBe('hr')
    expect(resolveAttendanceScope(['att:read', 'att:summary:close'])).toBe('hr')
  })

  it('组织人事视图模式保持原有判定', () => {
    expect(resolveViewMode(['hcm:read', 'hcm:employee:write', 'hcm:org:write'])).toBe('admin')
    expect(resolveViewMode(['hcm:read', 'hcm:employee:write'])).toBe('manager')
    expect(resolveViewMode(['hcm:read'])).toBe('self')
    expect(resolveViewMode([])).toBe('denied')
  })
})
