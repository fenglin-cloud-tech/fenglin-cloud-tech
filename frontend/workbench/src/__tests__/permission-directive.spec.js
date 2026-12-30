import { beforeEach, describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import { permission, isGranted } from '../directives/permission'
import { session } from '../store'

function grant(permissions) {
  session.permissions = permissions
}

describe('按钮级权限指令 v-permission', () => {
  beforeEach(() => grant([]))

  it('无权限时移除按钮，有权限时保留', async () => {
    const Host = {
      template: `<div><button id="save" v-permission="'workbench:message:write'">保存</button></div>`
    }
    const denied = mount(Host, { global: { directives: { permission } } })
    expect(denied.find('#save').exists()).toBe(false)

    grant(['workbench:message:write'])
    const allowed = mount(Host, { global: { directives: { permission } } })
    expect(allowed.find('#save').exists()).toBe(true)
  })

  it('数组为“任一满足”，:all 修饰符为“全部满足”', () => {
    grant(['a'])
    expect(isGranted(['a', 'b'])).toBe(true)
    expect(isGranted(['a', 'b'], 'all')).toBe(false)
    grant(['a', 'b'])
    expect(isGranted(['a', 'b'], 'all')).toBe(true)
    expect(isGranted(undefined)).toBe(true)
  })
})
