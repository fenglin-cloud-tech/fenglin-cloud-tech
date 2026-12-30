import { describe, expect, it } from 'vitest'
import {
  createPermissionSet,
  periodCloseState,
  resolveViewMode,
  voucherActionState
} from './permissions'

const FULL = [
  'fin:read',
  'fin:voucher:write',
  'fin:voucher:review',
  'fin:voucher:post',
  'fin:period:close',
  'fin:report:read'
]

function canWith(list) {
  const set = createPermissionSet(list)
  return permission => set.has(permission)
}

function voucher(overrides = {}) {
  return {
    id: 'vch_1',
    status: 'SUBMITTED',
    createdBy: '朱峰',
    reviewedBy: '',
    postedBy: '',
    ...overrides
  }
}

describe('财务会计权限与三权分离', () => {
  it('按权限点组合派生视图模式', () => {
    expect(resolveViewMode([])).toBe('denied')
    expect(resolveViewMode(['fin:read'])).toBe('readonly')
    expect(resolveViewMode(['fin:read', 'fin:voucher:write'])).toBe('maker')
    expect(resolveViewMode(['fin:read', 'fin:voucher:review'])).toBe('reviewer')
    expect(resolveViewMode(FULL)).toBe('full')
  })

  it('缺少权限点时操作入口不渲染', () => {
    const state = voucherActionState(voucher(), { can: canWith(['fin:read']) })
    expect(state.review.visible).toBe(false)
    expect(state.post.visible).toBe(false)
    expect(state.submit.visible).toBe(false)
  })

  it('审核人不可审核本人制单的凭证', () => {
    const state = voucherActionState(voucher(), {
      can: canWith(FULL),
      userName: '朱峰'
    })
    expect(state.review.visible).toBe(true)
    expect(state.review.allowed).toBe(false)
    expect(state.review.reason).toContain('制单人不可审核本人凭证')
  })

  it('他人待审核凭证可审核', () => {
    const state = voucherActionState(voucher(), {
      can: canWith(FULL),
      userName: '林清'
    })
    expect(state.review.allowed).toBe(true)
  })

  it('记账环节排除制单人与审核人', () => {
    const reviewed = voucher({ status: 'REVIEWED', createdBy: '孙浩', reviewedBy: '林清' })
    expect(voucherActionState(reviewed, { can: canWith(FULL), userName: '孙浩' }).post.allowed).toBe(false)
    expect(voucherActionState(reviewed, { can: canWith(FULL), userName: '林清' }).post.allowed).toBe(false)
    expect(voucherActionState(reviewed, { can: canWith(FULL), userName: '朱峰' }).post.allowed).toBe(true)
  })

  it('已关账期间禁止提交、记账与红冲', () => {
    const draft = voucherActionState(voucher({ status: 'DRAFT' }), {
      can: canWith(FULL),
      userName: '林清',
      periodStatus: 'CLOSED'
    })
    expect(draft.submit.allowed).toBe(false)
    expect(draft.submit.reason).toContain('已关账')

    const posted = voucherActionState(voucher({ status: 'POSTED', createdBy: '孙浩' }), {
      can: canWith(FULL),
      userName: '林清',
      periodStatus: 'CLOSED'
    })
    expect(posted.reverse.allowed).toBe(false)
    expect(posted.post.allowed).toBe(false)
  })

  it('红冲受状态与制单人约束', () => {
    const posted = voucher({ status: 'POSTED', createdBy: '孙浩' })
    expect(voucherActionState(posted, { can: canWith(FULL), userName: '林清' }).reverse.allowed).toBe(true)
    expect(voucherActionState(posted, { can: canWith(FULL), userName: '孙浩' }).reverse.allowed).toBe(false)
    expect(voucherActionState(posted, { can: canWith(['fin:read', 'fin:voucher:post']), userName: '林清' }).reverse.allowed).toBe(true)
  })
})

describe('期间关账校验', () => {
  const openPeriod = { id: '2026-12', status: 'OPEN' }

  it('无权限时隐藏关账与反关账', () => {
    const state = periodCloseState(openPeriod, { can: canWith(['fin:read']) })
    expect(state.close.visible).toBe(false)
    expect(state.reopen.visible).toBe(false)
  })

  it('存在未审核凭证或试算不平衡时禁止关账', () => {
    const pending = periodCloseState(openPeriod, {
      can: canWith(FULL),
      trial: { balanced: true, pendingCount: 2 }
    })
    expect(pending.close.allowed).toBe(false)
    expect(pending.close.reason).toContain('2 张未完成凭证')

    const unbalanced = periodCloseState(openPeriod, {
      can: canWith(FULL),
      trial: { balanced: false, pendingCount: 0 }
    })
    expect(unbalanced.close.allowed).toBe(false)
    expect(unbalanced.close.reason).toContain('试算不平衡')
  })

  it('满足条件时可关账，已关账期间仅可反关账', () => {
    const ready = periodCloseState(openPeriod, {
      can: canWith(FULL),
      trial: { balanced: true, pendingCount: 0 }
    })
    expect(ready.close.allowed).toBe(true)

    const closed = periodCloseState({ id: '2026-11', status: 'CLOSED' }, {
      can: canWith(FULL),
      trial: { balanced: true, pendingCount: 0 }
    })
    expect(closed.close.allowed).toBe(false)
    expect(closed.reopen.allowed).toBe(true)
  })
})
