import { ref } from 'vue'
import { flushPromises } from '@vue/test-utils'
import { createApi } from '../api'
import { createMockTransport } from '../mock/transport'
import { createPermissionSet } from '../permissions'

export async function settle(times = 3) {
  for (let index = 0; index < times; index += 1) {
    await flushPromises()
    await new Promise(resolve => setTimeout(resolve, 0))
  }
}

export function createProvide(permissions = [], { toast = () => {} } = {}) {
  const client = createApi({
    mock: true,
    transport: createMockTransport({ latency: 0 }),
    userName: '测试员'
  })
  return {
    client: ref(client),
    permissionSet: ref(createPermissionSet(permissions)),
    showToast: toast
  }
}
