import { describe, expect, it } from 'vitest'
import {
  changeActionStates,
  createPermissionSet,
  findPersona,
  missingPermissionNotes,
  projectActionStates,
  resolveViewMode,
  taskActionStates,
  timesheetActionStates
} from './permissions'
import { PERSONAS, PM_PERMISSIONS } from './constants'

const ALL = Object.values(PM_PERMISSIONS)

describe('项目域权限视图', () => {
  it('没有任何 pm:* 权限时返回 denied', () => {
    expect(resolveViewMode([])).toBe('denied')
    expect(resolveViewMode(['crm:account:read', 'scm:purchase:read'])).toBe('denied')
  })

  it('仅读权限为 readonly，含写权限为 operator，全量为 full', () => {
    expect(resolveViewMode([
      PM_PERMISSIONS.PROJECT_READ,
      PM_PERMISSIONS.TASK_READ,
      PM_PERMISSIONS.TIMESHEET_READ,
      PM_PERMISSIONS.COST_READ,
      PM_PERMISSIONS.REVENUE_READ
    ])).toBe('readonly')
    expect(resolveViewMode([PM_PERMISSIONS.PROJECT_READ, PM_PERMISSIONS.PROJECT_WRITE]))
      .toBe('operator')
    expect(resolveViewMode(ALL)).toBe('full')
  })

  it('支持域通配 pm:cost:* 与全局通配 pm:*', () => {
    const costWildcard = createPermissionSet(['pm:cost:*'])
    expect(costWildcard.has(PM_PERMISSIONS.COST_READ)).toBe(true)
    expect(costWildcard.has(PM_PERMISSIONS.COST_WRITE)).toBe(true)
    expect(costWildcard.has(PM_PERMISSIONS.PROJECT_READ)).toBe(false)

    const allWildcard = createPermissionSet(['pm:*'])
    expect(allWildcard.has(PM_PERMISSIONS.REVENUE_WRITE)).toBe(true)
    expect(allWildcard.has('pm:timesheet:approve')).toBe(true)
  })

  it('立项动作按权限与状态双重判定，缺少权限时给出权限点原因', () => {
    const reader = createPermissionSet([PM_PERMISSIONS.PROJECT_READ])
    const hidden = projectActionStates({ status: 'PENDING_APPROVAL' }, { permissionSet: reader })
    expect(hidden.create.visible).toBe(false)
    expect(hidden.create.reason).toContain('pm:project:write')
    expect(hidden.approve.visible).toBe(false)

    const director = createPermissionSet(ALL)
    const pending = projectActionStates({ status: 'PENDING_APPROVAL' }, { permissionSet: director })
    expect(pending.approve.visible).toBe(true)
    expect(pending.approve.allowed).toBe(true)
    expect(pending.submit.allowed).toBe(false)
    expect(pending.submit.reason).toContain('草稿或已驳回')

    const closed = projectActionStates({ status: 'CLOSED' }, { permissionSet: director })
    expect(closed.edit.allowed).toBe(false)
    expect(closed.charter.allowed).toBe(false)
  })

  it('任务与工时动作受状态约束', () => {
    const manager = createPermissionSet([PM_PERMISSIONS.TASK_WRITE, PM_PERMISSIONS.TIMESHEET_WRITE, PM_PERMISSIONS.TIMESHEET_APPROVE])
    const done = taskActionStates({ status: 'DONE' }, { permissionSet: manager })
    expect(done.edit.allowed).toBe(false)
    expect(done.move.allowed).toBe(false)

    const approval = timesheetActionStates({ status: 'SUBMITTED' }, { permissionSet: manager })
    expect(approval.approve.allowed).toBe(true)
    expect(approval.submit.allowed).toBe(false)
  })

  it('变更审批缺少权限时隐藏入口', () => {
    const reader = createPermissionSet([PM_PERMISSIONS.PROJECT_READ])
    const states = changeActionStates({ status: 'PENDING' }, { permissionSet: reader })
    expect(states.create.visible).toBe(false)
    expect(states.approve.visible).toBe(false)
    const notes = missingPermissionNotes(reader, [PM_PERMISSIONS.PROJECT_APPROVE])
    expect(notes[0].permission).toBe('pm:project:approve')
  })

  it('演示视角完整覆盖五个角色', () => {
    expect(PERSONAS).toHaveLength(5)
    expect(findPersona('engineer').permissions).not.toContain(PM_PERMISSIONS.PROJECT_APPROVE)
    expect(findPersona('unknown').key).toBe('director')
  })
})
