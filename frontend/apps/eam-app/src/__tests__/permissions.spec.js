import { describe, expect, it } from 'vitest'
import {
  assetActionState,
  createPermissionSet,
  depreciationRunState,
  facilityBookState,
  facilityWriteState,
  inventoryWriteState,
  resolveViewMode,
  seatActionState,
  visitorActionState,
  visitorApproveState,
  visitorWriteState,
  visibleFacilityViews
} from '../permissions'

const ALL = [
  'eam:read',
  'eam:asset:write',
  'eam:asset:dispose',
  'eam:depreciation:run',
  'eam:inventory:write',
  'eam:facility:read',
  'eam:facility:write',
  'eam:visitor:read',
  'eam:visitor:write',
  'eam:visitor:write'
]

function canWith(permissions) {
  const set = createPermissionSet(permissions)
  return permission => set.has(permission)
}

describe('固定资产权限模型', () => {
  it('按权限点组合派生视图模式', () => {
    expect(resolveViewMode([])).toBe('denied')
    expect(resolveViewMode(['workbench:read'])).toBe('denied')
    expect(resolveViewMode(ALL)).toBe('full')
    expect(resolveViewMode(['eam:read', 'eam:asset:write'])).toBe('writer')
    expect(resolveViewMode(['eam:read', 'eam:asset:dispose'])).toBe('disposer')
    expect(resolveViewMode(['eam:read', 'eam:depreciation:run'])).toBe('depreciation')
    expect(resolveViewMode(['eam:read'])).toBe('readonly')
  })

  it('缺少 eam:read 时权限集不通过', () => {
    const set = createPermissionSet(['eam:asset:write'])
    expect(set.has('eam:asset:write')).toBe(true)
    expect(set.any()).toBe(true)
    expect(createPermissionSet(['hcm:read']).any()).toBe(false)
  })

  it('在库资产可领用、不可退库，处置需要处置权限', () => {
    const idle = { status: 'IDLE' }
    const state = assetActionState(idle, { can: canWith(ALL) })
    expect(state.issue.allowed).toBe(true)
    expect(state.return.allowed).toBe(false)
    expect(state.return.reason).toContain('仅在用')
    expect(state.dispose.allowed).toBe(true)
    expect(state['give-back'].allowed).toBe(false)
  })

  it('借出资产仅可归还，维修与调拨被禁用', () => {
    const borrowed = { status: 'BORROWED' }
    const state = assetActionState(borrowed, { can: canWith(ALL) })
    expect(state['give-back'].allowed).toBe(true)
    expect(state.transfer.allowed).toBe(false)
    expect(state.repair.allowed).toBe(false)
    expect(state.borrow.allowed).toBe(false)
  })

  it('缺少写权限时动作入口隐藏，仅处置权限可看到报废', () => {
    const readerState = assetActionState({ status: 'IN_USE' }, { can: canWith(['eam:read']) })
    expect(readerState.issue.visible).toBe(false)
    expect(readerState.dispose.visible).toBe(false)

    const disposer = assetActionState({ status: 'IN_USE' }, { can: canWith(['eam:read', 'eam:asset:dispose']) })
    expect(disposer.issue.visible).toBe(false)
    expect(disposer.dispose.visible).toBe(true)
    expect(disposer.dispose.allowed).toBe(true)
  })

  it('已处置资产全部动作不可用', () => {
    const state = assetActionState({ status: 'DISPOSED' }, { can: canWith(ALL) })
    Object.values(state).forEach(item => {
      expect(item.allowed).toBe(false)
      expect(item.reason).toContain('已处置')
    })
  })

  it('折旧计提受权限与已计提状态约束', () => {
    expect(depreciationRunState({ can: canWith(['eam:read']) }).visible).toBe(false)
    expect(depreciationRunState({ can: canWith(ALL), alreadyRun: true }).allowed).toBe(false)
    expect(depreciationRunState({ can: canWith(ALL), periodStatus: 'CLOSED' }).allowed).toBe(false)
    expect(depreciationRunState({ can: canWith(ALL) }).allowed).toBe(true)
  })

  it('盘点写入受权限与计划状态约束', () => {
    expect(inventoryWriteState({ can: canWith(['eam:read']) }).visible).toBe(false)
    expect(inventoryWriteState({ can: canWith(ALL), planStatus: 'COMPLETED' }).allowed).toBe(false)
    expect(inventoryWriteState({ can: canWith(ALL), planStatus: 'IN_PROGRESS' }).allowed).toBe(true)
  })

  it('设施写权限控制工位、预约、抄表与工单操作', () => {
    expect(facilityWriteState({ can: canWith(['eam:read']) }).visible).toBe(false)
    expect(facilityWriteState({ can: canWith(['eam:read']) }).reason).toContain('eam:facility:write')
    expect(facilityWriteState({ can: canWith(ALL) }).allowed).toBe(true)
  })

  it('会议室预约与取消由 eam:facility:book 单独控制', () => {
    expect(facilityBookState({ can: canWith(['eam:read', 'eam:facility:write']) }).visible).toBe(false)
    expect(facilityBookState({ can: canWith(['eam:read', 'eam:facility:write']) }).reason).toContain(
      'eam:facility:book'
    )
    expect(facilityBookState({ can: canWith(['eam:read', 'eam:facility:book']) }).allowed).toBe(true)
  })

  it('工位分配与释放按工位状态禁用并给出原因', () => {
    const vacant = seatActionState({ status: 'VACANT' }, { can: canWith(ALL) })
    expect(vacant.assign.allowed).toBe(true)
    expect(vacant.release.allowed).toBe(false)
    expect(vacant.release.reason).toContain('仅已分配')

    const occupied = seatActionState({ status: 'OCCUPIED' }, { can: canWith(ALL) })
    expect(occupied.assign.allowed).toBe(false)
    expect(occupied.assign.reason).toContain('请先释放')
    expect(occupied.release.allowed).toBe(true)

    const maintenance = seatActionState({ status: 'MAINTENANCE' }, { can: canWith(ALL) })
    expect(maintenance.assign.allowed).toBe(false)
    expect(maintenance.assign.reason).toContain('维修停用')

    const reader = seatActionState({ status: 'VACANT' }, { can: canWith(['eam:read']) })
    expect(reader.assign.visible).toBe(false)
    expect(reader.release.visible).toBe(false)
  })

  it('访客登记、审批与放行按权限点和状态派生', () => {
    expect(visitorWriteState({ can: canWith(['eam:read']) }).visible).toBe(false)
    expect(visitorApproveState({ can: canWith(['eam:read']) }).visible).toBe(false)
    expect(visitorApproveState({ can: canWith(ALL) }).allowed).toBe(true)

    const pending = visitorActionState({ status: 'PENDING' }, { can: canWith(ALL) })
    expect(pending.approve.visible).toBe(true)
    expect(pending.checkIn.visible).toBe(false)

    const approved = visitorActionState({ status: 'APPROVED' }, { can: canWith(ALL) })
    expect(approved.checkIn.allowed).toBe(true)
    expect(approved.approve.visible).toBe(false)

    const readOnly = visitorActionState(
      { status: 'PENDING' },
      { can: canWith(['eam:read', 'eam:visitor:read']) }
    )
    expect(readOnly.approve.visible).toBe(false)
    expect(readOnly.cancel.visible).toBe(false)
    expect(readOnly.approve.reason).toContain('eam:visitor:write')
  })

  it('设施页签按 eam:facility:read 与 eam:visitor:read 过滤', () => {
    const facilityOnly = visibleFacilityViews(['eam:facility:read']).map(item => item.key)
    expect(facilityOnly).toContain('space')
    expect(facilityOnly).not.toContain('visitor')

    const withVisitor = visibleFacilityViews([
      'eam:facility:read',
      'eam:visitor:read'
    ]).map(item => item.key)
    expect(withVisitor).toContain('visitor')
    expect(visibleFacilityViews(['eam:read'])).toHaveLength(0)
  })
})
