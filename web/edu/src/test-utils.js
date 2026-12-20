import { reactive } from 'vue'
import { vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createApi } from './api'
import { createMockTransport } from './mock/transport'
import { createSeed } from './mock/data'
import { createMeta } from './meta'
import { createPermissionSet } from './permissions'
import { EDU_PERMISSIONS } from './constants'

export async function settle(times = 4) {
  for (let index = 0; index < times; index += 1) {
    await flushPromises()
  }
}

export function createHarness(Component, options = {}) {
  const transport = createMockTransport(createSeed(), { delay: 0 })
  const api = createApi({ mock: true, transport })
  const meta = createMeta(
    { currentTerm: transport.meta.currentTerm },
    transport.meta
  )
  const filters = reactive({
    term: transport.meta.currentTerm,
    campusId: options.campusId ?? ''
  })
  const permissions = options.permissions || Object.values(EDU_PERMISSIONS)
  const permissionSet = createPermissionSet(permissions)
  const notify = vi.fn()
  const navigate = vi.fn()
  const context = {
    api,
    meta,
    filters,
    can: permissionSet.has,
    notify,
    failToast: vi.fn(),
    describeError: error => `${error.message}${error.code ? ` · ${error.code}` : ''}`,
    navigate,
    absorb: vi.fn(),
    viewKey: 'test'
  }
  const wrapper = mount(Component, {
    global: {
      provide: { edu: context }
    },
    attachTo: options.attachTo
  })
  return { wrapper, context, transport, meta, filters, notify, navigate }
}

export function buttonByText(wrapper, text) {
  return wrapper.findAll('button').find(item => item.text().includes(text))
}
