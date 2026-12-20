import { describe, expect, it, vi } from 'vitest'
import { render, screen, waitFor } from '@testing-library/vue'
import MpsView from './MpsView.vue'
import { createApi } from '../../api'
import { createMockTransport } from '../../mock/transport'
import { createSeed } from '../../mock/data'
import { createPermissionSet } from '../../permissions'

function setup(permissions) {
  const transport = createMockTransport(createSeed(), { delay: 0 })
  const client = {
    value: createApi({ mock: true, transport, userName: '林清' })
  }
  const permissionSet = createPermissionSet(permissions)
  render(MpsView, {
    props: { permissionSet },
    global: {
      provide: {
        mom: { client, showToast: vi.fn(), permissionSet, userName: '林清' }
      }
    }
  })
}

describe('MPS 主计划视图', () => {
  it('渲染计划行与状态，只读角色不显示新建与编辑入口并给出权限说明', async () => {
    setup(['mom:plan:read'])

    await waitFor(() => {
      expect(screen.getByText('MPS-2026-1201')).toBeInTheDocument()
    })
    expect(screen.getAllByText('智能计量终端 FLM-200').length).toBeGreaterThan(0)
    expect(screen.getAllByText('已确认').length).toBeGreaterThan(0)
    expect(screen.getByText('主计划维护入口已按权限收起')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '新建 MPS' })).not.toBeInTheDocument()
    expect(screen.getAllByText('只读').length).toBeGreaterThan(0)
  })
})
